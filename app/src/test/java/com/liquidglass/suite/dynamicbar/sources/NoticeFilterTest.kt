package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService.Ranking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeFilterTest {

    private fun preview(
        flags: Int = 0,
        category: String? = Notification.CATEGORY_MESSAGE,
        importance: Int = NotificationManager.IMPORTANCE_HIGH,
        matches: Boolean = true,
        hasProgress: Boolean = false,
        alreadyShown: Boolean = false,
    ) = NoticeFilter.shouldPreview(flags, category, importance, matches, hasProgress, alreadyShown)

    @Test
    fun `a normal message is previewed`() {
        assertTrue(preview())
        assertTrue(preview(importance = NotificationManager.IMPORTANCE_UNSPECIFIED))
    }

    @Test
    fun `updates of a chat notification are previewed again`() {
        assertTrue(preview(alreadyShown = true))
    }

    @Test
    fun `alert-once updates are not previewed twice`() {
        assertTrue(preview(flags = Notification.FLAG_ONLY_ALERT_ONCE))
        assertFalse(preview(flags = Notification.FLAG_ONLY_ALERT_ONCE, alreadyShown = true))
    }

    @Test
    fun `ongoing, foreground service and progress notifications are skipped`() {
        assertFalse(preview(flags = Notification.FLAG_ONGOING_EVENT))
        assertFalse(preview(flags = Notification.FLAG_FOREGROUND_SERVICE))
        assertFalse(preview(hasProgress = true))
        assertFalse(preview(category = Notification.CATEGORY_PROGRESS))
    }

    @Test
    fun `summaries, services, media and minimum importance are skipped`() {
        assertFalse(preview(flags = Notification.FLAG_GROUP_SUMMARY))
        assertFalse(preview(category = Notification.CATEGORY_SERVICE))
        assertFalse(preview(category = Notification.CATEGORY_TRANSPORT))
        assertFalse(preview(importance = NotificationManager.IMPORTANCE_MIN))
        assertFalse(preview(importance = NotificationManager.IMPORTANCE_NONE))
    }

    @Test
    fun `do not disturb hides previews`() {
        assertFalse(preview(matches = false))
    }

    @Test
    fun `channel lock screen override is applied when stricter`() {
        assertEquals(
            Notification.VISIBILITY_PUBLIC,
            NoticeFilter.effectiveVisibility(Notification.VISIBILITY_PUBLIC, Ranking.VISIBILITY_NO_OVERRIDE),
        )
        assertEquals(
            Notification.VISIBILITY_PUBLIC,
            NoticeFilter.effectiveVisibility(Notification.VISIBILITY_PUBLIC, null),
        )
        assertEquals(
            Notification.VISIBILITY_SECRET,
            NoticeFilter.effectiveVisibility(Notification.VISIBILITY_PUBLIC, Notification.VISIBILITY_SECRET),
        )
        assertEquals(
            Notification.VISIBILITY_PRIVATE,
            NoticeFilter.effectiveVisibility(Notification.VISIBILITY_PRIVATE, Notification.VISIBILITY_PUBLIC),
        )
    }
}
