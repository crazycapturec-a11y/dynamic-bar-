package com.liquidglass.suite.dynamicbar

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// The edge of a notification in the island (Settings → Dynamic Island →
// Notifications → Notification outline).
//  Glow:  a soft halo and rim in the app's own colour (WhatsApp green,
//         Instagram pink, …) around the black island.
//  Glass: a thin frosted rim, bright along the top like light on glass.

/** Lavender used when the app icon has no clear colour (and in previews). */
internal val NoticeFallbackColor = Color(0xFFB79CF5)

/** The app icon's most vivid colour, lifted to read on black. */
internal fun noticeAccent(icon: ImageBitmap?): Color {
    if (icon == null) return NoticeFallbackColor
    val accent = runCatching { ArtworkColor.accent(icon.asAndroidBitmap()) }.getOrDefault(ArtworkColor.FALLBACK)
    return if (accent == ArtworkColor.FALLBACK) NoticeFallbackColor else Color(accent)
}

/** Wide, faint strokes outside the island: the glow. Put it before the island's clip. */
internal fun Modifier.noticeHalo(strength: () -> Float, color: () -> Color, corner: () -> Float): Modifier =
    drawWithCache {
        onDrawBehind {
            val s = strength()
            if (s <= 0.001f) return@onDrawBehind
            val c = color()
            val radius = corner()
            for ((width, alpha) in GlowLayers) {
                drawRoundRect(
                    color = c,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width.dp.toPx()),
                    alpha = (alpha * s).coerceIn(0f, 1f),
                )
            }
        }
    }

/** The crisp rim drawn over the island's edge. Put it after the island's clip. */
internal fun Modifier.noticeRim(strength: () -> Float, glass: () -> Boolean, color: () -> Color, corner: () -> Float): Modifier =
    drawWithCache {
        val glassBrush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.62f), Color(0xFFC9B8FF).copy(alpha = 0.34f), Color.White.copy(alpha = 0.22f)),
            startY = 0f,
            endY = size.height,
        )
        onDrawWithContent {
            drawContent()
            val s = strength()
            if (s <= 0.001f) return@onDrawWithContent
            val radius = corner()
            val inset = 0.75.dp.toPx()
            val rimSize = Size(size.width - inset * 2, size.height - inset * 2)
            val rimCorner = CornerRadius((radius - inset).coerceAtLeast(0f))
            if (glass()) {
                drawRoundRect(
                    brush = glassBrush,
                    topLeft = Offset(inset, inset),
                    size = rimSize,
                    cornerRadius = rimCorner,
                    style = Stroke(1.5.dp.toPx()),
                    alpha = s,
                )
            } else {
                val c = color()
                // Coloured light just inside the edge, then the rim itself.
                drawRoundRect(
                    color = c,
                    topLeft = Offset(inset, inset),
                    size = rimSize,
                    cornerRadius = rimCorner,
                    style = Stroke(5.dp.toPx()),
                    alpha = 0.16f * s,
                )
                drawRoundRect(
                    color = c,
                    topLeft = Offset(inset, inset),
                    size = rimSize,
                    cornerRadius = rimCorner,
                    style = Stroke(1.6.dp.toPx()),
                    alpha = 0.9f * s,
                )
            }
        }
    }

// Stroke width (dp, half of it outside the island) to opacity: thin and bright
// at the edge, wide and faint further out, standing in for a blur.
private val GlowLayers = listOf(3f to 0.55f, 7f to 0.26f, 12f to 0.12f, 17f to 0.05f)
