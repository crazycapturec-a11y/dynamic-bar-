package com.liquidglass.suite.dynamicbar

import android.os.SystemClock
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liquidglass.suite.ui.TabularDigits
import com.liquidglass.suite.R
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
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
    /** Changing this folds the island back to its resting pill (e.g. a tap outside it). */
    collapseKey: Int = 0,
    /** Lock / open-lock icon beside the camera while the island is idle on the lock screen. */
    lockBadge: LockBadge = LockBadge.None,
) {
    val expandable = content != IslandContent.Idle
    val badge = if (content == IslandContent.Idle) lockBadge else LockBadge.None
    var expanded by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(content::class) { expanded = false }
    LaunchedEffect(collapseKey) { expanded = false }
    // Timer expiry lives in IslandController, so it also fires while hidden.

    val open = expanded && expandable
    val baseWidth = when {
        open -> 348.dp
        badge == LockBadge.Unlocked -> 150.dp
        badge == LockBadge.Locked -> 128.dp
        else -> restingWidth(content)
    }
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
                if (badge != LockBadge.None) LockPill(badge) else Collapsed(content, onAction)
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

/** Resting pill on the lock screen: a lock left of the camera, an open lock when unlocked. */
@Composable
private fun LockPill(badge: LockBadge) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Crossfade(targetState = badge, animationSpec = tween(220), label = "lockBadge") { state ->
            Icon(
                painter = painterResource(
                    if (state == LockBadge.Unlocked) R.drawable.ic_cc_lock_open else R.drawable.ic_cc_lock
                ),
                contentDescription = if (state == LockBadge.Unlocked) "Unlocked" else "Locked",
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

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
                    text = formatTime(rememberCallElapsed(content)),
                    color = Green,
                    fontSize = 11.5.sp,
                    style = TabularDigits,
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
                    style = TabularDigits,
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
                val remaining = rememberRemaining(content.endsAt)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(GlyphKind.Clock, Cyan, 12.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatTime(remaining),
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularDigits,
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
                    text = if (content.incoming) "Incoming call" else formatTime(rememberCallElapsed(content)),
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
            style = TabularDigits,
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
    val remaining = rememberRemaining(content.endsAt)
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
            style = TabularDigits,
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

private fun statusGlyph(kind: StatusKind): GlyphKind = when (kind) {
    StatusKind.LowBattery -> GlyphKind.Battery
    StatusKind.Torch -> GlyphKind.Torch
    StatusKind.Ringer -> GlyphKind.Bell
    StatusKind.Headset -> GlyphKind.Headset
    StatusKind.Vpn -> GlyphKind.Shield
    StatusKind.TimerDone -> GlyphKind.Clock
}

/* ------------------------------------------------------------------ */
/* Live values                                                         */
/* ------------------------------------------------------------------ */

@Composable
private fun rememberRemaining(endsAt: Long): Long {
    var remaining by remember(endsAt) {
        mutableLongStateOf(IslandMath.remaining(endsAt, SystemClock.elapsedRealtime()))
    }
    LaunchedEffect(endsAt) {
        while (remaining > 0L) {
            delay(250L)
            remaining = IslandMath.remaining(endsAt, SystemClock.elapsedRealtime())
        }
    }
    return remaining
}

/** Extrapolates the player's last reported position, so the bar moves smoothly between reports. */
@Composable
private fun rememberLivePosition(content: IslandContent.Music): Long {
    fun now() = IslandMath.livePosition(
        positionMs = content.positionMs,
        updatedAt = content.positionUpdatedAt,
        speed = content.speed,
        playing = content.playing,
        durationMs = content.durationMs,
        now = SystemClock.elapsedRealtime(),
    )
    var position by remember(content) { mutableLongStateOf(now()) }
    LaunchedEffect(content) {
        position = now()
        if (!content.playing) return@LaunchedEffect
        while (true) {
            delay(250L)
            position = now()
        }
    }
    return position
}

/** Call duration that keeps counting, instead of a value frozen at the last recomposition. */
@Composable
private fun rememberCallElapsed(content: IslandContent.Call): Long {
    var elapsed by remember(content.startedAt) {
        mutableLongStateOf(IslandMath.elapsedSince(content.startedAt, SystemClock.elapsedRealtime()))
    }
    LaunchedEffect(content.startedAt) {
        if (content.startedAt <= 0L) return@LaunchedEffect
        while (true) {
            delay(500L)
            elapsed = IslandMath.elapsedSince(content.startedAt, SystemClock.elapsedRealtime())
        }
    }
    return elapsed
}

private fun formatTime(ms: Long): String = IslandMath.formatTime(ms)
