package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.37: glassy open island and the timer's pause button. */
class IslandGlassTest {

    @Test
    fun clearGlassStillReadable() {
        assertEquals(0.38f, IslandLook.glassAlpha(0), 0.001f)
        assertEquals(0.88f, IslandLook.glassAlpha(100), 0.001f)
        assertTrue(IslandLook.glassAlpha(55) in 0.38f..0.88f)
        assertEquals(IslandLook.glassAlpha(100), IslandLook.glassAlpha(250), 0.001f)
    }

    @Test
    fun timerPausedFlag() {
        assertFalse(IslandContent.Timer(endsAt = 10_000L, totalMs = 60_000L).paused)
        assertTrue(IslandContent.Timer(endsAt = 10_000L, totalMs = 60_000L, pausedLeftMs = 0L).paused)
    }
}
