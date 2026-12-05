package com.liquidglass.suite.notify

import com.liquidglass.suite.dynamicbar.sources.ActiveNotice

/**
 * iOS Settings → Notifications → Show Previews. With "When Unlocked" the lock
 * screen shows only the app and "Notification" until Face ID / fingerprint
 * unlocks the phone, then the messages appear in place.
 */
object ShowPreviews {
    const val ALWAYS = 0
    const val WHEN_UNLOCKED = 1
    const val NEVER = 2

    val labels = listOf("Always", "When Unlocked", "Never")

    fun hidden(mode: Int, unlocked: Boolean): Boolean =
        mode == NEVER || (mode == WHEN_UNLOCKED && !unlocked)

    fun apply(notice: ActiveNotice, mode: Int, unlocked: Boolean): ActiveNotice =
        if (hidden(mode, unlocked)) notice.copy(title = notice.app, body = "Notification", previewHidden = true) else notice

    fun apply(notices: List<ActiveNotice>, mode: Int, unlocked: Boolean): List<ActiveNotice> =
        if (!hidden(mode, unlocked)) notices else notices.map { apply(it, mode, unlocked) }
}
