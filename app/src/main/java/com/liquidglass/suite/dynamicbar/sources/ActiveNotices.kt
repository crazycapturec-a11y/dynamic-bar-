package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.app.PendingIntent
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A notification button; [remoteInputs] set means it takes typed text (Reply). */
data class NoticeAction(
    val title: String,
    val intent: PendingIntent?,
    val remoteInputs: List<android.app.RemoteInput> = emptyList(),
) {
    val isReply: Boolean get() = remoteInputs.any { it.allowFreeFormInput }
}

/** One notification that is currently posted on the device. */
data class ActiveNotice(
    val key: String,
    val packageName: String,
    val app: String,
    val title: String,
    val body: String,
    val postedAt: Long,
    val icon: ImageBitmap?,
    val contentIntent: PendingIntent?,
    /**
     * Notification.VISIBILITY_* after applying the channel's lock-screen
     * override: PUBLIC (1), PRIVATE (0) or SECRET (-1).
     */
    val visibility: Int = Notification.VISIBILITY_PRIVATE,
    /** Title / text of Notification.publicVersion, shown instead of private content when locked. */
    val publicTitle: String? = null,
    val publicBody: String? = null,
    val category: String? = null,
    /** Ongoing (cannot be swiped away): navigation, rides, timers, services. */
    val ongoing: Boolean = false,
    /** 0–1 for a determinate progress bar, -1 for indeterminate, null for none. */
    val progress: Float? = null,
    /** Where Filter & Summary allow this notification to appear. */
    val verdict: com.liquidglass.suite.notify.Verdict = com.liquidglass.suite.notify.Verdict.Show,
    /** The whole message (BigText / last messages) for the long-press preview. */
    val fullText: String? = null,
    /** BigPicture image, shown in the preview. */
    val picture: ImageBitmap? = null,
    /** The notification's buttons (Reply, Mark as read, …) for the preview. */
    val actions: List<NoticeAction> = emptyList(),
    /** Show Previews hid the text (until the phone is unlocked). */
    val previewHidden: Boolean = false,
) {
    /** Navigation, rides, deliveries, timers: shown as a Live Activity on the lock screen. */
    val isLiveActivity: Boolean
        get() = ongoing && category != Notification.CATEGORY_TRANSPORT &&
            (progress != null || category in LiveCategories || packageName in LivePackages)

    /** Media player notifications: the lock screen player shows them instead. */
    val isMedia: Boolean get() = category == Notification.CATEGORY_TRANSPORT

    companion object {
        val LiveCategories = setOf(
            Notification.CATEGORY_NAVIGATION,
            Notification.CATEGORY_PROGRESS,
            // CATEGORY_STOPWATCH / WORKOUT / LOCATION_SHARING (Android 12), by value.
            "stopwatch",
            "workout",
            "location_sharing",
            Notification.CATEGORY_ALARM,
        )

        val LivePackages = setOf(
            "com.google.android.apps.maps",
            "com.waze",
            "com.ubercab",
            "com.ubercab.eats",
            "com.pickme.passenger",
            "com.bolt.consumer",
            "com.ola.cabs",
            "com.grabtaxi.passenger",
            "com.ubercab.driver",
            "com.deliveroo.orderapp",
            "com.dd.doordash",
            "com.sec.android.app.clockpackage",
            "com.google.android.deskclock",
            "com.android.deskclock",
        )
    }
}

/**
 * Mirror of the real notification shade, fed by [NotificationRelay]. Used by the
 * lock screen and by the home screen's pull-down notification centre so both
 * show the same list the system shows. The lock screen must pass items through
 * [com.liquidglass.suite.lockscreen.LockPrivacy] before showing them.
 */
/**
 * iPhone-style red badges for the home screen: unread count per app, from the
 * notifications that are posted now. Updated with [NoticeStore].
 */
object BadgeStore {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    fun publish(counts: Map<String, Int>) {
        if (_counts.value != counts) _counts.value = counts
    }

    /** One app's badge: the app's own number when it gives one (WhatsApp, Gmail…), else how many notifications it has. */
    fun countFor(notifications: Int, appNumber: Int): Int = maxOf(notifications, appNumber).coerceAtLeast(0)

    /** iOS writes big numbers out in full with a thin space: "1 044". Past 9 999 it stays short. */
    fun label(count: Int): String = when {
        count > 9_999 -> "9999+"
        count >= 1_000 -> "${count / 1_000}\u2009${(count % 1_000).toString().padStart(3, '0')}"
        else -> count.toString()
    }
}

object NoticeStore {

    private val _items = MutableStateFlow<List<ActiveNotice>>(emptyList())
    val items: StateFlow<List<ActiveNotice>> = _items.asStateFlow()

    fun publish(notices: List<ActiveNotice>) {
        _items.value = notices
    }
}
