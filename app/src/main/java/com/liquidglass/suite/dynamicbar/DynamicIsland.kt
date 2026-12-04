package com.liquidglass.suite.dynamicbar

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.ui.Glass
import com.liquidglass.suite.ui.PulsingDot
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The dynamic bar itself: a floating pill that springs open into a squircle.
 * Tap it to expand, tap again to drop back to the pill.
 */
@Composable
fun DynamicIsland(
    state: BarState,
    modifier: Modifier = Modifier,
    expandedByDefault: Boolean = false,
) {
    var expanded by remember(state) { mutableStateOf(expandedByDefault) }

    val targetWidth = when (state) {
        BarState.Idle -> if (expanded) 300.dp else 118.dp
        is BarState.Music -> if (expanded) 344.dp else 218.dp
        is BarState.Timer -> if (expanded) 300.dp else 178.dp
        is BarState.Call -> if (expanded) 344.dp else 216.dp
        is BarState.Charging -> if (expanded) 300.dp else 160.dp
    }
    val targetHeight = when {
        !expanded -> 42.dp
        state is BarState.Music || state is BarState.Call -> 138.dp
        state is BarState.Timer -> 112.dp
        else -> 106.dp
    }

    val motion = spring<Dp>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
    val width by animateDpAsState(targetWidth, motion, label = "islandWidth")
    val height by animateDpAsState(targetHeight, motion, label = "islandHeight")
    val corner by animateDpAsState(if (expanded) 34.dp else 21.dp, motion, label = "islandCorner")
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .shadow(
                elevation = 22.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.50f),
                spotColor = Color.Black.copy(alpha = 0.60f),
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xF212141A), Color(0xF2030407))))
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.04f))
                ),
                shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { expanded = !expanded }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.10f),
                        0.6f to Color.Transparent,
                    )
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = expanded, animationSpec = tween(260), label = "islandContent") { isExpanded ->
            if (isExpanded) {
                ExpandedIsland(state)
            } else {
                CollapsedIsland(state)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Collapsed pill                                                      */
/* ------------------------------------------------------------------ */

@Composable
private fun CollapsedIsland(state: BarState) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            BarState.Idle -> Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingDot(Glass.Cyan, 6.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Dynamic",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp,
                )
            }

            is BarState.Music -> Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(26.dp)
                Spacer(Modifier.width(9.dp))
                Text(
                    text = state.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Waveform(Glass.Mint, bars = 4, barHeight = 16.dp)
            }

            is BarState.Timer -> {
                val remaining = rememberCountdown(state.totalMs)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimerRing(remaining = remaining, total = state.totalMs)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatTime(remaining),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            is BarState.Call -> {
                val elapsed = rememberElapsed()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PulsingDot(Glass.Mint, 6.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = state.name,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatTime(elapsed),
                        color = Glass.TextDim,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            is BarState.Charging -> Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Bolt, Glass.Amber, 13.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${state.percent}%",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(7.dp))
                Waveform(Glass.Amber, bars = 3, barHeight = 14.dp)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Expanded layouts                                                    */
/* ------------------------------------------------------------------ */

@Composable
private fun ExpandedIsland(state: BarState) {
    when (state) {
        BarState.Idle -> ExpandedIdle()
        is BarState.Music -> ExpandedMusic(state)
        is BarState.Timer -> ExpandedTimer(state)
        is BarState.Call -> ExpandedCall(state)
        is BarState.Charging -> ExpandedCharging(state)
    }
}

@Composable
private fun ExpandedIdle() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "DYNAMIC BAR",
            color = Glass.TextDim,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(9.dp))
        Text(
            text = "Tap. Expand. Glide.",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = "Springy relayoute, rounded into a squircle.",
            color = Glass.TextDim,
            fontSize = 10.5.sp,
        )
    }
}

@Composable
private fun ExpandedMusic(state: BarState.Music) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(52.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.title,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.artist,
                    color = Glass.TextDim,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(9.dp))
                LiveProgressLine(Glass.Mint)
            }
            Spacer(Modifier.width(10.dp))
            Waveform(Glass.Mint, bars = 3, barHeight = 24.dp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphButton(Glyph.Prev, 30.dp)
            Spacer(Modifier.width(16.dp))
            GlyphButton(Glyph.Play, 38.dp)
            Spacer(Modifier.width(16.dp))
            GlyphButton(Glyph.Next, 30.dp)
        }
    }
}

@Composable
private fun ExpandedTimer(state: BarState.Timer) {
    val remaining = rememberCountdown(state.totalMs)
    val progress = 1f - remaining.toFloat() / state.totalMs.coerceAtLeast(1L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "TIMER",
            color = Glass.TextDim,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = formatTime(remaining),
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
        )
        Spacer(Modifier.height(10.dp))
        StaticProgressLine(progress.coerceIn(0f, 1f), Glass.Cyan)
    }
}

@Composable
private fun ExpandedCall(state: BarState.Call) {
    val elapsed = rememberElapsed()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(state.name.take(1))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Incoming call",
                    color = Glass.TextDim,
                    fontSize = 10.5.sp,
                )
            }
            Text(
                text = formatTime(elapsed),
                color = Glass.TextDim,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleAction(Glyph.Close, Glass.Rose)
            CircleAction(Glyph.Check, Glass.Mint)
        }
    }
}

@Composable
private fun ExpandedCharging(state: BarState.Charging) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlyphIcon(Glyph.Bolt, Glass.Amber, 24.dp)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${state.percent}%",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = "Fast charging",
            color = Glass.TextDim,
            fontSize = 10.5.sp,
        )
    }
}

/* ------------------------------------------------------------------ */
/* Pieces                                                              */
/* ------------------------------------------------------------------ */

private enum class Glyph { Prev, Next, Play, Bolt, Check, Close }

@Composable
private fun GlyphIcon(glyph: Glyph, color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.14f

        when (glyph) {
            Glyph.Play -> {
                val path = Path().apply {
                    moveTo(pad, pad)
                    lineTo(w - pad, h / 2f)
                    lineTo(pad, h - pad)
                    close()
                }
                drawPath(path, color)
            }

            Glyph.Prev, Glyph.Next -> {
                val forward = glyph == Glyph.Next
                val triangleHeight = h * 0.52f
                val triangleWidth = w * 0.24f
                val cy = h / 2f
                val top = cy - triangleHeight / 2f
                val bottom = cy + triangleHeight / 2f
                val barWidth = w * 0.10f

                val path = Path()
                if (forward) {
                    path.moveTo(w * 0.16f, top)
                    path.lineTo(w * 0.16f + triangleWidth, cy)
                    path.lineTo(w * 0.16f, bottom)
                } else {
                    path.moveTo(w * 0.84f, top)
                    path.lineTo(w * 0.84f - triangleWidth, cy)
                    path.lineTo(w * 0.84f, bottom)
                }
                path.close()
                drawPath(path, color)

                val barLeft = if (forward) w * 0.80f else w * 0.20f - barWidth
                drawRoundRect(
                    color = color,
                    topLeft = Offset(barLeft, top),
                    size = Size(barWidth, triangleHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }

            Glyph.Bolt -> {
                val path = Path().apply {
                    moveTo(w * 0.57f, h * 0.08f)
                    lineTo(w * 0.23f, h * 0.57f)
                    lineTo(w * 0.46f, h * 0.57f)
                    lineTo(w * 0.40f, h * 0.94f)
                    lineTo(w * 0.78f, h * 0.41f)
                    lineTo(w * 0.53f, h * 0.41f)
                    close()
                }
                drawPath(path, color)
            }

            Glyph.Check -> {
                drawLine(
                    color = color,
                    start = Offset(w * 0.24f, h * 0.52f),
                    end = Offset(w * 0.43f, h * 0.72f),
                    strokeWidth = w * 0.13f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.43f, h * 0.72f),
                    end = Offset(w * 0.78f, h * 0.29f),
                    strokeWidth = w * 0.13f,
                    cap = StrokeCap.Round,
                )
            }

            Glyph.Close -> {
                drawLine(
                    color = color,
                    start = Offset(w * 0.28f, h * 0.28f),
                    end = Offset(w * 0.72f, h * 0.72f),
                    strokeWidth = w * 0.13f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.72f, h * 0.28f),
                    end = Offset(w * 0.28f, h * 0.72f),
                    strokeWidth = w * 0.13f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun GlyphButton(glyph: Glyph, diameter: Dp) {
    Box(
        modifier = Modifier
            .size(diameter)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, Color.White, diameter * 0.42f)
    }
}

@Composable
private fun CircleAction(glyph: Glyph, color: Color) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, Color(0xFF07131F), 17.dp)
    }
}

@Composable
private fun AlbumArt(size: Dp) {
    val shape = RoundedCornerShape(size * 0.3f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF2DE2C0), Color(0xFF5B8CFF), Color(0xFFB05BFF))
                )
            )
            .border(0.8.dp, Color.White.copy(alpha = 0.35f), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.26f),
                radius = this.size.minDimension * 0.30f,
                center = Offset(this.size.width * 0.30f, this.size.height * 0.26f),
            )
            drawCircle(
                color = Color(0xFF0B1020).copy(alpha = 0.35f),
                radius = this.size.minDimension * 0.13f,
                center = Offset(this.size.width * 0.72f, this.size.height * 0.76f),
            )
        }
    }
}

@Composable
private fun Avatar(initial: String) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF4C8BFF), Color(0xFFB05BFF))))
            .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial.uppercase(),
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun Waveform(color: Color, bars: Int = 4, barHeight: Dp = 16.dp) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(760, easing = LinearEasing), RepeatMode.Restart),
        label = "waveformPhase",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(bars) { index ->
            val wave = abs(sin(((phase + index * 0.25f) * 2f * PI).toDouble())).toFloat()
            Box(
                Modifier
                    .width(2.5.dp)
                    .height(barHeight * (0.28f + 0.72f * wave))
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.9f)),
            )
        }
    }
}

@Composable
private fun TimerRing(remaining: Long, total: Long) {
    val progress = 1f - remaining.toFloat() / total.coerceAtLeast(1L)
    Canvas(Modifier.size(18.dp)) {
        val stroke = this.size.minDimension * 0.16f
        drawArc(
            color = Color.White.copy(alpha = 0.18f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(stroke),
        )
        drawArc(
            color = Glass.Cyan,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun LiveProgressLine(color: Color) {
    val progress by produceState(0.18f) {
        while (true) {
            delay(140)
            value = if (value >= 1f) 0f else value + 0.0045f
        }
    }
    ProgressTrack(progress, color)
}

@Composable
private fun StaticProgressLine(progress: Float, color: Color) {
    ProgressTrack(progress, color)
}

@Composable
private fun ProgressTrack(progress: Float, color: Color) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(3.dp)
    ) {
        drawRoundRect(
            color = Color.White.copy(alpha = 0.16f),
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.9f),
            size = Size(size.width * progress.coerceIn(0f, 1f), size.height),
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
    }
}

/* ------------------------------------------------------------------ */
/* Live values                                                         */
/* ------------------------------------------------------------------ */

@Composable
private fun rememberCountdown(totalMs: Long): Long {
    var remaining by remember(totalMs) { mutableLongStateOf(totalMs) }
    LaunchedEffect(totalMs) {
        while (remaining > 0L) {
            delay(1000L)
            remaining = (remaining - 1000L).coerceAtLeast(0L)
        }
    }
    return remaining
}

@Composable
private fun rememberElapsed(): Long {
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsed += 1000L
        }
    }
    return elapsed
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${if (seconds < 10L) "0$seconds" else "$seconds"}"
}
