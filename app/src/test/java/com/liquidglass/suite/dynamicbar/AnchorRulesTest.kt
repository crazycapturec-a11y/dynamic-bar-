package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The island must not move sideways when Android reports the same camera hole
 * slightly differently (Samsung sends many configuration changes that change
 * the cutout reading). These tests pin that rule down.
 */
class AnchorRulesTest {

    private val tolerance = AnchorRules.tolerancePx(density = 2.75f) // ~11 px

    private fun verdict(
        hasKnown: Boolean = true,
        rotated: Boolean = false,
        screenChanged: Boolean = false,
        candidateHasCutout: Boolean = true,
        previousCenterX: Int = 540,
        candidateCenterX: Int = 540,
        repeated: Boolean = false,
    ) = AnchorRules.verdict(
        hasKnown = hasKnown,
        rotated = rotated,
        screenChanged = screenChanged,
        candidateHasCutout = candidateHasCutout,
        previousCenterX = previousCenterX,
        candidateCenterX = candidateCenterX,
        tolerancePx = tolerance,
        repeated = repeated,
    )

    @Test
    fun firstReadingIsAlwaysTaken() {
        assertEquals(AnchorRules.Verdict.Accept, verdict(hasKnown = false))
    }

    @Test
    fun samePlaceIsTaken() {
        assertEquals(AnchorRules.Verdict.Accept, verdict())
    }

    @Test
    fun rotationIsTaken() {
        assertEquals(
            AnchorRules.Verdict.Accept,
            verdict(rotated = true, candidateCenterX = 960),
        )
    }

    @Test
    fun displaySizeChangeIsTaken() {
        assertEquals(
            AnchorRules.Verdict.Accept,
            verdict(screenChanged = true, candidateCenterX = 700),
        )
    }

    @Test
    fun aJumpWithoutARotationIsKeptOut() {
        // The classic Samsung case: the same punch-hole reported 40 px off.
        assertEquals(
            AnchorRules.Verdict.Keep,
            verdict(candidateCenterX = 580),
        )
    }

    @Test
    fun aMomentWithoutACutoutIsKeptOut() {
        // Android reports no cutout for a frame mid-rotation or when an app goes
        // full screen; the pill must stay on the camera it knows.
        assertEquals(
            AnchorRules.Verdict.Keep,
            verdict(candidateHasCutout = false, candidateCenterX = 0),
        )
    }

    @Test
    fun theSameJumpTwiceIsBelieved() {
        assertEquals(
            AnchorRules.Verdict.Accept,
            verdict(candidateCenterX = 580, repeated = true),
        )
    }

    @Test
    fun smallDriftWithinToleranceIsTaken() {
        assertTrue(tolerance >= 2)
        assertEquals(
            AnchorRules.Verdict.Accept,
            verdict(candidateCenterX = 540 + tolerance),
        )
        assertEquals(
            AnchorRules.Verdict.Keep,
            verdict(candidateCenterX = 540 + tolerance + 1),
        )
    }

    @Test
    fun toleranceScalesWithDensityAndNeverCollapses() {
        assertEquals(11, AnchorRules.tolerancePx(2.75f))
        assertEquals(12, AnchorRules.tolerancePx(3f))
        assertEquals(2, AnchorRules.tolerancePx(0.5f))
        assertTrue(AnchorRules.tolerancePx(4f) > AnchorRules.tolerancePx(1f))
    }

    @Test
    fun negativeDriftIsJudgedByDistance() {
        assertEquals(
            AnchorRules.Verdict.Accept,
            verdict(previousCenterX = 540, candidateCenterX = 540 - tolerance),
        )
        assertEquals(
            AnchorRules.Verdict.Keep,
            verdict(previousCenterX = 540, candidateCenterX = 540 - tolerance - 1),
        )
    }

    @Test
    fun aZeroCentreIsNotTreatedAsTheSameCamera() {
        // autoAnchor off, or a display without a cutout: the fallback centre is
        // 0 while the known camera is at the screen centre. Keeping the known
        // anchor is what stops the pill jumping to the middle.
        assertFalse(verdict(candidateCenterX = 0) == AnchorRules.Verdict.Accept)
    }
}
