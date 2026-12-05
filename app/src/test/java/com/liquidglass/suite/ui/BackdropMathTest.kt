package com.liquidglass.suite.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BackdropMathTest {

    @Test
    fun cropCoversTheArea() {
        // A square picture on a tall screen is scaled to the height and centred.
        val crop = BackdropMath.crop(100, 100, 50f, 200f)
        assertEquals(200f, crop.width, 0.01f)
        assertEquals(200f, crop.height, 0.01f)
        assertEquals(-75f, crop.left, 0.01f)
        assertEquals(0f, crop.top, 0.01f)
    }

    @Test
    fun cropOfNothingIsTheArea() {
        val crop = BackdropMath.crop(0, 0, 40f, 30f)
        assertEquals(40f, crop.width, 0f)
        assertEquals(0f, crop.left, 0f)
    }

    @Test
    fun blurKeepsFlatColourAndDoesNotTouchInput() {
        val grey = 0xFF808080.toInt()
        val pixels = IntArray(16) { grey }
        val out = BackdropMath.boxBlur(pixels, 4, 4, 2)
        assertArrayEquals(IntArray(16) { grey }, out)
        assertArrayEquals(IntArray(16) { grey }, pixels)
    }

    @Test
    fun blurSpreadsABrightPixel() {
        val pixels = IntArray(25) { 0xFF000000.toInt() }
        pixels[12] = 0xFFFFFFFF.toInt()
        val out = BackdropMath.boxBlur(pixels, 5, 5, 1, passes = 1)
        val centre = out[12] and 0xFF
        val neighbour = out[11] and 0xFF
        assertEquals(true, centre in 1 until 255)
        assertEquals(true, neighbour > 0)
    }
}
