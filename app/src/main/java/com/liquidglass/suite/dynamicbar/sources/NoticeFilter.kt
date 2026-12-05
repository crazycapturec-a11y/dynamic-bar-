package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService.Ranking

/** Which posted notifications deserve an island preview. Pure, so it is unit tested. */
internal object NoticeFilter {

    /**
     * @param flags Notification.flags
     * @param importance channel importance from the listener ranking, or
     *   [NotificationManager.IMPORTANCE_UNSPECIFIED] when unknown.
     * @param matchesInterruptionFilter false when Do Not Disturb hides it.
     * @param hasProgress true for download / upload style progress notifications.
     * @param alreadyShown true when this key was previewed before.
     */
    fun shouldPreview(
        flags: Int,
        category: String?,
        importance: Int,
        matchesInterruptionFilter: Boolean,
        hasProgress: Boolean,
        alreadyShown: Boolean,
    ): Boolean {
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        // Ongoing notifications (navigation, downloads, foreground services)
        // update constantly; previewing each update would flood the island.
        if (flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0) {
            return false
        }
        if (flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 && alreadyShown) return false
        if (hasProgress) return false
        when (category) {
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            -> return false
        }
        if (importance != NotificationManager.IMPORTANCE_UNSPECIFIED &&
            importance <= NotificationManager.IMPORTANCE_MIN
        ) {
            return false
        }
        return matchesInterruptionFilter
    }

    /** Most restrictive of the notification's own visibility and the channel's lock-screen override. */
    fun effectiveVisibility(notificationVisibility: Int, channelLockscreenVisibility: Int?): Int {
        val channel = channelLockscreenVisibility
            ?.takeIf { it != Ranking.VISIBILITY_NO_OVERRIDE }
            ?: return notificationVisibility
        return minOf(notificationVisibility, channel)
    }
}
