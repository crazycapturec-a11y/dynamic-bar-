package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.40: the pull-down follows the finger like iOS. */
class PanelRulesTest {

    @Test
    fun followsTheFinger() {
        val range = PanelRules.range(PanelKind.Control, 2000)
        assertEquals(640f, range, 0.01f)
        assertEquals(0f, PanelRules.progress(-50f, range), 0.001f)
        assertEquals(0.5f, PanelRules.progress(320f, range), 0.001f)
        assertEquals(1f, PanelRules.progress(640f, range), 0.001f)
    }

    @Test
    fun pastTheEndOnlyGivesALittle() {
        val p = PanelRules.progress(1280f, 640f)
        assertTrue(p > 1f)
        assertTrue(p < 1.2f)
    }

    @Test
    fun notificationCentreHasALongerPull() {
        assertTrue(PanelRules.range(PanelKind.Notifications, 2000) > PanelRules.range(PanelKind.Control, 2000))
    }

    @Test
    fun opensPastAThird() {
        assertFalse(PanelRules.opens(0.2f, 0f))
        assertTrue(PanelRules.opens(0.4f, 0f))
    }

    @Test
    fun flicksWin() {
        assertTrue(PanelRules.opens(0.05f, 2000f))
        assertFalse(PanelRules.opens(0.9f, -2000f))
    }
}
