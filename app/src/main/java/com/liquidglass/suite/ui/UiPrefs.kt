package com.liquidglass.suite.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * App-wide visual preferences.
 *
 * Simple UI keeps every feature available, but removes decorative motion,
 * promotional cards and the heaviest glass effects. It is deliberately a
 * normal preference rather than a hidden developer flag: people can turn the
 * full Liquid Glass look back on at any time.
 */
object UiPrefs {
    private const val FILE = "ui_prefs"
    private const val KEY_SIMPLE = "simple_ui"

    private var prefs: SharedPreferences? = null

    private val simpleState = mutableStateOf(true)

    /** Read this as Compose state so every surface updates when the switch changes. */
    val simple: Boolean by simpleState

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        simpleState.value = runCatching { store.getBoolean(KEY_SIMPLE, true) }.getOrDefault(true)
    }

    fun setSimple(value: Boolean) {
        simpleState.value = value
        prefs?.edit()?.putBoolean(KEY_SIMPLE, value)?.apply()
    }
}
