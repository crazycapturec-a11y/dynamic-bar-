package com.liquidglass.suite.dynamicbar

/**
 * Keeps the island still when its size flips back and forth by itself
 * ("the island dances"): something that keeps switching on and off (a
 * pill, the privacy dot, a player, the Siri glow) would make the pill grow
 * and shrink again and again. Once the same sizes have come round twice
 * within [WINDOW_MS], the island holds the bigger size and stays there until
 * the flipping has been quiet for [QUIET_MS]. A normal change (a pill
 * showing once and going away) never triggers it.
 *
 * Pure: no Android or Compose, unit tested. Sizes are in dp.
 */
class IslandCalm {

    private data class Change(val at: Long, val width: Float, val height: Float)

    private val changes = ArrayDeque<Change>()
    private var lastWidth = Float.NaN
    private var lastHeight = Float.NaN
    private var lastChangeAt = 0L
    private var heldWidth = 0f
    private var heldHeight = 0f

    /** True while the island is held still. */
    var holding: Boolean = false
        private set

    /** When the hold will let go if nothing changes again (only meaningful while [holding]). */
    val releaseAt: Long get() = lastChangeAt + QUIET_MS

    /** The sizes that were flipping, for the Helper report. */
    fun describe(): String = changes.joinToString(" \u2192 ") { "${it.width.toInt()}x${it.height.toInt()}" }

    /**
     * The size to show for the island's wanted size [width] x [height] at [now].
     * [userDriven]: the island is open, opening or showing something the user
     * asked for (tap, Face ID): never held, and the history starts over.
     */
    fun update(now: Long, width: Float, height: Float, userDriven: Boolean): Pair<Float, Float> {
        if (userDriven) {
            reset(width, height, now)
            return width to height
        }
        if (width != lastWidth || height != lastHeight) {
            lastWidth = width
            lastHeight = height
            lastChangeAt = now
            changes.addLast(Change(now, width, height))
        }
        while (changes.isNotEmpty() && now - changes.first().at > WINDOW_MS) changes.removeFirst()
        if (!holding && flipping()) {
            holding = true
            heldWidth = changes.maxOf { it.width }
            heldHeight = changes.maxOf { it.height }
        }
        if (holding) {
            if (now - lastChangeAt >= QUIET_MS) {
                // Quiet long enough: settle on what is wanted now.
                holding = false
                changes.clear()
                return width to height
            }
            heldWidth = maxOf(heldWidth, width)
            heldHeight = maxOf(heldHeight, height)
            return heldWidth to heldHeight
        }
        return width to height
    }

    /** Back and forth: at least [FLIPS] changes, and the island went back to a size it already had at least twice. */
    private fun flipping(): Boolean {
        if (changes.size < FLIPS) return false
        var returns = 0
        for (i in 2 until changes.size) {
            val c = changes[i]
            if (changes.subList(0, i - 1).any { it.width == c.width && it.height == c.height }) returns++
        }
        return returns >= 2
    }

    private fun reset(width: Float, height: Float, now: Long) {
        changes.clear()
        holding = false
        lastWidth = width
        lastHeight = height
        lastChangeAt = now
    }

    companion object {
        const val FLIPS = 4
        const val WINDOW_MS = 30_000L
        const val QUIET_MS = 10_000L
    }
}
