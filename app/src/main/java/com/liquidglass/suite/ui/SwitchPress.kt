package com.liquidglass.suite.ui

/**
 * The decision behind a Control Centre tile press, with no Android in it
 * (unit tested by [SwitchPressTest]).
 *
 * A tile is pressed exactly once. Android reports a tile's new state a moment
 * later (Wi-Fi and Bluetooth take a second or two to connect), so "the state
 * has not moved yet" is not a refused press and must never lead to a second
 * press: that second press switches the tile straight back off, which is what
 * made Wi-Fi, Bluetooth, mobile data and DND look like they did nothing.
 */
internal object SwitchPress {

    /** The single press to make on a tile. */
    enum class Step {
        /** An accessibility click on the tile (or the clickable around its label). */
        Click,

        /** A real tap on the tile's spot: only when no click was delivered. */
        Tap,

        /** Neither: the tile offers no click and cannot be tapped on screen. */
        None,
    }

    enum class Result { Pressed, Failed }

    /** The press to make: a click when the tile offers one, else a tap when it can be seen. */
    fun step(canClick: Boolean, visible: Boolean, hasBounds: Boolean): Step = when {
        canClick -> Step.Click
        !visible || !hasBounds -> Step.None
        else -> Step.Tap
    }

    /**
     * The press to make after trying a click. An accepted click is the end of
     * it — even when the state has not moved yet; a refused one may still be
     * tapped when the tile is on screen.
     */
    fun afterClick(accepted: Boolean, visible: Boolean, hasBounds: Boolean): Step =
        if (accepted) Step.Click else step(canClick = false, visible = visible, hasBounds = hasBounds)

    /**
     * Whether a press that was made counts as done. An accepted click always
     * does: the phone is catching up, and pressing again would undo it. A tap
     * (or nothing) counts only when the state actually moved, unless Samsung
     * exposes no state for that tile at all.
     */
    fun result(step: Step, before: Boolean?, after: Boolean?): Result = when (step) {
        Step.Click -> Result.Pressed
        Step.None -> Result.Failed
        // No state to compare: a delivered tap is all there is.
        Step.Tap -> if (before == null || after == null || before != after) Result.Pressed else Result.Failed
    }
}
