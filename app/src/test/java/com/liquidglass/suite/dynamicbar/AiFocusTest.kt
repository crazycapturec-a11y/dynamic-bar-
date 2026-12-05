package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiFocusTest {
    private val own = "com.liquidglass.suite"

    @Test
    fun aiAppsAndAssistantsTurnTheGlowOn() {
        assertTrue(AiFocus.next(false, "com.openai.chatgpt", own, isKeyboard = false))
        assertTrue(AiFocus.next(false, "com.google.android.apps.bard", own, isKeyboard = false))
        assertTrue(AiFocus.next(false, "com.samsung.android.bixby.agent", own, isKeyboard = false))
    }

    @Test
    fun otherAppsTurnItOff() {
        assertFalse(AiFocus.next(true, "com.whatsapp", own, isKeyboard = false))
    }

    @Test
    fun keyboardShadeAndOurOwnWindowsKeepTheCurrentState() {
        assertTrue(AiFocus.next(true, "com.samsung.android.honeyboard", own, isKeyboard = true))
        assertTrue(AiFocus.next(true, "com.android.systemui", own, isKeyboard = false))
        assertTrue(AiFocus.next(true, own, own, isKeyboard = false))
        assertFalse(AiFocus.next(false, own, own, isKeyboard = false))
    }

    @Test
    fun goingToOurHomeScreenTurnsItOff() {
        assertFalse(AiFocus.next(true, own, own, isKeyboard = false, className = "$own.launcher.HomeActivity"))
    }
}
