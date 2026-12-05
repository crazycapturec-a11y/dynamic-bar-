package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatPulseTest {

    @Test
    fun tempoStaysInRangeAndIsStablePerSong() {
        listOf("", "Kanavae", "Blinding Lights", "x".repeat(200)).forEach { title ->
            val bpm = BeatPulse.bpmFor(title)
            assertTrue(bpm in 92f..128f)
            assertEquals(bpm, BeatPulse.bpmFor(title), 0f)
        }
    }

    @Test
    fun kickPeaksOnTheBeatAndDecays() {
        val bpm = 120f // 500 ms per beat
        val onBeat = BeatPulse.level(0, bpm)
        val later = BeatPulse.level(200, bpm)
        assertTrue(onBeat > 0.9f)
        assertTrue(later < onBeat)
        // Downbeat (beat 0) is stronger than beat 1.
        assertTrue(BeatPulse.level(0, bpm) > BeatPulse.level(500, bpm))
    }

    @Test
    fun levelIsAlwaysInRange() {
        for (ms in 0L..10_000L step 37L) {
            val v = BeatPulse.level(ms, 117f)
            assertTrue(v in 0f..1f)
        }
    }

    @Test
    fun sweepAndLoopsWrap() {
        assertEquals(0f, BeatPulse.sweepDegrees(0), 0.001f)
        assertEquals(180f, BeatPulse.sweepDegrees(1_300), 0.001f)
        assertEquals(0f, BeatPulse.sweepDegrees(2_600), 0.001f)
        assertEquals(0.5f, BeatPulse.loop(2_000, 4_000), 0.001f)
        assertEquals(0f, BeatPulse.pingPong(0, 300), 0.001f)
        assertEquals(1f, BeatPulse.pingPong(300, 300), 0.001f)
        assertEquals(0f, BeatPulse.pingPong(600, 300), 0.001f)
        assertEquals(0f, BeatPulse.pingPong(100, 0), 0f)
    }
}
