package com.liquidglass.suite.notify

/** Per-app "Mute for 1 hour / today" (pure rules, unit tested). */
object MuteRules {
    const val HOUR_MS = 60 * 60 * 1000L

    fun isMuted(until: Map<String, Long>, packageName: String, now: Long): Boolean =
        (until[packageName] ?: 0L) > now

    /** Drops expired entries so the saved map does not grow for ever. */
    fun prune(until: Map<String, Long>, now: Long): Map<String, Long> = until.filterValues { it > now }

    /** Milliseconds until local midnight, for "Mute for today". */
    fun untilMidnight(now: Long, offsetMs: Long): Long {
        val day = 24 * HOUR_MS
        val local = now + offsetMs
        return day - Math.floorMod(local, day)
    }
}

/** One entry in Notification History. */
data class HistoryItem(
    val key: String,
    val packageName: String,
    val app: String,
    val title: String,
    val body: String,
    val postedAt: Long,
)

/** Pure list rules for Notification History (unit tested). */
object HistoryRules {
    const val MAX = 300

    /** Newest first; an update to the same notification with the same text is not stored twice. */
    fun add(list: List<HistoryItem>, item: HistoryItem, max: Int = MAX): List<HistoryItem> {
        if (item.title.isBlank() && item.body.isBlank()) return list
        val duplicate = list.firstOrNull { it.key == item.key }
        if (duplicate != null && duplicate.title == item.title && duplicate.body == item.body) return list
        return (listOf(item) + list).take(max)
    }

    fun search(list: List<HistoryItem>, query: String): List<HistoryItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return list
        return list.filter {
            it.app.lowercase().contains(q) || it.title.lowercase().contains(q) || it.body.lowercase().contains(q)
        }
    }
}
