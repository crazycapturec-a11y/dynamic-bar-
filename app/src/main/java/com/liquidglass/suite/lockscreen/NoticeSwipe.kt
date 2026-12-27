package com.liquidglass.suite.lockscreen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.ui.glass
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.a11yLabel
import com.liquidglass.suite.ui.motionBlur
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Where a released swipe goes (pure, unit tested). */
enum class SwipeEnd { Back, Reveal, Clear, Open }

object SwipeRules {
    /**
     * iOS: a short swipe left shows Options and Clear, a long or fast one
     * clears, a swipe right opens. [offset] and [velocity] in px, [reveal]
     * is the width of the two buttons.
     */
    fun end(offset: Float, velocity: Float, width: Float, reveal: Float, clearable: Boolean): SwipeEnd = when {
        offset < 0f && clearable && (offset < -width * 0.6f || (velocity < -2_200f && offset < -reveal * 0.6f)) -> SwipeEnd.Clear
        offset < -reveal * 0.45f -> SwipeEnd.Reveal
        offset > width * 0.32f || (velocity > 1_800f && offset > width * 0.12f) -> SwipeEnd.Open
        else -> SwipeEnd.Back
    }
}

/**
 * An iOS 26 notification row: swipe left a little for the glass "Options"
 * and "Clear" buttons, all the way to clear it, swipe right to open it.
 * Tapping while the buttons show just slides it back.
 */
@Composable
fun SwipeCard(
    clearable: Boolean,
    onClear: () -> Unit,
    onOptions: (() -> Unit)?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** iOS says "Clear All" on a stack. */
    clearLabel: String = "Clear",
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val density = LocalDensity.current
    val buttonWidth = 84.dp
    val gap = 8.dp
    val buttons = (if (onOptions != null) 1 else 0) + (if (clearable) 1 else 0)
    val reveal = with(density) { (buttonWidth * buttons + gap * (buttons + 1)).toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val clear by rememberUpdatedState(onClear)
    val open by rememberUpdatedState(onOpen)

    fun back() {
        scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 480f)) }
    }

    Box(modifier.fillMaxWidth()) {
        // The glass buttons under the card, fading in as it slides.
        if (buttons > 0) {
            Row(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val shown = (-offset.value / reveal.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        alpha = shown
                        val s = 0.8f + 0.2f * shown
                        scaleX = s
                        scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                    },
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onOptions != null) {
                    SwipeButton("Options", Modifier.width(buttonWidth)) {
                        back()
                        onOptions()
                    }
                }
                if (clearable) {
                    SwipeButton(clearLabel, Modifier.width(buttonWidth)) {
                        scope.launch {
                            offset.animateTo(-reveal * 4f, tween(200))
                            clear()
                            delay(700L)
                            offset.snapTo(0f)
                        }
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = offset.value
                    val width = size.width.coerceAtLeast(1f)
                    if (offset.value < -reveal) {
                        alpha = (1f - (-offset.value - reveal) / width).coerceIn(0f, 1f)
                        motionBlur((-offset.value - reveal) / width, 8.dp)
                    }
                }
                .pointerInput(clearable, reveal) {
                    val tracker = VelocityTracker()
                    // iOS ticks once when a long swipe left will clear, and once when the buttons lock open.
                    var clearArmed = false
                    var revealArmed = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            clearArmed = false
                            revealArmed = offset.value < -reveal * 0.45f
                        },
                        onDragEnd = {
                            val width = size.width.toFloat()
                            val velocity = tracker.calculateVelocity().x
                            when (SwipeRules.end(offset.value, velocity, width, reveal, clearable)) {
                                SwipeEnd.Clear -> scope.launch {
                                    offset.animateTo(-width * 1.3f, tween(200))
                                    clear()
                                    delay(700L)
                                    offset.snapTo(0f)
                                }
                                SwipeEnd.Reveal -> scope.launch {
                                    offset.animateTo(-reveal, spring(dampingRatio = 0.8f, stiffness = 500f))
                                }
                                SwipeEnd.Open -> {
                                    back()
                                    open()
                                }
                                SwipeEnd.Back -> back()
                            }
                        },
                        onDragCancel = { back() },
                    ) { change, amount ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        val next = offset.value + amount
                        // Rubber band to the right, so it never feels like it's going away.
                        val damped = if (next > 0f) offset.value + amount * 0.55f else next
                        scope.launch { offset.snapTo(damped) }
                        val clearNow = clearable && damped < -size.width * 0.6f
                        val revealNow = damped < -reveal * 0.45f
                        if (clearNow != clearArmed || (revealNow && !revealArmed)) {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        }
                        clearArmed = clearNow
                        revealArmed = revealNow
                    }
                },
        ) {
            content()
            // While the buttons show, a tap on the card slides it back instead of opening.
            if (abs(offset.value) > 1f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = "Close notification actions",
                            onClick = { back() },
                        )
                        .a11yLabel("Close notification actions"),
                )
            }
        }
    }
}

@Composable
private fun SwipeButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    AccessibleTextButton(
        label = label,
        modifier = modifier.fillMaxHeight(),
        background = Color.White.copy(alpha = 0.14f),
        onClick = onClick,
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
