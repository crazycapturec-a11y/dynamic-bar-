package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxBlurTest {

    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test
    fun flatImageStaysFlat() {
        val pixels = IntArray(20 * 10) { grey(128) }
        BoxBlur.blur(pixels, 20, 10, 3)
        pixels.forEach { assertEquals(grey(128), it) }
    }

    @Test
    fun hardEdgeIsSoftened() {
        val w = 20
        val pixels = IntArray(w * 4) { if (it % w < w / 2) grey(0) else grey(255) }
        BoxBlur.blur(pixels, w, 4, 2)
        val mid = pixels[w / 2] and 0xFF
        assertTrue(mid in 1..254)
        assertEquals(0xFF, pixels[0] ushr 24)
    }
}
