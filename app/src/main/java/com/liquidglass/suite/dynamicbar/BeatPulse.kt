package com.liquidglass.suite.dynamicbar

import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure timing maths for the island's moving parts: the music beat ring, the
 * waveform bars and other loops. Everything is a function of a plain
 * millisecond clock, so the island keeps moving even when Android's animation
 * scale is 0 (Samsung power saving) and nothing runs while the screen is off.
 */
internal object BeatPulse {

    /** Tempo picked per song, so each track pulses a little differently (92–128 BPM). */
    fun bpmFor(seed: String): Float {
        val h = seed.hashCode()
        val step = ((h % 9) + 9) % 9
        return 92f + step * 4.5f
    }

    fun beatMs(bpm: Float): Float = 60_000f / bpm.coerceIn(40f, 220f)

    /**
     * 0..1 pulse for time [ms]: a sharp kick on every beat that decays, a
     * stronger downbeat every bar (4 beats) and a soft off-beat hi-hat.
     */
    fun level(ms: Long, bpm: Float): Float {
        val beat = beatMs(bpm)
        val position = ms.coerceAtLeast(0L) / beat
        val index = position.toLong()
        val x = position - index
        val accent = when ((index % 4).toInt()) {
            0 -> 1f
            2 -> 0.82f
            else -> 0.64f
        }
        val kick = exp(-x * 6.5f) * accent
        val off = (x + 0.5f) % 1f
        val hat = exp(-off * 11f) * 0.22f
        return (kick + hat).coerceIn(0f, 1f)
    }

    /** Rotation of the rainbow around the island: one full turn every [turnMs]. */
    fun sweepDegrees(ms: Long, turnMs: Long = 2_600L): Float =
        (ms.coerceAtLeast(0L) % turnMs) * 360f / turnMs

    /** 0..1..0 with ease in and out, [periodMs] per half swing. */
    fun pingPong(ms: Long, periodMs: Int): Float {
        if (periodMs <= 0) return 0f
        val p = (ms.coerceAtLeast(0L) % (2L * periodMs)).toFloat() / periodMs
        val x = if (p <= 1f) p else 2f - p
        return x * x * (3f - 2f * x)
    }

    /** 0..1 loop over [periodMs]. */
    fun loop(ms: Long, periodMs: Int): Float =
        if (periodMs <= 0) 0f else (ms.coerceAtLeast(0L) % periodMs).toFloat() / periodMs

    /** Slow breathing 0..1 used to keep the ring alive between beats. */
    fun breathe(ms: Long): Float = (sin(ms / 900.0) * 0.5 + 0.5).toFloat()
}
