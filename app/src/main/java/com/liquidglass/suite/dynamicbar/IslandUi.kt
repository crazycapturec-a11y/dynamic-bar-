package com.liquidglass.suite.dynamicbar

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val RestingHeight = 38.dp
private val PureBlack = Color(0xFF000000)
private val MutedWhite = Color(0xFFB9BEC9)

private val Green = Color(0xFF30D158)
private val Red = Color(0xFFFF453A)
private val Amber = Color(0xFFFFB340)
private val Cyan = Color(0xFF64D2FF)

/**
 * The island. At rest it is a pure black capsule that hides the camera; tap it
 * and it springs open into a card for whatever is live right now.
 */
@Composable
fun DynamicIsland(
    content: IslandContent,
    modifier: Modifier = Modifier,
    widthScale: Float = 1f,
    onAction: (IslandAction) -> Unit = {},
    onSeek: (Long) -> Unit = {},
) {
    val expandable = content != IslandContent.Idle
    var expanded by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(content::class) { expanded = false }

    LaunchedEffect(content) {
        val timer = content as? IslandContent.Timer ?: return@LaunchedEffect
        val left = timer.endsAtMs - System.currentTimeMillis()
        if (left > 0) delay(left)
        IslandController.cancelTimer()
    }

    val open = expanded && expandable
    val baseWidth = if (open) 348.dp else restingWidth(content)
    val targetWidth = baseWidth * widthScale
    val targetHeight = if (open) expandedHeight(content) else RestingHeight

    val geometry = spring<Dp>(dampingRatio = 0.74f, stiffness = 620f)
    val width by animateDpAsState(targetWidth, geometry, label = "islandWidth")
    val height by animateDpAsState(targetHeight, geometry, label = "islandHeight")
    val corner by animateDpAsState(
        if (open) 36.dp else RestingHeight / 2,
        spring(dampingRatio = 0.82f, stiffness = 620f),
        label = "islandCorner",
    )
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .shadow(
                elevation = if (open) 26.dp else 12.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = Color.Black.copy(alpha = 0.65f),
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF0B0B0D), PureBlack)))
            .border(
                width = 0.7.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.02f))
                ),
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { if (expandable) expanded = !expanded }
            .pointerInput(expandable) {
                if (!expandable) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (drag < -32f) expanded = false
                        if (drag > 32f) expanded = true
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                ) { change, amount ->
                    drag += amount
                    change.consume()
                }
            }
            .drawWithContent {
                drawContent()
                // Glass sheen across the top third, like the real thing.
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.055f),
                        0.35f to Color.Transparent,
                    )
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = open, animationSpec = tween(200), label = "islandBody") { isOpen ->
            if (isOpen) {
                Expanded(content, onAction, onSeek)
            } else {
                Collapsed(content, onAction)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Sizing                                                              */
/* ------------------------------------------------------------------ */

private fun restingWidth(content: IslandContent): Dp = when (content) {
    IslandContent.Idle -> 104.dp
    is IslandContent.Music -> 192.dp
    is IslandContent.Call -> 180.dp
    is IslandContent.Charging -> 118.dp
    is IslandContent.Timer -> 140.dp
    is IslandContent.Notice -> 186.dp
    is IslandContent.Status -> 168.dp
}

private fun expandedHeight(content: IslandContent): Dp = when (content) {
    IslandContent.Idle -> 92.dp
    is IslandContent.Music -> 154.dp
    is IslandContent.Call -> 150.dp
    is IslandContent.Charging -> 124.dp
    is IslandContent.Timer -> 132.dp
    is IslandContent.Notice -> 134.dp
    is IslandContent.Status -> 136.dp
}

/* ------------------------------------------------------------------ */
/* Collapsed pill                                                      */
/* ------------------------------------------------------------------ */

@Composable
private fun Collapsed(content: IslandContent, onAction: (IslandAction) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (content) {
            IslandContent.Idle -> Unit

            is IslandContent.Music -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(content.artwork, 25.dp, 8.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = content.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Bars(content.accent, 4, 14.dp, content.playing)
            }

            is IslandContent.Call -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PulsingDot(Green, 5.dp)
                Spacer(Modifier.width(7.dp))
                Text(
                    text = content.name,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatTime(callElapsed(content)),
                    color = Green,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }

            is IslandContent.Charging -> Row(verticalAlignment = Alignment.CenterVertically) {
                val colour = chargeColor(content.percent, content.full)
                Bolt(colour, 12.dp, content.fast && !content.full)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (content.full) "Full" else "${content.percent}%",
                    color = if (content.full) colour else Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                )
            }

            is IslandContent.Status -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(statusGlyph(content.kind), content.accent, 13.dp)
                Spacer(Modifier.width(7.dp))
                Text(
                    text = content.title,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            is IslandContent.Timer -> {
                val remaining = rememberRemaining(content.endsAtMs)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(GlyphKind.Clock, Cyan, 12.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatTime(remaining),
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            is IslandContent.Notice -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(content.icon, 22.dp, 6.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = content.title,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = content.app,
                        color = MutedWhite,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Expanded card                                                       */
/* ------------------------------------------------------------------ */

@Composable
private fun Expanded(
    content: IslandContent,
    onAction: (IslandAction) -> Unit,
    onSeek: (Long) -> Unit,
) {
    when (content) {
        IslandContent.Idle -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No live activity", color = MutedWhite, fontSize = 11.sp)
        }

        is IslandContent.Music -> ExpandedMusic(content, onAction, onSeek)
        is IslandContent.Call -> ExpandedCall(content, onAction)
        is IslandContent.Charging -> ExpandedCharging(content)
        is IslandContent.Timer -> ExpandedTimer(content, onAction)
        is IslandContent.Notice -> ExpandedNotice(content, onAction)
        is IslandContent.Status -> ExpandedStatus(content, onAction)
    }
}

@Composable
private fun ExpandedMusic(
    content: IslandContent.Music,
    onAction: (IslandAction) -> Unit,
    onSeek: (Long) -> Unit,
) {
    val position = rememberLivePosition(content)
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(content.artwork, 46.dp, 13.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = content.title,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = content.artist,
                    color = MutedWhite,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                ScrubBar(position, content.durationMs, content.accent, onSeek)
            }
            Spacer(Modifier.width(10.dp))
            Bars(content.accent, 3, 22.dp, content.playing)
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(GlyphKind.Prev, 32.dp, Color.White.copy(alpha = 0.12f)) {
                onAction(IslandAction.Previous)
            }
            Spacer(Modifier.width(20.dp))
            RoundButton(
                if (content.playing) GlyphKind.Pause else GlyphKind.Play,
                42.dp,
                Color.White.copy(alpha = 0.92f),
                iconColor = Color.Black,
            ) { onAction(IslandAction.PlayPause) }
            Spacer(Modifier.width(20.dp))
            RoundButton(GlyphKind.Next, 32.dp, Color.White.copy(alpha = 0.12f)) {
                onAction(IslandAction.Next)
            }
        }
    }
}

@Composable
private fun ExpandedCall(content: IslandContent.Call, onAction: (IslandAction) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF4C8BFF), Color(0xFFB05BFF)))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = content.name.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = content.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (content.incoming) "Incoming call" else formatTime(callElapsed(content)),
                    color = if (content.incoming) MutedWhite else Green,
                    fontSize = 11.sp,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (content.incoming) {
                RoundButton(GlyphKind.Decline, 42.dp, Red, iconColor = Color.White) {
                    onAction(IslandAction.Decline)
                }
                Spacer(Modifier.width(46.dp))
                RoundButton(GlyphKind.Answer, 42.dp, Green, iconColor = Color.White) {
                    if (content.canAnswer) onAction(IslandAction.Answer) else onAction(IslandAction.OpenSource)
                }
            } else {
                RoundButton(GlyphKind.Decline, 42.dp, Red, iconColor = Color.White) {
                    onAction(IslandAction.Decline)
                }
            }
        }
    }
}

@Composable
private fun ExpandedCharging(content: IslandContent.Charging) {
    val colour = chargeColor(content.percent, content.full)
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Bolt(colour, 24.dp, content.fast && !content.full)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${content.percent}%",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = when {
                content.full -> "Full \u2014 you can unplug"
                content.fast -> "Fast charging"
                else -> "Charging"
            },
            color = colour,
            fontSize = 10.5.sp,
        )
    }
}

@Composable
private fun ExpandedTimer(content: IslandContent.Timer, onAction: (IslandAction) -> Unit) {
    val remaining = rememberRemaining(content.endsAtMs)
    val progress = 1f - remaining.toFloat() / content.totalMs.coerceAtLeast(1L)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "TIMER",
            color = MutedWhite,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = formatTime(remaining),
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(9.dp))
        ProgressBar(content.totalMs - remaining, content.totalMs, Cyan)
        Spacer(Modifier.height(10.dp))
        Pill("Cancel") { onAction(IslandAction.CancelTimer) }
    }
}

@Composable
private fun ExpandedNotice(content: IslandContent.Notice, onAction: (IslandAction) -> Unit) {
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(content.icon, 38.dp, 10.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = content.app.uppercase(),
                color = MutedWhite,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = content.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (content.body.isNotEmpty()) {
                Text(
                    text = content.body,
                    color = MutedWhite,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Pill("Open") { onAction(IslandAction.OpenSource) }
    }
}

@Composable
private fun ExpandedStatus(content: IslandContent.Status, onAction: (IslandAction) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(statusGlyph(content.kind), content.accent, 24.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            text = content.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = content.detail,
            color = MutedWhite,
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val action = content.action
        if (action != null) {
            Spacer(Modifier.height(9.dp))
            Pill(
                if (action == StatusAction.TurnOffTorch) "Turn off" else "Dismiss"
            ) {
                onAction(
                    if (action == StatusAction.TurnOffTorch) {
                        IslandAction.ToggleTorch
                    } else {
                        IslandAction.DismissStatus
                    }
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Pieces                                                              */
/* ------------------------------------------------------------------ */

private enum class GlyphKind {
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
}

@Composable
private fun Glyph(kind: GlyphKind, color: Color, size: Dp, modifier: Modifier = Modifier) {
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

            GlyphKind.Next, GlyphKind.Prev -> {
                val forward = kind == GlyphKind.Next
                val height = h * 0.54f
                val top = (h - height) / 2f
                val bottom = top + height
                val tri = w * 0.26f
                val path = Path()
                if (forward) {
                    path.moveTo(w * 0.14f, top)
                    path.lineTo(w * 0.14f + tri, h / 2f)
                    path.lineTo(w * 0.14f, bottom)
                } else {
                    path.moveTo(w * 0.86f, top)
                    path.lineTo(w * 0.86f - tri, h / 2f)
                    path.lineTo(w * 0.86f, bottom)
                }
                path.close()
                drawPath(path, color)

                val barWidth = w * 0.10f
                val left = if (forward) w * 0.82f else w * 0.18f - barWidth
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, height),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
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
private fun RoundButton(
    kind: GlyphKind,
    diameter: Dp,
    background: Color,
    iconColor: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(diameter)
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(kind, iconColor, diameter * 0.46f)
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 6.dp),
    ) {
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Artwork(bitmap: ImageBitmap?, size: Dp, radius: Dp) {
    val shape = RoundedCornerShape(radius)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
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
private fun Bars(color: Color, count: Int, height: Dp, playing: Boolean) {
    val transition = rememberInfiniteTransition(label = "bars")
    val phase by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(720, easing = LinearEasing), RepeatMode.Restart),
        label = "barsPhase",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(count) { index ->
            val wave = abs(sin(((phase + index * 0.27f) * 2f * PI).toDouble())).toFloat()
            val factor = if (playing) 0.28f + 0.72f * wave else 0.28f
            Box(
                Modifier
                    .width(2.5.dp)
                    .height(height * factor)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun ProgressBar(position: Long, duration: Long, color: Color) {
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
private fun Bolt(color: Color, size: Dp, pulse: Boolean) {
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
private fun chargeColor(percent: Int, full: Boolean): Color = when {
    full -> Green
    percent <= 20 -> Red
    percent < 50 -> Amber
    else -> Green
}

private fun statusGlyph(kind: StatusKind): GlyphKind = when (kind) {
    StatusKind.LowBattery -> GlyphKind.Battery
    StatusKind.Torch -> GlyphKind.Torch
    StatusKind.Ringer -> GlyphKind.Bell
    StatusKind.Headset -> GlyphKind.Headset
    StatusKind.Vpn -> GlyphKind.Shield
}

/** A progress bar you can drag to seek; the bar jumps to where your finger is. */
@Composable
private fun ScrubBar(position: Long, duration: Long, color: Color, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val live = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val fraction = dragging ?: live

    Box(
        Modifier
            .fillMaxWidth()
            .height(16.dp)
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

/* ------------------------------------------------------------------ */
/* Live values                                                         */
/* ------------------------------------------------------------------ */

@Composable
private fun rememberRemaining(endsAtMs: Long): Long {
    var remaining by remember(endsAtMs) {
        mutableLongStateOf((endsAtMs - System.currentTimeMillis()).coerceAtLeast(0L))
    }
    LaunchedEffect(endsAtMs) {
        while (remaining > 0L) {
            delay(500L)
            remaining = (endsAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
        }
    }
    return remaining
}

@Composable
private fun rememberLivePosition(content: IslandContent.Music): Long {
    var position by remember(content) { mutableLongStateOf(content.positionMs) }
    LaunchedEffect(content) {
        position = content.positionMs
        if (!content.playing) return@LaunchedEffect
        while (true) {
            delay(500L)
            val next = position + 500L
            position = if (content.durationMs > 0) next.coerceAtMost(content.durationMs) else next
        }
    }
    return position
}

private fun callElapsed(content: IslandContent.Call): Long =
    if (content.startedAtMs > 0L) (System.currentTimeMillis() - content.startedAtMs).coerceAtLeast(0L) else 0L

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${if (seconds < 10L) "0$seconds" else "$seconds"}"
}
