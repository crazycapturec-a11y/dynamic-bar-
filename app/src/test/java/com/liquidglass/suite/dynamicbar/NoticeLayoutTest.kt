package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeLayoutTest {
    @Test
    fun `wrapped line estimate respects blank text and maximum`() {
        assertEquals(0, NoticeLayout.estimatedLines("  ", 3))
        assertEquals(1, NoticeLayout.estimatedLines("Hello", 3))
        assertEquals(3, NoticeLayout.estimatedLines("one two three four five six", 3, charsPerLine = 4))
    }

    @Test
    fun `long notification and actions need more room`() {
        val short = NoticeLayout.expandedHeightDp(
            title = "Hi",
            body = "There",
            groupedLines = emptyList(),
            hasActions = false,
            replyOpen = false,
            behind = 0,
        )
        val long = NoticeLayout.expandedHeightDp(
            title = "A very long notification title which wraps onto another line",
            body = "A long message which also wraps onto several lines instead of being cut off",
            groupedLines = emptyList(),
            hasActions = true,
            replyOpen = false,
            behind = 0,
        )
        assertTrue(long > short)
        assertTrue(long >= 180)
    }

    @Test
    fun `grouped messages use their own height calculation`() {
        val one = NoticeLayout.alertHeightDp("Hi", "There", emptyList(), 0)
        val many = NoticeLayout.alertHeightDp(
            title = "Chat",
            body = "",
            groupedLines = listOf(
                "Anna: A message which is long enough to wrap",
                "Ben: Another long message which also wraps",
                "Cid: A third message which wraps as well",
            ),
            behind = 2,
        )
        assertTrue(many > one)
        assertTrue(many <= 200)
    }
}
