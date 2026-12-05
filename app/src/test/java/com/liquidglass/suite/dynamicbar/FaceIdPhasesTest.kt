package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Test

class FaceIdPhasesTest {
    @Test
    fun scanThenProcessThenTick() {
        assertEquals(FaceIdPhases.Phase.Scanning, FaceIdPhases.phase(0.1f))
        assertEquals(FaceIdPhases.Phase.Processing, FaceIdPhases.phase(0.5f))
        assertEquals(FaceIdPhases.Phase.Done, FaceIdPhases.phase(0.9f))
    }

    @Test
    fun localProgressRunsZeroToOneInsideEachPhase() {
        assertEquals(0f, FaceIdPhases.local(0f), 0.001f)
        assertEquals(1f, FaceIdPhases.local(1f), 0.001f)
        assertEquals(0.5f, FaceIdPhases.local(0.21f), 0.01f)
    }
}
