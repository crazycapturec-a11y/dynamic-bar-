package com.liquidglass.suite.launcher

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.lockscreen.NoticeActions
import com.liquidglass.suite.lockscreen.NoticeCard
import com.liquidglass.suite.lockscreen.NoticeDetail
import com.liquidglass.suite.lockscreen.rememberLockCardStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.liquidglass.suite.ui.motionBlur

/**
 * Banners waiting to slide down over whatever app is open (iOS banners), fed by
 * the notification listener while "Banners over apps" is on.
 */
object BannerQueue {
    private val _items = MutableStateFlow<List<ActiveNotice>>(emptyList())
    val items: StateFlow<List<ActiveNotice>> = _items.asStateFlow()

    private val _wantsFocus = MutableStateFlow(false)

    /** True while Inline Reply is typing, so the banner window takes the keyboard. */
    val wantsFocus: StateFlow<Boolean> = _wantsFocus.asStateFlow()

    private val _attached = MutableStateFlow(false)

    /** True while the island service's banner window is on screen. */
    val attached: StateFlow<Boolean> = _attached.asStateFlow()

    fun setAttached(on: Boolean) {
        _attached.value = on
        if (!on) clear()
    }

    fun post(notice: ActiveNotice) {
        _items.update { list -> (list.filter { it.key != notice.key } + notice).takeLast(MAX_WAITING) }
    }

    fun remove(key: String) {
        _items.update { list -> list.filter { it.key != key } }
        if (_items.value.isEmpty()) _wantsFocus.value = false
    }

    fun setFocus(focus: Boolean) {
        _wantsFocus.value = focus
    }

    fun clear() {
        _items.value = emptyList()
        _wantsFocus.value = false
    }

    private const val MAX_WAITING = 4
}

/**
 * The banner itself: a glass card that springs down from under the status bar.
 * Tap opens the app, flick up dismisses, pull down (or long-press) expands it
 * to the full message with its buttons and Inline Reply.
 */
@Composable
fun OverlayBanners() {
    val items by BannerQueue.items.collectAsState()
    val current = items.firstOrNull() ?: return
    val context = LocalContext.current
    val style = rememberLockCardStyle().copy(glass = true)
    // iOS 27: banners slide in from the left side of the screen.
    val fromLeft by com.liquidglass.suite.dynamicbar.IslandPrefs.slideFromLeft.collectAsState()
    val screenWidthPx = with(LocalDensity.current) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx()
    }

    key(current.key + current.postedAt) {
        val density = LocalDensity.current
        val hidden = with(density) { -160.dp.toPx() }
        val offset = remember { Animatable(if (fromLeft) 0f else hidden) }
        val slideX = remember { Animatable(if (fromLeft) -screenWidthPx else 0f) }
        val scope = rememberCoroutineScope()
        var leaving by remember { mutableStateOf(false) }
        var expanded by remember { mutableStateOf(false) }

        fun dismiss() {
            if (leaving) return
            leaving = true
            BannerQueue.setFocus(false)
            scope.launch {
                offset.animateTo(hidden, tween(220))
                BannerQueue.remove(current.key)
            }
        }

        // Timed out: back out to the left it came from (a flick up still sends it up).
        fun slideAway() {
            if (leaving) return
            if (!fromLeft) {
                dismiss()
                return
            }
            leaving = true
            BannerQueue.setFocus(false)
            scope.launch {
                slideX.animateTo(-screenWidthPx, tween(260))
                BannerQueue.remove(current.key)
            }
        }

        LaunchedEffect(expanded) {
            if (slideX.value != 0f) launch { slideX.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f)) }
            if (offset.value != 0f) offset.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 420f))
            if (expanded) return@LaunchedEffect
            // Settings → Notification time; "Until I tap" stays until you swipe or tap it.
            delay(com.liquidglass.suite.dynamicbar.IslandPrefs.noticeHoldMs() ?: return@LaunchedEffect)
            slideAway()
        }

        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .graphicsLayer {
                    translationY = offset.value
                    translationX = slideX.value
                    val side = if (screenWidthPx > 0f) (-slideX.value / screenWidthPx).coerceIn(0f, 1f) else 0f
                    val pull = maxOf((offset.value / hidden).coerceIn(0f, 1f), side)
                    alpha = 1f - pull * 0.6f
                    motionBlur(pull, 12.dp)
                    val s = 1f - pull * 0.06f
                    scaleX = s
                    scaleY = s
                }
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f))
                .pointerInput(current.key, expanded) {
                    var pulled = 0f
                    detectVerticalDragGestures(
                        onDragStart = { pulled = 0f },
                        onDragEnd = {
                            when {
                                offset.value < -24.dp.toPx() -> dismiss()
                                pulled > 36.dp.toPx() && !expanded -> {
                                    expanded = true
                                    scope.launch { offset.animateTo(0f, spring(0.7f, 500f)) }
                                }
                                else -> scope.launch { offset.animateTo(0f, spring(0.7f, 500f)) }
                            }
                        },
                    ) { change, drag ->
                        change.consume()
                        pulled += drag
                        val next = offset.value + if (drag > 0) drag * 0.25f else drag
                        scope.launch { offset.snapTo(next.coerceAtMost(28.dp.toPx())) }
                    }
                },
        ) {
            if (expanded) {
                NoticeDetail(
                    notice = current,
                    style = style,
                    onOpen = {
                        NoticeActions.open(context, current)
                        dismiss()
                    },
                    onDone = { dismiss() },
                    onReplyFocus = { BannerQueue.setFocus(it) },
                )
            } else {
                NoticeCard(current, style, onLongClick = { expanded = true }) {
                    NoticeActions.open(context, current)
                    dismiss()
                }
            }
        }
    }
}
