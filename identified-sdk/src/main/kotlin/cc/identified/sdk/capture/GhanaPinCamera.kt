package cc.identified.sdk.capture

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cc.identified.sdk.R
import cc.identified.sdk.ui.Secondary
import cc.identified.sdk.ui.reducedMotion
import kotlinx.coroutines.delay

private const val AUTO_READ_MS = 7_000L
private const val FLIP_GUIDE_MS = 3_200L
private const val PREVIEW_TIMEOUT_MS = 6_000L

@Composable
internal fun GhanaPinCamera(onClose: () -> Unit, onPin: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val pinCallback by rememberUpdatedState(onPin)
    val closeCallback by rememberUpdatedState(onClose)
    var permission by remember { mutableStateOf(hasCameraPermission(context)) }
    var requesting by remember { mutableStateOf(!permission) }
    var active by remember { mutableStateOf(lifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var resumeGeneration by remember { mutableIntStateOf(0) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var state by remember { mutableStateOf(GhanaPinCameraState()) }
    var binding by remember { mutableStateOf<GhanaPinCameraBinding?>(null) }
    var showFlipGuide by remember { mutableStateOf(true) }
    val preview = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission = it
        requesting = false
    }
    LaunchedEffect(Unit) {
        if (!permission) permissionRequest.launch(Manifest.permission.CAMERA)
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permission = hasCameraPermission(context)
                if (!active) resumeGeneration++
                active = true
            }
            if (event == Lifecycle.Event.ON_PAUSE) {
                binding?.close()
                active = false
            }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(permission, active, resumeGeneration, size, lifecycle) {
        val camera = if (permission && active && size.width > 0 && size.height > 0) {
            state = GhanaPinCameraState()
            GhanaPinCameraBinding(context, lifecycle, preview, { state = it }, { pinCallback(it) }).also {
                binding = it
                it.start()
            }
        } else null
        onDispose {
            camera?.close()
            if (binding === camera) binding = null
        }
    }
    val currentBinding = binding
    LaunchedEffect(currentBinding, state.bound, state.ready) {
        // CameraX may spend several seconds discovering cameras before there is a preview to watch.
        if (currentBinding != null && state.bound) {
            if (state.ready) {
                delay(AUTO_READ_MS)
                currentBinding.offerFallback()
            } else {
                delay(PREVIEW_TIMEOUT_MS)
                currentBinding.unavailable()
            }
        }
    }
    LaunchedEffect(state.ready) {
        if (state.ready) {
            delay(FLIP_GUIDE_MS)
            showFlipGuide = false
        }
    }
    val dismiss = {
        currentBinding?.close()
        closeCallback()
    }
    BackHandler(onBack = dismiss)

    val unavailable = (!permission && !requesting) || state.unavailable
    Column(
        Modifier.fillMaxWidth().testTag("identified-ghana-pin-camera")
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.widthIn(max = 384.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .then(if (unavailable) Modifier else Modifier.aspectRatio(4f / 3f).background(Color.Black)),
        ) {
            if (unavailable) {
                PinCameraNotice(
                    R.string.identified_pin_camera_unavailable,
                    Modifier.align(Alignment.CenterStart).padding(end = 56.dp).padding(vertical = 12.dp),
                )
            } else {
                AndroidView(
                    factory = { preview },
                    modifier = Modifier.fillMaxSize().onSizeChanged { size = it },
                )
                Box(
                    Modifier.align(Alignment.Center)
                        .fillMaxWidth(1f - 2 * GHANA_PIN_GUIDE_HORIZONTAL_INSET)
                        .fillMaxHeight(1f - 2 * GHANA_PIN_GUIDE_VERTICAL_INSET)
                        .border(2.dp, Color.White.copy(alpha = .9f), RoundedCornerShape(6.dp)),
                )
                if (showFlipGuide) {
                    GhanaCardFlipGuide(state.ready, Modifier.align(Alignment.BottomCenter).padding(8.dp))
                }
            }
            Row(
                Modifier.align(Alignment.TopEnd).padding(if (unavailable) 0.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!unavailable && state.hasTorch) {
                    val label = stringResource(if (state.torchOn) R.string.identified_pin_torch_off else R.string.identified_pin_torch_on)
                    PinCameraButton(label, PinCameraGlyph.BOLT, state.ready && !state.changingTorch, state.torchOn) {
                        currentBinding?.toggleTorch()
                    }
                }
                PinCameraButton(stringResource(R.string.identified_pin_camera_close), PinCameraGlyph.CLOSE, onClick = dismiss)
            }
        }
        if (!unavailable) {
            val notice = when {
                !state.ready -> R.string.identified_pin_camera_opening
                state.torchFailed -> R.string.identified_pin_torch_failed
                state.notice == GhanaPinCameraState.Notice.DARK ->
                    if (state.hasTorch && !state.torchOn) R.string.identified_pin_camera_dark_torch else R.string.identified_pin_camera_dark
                state.notice == GhanaPinCameraState.Notice.NO_PIN -> R.string.identified_pin_camera_no_pin
                state.notice == GhanaPinCameraState.Notice.FAILED -> R.string.identified_pin_camera_read_failed
                else -> null
            }
            if (notice != null) PinCameraNotice(notice, Modifier.fillMaxWidth())
            if (state.ready && state.fallback) {
                Secondary(
                    text = stringResource(if (state.readingManually) R.string.identified_pin_camera_reading else R.string.identified_pin_camera_read),
                    enabled = !state.readingManually,
                    tag = "identified-ghana-pin-read",
                ) { currentBinding?.requestManualRead() }
            }
        }
    }
}

@Composable
private fun PinCameraNotice(copy: Int, modifier: Modifier) {
    Text(
        stringResource(copy),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
internal fun GhanaPinScanButton(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.identified_pin_camera_open)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp).testTag("identified-ghana-pin-scan")
            .semantics { contentDescription = label },
    ) {
        val color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .38f)
        PinCameraIcon(PinCameraGlyph.CAMERA, color)
    }
}

private enum class PinCameraGlyph { CAMERA, CLOSE, BOLT }

@Composable
private fun PinCameraButton(
    label: String,
    icon: PinCameraGlyph,
    enabled: Boolean = true,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp).background(Color.Black.copy(alpha = .65f), CircleShape)
            .semantics { contentDescription = label },
    ) {
        PinCameraIcon(icon, Color.White.copy(alpha = if (enabled) 1f else .38f), filled)
    }
}

@Composable
private fun PinCameraIcon(icon: PinCameraGlyph, ink: Color, filled: Boolean = false) {
    Canvas(Modifier.size(24.dp).clearAndSetSemantics {}) {
        val unit = size.width / 24f
        val stroke = Stroke(1.75f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            when (icon) {
                PinCameraGlyph.CAMERA -> {
                    moveTo(3 * unit, 7 * unit)
                    lineTo(7 * unit, 7 * unit)
                    lineTo(9 * unit, 4 * unit)
                    lineTo(15 * unit, 4 * unit)
                    lineTo(17 * unit, 7 * unit)
                    lineTo(21 * unit, 7 * unit)
                    lineTo(21 * unit, 20 * unit)
                    lineTo(3 * unit, 20 * unit)
                    close()
                }
                PinCameraGlyph.CLOSE -> {
                    moveTo(6 * unit, 6 * unit)
                    lineTo(18 * unit, 18 * unit)
                    moveTo(18 * unit, 6 * unit)
                    lineTo(6 * unit, 18 * unit)
                }
                PinCameraGlyph.BOLT -> {
                    moveTo(13 * unit, 2 * unit)
                    lineTo(4 * unit, 14 * unit)
                    lineTo(11 * unit, 14 * unit)
                    lineTo(10 * unit, 22 * unit)
                    lineTo(20 * unit, 10 * unit)
                    lineTo(13 * unit, 10 * unit)
                    close()
                }
            }
        }
        if (filled) drawPath(path, ink)
        drawPath(path, ink, style = stroke)
        if (icon == PinCameraGlyph.CAMERA) {
            drawCircle(ink, 3.5f * unit, Offset(12 * unit, 13 * unit), style = stroke)
        }
    }
}

@Composable
private fun GhanaCardFlipGuide(ready: Boolean, modifier: Modifier) {
    val still = reducedMotion()
    val angle = remember(still) { Animatable(if (still) 180f else 0f) }
    LaunchedEffect(ready, still) {
        if (ready && !still) {
            delay(350)
            angle.animateTo(180f, tween(850))
        }
    }
    val isFront by remember(angle) { derivedStateOf { angle.value >= 90f } }
    Row(
        modifier.background(Color.Black.copy(alpha = .82f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.size(50.dp, 32.dp).clearAndSetSemantics {}
                .graphicsLayer { rotationY = if (isFront) angle.value - 180f else angle.value }
                .background(Color(0xFF343434), RoundedCornerShape(4.dp))
                .border(1.dp, Color.White.copy(alpha = .7f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isFront) {
                Box(Modifier.size(11.dp, 14.dp).background(Color.White.copy(alpha = .35f), RoundedCornerShape(2.dp)))
                Text(
                    "GHA-",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.background(Color(0xFFDAF0AA), RoundedCornerShape(2.dp)).padding(horizontal = 1.dp),
                )
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(3) { Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = .7f))) }
                }
            }
        }
        Text(
            stringResource(R.string.identified_pin_camera_flip),
            color = Color.White,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
