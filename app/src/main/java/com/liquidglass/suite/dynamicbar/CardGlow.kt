package com.liquidglass.suite.dynamicbar

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Settings → Open island look → Glow: the open island stays black like the
// iPhone, with a soft light round its edge in the App style colours (Neon blue
// and purple, Aurora teal and pink, HUD cyan and green) that slowly turns.

/** One full turn of the glow's colours, in ms. */
private const val GLOW_TURN_MS = 7_000L

private fun glowBrush(a: Color, b: Color, width: Float, height: Float, clock: Long): Brush {
    val angle = (clock % GLOW_TURN_MS) / GLOW_TURN_MS.toFloat() * 2f * PI.toFloat()
    val cx = width / 2f
    val cy = height / 2f
    val dx = cos(angle) * width / 2f
    val dy = sin(angle) * height / 2f
    return Brush.linearGradient(listOf(a, b, a), start = Offset(cx - dx, cy - dy), end = Offset(cx + dx, cy + dy))
}

/** The soft light outside the card. Put it before the island's clip. */
internal fun Modifier.cardHalo(
    strength: () -> Float,
    colors: () -> Pair<Color, Color>,
    corner: () -> Float,
    clock: State<Long>,
): Modifier = drawWithCache {
    onDrawBehind {
        val s = strength()
        if (s <= 0.001f) return@onDrawBehind
        val (a, b) = colors()
        val brush = glowBrush(a, b, size.width, size.height, clock.value)
        val radius = corner()
        for ((width, alpha) in HaloLayers) {
            drawRoundRect(
                brush = brush,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width.dp.toPx()),
                alpha = (alpha * s).coerceIn(0f, 1f),
            )
        }
    }
}

/** A faint coloured light inside the top of the card and a bright rim. Put it after the clip. */
internal fun Modifier.cardRim(
    strength: () -> Float,
    colors: () -> Pair<Color, Color>,
    corner: () -> Float,
    clock: State<Long>,
): Modifier = drawWithCache {
    onDrawWithContent {
        val s = strength()
        if (s > 0.001f) {
            val (a, b) = colors()
            drawRect(
                Brush.verticalGradient(
                    0f to a.copy(alpha = 0.16f * s),
                    0.45f to b.copy(alpha = 0.04f * s),
                    1f to Color.Transparent,
                )
            )
        }
        drawContent()
        if (s <= 0.001f) return@onDrawWithContent
        val (a, b) = colors()
        val brush = glowBrush(a, b, size.width, size.height, clock.value)
        val radius = corner()
        val inset = 0.75.dp.toPx()
        val rimSize = Size(size.width - inset * 2, size.height - inset * 2)
        val rimCorner = CornerRadius((radius - inset).coerceAtLeast(0f))
        drawRoundRect(brush, Offset(inset, inset), rimSize, rimCorner, style = Stroke(6.dp.toPx()), alpha = 0.12f * s)
        drawRoundRect(brush, Offset(inset, inset), rimSize, rimCorner, style = Stroke(1.4.dp.toPx()), alpha = 0.85f * s)
    }
}

// Stroke width (dp, half outside the card) to opacity: soft, standing in for a blur.
private val HaloLayers = listOf(3f to 0.42f, 8f to 0.2f, 14f to 0.09f, 20f to 0.04f)
