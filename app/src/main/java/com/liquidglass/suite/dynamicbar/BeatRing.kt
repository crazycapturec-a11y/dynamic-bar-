package com.liquidglass.suite.dynamicbar

import android.graphics.Matrix
import android.graphics.SweepGradient
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.liquidglass.suite.ui.UiPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Screen on/off, so the island's moving parts stop while nobody can see them. */
object ScreenState {
    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on.asStateFlow()

    fun set(on: Boolean) {
        _on.value = on
    }
}

/**
 * A millisecond clock that advances on every frame while [active] and the
 * screen is on. It uses the raw frame clock, not Compose animations, so it
 * is not affected by Android's animation scale (Samsung power saving sets it
 * to 0, which froze the waveform), and it stops completely when not needed,
 * so nothing redraws in the background.
 *
 * Read `.value` inside draw or graphicsLayer blocks: only that layer redraws.
 */
@Composable
internal fun rememberFrameMillis(active: Boolean): State<Long> {
    val screenOn by ScreenState.on.collectAsState()
    val simple = UiPrefs.simple
    val clock = remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    val running = active && screenOn && !simple
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (true) {
            withFrameNanos { clock.longValue = SystemClock.uptimeMillis() }
        }
    }
    return clock
}

/** The rainbow used by the beat ring (closed loop, so the sweep has no seam). */
private val BeatColors = listOf(
    Color(0xFFFF2D55), Color(0xFFFF9500), Color(0xFFFFE620), Color(0xFF34C759),
    Color(0xFF00C7FF), Color(0xFF5E5CE6), Color(0xFFBF5AF2), Color(0xFFFF2D55),
).map { it.toArgb() }.toIntArray()

/**
 * Glow halo of the music beat ring, drawn just outside the island (put it
 * before the island's shadow and clip). A rainbow sweeps round the border
 * while each beat makes the glow swell and brighten.
 *
 * [strength] is 0..1 (fades the ring in and out), [clock] the frame clock,
 * [bpm] the song's tempo and [corner] the island's corner radius in px.
 */
internal fun Modifier.beatHalo(
    strength: () -> Float,
    clock: State<Long>,
    bpm: () -> Float,
    corner: () -> Float,
): Modifier = drawWithCache {
    val ring = RainbowRing(size)
    onDrawBehind {
        val s = strength()
        if (s <= 0.001f) return@onDrawBehind
        val ms = clock.value
        val beat = BeatPulse.level(ms, bpm())
        ring.rotate(BeatPulse.sweepDegrees(ms))
        val radius = corner()
        // Layered strokes stand in for a blur: thin and bright at the edge,
        // wide and faint further out. Each beat pushes them outwards.
        val swell = 0.7f + 0.55f * beat
        for ((width, alpha) in HaloLayers) {
            drawRoundRect(
                brush = ring.brush,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width.dp.toPx() * swell),
                alpha = (alpha * s * (0.5f + 0.5f * beat)).coerceIn(0f, 1f),
            )
        }
    }
}

/**
 * The inner part of the beat ring: a crisp rainbow rim and a soft coloured
 * glow along the inside edge, drawn over the island's content. Put it after
 * the island's clip.
 */
internal fun Modifier.beatRim(
    strength: () -> Float,
    clock: State<Long>,
    bpm: () -> Float,
    corner: () -> Float,
): Modifier = drawWithCache {
    val ring = RainbowRing(size)
    onDrawWithContent {
        drawContent()
        val s = strength()
        if (s <= 0.001f) return@onDrawWithContent
        val ms = clock.value
        val beat = BeatPulse.level(ms, bpm())
        ring.rotate(BeatPulse.sweepDegrees(ms))
        drawRim(ring.brush, s, beat, corner())
    }
}

private fun DrawScope.drawRim(brush: ShaderBrush, strength: Float, beat: Float, radius: Float) {
    val crisp = (1.4f + 1.1f * beat) * density
    val inset = crisp / 2f
    // Inner glow: a wide stroke on the edge; the clip keeps only its inside half.
    drawRoundRect(
        brush = brush,
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(10.dp.toPx() * (0.8f + 0.4f * beat)),
        alpha = (0.10f + 0.20f * beat) * strength,
    )
    drawRoundRect(
        brush = brush,
        topLeft = Offset(inset, inset),
        size = Size(size.width - crisp, size.height - crisp),
        cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f), (radius - inset).coerceAtLeast(0f)),
        style = Stroke(crisp),
        alpha = (0.75f + 0.25f * beat) * strength,
    )
}

/** Width in dp and opacity of each halo stroke. */
private val HaloLayers = listOf(3f to 0.9f, 7f to 0.38f, 12f to 0.17f, 18f to 0.07f)

/** A sweep-gradient rainbow centred on the island that can be turned cheaply. */
private class RainbowRing(size: Size) {
    private val cx = size.width / 2f
    private val cy = size.height / 2f
    private val shader = SweepGradient(cx, cy, BeatColors, null)
    private val matrix = Matrix()
    val brush = ShaderBrush(shader)

    fun rotate(degrees: Float) {
        matrix.setRotate(degrees, cx, cy)
        shader.setLocalMatrix(matrix)
    }
}
