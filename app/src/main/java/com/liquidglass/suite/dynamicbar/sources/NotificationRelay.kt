package com.liquidglass.suite.dynamicbar.sources

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.ArtworkColor
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.EdgeLighting
import com.liquidglass.suite.dynamicbar.SecurityCodes
import com.liquidglass.suite.lockscreen.LockPrivacy
import com.liquidglass.suite.notify.HeldNotice
import com.liquidglass.suite.notify.HistoryItem
import com.liquidglass.suite.notify.NoticeHistory
import com.liquidglass.suite.notify.ReadAloud
import com.liquidglass.suite.notify.SmartPrefs
import com.liquidglass.suite.notify.NoticeFacts
import com.liquidglass.suite.notify.NoticeRules
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.notify.SummaryScheduler
import com.liquidglass.suite.notify.SummaryStore
import com.liquidglass.suite.notify.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Feeds the island with real system events: whatever media session is playing
 * (Spotify, YouTube Music, podcasts...) and incoming notifications.
 *
 * Needs notification access, which the user grants in system settings.
 *
 * Everything is event driven: media sessions through
 * [MediaSessionManager.OnActiveSessionsChangedListener] and controller callbacks,
 * notifications through the listener callbacks. Nothing polls.
 */
class NotificationRelay : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private var scope: CoroutineScope? = null
    private var refreshJob: Job? = null

    private var controller: MediaController? = null
    private var sessionManager: MediaSessionManager? = null

    /** Artwork is converted once per track; a new wrapper every update would defeat StateFlow de-duplication. */
    private var artworkKey: String? = null
    private var artwork: ImageBitmap? = null

    private val labels = ConcurrentHashMap<String, String>()

    /** Last notification per app (key and text), for the duplicate filter. */
    private val lastPosted = ConcurrentHashMap<String, Pair<String, NoticeFacts>>()

    /** Keys already previewed, so "alert once" updates do not pop up again. */
    private val previewed = object : LinkedHashMap<String, Unit>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>?) = size > 200
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
        pickSession(sessions.orEmpty())
    }

    private val sessionCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // If this player paused while another one is playing, follow the playing one.
            if (!MediaStates.isPlaying(state?.state)) pickSession(activeSessions())
            publish()
        }

        override fun onSessionDestroyed() {
            detachController()
            pickSession(activeSessions())
            publish()
        }
    }

    private val clearNotice: Runnable = object : Runnable {
        override fun run() {
            if (IslandController.noticeHold.value) {
                handler.postDelayed(this, 1_000L)
            } else {
                IslandController.clearNotice()
            }
        }
    }

    override fun onListenerConnected() {
        instance = this
        val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = coroutineScope

        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        sessionManager = manager
        runCatching {
            manager?.addOnActiveSessionsChangedListener(sessionsListener, component(), handler)
        }
        pickSession(activeSessions())
        publish()

        // Apply the Music switch immediately instead of waiting for the next track change.
        coroutineScope.launch {
            IslandPrefs.music.drop(1).collect { publish() }
        }
        // Filter & Summary changes re-sort what is already posted, right away,
        // instead of waiting for the next notification to arrive.
        coroutineScope.launch {
            combine(
                listOf<Flow<Any?>>(
                    NotifyPrefs.filterAds, NotifyPrefs.filterScreenshots, NotifyPrefs.filterSystem,
                    NotifyPrefs.filterCounters, NotifyPrefs.quietCenterOnly, NotifyPrefs.keywords,
                    NotifyPrefs.rulesJson, NotifyPrefs.summary, NotifyPrefs.summaryApps,
                )
            ) { it.toList() }.drop(1).collect { scheduleRefresh() }
        }
        scheduleRefresh()
        // Live activities already running (navigation, a ride, a Clock timer).
        scanLive()
        coroutineScope.launch {
            IslandPrefs.liveActivities.drop(1).collect { on -> if (on) scanLive() else LiveActivities.clear() }
        }
    }

    private fun scanLive() {
        val coroutineScope = scope ?: return
        coroutineScope.launch(Dispatchers.Default) {
            val posted = runCatching { activeNotifications?.toList() }.getOrNull().orEmpty()
            posted.filter { it.packageName != packageName }.forEach { sbn ->
                runCatching {
                    val label = appLabel(sbn.packageName)
                    if (!CallNotices.onPosted(this@NotificationRelay, sbn, label)) {
                        LiveActivities.onPosted(this@NotificationRelay, sbn, label, appIcon(sbn.packageName, 96))
                    }
                }
            }
        }
    }

    override fun onListenerDisconnected() {
        LiveActivities.clear()
        CallNotices.clear()
        tearDown()
        IslandController.setMedia(null)
        NoticeStore.publish(emptyList())
        BadgeStore.publish(emptyMap())
    }

    override fun onDestroy() {
        tearDown()
        super.onDestroy()
    }

    private fun tearDown() {
        if (instance === this) instance = null
        handler.removeCallbacks(clearNotice)
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        sessionManager = null
        detachController()
        scope?.cancel()
        scope = null
        refreshJob = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        if (posted.packageName == packageName) {
            // Our own Scheduled Summary belongs on the lock screen like any notification.
            if (posted.tag == SummaryScheduler.NOTIFICATION_TAG) scheduleRefresh()
            return
        }
        scheduleRefresh()

        // Filter & Summary: decide where this one may appear before anything pops up.
        val facts = factsOf(posted, rankingFor(posted.key))
        val previous = lastPosted[posted.packageName]?.takeIf { it.first != posted.key }?.second
        lastPosted[posted.packageName] = posted.key to facts
        val verdict = NoticeRules.verdict(facts, NotifyPrefs.filterConfig(), previous)
        when (verdict) {
            Verdict.Summary -> {
                SummaryStore.add(
                    this,
                    HeldNotice(posted.packageName, appLabel(posted.packageName), facts.title, facts.body, posted.postTime),
                )
                if (NotifyPrefs.removeFromShade.value && posted.isClearable) {
                    runCatching { cancelNotification(posted.key) }
                }
            }
            Verdict.Hide -> if (NotifyPrefs.removeFromShade.value && posted.isClearable) {
                runCatching { cancelNotification(posted.key) }
            }
            else -> Unit
        }

        val notification = posted.notification
        if (notification.category == Notification.CATEGORY_TRANSPORT) {
            pickSession(activeSessions())
            publish()
            return
        }
        val appName = appLabel(posted.packageName)
        // A call: the caller's name, photo and the phone app's own Answer / Decline.
        if (CallNotices.onPosted(this, posted, appName)) return
        // Navigation, rides, deliveries, Clock timers: a live activity, not a popup.
        val liveIcon = appIcon(posted.packageName, 96) ?: smallIconBitmap(notification, 96)
        if (LiveActivities.onPosted(this, posted, appName, liveIcon)) return
        // Notification History: everything that carries words, kept on this phone only.
        val groupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (!facts.ongoing && !facts.foregroundService && !groupSummary &&
            (facts.title.isNotBlank() || facts.body.isNotBlank())
        ) {
            NoticeHistory.record(
                HistoryItem(posted.key, posted.packageName, appName, facts.title, facts.body, posted.postTime)
            )
        }
        // Wallet tap-to-pay and Find My: the island's own system pill instead of a popup.
        if (!previewed.containsKey(posted.key) &&
            SystemEvents.fromNotification(posted.packageName, appName, facts.title, facts.body, facts.ongoing)
        ) {
            previewed[posted.key] = Unit
            return
        }
        if (!verdict.popsUp) return
        // Muted for an hour / for today: stays in the shade, nothing pops up.
        if (SmartPrefs.isMuted(posted.packageName)) return
        // An update of one already shown (progress, edits) does not light up again;
        // a new message in the same conversation does. Nothing during Do Not Disturb.
        val alertRanking = rankingFor(posted.key)
        val firstTime = !previewed.containsKey(posted.key) ||
            (notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) == 0
        val audible = (alertRanking?.importance ?: NotificationManager.IMPORTANCE_DEFAULT) >=
            NotificationManager.IMPORTANCE_DEFAULT && (alertRanking?.matchesInterruptionFilter() ?: true)
        if (firstTime && audible) {
            EdgeLighting.flash(this, notification.color.takeIf { it != 0 } ?: DEFAULT_EDGE)
            if (!isLocked()) ReadAloud.announce(this, appName, facts.title, facts.body)
        }
        // A security code takes the island instead of the regular notice.
        val codeShown = firstTime && !isLocked() && SecurityCodes.onNotice(this, appName, facts.title, facts.body)
        if (codeShown) previewed[posted.key] = Unit
        // The home screen is showing its own iOS banner for this one.
        if (com.liquidglass.suite.launcher.HomeBannerState.showing) return
        val wantBanner = NotifyPrefs.bannersEverywhere.value &&
            com.liquidglass.suite.launcher.BannerQueue.attached.value && !isLocked()
        if (!IslandPrefs.notices.value && !wantBanner) return

        val ranking = rankingFor(posted.key)
        val extras = notification.extras ?: return
        val alreadyShown = previewed.containsKey(posted.key)
        val preview = NoticeFilter.shouldPreview(
            flags = notification.flags,
            category = notification.category,
            importance = ranking?.importance ?: NotificationManager.IMPORTANCE_UNSPECIFIED,
            matchesInterruptionFilter = ranking?.matchesInterruptionFilter() ?: true,
            hasProgress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 ||
                extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false),
            alreadyShown = alreadyShown,
        )
        if (!preview) return

        var notice = toActiveNotice(posted, ranking, iconSize = 96) ?: return
        // The overlay can be visible over the keyguard: respect lock-screen privacy there too.
        if (isLocked()) {
            notice = LockPrivacy.forLockScreen(notice, LockPrivacy.policy(this)) ?: return
        }
        previewed[posted.key] = Unit

        // iOS banner over the open app (or the home screen) instead of the island.
        if (wantBanner && com.liquidglass.suite.launcher.BannerRules.wants(notice, System.currentTimeMillis())) {
            com.liquidglass.suite.launcher.BannerQueue.post(notice)
            return
        }
        if (!IslandPrefs.notices.value || codeShown) return

        rememberIntent(notice.key, notice.contentIntent)
        rememberActions(notice.key, notice.actions)
        IslandController.showNotice(
            IslandContent.Notice(
                app = notice.app,
                title = notice.title,
                body = notice.body,
                icon = notice.icon,
                packageName = notice.packageName,
                key = notice.key,
            )
        )

        // Settings → Dynamic Island → Notification time: the card stays that
        // long, then the small pill for a moment; "Until I tap" keeps it.
        handler.removeCallbacks(clearNotice)
        IslandPrefs.noticeHoldMs()?.let { handler.postDelayed(clearNotice, it + NOTICE_PILL_MS) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        scheduleRefresh()
        if (sbn == null) return
        LiveActivities.onRemoved(sbn.key)
        CallNotices.onRemoved(sbn.key)
        previewed.remove(sbn.key)
        recentActions.remove(sbn.key)
        // Dismissed elsewhere: its banner over apps goes too.
        com.liquidglass.suite.launcher.BannerQueue.remove(sbn.key)
        // Gone in the shade too: drop just that card, so a grouped card keeps
        // the messages that are still there and the next notice can rise.
        IslandController.removeNotice(sbn.key)
    }

    /**
     * Copies the live notification shade into [NoticeStore] for the lock screen
     * and home shade. Debounced and built off the main thread: a burst of
     * notifications costs one rebuild, and icon decoding never janks the UI.
     */
    private fun scheduleRefresh() {
        val coroutineScope = scope ?: return
        refreshJob?.cancel()
        refreshJob = coroutineScope.launch {
            delay(REFRESH_DEBOUNCE_MS)
            val items = withContext(Dispatchers.Default) { collectActive() }
            NoticeStore.publish(items)
            BadgeStore.publish(withContext(Dispatchers.Default) { collectBadges() })
        }
    }

    private fun collectActive(): List<ActiveNotice> {
        val posted = runCatching { activeNotifications?.toList() ?: emptyList() }
            .getOrDefault(emptyList())

        return posted.asSequence()
            .filter { it.packageName != packageName || it.tag == SummaryScheduler.NOTIFICATION_TAG }
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .sortedByDescending { it.postTime }
            .take(12)
            .mapNotNull { sbn -> toActiveNotice(sbn, rankingFor(sbn.key), iconSize = 72) }
            .toList()
    }

    /**
     * Red home-screen badges: per app, its own unread number (Notification.number,
     * often on the group summary) or else how many notifications it has posted.
     * Ongoing ones (music, navigation, services) and channels with badges
     * switched off in Android don't count.
     */
    private fun collectBadges(): Map<String, Int> {
        val posted = runCatching { activeNotifications?.toList() ?: emptyList() }.getOrDefault(emptyList())
        val counts = HashMap<String, Int>()
        val numbers = HashMap<String, Int>()
        posted.forEach { sbn ->
            if (sbn.packageName == packageName) return@forEach
            val n = sbn.notification
            if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return@forEach
            if (n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return@forEach
            if (n.category == Notification.CATEGORY_TRANSPORT) return@forEach
            if (rankingFor(sbn.key)?.canShowBadge() == false) return@forEach
            if (n.number > 0) numbers[sbn.packageName] = maxOf(numbers[sbn.packageName] ?: 0, n.number)
            if (n.flags and Notification.FLAG_GROUP_SUMMARY == 0) {
                counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + 1
            } else if (sbn.packageName !in counts) {
                counts[sbn.packageName] = 0
            }
        }
        return (counts.keys + numbers.keys)
            .associateWith { BadgeStore.countFor(counts[it] ?: 0, numbers[it] ?: 0) }
            .filterValues { it > 0 }
    }

    private fun toActiveNotice(sbn: StatusBarNotification, ranking: Ranking?, iconSize: Int): ActiveNotice? {
        val notification = sbn.notification
        val extras = notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        if (title.isEmpty()) return null
        val body = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            ?.toString()?.trim().orEmpty()

        val publicExtras = notification.publicVersion?.extras
        val publicTitle = publicExtras?.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val publicBody = publicExtras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()

        // The app's own colour icon, like iOS; the small status-bar glyph only as a fallback.
        val icon = appIcon(sbn.packageName, iconSize) ?: runCatching {
            notification.smallIcon?.loadDrawable(this)
                ?.toBitmap(width = iconSize, height = iconSize)
                ?.asImageBitmap()
        }.getOrNull()

        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val progress = when {
            extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) -> -1f
            progressMax > 0 -> (extras.getInt(Notification.EXTRA_PROGRESS, 0).toFloat() / progressMax).coerceIn(0f, 1f)
            else -> null
        }
        val ongoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
        val detail = NoticeDetailReader.read(notification)
        val verdict = if (sbn.packageName == packageName) {
            Verdict.Show
        } else {
            NoticeRules.verdict(factsOf(sbn, ranking), NotifyPrefs.filterConfig())
        }

        return ActiveNotice(
            key = sbn.key,
            packageName = sbn.packageName,
            app = appLabel(sbn.packageName),
            title = title,
            body = body,
            postedAt = sbn.postTime,
            icon = icon,
            contentIntent = runCatching { notification.contentIntent }.getOrNull(),
            visibility = NoticeFilter.effectiveVisibility(
                notification.visibility,
                ranking?.channel?.lockscreenVisibility,
            ),
            publicTitle = publicTitle,
            publicBody = publicBody,
            category = notification.category,
            ongoing = ongoing,
            progress = progress,
            verdict = verdict,
            fullText = detail.text,
            picture = detail.picture,
            actions = detail.actions,
        )
    }

    /** The parts of a notification that Filter & Summary look at. */
    private fun factsOf(sbn: StatusBarNotification, ranking: Ranking?): NoticeFacts {
        val notification = sbn.notification
        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = (extras?.getCharSequence(Notification.EXTRA_TEXT) ?: extras?.getCharSequence(Notification.EXTRA_BIG_TEXT))
            ?.toString()?.trim().orEmpty()
        return NoticeFacts(
            packageName = sbn.packageName,
            title = title,
            body = body,
            category = notification.category,
            importance = ranking?.importance ?: NotificationManager.IMPORTANCE_UNSPECIFIED,
            ongoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0,
            foregroundService = notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            postedAt = sbn.postTime,
        )
    }

    private fun rankingFor(key: String): Ranking? = runCatching {
        val ranking = Ranking()
        if (currentRanking?.getRanking(key, ranking) == true) ranking else null
    }.getOrNull()

    /* -------------------------------------------------------------- */
    /* Media                                                          */
    /* -------------------------------------------------------------- */

    private fun component() = ComponentName(this, NotificationRelay::class.java)

    private fun activeSessions(): List<MediaController> = runCatching {
        sessionManager?.getActiveSessions(component()).orEmpty()
    }.getOrDefault(emptyList())

    /** Follow the session that is playing, or else the most recent one with a track. */
    private fun pickSession(sessions: List<MediaController>) {
        val current = controller
        val currentAlive = current != null && sessions.any { it.sessionToken == current.sessionToken }
        val playing = sessions.firstOrNull {
            MediaStates.isPlaying(it.playbackState?.state) && it.metadata != null
        }
        // Nothing playing: stay on the player the user just paused instead of
        // jumping to some other stale session.
        val best = playing ?: if (currentAlive) current else sessions.firstOrNull { it.metadata != null }

        if (best != null && current != null && best.sessionToken == current.sessionToken) return

        detachController()
        controller = best
        best?.registerCallback(sessionCallback, handler)
        MediaActions.controller = best
        publish()
    }

    private fun detachController() {
        controller?.let { runCatching { it.unregisterCallback(sessionCallback) } }
        controller = null
        MediaActions.controller = null
    }

    private fun publish() {
        if (!IslandPrefs.music.value) {
            IslandController.setMedia(null)
            return
        }
        val session = controller
        if (session == null) {
            IslandController.setMedia(null)
            return
        }
        val metadata = session.metadata
        val state = session.playbackState

        // Not every player fills TITLE (some browsers, radio and video apps only
        // set DISPLAY_TITLE), so try both before giving up.
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (metadata == null || title.isNullOrBlank()) {
            IslandController.setMedia(null)
            return
        }
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)

        val art = artworkFor(session.packageName, title, artist, duration, metadata)
        // Spotify, YouTube Music, Apple Music …: their heart / thumbs up / star button.
        val like = state?.customActions.orEmpty()
            .map { it.action to it.name?.toString().orEmpty() }
            .let { MediaLike.pick(it) }
        IslandController.setMedia(
            IslandContent.Music(
                title = title,
                artist = artist,
                artwork = art,
                // The waveform takes the album art's colour, for every player.
                accent = androidx.compose.ui.graphics.Color(artworkAccent),
                playing = MediaStates.isPlaying(state?.state),
                positionMs = (state?.position ?: 0L).coerceAtLeast(0L),
                durationMs = duration,
                // PlaybackState.position is only accurate at lastPositionUpdateTime;
                // the UI extrapolates from here at playbackSpeed.
                positionUpdatedAt = state?.lastPositionUpdateTime ?: 0L,
                speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                packageName = session.packageName,
                likeAction = like?.first,
                liked = like?.second ?: false,
            )
        )
    }

    private var artworkAccent: Int = ArtworkColor.FALLBACK

    private fun artworkFor(
        packageName: String,
        title: String,
        artist: String,
        duration: Long,
        metadata: MediaMetadata,
    ): ImageBitmap? {
        val key = "$packageName|$title|$artist|$duration"
        if (key == artworkKey) return artwork
        val bitmap: Bitmap? = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
        // Players often send the track first and the artwork a moment later;
        // only lock the cache once there is artwork to cache.
        val image = bitmap?.asImageBitmap()
        if (image != null) artworkKey = key
        artwork = image
        artworkAccent = bitmap?.let { ArtworkColor.accent(it) } ?: ArtworkColor.FALLBACK
        return image
    }

    /* -------------------------------------------------------------- */
    /* Helpers                                                        */
    /* -------------------------------------------------------------- */

    private fun isLocked(): Boolean =
        (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true

    private val appIcons = ConcurrentHashMap<String, ImageBitmap>()

    private fun appIcon(target: String, size: Int): ImageBitmap? {
        if (target == "android" || target == "com.android.systemui") return null
        val key = "$target@$size"
        appIcons[key]?.let { return it }
        val bitmap = runCatching {
            packageManager.getApplicationIcon(target).toBitmap(width = size, height = size).asImageBitmap()
        }.getOrNull() ?: return null
        appIcons[key] = bitmap
        return bitmap
    }

    private fun smallIconBitmap(notification: Notification, size: Int): ImageBitmap? = runCatching {
        notification.smallIcon?.loadDrawable(this)
            ?.toBitmap(width = size, height = size)
            ?.asImageBitmap()
    }.getOrNull()

    private fun appLabel(target: String): String = labels.getOrPut(target) {
        runCatching {
            val info = packageManager.getApplicationInfo(target, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrElse {
            target.substringAfterLast('.').replaceFirstChar { ch -> ch.uppercase() }.ifBlank { target }
        }
    }

    companion object {
        /** The small pill after the card, before the notice goes. */
        private const val NOTICE_PILL_MS = 2_000L
        private const val DEFAULT_EDGE = 0xFF0A84FF.toInt()
        private const val REFRESH_DEBOUNCE_MS = 150L

        @Volatile
        var instance: NotificationRelay? = null
            private set

        /**
         * Re-reads the player (screen back on): picks the playing session again
         * and refreshes position and play state, in case a callback was missed
         * while the phone slept.
         */
        fun refreshMedia() {
            val relay = instance ?: return
            relay.handler.post {
                relay.pickSession(relay.activeSessions())
                relay.publish()
            }
        }

        /** Tap intents of the latest island previews, in case the notification is gone by the tap. */
        private val recentIntents = java.util.concurrent.ConcurrentHashMap<String, android.app.PendingIntent>()
        private val recentActions = java.util.concurrent.ConcurrentHashMap<String, List<NoticeAction>>()

        internal fun rememberIntent(key: String, intent: android.app.PendingIntent?) {
            if (intent == null) return
            if (recentIntents.size > 20) recentIntents.clear()
            recentIntents[key] = intent
        }

        internal fun rememberActions(key: String, actions: List<NoticeAction>) {
            if (recentActions.size > 20) recentActions.clear()
            recentActions[key] = actions
        }

        fun actionsFor(key: String?): List<NoticeAction> {
            key ?: return emptyList()
            return NoticeStore.items.value.firstOrNull { it.key == key }?.actions
                ?: recentActions[key].orEmpty()
        }

        /**
         * Opens a notification as tapping it in the shade would: its own intent
         * (the chat, the email), cleared afterwards if the app asked for that.
         */
        fun open(context: Context, key: String): Boolean {
            val relay = instance
            val sbn = relay?.let { r -> runCatching { r.getActiveNotifications(arrayOf(key)) }.getOrNull()?.firstOrNull() }
            val intent = sbn?.notification?.contentIntent ?: recentIntents[key]
            if (!com.liquidglass.suite.dynamicbar.AppLaunch.send(context, intent)) return false
            recentIntents.remove(key)
            val autoCancel = sbn != null && (sbn.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0
            if (autoCancel && relay != null) runCatching { relay.cancelNotification(key) }
            return true
        }

        /** Clears these notifications (a card swiped away on the lock screen). */
        fun dismiss(keys: List<String>) {
            val relay = instance ?: return
            keys.forEach { key -> runCatching { relay.cancelNotification(key) } }
        }

        /** Clears every posted notification, like the system shade's "Clear all". */
        fun clearAll() {
            runCatching { instance?.cancelAllNotifications() }
            NoticeStore.publish(emptyList())
            BadgeStore.publish(emptyMap())
        }
    }
}
