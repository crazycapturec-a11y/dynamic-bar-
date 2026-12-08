package com.liquidglass.suite.dynamicbar.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HudRulesTest {

    @Test
    fun `percent scales cleanly into 0 to 100`() {
        assertEquals(0, HudRules.percent(0, 15))
        assertEquals(100, HudRules.percent(20, 15))
        assertEquals(53, HudRules.percent(8, 15))
        assertEquals(0, HudRules.percent(5, 0))
    }

    @Test
    fun `brightness ignores ambient 1-step jitter unless HUD is already open or jump is large`() {
        assertFalse(HudRules.shouldShowBrightness(previous = 120, current = 121, manual = true, hudVisible = false))
        assertTrue(HudRules.shouldShowBrightness(previous = 120, current = 125, manual = true, hudVisible = false))
        assertFalse(HudRules.shouldShowBrightness(previous = 120, current = 128, manual = false, hudVisible = false))
        assertTrue(HudRules.shouldShowBrightness(previous = 120, current = 134, manual = false, hudVisible = false))
        assertTrue(HudRules.shouldShowBrightness(previous = 120, current = 122, manual = false, hudVisible = true))
    }
}
