package com.liquidglass.suite.dynamicbar

import com.liquidglass.suite.dynamicbar.IslandWindowWidth.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class IslandWindowWidthTest {

    private val bucket = 620
    private val step = 132

    @Test
    fun theBucketCoversEverythingTheSmallIslandDraws() {
        // Resting, resting + privacy dot, resting + siri glow, a compact pill:
        // all of them ask for a width inside the bucket, so the window stays put.
        for (wanted in listOf(500, 560, 600, bucket)) {
            assertEquals(bucket, IslandWindowWidth.target(wanted, bucket, step))
            assertEquals(Action.Hold, IslandWindowWidth.decide(bucket, wanted, bucket, step))
        }
    }

    @Test
    fun ambientFlipsNeverResizeTheWindow() {
        // Dot on, dot off, glow on, glow off: every one of these is inside the
        // bucket, so the same width is asked for each time and nothing dances.
        val sizes = listOf(560, 600, 620, 600, 560, 620, 600)
        val targets = sizes.map { IslandWindowWidth.target(it, bucket, step) }.distinct()
        assertEquals(listOf(bucket), targets)
        for (wanted in sizes) {
            assertEquals(Action.Hold, IslandWindowWidth.decide(bucket, wanted, bucket, step))
        }
    }

    @Test
    fun aCardGrowsInWholeSteps() {
        // 621 -> 660, 660 -> 660, 661 -> 792: always a whole step, never per frame.
        assertEquals(660, IslandWindowWidth.target(bucket + 1, bucket, step))
        assertEquals(660, IslandWindowWidth.target(660, bucket, step))
        assertEquals(792, IslandWindowWidth.target(661, bucket, step))
        assertEquals(Action.Grow, IslandWindowWidth.decide(bucket, bucket + 400, bucket, step))
    }

    @Test
    fun closingReturnsToTheSameBucket() {
        val open = IslandWindowWidth.target(1100, bucket, step)
        assertEquals(Action.Shrink, IslandWindowWidth.decide(open, 560, bucket, step))
        assertEquals(bucket, IslandWindowWidth.target(560, bucket, step))
        // And back open again is the same target as before: no creeping.
        assertEquals(open, IslandWindowWidth.target(1100, bucket, step))
    }

    @Test
    fun noBucketMeansFollowTheContent() {
        assertEquals(500, IslandWindowWidth.target(500, bucket = 0, step = 132))
        assertEquals(1, IslandWindowWidth.target(0, bucket = 0, step = 132))
    }

    @Test
    fun fullWidthContentIsNotRoundedAway() {
        val screen = 1080
        val target = IslandWindowWidth.target(screen, bucket, step)
        assertEquals(true, target >= screen)
    }
}
