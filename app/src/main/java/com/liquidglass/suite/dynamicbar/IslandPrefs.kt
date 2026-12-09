package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.content.SharedPreferences
import com.liquidglass.suite.prefs.BooleanPref
import com.liquidglass.suite.prefs.IntPref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Width multiplier of the island and the user's fine-tuning of where it sits,
 * in dp: [offsetY] down (negative = up), [offsetX] right (negative = left).
 */
data class IslandGeometry(val widthScale: Float = 1f, val offsetY: Int = 0, val offsetX: Int = 0) {
    companion object {
        const val MAX_SHIFT_Y = 60
        const val MAX_SHIFT_X = 80
    }
}

/**
 * Small persisted settings store shared by the settings screen and the overlay
 * service. Everything is a StateFlow so changes apply without a restart.
 */
object IslandPrefs {

    private const val FILE = "island_prefs"

    private var prefs: SharedPreferences? = null

    private val _geometry = MutableStateFlow(IslandGeometry())
    val geometry: StateFlow<IslandGeometry> = _geometry.asStateFlow()

    /** Whether the user switched the island on; used to bring it back after a reboot or update. */
    private val enabledPref = BooleanPref("enabled", false)
    private val musicPref = BooleanPref("music", true)
    private val callsPref = BooleanPref("calls", true)
    private val noticesPref = BooleanPref("notices", true)
    private val chargingPref = BooleanPref("charging", true)
    private val batteryAlertsPref = BooleanPref("battery_alerts", true)
    private val pillsPref = BooleanPref("pills", true)
    private val ringerPillPref = BooleanPref("ringer_pill", true)
    private val torchPillPref = BooleanPref("torch_pill", true)
    private val vpnPillPref = BooleanPref("vpn_pill", true)
    private val headsetPillPref = BooleanPref("headset_pill", true)
    private val hudPillPref = BooleanPref("hud_pill", true)
    private val idleDrawerPref = BooleanPref("idle_drawer", true)
    private val hideInCameraPref = BooleanPref("hide_in_camera", true)
    private val autoAnchorPref = BooleanPref("auto_anchor", true)
    private val aiGlowPref = BooleanPref("ai_glow", true)
    private val hideInShotsPref = BooleanPref("hide_in_screenshots", true)
    private val playSuggestionPref = BooleanPref("play_suggestion", true)
    private val beatRingPref = BooleanPref("beat_ring", true)
    private val unlockAnimationPref = BooleanPref("unlock_animation", true)
    private val appAuthPref = BooleanPref("auth_island", true)
    private val liveActivitiesPref = BooleanPref("live_activities", true)
    private val hideWhenIdlePref = BooleanPref("hide_when_idle", true)
    private val motionBlurPref = BooleanPref("motion_blur", true)
    private val noticeOutlinePref = IntPref("notice_outline", NoticeOutline.GLASS)
    private val motionStylePref = IntPref("motion_style", MotionStyle.IOS)
    private val motionSpeedPref = IntPref("motion_speed", MotionSpeed.NORMAL)
    private val chargeHoldPref = IntPref("charge_hold", ChargeHold.TWO)
    private val noticeTimePref = IntPref("notice_time", NoticeTime.FIVE)
    /** iPhone green call bar while you are away from the call screen (see CallBarStyle). */
    private val callBarPref = IntPref("call_bar", CallBarStyle.PILL)
    /** Look of the Lidox app itself: 0 Neon, 1 Aurora, 2 HUD (see ui.AppStyle). */
    private val appStylePref = IntPref("app_style", 0)
    private val unlockStylePref = IntPref("unlock_style", UnlockStyle.SQUARE)
    private val autoSizePref = BooleanPref("auto_size", true)
    private val openSizePref = IntPref("open_size", OpenSize.IPHONE)
    // v1.54: black with a soft glow in the App style colour is the new default (new key).
    private val islandLookPref = IntPref("island_look_v2", IslandLook.GLOW)
    private val glassTintPref = IntPref("island_glass_tint", 60)
    // v1.40: the island opens Control Centre by default (a new key, so everyone gets it).
    private val pullActionPref = IntPref("island_pull_v2", PullAction.CONTROL_CENTRE)
    private val slideFromLeftPref = BooleanPref("slide_from_left", true)

    private val all = listOf(
        enabledPref, musicPref, callsPref, noticesPref, chargingPref, batteryAlertsPref,
        pillsPref, ringerPillPref, torchPillPref, vpnPillPref, headsetPillPref, hudPillPref,
        idleDrawerPref, hideInCameraPref, autoAnchorPref,
        aiGlowPref, hideInShotsPref, playSuggestionPref, beatRingPref, unlockAnimationPref, appAuthPref, liveActivitiesPref,
        hideWhenIdlePref, motionBlurPref, autoSizePref, slideFromLeftPref,
    )
    private val ints = listOf(
        noticeOutlinePref, motionStylePref, motionSpeedPref, chargeHoldPref, noticeTimePref, appStylePref, unlockStylePref, openSizePref,
        islandLookPref, glassTintPref, pullActionPref, callBarPref,
    )

    private val _hiddenApps = MutableStateFlow<Set<String>>(emptySet())
    /** Apps in which the visual island hides itself while they are in front. */
    val hiddenApps: StateFlow<Set<String>> = _hiddenApps.asStateFlow()

    val enabled: StateFlow<Boolean> = enabledPref.state
    val music: StateFlow<Boolean> = musicPref.state
    val calls: StateFlow<Boolean> = callsPref.state
    val notices: StateFlow<Boolean> = noticesPref.state
    val charging: StateFlow<Boolean> = chargingPref.state
    val batteryAlerts: StateFlow<Boolean> = batteryAlertsPref.state
    val pills: StateFlow<Boolean> = pillsPref.state
    val ringerPill: StateFlow<Boolean> = ringerPillPref.state
    val torchPill: StateFlow<Boolean> = torchPillPref.state
    val vpnPill: StateFlow<Boolean> = vpnPillPref.state
    val headsetPill: StateFlow<Boolean> = headsetPillPref.state
    /** Volume & brightness HUD bar inside the island when adjusted. */
    val hudPill: StateFlow<Boolean> = hudPillPref.state
    /** Tapping the resting island opens a compact quick-actions drawer. */
    val idleDrawer: StateFlow<Boolean> = idleDrawerPref.state
    /** Hide the visual island while a camera viewfinder is open. */
    val hideInCamera: StateFlow<Boolean> = hideInCameraPref.state
    val autoAnchor: StateFlow<Boolean> = autoAnchorPref.state
    /** Siri-style rainbow glow while an assistant or AI app is on screen. */
    val aiGlow: StateFlow<Boolean> = aiGlowPref.state
    /** Keep the island out of every screenshot and screen recording (FLAG_SECURE). */
    val hideInScreenshots: StateFlow<Boolean> = hideInShotsPref.state
    /** Headphones / buds / speaker connect: the island offers the last song with a Play button. */
    val playSuggestion: StateFlow<Boolean> = playSuggestionPref.state
    /** A rainbow ring runs around the island to the beat while music plays. */
    val beatRing: StateFlow<Boolean> = beatRingPref.state
    /** Face ID animation in the island every time the phone is unlocked. */
    val unlockAnimation: StateFlow<Boolean> = unlockAnimationPref.state
    /** Face ID square in the island when an app asks for fingerprint / face. */
    val appAuth: StateFlow<Boolean> = appAuthPref.state
    /** Unlock animation: the iPhone Face ID square, or the small ring round the camera. */
    val unlockStyle: StateFlow<Int> = unlockStylePref.state
    /** Navigation, rides, deliveries and Clock timers from other apps as live activities. */
    val liveActivities: StateFlow<Boolean> = liveActivitiesPref.state
    /** The island only shows while something is running; at rest it hides in the camera. */
    val hideWhenIdle: StateFlow<Boolean> = hideWhenIdlePref.state
    /** iOS motion blur on things that move in and out (island, cards, banners, home screen). */
    val motionBlur: StateFlow<Boolean> = motionBlurPref.state
    /** Edge of a notification in the island: [NoticeOutline.GLOW] or [NoticeOutline.GLASS]. */
    val noticeOutline: StateFlow<Int> = noticeOutlinePref.state
    /** How springy the island moves: [MotionStyle]. */
    val motionStyle: StateFlow<Int> = motionStylePref.state
    /** How fast the island moves: [MotionSpeed]. */
    val motionSpeed: StateFlow<Int> = motionSpeedPref.state
    /** How long the charging animation stays after plugging in ([ChargeHold]). */
    val chargeHold: StateFlow<Int> = chargeHoldPref.state

    /** How long a new notification (and a system pill) stays ([NoticeTime]). */
    val noticeTime: StateFlow<Int> = noticeTimePref.state
    val callBar: StateFlow<Int> = callBarPref.state
    fun setCallBar(value: Int) = callBarPref.set(prefs, value.coerceIn(0, 2))

    /** The Lidox app's own look (Neon, Aurora, HUD). */
    val appStyle: StateFlow<Int> = appStylePref.state

    /** [noticeTime] in ms, or null for "Until I tap". */
    fun noticeHoldMs(): Long? = NoticeTime.millis(noticeTime.value)

    /** How long a system pill stays: at least [minMs], and past the island's alert for it. */
    fun systemHoldMs(minMs: Long): Long = maxOf(minMs, NoticeTime.systemMillis(noticeTime.value) + 600L)

    /** Island size from the real screen width (true) or the Width slider (false). */
    val autoSize: StateFlow<Boolean> = autoSizePref.state
    /** How wide the open island (cards) is: [OpenSize]. */
    val openSize: StateFlow<Int> = openSizePref.state

    /** How the open island looks: [IslandLook.GLASS] (see-through), [IslandLook.BLACK] or [IslandLook.GLOW]. */
    val islandLook: StateFlow<Int> = islandLookPref.state
    /** Glass tint, 0 (clear) to 100 (tinted), like the iOS 27 Liquid Glass slider. */
    val glassTint: StateFlow<Int> = glassTintPref.state
    /** What pulling the island down opens: [PullAction]. */
    val pullAction: StateFlow<Int> = pullActionPref.state
    /** iOS 27: banners and Notification Centre slide in from the left side. */
    val slideFromLeft: StateFlow<Boolean> = slideFromLeftPref.state

    /** The width multiplier the island really uses on a screen [screenWidthDp] wide. */
    fun widthScaleFor(geometry: IslandGeometry, auto: Boolean, screenWidthDp: Int): Float =
        if (auto) IslandSizing.autoScale(screenWidthDp) else geometry.widthScale

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        // v1.14 moved the offsets to dp under new keys; the old pixel value is dropped.
        _geometry.value = IslandGeometry(
            widthScale = p.getFloat("width_scale", 1f),
            offsetY = p.getInt("offset_y_dp", 0),
            offsetX = p.getInt("offset_x_dp", 0),
        )
        all.forEach { it.load(p) }
        ints.forEach { it.load(p) }
        _hiddenApps.value = p.getStringSet("hidden_apps", emptySet()).orEmpty().toSet()
    }

    fun setGeometry(geometry: IslandGeometry) {
        _geometry.value = geometry
        prefs?.edit()
            ?.putFloat("width_scale", geometry.widthScale)
            ?.putInt("offset_y_dp", geometry.offsetY)
            ?.putInt("offset_x_dp", geometry.offsetX)
            ?.apply()
    }

    fun setEnabled(value: Boolean) = enabledPref.set(prefs, value)
    fun setMusic(value: Boolean) = musicPref.set(prefs, value)
    fun setCalls(value: Boolean) = callsPref.set(prefs, value)
    fun setNotices(value: Boolean) = noticesPref.set(prefs, value)
    fun setCharging(value: Boolean) = chargingPref.set(prefs, value)
    fun setBatteryAlerts(value: Boolean) = batteryAlertsPref.set(prefs, value)
    fun setPills(value: Boolean) = pillsPref.set(prefs, value)
    fun setRingerPill(value: Boolean) = ringerPillPref.set(prefs, value)
    fun setTorchPill(value: Boolean) = torchPillPref.set(prefs, value)
    fun setVpnPill(value: Boolean) = vpnPillPref.set(prefs, value)
    fun setHeadsetPill(value: Boolean) = headsetPillPref.set(prefs, value)
    fun setHudPill(value: Boolean) = hudPillPref.set(prefs, value)
    fun setIdleDrawer(value: Boolean) = idleDrawerPref.set(prefs, value)
    fun setHideInCamera(value: Boolean) = hideInCameraPref.set(prefs, value)
    fun setHiddenApp(packageName: String, hidden: Boolean) {
        val next = if (hidden) _hiddenApps.value + packageName else _hiddenApps.value - packageName
        _hiddenApps.value = next
        prefs?.edit()?.putStringSet("hidden_apps", next)?.apply()
    }
    fun setAutoAnchor(value: Boolean) = autoAnchorPref.set(prefs, value)
    fun setAiGlow(value: Boolean) = aiGlowPref.set(prefs, value)
    fun setHideInScreenshots(value: Boolean) = hideInShotsPref.set(prefs, value)
    fun setPlaySuggestion(value: Boolean) = playSuggestionPref.set(prefs, value)
    fun setBeatRing(value: Boolean) = beatRingPref.set(prefs, value)
    fun setUnlockAnimation(value: Boolean) = unlockAnimationPref.set(prefs, value)
    fun setAppAuth(value: Boolean) = appAuthPref.set(prefs, value)
    fun setUnlockStyle(value: Int) = unlockStylePref.set(prefs, value)
    fun setLiveActivities(value: Boolean) = liveActivitiesPref.set(prefs, value)
    fun setHideWhenIdle(value: Boolean) = hideWhenIdlePref.set(prefs, value)
    fun setMotionBlur(value: Boolean) = motionBlurPref.set(prefs, value)
    fun setNoticeOutline(value: Int) = noticeOutlinePref.set(prefs, value)
    fun setMotionStyle(value: Int) = motionStylePref.set(prefs, value)
    fun setMotionSpeed(value: Int) = motionSpeedPref.set(prefs, value)
    fun setChargeHold(value: Int) = chargeHoldPref.set(prefs, value)
    fun setNoticeTime(value: Int) = noticeTimePref.set(prefs, value)
    fun setAppStyle(value: Int) = appStylePref.set(prefs, value)
    fun setAutoSize(value: Boolean) = autoSizePref.set(prefs, value)
    fun setOpenSize(value: Int) = openSizePref.set(prefs, value)
    fun setIslandLook(value: Int) = islandLookPref.set(prefs, value)
    fun setGlassTint(value: Int) = glassTintPref.set(prefs, value.coerceIn(0, 100))
    fun setPullAction(value: Int) = pullActionPref.set(prefs, value)
    fun setSlideFromLeft(value: Boolean) = slideFromLeftPref.set(prefs, value)
}

/** How the open island looks. */
object IslandLook {
    const val GLASS = 0
    const val BLACK = 1
    /** Black like the iPhone, with a soft moving glow in the App style colours. */
    const val GLOW = 2
    val labels = listOf("Glass", "Black", "Glow")

    /** The two glow colours (ARGB) for App style 0 Neon, 1 Aurora, 2 HUD. Pure, for tests. */
    fun glowColors(appStyle: Int): Pair<Long, Long> = when (appStyle) {
        1 -> 0xFF19E6C1 to 0xFFFF4FD8
        2 -> 0xFF00E5FF to 0xFF00FFA3
        else -> 0xFF3D7BFF to 0xFFA54BFF
    }

    /**
     * How much black is left in the open card for a glass [tint] (0..100):
     * clear glass still keeps enough to read white text over any app.
     * Pure, for tests.
     */
    fun glassAlpha(tint: Int): Float = 0.62f + 0.33f * (tint.coerceIn(0, 100) / 100f)
}

/** Pull down on the island. */
object PullAction {
    const val SEARCH = 0
    const val CONTROL_CENTRE = 1
    val labels = listOf("Search or Ask", "Control Centre")
}

/** Island sizes worked out from the screen, like the iPhone's. Pure, for tests. */
object IslandSizing {
    /** The screen width (dp) the resting island was drawn for (an iPhone is 393 pt). */
    const val REFERENCE_WIDTH_DP = 393f

    /** iPhone resting island: 126 x 37 pt on that 393 pt screen. */
    const val RESTING_WIDTH_DP = 126f
    const val RESTING_HEIGHT_DP = 37f

    /**
     * iPhone compact island: how far the leading and trailing views reach out
     * of each side of the resting pill, in dp, for an activity [kind]. Artwork
     * and a waveform need about 52 pt; a timer or call time a little more.
     */
    fun compactSide(kind: String): Float = when (kind) {
        "music" -> 52f
        "call" -> 62f
        "charging" -> 46f
        "timer" -> 56f
        "stopwatch" -> 58f
        "notice" -> 68f
        "status" -> 58f
        "live" -> 56f
        else -> 0f
    }

    /** Resting island width multiplier for a screen [screenWidthDp] wide. */
    fun autoScale(screenWidthDp: Int): Float =
        if (screenWidthDp <= 0) 1f else (screenWidthDp / REFERENCE_WIDTH_DP).coerceIn(0.85f, 1.15f)

    /**
     * Width of the open island, in dp: the screen minus the iPhone's gap on
     * each side ([OpenSize.sideGap]), never wider than an iPhone Pro Max card
     * by much and never so narrow the controls crowd.
     */
    fun openWidth(screenWidthDp: Int, openSize: Int): Float {
        val screen = if (screenWidthDp <= 0) 393f else screenWidthDp.toFloat()
        return (screen - 2f * OpenSize.sideGap(openSize)).coerceIn(280f, 420f).coerceAtMost(screen - 8f)
    }
}

/** How wide the island opens. iPhone: about 11 pt from each edge of the screen. */
object OpenSize {
    const val SMALLER = 0
    const val IPHONE = 1
    const val BIGGER = 2
    val labels = if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
        listOf("Smaller", "Standard", "Bigger")
    } else {
        listOf("Smaller", "iPhone", "Bigger")
    }

    /** Gap between the open island and each side of the screen, in dp. */
    fun sideGap(choice: Int): Float = when (choice) {
        SMALLER -> 26f
        BIGGER -> 6f
        else -> 11f
    }
}

/** How the unlock plays in the island. */
object UnlockStyle {
    const val SQUARE = 0
    const val RING = 1
    val labels = if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
        listOf("Auth square", "Small ring")
    } else {
        listOf("Face ID square", "Small ring")
    }
}

/**
 * How long a new notification stays in the island (and as a banner), and how
 * long system pills (silent mode, headphones, low battery, ...) stay.
 */
object NoticeTime {
    const val THREE = 0
    const val FIVE = 1
    const val EIGHT = 2
    const val TEN = 3
    const val UNTIL_TAP = 4
    val labels = listOf("3 s", "5 s", "8 s", "10 s", "Until tap")

    /** Milliseconds on screen, or null to stay until it is tapped. Pure, for tests. */
    fun millis(choice: Int): Long? = when (choice) {
        THREE -> 3_000L
        EIGHT -> 8_000L
        TEN -> 10_000L
        UNTIL_TAP -> null
        else -> 5_000L
    }

    /**
     * System pills come and go by themselves (they are the phone, not an app),
     * so "Until I tap" keeps them for the longest time instead of for ever.
     */
    fun systemMillis(choice: Int): Long = millis(choice) ?: 10_000L
}

/** How long the charging animation stays after plugging in. */
object ChargeHold {
    const val TWO = 0
    const val THREE = 1
    const val FIVE = 2
    const val UNTIL_UNPLUGGED = 3
    val labels = listOf("2 sec", "3 sec", "5 sec", "Always")

    /** Milliseconds on screen, or null to stay until the cable comes out. Pure, for tests. */
    fun millis(choice: Int): Long? = when (choice) {
        THREE -> 3_000L
        FIVE -> 5_000L
        UNTIL_UNPLUGGED -> null
        else -> 2_000L
    }

    /** "Fully charged" pops up for this long, then goes away again. */
    const val FULL_MS = 2_000L
}

object NoticeOutline {
    const val GLOW = 0
    const val GLASS = 1
    val labels = listOf("Glow", "Glass")
}

object MotionStyle {
    const val SMOOTH = 0
    const val IOS = 1
    const val BOUNCY = 2
    val labels = if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
        listOf("Smooth", "Snappy", "Bouncy")
    } else {
        listOf("Smooth", "iOS", "Bouncy")
    }

    /** Spring damping for [style]: Smooth never overshoots, Bouncy overshoots more. Pure, for tests. */
    fun damping(style: Int, base: Float): Float = when (style) {
        SMOOTH -> maxOf(base, 0.96f)
        BOUNCY -> (base * 0.68f).coerceAtLeast(0.34f)
        else -> base
    }
}

object MotionSpeed {
    const val SLOW = 0
    const val NORMAL = 1
    const val FAST = 2
    val labels = listOf("Slow", "Normal", "Fast")

    /** Multiplier on spring stiffness (and divisor on fixed durations). */
    fun factor(speed: Int): Float = when (speed) {
        SLOW -> 0.55f
        FAST -> 1.8f
        else -> 1f
    }
}
