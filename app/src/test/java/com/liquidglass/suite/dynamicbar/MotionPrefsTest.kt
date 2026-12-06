package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPrefsTest {

    @Test
    fun `iOS style keeps the tuned damping`() {
        assertEquals(0.72f, MotionStyle.damping(MotionStyle.IOS, 0.72f), 0.0001f)
    }

    @Test
    fun `smooth never overshoots and bouncy overshoots more`() {
        assertTrue(MotionStyle.damping(MotionStyle.SMOOTH, 0.5f) >= 0.96f)
        assertTrue(MotionStyle.damping(MotionStyle.BOUNCY, 0.8f) < 0.8f)
        assertTrue(MotionStyle.damping(MotionStyle.BOUNCY, 0.3f) >= 0.34f)
    }

    @Test
    fun `speed scales stiffness`() {
        assertTrue(MotionSpeed.factor(MotionSpeed.SLOW) < 1f)
        assertEquals(1f, MotionSpeed.factor(MotionSpeed.NORMAL), 0f)
        assertTrue(MotionSpeed.factor(MotionSpeed.FAST) > 1f)
    }
}
