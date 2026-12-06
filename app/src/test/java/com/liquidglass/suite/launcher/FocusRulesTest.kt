package com.liquidglass.suite.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.39: when the Focus Home Screen takes over. */
class FocusRulesTest {

    private val nine = 9 * 60
    private val five = 17 * 60

    @Test
    fun offAndAlways() {
        assertFalse(FocusRules.active(FocusRules.Trigger.Off, dndOn = true, minuteOfDay = 600, startMinute = nine, endMinute = five))
        assertTrue(FocusRules.active(FocusRules.Trigger.Always, dndOn = false, minuteOfDay = 0, startMinute = nine, endMinute = five))
    }

    @Test
    fun followsDoNotDisturb() {
        assertTrue(FocusRules.active(FocusRules.Trigger.DoNotDisturb, dndOn = true, minuteOfDay = 0, startMinute = nine, endMinute = five))
        assertFalse(FocusRules.active(FocusRules.Trigger.DoNotDisturb, dndOn = false, minuteOfDay = 600, startMinute = nine, endMinute = five))
    }

    @Test
    fun workHours() {
        assertTrue(FocusRules.inWindow(nine, nine, five))
        assertTrue(FocusRules.inWindow(12 * 60, nine, five))
        assertFalse(FocusRules.inWindow(five, nine, five))
        assertFalse(FocusRules.inWindow(8 * 60 + 59, nine, five))
    }

    @Test
    fun eveningPastMidnight() {
        val ten = 22 * 60
        val seven = 7 * 60
        assertTrue(FocusRules.inWindow(23 * 60, ten, seven))
        assertTrue(FocusRules.inWindow(3 * 60, ten, seven))
        assertFalse(FocusRules.inWindow(12 * 60, ten, seven))
    }

    @Test
    fun sameStartAndEndIsNever() {
        assertFalse(FocusRules.inWindow(nine, nine, nine))
    }
}
