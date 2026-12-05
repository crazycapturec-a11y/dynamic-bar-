package com.liquidglass.suite.lockscreen

import android.app.Notification
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LockPrivacyTest {

    private fun notice(
        visibility: Int,
        publicTitle: String? = null,
        publicBody: String? = null,
    ) = ActiveNotice(
        key = "k",
        packageName = "com.chat",
        app = "Chat",
        title = "Alex",
        body = "The door code is 4321",
        postedAt = 0L,
        icon = null,
        contentIntent = null,
        visibility = visibility,
        publicTitle = publicTitle,
        publicBody = publicBody,
    )

    private val showAll = LockPrivacy.Policy(showNotifications = true, showPrivate = true)
    private val hideSensitive = LockPrivacy.Policy(showNotifications = true, showPrivate = false)
    private val hideAll = LockPrivacy.Policy(showNotifications = false, showPrivate = true)

    @Test
    fun `public notifications are shown in full`() {
        val n = notice(Notification.VISIBILITY_PUBLIC)
        assertSame(n, LockPrivacy.forLockScreen(n, hideSensitive))
    }

    @Test
    fun `secret notifications are never shown`() {
        assertNull(LockPrivacy.forLockScreen(notice(Notification.VISIBILITY_SECRET), showAll))
    }

    @Test
    fun `private notifications are shown when sensitive content is allowed`() {
        val n = notice(Notification.VISIBILITY_PRIVATE)
        assertSame(n, LockPrivacy.forLockScreen(n, showAll))
    }

    @Test
    fun `private notifications are redacted when sensitive content is hidden`() {
        val shown = LockPrivacy.forLockScreen(notice(Notification.VISIBILITY_PRIVATE), hideSensitive)!!
        assertEquals("Notification", shown.title)
        assertEquals("Contents hidden", shown.body)
        assertEquals("Chat", shown.app)
    }

    @Test
    fun `redaction uses the public version when the app supplied one`() {
        val shown = LockPrivacy.forLockScreen(
            notice(Notification.VISIBILITY_PRIVATE, publicTitle = "1 new message", publicBody = null),
            hideSensitive,
        )!!
        assertEquals("1 new message", shown.title)
        assertEquals("", shown.body)
    }

    @Test
    fun `nothing is shown when lock screen notifications are off`() {
        assertNull(LockPrivacy.forLockScreen(notice(Notification.VISIBILITY_PUBLIC), hideAll))
        assertEquals(emptyList<ActiveNotice>(), LockPrivacy.filter(listOf(notice(Notification.VISIBILITY_PUBLIC)), hideAll))
    }

    @Test
    fun alwaysShowOverridesTheSystemSwitchButStillRedactsSecret() {
        val n = notice(Notification.VISIBILITY_PUBLIC)
        assertSame(n, LockPrivacy.forLockScreen(n, hideAll, always = true))
        val secret = LockPrivacy.forLockScreen(notice(Notification.VISIBILITY_SECRET), showAll, always = true)!!
        assertEquals("Contents hidden", secret.body)
    }
}
