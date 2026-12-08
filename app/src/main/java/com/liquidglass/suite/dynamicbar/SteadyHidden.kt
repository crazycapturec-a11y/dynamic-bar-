package com.liquidglass.suite.dynamicbar

/**
 * The policy behind "hide when idle": the island only hides after it has been
 * idle for [QUIET_MS] of real quiet, and shows again the instant something
 * happens. A media session that drops for a second or two mid-song is not
 * "nothing to show", so the pill must not vanish and come back (that blink is
 * what looked like the island dancing).
 *
 * Pure: no Android or Compose, unit tested. [now] is in milliseconds.
 */
class SteadyHidden(private val quietMs: Long = QUIET_MS) {

    private var want = false
    private var wantSince = 0L
    private var hidden = false

    /** True once the island has been idle long enough to hide. */
    val isHidden: Boolean get() = hidden

    /**
     * Advance the policy to [now] with the current idle wish [wantNow].
     * Returns whether the island should be hidden now.
     */
    fun update(now: Long, wantNow: Boolean): Boolean {
        if (wantNow != want) {
            want = wantNow
            if (wantNow) {
                wantSince = now
                hidden = false
            } else {
                hidden = false
            }
        }
        if (wantNow && !hidden && now - wantSince >= quietMs) {
            hidden = true
        }
        if (!wantNow) hidden = false
        return hidden
    }

    companion object {
        /** Must outlast a music-session blip (see the SM-A075F report). */
        const val QUIET_MS = 2_600L
    }
}
