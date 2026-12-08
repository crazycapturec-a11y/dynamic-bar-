package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyHiddenTest {

    // The 1.67 regression: a media-session blip (~1.5 s) must not hide the pill.
    @Test
    fun shortIdleDoesNotHide() {
        val h = SteadyHidden()
        assertFalse(h.update(0L, true))
        assertFalse(h.update(1_500L, true)) // blip-length quiet
        assertFalse(h.update(2_599L, true))
    }

    @Test
    fun hidesOnlyAfterFullQuiet() {
        val h = SteadyHidden()
        assertFalse(h.update(0L, true))
        assertFalse(h.update(2_599L, true))
        assertTrue(h.update(2_600L, true))
        assertTrue(h.update(10_000L, true))
    }

    @Test
    fun showsInstantlyWhenSomethingHappens() {
        val h = SteadyHidden()
        h.update(0L, true)
        h.update(2_600L, true) // hidden
        assertTrue(h.isHidden)
        assertFalse(h.update(2_601L, false)) // activity appears
        assertFalse(h.update(2_700L, false))
    }

    @Test
    fun blipNeverHides() {
        val h = SteadyHidden()
        h.update(0L, true)
        h.update(1_000L, true)
        h.update(1_500L, false) // blip ends before 2.6 s
        assertFalse(h.isHidden)
        // a later real idle still has to wait the full quiet again
        h.update(2_000L, true)
        assertFalse(h.update(4_599L, true))
        assertTrue(h.update(4_600L, true))
    }

    @Test
    fun quietThresholdIs2600() {
        assertEquals(2_600L, SteadyHidden.QUIET_MS)
    }
}
