package com.liquidglass.suite.dynamicbar

/**
 * Decides whether a fresh camera-hole ("cutout") reading is allowed to move the
 * island sideways. Pure, so the rule can be unit tested without a phone.
 *
 * Why this exists: the cutout is read again on every configuration change, and
 * Samsung reports a great many of them (keyboard shown/hidden, edge panel,
 * multi-window, dark mode, an app going full screen). A few of those readings
 * describe the very same camera hole differently - a different rectangle
 * origin, or the whole notch band instead of the hole - so the window was
 * shifted by a few pixels, and shifted back when a later reading was normal
 * again. On screen that reads as the island going left and right on its own and
 * coming back to the centre whenever something happens.
 *
 * On one phone the camera hole cannot move, so a reading that would move the
 * island without a rotation or a display-size change is noise. Noise is
 * ignored; a reading that repeats (the same new value twice) is accepted, so a
 * genuine change still gets through.
 */
internal object AnchorRules {

    /**
     * How far a reading may move the pill before it counts as a different
     * camera. 4 dp is a few pixels on every phone: drift, not a real change,
     * and far smaller than a punch-hole (about 15 px) or a whole notch band.
     */
    fun tolerancePx(density: Float): Int = (4f * density).toInt().coerceAtLeast(2)

    enum class Verdict {
        /** Take the new reading. */
        Accept,

        /** Keep the anchor we already had; the reading is noise. */
        Keep,
    }

    /**
     * [hasKnown]: an anchor is already in use.
     * [rotated]: the display orientation just changed.
     * [screenChanged]: the display size changed (foldable, display-size setting).
     * [candidateHasCutout]: the new reading found a cutout rect at all.
     * [repeated]: this same new centre was already rejected once.
     */
    fun verdict(
        hasKnown: Boolean,
        rotated: Boolean,
        screenChanged: Boolean,
        candidateHasCutout: Boolean,
        previousCenterX: Int,
        candidateCenterX: Int,
        tolerancePx: Int,
        repeated: Boolean,
    ): Verdict = when {
        !hasKnown -> Verdict.Accept
        rotated || screenChanged -> Verdict.Accept
        // No cutout at all for a moment: Android does this mid-rotation and while
        // an app is going full screen. Keep the camera we know.
        !candidateHasCutout -> Verdict.Keep
        kotlin.math.abs(candidateCenterX - previousCenterX) <= tolerancePx -> Verdict.Accept
        // The same new place reported twice is not noise: believe it.
        repeated -> Verdict.Accept
        else -> Verdict.Keep
    }
}
