package com.liquidglass.suite.dynamicbar

import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short in-memory record of everything that can make the island move on
 * screen: its window being rebuilt or resized, the helper coming and going,
 * and what the island shows. Part of the Helper report, so "the island
 * dances" on a phone can be traced to its cause.
 */
object IslandMotionLog {

    private const val MAX = 60
    private val lines = ArrayDeque<String>()
    private val windowChanges = ArrayDeque<Long>()
    private val format = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    /** Whether the island's window is screen-wide and steady (not the resize fallback) right now. */
    @Volatile
    var steady: Boolean = false

    /** Why the island is not steady, when it is not: the one line that explains a report. */
    @Volatile
    var fallback: String = ""

    /** Window layer attached right now ("accessibility" vs "app overlay"). */
    @Volatile
    var windowLayer: String = ""

    /** Whether the active touch window currently accepts touches. */
    @Volatile
    var touchable: Boolean = true

    @Volatile
    private var touchesSeen: Int = 0

    @Volatile
    private var lastTouchSource: String = ""

    @Synchronized
    fun recordTouch(source: String) {
        touchesSeen++
        lastTouchSource = source
    }

    @Synchronized
    fun note(text: String) {
        lines.addLast(format.format(Date()) + "  " + text)
        while (lines.size > MAX) lines.removeFirst()
    }

    /** The island's window moved or changed size. */
    @Synchronized
    fun window(text: String) {
        val now = SystemClock.elapsedRealtime()
        windowChanges.addLast(now)
        while (windowChanges.isNotEmpty() && now - windowChanges.first() > 60_000L) windowChanges.removeFirst()
        note("window: $text")
    }

    @Synchronized
    fun windowChangesLastMinute(): Int {
        val now = SystemClock.elapsedRealtime()
        while (windowChanges.isNotEmpty() && now - windowChanges.first() > 60_000L) windowChanges.removeFirst()
        return windowChanges.size
    }

    @Synchronized
    fun report(): String = buildString {
        append("Island window: ").append(
            if (steady) "steady, screen-wide"
            else "follows the island (fallback" +
                (if (fallback.isEmpty()) "" else ": $fallback") + ")",
        ).append('\n')
        append("Island touch: layer=")
            .append(windowLayer.ifEmpty { "none" })
            .append(", touchable=").append(touchable)
            .append(", touches=").append(touchesSeen)
            .apply { if (lastTouchSource.isNotEmpty()) append(" (last: ").append(lastTouchSource).append(')') }
            .append('\n')
        append("Window changes in the last minute: ").append(windowChangesLastMinute()).append('\n')
        append("Island motion (newest last):\n")
        if (lines.isEmpty()) append("  (empty)\n")
        lines.forEach { append("  ").append(it).append('\n') }
    }
}
