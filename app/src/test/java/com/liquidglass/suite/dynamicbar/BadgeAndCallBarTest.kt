package com.liquidglass.suite.dynamicbar

import com.liquidglass.suite.dynamicbar.sources.BadgeStore
import org.junit.Assert.assertEquals
import org.junit.Test

class BadgeAndCallBarTest {

    @Test
    fun badgeUsesTheBiggerOfCountAndAppNumber() {
        assertEquals(3, BadgeStore.countFor(3, 0))
        assertEquals(298, BadgeStore.countFor(4, 298))
        assertEquals(0, BadgeStore.countFor(0, 0))
    }

    @Test
    fun badgeLabelLikeIphone() {
        assertEquals("7", BadgeStore.label(7))
        assertEquals("298", BadgeStore.label(298))
        assertEquals("1\u2009044", BadgeStore.label(1044))
        assertEquals("9999+", BadgeStore.label(12000))
    }

    @Test
    fun callClock() {
        assertEquals("0:05", callClock(5_000))
        assertEquals("2:22", callClock(142_000))
        assertEquals("2:22:52", callClock((2 * 3600 + 22 * 60 + 52) * 1000L))
    }
}
