package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.39: the one iOS 27 Liquid Glass slider. */
class LiquidGlassLookTest {

    @Test
    fun ultraClearIsClearerThanFullyTinted() {
        val clear = LiquidGlassLook.mix(0f)
        val tinted = LiquidGlassLook.mix(1f)
        assertTrue(clear.blur < tinted.blur)
        assertTrue(clear.clarity > tinted.clarity)
        assertTrue(clear.cardTint < tinted.cardTint)
        assertTrue(clear.highlight > tinted.highlight)
        assertEquals(0, clear.islandTint)
        assertEquals(100, tinted.islandTint)
    }

    @Test
    fun staysInRange() {
        for (v in listOf(-1f, 0f, 0.3f, 0.7f, 1f, 2f)) {
            val m = LiquidGlassLook.mix(v)
            assertTrue(m.blur in 0f..1f)
            assertTrue(m.clarity in 0f..1f)
            assertTrue(m.cardTint in 0f..1f)
            assertTrue(m.islandTint in 0..100)
        }
    }

    @Test
    fun labels() {
        assertEquals("Ultra-Clear", LiquidGlassLook.label(0f))
        assertEquals("Balanced", LiquidGlassLook.label(0.5f))
        assertEquals("Fully Tinted", LiquidGlassLook.label(1f))
    }
}
