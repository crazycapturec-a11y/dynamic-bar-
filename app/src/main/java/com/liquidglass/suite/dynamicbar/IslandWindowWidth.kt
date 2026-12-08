package com.liquidglass.suite.dynamicbar

/**
 * Chooses the island window's width when it has to be sized by hand (a phone
 * without the depth helper; with the helper the window is screen-wide and never
 * resizes at all).
 *
 * Resizing that window re-lays it out, and the system can paint the old picture
 * at the new left edge for a frame or two: that is the sideways "dance". It used
 * to happen for *every* content change — the privacy dot, the Siri glow, a
 * compact pill, the waveform — because the window followed the island's exact
 * width up and down. Now there is one stable resting bucket, wide enough for
 * everything the small island draws, and the window only leaves it for a card
 * that really needs the room. Going back returns to the same bucket, so a flip
 * between two small sizes asks for the same width twice and nothing moves.
 *
 * Pure (pixels in, decision out) and unit tested by [IslandWindowWidthTest].
 */
object IslandWindowWidth {

    /** What to do with the window: grow to [target], shrink to it, or leave it alone. */
    enum class Action { Grow, Shrink, Hold }

    /**
     * The window width to aim for: never narrower than [bucket] (the small
     * island's worst case), otherwise [wanted] rounded up to a whole [step] so
     * the opening animation re-lays out a few times instead of every frame.
     */
    fun target(wanted: Int, bucket: Int, step: Int): Int {
        if (bucket <= 0) return wanted.coerceAtLeast(1)
        if (wanted <= bucket) return bucket
        if (step <= 1) return wanted
        val steps = (wanted + step - 1) / step
        return maxOf(bucket, steps * step)
    }

    /** Whether [current] should move to [wanted]'s [target], and which way. */
    fun decide(current: Int, wanted: Int, bucket: Int, step: Int): Action {
        val target = target(wanted, bucket, step)
        return when {
            target > current -> Action.Grow
            target < current -> Action.Shrink
            else -> Action.Hold
        }
    }
}
