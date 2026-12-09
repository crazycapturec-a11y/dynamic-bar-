package com.liquidglass.suite.dynamicbar

import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Everything the island can show. Each source publishes its own slot and the
 * controller picks the most important one, the way iOS orders live activities.
 */
sealed interface IslandContent {

    data object Idle : IslandContent

    data class Music(
        val title: String,
        val artist: String,
        val artwork: ImageBitmap? = null,
        val playing: Boolean = true,
        /** Position reported by the player at [positionUpdatedAt]. */
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        /** [SystemClock.elapsedRealtime] of the last position report; 0 = unknown. */
        val positionUpdatedAt: Long = 0L,
        val speed: Float = 1f,
        val accent: Color = Color(0xFF6EE7C7),
        val packageName: String? = null,
        /** The player's own Like / Favourite / Save button (a media custom action), if it has one. */
        val likeAction: String? = null,
        /** True when that button says the song is already liked. */
        val liked: Boolean = false,
    ) : IslandContent

    data class Call(
        val name: String,
        val incoming: Boolean,
        /** [SystemClock.elapsedRealtime] when the call went off-hook; 0 while ringing. */
        val startedAt: Long = 0L,
        val canAnswer: Boolean = false,
        /** Contact photo from the phone app's call notification. */
        val photo: ImageBitmap? = null,
        /** Microphone muted: the waveform turns into a red slashed mic. */
        val muted: Boolean = false,
        /** Audio on the loudspeaker. */
        val speaker: Boolean = false,
        /** The call is on hold. */
        val onHold: Boolean = false,
    ) : IslandContent

    data class Charging(
        val percent: Int,
        val fast: Boolean,
        val full: Boolean = false,
        /**
         * When this plug-in started ([SystemClock.elapsedRealtime]). The
         * plug-in alert plays once per session: coming back after a
         * notification or a flaky battery reading does not replay it.
         */
        val since: Long = 0L,
        /** How long the wide plug-in animation stays open. */
        val alertMs: Long = 3_000L,
        /** On a wireless pad (Qi / Samsung Wireless PowerShare). */
        val wireless: Boolean = false,
        /** Plugged in but not charging (battery protection, too warm): "Charging On Hold". */
        val paused: Boolean = false,
        /** Estimated charge power in watts when reported by the device. */
        val watts: Int? = null,
        /** Formatted time-to-full string (e.g. "~18 min left"), if known. */
        val etaText: String? = null,
    ) : IslandContent

    /** Both times are [SystemClock.elapsedRealtime] based, so clock changes cannot break it. */
    data class Timer(
        val endsAt: Long,
        val totalMs: Long,
        /** Time left while paused (the iPhone's orange pause button); -1 while it runs. */
        val pausedLeftMs: Long = -1L,
    ) : IslandContent {
        val paused: Boolean get() = pausedLeftMs >= 0L
    }

    /** Built-in stopwatch running directly in the island (no external Clock app needed). */
    data class Stopwatch(
        val startedAt: Long,
        val accumulatedMs: Long = 0L,
        val running: Boolean = true,
        val laps: List<Long> = emptyList(),
    ) : IslandContent {
        fun elapsedAt(now: Long): Long =
            accumulatedMs + if (running) (now - startedAt).coerceAtLeast(0L) else 0L
    }

    data class Notice(
        val app: String,
        val title: String,
        val body: String,
        val icon: ImageBitmap? = null,
        val packageName: String? = null,
        /** StatusBarNotification key, so removing one notification only clears its own preview. */
        val key: String? = null,
        /** How many notifications from this app are queued (1 = just this one). */
        val count: Int = 1,
        /** Up to three messages when the card groups one app (empty = a single message). */
        val lines: List<String> = emptyList(),
        /** Notices from other apps waiting behind this card. */
        val behind: Int = 0,
    ) : IslandContent

    /**
     * A live activity another app keeps in the shade as an ongoing
     * notification: turn-by-turn navigation, a ride or delivery on its way,
     * the Clock app's timer or stopwatch, or any Android 16 Live Update.
     */
    data class Live(
        /** StatusBarNotification key. */
        val key: String,
        val kind: LiveKind,
        val app: String,
        val packageName: String,
        val icon: ImageBitmap? = null,
        /** The notification's large icon: the turn arrow, the driver, the restaurant. */
        val art: ImageBitmap? = null,
        val title: String,
        val detail: String,
        /** Short text for the compact island: "250 m", "6 min", "04:59". */
        val short: String,
        /** 0..1, or null when the app reports no progress. */
        val progress: Float? = null,
        /** Wall-clock base of a running chronometer (end time when [countDown]); 0 = none. */
        val chronoBase: Long = 0L,
        val countDown: Boolean = false,
        val accent: Color = Color(0xFF30D158),
        /** The notification's own buttons (Pause, Cancel, Exit, Stop, Call driver …), at most two. */
        val buttons: List<String> = emptyList(),
        /** A Clock timer / stopwatch that is paused (its button says Resume / Start). */
        val paused: Boolean = false,
    ) : IslandContent

    /** A short status pill: ringer mode, torch, VPN, headphones, low battery, timer done. */
    data class Status(
        val kind: StatusKind,
        val title: String,
        val detail: String,
        val accent: Color,
        val action: StatusAction? = null,
        /** Album art for the “Play” suggestion when headphones connect. */
        val artwork: ImageBitmap? = null,
        /** 0..1 level for Volume / Brightness HUD bars. */
        val level: Float? = null,
    ) : IslandContent
}

/**
 * Lower priority number wins when two status pills are live at the same time.
 *
 * [lingering] pills stay up for as long as their condition lasts (torch on,
 * battery low). They rank below notifications and the timer so they cannot hide
 * everything else for minutes; short pills rank above notifications.
 */
enum class StatusKind(val priority: Int, val lingering: Boolean) {
    TimerDone(0, lingering = false),
    LowBattery(1, lingering = true),
    Torch(2, lingering = true),
    Ringer(3, lingering = false),
    Volume(3, lingering = false),
    Brightness(3, lingering = false),
    Headset(4, lingering = false),
    Vpn(5, lingering = false),
    /** A security code (OTP) from a message, with Copy. */
    Code(0, lingering = false),
    /** Do Not Disturb / Focus switched on or off. */
    Focus(3, lingering = false),
    /** The charger was just pulled out. */
    Unplugged(3, lingering = false),
    /** A watch, keyboard or other Bluetooth accessory connected (buds use [Headset]). */
    Bluetooth(4, lingering = false),
    /** Mobile hotspot switched on or off. */
    Hotspot(5, lingering = false),
    /** Google / Samsung Wallet: a tap-to-pay went through (the Apple Pay tick). */
    Payment(0, lingering = false),
    /** Find Hub / Find My Device: the phone is ringing, a tracker was found. */
    FindMy(1, lingering = false),
}

/** What a [IslandContent.Live] activity is; lower [priority] wins. */
enum class LiveKind(val priority: Int, val label: String) {
    Navigation(0, "Navigation"),
    Ride(1, "Ride"),
    Delivery(2, "Delivery"),
    Timer(3, "Timer"),
    Stopwatch(4, "Stopwatch"),
    Update(5, "Live"),
    /** Quick Share / Nearby / Bluetooth file sending or receiving (the AirDrop ring). */
    Transfer(1, "Sharing"),
    /** Screen recorder or voice recorder running. */
    Recording(1, "Recording"),
    /** A flight on its way (airline and flight-tracker apps). */
    Flight(2, "Flight"),
}

/** The optional button on an expanded status pill. */
enum class StatusAction { TurnOffTorch, Dismiss, PlayMusic, CopyCode }

/**
 * The island's priority order, kept free of Android types so it can be unit
 * tested:
 *
 * call → short pill → notification → navigation → playing music → charging →
 * other live activity (ride, delivery, Clock timer) → timer → lingering pill
 * (torch, low battery) → paused music → idle.
 *
 * Short pills and notifications only last a few seconds, so like iOS they take
 * the island over playing music, which waits in the split-off bubble (see
 * [pickSecondary]) and comes back when they are done. Charging stays up for as
 * long as the cable is in, so it sits behind playing music.
 */
internal fun pickContent(
    media: IslandContent.Music?,
    call: IslandContent.Call?,
    charging: IslandContent.Charging?,
    timer: IslandContent.Timer?,
    notice: IslandContent.Notice?,
    statuses: Collection<IslandContent.Status>,
    live: IslandContent.Live? = null,
    stopwatch: IslandContent.Stopwatch? = null,
): IslandContent {
    val short = statuses.filterNot { it.kind.lingering }.minByOrNull { it.kind.priority }
    val lingering = statuses.filter { it.kind.lingering }.minByOrNull { it.kind.priority }
    return when {
        call != null -> call
        short != null -> short
        notice != null -> notice
        live != null && live.kind == LiveKind.Navigation -> live
        media != null && media.playing -> media
        charging != null -> charging
        live != null -> live
        timer != null -> timer
        stopwatch != null -> stopwatch
        lingering != null -> lingering
        media != null -> media
        else -> IslandContent.Idle
    }
}

/**
 * The activity shown in the small detached bubble right of the island, the way
 * iOS splits two live activities: only long-running ones (call, playing music,
 * navigation / ride / delivery / Clock timer, timer, torch), and never the
 * same kind as the island itself.
 */
internal fun pickSecondary(
    primary: IslandContent,
    media: IslandContent.Music?,
    call: IslandContent.Call?,
    timer: IslandContent.Timer?,
    statuses: Collection<IslandContent.Status>,
    live: IslandContent.Live? = null,
    stopwatch: IslandContent.Stopwatch? = null,
): IslandContent? = pickExtras(primary, media, call, timer, statuses, live, stopwatch = stopwatch).firstOrNull()

/**
 * iOS 27 shows up to three live activities at once: the island plus a bubble
 * either side. The first extra goes right of the island, the second left.
 */
internal fun pickExtras(
    primary: IslandContent,
    media: IslandContent.Music?,
    call: IslandContent.Call?,
    timer: IslandContent.Timer?,
    statuses: Collection<IslandContent.Status>,
    live: IslandContent.Live? = null,
    max: Int = 2,
    /** Every other running live activity (a ride and a timer and a share at once). */
    moreLives: Collection<IslandContent.Live> = emptyList(),
    stopwatch: IslandContent.Stopwatch? = null,
): List<IslandContent> {
    val torch = statuses.firstOrNull { it.kind == StatusKind.Torch }
    val others = moreLives.filter { it.key != live?.key }.sortedBy { it.kind.priority }
    val candidates = listOfNotNull(call, live, media?.takeIf { it.playing }, timer, stopwatch, torch) + others
    val picked = mutableListOf<IslandContent>()
    for (candidate in candidates) {
        if (picked.size >= max) break
        if (sameActivity(candidate, primary) || picked.any { sameActivity(it, candidate) }) continue
        picked += candidate
    }
    return picked
}

/** Navigation first, then ride, delivery, Clock timer, stopwatch, other Live Updates. */
internal fun pickLive(lives: Collection<IslandContent.Live>): IslandContent.Live? =
    lives.minByOrNull { it.kind.priority }

/** Same live activity for split purposes: same type, and for status pills the same kind. */
internal fun sameActivity(a: IslandContent, b: IslandContent): Boolean = when {
    a is IslandContent.Status && b is IslandContent.Status -> a.kind == b.kind
    a is IslandContent.Live && b is IslandContent.Live -> a.key == b.key
    else -> a::class == b::class
}

/** Stable id of an activity, so a swipe or a tap on a bubble can bring it into the island. */
internal fun activityId(content: IslandContent): String = when (content) {
    IslandContent.Idle -> "idle"
    is IslandContent.Music -> "music"
    is IslandContent.Call -> "call"
    is IslandContent.Charging -> "charging"
    is IslandContent.Timer -> "timer"
    is IslandContent.Stopwatch -> "stopwatch"
    is IslandContent.Notice -> "notice"
    is IslandContent.Status -> "status:" + content.kind.name
    is IslandContent.Live -> "live:" + content.key
}

/** Pure stopwatch state transitions and formatting, kept free of Android types for tests. */
internal object StopwatchMath {
    fun start(now: Long): IslandContent.Stopwatch =
        IslandContent.Stopwatch(startedAt = now, accumulatedMs = 0L, running = true, laps = emptyList())

    fun toggle(current: IslandContent.Stopwatch, now: Long): IslandContent.Stopwatch =
        if (current.running) {
            current.copy(accumulatedMs = current.elapsedAt(now), running = false)
        } else {
            current.copy(startedAt = now, running = true)
        }

    fun lap(current: IslandContent.Stopwatch, now: Long): IslandContent.Stopwatch {
        val elapsed = current.elapsedAt(now)
        return current.copy(laps = (listOf(elapsed) + current.laps).take(20))
    }

    fun formatCompact(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatExpanded(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSec = clamped / 1000L
        val tenths = (clamped % 1000L) / 100L
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0) {
            String.format(java.util.Locale.US, "%d:%02d:%02d.%d", hours, mins, secs, tenths)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d.%d", mins, secs, tenths)
        }
    }
}

/**
 * Whether the user may push [primary] out to a bubble. A notification, a
 * short pill or a ringing call always keeps the island until it is done.
 */
internal fun canSwapOut(primary: IslandContent): Boolean = when (primary) {
    IslandContent.Idle, is IslandContent.Notice -> false
    is IslandContent.Status -> primary.kind.lingering
    is IslandContent.Call -> !primary.incoming
    else -> true
}

/** What the island and its two bubbles show after the user's choice. */
internal data class Arranged(
    val primary: IslandContent,
    val extras: List<IslandContent>,
    /** False when the chosen activity has gone, so the choice can be forgotten. */
    val focusFound: Boolean,
)

/**
 * iPhone: swipe the island (or tap a bubble) and that activity takes the
 * island; the one that was there moves out to a bubble. [focus] is the
 * [activityId] the user picked, null for the normal order.
 */
internal fun arrange(primary: IslandContent, extras: List<IslandContent>, focus: String?): Arranged {
    if (focus == null) return Arranged(primary, extras, focusFound = false)
    if (activityId(primary) == focus) return Arranged(primary, extras, focusFound = true)
    val index = extras.indexOfFirst { activityId(it) == focus }
    if (index < 0) return Arranged(primary, extras, focusFound = false)
    if (!canSwapOut(primary)) return Arranged(primary, extras, focusFound = true)
    val chosen = extras[index]
    val rest = extras.filterIndexed { i, _ -> i != index } + primary
    return Arranged(chosen, rest.take(2), focusFound = true)
}

object IslandController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val media = MutableStateFlow<IslandContent.Music?>(null)
    private val call = MutableStateFlow<IslandContent.Call?>(null)
    private val charging = MutableStateFlow<IslandContent.Charging?>(null)
    private val timer = MutableStateFlow<IslandContent.Timer?>(null)
    private val stopwatch = MutableStateFlow<IslandContent.Stopwatch?>(null)
    private val notice = MutableStateFlow<IslandContent.Notice?>(null)
    private val notices = NoticeStack()
    private val statuses = MutableStateFlow<Map<StatusKind, IslandContent.Status>>(emptyMap())
    private val lives = MutableStateFlow<Map<String, IslandContent.Live>>(emptyMap())

    /** The live activity that matters most right now (see [pickLive]). */
    private val live = lives.map { pickLive(it.values) }

    private var timerJob: Job? = null

    /** True while an inline reply box inside ExpandedNotice needs the soft keyboard. */
    private val _wantsFocus = MutableStateFlow(false)
    val wantsFocus: StateFlow<Boolean> = _wantsFocus.asStateFlow()

    /** True while ExpandedNotice is open/replying so the auto-dismiss timer pauses. */
    private val _noticeHold = MutableStateFlow(false)
    val noticeHold: StateFlow<Boolean> = _noticeHold.asStateFlow()

    /** Bumped when the island should fold back to its resting pill (e.g. a tap outside it). */
    private val _collapseRequests = MutableStateFlow(0)
    val collapseRequests: StateFlow<Int> = _collapseRequests.asStateFlow()

    private val alerts = combine(notice, statuses, live) { n, s, l -> Triple(n, s.values, l) }
    private val clocks = combine(timer, stopwatch) { t, sw -> t to sw }

    /** The island's own choice, before the user's swipe / bubble tap (see [arrange]). */
    private val baseContent: StateFlow<IslandContent> =
        combine(media, call, charging, clocks, alerts) { m, c, ch, (t, sw), (n, s, l) ->
            pickContent(m, c, ch, t, n, s, l, stopwatch = sw)
        }.stateIn(scope, SharingStarted.Eagerly, IslandContent.Idle)

    private val longRunning = combine(clocks, statuses, live) { (t, sw), s, l -> Triple(t to sw, s.values, l) }

    private val baseExtras: StateFlow<List<IslandContent>> =
        combine(baseContent, media, call, longRunning, lives) { primary, m, c, (clk, s, l), all ->
            pickExtras(primary, m, c, clk.first, s, l, moreLives = all.values, stopwatch = clk.second)
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The activity the user swiped to or tapped (its [activityId]), null = the normal order. */
    private val focus = MutableStateFlow<String?>(null)

    private val arranged: StateFlow<Arranged> =
        combine(baseContent, baseExtras, focus) { p, e, f -> arrange(p, e, f) }
            .stateIn(scope, SharingStarted.Eagerly, Arranged(IslandContent.Idle, emptyList(), false))

    val content: StateFlow<IslandContent> =
        arranged.map { it.primary }.stateIn(scope, SharingStarted.Eagerly, IslandContent.Idle)

    private val extras: StateFlow<List<IslandContent>> =
        arranged.map { it.extras }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        // The chosen activity ended: back to the normal order.
        scope.launch {
            arranged.collect { if (focus.value != null && !it.focusFound) focus.value = null }
        }
    }

    /**
     * Swipe on the island: the next activity (the right bubble) or the
     * previous one (the left bubble, or the right one when there is only one).
     */
    fun cycle(forward: Boolean) {
        val now = arranged.value
        if (now.extras.isEmpty() || !canSwapOut(now.primary)) return
        val target = if (forward) now.extras.first() else now.extras.last()
        focus.value = activityId(target)
    }

    /** Tap on a bubble: 0 = the right one, 1 = the left one. */
    fun focusExtra(index: Int) {
        val now = arranged.value
        val target = now.extras.getOrNull(index) ?: return
        if (!canSwapOut(now.primary)) return
        focus.value = activityId(target)
    }

    /** Second live activity for the bubble right of the island, or null (see [pickExtras]). */
    val secondary: StateFlow<IslandContent?> =
        extras.map { it.getOrNull(0) }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Third live activity (iOS 27) for the bubble left of the island, or null. */
    val tertiary: StateFlow<IslandContent?> =
        extras.map { it.getOrNull(1) }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Every live activity from other apps, by notification key. */
    val liveActivities: StateFlow<Map<String, IslandContent.Live>> = lives.asStateFlow()

    fun setLive(value: IslandContent.Live) {
        lives.update { it + (value.key to value) }
    }

    fun clearLive(key: String) {
        if (lives.value.containsKey(key)) lives.update { it - key }
    }

    fun clearAllLive() {
        lives.value = emptyMap()
    }

    private val _lockBadge = MutableStateFlow(LockBadge.None)

    /** Lock icon beside the camera while the phone is locked (see [LockBadge]). */
    val lockBadge: StateFlow<LockBadge> = _lockBadge.asStateFlow()

    private var badgeJob: Job? = null

    /** [force] = the screen went off; otherwise a running unlock animation wins. */
    fun showLocked(force: Boolean = false) {
        if (unlocking && !force) return
        badgeJob?.cancel()
        _lockBadge.value = LockBadge.Locked
    }

    fun clearLock() {
        // Screen-on can arrive after the unlock broadcast: let the unlock finish.
        if (unlocking) return
        badgeJob?.cancel()
        _lockBadge.value = LockBadge.None
    }

    @Volatile
    private var unlocking = false
    private var unlockRun = 0

    /**
     * Swiped up on a locked lock screen: the island shows the Face ID scan while
     * Android asks for the fingerprint / face / PIN. Falls back to the lock if
     * nothing happens.
     */
    fun showScanning() {
        badgeJob?.cancel()
        _lockBadge.value = LockBadge.Scanning
        badgeJob = scope.launch {
            delay(SCANNING_MAX_MS)
            if (_lockBadge.value == LockBadge.Scanning) _lockBadge.value = LockBadge.Locked
        }
    }

    /**
     * The phone was just unlocked (fingerprint, face or PIN on Samsung's own
     * lock screen, or ours): the island plays the Face ID unlock — scan, ring,
     * tick — then goes back to the plain pill. Runs whatever the badge was
     * before: a quick fingerprint unlock turns the screen on already unlocked,
     * so the lock state never got set and the animation used to be skipped.
     */
    fun showUnlocked() {
        badgeJob?.cancel()
        if (!IslandPrefs.unlockAnimation.value) {
            _lockBadge.value = LockBadge.None
            return
        }
        unlocking = true
        val run = ++unlockRun
        val job = scope.launch {
            try {
                // Let Samsung's keyguard finish fading out first, or the start of
                // the animation plays underneath it.
                delay(UNLOCK_DELAY_MS)
                _lockBadge.value = LockBadge.Unlocked
                delay(UNLOCKED_BADGE_MS)
                _lockBadge.value = LockBadge.None
            } finally {
                if (run == unlockRun) unlocking = false
            }
        }
        badgeJob = job
    }

    private val _auth = MutableStateFlow<AuthState?>(null)

    /** The Face ID square while an app asks for fingerprint / face (see [AuthWatcher]). */
    val auth: StateFlow<AuthState?> = _auth.asStateFlow()

    fun setAuth(value: AuthState?) {
        _auth.value = value
    }

    private val _aiActive = MutableStateFlow(false)

    /** An assistant or AI chat app is on screen: the island glows like Siri. */
    val aiActive: StateFlow<Boolean> = _aiActive.asStateFlow()

    fun setAiActive(value: Boolean) {
        _aiActive.value = value
    }

    /** The current player, whatever the island is showing (Control Centre, lock screen). */
    val nowPlaying: StateFlow<IslandContent.Music?> = media.asStateFlow()

    fun setMedia(value: IslandContent.Music?) {
        media.value = value
        if (value != null) _lastPlayed.value = value
    }

    private val _lastPlayed = MutableStateFlow<IslandContent.Music?>(null)

    /** The last song any player showed, kept after the player closes (Play suggestion). */
    val lastPlayed: StateFlow<IslandContent.Music?> = _lastPlayed.asStateFlow()

    private val _captureHidden = MutableStateFlow(false)

    /** True for the moment the helper screenshots the bare wallpaper. */
    val captureHidden: StateFlow<Boolean> = _captureHidden.asStateFlow()

    fun setCaptureHidden(value: Boolean) {
        _captureHidden.value = value
    }

    /**
     * Recent times the island appeared or disappeared, so the helper report can
     * show a blinking island instead of "it flickers" (a rate is fixable, a
     * feeling is not). Only changed states are kept.
     */
    private val visibilityChanges = java.util.ArrayDeque<Pair<Long, Boolean>>()

    fun recordVisibility(hidden: Boolean) {
        synchronized(visibilityChanges) {
            val now = SystemClock.elapsedRealtime()
            if (visibilityChanges.peekLast()?.second == hidden) return
            visibilityChanges.addLast(now to hidden)
            while (visibilityChanges.isNotEmpty() &&
                now - (visibilityChanges.peekFirst()?.first ?: now) > 60_000L
            ) {
                visibilityChanges.removeFirst()
            }
        }
    }

    /** How many times the island appeared or disappeared in the last minute. */
    fun blinksLastMinute(): Int = synchronized(visibilityChanges) {
        val now = SystemClock.elapsedRealtime()
        visibilityChanges.count { now - it.first <= 60_000L }
    }

    fun setCall(value: IslandContent.Call?) {
        call.value = value
    }

    /** The call the island knows about, whatever it is showing. */
    fun nowCall(): IslandContent.Call? = call.value

    /** The current call as a flow (the green call bar follows it). */
    val callNow: StateFlow<IslandContent.Call?> get() = call

    fun showCharging(
        percent: Int,
        fast: Boolean,
        full: Boolean = false,
        alertMs: Long = WIDE_ALERT_MS,
        wireless: Boolean = false,
        paused: Boolean = false,
        watts: Int? = null,
        etaText: String? = null,
    ) {
        // Same plug-in session keeps its start time, so its alert does not replay.
        val since = charging.value?.since ?: SystemClock.elapsedRealtime()
        charging.value = IslandContent.Charging(percent, fast, full, since, alertMs, wireless, paused, watts, etaText)
    }

    fun clearCharging() {
        charging.value = null
    }

    /** Alert length of the charging card on screen, null when there is none. */
    fun chargingAlertMs(): Long? = charging.value?.alertMs

    /** A notification popped up: it takes the card, and the ones before it wait behind. */
    fun showNotice(value: IslandContent.Notice) {
        notice.value = notices.push(value)
    }

    /** The card is done (its time ran out, or the user is finished with all of them). */
    fun clearNotice() {
        notices.clear()
        notice.value = null
        _noticeHold.value = false
        _wantsFocus.value = false
    }

    fun setFocus(focus: Boolean) {
        _wantsFocus.value = focus
    }

    fun setNoticeHold(hold: Boolean) {
        _noticeHold.value = hold
    }

    /** Swipe up on the card: it goes, and the next notice (if any) takes its place. */
    fun dismissNotice() {
        notice.value = notices.dismissTop()
    }

    /** That notification was dismissed elsewhere: drop just that one, keep the rest. */
    fun removeNotice(key: String) {
        notice.value = notices.dismiss(key)
    }

    fun showStatus(status: IslandContent.Status) {
        statuses.update { it + (status.kind to status) }
    }

    fun clearStatus(kind: StatusKind) {
        if (statuses.value.containsKey(kind)) statuses.update { it - kind }
    }

    private val _cameraInUse = MutableStateFlow(false)
    private val _micInUse = MutableStateFlow(false)

    /** iOS privacy indicators: green dot = camera, orange dot = microphone. */
    val cameraInUse: StateFlow<Boolean> = _cameraInUse.asStateFlow()
    val micInUse: StateFlow<Boolean> = _micInUse.asStateFlow()

    fun setCameraInUse(value: Boolean) {
        _cameraInUse.value = value
    }

    fun setMicInUse(value: Boolean) {
        _micInUse.value = value
    }

    fun requestCollapse() {
        _collapseRequests.update { it + 1 }
    }

    /**
     * Starts a countdown. Expiry is handled here rather than in the UI, so the
     * timer finishes even while music or a call is covering it. [onFinished]
     * runs on the main thread (sound / vibration).
     */
    fun startTimer(minutes: Int, onFinished: () -> Unit = {}) {
        val total = minutes * 60_000L
        clearStatus(StatusKind.TimerDone)
        timerFinished = onFinished
        runTimer(total, total)
    }

    private var timerFinished: () -> Unit = {}

    /** Counts down [left] of a [total]-long timer, then shows "Timer done". */
    private fun runTimer(left: Long, total: Long) {
        timerJob?.cancel()
        val onFinished = timerFinished
        val minutes = (total / 60_000L).coerceAtLeast(1L)
        timer.value = IslandContent.Timer(SystemClock.elapsedRealtime() + left, total)
        timerJob = scope.launch {
            delay(left)
            timer.value = null
            showStatus(
                IslandContent.Status(
                    kind = StatusKind.TimerDone,
                    title = "Timer done",
                    detail = "Your $minutes-minute timer has finished",
                    accent = Color(0xFFFF9F0A),
                    action = StatusAction.Dismiss,
                )
            )
            launch(Dispatchers.Main) { runCatching(onFinished) }
            delay(TIMER_DONE_SHOW_MS)
            clearStatus(StatusKind.TimerDone)
        }
    }

    /** The orange button: pauses the countdown, or carries on from where it stopped. */
    fun toggleTimerPause() {
        val current = timer.value ?: return
        if (current.paused) {
            runTimer(current.pausedLeftMs.coerceAtLeast(1_000L), current.totalMs)
        } else {
            timerJob?.cancel()
            timerJob = null
            val left = IslandMath.remaining(current.endsAt, SystemClock.elapsedRealtime())
            timer.value = current.copy(pausedLeftMs = left)
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        timer.value = null
    }

    fun startStopwatch() {
        stopwatch.value = StopwatchMath.start(SystemClock.elapsedRealtime())
    }

    fun toggleStopwatch() {
        val current = stopwatch.value ?: return
        stopwatch.value = StopwatchMath.toggle(current, SystemClock.elapsedRealtime())
    }

    fun lapStopwatch() {
        val current = stopwatch.value ?: return
        if (!current.running) return
        stopwatch.value = StopwatchMath.lap(current, SystemClock.elapsedRealtime())
    }

    fun resetStopwatch() {
        stopwatch.value = null
    }

    private const val TIMER_DONE_SHOW_MS = 60_000L
}

/**
 * What the resting island shows next to the camera on the lock screen, like
 * the face / lock icon phones draw around the camera while locked.
 */
enum class LockBadge { None, Locked, Scanning, Unlocked }

private const val UNLOCKED_BADGE_MS = 1_900L
private const val UNLOCK_DELAY_MS = 220L
private const val SCANNING_MAX_MS = 8_000L
