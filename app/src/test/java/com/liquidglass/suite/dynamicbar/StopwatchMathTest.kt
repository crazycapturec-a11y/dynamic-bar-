package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchMathTest {

    @Test
    fun `compact formats mm ss under an hour and hours above`() {
        assertEquals("00:00", StopwatchMath.formatCompact(0L))
        assertEquals("01:05", StopwatchMath.formatCompact(65_430L))
        assertEquals("1:01:05", StopwatchMath.formatCompact(3_665_000L))
        assertEquals("00:00", StopwatchMath.formatCompact(-500L))
    }

    @Test
    fun `expanded formats tenths of a second`() {
        assertEquals("00:00.0", StopwatchMath.formatExpanded(0L))
        assertEquals("00:09.7", StopwatchMath.formatExpanded(9_740L))
        assertEquals("1:02:03.4", StopwatchMath.formatExpanded(3_723_450L))
    }

    @Test
    fun `running and paused stopwatch compute elapsed cleanly`() {
        val running = IslandContent.Stopwatch(running = true, baseMs = 5_000L, startedAt = 10_000L)
        assertEquals(8_500L, running.elapsedAt(13_500L))

        val paused = IslandContent.Stopwatch(running = false, baseMs = 8_500L, startedAt = 10_000L)
        assertEquals(8_500L, paused.elapsedAt(25_000L))
    }
}
