package com.liquidglass.suite.dynamicbar

import com.liquidglass.suite.dynamicbar.CutoutMath.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CutoutMathTest {

    @Test
    fun `punch hole is picked`() {
        assertEquals(0, CutoutMath.pickCameraIndex(listOf(Box(500, 20, 580, 100))))
    }

    @Test
    fun `narrowest top rect wins`() {
        val boxes = listOf(
            Box(300, 0, 780, 90), // wide notch
            Box(510, 0, 570, 90), // camera
        )
        assertEquals(1, CutoutMath.pickCameraIndex(boxes))
    }

    @Test
    fun `cutouts away from the top band are ignored`() {
        val boxes = listOf(Box(0, 1000, 80, 1080)) // side cutout in landscape
        assertNull(CutoutMath.pickCameraIndex(boxes))
    }

    @Test
    fun `empty rects are ignored`() {
        assertNull(CutoutMath.pickCameraIndex(listOf(Box(10, 0, 10, 0))))
        assertNull(CutoutMath.pickCameraIndex(emptyList()))
    }

    @Test
    fun `left side camera is picked in landscape`() {
        val boxes = listOf(Box(0, 500, 90, 580))
        assertEquals(0, CutoutMath.pickSideIndex(boxes, 2400))
    }

    @Test
    fun `right side camera is picked in landscape`() {
        val boxes = listOf(Box(2310, 500, 2400, 580))
        assertEquals(0, CutoutMath.pickSideIndex(boxes, 2400))
    }

    @Test
    fun `top cutout is not a side camera`() {
        assertNull(CutoutMath.pickSideIndex(listOf(Box(1100, 0, 1300, 80)), 2400))
    }

    @Test
    fun `upright pill is centred on the camera`() {
        val (left, top) = CutoutMath.sidePill(Box(20, 500, 100, 580), 60, 200, 2400, 1080)
        assertEquals(30, left)
        assertEquals(440, top)
    }

    @Test
    fun `upright pill stays on screen at the edge`() {
        val (left, top) = CutoutMath.sidePill(Box(0, 10, 40, 60), 90, 300, 2400, 1080)
        assertEquals(0, left)
        assertEquals(0, top)
        val (right, _) = CutoutMath.sidePill(Box(2380, 500, 2400, 560), 90, 300, 2400, 1080)
        assertEquals(2310, right)
    }
}
