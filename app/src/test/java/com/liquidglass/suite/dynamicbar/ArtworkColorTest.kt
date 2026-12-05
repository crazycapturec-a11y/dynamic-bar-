package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkColorTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun greyArtworkFallsBack() {
        val pixels = IntArray(100) { argb(120, 120, 120) }
        assertEquals(ArtworkColor.FALLBACK, ArtworkColor.accent(pixels))
    }

    @Test
    fun picksTheVividColourOverGrey() {
        val pixels = IntArray(100) { if (it < 30) argb(230, 30, 120) else argb(90, 90, 90) }
        val c = ArtworkColor.accent(pixels)
        val red = (c shr 16) and 0xFF
        val blue = c and 0xFF
        val green = (c shr 8) and 0xFF
        assertTrue(red > green && blue > green)
    }

    @Test
    fun darkColoursAreLifted() {
        val c = ArtworkColor.lift(40, 10, 80)
        val blue = c and 0xFF
        assertTrue(blue >= 200)
    }
}
