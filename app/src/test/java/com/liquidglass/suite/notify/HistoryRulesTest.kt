package com.liquidglass.suite.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryRulesTest {

    private fun item(key: String, title: String = "t", body: String = "b") =
        HistoryItem(key, "pkg", "App", title, body, 0L)

    @Test
    fun newestFirstNoDuplicatesCapped() {
        var list = emptyList<HistoryItem>()
        list = HistoryRules.add(list, item("a"))
        list = HistoryRules.add(list, item("b"))
        list = HistoryRules.add(list, item("b"))
        assertEquals(listOf("b", "a"), list.map { it.key })
        list = HistoryRules.add(list, item("b", body = "new"))
        assertEquals(3, list.size)
        val capped = (1..10).fold(emptyList<HistoryItem>()) { acc, i -> HistoryRules.add(acc, item("k$i"), max = 4) }
        assertEquals(4, capped.size)
        assertEquals("k10", capped.first().key)
        assertEquals(list, HistoryRules.add(list, item("c", "", "")))
    }

    @Test
    fun search() {
        val list = listOf(item("a", "Amma", "dinner"), item("b", "Boss", "meeting"))
        assertEquals(1, HistoryRules.search(list, "DINNER").size)
        assertEquals(2, HistoryRules.search(list, " ").size)
    }

    @Test
    fun muteRules() {
        val map = mapOf("a" to 1_000L, "b" to 10L)
        assertTrue(MuteRules.isMuted(map, "a", 500L))
        assertFalse(MuteRules.isMuted(map, "b", 500L))
        assertFalse(MuteRules.isMuted(map, "c", 0L))
        assertEquals(setOf("a"), MuteRules.prune(map, 500L).keys)
        val day = 24 * MuteRules.HOUR_MS
        assertEquals(day, MuteRules.untilMidnight(0L, 0L))
        assertEquals(day - 1000L, MuteRules.untilMidnight(1000L, 0L))
    }
}

class NumeralsTest {
    @Test
    fun convertsDigitsOnly() {
        assertEquals("9:41", Numerals.convert("9:41", Numerals.WESTERN))
        assertEquals("\u0BEF:\u0BEA\u0BE7", Numerals.convert("9:41", Numerals.TAMIL))
        assertEquals("\u0DE7\u0DE6", Numerals.convert("10", Numerals.SINHALA))
        assertEquals("AM \u0661", Numerals.convert("AM 1", Numerals.ARABIC))
        assertEquals("12", Numerals.convert("12", 99))
    }
}
