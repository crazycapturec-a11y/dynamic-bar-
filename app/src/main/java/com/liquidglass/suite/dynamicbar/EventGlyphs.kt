package com.liquidglass.suite.dynamicbar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** More island symbols, drawn in code (our own shapes, not Apple's). */
internal enum class EventIcon {
    Hotspot, Bluetooth, Watch, Card, Check, Location, Mic, MicOff, Speaker,
    RecordDot, Car, Scooter, Plane, Bag, Share, Wireless, Home, Flag, Sun,
}

@Composable
internal fun EventGlyph(kind: EventIcon, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawEvent(kind, color) }
}

private fun DrawScope.drawEvent(kind: EventIcon, color: Color) {
    val w = size.width
    val h = size.height
    val line = w * 0.1f
    val stroke = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (kind) {
        EventIcon.Hotspot -> {
            drawCircle(color, w * 0.09f, Offset(w / 2f, h / 2f))
            for (i in 1..2) {
                val r = w * (0.2f + 0.17f * i)
                val tl = Offset(w / 2f - r, h / 2f - r)
                drawArc(color, 140f, 80f, false, tl, Size(r * 2, r * 2), style = stroke)
                drawArc(color, -40f, 80f, false, tl, Size(r * 2, r * 2), style = stroke)
            }
        }

        EventIcon.Bluetooth -> {
            val p = Path().apply {
                moveTo(w * 0.28f, h * 0.3f)
                lineTo(w * 0.7f, h * 0.68f)
                lineTo(w * 0.5f, h * 0.88f)
                lineTo(w * 0.5f, h * 0.12f)
                lineTo(w * 0.7f, h * 0.32f)
                lineTo(w * 0.28f, h * 0.7f)
            }
            drawPath(p, color, style = stroke)
        }

        EventIcon.Watch -> {
            drawRoundRect(color, Offset(w * 0.34f, h * 0.06f), Size(w * 0.32f, h * 0.2f), CornerRadius(w * 0.06f))
            drawRoundRect(color, Offset(w * 0.34f, h * 0.74f), Size(w * 0.32f, h * 0.2f), CornerRadius(w * 0.06f))
            drawRoundRect(color, Offset(w * 0.24f, h * 0.22f), Size(w * 0.52f, h * 0.56f), CornerRadius(w * 0.14f), style = stroke)
            drawLine(color, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.38f), line * 0.8f, StrokeCap.Round)
            drawLine(color, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.6f, h * 0.55f), line * 0.8f, StrokeCap.Round)
        }

        EventIcon.Card -> {
            drawRoundRect(color, Offset(w * 0.08f, h * 0.22f), Size(w * 0.84f, h * 0.56f), CornerRadius(w * 0.1f), style = stroke)
            drawLine(color, Offset(w * 0.1f, h * 0.4f), Offset(w * 0.9f, h * 0.4f), line * 1.3f)
            drawLine(color, Offset(w * 0.2f, h * 0.62f), Offset(w * 0.42f, h * 0.62f), line, StrokeCap.Round)
        }

        EventIcon.Check -> {
            val p = Path().apply {
                moveTo(w * 0.2f, h * 0.52f)
                lineTo(w * 0.42f, h * 0.74f)
                lineTo(w * 0.82f, h * 0.28f)
            }
            drawPath(p, color, style = Stroke(w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        EventIcon.Location -> {
            val r = w * 0.27f
            val c = Offset(w / 2f, h * 0.38f)
            val p = Path().apply {
                moveTo(c.x - r * 0.86f, c.y + r * 0.5f)
                lineTo(c.x, h * 0.93f)
                lineTo(c.x + r * 0.86f, c.y + r * 0.5f)
                close()
            }
            drawPath(p, color)
            drawCircle(color, r, c)
            drawCircle(Color.Black, r * 0.4f, c)
        }

        EventIcon.Mic, EventIcon.MicOff -> {
            drawRoundRect(color, Offset(w * 0.36f, h * 0.08f), Size(w * 0.28f, h * 0.5f), CornerRadius(w * 0.14f))
            drawArc(color, 0f, 180f, false, Offset(w * 0.24f, h * 0.2f), Size(w * 0.52f, h * 0.52f), style = stroke)
            drawLine(color, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.9f), line, StrokeCap.Round)
            if (kind == EventIcon.MicOff) {
                drawLine(Color.Black, Offset(w * 0.16f, h * 0.12f), Offset(w * 0.86f, h * 0.86f), line * 2.4f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.16f, h * 0.12f), Offset(w * 0.86f, h * 0.86f), line, StrokeCap.Round)
            }
        }

        EventIcon.Speaker -> {
            val p = Path().apply {
                moveTo(w * 0.1f, h * 0.38f)
                lineTo(w * 0.26f, h * 0.38f)
                lineTo(w * 0.48f, h * 0.18f)
                lineTo(w * 0.48f, h * 0.82f)
                lineTo(w * 0.26f, h * 0.62f)
                lineTo(w * 0.1f, h * 0.62f)
                close()
            }
            drawPath(p, color)
            drawArc(color, -45f, 90f, false, Offset(w * 0.36f, h * 0.3f), Size(w * 0.4f, h * 0.4f), style = stroke)
            drawArc(color, -50f, 100f, false, Offset(w * 0.3f, h * 0.14f), Size(w * 0.66f, h * 0.72f), style = stroke)
        }

        EventIcon.RecordDot -> drawCircle(color, w * 0.36f, Offset(w / 2f, h / 2f))

        EventIcon.Car -> {
            val body = Path().apply {
                moveTo(w * 0.06f, h * 0.7f)
                lineTo(w * 0.06f, h * 0.52f)
                lineTo(w * 0.22f, h * 0.48f)
                lineTo(w * 0.34f, h * 0.28f)
                lineTo(w * 0.68f, h * 0.28f)
                lineTo(w * 0.8f, h * 0.48f)
                lineTo(w * 0.94f, h * 0.54f)
                lineTo(w * 0.94f, h * 0.7f)
                close()
            }
            drawPath(body, color)
            drawRect(Color.Black.copy(alpha = 0.55f), Offset(w * 0.37f, h * 0.33f), Size(w * 0.27f, h * 0.13f))
            drawCircle(Color.Black, w * 0.12f, Offset(w * 0.27f, h * 0.72f))
            drawCircle(color, w * 0.08f, Offset(w * 0.27f, h * 0.72f))
            drawCircle(Color.Black, w * 0.12f, Offset(w * 0.73f, h * 0.72f))
            drawCircle(color, w * 0.08f, Offset(w * 0.73f, h * 0.72f))
        }

        EventIcon.Scooter -> {
            drawCircle(color, w * 0.12f, Offset(w * 0.2f, h * 0.72f), style = stroke)
            drawCircle(color, w * 0.12f, Offset(w * 0.8f, h * 0.72f), style = stroke)
            val p = Path().apply {
                moveTo(w * 0.2f, h * 0.72f)
                lineTo(w * 0.36f, h * 0.5f)
                lineTo(w * 0.64f, h * 0.5f)
                lineTo(w * 0.8f, h * 0.72f)
                moveTo(w * 0.64f, h * 0.5f)
                lineTo(w * 0.6f, h * 0.22f)
                lineTo(w * 0.72f, h * 0.22f)
            }
            drawPath(p, color, style = stroke)
            drawRoundRect(color, Offset(w * 0.12f, h * 0.24f), Size(w * 0.3f, h * 0.22f), CornerRadius(w * 0.04f))
        }

        EventIcon.Plane -> {
            val p = Path().apply {
                moveTo(w * 0.5f, h * 0.06f)
                cubicTo(w * 0.56f, h * 0.06f, w * 0.56f, h * 0.2f, w * 0.56f, h * 0.36f)
                lineTo(w * 0.94f, h * 0.58f)
                lineTo(w * 0.94f, h * 0.66f)
                lineTo(w * 0.56f, h * 0.54f)
                lineTo(w * 0.56f, h * 0.78f)
                lineTo(w * 0.68f, h * 0.88f)
                lineTo(w * 0.68f, h * 0.94f)
                lineTo(w * 0.5f, h * 0.88f)
                lineTo(w * 0.32f, h * 0.94f)
                lineTo(w * 0.32f, h * 0.88f)
                lineTo(w * 0.44f, h * 0.78f)
                lineTo(w * 0.44f, h * 0.54f)
                lineTo(w * 0.06f, h * 0.66f)
                lineTo(w * 0.06f, h * 0.58f)
                lineTo(w * 0.44f, h * 0.36f)
                cubicTo(w * 0.44f, h * 0.2f, w * 0.44f, h * 0.06f, w * 0.5f, h * 0.06f)
                close()
            }
            drawPath(p, color)
        }

        EventIcon.Bag -> {
            drawRoundRect(color, Offset(w * 0.16f, h * 0.32f), Size(w * 0.68f, h * 0.58f), CornerRadius(w * 0.1f))
            drawArc(color, 180f, 180f, false, Offset(w * 0.32f, h * 0.12f), Size(w * 0.36f, h * 0.4f), style = stroke)
        }

        EventIcon.Share -> {
            drawLine(color, Offset(w * 0.5f, h * 0.1f), Offset(w * 0.5f, h * 0.62f), line, StrokeCap.Round)
            val head = Path().apply {
                moveTo(w * 0.3f, h * 0.44f)
                lineTo(w * 0.5f, h * 0.64f)
                lineTo(w * 0.7f, h * 0.44f)
            }
            drawPath(head, color, style = stroke)
            val tray = Path().apply {
                moveTo(w * 0.14f, h * 0.62f)
                lineTo(w * 0.14f, h * 0.88f)
                lineTo(w * 0.86f, h * 0.88f)
                lineTo(w * 0.86f, h * 0.62f)
            }
            drawPath(tray, color, style = stroke)
        }

        EventIcon.Wireless -> {
            for (i in 0..2) {
                val r = w * (0.14f + 0.14f * i)
                drawArc(
                    color, 215f, 110f, false,
                    Offset(w / 2f - r, h * 0.62f - r), Size(r * 2, r * 2), style = stroke,
                )
            }
            drawRoundRect(color, Offset(w * 0.12f, h * 0.76f), Size(w * 0.76f, h * 0.12f), CornerRadius(w * 0.06f))
        }

        EventIcon.Home -> {
            val p = Path().apply {
                moveTo(w * 0.12f, h * 0.5f)
                lineTo(w * 0.5f, h * 0.14f)
                lineTo(w * 0.88f, h * 0.5f)
                lineTo(w * 0.76f, h * 0.5f)
                lineTo(w * 0.76f, h * 0.88f)
                lineTo(w * 0.24f, h * 0.88f)
                lineTo(w * 0.24f, h * 0.5f)
                close()
            }
            drawPath(p, color)
        }

        EventIcon.Flag -> {
            drawLine(color, Offset(w * 0.24f, h * 0.1f), Offset(w * 0.24f, h * 0.92f), line, StrokeCap.Round)
            val p = Path().apply {
                moveTo(w * 0.24f, h * 0.12f)
                lineTo(w * 0.84f, h * 0.3f)
                lineTo(w * 0.24f, h * 0.52f)
                close()
            }
            drawPath(p, color)
        }

        EventIcon.Sun -> {
            val c = Offset(w / 2f, h / 2f)
            drawCircle(color, w * 0.21f, c)
            val inner = w * 0.31f
            val outer = w * 0.44f
            for (i in 0 until 8) {
                val angle = (i * 45.0) * kotlin.math.PI / 180.0
                val cos = kotlin.math.cos(angle).toFloat()
                val sin = kotlin.math.sin(angle).toFloat()
                drawLine(
                    color,
                    Offset(c.x + cos * inner, c.y + sin * inner),
                    Offset(c.x + cos * outer, c.y + sin * outer),
                    line * 0.9f,
                    StrokeCap.Round,
                )
            }
        }
    }
}

/** The symbol of a status pill: the old island glyphs, and the new system moments. */
@Composable
internal fun StatusIcon(kind: StatusKind, detail: String, color: Color, size: Dp) {
    when (kind) {
        StatusKind.Bluetooth -> EventGlyph(if (detail.startsWith("watch")) EventIcon.Watch else EventIcon.Bluetooth, color, size)
        StatusKind.Hotspot -> EventGlyph(EventIcon.Hotspot, color, size)
        StatusKind.Payment -> EventGlyph(EventIcon.Check, color, size)
        StatusKind.FindMy -> EventGlyph(EventIcon.Location, color, size)
        StatusKind.LowBattery -> Glyph(GlyphKind.Battery, color, size)
        StatusKind.Torch -> Glyph(GlyphKind.Torch, color, size)
        StatusKind.Ringer -> Glyph(GlyphKind.Bell, color, size)
        StatusKind.Volume -> EventGlyph(EventIcon.Speaker, color, size)
        StatusKind.Brightness -> EventGlyph(EventIcon.Sun, color, size)
        StatusKind.Headset -> Glyph(GlyphKind.Headset, color, size)
        StatusKind.Vpn -> Glyph(GlyphKind.Shield, color, size)
        StatusKind.TimerDone -> Glyph(GlyphKind.Clock, color, size)
        StatusKind.Code -> Glyph(GlyphKind.Key, color, size)
        StatusKind.Focus -> Glyph(GlyphKind.Moon, color, size)
        StatusKind.Unplugged -> Glyph(GlyphKind.Battery, color, size)
    }
}
