package com.liquidglass.suite.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class SummaryMathTest {

    private val utc: ZoneId = ZoneOffset.UTC

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(utc).toInstant().toEpochMilli()

    @Test
    fun timesAreCleanedSortedAndCapped() {
        assertEquals(listOf(480, 1080), SummaryMath.decodeTimes("1080, 480,480,abc,9999"))
        assertEquals(6, SummaryMath.decodeTimes("1,2,3,4,5,6,7,8").size)
        assertEquals("480,1080", SummaryMath.encodeTimes(listOf(1080, 480)))
    }

    @Test
    fun labels() {
        assertEquals("08:00", SummaryMath.label(480))
        assertEquals("18:05", SummaryMath.label(1085))
    }

    @Test
    fun nextSummaryToday() {
        val now = millis(2026, 12, 5, 9, 30)
        assertEquals(millis(2026, 12, 5, 18, 0), SummaryMath.nextAt(now, listOf(480, 1080), utc))
    }

    @Test
    fun nextSummaryTomorrow() {
        val now = millis(2026, 12, 5, 19, 0)
        assertEquals(millis(2026, 12, 6, 8, 0), SummaryMath.nextAt(now, listOf(480, 1080), utc))
        assertNull(SummaryMath.nextAt(now, emptyList(), utc))
    }

    @Test
    fun suggestsTheMiddleOfTheBiggestGap() {
        assertEquals(720, SummaryMath.suggestNew(emptyList()))
        // 18:00 → 08:00 is the 14 h gap; its middle is 01:00.
        assertEquals(60, SummaryMath.suggestNew(listOf(480, 1080)))
    }

    @Test
    fun rulesDecodeAndSkipJunk() {
        val rules = SummaryMath.decodeRules("""{"a":"Hide","b":"Default","c":"Nope","d":"Summary"}""")
        assertEquals(mapOf("a" to AppRule.Hide, "d" to AppRule.Summary), rules)
        assertEquals(emptyMap<String, AppRule>(), SummaryMath.decodeRules("not json"))
    }
}
