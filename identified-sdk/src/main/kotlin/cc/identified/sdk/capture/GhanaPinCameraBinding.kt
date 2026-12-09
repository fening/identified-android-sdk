package cc.identified.sdk.capture

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import kotlin.math.ceil
import kotlin.math.floor

internal const val GHANA_PIN_GUIDE_HORIZONTAL_INSET = .04f
internal const val GHANA_PIN_GUIDE_VERTICAL_INSET = .225f

internal data class GhanaPinCameraState(
    val bound: Boolean = false,
    val ready: Boolean = false,
    val unavailable: Boolean = false,
    val hasTorch: Boolean = false,
    val torchOn: Boolean = false,
    val changingTorch: Boolean = false,
    val torchFailed: Boolean = false,
    val fallback: Boolean = false,
    val readingManually: Boolean = false,
    val notice: Notice? = null,
) {
    enum class Notice { DARK, NO_PIN, FAILED }
}

/** Binds preview and analysis only. The selected guide pixels go straight to on-device OCR. */
internal class GhanaPinCameraBinding(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val previewView: PreviewView,
    private val onState: (GhanaPinCameraState) -> Unit,
    private val onPin: (String) -> Unit,
) {
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor()
    private val reading = GhanaPinReading()
    private var state = GhanaPinCameraState()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var analysis: ImageAnalysis? = null
    private var recognizer: TextRecognizer? = null
    private var recognizing = false
    private var closed = false
    private val streamObserver = Observer<PreviewView.StreamState> { stream ->
        update(state.copy(ready = stream == PreviewView.StreamState.STREAMING))
    }
    private val cameraObserver = Observer<CameraState> { result ->
        if (result.error != null) unavailable()
    }

    fun start() {
        previewView.doOnLayout {
            if (closed) return@doOnLayout
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!closed) {
                    try {
                        bind(future.get())
                    } catch (_: Exception) {
                        unavailable()
                    }
                }
            }, main)
        }
    }

    private fun bind(cameraProvider: ProcessCameraProvider) {
        provider = cameraProvider
        val selector = CameraSelector.DEFAULT_BACK_CAMERA
        val viewport = previewView.viewPort
        if (viewport == null || !cameraProvider.hasCamera(selector)) {
            unavailable()
            return
        }
        val resolution = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
            .build()
        val previewUseCase = Preview.Builder()
            .setTargetRotation(viewport.rotation)
            .setResolutionSelector(resolution)
            .build()
        preview = previewUseCase
        previewUseCase.setSurfaceProvider(previewView.surfaceProvider)
        val analysisUseCase = ImageAnalysis.Builder()
            .setTargetRotation(viewport.rotation)
            .setResolutionSelector(resolution)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis = analysisUseCase
        analysisUseCase.setAnalyzer(main, ::analyze)
        // The same viewport makes the upright analysis crop match the displayed preview.
        val useCases = UseCaseGroup.Builder().setViewPort(viewport)
            .addUseCase(previewUseCase).addUseCase(analysisUseCase).build()
        val bound = cameraProvider.bindToLifecycle(owner, selector, useCases)
        camera = bound
        update(state.copy(bound = true, hasTorch = bound.cameraInfo.hasFlashUnit()))
        previewView.previewStreamState.observe(owner, streamObserver)
        bound.cameraInfo.cameraState.observe(owner, cameraObserver)
    }

    fun unavailable() {
        if (closed) return
        close()
        onState(GhanaPinCameraState(unavailable = true))
    }

    fun offerFallback() {
        if (closed) return
        reading.offerFallback()
        update(state.copy(fallback = true))
    }

    fun requestManualRead() {
        if (closed || !state.ready || !reading.requestManual()) return
        update(state.copy(readingManually = true, notice = null))
    }

    fun toggleTorch() {
        val camera = camera ?: return
        if (closed || !state.hasTorch || state.changingTorch) return
        val on = !state.torchOn
        update(state.copy(changingTorch = true, torchFailed = false))
        try {
            val change = camera.cameraControl.enableTorch(on)
            change.addListener({
                if (!closed) {
                    val changed = runCatching { change.get() }.isSuccess
                    update(state.copy(
                        torchOn = if (changed) on else state.torchOn,
                        changingTorch = false,
                        torchFailed = !changed,
                    ))
                }
            }, main)
        } catch (_: Exception) {
            update(state.copy(changingTorch = false, torchFailed = true))
        }
    }

    private fun analyze(image: ImageProxy) {
        val mode = if (!closed && state.ready) reading.takeFrame(SystemClock.elapsedRealtime()) else null
        if (mode == null) {
            image.close()
            return
        }
        worker.execute {
            val bitmap = try {
                val frame = CameraPixels.analysis(image)
                try {
                    cropGhanaPinGuide(frame)
                } finally {
                    frame.recycle()
                }
            } catch (_: Exception) {
                null
            } finally {
                image.close()
            }
            val dark = bitmap != null && isGhanaPinFrameDark(bitmap)
            main.execute {
                when {
                    closed -> bitmap?.recycle()
                    bitmap == null -> finish(mode, null, GhanaPinCameraState.Notice.FAILED)
                    dark -> {
                        bitmap.recycle()
                        finish(mode, null, GhanaPinCameraState.Notice.DARK)
                    }
                    else -> recognize(mode, bitmap)
                }
            }
        }
    }

    private fun recognize(mode: GhanaPinReading.Mode, bitmap: Bitmap) {
        recognizing = true
        try {
            val reader = recognizer ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also { recognizer = it }
            reader.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener(main) { task ->
                completeRecognition(bitmap)
                if (!closed) {
                    val pin = if (task.isSuccessful) GhanaPinText.extract(task.result.text) else null
                    finish(mode, pin, if (task.isSuccessful) null else GhanaPinCameraState.Notice.FAILED)
                }
            }
        } catch (_: Exception) {
            completeRecognition(bitmap)
            if (!closed) finish(mode, null, GhanaPinCameraState.Notice.FAILED)
        }
    }

    private fun completeRecognition(bitmap: Bitmap) {
        bitmap.recycle()
        recognizing = false
        if (closed) closeRecognizer()
    }

    private fun finish(mode: GhanaPinReading.Mode, pin: String?, notice: GhanaPinCameraState.Notice?) {
        val match = reading.finish(pin.takeIf { state.ready })
        if (match != null) {
            close()
            onPin(match)
            return
        }
        if (mode == GhanaPinReading.Mode.AUTOMATIC && reading.manualTookOver) return
        if (notice == GhanaPinCameraState.Notice.FAILED) reading.offerFallback()
        update(state.copy(
            fallback = reading.fallback,
            readingManually = reading.readingManually,
            notice = notice ?: GhanaPinCameraState.Notice.NO_PIN.takeIf { mode == GhanaPinReading.Mode.MANUAL },
        ))
    }

    private fun update(next: GhanaPinCameraState) {
        if (!closed && next != state) {
            state = next
            onState(next)
        }
    }

    private fun closeRecognizer() {
        recognizer?.close()
        recognizer = null
    }

    fun close() {
        if (closed) return
        closed = true
        previewView.previewStreamState.removeObserver(streamObserver)
        camera?.cameraInfo?.cameraState?.removeObserver(cameraObserver)
        if (state.torchOn || state.changingTorch) camera?.cameraControl?.enableTorch(false)
        analysis?.clearAnalyzer()
        preview?.setSurfaceProvider(null)
        provider?.unbind(*listOfNotNull(preview, analysis).toTypedArray())
        worker.shutdown()
        if (!recognizing) closeRecognizer()
    }
}

internal fun cropGhanaPinGuide(frame: Bitmap): Bitmap {
    val left = floor(frame.width * GHANA_PIN_GUIDE_HORIZONTAL_INSET).toInt()
    val top = floor(frame.height * GHANA_PIN_GUIDE_VERTICAL_INSET).toInt()
    val right = ceil(frame.width * (1f - GHANA_PIN_GUIDE_HORIZONTAL_INSET)).toInt()
    val bottom = ceil(frame.height * (1f - GHANA_PIN_GUIDE_VERTICAL_INSET)).toInt()
    val crop = Bitmap.createBitmap(frame, left, top, right - left, bottom - top)
    return if (crop === frame) frame.copy(Bitmap.Config.ARGB_8888, false) else crop
}

/** Sample the guide for visible detail before sending a near-black frame to OCR. */
private fun isGhanaPinFrameDark(frame: Bitmap): Boolean {
    val step = 8
    val samples = ((frame.width + step - 1) / step) * ((frame.height + step - 1) / step)
    val minimumVisible = ceil(samples * .02).toInt()
    var visible = 0
    for (y in 0 until frame.height step step) {
        for (x in 0 until frame.width step step) {
            val pixel = frame.getPixel(x, y)
            val red = pixel shr 16 and 255
            val green = pixel shr 8 and 255
            val blue = pixel and 255
            if (.2126 * red + .7152 * green + .0722 * blue >= 40 && ++visible >= minimumVisible) return false
        }
    }
    return true
}
