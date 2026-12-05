package com.liquidglass.suite.dynamicbar

/** Time maths behind the island's live values. Pure functions, unit tested. */
internal object IslandMath {

    /**
     * Where the track is now. Players report a position only when something
     * changes (play, pause, seek); in between it advances at [speed] from the
     * moment of that report ([updatedAt], elapsed-realtime clock).
     */
    fun livePosition(
        positionMs: Long,
        updatedAt: Long,
        speed: Float,
        playing: Boolean,
        durationMs: Long,
        now: Long,
    ): Long {
        val base = positionMs.coerceAtLeast(0L)
        val position = if (playing && updatedAt > 0L && now > updatedAt) {
            base + ((now - updatedAt) * speed).toLong()
        } else {
            base
        }
        return if (durationMs > 0L) position.coerceIn(0L, durationMs) else position
    }

    fun remaining(endsAt: Long, now: Long): Long = (endsAt - now).coerceAtLeast(0L)

    fun elapsedSince(startedAt: Long, now: Long): Long =
        if (startedAt > 0L) (now - startedAt).coerceAtLeast(0L) else 0L

    /** m:ss below an hour, h:mm:ss above. */
    fun formatTime(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val ss = seconds.toString().padStart(2, '0')
        return if (hours > 0L) {
            "$hours:${minutes.toString().padStart(2, '0')}:$ss"
        } else {
            "$minutes:$ss"
        }
    }
}
