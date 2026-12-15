package cc.identified.sdk.capture

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.identified.sdk.R
import cc.identified.sdk.Palette
import cc.identified.sdk.ColorSchemePreference
import cc.identified.sdk.ui.LocalPalette
import cc.identified.sdk.ui.LocalAppearance
import cc.identified.sdk.ui.cornerBrackets
import cc.identified.sdk.ui.splitRing
import cc.identified.sdk.ui.turnTicks
import cc.identified.sdk.capture.core.CaptureGeometry
import cc.identified.sdk.capture.core.PixelSize
import cc.identified.sdk.capture.core.TurnChallenge
import cc.identified.sdk.capture.core.TurnPhase
import cc.identified.sdk.capture.core.TurnStatus
import kotlin.math.min

/** Match web capture hues by default; host semantic overrides take precedence.
 * Custom accent remains the success/turn fallback for existing integrators. */
internal class CameraStageColors(palette: Palette, defaults: Palette) {
    private val hostSuccess = when {
        palette.success != defaults.success -> Color(palette.success)
        palette.accent != defaults.accent -> Color(palette.accent)
        else -> null
    }
    val success = hostSuccess ?: Color(0xff40a99a)
    val positive = hostSuccess ?: Color(0xff237f74)
    val warning = if (palette.warning != defaults.warning) Color(palette.warning) else Color(0xfff59e0b)
    val cardBackground = Color(defaults.background)
    val cardForeground = Color(defaults.textPrimary)
}

@Composable
internal fun cameraStageColors(): CameraStageColors {
    val dark = when (LocalAppearance.current.colorScheme) {
        ColorSchemePreference.SYSTEM -> isSystemInDarkTheme()
        ColorSchemePreference.LIGHT -> false
        ColorSchemePreference.DARK -> true
    }
    return CameraStageColors(LocalPalette.current, if (dark) Palette.Dark else Palette.Light)
}

/** Map the ID guide to the full, aspect-fitted camera image, not tall-screen fill. */
internal fun cardGuideSize(width: Float, height: Float, sourceAspect: Float): Size {
    val pictureWidth = min(width, height * sourceAspect)
    val card = cc.identified.sdk.capture.core.CardDetector
    val guideWidth = min(pictureWidth * card.guideWidthFraction.toFloat(), height * card.aspectRatio.toFloat())
    return Size(guideWidth, guideWidth / card.aspectRatio.toFloat())
}

/** One dark frame and guide for ID standby, camera, confirmation and upload. */
@Composable
internal fun CardCaptureFrame(
    aspect: Float,
    ready: Boolean = false,
    openLabel: String? = null,
    onOpen: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val maxHeight = cameraFrameMaxHeight()
    // The web frame's rounded-xl (12px) against its 8px fields.
    val shape = RoundedCornerShape((LocalAppearance.current.cornerRadius.coerceAtLeast(0f) * 1.5f).dp)
    val guideColor = if (ready) cameraStageColors().success else Color.White.copy(alpha = .90f)
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = minOf(maxWidth, maxHeight * aspect)
        Box(
            Modifier.size(width, width / aspect)
                .clip(shape)
                .background(Color(0xff22231f))
                .then(if (onOpen == null) Modifier else Modifier
                    .clickable(role = Role.Button, onClick = onOpen)
                    .semantics { contentDescription = checkNotNull(openLabel) })
                .testTag("identified-id-frame"),
        ) {
            content()
            Canvas(Modifier.matchParentSize()) {
                val guide = cardGuideSize(size.width, size.height, aspect)
                val inset = 1.5.dp.toPx()
                val bounds = Rect(
                    ((size.width - guide.width) / 2).coerceAtLeast(inset),
                    ((size.height - guide.height) / 2).coerceAtLeast(inset),
                    ((size.width + guide.width) / 2).coerceAtMost(size.width - inset),
                    ((size.height + guide.height) / 2).coerceAtMost(size.height - inset),
                )
                if (bounds.width > 0 && bounds.height > 0) cornerBrackets(bounds, guideColor, 2.5.dp.toPx())
            }
        }
    }
}

/** Pure presentation facts, shared by the live stage and deterministic screenshot tests. */
internal data class CameraPresentation(val feedback: CaptureFeedback) {
    val good get() = feedback.status == TurnStatus.ok || feedback.status == TurnStatus.hold
    val leftDone get() = feedback.phase in listOf(TurnPhase.center, TurnPhase.right, TurnPhase.done)
    val rightDone get() = feedback.phase == TurnPhase.done
    val frontDone get() = feedback.phase != TurnPhase.position
    val turn get() = (when (feedback.phase) {
        TurnPhase.left -> -feedback.yaw / TurnChallenge.side
        TurnPhase.right -> feedback.yaw / TurnChallenge.side
        else -> 0.0
    }).toFloat().coerceIn(0f, 1f)
    val reached get() = good && turn >= 1
    val showsPoseChips get() = !feedback.timed && !feedback.timedWaiting
    // Timed fallback uses elapsed progress for its cue, never for captured poses.
    val cue get() = if (feedback.timed) {
        when {
            feedback.sweep < .4f -> TurnPhase.left
            feedback.sweep < .55f -> TurnPhase.center
            else -> TurnPhase.right
        }
    } else when (feedback.phase) {
        TurnPhase.left -> TurnPhase.left
        TurnPhase.right -> TurnPhase.right
        else -> TurnPhase.center
    }
}

/** No camera/permissions/timers: live CameraScreen supplies its PreviewView in this slot.
 * Instrumentation supplies a black Box to render the identical overlay without hardware. */
@Composable
internal fun CameraStage(
    kind: CaptureKind,
    feedback: CaptureFeedback,
    showFeedback: Boolean = true,
    /** Keep the hint clear of an "Upload instead" button above the shutter. */
    uploadRoom: Boolean = false,
    preview: @Composable BoxScope.() -> Unit,
) {
    val p = CameraPresentation(feedback)
    val colors = cameraStageColors()
    val fillLight = kind == CaptureKind.SELFIE && feedback.dark
    val ring = if (feedback.phase == TurnPhase.done) colors.success else if (p.good) {
        if (fillLight) colors.positive else Color.White
    } else colors.warning
    // The countdown sweep is drawn on the guide ring: fade the guide out as it starts.
    val guideAlpha by animateFloatAsState(if (feedback.countdown == null) 1f else 0f, tween(200), label = "guide")
    val background = when {
        kind == CaptureKind.CARD -> colors.cardBackground
        fillLight -> Color.White
        else -> Color.Black
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(background).testTag("camera-stage")) {
        val compact = maxWidth > maxHeight
        val largeText = LocalDensity.current.fontScale > 1.3f
        val footerInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val radius = min(maxWidth.value, maxHeight.value) * CaptureGeometry.ringFraction.toFloat()
        val selfieAspect = feedback.sourceAspect?.toDouble() ?: 0.75
        val guideCenterY = CaptureGeometry.selfieCenterY(PixelSize(maxWidth.value.toDouble(), maxHeight.value.toDouble()), selfieAspect).toFloat()
        val rail = (maxWidth.value / 2 - radius - 16).coerceAtLeast(1f).dp
        val previewWidth = if(compact && kind == CaptureKind.DOCUMENT) min(maxWidth.value,maxHeight.value*1.25f).dp else maxWidth
        val previewHeight = maxHeight
        Box(Modifier.align(Alignment.Center).size(previewWidth,previewHeight).clipToBounds().testTag("camera-preview-region"), content = preview)
        // ID/selfie masks remain separate from the full-screen camera view.
        Canvas(Modifier.align(Alignment.Center).width(if(kind == CaptureKind.SELFIE) maxWidth else previewWidth).fillMaxHeight().testTag("camera-ring")) {
            val w = size.width
            val h = size.height
            if (kind == CaptureKind.CARD) {
                val sourceAspect = feedback.sourceAspect ?: if(w > h) 4f/3 else 3f/4
                val guideSize = cardGuideSize(w, h, sourceAspect)
                val gw = guideSize.width
                val gh = guideSize.height
                val rect = Rect((w-gw)/2, (h-gh)/2, (w+gw)/2, (h+gh)/2)
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, w, h))
                    addRoundRect(RoundRect(rect, CornerRadius(10.dp.toPx())))
                }
                drawPath(path, colors.cardBackground)
                // Corner brackets, as the mockup's frame; they turn green once the card is held steady.
                cornerBrackets(rect, if (feedback.ready) colors.success else colors.cardForeground, 3.dp.toPx())
            } else if (kind == CaptureKind.DOCUMENT && showFeedback) {
                feedback.documentPage?.let { page ->
                    val outline = Path().apply {
                        page.points.forEachIndexed { index, point ->
                            val x = point.x.toFloat() * w
                            val y = point.y.toFloat() * h
                            if (index == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        close()
                    }
                    drawPath(outline, Color.Black.copy(alpha = .65f), style = Stroke(4.dp.toPx()))
                    drawPath(outline, if (feedback.ready) colors.success else Color.White, style = Stroke(2.dp.toPx()))
                }
            } else if (kind == CaptureKind.SELFIE) {
                val r = (min(w,h) * CaptureGeometry.ringFraction).toFloat()
                val c = Offset(w/2, CaptureGeometry.selfieCenterY(PixelSize(w.toDouble(),h.toDouble()), selfieAspect).toFloat())
                val bounds = Rect(c.x-r,c.y-r,c.x+r,c.y+r)
                val mask = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f,0f,w,h)); addOval(bounds)
                }
                drawPath(mask, if (fillLight) Color.White else Color.Black)
                val turning = p.cue == TurnPhase.left || p.cue == TurnPhase.right
                // Four arcs with gaps at the diagonals; the turning side's arc gives way to ticks.
                splitRing(c, r, ring.copy(alpha = ring.alpha * guideAlpha), 4.dp.toPx(), if (!turning) null else if (p.cue == TurnPhase.left) "left" else "right")
                if (turning) {
                    val left = p.cue == TurnPhase.left
                    val progress = when {
                        feedback.timed && left -> feedback.sweep / .4f
                        feedback.timed -> (feedback.sweep - .55f) / .45f
                        p.good -> p.turn
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    turnTicks(c, r, left, progress)
                }
                if (feedback.countdown != null) drawArc(Color.White, -90f,
                    360*feedback.sweep.coerceIn(0f,1f),false,bounds.topLeft,bounds.size,
                    style=Stroke(w/100,cap=StrokeCap.Round))
            }
        }
        if(kind == CaptureKind.SELFIE) {
            if(showFeedback && feedback.phase != TurnPhase.done) {
                if(compact) {
                    if(p.showsPoseChips) Column(Modifier.align(Alignment.TopStart).width(rail).padding(top=76.dp,start=8.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) { PoseChips(p, vertical=true) }
                    Column(Modifier.align(Alignment.TopEnd).offset(x=(-8).dp,y=16.dp).width(rail).height((maxHeight-128.dp-footerInset).coerceAtLeast(1.dp))
                        .testTag("camera-hint-viewport").verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally) {
                        CameraHints(p)
                    }
                } else {
                    if(p.showsPoseChips) Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top=12.dp)) { PoseChips(p, vertical=largeText) }
                    val gap = if(largeText) 12.dp else 20.dp
                    val footer = if(largeText) 88.dp else 106.dp
                    val top = guideCenterY.dp + radius.dp + gap
                    Column(Modifier.fillMaxWidth().offset(y=top).height((maxHeight-top-footer-footerInset).coerceAtLeast(1.dp))
                        .padding(horizontal = if (largeText) 12.dp else 20.dp).testTag("camera-hint-viewport").verticalScroll(rememberScrollState()),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) { CameraHints(p) }
                }
            }
        } else if(showFeedback) {
            Text(stringResource(feedback.hint),color=if(feedback.ready && kind == CaptureKind.DOCUMENT) colors.success else Color.White,
                style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center,
                modifier=Modifier.align(if(compact) Alignment.CenterEnd else Alignment.BottomCenter)
                    .then(if(compact) Modifier.width(rail) else Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom=if (uploadRoom) 188.dp else 128.dp))
                    .padding(horizontal=16.dp).background(Color.Black.copy(alpha=.55f),RoundedCornerShape(16.dp)).padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun PoseChips(p: CameraPresentation, vertical: Boolean = false) {
    val colors = cameraStageColors()
    val badgeSize = (18f * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
    val captured=listOf(p.frontDone,p.leftDone,p.rightDone)
    val active=captured.indexOfFirst { !it }
    val content: @Composable () -> Unit = {
        listOf(R.string.identified_selfie_pose_front,R.string.identified_selfie_pose_left,R.string.identified_selfie_pose_right).forEachIndexed { i,id ->
            val done=captured[i]
            if(i>0 && !vertical) Box(Modifier.width(10.dp).height(1.dp).background(Color.White.copy(alpha=.25f)))
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier=Modifier.size(badgeSize)
                        .background(if(done) colors.positive else Color.Transparent,CircleShape)
                        .border(1.dp,if(done) colors.positive else if(active==i) colors.success else Color.White.copy(alpha=.45f),CircleShape)
                        .testTag("camera-pose-badge-circle-$i"),
                    contentAlignment=Alignment.Center,
                ) {
                    // The circle owns sizing; the glyph gets an independent,
                    // centred line box. Leave enough leading for checkmark
                    // fallback fonts without Android's extra font padding.
                    Text(
                        if(done) "✓" else "${i+1}",
                        color=if(done || active==i) Color.White else Color.White.copy(alpha=.55f),
                        style=MaterialTheme.typography.labelSmall.copy(
                            fontSize=10.sp, lineHeight=16.sp, fontWeight=FontWeight.SemiBold,
                            letterSpacing=0.sp, textAlign=TextAlign.Center,
                            platformStyle=PlatformTextStyle(includeFontPadding=false),
                        ),
                        maxLines=1, softWrap=false,
                        modifier=Modifier.fillMaxWidth().testTag("camera-pose-badge-$i"),
                    )
                }
                Text(stringResource(id),color=if(done) colors.success else if(active==i) Color.White else Color.White.copy(alpha=.55f),
                    style=MaterialTheme.typography.labelMedium,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
            }
        }
    }
    val modifier=Modifier.background(Color.Black.copy(alpha=.45f),RoundedCornerShape(24.dp)).padding(horizontal=12.dp,vertical=6.dp)
    if(vertical) Column(modifier,verticalArrangement=Arrangement.spacedBy(6.dp),content={content()})
    else Row(modifier,horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically,content={content()})
}

@Composable
private fun CameraHints(p: CameraPresentation) {
    val colors = cameraStageColors()
    val f=p.feedback
    if(f.countdown != null) {
        val label = stringResource(R.string.identified_selfie_countdown, f.countdown)
        Text("${f.countdown}",color=if(f.dark) colors.positive else Color.White,fontSize=30.sp,
            fontWeight=FontWeight.SemiBold,modifier=Modifier.testTag("camera-countdown").semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = label
            })
    }
    else Text(stringResource(f.hint),color=Color.White,fontSize=16.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center,
        modifier=Modifier.background(if(p.reached) colors.positive else Color.Black.copy(alpha=.55f),RoundedCornerShape(24.dp))
            .padding(horizontal=16.dp,vertical=6.dp).testTag("camera-hint").semantics { liveRegion = LiveRegionMode.Polite })
    if(f.status == TurnStatus.far || f.status == TurnStatus.near) {
        Row(Modifier.padding(top=8.dp).background(Color.Black.copy(alpha=.55f),CircleShape).padding(horizontal=12.dp,vertical=5.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Row(verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                for(bar in 1..3) Box(Modifier.width(4.dp).height((2+bar*4).dp).background(if(bar<=f.distanceLevel) colors.warning else Color.White.copy(alpha=.3f)))
            }
            Text(stringResource(if(f.status == TurnStatus.far) R.string.identified_selfie_too_far else R.string.identified_selfie_too_close),color=colors.warning,fontSize=13.sp)
        }
    }
    if(f.dark) Text(stringResource(R.string.identified_selfie_low_light),color=Color.White,style=MaterialTheme.typography.bodySmall,fontSize=13.sp,textAlign=TextAlign.Center,
        modifier=Modifier.padding(top=8.dp).background(Color.Black.copy(alpha=.55f),RoundedCornerShape(16.dp)).padding(8.dp).testTag("camera-low-light"))
}

/** Permission actions remain outside any noninteractive overlay and can scroll at large fonts. */
@Composable
internal fun CameraProblemPresentation(
    permissionDenied: Boolean,
    onSettings: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(28.dp).heightIn(max=440.dp).verticalScroll(rememberScrollState())
        .background(Color.Black.copy(alpha=.95f),RoundedCornerShape(16.dp)).padding(20.dp).testTag("camera-error"),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text(stringResource(if(permissionDenied) R.string.identified_camera_denied_title else R.string.identified_camera_failed_title),
            color=Color.White,style=MaterialTheme.typography.titleLarge)
        Text(stringResource(if(permissionDenied) R.string.identified_camera_denied_body else R.string.identified_camera_failed_body),
            color=Color.White,textAlign=TextAlign.Center)
        if(permissionDenied) androidx.compose.material3.Button(onClick=onSettings) {
            Text(stringResource(R.string.identified_camera_denied_settings))
        }
        androidx.compose.material3.Button(onClick=onRetry) { Text(stringResource(R.string.identified_camera_retry)) }
    }
}

/** How far the asked-for turn has gone, 0 to 1, for the ring's tick marks. */
internal fun turnProgress(p: CameraPresentation): Float {
    val f = p.feedback
    val left = p.cue == TurnPhase.left
    return when {
        f.timed && left -> f.sweep / .4f
        f.timed -> (f.sweep - .55f) / .45f
        p.good -> p.turn
        else -> 0f
    }.coerceIn(0f, 1f)
}

/**
 * The hosted selfie viewfinder (`CaptureStage` inline on a phone): a square-cornered frame edge to
 * edge across the screen, square like the web's phone frame (a portrait camera fills it, trimmed
 * top and bottom), and no taller than the screen less 256dp.
 * A thin split ring over the picture, no mask unless the screen is lighting the face, and the
 * live instruction as a heading under the frame.
 */
@Composable
internal fun SelfieInlineStage(
    aspect: Float,
    feedback: CaptureFeedback,
    preview: @Composable BoxScope.() -> Unit,
) {
    val p = CameraPresentation(feedback)
    val colors = cameraStageColors()
    val fillLight = feedback.dark
    val done = feedback.phase == TurnPhase.done
    val ring = when {
        done -> colors.success
        p.good -> if (fillLight) colors.positive else Color.White.copy(alpha = .95f)
        else -> colors.warning
    }
    // The countdown sweep is drawn on the guide ring: fade the guide out as it starts.
    val guideAlpha by animateFloatAsState(if (feedback.countdown == null) 1f else 0f, tween(200), label = "guide")
    val maxHeight = cameraFrameMaxHeight()
    val tonal = MaterialTheme.colorScheme.surface
    Column(Modifier.fillMaxWidth()) {
        // Edge to edge: break out of the page's 24dp side padding so the frame spans the screen.
        BoxWithConstraints(Modifier.edgeToEdge(24.dp), contentAlignment = Alignment.Center) {
            val frameAspect = CaptureGeometry.selfieFrameAspect(aspect.toDouble()).toFloat()
            val width = maxWidth
            val height = minOf(width / frameAspect, maxHeight)
            val radius = min(width.value, height.value) * CaptureGeometry.ringFraction.toFloat()
            Box(
                Modifier.size(width, height)
                    .clipToBounds()
                    .background(if (fillLight) Color.White else tonal)
                    .testTag("identified-selfie-frame"),
            ) {
                preview()
                Canvas(Modifier.matchParentSize().testTag("camera-ring")) {
                    // One web viewBox unit: the frame is 300 units wide.
                    val unit = size.width / 300f
                    val r = min(size.width, size.height) * CaptureGeometry.ringFraction.toFloat()
                    val c = Offset(size.width / 2, size.height / 2)
                    if (fillLight) {
                        drawPath(
                            Path().apply {
                                fillType = PathFillType.EvenOdd
                                addRect(Rect(0f, 0f, size.width, size.height))
                                addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r))
                            },
                            Color.White,
                        )
                    }
                    val turning = p.cue == TurnPhase.left || p.cue == TurnPhase.right
                    val side = if (!turning) null else if (p.cue == TurnPhase.left) "left" else "right"
                    splitRing(c, r, ring.copy(alpha = ring.alpha * .6f * guideAlpha), 2 * unit, side)
                    if (turning) turnTicks(c, r, p.cue == TurnPhase.left, turnProgress(p), 2.4f * unit)
                    if (feedback.countdown != null)
                        drawArc(
                            (if (fillLight) colors.positive else Color.White).copy(alpha = .9f),
                            -90f,
                            360 * feedback.sweep.coerceIn(0f, 1f),
                            false,
                            Offset(c.x - r, c.y - r),
                            Size(r * 2, r * 2),
                            style = Stroke(3 * unit, cap = StrokeCap.Round),
                        )
                }
                if (feedback.countdown != null) {
                    val label = stringResource(R.string.identified_selfie_countdown, feedback.countdown)
                    Text(
                        "${feedback.countdown}",
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = .6f), blurRadius = 14f),
                        ),
                        modifier = Modifier.align(Alignment.TopCenter)
                            .offset(y = height / 2 + radius.dp + 22.dp)
                            .testTag("camera-countdown")
                            .semantics {
                                liveRegion = LiveRegionMode.Polite
                                contentDescription = label
                            },
                    )
                }
            }
        }
        if (!done) {
            Text(
                stringResource(feedback.hint),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Normal),
                color = if (p.reached) Color(LocalPalette.current.success) else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 20.dp).testTag("camera-hint").semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                stringResource(
                    when (feedback.phase) {
                        TurnPhase.left -> R.string.identified_selfie_detail_left
                        TurnPhase.right -> R.string.identified_selfie_detail_right
                        else -> R.string.identified_selfie_detail_center
                    }
                ),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (fillLight)
                Text(
                    stringResource(R.string.identified_selfie_low_light),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 20.dp, end = 20.dp).testTag("camera-low-light"),
                )
        }
    }
}


/** Widen past a parent's horizontal padding of [inset] on each side. */
internal fun Modifier.edgeToEdge(inset: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = (inset * 2).roundToPx()
    val wide = constraints.copy(
        minWidth = (constraints.minWidth + extra),
        maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth,
    )
    val placeable = measurable.measure(wide)
    layout(constraints.maxWidth, placeable.height) { placeable.place(-inset.roundToPx(), 0) }
}

/**
 * The web's `max(12rem, 100dvh - 16rem)`: the visible height less 256dp, never
 * under 192dp. Visible means the window without the system bars, because on
 * Android 15 and later `screenHeightDp` counts the bars in an edge-to-edge window.
 */
@Composable
internal fun cameraFrameMaxHeight(): androidx.compose.ui.unit.Dp {
    val density = LocalDensity.current
    val window = LocalView.current.rootView.height
    val bars = WindowInsets.safeDrawing
    val visible =
        if (window > 0) with(density) { (window - bars.getTop(density) - bars.getBottom(density)).toDp() }
        else LocalConfiguration.current.screenHeightDp.dp
    return (visible - 256.dp).coerceAtLeast(192.dp)
}
