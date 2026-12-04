package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs

/**
 * Feeds the island with real system events: whatever media session is playing
 * (Spotify, YouTube Music, podcasts...) and incoming notifications.
 *
 * Needs notification access, which the user grants in system settings.
 */
class NotificationRelay : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null

    private val sessionCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() {
            controller = null
            IslandController.setMedia(null)
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (controller == null) {
                attachBestSession()
            } else {
                publish()
            }
            handler.postDelayed(this, 1000L)
        }
    }

    private val clearNotice = Runnable { IslandController.clearNotice() }

    override fun onListenerConnected() {
        instance = this
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        refreshActive()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(clearNotice)
        controller?.unregisterCallback(sessionCallback)
        controller = null
        MediaActions.controller = null
        IslandController.setMedia(null)
        NoticeStore.publish(emptyList())
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(clearNotice)
        controller?.unregisterCallback(sessionCallback)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        if (posted.packageName == packageName) return
        refreshActive()

        if (posted.notification.category == Notification.CATEGORY_TRANSPORT) {
            attachBestSession()
            publish()
            return
        }
        if (!IslandPrefs.notices.value) return

        val notification = posted.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.category == Notification.CATEGORY_SERVICE) return
        if (notification.priority <= Notification.PRIORITY_MIN) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        if (title.isEmpty()) return
        val body = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            ?.toString()?.trim().orEmpty()

        val icon = runCatching {
            notification.smallIcon.loadDrawable(this)?.toBitmap(width = 96, height = 96)?.asImageBitmap()
        }.getOrNull()

        IslandController.showNotice(
            IslandContent.Notice(
                app = appLabel(posted.packageName),
                title = title,
                body = body,
                icon = icon,
                packageName = posted.packageName,
            )
        )

        handler.removeCallbacks(clearNotice)
        handler.postDelayed(clearNotice, 6000L)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActive()
        if (sbn == null) return
        val current = IslandController.content.value
        if (current is IslandContent.Notice && current.packageName == sbn.packageName) {
            IslandController.clearNotice()
        }
    }

    /** Copies the live notification shade into [NoticeStore] for the lock screen and home shade. */
    private fun refreshActive() {
        val posted = runCatching { activeNotifications?.toList() ?: emptyList() }
            .getOrDefault(emptyList())

        val items = posted.asSequence()
            .filter { it.packageName != packageName }
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .sortedByDescending { it.postTime }
            .take(12)
            .mapNotNull { sbn ->
                val extras = sbn.notification.extras ?: return@mapNotNull null
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)
                    ?.toString()?.trim().orEmpty()
                if (title.isEmpty()) return@mapNotNull null
                val body = (extras.getCharSequence(Notification.EXTRA_TEXT)
                    ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
                    ?.toString()?.trim().orEmpty()
                val icon = runCatching {
                    sbn.notification.smallIcon.loadDrawable(this)
                        ?.toBitmap(width = 72, height = 72)
                        ?.asImageBitmap()
                }.getOrNull()
                ActiveNotice(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    app = appLabel(sbn.packageName),
                    title = title,
                    body = body,
                    postedAt = sbn.postTime,
                    icon = icon,
                    contentIntent = runCatching { sbn.notification.contentIntent }.getOrNull(),
                )
            }
            .toList()

        NoticeStore.publish(items)
    }

    private fun attachBestSession() {
        val sessions = runCatching {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            manager.getActiveSessions(ComponentName(this, NotificationRelay::class.java))
        }.getOrDefault(emptyList())

        val best = sessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING && it.metadata != null
        } ?: sessions.firstOrNull { it.metadata != null }

        if (best === controller) return

        controller?.unregisterCallback(sessionCallback)
        controller = best
        best?.registerCallback(sessionCallback, handler)
        MediaActions.controller = best
    }

    private fun publish() {
        if (!IslandPrefs.music.value) {
            IslandController.setMedia(null)
            return
        }
        val session = controller ?: return
        val metadata = session.metadata
        val state = session.playbackState

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        if (title.isNullOrBlank()) {
            IslandController.setMedia(null)
            return
        }
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val artwork = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)

        IslandController.setMedia(
            IslandContent.Music(
                title = title,
                artist = artist,
                artwork = artwork?.asImageBitmap(),
                playing = state?.state == PlaybackState.STATE_PLAYING,
                positionMs = (state?.position ?: 0L).coerceAtLeast(0L),
                durationMs = duration,
                packageName = session.packageName,
            )
        )
    }

    private fun appLabel(target: String): String = runCatching {
        val info = packageManager.getApplicationInfo(target, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(target)

    companion object {
        @Volatile
        var instance: NotificationRelay? = null
            private set

        /** Clears every posted notification, like the system shade's "Clear all". */
        fun clearAll() {
            runCatching { instance?.cancelAllNotifications() }
            NoticeStore.publish(emptyList())
        }
    }
}
