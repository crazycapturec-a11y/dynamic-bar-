package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.app.PendingIntent
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
)

/**
 * Mirror of the real notification shade, fed by [NotificationRelay]. Used by the
 * lock screen and by the home screen's pull-down notification centre so both
 * show the same list the system shows. The lock screen must pass items through
 * [com.liquidglass.suite.lockscreen.LockPrivacy] before showing them.
 */
object NoticeStore {

    private val _items = MutableStateFlow<List<ActiveNotice>>(emptyList())
    val items: StateFlow<List<ActiveNotice>> = _items.asStateFlow()

    fun publish(notices: List<ActiveNotice>) {
        _items.value = notices
    }
}
