package com.liquidglass.suite.notify

import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowPreviewsTest {
    private val notice = ActiveNotice(
        key = "k", packageName = "com.whatsapp", app = "WhatsApp", title = "Amma", body = "Call me",
        postedAt = 0L, icon = null, contentIntent = null,
    )

    @Test
    fun whenUnlockedHidesTextUntilUnlocked() {
        val locked = ShowPreviews.apply(notice, ShowPreviews.WHEN_UNLOCKED, unlocked = false)
        assertEquals("WhatsApp", locked.title)
        assertEquals("Notification", locked.body)
        assertTrue(locked.previewHidden)
        assertEquals("Call me", ShowPreviews.apply(notice, ShowPreviews.WHEN_UNLOCKED, unlocked = true).body)
    }

    @Test
    fun alwaysAndNever() {
        assertEquals("Call me", ShowPreviews.apply(notice, ShowPreviews.ALWAYS, unlocked = false).body)
        assertEquals("Notification", ShowPreviews.apply(notice, ShowPreviews.NEVER, unlocked = true).body)
    }
}
