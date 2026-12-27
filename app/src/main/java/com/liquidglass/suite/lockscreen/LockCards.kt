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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import com.liquidglass.suite.notify.MuteRules
import com.liquidglass.suite.notify.SmartPrefs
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import com.liquidglass.suite.notify.DisplayAs
import com.liquidglass.suite.notify.NoticeRules
import com.liquidglass.suite.ui.glass
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.a11yLabel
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

    /**
     * The line under an iOS 16+ stack: "6 more from Slack, Yelp and LinkedIn".
     * [apps] are the app names of the notifications that are not shown.
     */
    fun moreFrom(apps: List<String>): String {
        if (apps.isEmpty()) return ""
        val names = apps.distinct()
        val list = when {
            names.size == 1 -> names[0]
            names.size <= 3 -> names.dropLast(1).joinToString(", ") + " and " + names.last()
            else -> names.take(2).joinToString(", ") + " and ${names.size - 2} others"
        }
        return "${apps.size} more from $list"
    }

    /** iOS Count: "1 Notification", "8 Notifications". */
    fun countLabel(count: Int): String = if (count == 1) "1 Notification" else "$count Notifications"
}

// iOS 26/27: rounder cards.
private val CardCorner = 26.dp
private val CardShape = RoundedCornerShape(CardCorner)

/**
 * iOS 16 view steps for the lock-screen notifications (pure, unit tested).
 * Swipe up: Count or Stack opens into the full list. Swipe down: the list
 * folds into a Stack, a Stack folds into just the count.
 */
object NoticeView {
    fun next(view: Int, up: Boolean): Int = if (up) {
        DisplayAs.LIST
    } else {
        when (view) {
            DisplayAs.LIST -> DisplayAs.STACK
            else -> DisplayAs.COUNT
        }
    }
}

/**
 * The notification area of the lock screen. Each app's notifications form a
 * stack; tap a stack to fan it out, tap a card to open it.
 *
 * iOS 16 control: swipe up on the cards to open the full list (and scroll it),
 * swipe down to fold it back into a stack and then into a count. Swipe a card
 * left for Options (mute, settings) and Clear, right to open; hold for the preview.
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
    /** iOS Display As: [DisplayAs.STACK], [DisplayAs.COUNT] or [DisplayAs.LIST]. */
    display: Int = DisplayAs.LIST,
    /** Lock screen: the open list scrolls inside this height, and a pull down at its top folds it. */
    scrollMax: androidx.compose.ui.unit.Dp? = null,
    /** Notification Centre: each new value folds the open list back (its own scroll saw a pull down). */
    collapseTick: Int = 0,
    onOpen: (ActiveNotice) -> Unit,
) {
    val stacks = remember(notices, group, messengersFirst) { NoticeGrouping.arrange(notices, group, messengersFirst) }
    val haptics = LocalHapticFeedback.current
    // iOS "Options": a small glass menu under the card (mute, settings).
    var optionsFor by remember { mutableStateOf<String?>(null) }
    val options: (ActiveNotice) -> Unit = { notice ->
        optionsFor = if (optionsFor == notice.key) null else notice.key
    }
    var expanded by remember { mutableStateOf<String?>(null) }
    val open = stacks.firstOrNull { it.first().packageName == expanded && it.size > 1 }

    // What shows right now: starts as the Display As setting, swipes change it.
    var view by remember(display) { mutableIntStateOf(display) }
    // "N more" tapped, or swiped up past the end: every stack shows.
    var moreOpen by remember { mutableStateOf(false) }
    fun step(up: Boolean) {
        val next = NoticeView.next(view, up)
        if (next != view) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            view = next
            expanded = null
            optionsFor = null
            if (!up) moreOpen = false
        }
    }
    LaunchedEffect(notices.isEmpty()) {
        if (notices.isEmpty()) {
            view = display
            moreOpen = false
        }
    }
    val seenTick = remember { mutableIntStateOf(collapseTick) }
    LaunchedEffect(collapseTick) {
        if (collapseTick != seenTick.intValue) {
            seenTick.intValue = collapseTick
            if (view == DisplayAs.LIST && display != DisplayAs.LIST) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                view = display
                expanded = null
                moreOpen = false
            }
        }
    }

    if (view != DisplayAs.LIST && notices.isNotEmpty()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalSwipe(view) { up -> step(up) }
                .animateContentSize(spring(dampingRatio = 0.82f, stiffness = 420f)),
        ) {
            if (view == DisplayAs.COUNT) {
                CountPill(notices.size, style) { step(up = true) }
            } else {
                val top = notices.maxByOrNull { it.postedAt }
                OneStack(
                    notices,
                    style,
                    onPreview,
                    onOptions = options,
                    clearLabel = if (notices.size > 1) "Clear All" else "Clear",
                    onExpand = { step(up = true) },
                    onOpen = onOpen,
                )
                if (top != null && optionsFor == top.key) {
                    OptionsMenu(top, style) { optionsFor = null }
                }
            }
        }
        return
    }

    // The open list. On the lock screen it scrolls; a pull down at its top folds it,
    // a push up past its end shows the stacks that were folded into "N more".
    val scroll = rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pullLimit = with(density) { 64.dp.toPx() }
    val hidden = if (moreOpen) 0 else stacks.drop(limit).sumOf { it.size }
    val hiddenNow by rememberUpdatedState(hidden)
    val fold = remember(view) {
        object : NestedScrollConnection {
            var down = 0f
            var up = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f) down += available.y else if (consumed.y != 0f) down = 0f
                if (available.y < 0f) up -= available.y else if (consumed.y != 0f) up = 0f
                if (down > pullLimit) {
                    down = 0f
                    step(up = false)
                } else if (up > pullLimit && hiddenNow > 0) {
                    up = 0f
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    moreOpen = true
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                down = 0f
                up = 0f
                return Velocity.Zero
            }
        }
    }

    if (display != DisplayAs.LIST && notices.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .glass(corner = 16.dp, tint = Color.White.copy(alpha = 0.14f), clear = true)
                    .clickable(role = Role.Button, onClickLabel = "Show less") {
                        expanded = null
                        moreOpen = false
                        view = display
                    }
                    .a11yLabel("Show less")
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text("Show less", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.82f, stiffness = 420f))
            .then(
                if (scrollMax != null) {
                    Modifier
                        .heightIn(max = scrollMax)
                        .nestedScroll(fold)
                        .verticalScroll(scroll)
                } else {
                    Modifier
                }
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (open != null) {
            // iOS 26: the app's name, then glass "Show less" and × pills.
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    open.first().app,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .glass(corner = 16.dp, tint = Color.White.copy(alpha = 0.14f), clear = true)
                        .clickable(role = Role.Button, onClickLabel = "Show less") { expanded = null }
                        .a11yLabel("Show less")
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text("Show less", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                if (open.none { it.ongoing }) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .glass(circle = true, tint = Color.White.copy(alpha = 0.14f), clear = true)
                            .clickable(role = Role.Button, onClickLabel = "Clear ${open.first().app}") {
                                expanded = null
                                NotificationRelay.dismiss(open.map { it.key })
                            }
                            .a11yLabel("Clear ${open.first().app}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_cc_close),
                            contentDescription = "Clear ${open.first().app}",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            // The stack fans out: each card drops out of the one above it.
            open.take(if (scrollMax != null) open.size else 5).forEachIndexed { i, notice ->
                SwipeCard(
                    clearable = !notice.ongoing,
                    onClear = { NotificationRelay.dismiss(listOf(notice.key)) },
                    onOptions = { options(notice) },
                    onOpen = { onOpen(notice) },
                    modifier = Modifier.cardAppear("open:" + notice.key, i, fromY = (-18 - 14 * i).dp),
                ) {
                    NoticeCard(notice, style, count = 1, onLongClick = onPreview?.let { { it(notice) } }) { onOpen(notice) }
                }
                if (optionsFor == notice.key) OptionsMenu(notice, style) { optionsFor = null }
            }
        } else {
            stacks.take(if (moreOpen) stacks.size else limit).forEachIndexed { i, stack ->
                // A new notification rises into place; swipe a stack away to clear it.
                SwipeCard(
                    clearable = stack.none { it.ongoing },
                    onClear = { NotificationRelay.dismiss(stack.map { it.key }) },
                    onOptions = { options(stack.first()) },
                    onOpen = { onOpen(stack.first()) },
                    clearLabel = if (stack.size > 1) "Clear All" else "Clear",
                    modifier = Modifier.cardAppear(stack.first().key, i),
                ) {
                    NoticeStack(stack, style, onLongClick = onPreview?.let { { it(stack.first()) } }) {
                        if (stack.size > 1) expanded = stack.first().packageName else onOpen(stack.first())
                    }
                }
                if (optionsFor == stack.first().key) OptionsMenu(stack.first(), style) { optionsFor = null }
            }
            if (hidden > 0) {
                // Tap (or push the list up) to see the rest.
                Text(
                    "$hidden more",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "Show more notifications") { moreOpen = true }
                        .a11yLabel("Show $hidden more notifications")
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** A vertical swipe on folded cards: up opens the list, down folds further. Taps and side swipes still reach the cards. */
private fun Modifier.verticalSwipe(key: Any, onSwipe: (up: Boolean) -> Unit): Modifier = pointerInput(key) {
    val limit = 36.dp.toPx()
    var total = 0f
    detectVerticalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = {
            if (total < -limit) onSwipe(true) else if (total > limit) onSwipe(false)
            total = 0f
        },
        onDragCancel = { total = 0f },
    ) { change, delta ->
        // Taken here, so the lock screen does not unlock and the page does not scroll.
        change.consume()
        total += delta
    }
}

/**
 * iOS 16 "Options" after a swipe left: Mute for 1 Hour, Mute for Today and
 * View Settings, in a small glass menu under the card.
 */
@Composable
private fun OptionsMenu(notice: ActiveNotice, style: CardStyle, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun muteFor(ms: Long, said: String) {
        SmartPrefs.mute(notice.packageName, ms)
        android.widget.Toast.makeText(context, "${notice.app} $said", android.widget.Toast.LENGTH_SHORT).show()
        onClose()
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .padding(top = 2.dp, end = 6.dp)
                .width(250.dp)
                .cardSurface(style)
                .clip(CardShape),
        ) {
            OptionsRow("Mute for 1 Hour", "\uD83D\uDD15", style) {
                muteFor(MuteRules.HOUR_MS, "muted for an hour")
            }
            OptionsLine(style)
            OptionsRow("Mute for Today", "\uD83D\uDD15", style) {
                val now = System.currentTimeMillis()
                muteFor(MuteRules.untilMidnight(now, java.util.TimeZone.getDefault().getOffset(now).toLong()), "muted until tomorrow")
            }
            OptionsLine(style)
            OptionsRow("View Settings", "\u2699\uFE0F", style) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, notice.packageName)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                onClose()
            }
        }
    }
}

@Composable
private fun OptionsRow(label: String, glyph: String, style: CardStyle, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .a11yLabel(label)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = style.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(glyph, fontSize = 15.sp)
    }
}

@Composable
private fun OptionsLine(style: CardStyle) {
    Box(Modifier.fillMaxWidth().height(0.6.dp).background(style.text.copy(alpha = 0.15f)))
}

/**
 * iOS 16+ "Stack": every notification in one pile. The newest card is on top,
 * the next one peeks out under it with a single line, and a thin card at the
 * bottom says "6 more from Slack, Yelp and LinkedIn". Tap to see them all.
 */
@Composable
private fun OneStack(
    notices: List<ActiveNotice>,
    style: CardStyle,
    onPreview: ((ActiveNotice) -> Unit)?,
    onOptions: (ActiveNotice) -> Unit,
    clearLabel: String = "Clear",
    onExpand: () -> Unit,
    onOpen: (ActiveNotice) -> Unit,
) {
    val sorted = remember(notices) { notices.sortedByDescending { it.postedAt } }
    val top = sorted.first()
    val second = sorted.getOrNull(1)
    val rest = sorted.drop(2)
    val tap = { if (sorted.size > 1) onExpand() else onOpen(top) }
    val clearable = sorted.filter { !it.ongoing }
    val peek = if (second != null) 34.dp else 0.dp
    val more = if (rest.isNotEmpty()) 22.dp else 0.dp
    SwipeCard(
        clearable = clearable.isNotEmpty(),
        onClear = { NotificationRelay.dismiss(clearable.map { it.key }) },
        onOptions = { onOptions(top) },
        onOpen = tap,
        clearLabel = clearLabel,
        modifier = Modifier.cardAppear("stack:" + top.key, 0),
    ) {
        Box(Modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.82f, stiffness = 420f))) {
            if (rest.isNotEmpty()) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 26.dp)
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .cardSurface(style, alphaScale = 0.7f)
                        .clip(CardShape)
                        .clickable(role = Role.Button, onClickLabel = "Expand notifications", onClick = onExpand)
                        .a11yLabel("Expand notifications"),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Text(
                        NoticeGrouping.moreFrom(rest.map { it.app }),
                        color = style.text.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 4.dp),
                    )
                }
            }
            if (second != null) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = more)
                        .padding(horizontal = 12.dp)
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .cardSurface(style, alphaScale = 0.86f)
                        .clip(CardShape)
                        .clickable(role = Role.Button, onClickLabel = "Expand notifications", onClick = onExpand)
                        .a11yLabel("Expand notifications")
                        .padding(start = 14.dp, end = 14.dp, bottom = if (rest.isNotEmpty()) 13.dp else 9.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(style.text.copy(alpha = 0.10f))) {
                        second.icon?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        second.title.ifBlank { second.app },
                        color = style.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (style.hideText) second.app else second.body,
                        color = style.text.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(ago(second.postedAt), color = style.text.copy(alpha = 0.55f), fontSize = 12.sp)
                }
            }
            Box(Modifier.padding(bottom = peek + more)) {
                NoticeCard(top, style, count = 1, onLongClick = onPreview?.let { { it(top) } }, onClick = tap)
            }
        }
    }
}

/** iOS "Count": just how many there are; tap to see them. */
@Composable
private fun CountPill(count: Int, style: CardStyle, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .defaultMinSize(minHeight = 48.dp)
                .cardSurface(style)
                .clip(CardShape)
                .clickable(role = Role.Button, onClickLabel = "Show notifications", onClick = onClick)
                .a11yLabel("Show ${NoticeGrouping.countLabel(count)}")
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(NoticeGrouping.countLabel(count), color = style.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text("\u2303", color = style.text.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NoticeStack(stack: List<ActiveNotice>, style: CardStyle, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    // iOS: up to two thinner glass cards peek out under the top one.
    val behind = (stack.size - 1).coerceIn(0, 2)
    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp * behind)) {
        for (layer in behind downTo 1) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 8.dp * layer)
                    .padding(horizontal = 12.dp * layer)
                    .fillMaxWidth()
                    .height(40.dp)
                    .cardSurface(style, alphaScale = 0.8f - 0.2f * layer),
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
    val haptics = LocalHapticFeedback.current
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
            .heightIn(min = 48.dp)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = "Open notification",
                onClick = onClick,
                // iOS Haptic Touch: a firm tick as the preview opens.
                onLongClick = onLongClick?.let { preview ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        preview()
                    }
                },
            )
            .semantics {
                contentDescription = listOfNotNull(
                    notice.app,
                    notice.title.takeIf { it.isNotBlank() },
                    notice.body.takeIf { it.isNotBlank() },
                ).joinToString(", ")
                role = Role.Button
            }
            .padding(start = 14.dp * k, end = 16.dp * k, top = 12.dp * k, bottom = 12.dp * k),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // iOS 26: a 38 pt app icon on the left, title and time on one line,
        // up to four lines of text under it.
        Box(
            Modifier
                .size(38.dp * k)
                .clip(RoundedCornerShape(9.dp * k))
                .background(style.text.copy(alpha = 0.10f)),
        ) {
            notice.icon?.let { Image(bitmap = it, contentDescription = notice.app, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(12.dp * k))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = notice.title.ifBlank { notice.app },
                    color = style.text,
                    fontSize = 15.sp * k,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(ago(notice.postedAt), color = style.text.copy(alpha = 0.6f), fontSize = 13.sp * k)
            }
            val body = when {
                style.hideText -> if (count > 1) "$count notifications" else notice.app
                count > 1 -> "${notice.body.ifBlank { notice.app }}\n${count - 1} more"
                else -> notice.body.ifBlank { notice.app }
            }
            Text(
                text = body,
                color = style.text.copy(alpha = if (style.hideText) 0.6f else 0.9f),
                fontSize = 15.sp * k,
                lineHeight = 19.sp * k,
                maxLines = if (count > 1) 2 else 4,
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
            .defaultMinSize(minHeight = 48.dp)
            .cardSurface(style)
            .clip(CardShape)
            .clickable(role = Role.Button, onClickLabel = "Open live activity", onClick = onClick)
            .a11yLabel(listOfNotNull(notice.app, notice.title.takeIf { it.isNotBlank() }).joinToString(", "))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(style.text.copy(alpha = 0.10f))) {
                notice.icon?.let { Image(bitmap = it, contentDescription = notice.app, modifier = Modifier.fillMaxSize()) }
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
            .padding(start = 14.dp * k, end = 14.dp * k, top = 14.dp * k, bottom = 10.dp * k),
    ) {
        // iOS 26 player: artwork, title and artist, the time bar with times,
        // then big white controls with AirPlay on the right.
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showArt) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "Open music player", onClick = onArt)
                        .a11yLabel("Open music player"),
                ) {
                    Artwork(music.artwork, 54.dp * k, 12.dp, description = music.title)
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    music.title,
                    color = style.text,
                    fontSize = (16f * k).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    music.artist,
                    color = style.text.copy(alpha = 0.62f),
                    fontSize = (15f * k).sp,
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
            Spacer(Modifier.height(12.dp * k))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(clock(position), color = style.text.copy(alpha = 0.6f), fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    ScrubBar(position, music.durationMs, style.text) { MediaActions.seekTo(it) }
                }
                Spacer(Modifier.width(8.dp))
                Text("-" + clock(music.durationMs - position), color = style.text.copy(alpha = 0.6f), fontSize = 11.sp)
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
                Modifier.padding(top = 4.dp * k),
                horizontalArrangement = Arrangement.spacedBy(34.dp * k),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(GlyphKind.Prev, 42.dp * k, Color.Transparent, iconColor = style.text) { MediaActions.previous() }
                RoundButton(
                    if (music.playing) GlyphKind.Pause else GlyphKind.Play,
                    50.dp * k,
                    Color.Transparent,
                    iconColor = style.text,
                ) { MediaActions.toggle() }
                RoundButton(GlyphKind.Next, 42.dp * k, Color.Transparent, iconColor = style.text) { MediaActions.next() }
            }
            AccessibleIconButton(
                label = "Audio output",
                visualSize = 30.dp,
                modifier = Modifier.align(Alignment.CenterEnd),
                onClick = onOutput,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_cc_airplay),
                    contentDescription = null,
                    tint = style.text.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp),
                )
            }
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
            .clickable(role = Role.Button, onClickLabel = "Open music player", onClick = onClick)
            .a11yLabel("Open music player"),
    ) {
        Artwork(music.artwork, size, 26.dp, description = music.title)
    }
}

private fun clock(ms: Long): String {
    val seconds = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
