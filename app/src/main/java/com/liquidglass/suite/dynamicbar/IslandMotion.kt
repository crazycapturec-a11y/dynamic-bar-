package com.liquidglass.suite.dynamicbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.liquidglass.suite.ui.motionBlur

// Motion and animated glyphs for the island, tuned to feel like the iOS
// Dynamic Island: soft, slightly bouncy springs, content that blooms out of the
// camera, a bell that rings, a lock that pops open, a battery that fills.

/** A fixed duration scaled by the Animations speed. */
internal fun islandMs(ms: Int): Int = (ms / MotionSpeed.factor(IslandPrefs.motionSpeed.value)).toInt()

internal val IosOrange = Color(0xFFFF9F0A)
internal val IosGreen = Color(0xFF30D158)
internal val IosRed = Color(0xFFFF453A)

/** Scales its content in from small with an overshoot, the first time it appears. */
@Composable
internal fun PopIn(
    modifier: Modifier = Modifier,
    delayMs: Long = 0L,
    from: Float = 0.45f,
    content: @Composable () -> Unit,
) {
    // Frame clock, not Compose's animation clock: Android's animator duration
    // scale cannot skip this (see FrameAnimatable).
    val scale = rememberFrameAnimatable(from)
    // Style and speed are read here (not in a helper) so the spec is the one
    // that is current when this content appears.
    val motionStyle by IslandPrefs.motionStyle.collectAsState()
    val motionSpeed by IslandPrefs.motionSpeed.collectAsState()
    val spec = remember(motionStyle, motionSpeed) {
        islandSpringSpec(motionStyle, motionSpeed, 0.52f, 420f)
    }
    LaunchedEffect(Unit) {
        if (delayMs > 0) delay(delayMs)
        scale.springTo(1f, spec.damping, spec.stiffness, rest = 0.002f, restVelocity = 0.02f)
    }
    Box(
        modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            val shown = ((scale.value - from) / (1f - from)).coerceIn(0f, 1f)
            alpha = shown
            motionBlur(1f - shown, 8.dp)
        },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * iOS card content: each line rises a few points and fades in, one after
 * another ([index] × 55 ms), riding the end of the island's opening spring.
 */
@Composable
internal fun StaggerIn(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = rememberFrameAnimatable(0f)
    val motionStyle by IslandPrefs.motionStyle.collectAsState()
    val motionSpeed by IslandPrefs.motionSpeed.collectAsState()
    val spec = remember(motionStyle, motionSpeed) {
        islandSpringSpec(motionStyle, motionSpeed, 0.8f, 340f)
    }
    LaunchedEffect(Unit) {
        delay(islandMs(70 + 55 * index).toLong())
        progress.springTo(1f, spec.damping, spec.stiffness, rest = 0.002f, restVelocity = 0.02f)
    }
    Box(
        modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            motionBlur(1f - p, 7.dp)
            translationY = (1f - p) * 9.dp.toPx()
            val s = 0.95f + 0.05f * p
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(0f, 0.5f)
        },
    ) { content() }
}

/**
 * The ringer bell. It swings like a struck bell; for silent a slash is drawn
 * across it afterwards, for vibrate it buzzes side to side.
 */
@Composable
internal fun RingingBell(color: Color, mode: BellMode, size: Dp) {
    val swing = remember { Animatable(0f) }
    val buzz = remember { Animatable(0f) }
    val slash = remember { Animatable(0f) }
    LaunchedEffect(mode) {
        swing.snapTo(0f)
        slash.snapTo(0f)
        when (mode) {
            BellMode.Vibrate -> {
                repeat(7) { i -> buzz.animateTo(if (i % 2 == 0) 1f else -1f, tween(45)) }
                buzz.animateTo(0f, tween(60))
            }

            else -> {
                for (angle in listOf(-26f, 22f, -17f, 12f, -7f, 3f, 0f)) {
                    swing.animateTo(angle, tween(85, easing = FastOutSlowInEasing))
                }
                if (mode == BellMode.Silent) slash.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
        }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Glyph(
            GlyphKind.Bell,
            color,
            size,
            Modifier.graphicsLayer {
                rotationZ = swing.value
                translationX = buzz.value * 2.2f * density
                transformOrigin = TransformOrigin(0.5f, 0.12f)
            },
        )
        if (mode == BellMode.Silent) {
            Canvas(Modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                val start = Offset(w * 0.16f, h * 0.10f)
                val end = Offset(w * 0.86f, h * 0.92f)
                val tip = Offset(start.x + (end.x - start.x) * slash.value, start.y + (end.y - start.y) * slash.value)
                if (slash.value > 0f) {
                    // A black cut first, so the slash reads on top of the bell.
                    drawLine(Color.Black, start, tip, strokeWidth = w * 0.22f, cap = StrokeCap.Round)
                    drawLine(color, start, tip, strokeWidth = w * 0.10f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

internal enum class BellMode { Ring, Vibrate, Silent }

internal fun bellMode(title: String): BellMode = when {
    title.contains("silent", ignoreCase = true) -> BellMode.Silent
    title.contains("vibrat", ignoreCase = true) -> BellMode.Vibrate
    else -> BellMode.Ring
}

/**
 * Padlock that springs open: the shackle lifts and swings off its right leg
 * with a little bounce, the way the lock beside the iPhone camera opens.
 */
@Composable
internal fun SpringLock(open: Boolean, color: Color, size: Dp) {
    val progress = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) {
        progress.animateTo(if (open) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = 260f))
    }
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = progress.value
        val stroke = w * 0.12f
        val legLeft = w * 0.33f
        val legRight = w * 0.67f
        val bodyTop = h * 0.46f

        translate(top = -h * 0.13f * p) {
            rotate(degrees = -24f * p, pivot = Offset(legLeft, bodyTop)) {
                val shackle = Path().apply {
                    moveTo(legLeft, bodyTop + h * 0.04f)
                    lineTo(legLeft, h * 0.30f)
                    arcTo(Rect(legLeft, h * 0.12f, legRight, h * 0.48f), 180f, 180f, false)
                    lineTo(legRight, bodyTop + h * 0.04f - h * 0.10f * p)
                }
                drawPath(shackle, color, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.17f, bodyTop),
            size = Size(w * 0.66f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        )
    }
}

/** Battery outline whose fill slides up to [percent] when it appears. */
@Composable
internal fun FillingBattery(percent: Int, color: Color, height: Dp, bolt: Boolean) {
    val fill = remember { Animatable(0f) }
    LaunchedEffect(percent) {
        fill.animateTo(percent.coerceIn(0, 100) / 100f, spring(dampingRatio = 0.85f, stiffness = 90f))
    }
    Box(Modifier.width(height * 2.05f).height(height), contentAlignment = Alignment.Center) {
        Canvas(Modifier.width(height * 2.05f).height(height)) {
            val w = this.size.width
            val h = this.size.height
            val nub = w * 0.07f
            val bodyW = w - nub - w * 0.02f
            val r = h * 0.30f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.32f),
                size = Size(bodyW, h),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(h * 0.09f),
            )
            val inset = h * 0.16f
            val inner = bodyW - inset * 2
            drawRoundRect(
                color = color,
                topLeft = Offset(inset, inset),
                size = Size((inner * fill.value).coerceAtLeast(h * 0.12f), h - inset * 2),
                cornerRadius = CornerRadius(r * 0.55f, r * 0.55f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.32f),
                topLeft = Offset(bodyW + w * 0.02f, h * 0.32f),
                size = Size(nub, h * 0.36f),
                cornerRadius = CornerRadius(nub / 2f, nub / 2f),
            )
        }
        if (bolt) Glyph(GlyphKind.Bolt, Color.White, height * 0.8f)
    }
}

/** Countdown ring: the coloured arc is the time left, like the iOS timer. */
@Composable
internal fun TimerRing(remainingFraction: Float, color: Color, size: Dp) {
    val sweep by animateFloatAsState(
        remainingFraction.coerceIn(0f, 1f) * 360f,
        tween(260),
        label = "timerRing",
    )
    Canvas(Modifier.size(size)) {
        val stroke = this.size.width * 0.17f
        val inset = stroke / 2f
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(color.copy(alpha = 0.28f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(
            color, -90f, sweep, false, Offset(inset, inset), arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * Music waveform: every bar moves on its own rhythm so it looks alive rather
 * than a single sine wave, and settles low when paused.
 */
@Composable
internal fun Waveform(color: Color, count: Int, height: Dp, playing: Boolean) {
    val periods = remember(count) { List(count) { i -> 330 + (i * 137) % 260 } }
    val activity by animateFloatAsState(if (playing) 1f else 0f, tween(380), label = "waveActivity")
    // Frame clock instead of infinite transitions: keeps moving when Android's
    // animation scale is 0, and stops completely once paused (no redraws).
    val clock = rememberFrameMillis(active = playing || activity > 0.001f)
    val brush = remember(color) { Brush.verticalGradient(listOf(color, color.copy(alpha = 0.72f))) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.2.dp),
    ) {
        periods.forEachIndexed { i, period ->
            val low = 0.22f + (i % 3) * 0.12f
            val high = 1f - (i % 2) * 0.18f
            Canvas(Modifier.width(2.6.dp).height(height)) {
                val swing = BeatPulse.pingPong(clock.value + i * 97L, period)
                val level = low + (high - low) * swing
                val factor = 0.24f + (level - 0.24f) * activity
                val barH = this.size.height * factor
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(0f, (this.size.height - barH) / 2f),
                    size = Size(this.size.width, barH),
                    cornerRadius = CornerRadius(this.size.width / 2f, this.size.width / 2f),
                )
            }
        }
    }
}

/** Shakes [shake] side to side, decaying, like an iOS alarm or a wrong passcode. */
internal suspend fun shakeOnce(shake: Animatable<Float, AnimationVector1D>, amplitudePx: Float) {
    for (f in listOf(1f, -0.85f, 0.7f, -0.55f, 0.4f, -0.25f, 0.1f, 0f)) {
        shake.animateTo(amplitudePx * f, tween(55))
    }
}

/**
 * The detached bubble and the "gooey" neck that joins it to the island while
 * it splits off or merges back, like two drops of ink.
 *
 * [islandRight] and [centerX] are in px inside this draw scope; [radius] is the
 * bubble radius and [restingHalf] half the island height.
 */
internal fun DrawScope.drawGooeyBubble(
    islandRight: Float,
    centerX: Float,
    centerY: Float,
    radius: Float,
    restingHalf: Float,
    neckReach: Float,
) {
    drawCircle(Color.Black, radius, Offset(centerX, centerY))
    val gap = centerX - radius - islandRight
    if (gap >= neckReach) return
    // 1 while touching, 0 when the neck snaps.
    val waist = (1f - gap.coerceAtLeast(0f) / neckReach).coerceIn(0f, 1f)
    if (waist <= 0.02f) return
    val x0 = islandRight - restingHalf * 0.8f
    val x1 = centerX
    val h0 = restingHalf * 0.86f
    val h1 = radius * 0.86f
    val xm = (islandRight + (centerX - radius)) / 2f
    val wh = (minOf(h0, h1) * (0.15f + 0.85f * waist * waist)).coerceAtLeast(0.5f)
    val neck = Path().apply {
        moveTo(x0, centerY - h0)
        cubicTo(x0 + (xm - x0) * 0.6f, centerY - h0, xm - (xm - x0) * 0.35f, centerY - wh, xm, centerY - wh)
        cubicTo(xm + (x1 - xm) * 0.35f, centerY - wh, x1 - (x1 - xm) * 0.6f, centerY - h1, x1, centerY - h1)
        lineTo(x1, centerY + h1)
        cubicTo(x1 - (x1 - xm) * 0.6f, centerY + h1, xm + (x1 - xm) * 0.35f, centerY + wh, xm, centerY + wh)
        cubicTo(xm - (xm - x0) * 0.35f, centerY + wh, x0 + (xm - x0) * 0.6f, centerY + h0, x0, centerY + h0)
        close()
    }
    drawPath(neck, Color.Black)
}
