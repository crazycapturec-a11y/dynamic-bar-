package com.liquidglass.suite.lockscreen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadeRulesTest {

    @Test
    fun quickPanelIsControlCentre() {
        assertTrue(ShadeRules.isQuickPanel("quick settings."))
        assertTrue(ShadeRules.isQuickPanel("quick panel"))
        assertFalse(ShadeRules.isShade("quick settings."))
    }

    @Test
    fun shadeIsNotifications() {
        assertTrue(ShadeRules.isShade("notification shade."))
        assertTrue(ShadeRules.isShade("notification panel"))
    }

    @Test
    fun otherSystemWindowsAreLeftAlone() {
        for (words in listOf("volume", "power off", "screenshot", "new message from mum", "")) {
            assertFalse(words, ShadeRules.isShade(words))
            assertFalse(words, ShadeRules.isQuickPanel(words))
        }
    }
}
