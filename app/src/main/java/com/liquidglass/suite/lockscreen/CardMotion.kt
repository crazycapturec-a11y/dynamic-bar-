package com.liquidglass.suite.lockscreen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.liquidglass.suite.ui.motionBlur

// iOS notification card motion: cards rise into place one after another,
// fan out of their stack, and slide away when swiped.

/**
 * The first time a card with this [key] shows, it rises [fromY] into place,
 * fading and growing from 94%, [index] × 45 ms after the one before it.
 * A negative [fromY] drops it out of the card above (stack fanning out).
 */
internal fun Modifier.cardAppear(key: Any, index: Int, fromY: Dp = 26.dp): Modifier = composed {
    // iOS 27: new notifications slide in from the left side of the screen
    // (a stack fanning out, fromY < 0, still drops down).
    val fromLeft by com.liquidglass.suite.dynamicbar.IslandPrefs.slideFromLeft.collectAsState()
    val sideways = fromLeft && fromY.value >= 0f
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(45L * index.coerceAtMost(6))
        progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 300f))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        motionBlur(1f - p, 10.dp)
        if (sideways) {
            translationX = -(1f - p) * size.width * 1.05f
        } else {
            translationY = (1f - p) * fromY.toPx()
        }
        val s = 0.94f + 0.06f * p
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin(0.5f, if (fromY.value < 0f) 0f else 1f)
    }
}

/**
 * Swipe a card sideways to clear it, like iOS: it follows the finger (with
 * resistance once past the edge of reason), and a long or fast swipe sends it
 * off the screen and calls [onClear]. A short one springs back.
 */
internal fun Modifier.swipeToClear(enabled: Boolean, onClear: () -> Unit): Modifier = composed {
    if (!enabled) return@composed this
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    this
        .pointerInput(Unit) {
            val tracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onDragEnd = {
                    val width = size.width.toFloat()
                    val velocity = tracker.calculateVelocity().x
                    val far = abs(offset.value) > width * 0.38f
                    val flung = abs(velocity) > 1_400f && velocity * offset.value > 0f
                    scope.launch {
                        if (far || flung) {
                            val target = if (offset.value < 0f) -width * 1.2f else width * 1.2f
                            offset.animateTo(target, tween(200))
                            onClear()
                            // If the app would not let it go, bring it back.
                            delay(700L)
                            offset.snapTo(0f)
                        } else {
                            offset.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f))
                        }
                    }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f, spring(0.72f, 420f)) } },
            ) { change, amount ->
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
                scope.launch { offset.snapTo(offset.value + amount) }
            }
        }
        .graphicsLayer {
            translationX = offset.value
            val width = size.width.coerceAtLeast(1f)
            alpha = (1f - abs(offset.value) / width * 0.8f).coerceIn(0f, 1f)
            // Softens as it slides away, like iOS.
            motionBlur(abs(offset.value) / width * 1.4f, 8.dp)
        }
}
