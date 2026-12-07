package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaClockTest {

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("0:00", clockText(0))
        assertEquals("0:07", clockText(7_000))
        assertEquals("0:59", clockText(59_999))
        assertEquals("1:00", clockText(60_000))
        assertEquals("3:42", clockText(222_000))
        assertEquals("12:05", clockText(725_000))
    }

    @Test
    fun neverShowsANegativeClock() {
        // A position can briefly run ahead of a stale duration while seeking.
        assertEquals("0:00", clockText(-1))
        assertEquals("0:00", clockText(-45_000))
    }
}
