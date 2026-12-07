package com.liquidglass.suite.notify

import android.content.Context
import android.content.SharedPreferences
import com.liquidglass.suite.prefs.BooleanPref
import com.liquidglass.suite.prefs.IntPref
import com.liquidglass.suite.prefs.StringPref
import com.liquidglass.suite.prefs.asPref
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Settings for the v1.18 features: security codes, edge lighting, read aloud,
 * history, mute, Focus and privacy indicators, lock-screen numerals.
 */
object SmartPrefs {
    private var prefs: SharedPreferences? = null

    private val codePillPref = BooleanPref("code_pill", true)
    // v3 (1.57): the pill shows the code with a Copy button; nothing is put on
    // the clipboard unless the user taps it. Silently copying every code to the
    // clipboard leaks one-time codes to whatever app is in front (Android 8–12)
    // and to clipboard history, so auto-copy is now opt-in.
    private val codeAutoCopyPref = BooleanPref("code_auto_copy_v3", false)
    private val edgePref = BooleanPref("edge_lighting", true)
    private val edgeStylePref = IntPref("edge_style", EdgeStyle.RAINBOW)
    private val readAloudPref = BooleanPref("read_aloud", false)
    private val historyPref = BooleanPref("history", true)
    private val focusPillPref = BooleanPref("focus_pill", true)
    private val privacyPref = BooleanPref("privacy_dots", true)
    private val numeralsPref = IntPref("numerals", Numerals.WESTERN)
    private val mutedPref = StringPref("muted_apps", "{}")

    private val all = listOf(
        codePillPref.asPref(), codeAutoCopyPref.asPref(), edgePref.asPref(), edgeStylePref,
        readAloudPref.asPref(), historyPref.asPref(), focusPillPref.asPref(), privacyPref.asPref(),
        numeralsPref, mutedPref,
    )

    /** A code in a message (OTP) pops out of the island with a Copy button. */
    val codePill: StateFlow<Boolean> = codePillPref.state
    /** ...and goes straight to the clipboard. */
    val codeAutoCopy: StateFlow<Boolean> = codeAutoCopyPref.state
    /** The screen edges glow when a notification arrives. */
    val edgeLighting: StateFlow<Boolean> = edgePref.state
    val edgeStyle: StateFlow<Int> = edgeStylePref.state
    /** Notifications are read out while headphones are connected. */
    val readAloud: StateFlow<Boolean> = readAloudPref.state
    val history: StateFlow<Boolean> = historyPref.state
    /** Do Not Disturb turning on or off shows a pill. */
    val focusPill: StateFlow<Boolean> = focusPillPref.state
    /** Green dot (camera) / orange dot (microphone) on the island, like iOS. */
    val privacyDots: StateFlow<Boolean> = privacyPref.state
    /** Digits of the lock-screen clock (see [Numerals]). */
    val numerals: StateFlow<Int> = numeralsPref.state

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences("smart", Context.MODE_PRIVATE)
        prefs = store
        all.forEach { it.load(store) }
    }

    fun setCodePill(value: Boolean) = codePillPref.set(prefs, value)
    fun setCodeAutoCopy(value: Boolean) = codeAutoCopyPref.set(prefs, value)
    fun setEdgeLighting(value: Boolean) = edgePref.set(prefs, value)
    fun setEdgeStyle(value: Int) = edgeStylePref.set(prefs, value)
    fun setReadAloud(value: Boolean) = readAloudPref.set(prefs, value)
    fun setHistory(value: Boolean) = historyPref.set(prefs, value)
    fun setFocusPill(value: Boolean) = focusPillPref.set(prefs, value)
    fun setPrivacyDots(value: Boolean) = privacyPref.set(prefs, value)
    fun setNumerals(value: Int) = numeralsPref.set(prefs, value)

    /* Mute an app for a while: no island, banner, edge light or voice. */

    fun mutedUntil(): Map<String, Long> = runCatching {
        val json = JSONObject(mutedPref.value)
        json.keys().asSequence().associateWith { json.getLong(it) }
    }.getOrDefault(emptyMap())

    fun isMuted(packageName: String, now: Long = System.currentTimeMillis()): Boolean =
        MuteRules.isMuted(mutedUntil(), packageName, now)

    fun mute(packageName: String, forMs: Long, now: Long = System.currentTimeMillis()) {
        val map = MuteRules.prune(mutedUntil(), now) + (packageName to now + forMs)
        mutedPref.set(prefs, JSONObject(map as Map<*, *>).toString())
    }

    fun unmute(packageName: String) {
        mutedPref.set(prefs, JSONObject((mutedUntil() - packageName) as Map<*, *>).toString())
    }

    val mutedRaw: StateFlow<String> = mutedPref.state
}

object EdgeStyle {
    const val RAINBOW = 0
    const val APP_COLOUR = 1
    const val WHITE = 2
}

/** Native digits for the lock-screen clock (pure, unit tested). */
object Numerals {
    const val WESTERN = 0
    const val TAMIL = 1
    const val SINHALA = 2
    const val DEVANAGARI = 3
    const val ARABIC = 4

    val labels = listOf("1 2 3", "Tamil \u0BE7 \u0BE8 \u0BE9", "Sinhala \u0DE7 \u0DE8 \u0DE9", "Hindi \u0967 \u0968 \u0969", "Arabic \u0661 \u0662 \u0663")

    private fun zero(system: Int): Char? = when (system) {
        TAMIL -> '\u0BE6'
        SINHALA -> '\u0DE6'
        DEVANAGARI -> '\u0966'
        ARABIC -> '\u0660'
        else -> null
    }

    fun convert(text: String, system: Int): String {
        val base = zero(system) ?: return text
        return buildString(text.length) {
            for (c in text) append(if (c in '0'..'9') base + (c - '0') else c)
        }
    }
}
