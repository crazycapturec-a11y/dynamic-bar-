package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRulesTest {

    private fun game(pkg: String, auto: Boolean, added: Set<String> = emptySet(), removed: Set<String> = emptySet()) =
        GameRules.isGame(pkg, "com.liquidglass.suite", auto, added, removed)

    @Test
    fun `play store games count and the user list wins`() {
        assertTrue(game("com.pubg.imobile", auto = true))
        assertFalse(game("com.whatsapp", auto = false))
        assertTrue(game("com.some.emulator", auto = false, added = setOf("com.some.emulator")))
        assertFalse(game("com.pubg.imobile", auto = true, removed = setOf("com.pubg.imobile")))
        // Lidox itself is never a game.
        assertFalse(game("com.liquidglass.suite", auto = true, added = setOf("com.liquidglass.suite")))
    }

    @Test
    fun `shade keyboard and game booster do not end the game`() {
        assertTrue(GameRules.passesThrough("com.android.systemui", emptySet()))
        assertTrue(GameRules.passesThrough("com.samsung.android.game.gametools", emptySet()))
        assertTrue(GameRules.passesThrough("com.samsung.android.honeyboard", setOf("com.samsung.android.honeyboard")))
        assertFalse(GameRules.passesThrough("com.sec.android.app.launcher", emptySet()))
    }
}
