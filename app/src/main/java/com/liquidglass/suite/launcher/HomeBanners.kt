package com.liquidglass.suite.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.dynamicbar.sources.NoticeStore
import com.liquidglass.suite.lockscreen.CardStyle
import com.liquidglass.suite.lockscreen.NoticeCard
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.lockscreen.cardTextColor
import com.liquidglass.suite.lockscreen.rememberCardColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.liquidglass.suite.ui.motionBlur

/**
 * Lets the notification listener know a home-screen banner will show the
 * notification, so the island does not show the same one twice.
 */
object HomeBannerState {
    @Volatile
    var showing: Boolean = false
        internal set
}

/**
 * iOS home screen banners: a new notification slides down from the top as a
 * glass card. Tap to open it, flick it up to dismiss, or it leaves by itself
 * after a few seconds. Only notifications that would pop up (Filter & Summary)
 * get a banner, and only while the home screen is on screen.
 */
@Composable
fun HomeBanners(modifier: Modifier = Modifier) {
    val homeOn by NotifyPrefs.homeBanners.collectAsState()
    val everywhere by NotifyPrefs.bannersEverywhere.collectAsState()
    val overlay by BannerQueue.attached.collectAsState()
    // With "Banners over apps" the island service shows them (over home too).
    val enabled = homeOn && !(everywhere && overlay)
    val all by NoticeStore.items.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var resumed by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            HomeBannerState.showing = false
        }
    }
    LaunchedEffect(enabled, resumed) {
        HomeBannerState.showing = enabled && resumed
    }

    // Everything already posted when the home screen appears counts as seen.
    val seen = remember { HashMap<String, Long>() }
    val queue = remember { mutableStateListOf<ActiveNotice>() }
    var primed by remember { mutableStateOf(false) }
    LaunchedEffect(all, enabled, resumed) {
        if (!primed || !enabled || !resumed) {
            all.forEach { seen[it.key] = it.postedAt }
            primed = true
            if (!enabled || !resumed) queue.clear()
            return@LaunchedEffect
        }
        val now = System.currentTimeMillis()
        all.forEach { notice ->
            val before = seen[notice.key]
            seen[notice.key] = notice.postedAt
            val fresh = before == null || notice.postedAt > before
            if (fresh && BannerRules.wants(notice, now)) {
                queue.removeAll { it.key == notice.key }
                queue.add(notice)
            }
        }
        val live = all.mapTo(HashSet()) { it.key }
        seen.keys.retainAll(live)
    }

    val current = queue.firstOrNull() ?: return
    val brightness by NotifyPrefs.cardBrightness.collectAsState()
    val saturation by NotifyPrefs.cardSaturation.collectAsState()
    val hideText by NotifyPrefs.hideText.collectAsState()
    val style = CardStyle(
        fill = rememberCardColor(),
        text = cardTextColor(brightness, saturation),
        glass = true,
        hideText = hideText,
    )

    // One Animatable per banner so each one springs in fresh.
    androidx.compose.runtime.key(current.key + current.postedAt) {
        val density = LocalDensity.current
        val hidden = with(density) { -140.dp.toPx() }
        val offset = remember { Animatable(hidden) }
        val scope = rememberCoroutineScope()
        var leaving by remember { mutableStateOf(false) }

        fun dismiss() {
            if (leaving) return
            leaving = true
            scope.launch {
                offset.animateTo(hidden, tween(220))
                queue.remove(current)
            }
        }

        LaunchedEffect(Unit) {
            offset.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 420f))
            // Settings → Notification time; "Until I tap" stays until you swipe or tap it.
            delay(com.liquidglass.suite.dynamicbar.IslandPrefs.noticeHoldMs() ?: return@LaunchedEffect)
            dismiss()
        }

        Box(
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .graphicsLayer {
                    translationY = offset.value
                    val pull = (offset.value / hidden).coerceIn(0f, 1f)
                    alpha = 1f - pull * 0.6f
                    motionBlur(pull, 12.dp)
                    val s = 1f - pull * 0.06f
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(current.key) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (offset.value < -24.dp.toPx()) {
                                dismiss()
                            } else {
                                scope.launch { offset.animateTo(0f, spring(0.7f, 500f)) }
                            }
                        },
                    ) { change, drag ->
                        change.consume()
                        // Rubber-band downwards, free upwards.
                        val next = offset.value + if (drag > 0) drag * 0.25f else drag
                        scope.launch { offset.snapTo(next.coerceAtMost(28.dp.toPx())) }
                    }
                },
        ) {
            NoticeCard(current, style) {
                runCatching { current.contentIntent?.send() }.onFailure {
                    AppRepository.launchPackage(context, current.packageName)
                }
                dismiss()
            }
        }
    }
}

/** Which notifications get a home banner (kept pure for tests). */
object BannerRules {
    const val SHOW_MS = 4_500L
    const val FRESH_MS = 15_000L

    fun wants(notice: ActiveNotice, now: Long): Boolean =
        notice.verdict.popsUp &&
            !notice.isMedia &&
            !notice.ongoing &&
            (notice.title.isNotBlank() || notice.body.isNotBlank()) &&
            now - notice.postedAt in -FRESH_MS..FRESH_MS
}
