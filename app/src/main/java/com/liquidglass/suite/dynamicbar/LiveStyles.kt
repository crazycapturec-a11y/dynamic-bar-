package com.liquidglass.suite.dynamicbar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.ui.TabularDigits
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sin

private val StyleMuted = Color(0xFFB9BEC9)

/**
 * How each kind of live activity is drawn when opened (Settings choice
 * "Automatic per app"): a car on a bar for rides, step circles for deliveries,
 * an arc for flights, segment bars for other progress. Pure, unit tested.
 */
internal object LiveShapes {

    val DeliverySteps = listOf("Ordered", "Preparing", "On the way", "Delivered")

    /** 0 ordered, 1 preparing, 2 on the way, 3 delivered / arriving now. */
    fun deliveryStep(text: String, progress: Float?): Int {
        val t = text.lowercase()
        return when {
            listOf("delivered", "arrived", "enjoy your", "at your door", "has been dropped").any { it in t } -> 3
            listOf(
                "on the way", "picked up", "out for delivery", "on its way", "heading to you", "arriving",
                "nearby", "en route", "almost there", "rider is", "driver is",
            ).any { it in t } -> 2
            listOf(
                "preparing", "cooking", "being made", "in the kitchen", "packing", "packed", "accepted",
                "confirmed", "getting your order ready",
            ).any { it in t } -> 1
            progress != null -> (progress * 3.999f).toInt().coerceIn(0, 3)
            else -> 0
        }
    }

    /** Where the car sits on the ride bar: the app's progress, or a guess from the minutes left. */
    fun rideProgress(progress: Float?, short: String): Float {
        if (progress != null) return progress.coerceIn(0f, 1f)
        val minutes = Regex("""(\d+)\s*min""").find(short.lowercase())?.groupValues?.get(1)?.toIntOrNull()
            ?: return 0.15f
        return (1f - minutes / 20f).coerceIn(0.08f, 0.95f)
    }

    /** "SFO → JFK" / "CMB-DXB" / "LHR to JFK" → the two airport codes. */
    fun flightCodes(text: String): Pair<String, String>? {
        val m = Regex("""\b([A-Z]{3})\s*(?:\u2192|->|\u2013|\u2014|-|\u2708|to)\s*([A-Z]{3})\b""").find(text) ?: return null
        return m.groupValues[1] to m.groupValues[2]
    }

    /** The symbol a notification button gets in the island, or null to show its words. */
    fun buttonGlyph(label: String): GlyphKind? {
        val words = words(label)
        return when {
            "pause" in words -> GlyphKind.Pause
            listOf("resume", "start", "play", "continue").any { it in words } -> GlyphKind.Play
            listOf("cancel", "stop", "reset", "delete", "dismiss", "exit", "end", "close").any { it in words } -> GlyphKind.Close
            else -> null
        }
    }

    /** True for a button that ends the activity (shown red, like the iPhone's). */
    fun endsIt(label: String): Boolean {
        val words = words(label)
        return listOf("exit", "end", "stop", "cancel").any { it in words }
    }

    /** Whole words only: "Send" is not "end", "Extend" is not "end". */
    private fun words(label: String): Set<String> =
        label.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }.toSet()
}

/** Height of the opened live activity. */
internal fun liveExpandedHeight(live: IslandContent.Live): Dp = when (live.kind) {
    LiveKind.Timer, LiveKind.Stopwatch, LiveKind.Recording -> 96.dp
    LiveKind.Transfer -> 100.dp
    LiveKind.Navigation -> 150.dp
    LiveKind.Ride, LiveKind.Delivery, LiveKind.Flight -> 158.dp
    LiveKind.Update -> if (live.progress != null) 150.dp else 132.dp
}

/** The opened live activity, drawn the way that kind looks on the iPhone. */
@Composable
internal fun ExpandedLive(live: IslandContent.Live, onAction: (IslandAction) -> Unit) {
    when (live.kind) {
        LiveKind.Timer, LiveKind.Stopwatch -> ExpandedLiveClock(live, onAction)
        LiveKind.Navigation -> ExpandedNavigation(live, onAction)
        LiveKind.Transfer -> ExpandedTransfer(live, onAction)
        LiveKind.Recording -> ExpandedRecording(live, onAction)
        else -> ExpandedLiveCard(live, onAction)
    }
}

/** The app's own buttons: round symbols for Pause / Resume / Stop, words for the rest. */
@Composable
private fun LiveButtons(live: IslandContent.Live, onAction: (IslandAction) -> Unit, size: Dp = 44.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        live.buttons.forEachIndexed { index, label ->
            if (index > 0) Spacer(Modifier.width(10.dp))
            val action = if (index == 0) IslandAction.LiveButton1 else IslandAction.LiveButton2
            val glyph = LiveShapes.buttonGlyph(label)
            PopIn(delayMs = 120L + 50L * index, from = 0.5f) {
                if (glyph != null) {
                    val ends = glyph == GlyphKind.Close
                    RoundButton(
                        glyph,
                        size,
                        if (ends) Color.White.copy(alpha = 0.2f) else live.accent.copy(alpha = 0.26f),
                        iconColor = if (ends) Color.White else live.accent,
                    ) { onAction(action) }
                } else {
                    ColourPill(label, if (LiveShapes.endsIt(label)) IosRed else Color.White.copy(alpha = 0.16f)) {
                        onAction(action)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColourPill(text: String, background: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** iPhone timer / stopwatch card: the round buttons left, the big orange time right. */
@Composable
private fun ExpandedLiveClock(live: IslandContent.Live, onAction: (IslandAction) -> Unit) {
    val time = liveShortText(live)
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (live.buttons.isNotEmpty()) {
            LiveButtons(live, onAction, size = 50.dp)
        } else {
            PopIn(delayMs = 60L, from = 0.5f) { LiveLeading(live, 40.dp) }
        }
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (live.paused) "Paused" else live.kind.label,
                color = live.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = time,
                color = live.accent.copy(alpha = if (live.paused) 0.7f else 1f),
                fontSize = 40.sp,
                fontWeight = FontWeight.Light,
                style = TabularDigits,
                maxLines = 1,
            )
        }
    }
}

/**
 * Turn-by-turn like Google Maps in the island: the big turn arrow and the
 * distance, the street underneath, the arrival time, and Exit.
 */
@Composable
private fun ExpandedNavigation(live: IslandContent.Live, onAction: (IslandAction) -> Unit) {
    val distance = liveShortText(live)
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 18.dp, top = 18.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PopIn(from = 0.5f) {
                if (live.art != null) {
                    Artwork(live.art, 54.dp, 12.dp)
                } else {
                    Box(
                        Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).background(live.accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) { NavArrow(live.accent, 32.dp) }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                StaggerIn(0) {
                    Text(
                        text = distance,
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        style = TabularDigits,
                    )
                }
                StaggerIn(1) {
                    Text(
                        text = live.title.takeIf { it != distance } ?: live.detail,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = live.detail.takeIf { live.title != distance } ?: live.app,
                color = StyleMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            if (live.buttons.isNotEmpty()) LiveButtons(live, onAction, size = 36.dp) else Pill("Open") { onAction(IslandAction.OpenSource) }
        }
    }
}

/** Quick Share / Bluetooth: the AirDrop-style ring filling up, then a tick. */
@Composable
private fun ExpandedTransfer(live: IslandContent.Live, onAction: (IslandAction) -> Unit) {
    val progress = live.progress
    val done = progress != null && progress >= 0.999f
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopIn(from = 0.5f) {
            Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                TimerRing(progress ?: 0f, live.accent, 50.dp)
                if (done) {
                    EventGlyph(EventIcon.Check, live.accent, 22.dp)
                } else {
                    EventGlyph(EventIcon.Share, Color.White, 20.dp)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(live.app, color = StyleMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(
                text = live.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (live.detail.isNotBlank()) {
                Text(live.detail, color = StyleMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        if (live.buttons.isNotEmpty() && !done) {
            LiveButtons(live, onAction, size = 40.dp)
        } else {
            Text(
                text = if (progress != null) "${(progress * 100).toInt()}%" else live.short,
                color = live.accent,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularDigits,
            )
        }
    }
}

/** Screen / voice recording: the red dot, the time, and Stop. */
@Composable
private fun ExpandedRecording(live: IslandContent.Live, onAction: (IslandAction) -> Unit) {
    val time = liveShortText(live)
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopIn(from = 0.5f) {
            Box(
                Modifier.size(48.dp).background(live.accent.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { PulsingDot(live.accent, 26.dp) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(live.app, color = StyleMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(
                text = live.title.ifBlank { "Recording" },
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(time, color = live.accent, fontSize = 26.sp, fontWeight = FontWeight.Light, style = TabularDigits, maxLines = 1)
        if (live.buttons.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            LiveButtons(live, onAction, size = 40.dp)
        }
    }
}

/**
 * Rides, deliveries, flights and other Live Updates: the app and what is
 * happening on top, the big minutes on the right, and the kind's own picture
 * underneath (car on a bar, step circles, flight arc, segment bars).
 */
@Composable
private fun ExpandedLiveCard(live: IslandContent.Live, onAction: (IslandAction) -> Unit) {
    val big = liveShortText(live)
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 18.dp, top = 18.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.BottomEnd) {
                PopIn(from = 0.6f) { Artwork(live.art ?: live.icon, 44.dp, 12.dp) }
                if (live.art != null && live.icon != null) {
                    Box(Modifier.padding(start = 30.dp, top = 30.dp)) { Artwork(live.icon, 16.dp, 8.dp) }
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                StaggerIn(0) {
                    Text(live.app, color = StyleMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                StaggerIn(1) {
                    Text(
                        text = live.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (live.detail.isNotBlank()) {
                    StaggerIn(2) {
                        Text(live.detail, color = StyleMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = big,
                color = if (live.kind == LiveKind.Ride) Color.White else live.accent,
                fontSize = if (big.length <= 6) 26.sp else 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = TabularDigits,
            )
        }

        StaggerIn(3) {
            when (live.kind) {
                LiveKind.Ride -> VehicleTrack(LiveShapes.rideProgress(live.progress, big), live.accent.takeIf { it != Color.White } ?: IosGreen)
                LiveKind.Delivery -> StepTracker(LiveShapes.deliveryStep("${live.title} ${live.detail}", live.progress), live.accent)
                LiveKind.Flight -> FlightArc(live.progress ?: 0.4f, LiveShapes.flightCodes("${live.title} ${live.detail}"), live.accent)
                else -> {
                    val progress = live.progress
                    if (progress != null) SegmentBars(progress, live.accent) else Spacer(Modifier.height(1.dp))
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            if (live.buttons.isNotEmpty()) LiveButtons(live, onAction, size = 34.dp) else Pill("Open") { onAction(IslandAction.OpenSource) }
        }
    }
}

/** Uber-style: a road with the car driving along it to you. */
@Composable
private fun VehicleTrack(progress: Float, accent: Color) {
    val clock = rememberFrameMillis(active = true)
    BoxWithConstraints(Modifier.fillMaxWidth().height(24.dp)) {
        val travel = maxWidth - 26.dp
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2f
            val stroke = 5.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.18f), Offset(stroke, y), Offset(size.width - stroke, y), stroke, StrokeCap.Round)
            val end = stroke + (size.width - 2 * stroke) * progress
            drawLine(accent, Offset(stroke, y), Offset(end, y), stroke, StrokeCap.Round)
            // The destination.
            drawCircle(Color.White, 5.dp.toPx(), Offset(size.width - stroke, y))
            drawCircle(Color.Black, 2.4.dp.toPx(), Offset(size.width - stroke, y))
        }
        // The car bobs gently while it drives.
        val bob = sin((clock.value % 900L) / 900f * 2f * PI.toFloat()) * 1.2f
        Box(Modifier.offset(x = travel * progress, y = bob.dp)) {
            Box(Modifier.size(26.dp, 24.dp), contentAlignment = Alignment.Center) {
                EventGlyph(EventIcon.Car, Color.White, 24.dp)
            }
        }
    }
}

/** Rappi-style: four steps, done ones filled, the current one glowing. */
@Composable
private fun StepTracker(step: Int, accent: Color) {
    val clock = rememberFrameMillis(active = true)
    val icons = listOf(EventIcon.Check, EventIcon.Bag, EventIcon.Scooter, EventIcon.Home)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            icons.forEachIndexed { i, icon ->
                val reached = i <= step
                val current = i == step
                Box(contentAlignment = Alignment.Center) {
                    if (current) {
                        Canvas(Modifier.size(34.dp)) {
                            val t = (clock.value % 1_600L) / 1_600f
                            drawCircle(accent.copy(alpha = 0.32f * (1f - t)), size.minDimension / 2f * (0.7f + 0.3f * t))
                        }
                    }
                    Box(
                        Modifier
                            .size(26.dp)
                            .background(if (reached) accent else Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { EventGlyph(icon, if (reached) Color.Black else Color.White.copy(alpha = 0.6f), 15.dp) }
                }
                if (i < icons.lastIndex) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .padding(horizontal = 2.dp)
                            .background(if (i < step) accent else Color.White.copy(alpha = 0.16f), RoundedCornerShape(2.dp)),
                    )
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = LiveShapes.DeliverySteps[step.coerceIn(0, 3)],
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Flighty-style: the dotted arc between the airports with the plane on it. */
@Composable
private fun FlightArc(progress: Float, codes: Pair<String, String>?, accent: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(codes?.first ?: "", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Canvas(Modifier.weight(1f).height(30.dp)) {
            val w = size.width
            val h = size.height
            val start = Offset(0f, h * 0.92f)
            val end = Offset(w, h * 0.92f)
            val control = Offset(w / 2f, -h * 0.55f)
            val path = Path().apply {
                moveTo(start.x, start.y)
                quadraticBezierTo(control.x, control.y, end.x, end.y)
            }
            drawPath(
                path,
                Color.White.copy(alpha = 0.35f),
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))),
            )
            val t = progress.coerceIn(0f, 1f)
            fun at(u: Float) = Offset(
                (1 - u) * (1 - u) * start.x + 2 * (1 - u) * u * control.x + u * u * end.x,
                (1 - u) * (1 - u) * start.y + 2 * (1 - u) * u * control.y + u * u * end.y,
            )
            // The flown part in colour.
            val flown = Path().apply {
                moveTo(start.x, start.y)
                var u = 0f
                while (u < t) {
                    u = (u + 0.02f).coerceAtMost(t)
                    val p = at(u)
                    lineTo(p.x, p.y)
                }
            }
            drawPath(flown, accent, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
            val p = at(t)
            val ahead = at((t + 0.02f).coerceAtMost(1f))
            val angle = atan2(ahead.y - p.y, ahead.x - p.x) * 180f / PI.toFloat()
            val r = 7.dp.toPx()
            rotate(angle + 90f, p) {
                val plane = Path().apply {
                    moveTo(p.x, p.y - r)
                    lineTo(p.x + r * 0.9f, p.y + r * 0.5f)
                    lineTo(p.x, p.y + r * 0.15f)
                    lineTo(p.x - r * 0.9f, p.y + r * 0.5f)
                    close()
                }
                drawPath(plane, accent)
            }
            drawCircle(Color.White, 3.dp.toPx(), start)
            drawCircle(if (t >= 0.999f) accent else Color.White.copy(alpha = 0.5f), 3.dp.toPx(), end)
        }
        Spacer(Modifier.width(8.dp))
        Text(codes?.second ?: "", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** Uber Eats-style: five segments filling up. */
@Composable
private fun SegmentBars(progress: Float, accent: Color) {
    val filled = progress.coerceIn(0f, 1f) * 5f
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (i in 0 until 5) {
            val part = (filled - i).coerceIn(0f, 1f)
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
            ) {
                Box(Modifier.width(maxWidth * part).height(6.dp).background(accent))
            }
        }
    }
}
