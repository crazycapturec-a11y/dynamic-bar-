package com.liquidglass.suite.lockscreen

import android.os.SystemClock
import androidx.compose.animation.animateContentSize
import com.liquidglass.suite.dynamicbar.sources.NotificationRelay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.Artwork
import com.liquidglass.suite.dynamicbar.GlyphKind
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.RoundButton
import com.liquidglass.suite.dynamicbar.ScrubBar
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.notify.NoticeRules
import com.liquidglass.suite.ui.glass
import kotlinx.coroutines.delay

/** How notification cards are painted, from the Cards page. */
data class CardStyle(
    val fill: Color = Color(0xFF1C1C1F).copy(alpha = 0.72f),
    val text: Color = Color.White,
    /** Liquid Glass behind the colour instead of a flat fill. */
    val glass: Boolean = true,
    /** "Hide text": only the app and the sender are shown. */
    val hideText: Boolean = false,
    /** iOS 26 clear Liquid Glass: the sharp wallpaper bends through the card instead of a frosted one. */
    val clearGlass: Boolean = false,
)

/** Groups and orders lock-screen notifications like iOS. Pure, unit tested. */
object NoticeGrouping {

    /**
     * One list per stack, newest stack first. With [group] off every
     * notification is its own stack. [messengersFirst] lifts chats above the rest.
     */
    fun arrange(notices: List<ActiveNotice>, group: Boolean, messengersFirst: Boolean): List<List<ActiveNotice>> {
        val sorted = notices.sortedByDescending { it.postedAt }
        val stacks = if (group) {
            sorted.groupBy { it.packageName }.values.map { it.sortedByDescending { n -> n.postedAt } }
        } else {
            sorted.map { listOf(it) }
        }
        val byTime = stacks.sortedByDescending { it.first().postedAt }
        if (!messengersFirst) return byTime
        val (chats, rest) = byTime.partition { NoticeRules.isMessenger(it.first().packageName, it.first().category) }
        return chats + rest
    }
}

private val CardCorner = 20.dp
private val CardShape = RoundedCornerShape(CardCorner)

/**
 * The notification area of the lock screen. Each app's notifications form a
 * stack; tap a stack to fan it out, tap a card to open it.
 */
@Composable
fun NoticeStacks(
    notices: List<ActiveNotice>,
    style: CardStyle,
    group: Boolean,
    messengersFirst: Boolean,
    /** How many stacks show before the rest fold into "N more". */
    limit: Int = 3,
    /** Long-press a card: the iOS preview (full text, picture, Reply). */
    onPreview: ((ActiveNotice) -> Unit)? = null,
    onOpen: (ActiveNotice) -> Unit,
) {
    val stacks = remember(notices, group, messengersFirst) { NoticeGrouping.arrange(notices, group, messengersFirst) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val open = stacks.firstOrNull { it.first().packageName == expanded && it.size > 1 }

    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.82f, stiffness = 420f)),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (open != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    open.first().app,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Show less",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable { expanded = null }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            // The stack fans out: each card drops out of the one above it.
            open.take(5).forEachIndexed { i, notice ->
                Box(
                    Modifier
                        .cardAppear("open:" + notice.key, i, fromY = (-18 - 14 * i).dp)
                        .swipeToClear(!notice.ongoing) { NotificationRelay.dismiss(listOf(notice.key)) },
                ) {
                    NoticeCard(notice, style, count = 1, onLongClick = onPreview?.let { { it(notice) } }) { onOpen(notice) }
                }
            }
        } else {
            stacks.take(limit).forEachIndexed { i, stack ->
                // A new notification rises into place; swipe a stack away to clear it.
                Box(
                    Modifier
                        .cardAppear(stack.first().key, i)
                        .swipeToClear(stack.none { it.ongoing }) { NotificationRelay.dismiss(stack.map { it.key }) },
                ) {
                    NoticeStack(stack, style, onLongClick = onPreview?.let { { it(stack.first()) } }) {
                        if (stack.size > 1) expanded = stack.first().packageName else onOpen(stack.first())
                    }
                }
            }
            val hidden = stacks.drop(limit).sumOf { it.size }
            if (hidden > 0) {
                Text(
                    "$hidden more",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
private fun NoticeStack(stack: List<ActiveNotice>, style: CardStyle, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val behind = (stack.size - 1).coerceIn(0, 2)
    Box(Modifier.fillMaxWidth().padding(bottom = 6.dp * behind)) {
        for (layer in behind downTo 1) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 6.dp * layer)
                    .padding(horizontal = 9.dp * layer)
                    .fillMaxWidth()
                    .height(32.dp)
                    .cardSurface(style, alphaScale = 0.75f - 0.15f * layer),
            )
        }
        NoticeCard(stack.first(), style, count = stack.size, onLongClick = onLongClick, onClick = onClick)
    }
}

private fun Modifier.cardSurface(style: CardStyle, alphaScale: Float = 1f): Modifier {
    val fill = style.fill.copy(alpha = style.fill.alpha * alphaScale)
    return if (style.glass) {
        this.glass(corner = CardCorner, tint = fill, clear = style.clearGlass)
    } else {
        this
            .clip(CardShape)
            .background(fill)
            .border(
                0.8.dp,
                Brush.verticalGradient(0f to Color.White.copy(alpha = 0.40f), 1f to Color.White.copy(alpha = 0.10f)),
                CardShape,
            )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NoticeCard(
    notice: ActiveNotice,
    style: CardStyle,
    count: Int = 1,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    // iOS size: a compact card that scales a little with the screen.
    val k = (LocalConfiguration.current.screenHeightDp / 820f).coerceIn(0.88f, 1f)
    // iOS: no ripple; the card sinks a little under the finger and springs back.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "cardPress",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .cardSurface(style)
            .clip(CardShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 12.dp * k, vertical = 9.dp * k),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp * k)
                .clip(RoundedCornerShape(8.dp * k))
                .background(style.text.copy(alpha = 0.10f)),
        ) {
            notice.icon?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(10.dp * k))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = notice.title.ifBlank { notice.app },
                    color = style.text,
                    fontSize = 14.sp * k,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(ago(notice.postedAt), color = style.text.copy(alpha = 0.55f), fontSize = 12.sp * k)
            }
            val body = when {
                style.hideText -> if (count > 1) "$count notifications" else notice.app
                count > 1 -> "${notice.body.ifBlank { notice.app }}\n${count - 1} more"
                else -> notice.body.ifBlank { notice.app }
            }
            Text(
                text = body,
                color = style.text.copy(alpha = if (style.hideText) 0.6f else 0.86f),
                fontSize = 13.5.sp * k,
                lineHeight = 17.sp * k,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun ago(postedAt: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = ((now - postedAt) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}

/* ------------------------------------------------------------------ */
/* Live Activities                                                     */
/* ------------------------------------------------------------------ */

/** Navigation, rides, deliveries, timers: a card that stays at the top of the list. */
@Composable
fun LiveActivityCard(notice: ActiveNotice, style: CardStyle, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .cardSurface(style)
            .clip(CardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(style.text.copy(alpha = 0.10f))) {
                notice.icon?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                notice.app,
                color = style.text.copy(alpha = 0.7f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF34C759)))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            notice.title,
            color = style.text,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (notice.body.isNotBlank() && !style.hideText) {
            Text(
                notice.body,
                color = style.text.copy(alpha = 0.8f),
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val progress = notice.progress
        if (progress != null) {
            Spacer(Modifier.height(10.dp))
            Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(style.text.copy(alpha = 0.18f), size = size, cornerRadius = radius)
                if (progress >= 0f) {
                    drawRoundRect(
                        Color(0xFF34C759),
                        size = Size(size.width * progress, size.height),
                        cornerRadius = radius,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Player                                                              */
/* ------------------------------------------------------------------ */

/** The lock screen media player, like iOS: artwork, title, scrub bar and controls. */
/** Where the track is now, ticking twice a second while it plays. */
@Composable
internal fun rememberLivePosition(music: IslandContent.Music): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(music.playing) {
        while (music.playing) {
            now = SystemClock.elapsedRealtime()
            delay(500L)
        }
    }
    return if (music.playing && music.positionUpdatedAt > 0L) {
        (music.positionMs + ((now - music.positionUpdatedAt) * music.speed).toLong())
            .coerceAtMost(if (music.durationMs > 0) music.durationMs else Long.MAX_VALUE)
    } else {
        music.positionMs
    }
}

/**
 * Lock screen player card. With [showArt] the artwork sits in the card
 * (compact player); without it the big artwork is drawn above the card, as in
 * the iOS lock screen. Tapping the artwork switches between the two.
 */
@Composable
fun LockPlayer(
    music: IslandContent.Music,
    style: CardStyle,
    showArt: Boolean = true,
    onArt: () -> Unit = {},
    onOutput: () -> Unit = {},
) {
    val position = rememberLivePosition(music)
    // iOS keeps the lock player small. Size it to the screen: phones shorter
    // than ~800dp get a slightly tighter card.
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val k = (screen / 820f).coerceIn(0.82f, 1f)
    Column(
        Modifier
            .fillMaxWidth()
            .cardSurface(style)
            .padding(horizontal = 14.dp * k, vertical = 11.dp * k),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showArt) {
                Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onArt)) {
                    Artwork(music.artwork, 40.dp * k, 8.dp)
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    music.title,
                    color = style.text,
                    fontSize = (14.5f * k).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    music.artist,
                    color = style.text.copy(alpha = 0.62f),
                    fontSize = (13f * k).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_cc_waveform),
                contentDescription = null,
                tint = (if (music.playing) music.accent else style.text).copy(alpha = if (music.playing) 0.95f else 0.4f),
                modifier = Modifier.size(18.dp),
            )
        }
        if (music.durationMs > 0) {
            Spacer(Modifier.height(6.dp * k))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(clock(position), color = style.text.copy(alpha = 0.55f), fontSize = 10.sp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    ScrubBar(position, music.durationMs, style.text) { MediaActions.seekTo(it) }
                }
                Spacer(Modifier.width(8.dp))
                Text("-" + clock(music.durationMs - position), color = style.text.copy(alpha = 0.55f), fontSize = 10.sp)
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp * k),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(GlyphKind.Prev, 36.dp * k, Color.Transparent, style.text) { MediaActions.previous() }
                RoundButton(
                    if (music.playing) GlyphKind.Pause else GlyphKind.Play,
                    42.dp * k,
                    Color.Transparent,
                    style.text,
                ) { MediaActions.toggle() }
                RoundButton(GlyphKind.Next, 36.dp * k, Color.Transparent, style.text) { MediaActions.next() }
            }
            Icon(
                painter = painterResource(R.drawable.ic_cc_airplay),
                contentDescription = "Audio output",
                tint = style.text.copy(alpha = 0.8f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOutput)
                    .padding(6.dp),
            )
        }
    }
}

/** The big iOS lock screen artwork; tap it for the compact player. */
@Composable
fun LockArtwork(music: IslandContent.Music, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .shadow(24.dp, RoundedCornerShape(26.dp), clip = false)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick),
    ) {
        Artwork(music.artwork, size, 26.dp)
    }
}

private fun clock(ms: Long): String {
    val seconds = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
