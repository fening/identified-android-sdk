package cc.identified.sdk.capture

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import cc.identified.sdk.capture.core.CaptureGeometry
import cc.identified.sdk.capture.core.PixelSize
import cc.identified.sdk.capture.core.TurnPhase
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cc.identified.sdk.R
import cc.identified.sdk.core.CapturedPhoto

internal enum class CaptureKind {
    CARD,
    SELFIE,
    DOCUMENT,
}

@Composable
internal fun CameraScreen(
    kind: CaptureKind,
    label: String,
    onCaptured: (Map<String, CapturedPhoto>) -> Unit,
    onClose: () -> Unit,
    onNoCamera: () -> Unit,
    /** Shown above the ID guide in portrait, as "Capture the front of the ID". */
    title: String? = null,
    /** "Upload instead", above the shutter, when the host allows an ID photo. */
    onUpload: (() -> Unit)? = null,
    cardAspect: Float? = null,
    onCardAspect: (Float) -> Unit = {},
    requestPermissionOnEntry: Boolean = true,
    inlineCard: (@Composable (viewfinder: @Composable () -> Unit, controls: @Composable () -> Unit) -> Unit)? = null,
    /** The hosted selfie: a rounded viewfinder in the page, with the live hint under it. */
    inlineSelfie: (@Composable (viewfinder: @Composable () -> Unit, controls: @Composable () -> Unit) -> Unit)? = null,
) {
    val capture by rememberUpdatedState(onCaptured)
    val close by rememberUpdatedState(onClose)
    val unavailable by rememberUpdatedState(onNoCamera)
    if (inlineCard == null && inlineSelfie == null) BackHandler { close() }
    val fixture = CaptureOverrides.frames
    if (fixture != null && inlineCard != null) {
        inlineCard(
            { CardCaptureFrame(requireNotNull(cardAspect)) },
            {
                Button(onClick = { capture(fixtureCapture(fixture(kind), kind)) }) {
                    Text("Capture test frame")
                }
            },
        )
        return
    }
    if (fixture != null) {
        // Explicit instrumentation entry point, with no settings/property fallback.
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            TextButton(
                onClick = { close() },
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding(),
            ) {
                Text(stringResource(R.string.identified_camera_back))
            }
            Button(
                onClick = { capture(fixtureCapture(fixture(kind), kind)) },
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text("Capture test frame")
            }
        }
        return
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    fun granted() = hasCameraPermission(context)
    var permission by remember { mutableStateOf(granted()) }
    var active by remember {
        mutableStateOf(lifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var retry by remember { mutableIntStateOf(0) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var state by remember { mutableStateOf(CameraRunState.STARTING) }
    var feedback by remember { mutableStateOf(CaptureFeedback()) }
    var previewAspect by remember { mutableStateOf<Float?>(null) }
    var binding by remember { mutableStateOf<CameraBinding?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            permission = it
        }
    val preview =
        remember(context, kind) {
            PreviewView(context).apply {
                if (kind == CaptureKind.CARD) setBackgroundColor(android.graphics.Color.TRANSPARENT)
                // The ID frame is landscape and the inline selfie frame square: a camera of another
                // shape fills them, trimmed. Only the full-screen selfie fits the whole picture.
                scaleType = if (kind == CaptureKind.SELFIE && inlineSelfie == null) PreviewView.ScaleType.FIT_CENTER
                    else PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }
    LaunchedEffect(Unit) {
        if (requestPermissionOnEntry && !permission) launcher.launch(Manifest.permission.CAMERA)
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permission = granted()
                active = true
            }
            if (event == Lifecycle.Event.ON_PAUSE) active = false
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    val measured = size.width > 0 && size.height > 0
    // The inline card binds a full-source preview. Its measured aspect can update from
    // CameraX without stopping and restarting the camera that supplied that resolution.
    val inline = inlineCard != null || inlineSelfie != null
    val viewportSize = size.takeIf { !inline }
    DisposableEffect(permission, active, measured, viewportSize, retry, kind, lifecycle) {
        val camera =
            if (permission && active && measured) {
                state = CameraRunState.STARTING
                feedback = CaptureFeedback()
                CameraBinding(
                        context,
                        lifecycle,
                        preview,
                        kind,
                        { feedback = it },
                        { state = it },
                        { capture(it) },
                        onPreviewAspect = if (inline) ({ previewAspect = it }) else null,
                    )
                    .also {
                        binding = it
                        it.start()
                    }
            } else null
        onDispose {
            camera?.close()
            if (binding === camera) binding = null
        }
    }
    // The inline selfie frame settles on the source's shape after binding; keep the
    // framing geometry in step without restarting the camera.
    LaunchedEffect(binding, size) { if (inlineSelfie != null) binding?.resize(size.width, size.height) }
    LaunchedEffect(state) { if (state == CameraRunState.UNAVAILABLE) unavailable() }
    val window = context.activity()?.window
    DisposableEffect(window, feedback.dark, active, kind) {
        val prior = window?.attributes?.screenBrightness
        if (kind == CaptureKind.SELFIE && feedback.dark && active && window != null) {
            window.attributes = window.attributes.apply { screenBrightness = 1f }
        }
        onDispose {
            if (prior != null)
                window.attributes = window.attributes.apply { screenBrightness = prior }
        }
    }
    val dark = kind == CaptureKind.SELFIE && feedback.dark
    val back = stringResource(R.string.identified_camera_back)
    val shutter =
        if (kind == CaptureKind.SELFIE) stringResource(R.string.identified_selfie_shutter)
        else stringResource(R.string.identified_camera_capture, label)
    val problem = !permission || state == CameraRunState.FAILED
    val problemContent: @Composable (Modifier) -> Unit = { modifier ->
        CameraProblemPresentation(
            permissionDenied = !permission,
            onSettings = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            },
            onRetry = { if (!permission) launcher.launch(Manifest.permission.CAMERA) else retry++ },
            modifier = modifier,
        )
    }
    val previewContent: @Composable () -> Unit = {
        AndroidView(
            factory = { preview },
            modifier = Modifier.fillMaxSize().onSizeChanged { size = it }.graphicsLayer {
                if (kind == CaptureKind.SELFIE && inlineSelfie == null) {
                    val stage = PixelSize(size.width.toDouble(), size.height.toDouble())
                    val sourceAspect = feedback.sourceAspect?.toDouble() ?: 0.75
                    translationY = -CaptureGeometry.selfiePreviewTopInset(stage, sourceAspect).toFloat()
                }
            },
        )
    }
    if (inlineCard != null) {
        val sourceAspect = (previewAspect ?: feedback.sourceAspect)
            ?.let { CaptureGeometry.cardFrameAspect(it.toDouble()).toFloat() }
        LaunchedEffect(sourceAspect) { sourceAspect?.let(onCardAspect) }
        inlineCard(
            {
                CardCaptureFrame(sourceAspect ?: requireNotNull(cardAspect), ready = feedback.ready) {
                    previewContent()
                }
                if (problem) problemContent(Modifier.fillMaxWidth())
                else if (state == CameraRunState.RUNNING && feedback.sourceAspect != null && feedback.hint != R.string.identified_card_hint_fit_edges) {
                    Text(
                        stringResource(feedback.hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                    )
                }
            },
            {
                val running = !problem && state == CameraRunState.RUNNING
                CardShutterRow(
                    shutter,
                    enabled = running,
                    autoCaptureLabel = if (running && feedback.sourceAspect != null)
                        stringResource(R.string.identified_capture_auto_on) else null,
                ) { binding?.shutter() }
            },
        )
        return
    }
    if (inlineSelfie != null) {
        val running = !problem && state == CameraRunState.RUNNING
        inlineSelfie(
            {
                if (problem) problemContent(Modifier.fillMaxWidth())
                else SelfieInlineStage(previewAspect ?: feedback.sourceAspect ?: 0.75f, feedback) { previewContent() }
            },
            {
                if (!problem) {
                    if (feedback.timedWaiting)
                        Button(onClick = { binding?.startTimed() }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                            Text(stringResource(R.string.identified_selfie_timed_start))
                        }
                    else CardShutterRow(
                        shutter,
                        enabled = running && feedback.manual,
                        autoCaptureLabel = if (running) stringResource(R.string.identified_capture_auto_on) else null,
                        shutterVisible = feedback.phase == TurnPhase.position,
                    ) { binding?.shutter() }
                }
            },
        )
        return
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(if (dark) Color.White else Color.Black)
    ) {
        val portrait = maxHeight >= maxWidth
        CameraStage(kind, feedback, showFeedback = !problem, uploadRoom = onUpload != null && portrait) {
            previewContent()
        }
        val stageColors = cameraStageColors()
        val cardInk = stageColors.cardForeground
        TextButton(
            onClick = { close() },
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp),
        ) {
            Text("‹", color = if (kind == CaptureKind.CARD) cardInk else Color.White, style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.size(44.dp)
                    .background(if (kind == CaptureKind.CARD) Color.Transparent else Color.Black.copy(alpha = .55f), CircleShape)
                    .wrapContentSize().semantics { contentDescription = back })
        }
        if (kind == CaptureKind.CARD && title != null && portrait && !problem) {
            Text(
                title,
                color = cardInk,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, lineHeight = 29.sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding()
                    .padding(top = 64.dp, start = 24.dp, end = 24.dp)
                    .semantics { heading() },
            )
        }
        if (problem) {
            problemContent(Modifier.align(Alignment.Center))
        } else {
            if (feedback.timedWaiting)
                Button(
                    onClick = { binding?.startTimed() },
                    modifier =
                        Modifier.align(if (maxWidth > maxHeight) Alignment.BottomEnd else Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(24.dp),
                ) {
                    Text(stringResource(R.string.identified_selfie_timed_start))
                }
            else if (kind != CaptureKind.SELFIE || feedback.manual) {
                val landscape = maxWidth > maxHeight
                Column(
                    Modifier.align(if (landscape) Alignment.BottomEnd else Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp, end = if (landscape) 24.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (onUpload != null && kind == CaptureKind.CARD) {
                        TextButton(
                            onClick = onUpload,
                            modifier = Modifier.heightIn(min = 44.dp).testTag("identified-upload-instead"),
                        ) {
                            Text(
                                stringResource(R.string.identified_capture_upload_instead),
                                color = cardInk,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                    val ring = if (kind == CaptureKind.CARD) MaterialTheme.colorScheme.outline else Color.White
                    ShutterButton(
                        ring = ring,
                        enabled = state == CameraRunState.RUNNING,
                        label = shutter,
                        onClick = { binding?.shutter() },
                    )
                }
            }
        }
    }
}

/** The mockup's shutter: a thin ring around a solid accent disc. */
@Composable
private fun ShutterButton(ring: Color, enabled: Boolean, label: String, diameter: Int = 68, tag: String = "identified-shutter", onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(diameter.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .border(3.dp, ring, CircleShape)
            .padding(7.dp)
            .background(if (enabled) accent else accent.copy(alpha = .45f), CircleShape)
            .testTag(tag)
            .semantics { contentDescription = label },
    )
}

/** Informational flash mark alongside the document shutter, as in the hosted flow. */
@Composable
internal fun CardShutterRow(
    label: String,
    enabled: Boolean = true,
    tag: String = "identified-shutter",
    autoCaptureLabel: String? = null,
    /** The hosted selfie hides the shutter outside the frontal pose but keeps the row. */
    shutterVisible: Boolean = true,
    onShutter: () -> Unit,
) {
    val flash = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.align(Alignment.CenterStart).padding(start = 4.dp).size(22.dp)) {
            val unit = size.width / 24
            val bolt = Path().apply {
                moveTo(13 * unit, 2 * unit)
                lineTo(4 * unit, 14 * unit)
                lineTo(11 * unit, 14 * unit)
                lineTo(10 * unit, 22 * unit)
                lineTo(20 * unit, 10 * unit)
                lineTo(13 * unit, 10 * unit)
                close()
            }
            drawPath(bolt, flash, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (shutterVisible) ShutterButton(MaterialTheme.colorScheme.outline, enabled, label, diameter = 58, tag = tag, onClick = onShutter)
        else Spacer(Modifier.size(58.dp))
        if (autoCaptureLabel != null) {
            val railWidth = ((maxWidth - 58.dp) / 2 - 8.dp).coerceAtLeast(0.dp)
            Text(
                autoCaptureLabel,
                modifier = Modifier.align(Alignment.CenterEnd).widthIn(max = minOf(112.dp, railWidth))
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelSmall,
                color = flash,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

/** Fixture frames as captured photos, card-checked when a test asks for it. */
private fun fixtureCapture(frames: Map<String, ByteArray>, kind: CaptureKind): Map<String, CapturedPhoto> =
    frames.mapValues { (_, bytes) ->
        val cardFound = if (kind == CaptureKind.CARD && CaptureOverrides.checkCards) {
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bitmap ->
                try { stillShowsCard(bitmap) } finally { bitmap.recycle() }
            }
        } else null
        CapturedPhoto(bytes, cardFound = cardFound)
    }
