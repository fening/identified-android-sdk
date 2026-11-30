package cc.identified.sdk.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import cc.identified.sdk.Palette
import kotlin.math.cos
import kotlin.math.sin

/*
 * Tokens and shapes of the redesigned hosted flow: white pages, tonal cards, one olive accent and
 * a single soft shape for every wait. Default-palette tones come from the web's CSS variables; a
 * host palette falls back to its own colours.
 */

private val defaultCanvas: Boolean
    @Composable get() = LocalPalette.current.background == Palette.Light.background

/** Cards and list rows: twice the field radius, as the web's 16dp against 8dp. */
@Composable
internal fun cardShape(): RoundedCornerShape =
    RoundedCornerShape((LocalAppearance.current.cornerRadius.coerceAtLeast(0f) * 2).dp)

/** Empty progress segments and badges (`--sunk`). */
@Composable
internal fun sunkTone(): Color =
    if (defaultCanvas) Color(0xFFEDEDED) else MaterialTheme.colorScheme.outline

/** Fine print and loader sub-lines (`--faint`). */
@Composable
internal fun faintTone(): Color =
    if (defaultCanvas) Color(0xFF8E8F90) else MaterialTheme.colorScheme.onSurfaceVariant

/** A selected row or a positive badge. */
@Composable
internal fun accentSoft(): Color =
    if (defaultCanvas) Color(0xFFEEF3E6) else MaterialTheme.colorScheme.primary.copy(alpha = .18f)

/** The wash behind illustrations. */
@Composable
internal fun heroWash(): Color =
    if (defaultCanvas) Color(0xFFF0F3EA) else MaterialTheme.colorScheme.surface

/** Preview outlines and frame labels. */
@Composable
internal fun infoTone(): Color = if (defaultCanvas) Color(0xFF1A62D2) else Color(0xFF9DB9F2)

/** The loader's soft olive, or the host's accent. */
@Composable
internal fun blobTone(): Color =
    if (LocalPalette.current.accent == Palette.Light.accent) Color(0xFF7C9A52)
    else MaterialTheme.colorScheme.primary

/** Whether the system asks for reduced motion (animator duration scale of zero). */
@Composable
internal fun reducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return runCatching {
            android.provider.Settings.Global.getFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }
        .getOrDefault(false)
}

/** `@keyframes morph` from the web: four CSS border-radius sets over 3.2 s. */
internal object MorphKeyframes {
    const val DURATION_MS = 3200

    /** Horizontal then vertical radii, clockwise from the top left, as fractions. */
    private val radii =
        listOf(
            floatArrayOf(.50f, .50f, .50f, .50f, .50f, .50f, .50f, .50f),
            floatArrayOf(.38f, .62f, .58f, .42f, .46f, .38f, .62f, .54f),
            floatArrayOf(.30f, .30f, .46f, .46f, .34f, .34f, .60f, .60f),
            floatArrayOf(.58f, .42f, .36f, .64f, .52f, .60f, .40f, .48f),
            floatArrayOf(.50f, .50f, .50f, .50f, .50f, .50f, .50f, .50f),
        )
    private val rotations = floatArrayOf(0f, 45f, 108f, 200f, 360f)
    private val scales = floatArrayOf(1f, .95f, 1.04f, .97f, 1f)

    internal class Frame(val radii: FloatArray, val rotation: Float, val scale: Float)

    /** [progress] runs from 0 to 1 over one cycle. */
    fun frame(progress: Float): Frame {
        val phase = (progress.coerceIn(0f, 1f) * 4f).coerceAtMost(3.9999f)
        val index = phase.toInt()
        val local = phase - index
        // CSS `ease-in-out` per segment.
        val t = local * local * (3 - 2 * local)
        fun mix(a: Float, b: Float) = a + (b - a) * t
        return Frame(
            FloatArray(8) { mix(radii[index][it], radii[index + 1][it]) },
            mix(rotations[index], rotations[index + 1]),
            mix(scales[index], scales[index + 1]),
        )
    }

    /** A rectangle with CSS-style elliptical corners. */
    fun path(radii: FloatArray, size: Size): Path {
        val w = size.width
        val h = size.height
        val k = .5523f
        val tlx = radii[0] * w
        val trx = radii[1] * w
        val brx = radii[2] * w
        val blx = radii[3] * w
        val tly = radii[4] * h
        val try_ = radii[5] * h
        val bry = radii[6] * h
        val bly = radii[7] * h
        return Path().apply {
            moveTo(tlx, 0f)
            lineTo(w - trx, 0f)
            cubicTo(w - trx * (1 - k), 0f, w, try_ * (1 - k), w, try_)
            lineTo(w, h - bry)
            cubicTo(w, h - bry * (1 - k), w - brx * (1 - k), h, w - brx, h)
            lineTo(blx, h)
            cubicTo(blx * (1 - k), h, 0f, h - bly * (1 - k), 0f, h - bly)
            lineTo(0f, tly)
            cubicTo(0f, tly * (1 - k), tlx * (1 - k), 0f, tlx, 0f)
            close()
        }
    }
}

/** The one loader in the flow: a soft olive shape that slowly morphs and turns. */
@Composable
internal fun MorphingShape(modifier: Modifier = Modifier) {
    val color = blobTone()
    if (reducedMotion()) {
        Canvas(modifier.clearAndSetSemantics {}) { drawCircle(color) }
        return
    }
    val progress by
        rememberInfiniteTransition(label = "morph")
            .animateFloat(
                0f,
                1f,
                infiniteRepeatable(tween(MorphKeyframes.DURATION_MS, easing = LinearEasing), RepeatMode.Restart),
                label = "morph-progress",
            )
    Canvas(modifier.clearAndSetSemantics {}) {
        val frame = MorphKeyframes.frame(progress)
        rotate(frame.rotation) {
            scale(frame.scale) { drawPath(MorphKeyframes.path(frame.radii, size), color) }
        }
    }
}

/**
 * The selfie ring as four arcs with gaps at the diagonals. [hiding] ("left" or "right") drops that
 * side's arc while its tick marks are shown.
 */
internal fun DrawScope.splitRing(
    center: Offset,
    radius: Float,
    color: Color,
    width: Float,
    hiding: String?,
) {
    // Degrees clockwise from three o'clock: right, bottom, left, top.
    listOf("right" to 0f, "bottom" to 90f, "left" to 180f, "top" to 270f).forEach { (side, middle) ->
        if (side == hiding) return@forEach
        drawArc(
            color,
            startAngle = middle - 34f,
            sweepAngle = 68f,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }
}

/** 22 tick marks across the turning side, filled top to bottom as [progress] grows. */
internal fun DrawScope.turnTicks(center: Offset, radius: Float, left: Boolean, progress: Float) {
    val count = 22
    for (index in 0 until count) {
        val fraction = index / (count - 1f)
        val angle = Math.toRadians((-37.0 + 74.0 * fraction))
        val x = cos(angle).toFloat() * if (left) -1f else 1f
        val y = sin(angle).toFloat()
        val filled = progress > 0f && fraction <= progress
        drawLine(
            Color.White.copy(alpha = if (filled) 1f else .4f),
            Offset(center.x + x * radius * .93f, center.y + y * radius * .93f),
            Offset(center.x + x * radius * 1.07f, center.y + y * radius * 1.07f),
            2.4.dp.toPx(),
            androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}

/** The four corners of the card guide, as the web's frame draws them. */
internal fun DrawScope.cornerBrackets(rect: Rect, color: Color, width: Float) {
    val l = minOf(24.dp.toPx(), rect.width / 3, rect.height / 3)
    val r = minOf(10.dp.toPx(), l)
    val path =
        Path().apply {
            moveTo(rect.left, rect.top + l)
            lineTo(rect.left, rect.top + r)
            quadraticTo(rect.left, rect.top, rect.left + r, rect.top)
            lineTo(rect.left + l, rect.top)
            moveTo(rect.right - l, rect.top)
            lineTo(rect.right - r, rect.top)
            quadraticTo(rect.right, rect.top, rect.right, rect.top + r)
            lineTo(rect.right, rect.top + l)
            moveTo(rect.right, rect.bottom - l)
            lineTo(rect.right, rect.bottom - r)
            quadraticTo(rect.right, rect.bottom, rect.right - r, rect.bottom)
            lineTo(rect.right - l, rect.bottom)
            moveTo(rect.left + l, rect.bottom)
            lineTo(rect.left + r, rect.bottom)
            quadraticTo(rect.left, rect.bottom, rect.left, rect.bottom - r)
            lineTo(rect.left, rect.bottom - l)
        }
    drawPath(path, color, style = Stroke(width, cap = androidx.compose.ui.graphics.StrokeCap.Round))
}

/** The selfie brief's face: a head and shoulders inside a dashed accent ring on a soft wash. */
@Composable
internal fun FaceOutlineArt(modifier: Modifier = Modifier) {
    val wash = heroWash()
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.background
    Canvas(modifier.clearAndSetSemantics {}) {
        val u = minOf(size.width / 200f, size.height / 170f)
        val ox = (size.width - 200f * u) / 2
        val oy = (size.height - 170f * u) / 2
        fun o(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        drawCircle(wash, 76f * u, o(100f, 86f))
        drawCircle(
            accent.copy(alpha = .55f),
            64f * u,
            o(100f, 86f),
            style =
                Stroke(
                    2f * u,
                    pathEffect =
                        androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3f * u, 7f * u)),
                ),
        )
        val head = Rect(o(68f, 36f), Size(64f * u, 80f * u))
        drawOval(paper, head.topLeft, head.size)
        drawOval(ink, head.topLeft, head.size, style = Stroke(2.5f * u))
        val shoulders =
            Path().apply {
                moveTo(o(62f, 152f).x, o(62f, 152f).y)
                quadraticTo(o(100f, 108f).x, o(100f, 108f).y, o(138f, 152f).x, o(138f, 152f).y)
            }
        drawPath(shoulders, ink, style = Stroke(2.5f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}
