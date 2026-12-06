package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.36: the open island is a compact iPhone card sized from the screen, not from the resting width. */
class IslandSizingTest {

    @Test
    fun iphoneCardLeavesElevenDpEachSide() {
        assertEquals(371f, IslandSizing.openWidth(393, OpenSize.IPHONE), 0.01f)
        assertEquals(389f, IslandSizing.openWidth(411, OpenSize.IPHONE), 0.01f)
    }

    @Test
    fun smallerAndBiggerMoveTheGap() {
        val smaller = IslandSizing.openWidth(411, OpenSize.SMALLER)
        val iphone = IslandSizing.openWidth(411, OpenSize.IPHONE)
        val bigger = IslandSizing.openWidth(411, OpenSize.BIGGER)
        assertTrue(smaller < iphone && iphone < bigger)
    }

    @Test
    fun openCardNeverLeavesTheScreen() {
        assertTrue(IslandSizing.openWidth(300, OpenSize.BIGGER) <= 292f)
        assertTrue(IslandSizing.openWidth(900, OpenSize.IPHONE) <= 420f)
    }

    @Test
    fun automaticSizeFollowsTheScreen() {
        assertEquals(1f, IslandSizing.autoScale(393), 0.001f)
        assertTrue(IslandSizing.autoScale(360) < 1f)
        assertTrue(IslandSizing.autoScale(430) > 1f)
        assertEquals(0.85f, IslandSizing.autoScale(200), 0.001f)
        assertEquals(1.15f, IslandSizing.autoScale(1000), 0.001f)
        assertEquals(1f, IslandSizing.autoScale(0), 0.001f)
    }

    @Test
    fun handWidthOnlyWhenAutomaticIsOff() {
        val geometry = IslandGeometry(widthScale = 1.3f)
        assertEquals(1.3f, IslandPrefs.widthScaleFor(geometry, auto = false, screenWidthDp = 393), 0.001f)
        assertEquals(1f, IslandPrefs.widthScaleFor(geometry, auto = true, screenWidthDp = 393), 0.001f)
    }
}
