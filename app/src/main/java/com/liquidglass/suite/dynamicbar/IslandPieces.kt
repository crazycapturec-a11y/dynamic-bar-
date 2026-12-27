package com.liquidglass.suite.dynamicbar

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.ui.PulsingDot
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.A11yTouchTarget
import com.liquidglass.suite.ui.a11ySlider
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin


// Drawing pieces of the island: glyphs, buttons, artwork, bars and the scrub
// bar. Split out of IslandUi.kt, which keeps the layouts.

private val Green = Color(0xFF30D158)
private val Red = Color(0xFFFF453A)
private val Amber = Color(0xFFFFB340)

/* ------------------------------------------------------------------ */
/* Pieces                                                              */
/* ------------------------------------------------------------------ */

internal enum class GlyphKind {
    Play,
    Pause,
    Next,
    Prev,
    Bolt,
    Clock,
    Answer,
    Decline,
    Bell,
    Torch,
    Shield,
    Headset,
    Battery,
    Key,
    Moon,
    /** AirPlay audio: two arcs over a triangle. */
    AirPlay,
    /** ☆ Favourite (outline) and ★ (filled, already liked). */
    Star,
    StarFilled,
    /** ✕ (timer cancel, like iPhone). */
    Close,
}

internal fun glyphAccessibilityLabel(kind: GlyphKind): String = when (kind) {
    GlyphKind.Prev -> "Previous"
    GlyphKind.Next -> "Next"
    GlyphKind.Play -> "Play"
    GlyphKind.Pause -> "Pause"
    GlyphKind.Answer -> "Answer call"
    GlyphKind.Decline -> "Decline call"
    GlyphKind.Close -> "Close"
    GlyphKind.AirPlay -> "Audio output"
    GlyphKind.Star, GlyphKind.StarFilled -> "Favourite"
    else -> kind.name
}

@Composable
internal fun Glyph(kind: GlyphKind, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.16f

        when (kind) {
            GlyphKind.Play -> {
                val path = Path().apply {
                    moveTo(pad, pad)
                    lineTo(w - pad, h / 2f)
                    lineTo(pad, h - pad)
                    close()
                }
                drawPath(path, color)
            }

            GlyphKind.Pause -> {
                val barWidth = w * 0.24f
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.24f, h * 0.18f),
                    size = Size(barWidth, h * 0.64f),
                    cornerRadius = CornerRadius(barWidth / 3f, barWidth / 3f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.52f, h * 0.18f),
                    size = Size(barWidth, h * 0.64f),
                    cornerRadius = CornerRadius(barWidth / 3f, barWidth / 3f),
                )
            }

            GlyphKind.Star, GlyphKind.StarFilled -> {
                val path = Path()
                val cx = w / 2f
                val cy = h * 0.53f
                val outer = w * 0.42f
                val inner = outer * 0.45f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outer else inner
                    val angle = Math.toRadians(-90.0 + i * 36.0)
                    val x = cx + (r * kotlin.math.cos(angle)).toFloat()
                    val y = cy + (r * kotlin.math.sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                if (kind == GlyphKind.StarFilled) {
                    drawPath(path, color)
                } else {
                    drawPath(
                        path,
                        color,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = w * 0.08f,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round,
                        ),
                    )
                }
            }

            GlyphKind.Next, GlyphKind.Prev -> {
                // iOS backward.fill / forward.fill: two solid triangles nose to tail.
                val forward = kind == GlyphKind.Next
                val height = h * 0.56f
                val top = (h - height) / 2f
                val bottom = top + height
                val tri = w * 0.40f
                val start = (w - tri * 2f) / 2f
                for (n in 0..1) {
                    val path = Path()
                    if (forward) {
                        val x = start + n * tri
                        path.moveTo(x, top)
                        path.lineTo(x + tri, h / 2f)
                        path.lineTo(x, bottom)
                    } else {
                        val x = w - start - n * tri
                        path.moveTo(x, top)
                        path.lineTo(x - tri, h / 2f)
                        path.lineTo(x, bottom)
                    }
                    path.close()
                    drawPath(path, color)
                }
            }

            GlyphKind.Bolt -> {
                val path = Path().apply {
                    moveTo(w * 0.57f, h * 0.06f)
                    lineTo(w * 0.22f, h * 0.57f)
                    lineTo(w * 0.46f, h * 0.57f)
                    lineTo(w * 0.40f, h * 0.95f)
                    lineTo(w * 0.79f, h * 0.40f)
                    lineTo(w * 0.53f, h * 0.40f)
                    close()
                }
                drawPath(path, color)
            }

            GlyphKind.Bell -> {
                val bell = Path().apply {
                    moveTo(w * 0.50f, h * 0.12f)
                    cubicTo(w * 0.28f, h * 0.12f, w * 0.26f, h * 0.36f, w * 0.26f, h * 0.56f)
                    cubicTo(w * 0.26f, h * 0.66f, w * 0.20f, h * 0.70f, w * 0.17f, h * 0.77f)
                    lineTo(w * 0.83f, h * 0.77f)
                    cubicTo(w * 0.80f, h * 0.70f, w * 0.74f, h * 0.66f, w * 0.74f, h * 0.56f)
                    cubicTo(w * 0.74f, h * 0.36f, w * 0.72f, h * 0.12f, w * 0.50f, h * 0.12f)
                    close()
                }
                drawPath(bell, color)
                drawCircle(color, radius = w * 0.075f, center = Offset(w * 0.50f, h * 0.88f))
            }

            GlyphKind.Torch -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.10f, h * 0.34f),
                    size = Size(w * 0.34f, h * 0.32f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                )
                val beam = Path().apply {
                    moveTo(w * 0.47f, h * 0.38f)
                    lineTo(w * 0.90f, h * 0.18f)
                    lineTo(w * 0.90f, h * 0.82f)
                    lineTo(w * 0.47f, h * 0.62f)
                    close()
                }
                drawPath(beam, color.copy(alpha = 0.55f))
            }

            GlyphKind.Shield -> {
                val shield = Path().apply {
                    moveTo(w * 0.50f, h * 0.08f)
                    lineTo(w * 0.84f, h * 0.24f)
                    lineTo(w * 0.84f, h * 0.52f)
                    cubicTo(w * 0.84f, h * 0.74f, w * 0.68f, h * 0.86f, w * 0.50f, h * 0.94f)
                    cubicTo(w * 0.32f, h * 0.86f, w * 0.16f, h * 0.74f, w * 0.16f, h * 0.52f)
                    lineTo(w * 0.16f, h * 0.24f)
                    close()
                }
                drawPath(shield, color)
            }

            GlyphKind.Headset -> {
                drawArc(
                    color = color,
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.12f),
                    size = Size(w * 0.64f, h * 0.64f),
                    style = Stroke(w * 0.11f, cap = StrokeCap.Round),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.12f, h * 0.52f),
                    size = Size(w * 0.18f, h * 0.30f),
                    cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.70f, h * 0.52f),
                    size = Size(w * 0.18f, h * 0.30f),
                    cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
                )
            }

            GlyphKind.Battery -> {
                val bodyWidth = w * 0.64f
                val bodyHeight = h * 0.38f
                val left = w * 0.10f
                val top = (h - bodyHeight) / 2f
                drawRoundRect(
                    color = color.copy(alpha = 0.6f),
                    topLeft = Offset(left, top),
                    size = Size(bodyWidth, bodyHeight),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = Stroke(w * 0.09f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left + w * 0.10f, top + h * 0.10f),
                    size = Size(bodyWidth * 0.26f, bodyHeight - h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left + bodyWidth + w * 0.03f, top + bodyHeight * 0.30f),
                    size = Size(w * 0.08f, bodyHeight * 0.40f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
                )
            }

            GlyphKind.Key -> {
                // A code box with three dots: "security code".
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.08f, h * 0.26f),
                    size = Size(w * 0.84f, h * 0.48f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                    style = Stroke(w * 0.09f),
                )
                for (i in 0..2) {
                    drawCircle(color, radius = w * 0.065f, center = Offset(w * (0.30f + i * 0.20f), h * 0.50f))
                }
            }

            GlyphKind.AirPlay -> {
                val stroke = Stroke(w * 0.085f, cap = StrokeCap.Round)
                val cx = w / 2f
                val cy = h * 0.46f
                drawArc(
                    color = color,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(cx - w * 0.40f, cy - w * 0.40f),
                    size = Size(w * 0.80f, w * 0.80f),
                    style = stroke,
                )
                drawArc(
                    color = color,
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = Offset(cx - w * 0.22f, cy - w * 0.22f),
                    size = Size(w * 0.44f, w * 0.44f),
                    style = stroke,
                )
                val triangle = Path().apply {
                    moveTo(cx, h * 0.58f)
                    lineTo(cx + w * 0.22f, h * 0.94f)
                    lineTo(cx - w * 0.22f, h * 0.94f)
                    close()
                }
                drawPath(triangle, color)
            }

            GlyphKind.Moon -> {
                // Crescent: a full disc with an offset disc cut away.
                val moon = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(w * 0.12f, h * 0.12f, w * 0.88f, h * 0.88f))
                }
                val cut = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(w * 0.36f, h * 0.02f, w * 1.02f, h * 0.68f))
                }
                drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moon, cut), color)
            }

            GlyphKind.Clock -> {
                drawCircle(color, radius = w * 0.42f, center = Offset(w / 2f, h / 2f), style = Stroke(w * 0.11f))
                drawLine(
                    color = color,
                    start = Offset(w / 2f, h / 2f),
                    end = Offset(w / 2f, h * 0.28f),
                    strokeWidth = w * 0.11f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(w / 2f, h / 2f),
                    end = Offset(w * 0.66f, h * 0.56f),
                    strokeWidth = w * 0.11f,
                    cap = StrokeCap.Round,
                )
            }

            GlyphKind.Close -> {
                val stroke = w * 0.11f
                val a = w * 0.3f
                val b = w * 0.7f
                drawLine(color, Offset(a, a), Offset(b, b), stroke, StrokeCap.Round)
                drawLine(color, Offset(b, a), Offset(a, b), stroke, StrokeCap.Round)
            }

            GlyphKind.Answer, GlyphKind.Decline -> {
                // Handset glyph, rotated for decline.
                val rotate = if (kind == GlyphKind.Decline) 135f else 0f
                rotate(rotate, pivot = Offset(w / 2f, h / 2f)) {
                    val path = Path().apply {
                        moveTo(w * 0.22f, h * 0.20f)
                        cubicTo(w * 0.30f, h * 0.16f, w * 0.40f, h * 0.24f, w * 0.44f, h * 0.36f)
                        cubicTo(w * 0.47f, h * 0.44f, w * 0.40f, h * 0.50f, w * 0.44f, h * 0.58f)
                        cubicTo(w * 0.50f, h * 0.70f, w * 0.62f, h * 0.80f, w * 0.74f, h * 0.82f)
                        cubicTo(w * 0.82f, h * 0.84f, w * 0.86f, h * 0.76f, w * 0.84f, h * 0.70f)
                        cubicTo(w * 0.82f, h * 0.64f, w * 0.72f, h * 0.62f, w * 0.66f, h * 0.60f)
                        cubicTo(w * 0.60f, h * 0.58f, w * 0.56f, h * 0.48f, w * 0.56f, h * 0.40f)
                        cubicTo(w * 0.56f, h * 0.30f, w * 0.46f, h * 0.22f, w * 0.36f, h * 0.22f)
                        close()
                    }
                    drawPath(path, color)
                }
            }
        }
    }
}

@Composable
internal fun RoundButton(
    kind: GlyphKind,
    diameter: Dp,
    background: Color,
    iconColor: Color = Color.White,
    label: String = glyphAccessibilityLabel(kind),
    onClick: () -> Unit,
) {
    AccessibleIconButton(
        label = label,
        visualSize = diameter,
        background = background,
        onClick = onClick,
    ) {
        Glyph(kind, iconColor, diameter * 0.46f)
    }
}

@Composable
internal fun Pill(text: String, onClick: () -> Unit) {
    AccessibleTextButton(
        label = if (text == "Open") "Open notification" else text,
        onClick = onClick,
        background = Color.White.copy(alpha = 0.14f),
    ) {
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Artwork(bitmap: ImageBitmap?, size: Dp, radius: Dp, description: String? = null) {
    val shape = RoundedCornerShape(radius)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape),
        )
    } else {
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2DE2C0), Color(0xFF5B8CFF), Color(0xFFB05BFF))
                    )
                )
        )
    }
}

@Composable
internal fun Bars(color: Color, count: Int, height: Dp, playing: Boolean) {
    // iOS's live waveform: every bar moves to its own rhythm (a mix of two
    // waves at different speeds), heights ease when playback pauses.
    val level by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 260f),
        label = "barsLevel",
    )
    // Frame clock: immune to Android's animation scale, idle when paused.
    val clock = rememberFrameMillis(active = playing || level > 0.001f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .height(height)
                    .graphicsLayer {
                        val wave = BarWave.height(BeatPulse.loop(clock.value, 4_000), index)
                        scaleY = 0.24f + 0.76f * wave * level
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

/** Pure height function for [Bars]: 0..1 for bar [index] at loop time [t] (0..1). */
internal object BarWave {
    // Whole numbers of cycles per 4 s loop, so the loop has no visible seam.
    private val slow = intArrayOf(5, 7, 6, 8, 5, 9)
    private val fast = intArrayOf(11, 13, 12, 10, 14, 11)

    fun height(t: Float, index: Int): Float {
        val i = index % slow.size
        val a = sin((t * slow[i] + index * 0.31f) * 2f * PI.toFloat())
        val b = sin((t * fast[i] + index * 0.17f) * 2f * PI.toFloat())
        return ((a * 0.6f + b * 0.4f) * 0.5f + 0.5f).coerceIn(0f, 1f)
    }
}

@Composable
internal fun ProgressBar(position: Long, duration: Long, color: Color) {
    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(3.dp)
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.16f),
            size = size,
            cornerRadius = radius,
        )
        drawRoundRect(
            color = color,
            size = Size(size.width * fraction, size.height),
            cornerRadius = radius,
        )
    }
}

@Composable
internal fun Bolt(color: Color, size: Dp, pulse: Boolean) {
    if (!pulse) {
        Glyph(GlyphKind.Bolt, color, size)
        return
    }
    val transition = rememberInfiniteTransition(label = "bolt")
    val pulseScale by transition.animateFloat(
        0.82f,
        1.14f,
        infiniteRepeatable(tween(620, easing = LinearEasing), RepeatMode.Reverse),
        label = "boltScale",
    )
    Glyph(GlyphKind.Bolt, color, size, Modifier.scale(pulseScale))
}

/** Green when healthy or full, amber in the middle, red when nearly empty. */
internal fun chargeColor(percent: Int, full: Boolean): Color = when {
    full -> Green
    percent <= 20 -> Red
    percent < 50 -> Amber
    else -> Green
}


/** A progress bar you can drag to seek; the bar jumps to where your finger is. */
@Composable
internal fun ScrubBar(position: Long, duration: Long, color: Color, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val live = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val fraction = dragging ?: live

    Box(
        Modifier
            .fillMaxWidth()
            .height(A11yTouchTarget)
            .a11ySlider("Playback position", fraction, { next ->
                if (duration > 0) onSeek((duration * next).toLong())
            })
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        val target = dragging
                        if (target != null && duration > 0) onSeek((duration * target).toLong())
                        dragging = null
                    },
                    onDragCancel = { dragging = null },
                ) { change, _ ->
                    dragging = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    change.consume()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.16f),
                size = size,
                cornerRadius = radius,
            )
            drawRoundRect(
                color = color,
                size = Size(size.width * fraction, size.height),
                cornerRadius = radius,
            )
            if (dragging != null) {
                drawCircle(
                    color = color,
                    radius = size.height * 1.7f,
                    center = Offset(size.width * fraction, size.height / 2f),
                )
            }
        }
    }
}

