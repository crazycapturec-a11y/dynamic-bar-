package com.liquidglass.suite.dynamicbar

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * The colour iOS tints the island's waveform with: the most vivid colour on
 * the album art, kept bright enough to read on the black island. Works for
 * every player, not one app's brand colour.
 */
object ArtworkColor {

    /** Fallback when there is no artwork, or the artwork is grey. */
    const val FALLBACK: Int = 0xFFE5E5EA.toInt()

    /** Samples a small copy of [bitmap]. Cheap; call off the main thread if you can. */
    fun accent(bitmap: Bitmap): Int {
        val small = runCatching {
            val source = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            Bitmap.createScaledBitmap(source, SAMPLE, SAMPLE, true)
        }.getOrNull() ?: return FALLBACK
        val pixels = IntArray(SAMPLE * SAMPLE)
        small.getPixels(pixels, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        return accent(pixels)
    }

    /**
     * Picks the colour family with the most vivid pixels (hue buckets weighted by
     * saturation and brightness), averages it and lifts it to a readable brightness.
     */
    fun accent(pixels: IntArray): Int {
        val buckets = 12
        val weight = DoubleArray(buckets)
        val r = DoubleArray(buckets)
        val g = DoubleArray(buckets)
        val b = DoubleArray(buckets)
        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            val red = (p shr 16) and 0xFF
            val green = (p shr 8) and 0xFF
            val blue = p and 0xFF
            val hi = max(red, max(green, blue))
            val lo = min(red, min(green, blue))
            if (hi < 40) continue
            val saturation = (hi - lo) / hi.toDouble()
            if (saturation < 0.22) continue
            val hue = hueOf(red, green, blue, hi, lo)
            val bucket = ((hue / 360.0) * buckets).toInt().coerceIn(0, buckets - 1)
            val w = saturation * saturation * (hi / 255.0)
            weight[bucket] += w
            r[bucket] += red * w
            g[bucket] += green * w
            b[bucket] += blue * w
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: return FALLBACK
        if (weight[best] < pixels.size * 0.004) return FALLBACK
        return lift(
            (r[best] / weight[best]).toInt(),
            (g[best] / weight[best]).toInt(),
            (b[best] / weight[best]).toInt(),
        )
    }

    /** Scales the colour up so its brightest channel is at least [MIN_PEAK]. */
    internal fun lift(red: Int, green: Int, blue: Int): Int {
        val peak = max(red, max(green, blue)).coerceAtLeast(1)
        val scale = if (peak < MIN_PEAK) MIN_PEAK / peak.toDouble() else 1.0
        fun c(v: Int) = (v * scale).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c(red) shl 16) or (c(green) shl 8) or c(blue)
    }

    private fun hueOf(r: Int, g: Int, b: Int, hi: Int, lo: Int): Double {
        val d = (hi - lo).toDouble()
        if (d == 0.0) return 0.0
        val h = when (hi) {
            r -> ((g - b) / d) % 6
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        } * 60
        return if (h < 0) h + 360 else h
    }

    private const val SAMPLE = 24
    private const val MIN_PEAK = 200
}
