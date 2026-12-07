package com.liquidglass.suite.notify

import android.content.Context
import android.content.SharedPreferences
import com.liquidglass.suite.prefs.BooleanPref
import com.liquidglass.suite.prefs.FloatPref
import com.liquidglass.suite.prefs.IntPref
import com.liquidglass.suite.prefs.StringPref
import com.liquidglass.suite.prefs.StringSetPref
import com.liquidglass.suite.prefs.asPref
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** iOS Settings → Notifications → Display As. */
object DisplayAs {
    /** Just "8 Notifications" at the bottom; tap to see them. */
    const val COUNT = 0
    /** One stack: the newest card on top, "N more from …" under it. */
    const val STACK = 1
    /** Every app's notifications in its own group, like older iOS. */
    const val LIST = 2

    val labels = listOf("Count", "Stack", "List")
}

/** Card colour presets on Lock Screen → Cards: hue (0–360), saturation, brightness. */
data class CardPreset(val hue: Float, val saturation: Float, val brightness: Float)

/**
 * Lock-screen notification settings, filters and the Scheduled Summary. Read by
 * the notification listener (filters), the lock screen (cards) and settings.
 */
object NotifyPrefs {

    private const val FILE = "notify_prefs"

    private var prefs: SharedPreferences? = null

    // Lock Screen → Notifications
    private val iosPref = BooleanPref("ios_notifications", true)
    private val groupPref = BooleanPref("group_by_app", true)
    private val messengersFirstPref = BooleanPref("messengers_first", true)
    private val hideTextPref = BooleanPref("hide_text", false)
    private val playerPref = BooleanPref("lock_player", true)
    private val playerArtPref = BooleanPref("lock_player_big_art", true)
    private val livePref = BooleanPref("live_activities", true)
    private val alwaysOnLockPref = BooleanPref("always_on_lock", false)
    // v2 keys, off by default: notifications pop out of the Dynamic Island
    // (home screen and every app) unless banners are chosen in Settings.
    // v3 (1.34): like iPhone, notifications drop down as banners under the
    // island by default instead of coming out of it.
    private val homeBannersPref = BooleanPref("home_banners_v3", true)
    private val bannersEverywherePref = BooleanPref("banners_everywhere_v3", true)
    private val showPreviewsPref = IntPref("show_previews", ShowPreviews.WHEN_UNLOCKED)
    private val stayAfterUnlockPref = BooleanPref("stay_after_unlock", false)

    // Filter
    private val adsPref = BooleanPref("filter_ads", true)
    private val screenshotsPref = BooleanPref("filter_screenshots", true)
    private val systemPref = BooleanPref("filter_system", true)
    private val countersPref = BooleanPref("filter_counters", true)
    private val quietPref = BooleanPref("filter_quiet", true)
    private val removePref = BooleanPref("remove_from_shade", false)
    private val keywordsPref = StringSetPref("keywords")
    private val rulesPref = StringPref("app_rules", "{}")

    // Summary
    private val summaryPref = BooleanPref("summary", false)
    private val summaryTimesPref = StringPref("summary_times", "480,1080")
    private val summaryAppsPref = StringSetPref("summary_apps")

    // Cards
    // v1.54: light grey frosted glass with dark text (iOS 16+) is the default.
    // New keys, so everyone gets it once; the old colour can be picked again.
    private val presetPref = IntPref("card_preset_v2", FROSTED_PRESET)
    private val huePref = FloatPref("card_hue_v2", 240f)
    private val saturationPref = FloatPref("card_saturation_v2", 0.03f)
    private val brightnessPref = FloatPref("card_brightness_v2", 0.86f)
    private val opacityPref = FloatPref("card_opacity_v2", 0.85f)
    /** iOS "Display As": Count, Stack (default) or List. */
    private val displayAsPref = IntPref("display_as", DisplayAs.STACK)
    private val raisePref = IntPref("raise_dp", 0)

    // Notification Centre (home screen), iOS 26 / 27
    private val centreGlassPref = FloatPref("centre_glass", 0.35f)
    private val centreCompactPref = BooleanPref("centre_compact_clock", false)

    private val all = listOf(
        iosPref.asPref(), groupPref.asPref(), messengersFirstPref.asPref(), hideTextPref.asPref(),
        playerPref.asPref(), playerArtPref.asPref(), livePref.asPref(), alwaysOnLockPref.asPref(), homeBannersPref.asPref(), bannersEverywherePref.asPref(), stayAfterUnlockPref.asPref(), showPreviewsPref, adsPref.asPref(), screenshotsPref.asPref(),
        systemPref.asPref(), countersPref.asPref(), quietPref.asPref(), removePref.asPref(),
        keywordsPref, rulesPref, summaryPref.asPref(), summaryTimesPref, summaryAppsPref,
        presetPref, huePref, saturationPref, brightnessPref, opacityPref, raisePref, displayAsPref,
        centreGlassPref, centreCompactPref.asPref(),
    )

    val iosNotifications: StateFlow<Boolean> = iosPref.state
    val groupByApp: StateFlow<Boolean> = groupPref.state
    val messengersFirst: StateFlow<Boolean> = messengersFirstPref.state
    val hideText: StateFlow<Boolean> = hideTextPref.state
    val lockPlayer: StateFlow<Boolean> = playerPref.state
    /** Show cards on our lock screen even when Android's lock screen setting hides notifications. */
    val alwaysOnLock: StateFlow<Boolean> = alwaysOnLockPref.state
    /** iOS banners at the top of the home screen when a notification arrives. */
    val homeBanners: StateFlow<Boolean> = homeBannersPref.state
    /** iOS banners over every app (instead of the island pop-up). */
    val bannersEverywhere: StateFlow<Boolean> = bannersEverywherePref.state
    /** iOS Show Previews: [ShowPreviews.ALWAYS], [ShowPreviews.WHEN_UNLOCKED] or [ShowPreviews.NEVER]. */
    val showPreviews: StateFlow<Int> = showPreviewsPref.state
    /** After Face ID / fingerprint, stay on the lock screen until swiped up (iPhone), else open straight away. */
    val stayAfterUnlock: StateFlow<Boolean> = stayAfterUnlockPref.state
    /** Big album art in the middle of the lock screen (else the compact player card). */
    val lockPlayerArt: StateFlow<Boolean> = playerArtPref.state
    val liveActivities: StateFlow<Boolean> = livePref.state

    val filterAds: StateFlow<Boolean> = adsPref.state
    val filterScreenshots: StateFlow<Boolean> = screenshotsPref.state
    val filterSystem: StateFlow<Boolean> = systemPref.state
    val filterCounters: StateFlow<Boolean> = countersPref.state
    val quietCenterOnly: StateFlow<Boolean> = quietPref.state
    val removeFromShade: StateFlow<Boolean> = removePref.state
    val keywords: StateFlow<Set<String>> = keywordsPref.state
    val rulesJson: StateFlow<String> = rulesPref.state

    val summary: StateFlow<Boolean> = summaryPref.state
    val summaryTimesRaw: StateFlow<String> = summaryTimesPref.state
    val summaryApps: StateFlow<Set<String>> = summaryAppsPref.state

    val cardPreset: StateFlow<Int> = presetPref.state
    val cardHue: StateFlow<Float> = huePref.state
    val cardSaturation: StateFlow<Float> = saturationPref.state
    val cardBrightness: StateFlow<Float> = brightnessPref.state
    val cardOpacity: StateFlow<Float> = opacityPref.state
    val raiseDp: StateFlow<Int> = raisePref.state
    /** How the lock screen shows notifications: see [DisplayAs]. */
    val displayAs: StateFlow<Int> = displayAsPref.state

    fun setDisplayAs(value: Int) = displayAsPref.set(prefs, value.coerceIn(0, 2))

    /** iOS 27 Liquid Glass slider for Notification Centre: 0 = Transparent, 1 = More Tinted. */
    val centreGlass: StateFlow<Float> = centreGlassPref.state
    /** iOS 27 compact clock: a small time beside the date instead of the big clock. */
    val centreCompactClock: StateFlow<Boolean> = centreCompactPref.state

    /** Graphite, black, blue, purple, wine, green, olive, white, like the reference. */
    val Presets = listOf(
        CardPreset(240f, 0.04f, 0.22f),
        CardPreset(0f, 0f, 0.04f),
        CardPreset(214f, 0.62f, 0.42f),
        CardPreset(266f, 0.50f, 0.38f),
        CardPreset(344f, 0.55f, 0.40f),
        CardPreset(150f, 0.60f, 0.32f),
        CardPreset(46f, 0.62f, 0.38f),
        CardPreset(240f, 0.02f, 0.92f),
        // iOS 16+: light grey frosted glass with dark text (the default).
        CardPreset(240f, 0.03f, 0.86f),
    )

    /** Index of the iOS 16+ grey frosted preset in [Presets]. */
    const val FROSTED_PRESET = 8

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        all.forEach { it.load(store) }
    }

    fun setIosNotifications(value: Boolean) = iosPref.set(prefs, value)
    fun setGroupByApp(value: Boolean) = groupPref.set(prefs, value)
    fun setMessengersFirst(value: Boolean) = messengersFirstPref.set(prefs, value)
    fun setHideText(value: Boolean) = hideTextPref.set(prefs, value)
    fun setLockPlayer(value: Boolean) = playerPref.set(prefs, value)
    fun setAlwaysOnLock(value: Boolean) = alwaysOnLockPref.set(prefs, value)
    fun setHomeBanners(value: Boolean) = homeBannersPref.set(prefs, value)
    fun setBannersEverywhere(value: Boolean) = bannersEverywherePref.set(prefs, value)
    fun setShowPreviews(value: Int) = showPreviewsPref.set(prefs, value.coerceIn(0, 2))
    fun setStayAfterUnlock(value: Boolean) = stayAfterUnlockPref.set(prefs, value)
    fun setLockPlayerArt(value: Boolean) = playerArtPref.set(prefs, value)
    fun setLiveActivities(value: Boolean) = livePref.set(prefs, value)
    fun setFilterAds(value: Boolean) = adsPref.set(prefs, value)
    fun setFilterScreenshots(value: Boolean) = screenshotsPref.set(prefs, value)
    fun setFilterSystem(value: Boolean) = systemPref.set(prefs, value)
    fun setFilterCounters(value: Boolean) = countersPref.set(prefs, value)
    fun setQuietCenterOnly(value: Boolean) = quietPref.set(prefs, value)
    fun setRemoveFromShade(value: Boolean) = removePref.set(prefs, value)
    fun setSummary(value: Boolean) = summaryPref.set(prefs, value)
    fun setSummaryApps(value: Set<String>) = summaryAppsPref.set(prefs, value)
    fun setRaiseDp(value: Int) = raisePref.set(prefs, value.coerceIn(0, 80))
    fun setCardOpacity(value: Float) = opacityPref.set(prefs, value.coerceIn(0.2f, 1f))
    fun setCentreGlass(value: Float) = centreGlassPref.set(prefs, value.coerceIn(0f, 1f))
    fun setCentreCompactClock(value: Boolean) = centreCompactPref.set(prefs, value)

    fun addKeyword(word: String) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        keywordsPref.set(prefs, keywords.value + clean)
    }

    fun removeKeyword(word: String) = keywordsPref.set(prefs, keywords.value - word)

    fun rules(): Map<String, AppRule> = SummaryMath.decodeRules(rulesJson.value)

    fun setRule(packageName: String, rule: AppRule) {
        val next = rules().toMutableMap()
        if (rule == AppRule.Default) next.remove(packageName) else next[packageName] = rule
        val json = JSONObject()
        next.forEach { (pkg, value) -> json.put(pkg, value.name) }
        rulesPref.set(prefs, json.toString())
    }

    /** Summary times as minutes after midnight, sorted. */
    fun summaryTimes(): List<Int> = SummaryMath.decodeTimes(summaryTimesRaw.value)

    fun setSummaryTimes(times: List<Int>) =
        summaryTimesPref.set(prefs, SummaryMath.encodeTimes(times))

    fun applyPreset(index: Int) {
        val preset = Presets.getOrNull(index) ?: return
        presetPref.set(prefs, index)
        huePref.set(prefs, preset.hue)
        saturationPref.set(prefs, preset.saturation)
        brightnessPref.set(prefs, preset.brightness)
    }

    /** Moving a slider turns the preset selection off. */
    fun setCardHue(value: Float) {
        presetPref.set(prefs, -1)
        huePref.set(prefs, value.coerceIn(0f, 360f))
    }

    fun setCardSaturation(value: Float) {
        presetPref.set(prefs, -1)
        saturationPref.set(prefs, value.coerceIn(0f, 1f))
    }

    fun setCardBrightness(value: Float) {
        presetPref.set(prefs, -1)
        brightnessPref.set(prefs, value.coerceIn(0f, 1f))
    }

    /** Everything the rules need, read at once. */
    fun filterConfig(): FilterConfig = FilterConfig(
        ads = filterAds.value,
        screenshots = filterScreenshots.value,
        systemNoise = filterSystem.value,
        counters = filterCounters.value,
        quietCenterOnly = quietCenterOnly.value,
        keywords = keywords.value,
        rules = rules(),
        summaryOn = summary.value,
        summaryApps = summaryApps.value,
    )
}
