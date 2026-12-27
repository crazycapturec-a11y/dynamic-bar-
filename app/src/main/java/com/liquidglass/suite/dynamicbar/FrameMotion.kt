package com.liquidglass.suite.dynamicbar

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * A float that animates on Compose's raw frame clock.
 *
 * Compose's own animation APIs read Android's animator duration scale out of
 * the animation's coroutine context, and that scale can be 0 — Samsung sets it
 * in power saving, and Accessibility → "Remove animations" does the same. At 0
 * every `animate*AsState`, `Animatable` and `AnimatedContent` reaches its end
 * value in a single frame, so the island snapped open instead of springing and
 * motion blur never got a frame to show.
 *
 * Frame callbacks provide the schedule, while timing reads `System.nanoTime()`
 * directly: a `MotionDurationScale` can scale the timestamp supplied to the
 * callback. Anything moved with this class therefore keeps its motion whatever
 * the phone's animation setting says. The island's size and body transitions
 * run on it.
 */
internal class FrameAnimatable(initial: Float) {

    private val state = mutableFloatStateOf(initial)

    /** The current value; reading it in composition or draw schedules a frame. */
    var value: Float
        get() = state.floatValue
        internal set(newValue) {
            state.floatValue = newValue
        }

    /**
     * The value as Compose state, so a caller reads it in *its own* scope and
     * recomposes with each frame (a plain Float returned from a composable is
     * read in the callee's scope, which leaves the caller with a stale value).
     */
    val readOnlyState: State<Float> get() = state

    /** Carried across a retarget, so a spring that is cut short keeps its speed. */
    private var velocity = 0f

    /** Jump straight to [target] and stop. */
    fun snapTo(target: Float) {
        value = target
        velocity = 0f
    }

    /** A decelerating [durationMs] tween on the frame clock (Compose's tween, unscaled). */
    suspend fun tweenTo(
        target: Float,
        durationMs: Int,
        easing: Easing = FastOutSlowInEasing,
    ) {
        val start = value
        if (durationMs <= 0 || start == target) {
            snapTo(target)
            return
        }
        val startNanos = System.nanoTime()
        while (true) {
            var done = false
            withFrameNanos {
                val now = System.nanoTime()
                val t = ((now - startNanos) / 1_000_000f / durationMs).coerceIn(0f, 1f)
                value = start + (target - start) * easing.transform(t)
                done = t >= 1f
            }
            if (done) {
                velocity = 0f
                return
            }
        }
    }

    /**
     * A spring on the frame clock. [damping] is Compose's damping ratio (0.4 is
     * bouncy, 0.9 firm) and [stiffness] its stiffness (higher = faster); [rest]
     * and [restVelocity] are in the units of the value (dp for sizes, 0..1 for
     * progress), and settle the animation.
     */
    suspend fun springTo(
        target: Float,
        damping: Float,
        stiffness: Float,
        rest: Float = 0.3f,
        restVelocity: Float = 6f,
    ) {
        var last = 0L
        while (true) {
            var done = false
            withFrameNanos {
                // Use the real monotonic clock, not the callback timestamp:
                // MotionDurationScale can scale that timestamp to zero.
                val now = System.nanoTime()
                // Clamp dt so a dropped frame or a wake-up cannot explode the spring.
                val dt = if (last == 0L) {
                    1f / 60f
                } else {
                    ((now - last) / 1e9f).coerceIn(1f / 240f, 1f / 30f)
                }
                last = now
                val springK = stiffness
                val dampingC = 2f * damping * sqrt(springK)
                var offset = value - target
                var speed = velocity
                // Three semi-implicit Euler steps keep the spring stable at 60 Hz and 120 Hz.
                val steps = 3
                val h = dt / steps
                repeat(steps) {
                    speed += (-springK * offset - dampingC * speed) * h
                    offset += speed * h
                }
                value = target + offset
                velocity = speed
                if (abs(offset) <= rest && abs(speed) <= restVelocity) {
                    value = target
                    velocity = 0f
                    done = true
                }
            }
            if (done) return
        }
    }
}

/** A [FrameAnimatable] kept across recompositions, starting at [initial]. */
@Composable
internal fun rememberFrameAnimatable(initial: Float): FrameAnimatable =
    remember { FrameAnimatable(initial) }

/** How a frame-clock value should travel to its new target. */
internal sealed interface FrameSpec {
    /** A decelerating tween, optionally [delayMs] late (Compose's tween, unscaled). */
    data class Tween(val durationMs: Int, val delayMs: Int = 0) : FrameSpec

    /** A spring; [damping] is Compose's damping ratio and [stiffness] its stiffness. */
    data class Spring(val damping: Float, val stiffness: Float) : FrameSpec
}

/**
 * The island's spring for [damping] and [stiffness], shaped by Settings →
 * Launcher → Motion (island style and speed).
 *
 * Deliberately not a composable. Read the prefs with `collectAsState()` in the
 * composable that uses the spec: a pref read inside a helper only recomposes the
 * helper, so the island would keep the springs it was built with and changing
 * the style or speed would do nothing (the same stale-read trap as v1.27).
 */
internal fun islandSpringSpec(style: Int, speed: Int, damping: Float, stiffness: Float): FrameSpec.Spring =
    FrameSpec.Spring(
        damping = MotionStyle.damping(style, damping),
        stiffness = stiffness * MotionSpeed.factor(speed) *
            // Bouncy feels livelier with a slightly softer spring.
            (if (style == MotionStyle.BOUNCY) 0.9f else 1f),
    )

/**
 * Follows [target] on the raw frame clock, so Android's animator duration scale
 * cannot skip it. Drop-in for `animateFloatAsState` in the island.
 */
@Composable
internal fun frameAnimate(target: Float, spec: FrameSpec): State<Float> {
    val anim = rememberFrameAnimatable(target)
    LaunchedEffect(target, spec) {
        when (spec) {
            is FrameSpec.Tween -> {
                if (spec.delayMs > 0) {
                    kotlinx.coroutines.delay(spec.delayMs.toLong())
                }
                anim.tweenTo(target, spec.durationMs)
            }
            is FrameSpec.Spring -> anim.springTo(
                target,
                spec.damping,
                spec.stiffness,
                rest = 0.002f,
                restVelocity = 0.02f,
            )
        }
    }
    return anim.readOnlyState
}
