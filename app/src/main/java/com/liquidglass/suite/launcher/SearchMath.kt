package com.liquidglass.suite.launcher

import org.json.JSONArray
import org.json.JSONObject

/** Pure helpers behind Search: suggestions, ranking and the saved lists. */
object SearchMath {

    const val MAX_RECENT = 6
    const val SUGGESTIONS = 8

    fun bump(counts: Map<String, Int>, key: String): Map<String, Int> {
        val next = counts.toMutableMap()
        next[key] = (next[key] ?: 0) + 1
        // Keep the map small: forget the least used apps beyond 80 entries.
        return if (next.size <= 80) next else next.entries.sortedByDescending { it.value }.take(80).associate { it.toPair() }
    }

    /** Most opened first; apps never opened keep the given order after them. */
    fun <T> suggestions(apps: List<T>, key: (T) -> String, counts: Map<String, Int>, max: Int = SUGGESTIONS): List<T> =
        apps.withIndex()
            .sortedWith(compareByDescending<IndexedValue<T>> { counts[key(it.value)] ?: 0 }.thenBy { it.index })
            .take(max)
            .map { it.value }

    /**
     * Apps matching [query], best first: names that start with it, then words
     * that start with it, then names that merely contain it.
     */
    fun <T> rank(apps: List<T>, label: (T) -> String, query: String): List<T> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        fun score(name: String): Int = when {
            name.startsWith(q, ignoreCase = true) -> 0
            name.split(' ', '-', '_', '.').any { it.startsWith(q, ignoreCase = true) } -> 1
            name.contains(q, ignoreCase = true) -> 2
            else -> -1
        }
        return apps.map { it to score(label(it)) }
            .filter { it.second >= 0 }
            .sortedWith(compareBy<Pair<T, Int>> { it.second }.thenBy { label(it.first).lowercase() })
            .map { it.first }
    }

    fun remember(recent: List<String>, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return recent
        return (listOf(q) + recent.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_RECENT)
    }

    fun encodeCounts(counts: Map<String, Int>): String = JSONObject(counts.mapValues { it.value }).toString()

    fun decodeCounts(raw: String?): Map<String, Int> = runCatching {
        val json = JSONObject(raw ?: return emptyMap())
        json.keys().asSequence().associateWith { json.getInt(it) }
    }.getOrDefault(emptyMap())

    fun encodeList(items: List<String>): String = JSONArray(items).toString()

    fun decodeList(raw: String?): List<String> = runCatching {
        val json = JSONArray(raw ?: return emptyList())
        List(json.length()) { json.getString(it) }
    }.getOrDefault(emptyList())
}
