package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Test

class IslandMathTest {

    @Test
    fun `position advances from the last report while playing`() {
        val position = IslandMath.livePosition(
            positionMs = 30_000L, updatedAt = 1_000L, speed = 1f,
            playing = true, durationMs = 200_000L, now = 6_000L,
        )
        assertEquals(35_000L, position)
    }

    @Test
    fun `position honours playback speed`() {
        val position = IslandMath.livePosition(
            positionMs = 0L, updatedAt = 1_000L, speed = 2f,
            playing = true, durationMs = 0L, now = 4_000L,
        )
        assertEquals(6_000L, position)
    }

    @Test
    fun `paused position does not move`() {
        val position = IslandMath.livePosition(
            positionMs = 30_000L, updatedAt = 1_000L, speed = 1f,
            playing = false, durationMs = 200_000L, now = 60_000L,
        )
        assertEquals(30_000L, position)
    }

    @Test
    fun `position never passes the end of the track`() {
        val position = IslandMath.livePosition(
            positionMs = 190_000L, updatedAt = 1_000L, speed = 1f,
            playing = true, durationMs = 200_000L, now = 100_000L,
        )
        assertEquals(200_000L, position)
    }

    @Test
    fun `unknown update time falls back to the reported position`() {
        val position = IslandMath.livePosition(
            positionMs = 12_000L, updatedAt = 0L, speed = 1f,
            playing = true, durationMs = 200_000L, now = 99_000L,
        )
        assertEquals(12_000L, position)
    }

    @Test
    fun `remaining and elapsed never go negative`() {
        assertEquals(0L, IslandMath.remaining(endsAt = 5_000L, now = 9_000L))
        assertEquals(4_000L, IslandMath.remaining(endsAt = 9_000L, now = 5_000L))
        assertEquals(0L, IslandMath.elapsedSince(startedAt = 0L, now = 9_000L))
        assertEquals(3_000L, IslandMath.elapsedSince(startedAt = 6_000L, now = 9_000L))
    }

    @Test
    fun `formats minutes and hours`() {
        assertEquals("0:00", IslandMath.formatTime(0L))
        assertEquals("0:05", IslandMath.formatTime(5_400L))
        assertEquals("4:59", IslandMath.formatTime(299_999L))
        assertEquals("1:02:03", IslandMath.formatTime(3_723_000L))
        assertEquals("0:00", IslandMath.formatTime(-10L))
    }
}
