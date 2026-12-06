package com.liquidglass.suite.lockscreen

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeRulesTest {
    private val width = 1000f
    private val reveal = 400f

    @Test
    fun shortSwipeLeftShowsButtons() {
        assertEquals(SwipeEnd.Reveal, SwipeRules.end(-250f, 0f, width, reveal, clearable = true))
    }

    @Test
    fun longOrFastSwipeLeftClears() {
        assertEquals(SwipeEnd.Clear, SwipeRules.end(-700f, 0f, width, reveal, clearable = true))
        assertEquals(SwipeEnd.Clear, SwipeRules.end(-300f, -3000f, width, reveal, clearable = true))
    }

    @Test
    fun ongoingNeverClears() {
        assertEquals(SwipeEnd.Reveal, SwipeRules.end(-700f, -3000f, width, reveal, clearable = false))
    }

    @Test
    fun swipeRightOpens() {
        assertEquals(SwipeEnd.Open, SwipeRules.end(400f, 0f, width, reveal, clearable = true))
        assertEquals(SwipeEnd.Back, SwipeRules.end(60f, 0f, width, reveal, clearable = true))
    }

    @Test
    fun tinyMovesSpringBack() {
        assertEquals(SwipeEnd.Back, SwipeRules.end(-100f, 0f, width, reveal, clearable = true))
    }
}
