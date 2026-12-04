package com.liquidglass.suite.dynamicbar.sources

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
)

/**
 * Mirror of the real notification shade, fed by [NotificationRelay]. Used by the
 * lock screen and by the home screen's pull-down notification centre so both
 * show the same list the system shows.
 */
object NoticeStore {

    private val _items = MutableStateFlow<List<ActiveNotice>>(emptyList())
    val items: StateFlow<List<ActiveNotice>> = _items.asStateFlow()

    fun publish(notices: List<ActiveNotice>) {
        _items.value = notices
    }
}
