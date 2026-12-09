package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandOverlayRulesTest {

    private val typeAcc = 2032
    private val typeApp = 2038

    @Test
    fun `rebuilds when attached as app overlay even if helper connected before collector ran`() {
        val decision = IslandOverlayRules.decideRebuild(
            attachedType = typeApp,
            typeAccessibility = typeAcc,
            typeAppOverlay = typeApp,
            hasHost = true,
            hostChanged = true,
            fixedWidth = false,
            steadyRetries = 2,
            maxSteadyRetries = 2,
        )
        assertTrue(decision.rebuild)
        assertTrue(decision.resetRetries)
        assertFalse(decision.consumeRetry)
    }

    @Test
    fun `rebuilds when helper service instance changes while already accessibility type`() {
        val decision = IslandOverlayRules.decideRebuild(
            attachedType = typeAcc,
            typeAccessibility = typeAcc,
            typeAppOverlay = typeApp,
            hasHost = true,
            hostChanged = true,
            fixedWidth = true,
            steadyRetries = 1,
            maxSteadyRetries = 2,
        )
        assertTrue(decision.rebuild)
        assertTrue(decision.resetRetries)
    }

    @Test
    fun `skips rebuild when same accessibility host already steady`() {
        val decision = IslandOverlayRules.decideRebuild(
            attachedType = typeAcc,
            typeAccessibility = typeAcc,
            typeAppOverlay = typeApp,
            hasHost = true,
            hostChanged = false,
            fixedWidth = true,
            steadyRetries = 0,
            maxSteadyRetries = 2,
        )
        assertFalse(decision.rebuild)
    }

    @Test
    fun `bounds fallback steady retries to maxSteadyRetries`() {
        val retry = IslandOverlayRules.decideRebuild(
            attachedType = typeAcc,
            typeAccessibility = typeAcc,
            typeAppOverlay = typeApp,
            hasHost = true,
            hostChanged = false,
            fixedWidth = false,
            steadyRetries = 1,
            maxSteadyRetries = 2,
        )
        assertTrue(retry.rebuild)
        assertTrue(retry.consumeRetry)

        val stopped = IslandOverlayRules.decideRebuild(
            attachedType = typeAcc,
            typeAccessibility = typeAcc,
            typeAppOverlay = typeApp,
            hasHost = true,
            hostChanged = false,
            fixedWidth = false,
            steadyRetries = 2,
            maxSteadyRetries = 2,
        )
        assertFalse(stopped.rebuild)
    }

    @Test
    fun `rebuilds down to app overlay when helper disconnects`() {
        val decision = IslandOverlayRules.decideRebuild(
            attachedType = typeAcc,
            typeAccessibility = typeAcc,
            typeAppOverlay = typeApp,
            hasHost = false,
            hostChanged = false,
            fixedWidth = true,
            steadyRetries = 0,
            maxSteadyRetries = 2,
        )
        assertTrue(decision.rebuild)
        assertTrue(decision.resetRetries)
    }

    @Test
    fun `edge strips leave a clear gap around centered portrait island`() {
        val widths = EdgeStripLayout.widths(
            screenWidth = 720,
            islandRunning = true,
            landscape = false,
            anchorCenterX = 360,
            islandRestingWidthPx = 220,
            gapSlackPx = 24,
            minStripPx = 98,
        )
        assertEquals(226, widths.leftWidth)
        assertEquals(226, widths.rightWidth)
        assertTrue(widths.leftWidth + widths.rightWidth < 720)
    }

    @Test
    fun `edge strips shift gap for off-center camera and restore half width when landscape or stopped`() {
        val offCenter = EdgeStripLayout.widths(
            screenWidth = 1080,
            islandRunning = true,
            landscape = false,
            anchorCenterX = 280,
            islandRestingWidthPx = 300,
            gapSlackPx = 30,
            minStripPx = 120,
        )
        assertEquals(120, offCenter.leftWidth)
        assertEquals(540, offCenter.rightWidth)

        val landscape = EdgeStripLayout.widths(
            screenWidth = 1600,
            islandRunning = true,
            landscape = true,
            anchorCenterX = 800,
            islandRestingWidthPx = 220,
            gapSlackPx = 24,
            minStripPx = 98,
        )
        assertEquals(800, landscape.leftWidth)
        assertEquals(800, landscape.rightWidth)

        val stopped = EdgeStripLayout.widths(
            screenWidth = 720,
            islandRunning = false,
            landscape = false,
            anchorCenterX = 360,
            islandRestingWidthPx = 220,
            gapSlackPx = 24,
            minStripPx = 98,
        )
        assertEquals(360, stopped.leftWidth)
        assertEquals(360, stopped.rightWidth)
    }

    @Test
    fun `anchorOffsetX clamps camera shift within screen margins`() {
        assertEquals(
            0,
            CutoutMath.anchorOffsetX(
                screenWidth = 720,
                cutoutCenterX = 360f,
                autoAnchor = true,
                offsetXPx = 0f,
                restingWidthPx = 220f,
                marginPx = 12f,
            ),
        )
        val clampedLeft = CutoutMath.anchorOffsetX(
            screenWidth = 720,
            cutoutCenterX = 40f,
            autoAnchor = true,
            offsetXPx = 0f,
            restingWidthPx = 220f,
            marginPx = 12f,
        )
        assertEquals(-238, clampedLeft)
    }
}
