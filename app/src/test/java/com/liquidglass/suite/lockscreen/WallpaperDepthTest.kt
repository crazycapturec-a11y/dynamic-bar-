package com.liquidglass.suite.lockscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperDepthTest {

    @Test
    fun centerCropMatchesPortraitScreenFromLandscapePhoto() {
        // 1600x1000 photo onto 1080x2400 (0.45 aspect) portrait screen:
        // cropped width should be 1000 * (1080/2400) = 450, centered at (1600 - 450) / 2 = 575.
        val crop = DepthMath.centerCrop(
            sourceWidth = 1600,
            sourceHeight = 1000,
            targetWidth = 1080,
            targetHeight = 2400,
        )
        assertEquals(575, crop.left)
        assertEquals(0, crop.top)
        assertEquals(450, crop.width)
        assertEquals(1000, crop.height)
    }

    @Test
    fun centerCropMatchesPortraitScreenFromTallerPhoto() {
        // 1000x3000 photo onto 1000x2000 screen: crop height = 2000, centered top = 500.
        val crop = DepthMath.centerCrop(
            sourceWidth = 1000,
            sourceHeight = 3000,
            targetWidth = 1000,
            targetHeight = 2000,
        )
        assertEquals(0, crop.left)
        assertEquals(500, crop.top)
        assertEquals(1000, crop.width)
        assertEquals(2000, crop.height)
    }

    @Test
    fun hasSubjectAlphaRequiresVisiblePixels() {
        val empty = IntArray(100) { 0x00FFFFFF }
        assertFalse(DepthMath.hasSubjectAlpha(empty))

        val faintNoise = IntArray(100) { 0x10FFFFFF } // alpha = 16, below threshold
        assertFalse(DepthMath.hasSubjectAlpha(faintNoise))

        val tooTiny = IntArray(1000) { idx -> if (idx < 3) 0xFF112233.toInt() else 0 }
        assertFalse(DepthMath.hasSubjectAlpha(tooTiny))

        val realSubject = IntArray(100) { idx -> if (idx < 10) 0xFF112233.toInt() else 0 }
        assertTrue(DepthMath.hasSubjectAlpha(realSubject))
    }

    @Test
    fun isMostlyDarkPixelsDetectsBlackScreenCapture() {
        val blackFrame = IntArray(200) { 0xFF020202.toInt() }
        assertTrue(DepthMath.isMostlyDarkPixels(blackFrame))

        val brightWallpaper = IntArray(200) { 0xFF88AACC.toInt() }
        assertFalse(DepthMath.isMostlyDarkPixels(brightWallpaper))
    }

    @Test
    fun emptySubjectLockoutOnlyAfterRepeatedAttempts() {
        assertFalse(DepthMath.shouldLockOutEmpty(tries = 1, maxTries = 2))
        assertTrue(DepthMath.shouldLockOutEmpty(tries = 2, maxTries = 2))
        assertTrue(DepthMath.shouldLockOutEmpty(tries = 1, maxTries = 1))
    }
}
