package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeStackTest {

    private fun notice(key: String, app: String, body: String) = IslandContent.Notice(
        app = app,
        title = app,
        body = body,
        packageName = app.lowercase(),
        key = key,
    )

    @Test
    fun newestNoticeIsTheCard() {
        val stack = NoticeStack()
        stack.push(notice("a", "WhatsApp", "first"))
        val card = stack.push(notice("b", "Gmail", "second"))
        assertEquals("b", card?.key)
        assertEquals(2, stack.size)
    }

    @Test
    fun aRepostedNotificationReplacesItsOldCopy() {
        val stack = NoticeStack()
        stack.push(notice("a", "WhatsApp", "old text"))
        val card = stack.push(notice("a", "WhatsApp", "new text"))
        assertEquals(1, stack.size)
        assertEquals("new text", card?.body)
    }

    @Test
    fun oneAppGroupsIntoOneCard() {
        val stack = NoticeStack()
        stack.push(notice("a", "WhatsApp", "one"))
        stack.push(notice("b", "WhatsApp", "two"))
        val card = stack.push(notice("c", "WhatsApp", "three"))
        assertEquals(3, card?.count)
        assertEquals(listOf("WhatsApp: three", "WhatsApp: two", "WhatsApp: one"), card?.lines)
        assertEquals(0, card?.behind)
    }

    @Test
    fun otherAppsWaitBehindTheCard() {
        val stack = NoticeStack()
        stack.push(notice("a", "Gmail", "mail"))
        stack.push(notice("b", "WhatsApp", "one"))
        val card = stack.push(notice("c", "WhatsApp", "two"))
        assertEquals(2, card?.count)
        assertEquals(1, card?.behind)
    }

    @Test
    fun swipeUpShowsTheNextNotice() {
        val stack = NoticeStack()
        stack.push(notice("a", "Gmail", "mail"))
        stack.push(notice("b", "WhatsApp", "chat"))
        val next = stack.dismissTop()
        assertEquals("a", next?.key)
        assertEquals(1, stack.size)
    }

    @Test
    fun dismissingOneElsewhereUpdatesTheCount() {
        val stack = NoticeStack()
        stack.push(notice("a", "WhatsApp", "one"))
        stack.push(notice("b", "WhatsApp", "two"))
        stack.push(notice("c", "WhatsApp", "three"))
        val card = stack.dismiss("b")
        assertEquals(2, card?.count)
        assertTrue(card?.lines?.contains("WhatsApp: two") == false)
    }

    @Test
    fun onlyTheNewestFiveAreKept() {
        val stack = NoticeStack()
        for (i in 1..7) stack.push(notice("k$i", "App$i", "body$i"))
        assertEquals(NoticeStack.MAX, stack.size)
        assertEquals("k7", stack.card()?.key)
    }

    @Test
    fun clearingEmptiesTheCard() {
        val stack = NoticeStack()
        stack.push(notice("a", "WhatsApp", "one"))
        stack.clear()
        assertNull(stack.card())
    }
}
