package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarWaveTest {
    @Test
    fun heightsStayInRangeAndLoopSeamlessly() {
        for (bar in 0 until 6) {
            for (step in 0..100) {
                val h = BarWave.height(step / 100f, bar)
                assertTrue(h in 0f..1f)
            }
            assertEquals(BarWave.height(0f, bar), BarWave.height(1f, bar), 0.001f)
        }
    }

    @Test
    fun barsDoNotMoveInLockstep() {
        assertTrue(BarWave.height(0.1f, 0) != BarWave.height(0.1f, 1))
    }
}
