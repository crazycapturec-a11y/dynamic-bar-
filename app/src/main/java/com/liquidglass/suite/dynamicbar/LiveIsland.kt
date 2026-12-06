package com.liquidglass.suite.dynamicbar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.ui.TabularDigits
import kotlinx.coroutines.delay

private val LiveMuted = Color(0xFFB9BEC9)

/** Wall-clock now, ticking every half second while [active]. */
@Composable
internal fun rememberWallNow(active: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        while (active) {
            now = System.currentTimeMillis()
            delay(500L)
        }
    }
    return now
}

/** "4:59" for a running Clock timer / stopwatch, else the app's own short text. */
@Composable
internal fun liveShortText(live: IslandContent.Live): String {
    val running = live.chronoBase > 0L
    val now = rememberWallNow(running)
    if (!running) return live.short
    val ms = if (live.countDown) live.chronoBase - now else now - live.chronoBase
    return IslandMath.formatTime(ms.coerceAtLeast(0L))
}

/** Left of the camera: the turn arrow, the app icon, or a ring for timers. */
@Composable
internal fun LiveLeading(live: IslandContent.Live, size: Dp) {
    when (live.kind) {
        LiveKind.Navigation ->
            if (live.art != null) {
                Artwork(live.art, size, size / 4)
            } else {
                NavArrow(live.accent, size)
            }
        LiveKind.Timer, LiveKind.Stopwatch -> {
            val fraction = live.progress ?: if (live.kind == LiveKind.Timer) 1f else 0f
            if (live.icon != null && live.progress == null) {
                Artwork(live.icon, size, size / 2)
            } else {
                TimerRing(fraction, live.accent, size * 0.8f)
            }
        }
        else -> Artwork(live.icon ?: live.art, size, size / 2)
    }
}

/** Right of the camera: distance, minutes, countdown, or a progress ring. */
@Composable
internal fun LiveTrailing(live: IslandContent.Live) {
    val text = liveShortText(live)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            color = if (live.kind == LiveKind.Ride) Color.White else live.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularDigits,
        )
        val progress = live.progress
        if (progress != null && live.kind != LiveKind.Timer && live.kind != LiveKind.Stopwatch) {
            Spacer(Modifier.width(5.dp))
            TimerRing(progress, live.accent, 14.dp)
        }
    }
}

/** The split-off bubble: a tiny icon or ring. */
@Composable
internal fun LiveBubble(live: IslandContent.Live) {
    when (live.kind) {
        LiveKind.Timer, LiveKind.Stopwatch -> TimerRing(live.progress ?: 1f, live.accent, 20.dp)
        LiveKind.Navigation -> if (live.art != null) Artwork(live.art, 22.dp, 6.dp) else NavArrow(live.accent, 18.dp)
        else -> Artwork(live.icon ?: live.art, 22.dp, 11.dp)
    }
}

/** The opened card: app, what is happening, the big number, progress and Open. */
@Composable
internal fun ExpandedLive(live: IslandContent.Live, onOpen: () -> Unit) {
    val big = liveShortText(live)
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.BottomEnd) {
                if (live.kind == LiveKind.Navigation && live.art == null) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(live.accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) { NavArrow(live.accent, 26.dp) }
                } else {
                    Artwork(live.art ?: live.icon, 42.dp, 12.dp)
                }
                if (live.art != null && live.icon != null) {
                    Box(Modifier.padding(start = 28.dp, top = 28.dp)) { Artwork(live.icon, 16.dp, 8.dp) }
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                StaggerIn(0) {
                    Text(
                        text = live.app.uppercase(),
                        color = LiveMuted,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(2.dp))
                StaggerIn(1) {
                    Text(
                        text = live.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (live.detail.isNotBlank()) {
                    StaggerIn(2) {
                        Text(
                            text = live.detail,
                            color = LiveMuted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = big,
                color = if (live.kind == LiveKind.Ride) Color.White else live.accent,
                fontSize = if (big.length <= 6) 24.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = TabularDigits,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                val progress = live.progress
                if (progress != null) ProgressBar((progress * 1000).toLong(), 1000L, live.accent)
            }
            Spacer(Modifier.width(12.dp))
            Pill("Open", onOpen)
        }
    }
}

/** A turn arrow for navigation without the app's own arrow picture. */
@Composable
internal fun NavArrow(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.14f
        val path = Path().apply {
            moveTo(w * 0.32f, h * 0.88f)
            lineTo(w * 0.32f, h * 0.48f)
            quadraticBezierTo(w * 0.32f, h * 0.3f, w * 0.52f, h * 0.3f)
            lineTo(w * 0.78f, h * 0.3f)
        }
        drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val head = Path().apply {
            moveTo(w * 0.64f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.3f)
            lineTo(w * 0.64f, h * 0.48f)
        }
        drawPath(head, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
