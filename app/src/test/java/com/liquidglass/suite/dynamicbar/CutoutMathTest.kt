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
}
