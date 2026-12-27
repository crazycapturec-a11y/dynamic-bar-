package com.liquidglass.suite.dynamicbar

import kotlin.math.abs
import kotlin.math.sign

/** The axis chosen for one island drag. It is locked after the first slop. */
internal enum class IslandDragAxis { Horizontal, Vertical }

/** The action a vertical island drag should perform when the finger lifts. */
internal enum class IslandVerticalGesture { None, PullDown, PushUp }

/**
 * Pure gesture decisions for the island. Keeping these independent of Compose
 * makes the distance/velocity behaviour testable without a device.
 */
internal object IslandGestureMath {

    /** Lock to the dominant axis once it passes [lockDistancePx]. */
    fun axis(totalX: Float, totalY: Float, lockDistancePx: Float): IslandDragAxis? {
        val x = abs(totalX)
        val y = abs(totalY)
        if (maxOf(x, y) < lockDistancePx.coerceAtLeast(0f)) return null
        return if (x > y) IslandDragAxis.Horizontal else IslandDragAxis.Vertical
    }

    /**
     * Track the finger 1:1 up to [limitPx], then add progressively softer
     * resistance. The result is signed and never exceeds twice the limit.
     */
    fun rubberBand(distancePx: Float, limitPx: Float): Float {
        if (distancePx == 0f) return 0f
        val limit = limitPx.coerceAtLeast(0.001f)
        val absolute = abs(distancePx)
        val direct = minOf(absolute, limit)
        val excess = absolute - direct
        val resisted = if (excess <= 0f) 0f else limit * (excess / (limit + excess))
        return sign(distancePx) * (direct + resisted)
    }

    /** Whether a horizontal drag is a deliberate activity switch or just a pull-back. */
    fun shouldSwitch(
        distancePx: Float,
        velocityPxPerSecond: Float,
        canSwitch: Boolean,
        distanceThresholdPx: Float,
        flingDistancePx: Float,
        flingVelocityPxPerSecond: Float,
    ): Boolean {
        if (!canSwitch) return false
        val distance = abs(distancePx)
        return distance >= distanceThresholdPx ||
            (distance >= flingDistancePx && abs(velocityPxPerSecond) >= flingVelocityPxPerSecond)
    }

    /** Decide between the existing pull-down and push-up actions. */
    fun verticalGesture(
        distancePx: Float,
        velocityPxPerSecond: Float,
        downDistancePx: Float,
        upDistancePx: Float,
        flingDistancePx: Float,
        flingVelocityPxPerSecond: Float,
    ): IslandVerticalGesture {
        val fling = abs(distancePx) >= flingDistancePx &&
            abs(velocityPxPerSecond) >= flingVelocityPxPerSecond
        return when {
            distancePx >= downDistancePx ||
                (fling && distancePx > 0f && velocityPxPerSecond > 0f) -> IslandVerticalGesture.PullDown
            distancePx <= -upDistancePx ||
                (fling && distancePx < 0f && velocityPxPerSecond < 0f) -> IslandVerticalGesture.PushUp
            else -> IslandVerticalGesture.None
        }
    }
}
