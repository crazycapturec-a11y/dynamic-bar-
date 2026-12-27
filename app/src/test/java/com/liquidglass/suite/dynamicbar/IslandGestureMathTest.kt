package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandGestureMathTest {

    @Test
    fun `axis waits for slop and follows the dominant direction`() {
        assertNull(IslandGestureMath.axis(3f, 4f, 8f))
        assertEquals(IslandDragAxis.Horizontal, IslandGestureMath.axis(9f, 2f, 8f))
        assertEquals(IslandDragAxis.Vertical, IslandGestureMath.axis(2f, 9f, 8f))
    }

    @Test
    fun `rubber band tracks directly and then resists symmetrically`() {
        assertEquals(12f, IslandGestureMath.rubberBand(12f, 32f), 0.0001f)
        assertEquals(-12f, IslandGestureMath.rubberBand(-12f, 32f), 0.0001f)
        val positive = IslandGestureMath.rubberBand(80f, 32f)
        val negative = IslandGestureMath.rubberBand(-80f, 32f)
        assertTrue(positive > 32f)
        assertTrue(positive < 64f)
        assertEquals(-positive, negative, 0.0001f)
    }

    @Test
    fun `switch needs an available activity and a deliberate gesture`() {
        assertFalse(IslandGestureMath.shouldSwitch(100f, 2_000f, false, 40f, 12f, 1_000f))
        assertFalse(IslandGestureMath.shouldSwitch(8f, 100f, true, 40f, 12f, 1_000f))
        assertTrue(IslandGestureMath.shouldSwitch(40f, 0f, true, 40f, 12f, 1_000f))
        assertTrue(IslandGestureMath.shouldSwitch(14f, -1_200f, true, 40f, 12f, 1_000f))
    }

    @Test
    fun `vertical gestures support distance and matching flings`() {
        assertEquals(
            IslandVerticalGesture.PullDown,
            IslandGestureMath.verticalGesture(34f, 0f, 34f, 22f, 10f, 1_000f),
        )
        assertEquals(
            IslandVerticalGesture.PushUp,
            IslandGestureMath.verticalGesture(-22f, 0f, 34f, 22f, 10f, 1_000f),
        )
        assertEquals(
            IslandVerticalGesture.PullDown,
            IslandGestureMath.verticalGesture(12f, 1_200f, 34f, 22f, 10f, 1_000f),
        )
        assertEquals(
            IslandVerticalGesture.None,
            IslandGestureMath.verticalGesture(12f, -1_200f, 34f, 22f, 10f, 1_000f),
        )
    }
}
