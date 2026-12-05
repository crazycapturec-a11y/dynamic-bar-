package com.liquidglass.suite.prefs

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One persisted on/off switch exposed as a [StateFlow], so the settings screen,
 * the overlay service and the activities all react to changes without a restart.
 * Shared by every settings object instead of each repeating the same code.
 */
class BooleanPref(private val key: String, private val default: Boolean) {

    private val _state = MutableStateFlow(default)
    val state: StateFlow<Boolean> = _state.asStateFlow()

    fun load(prefs: SharedPreferences) {
        _state.value = prefs.getBoolean(key, default)
    }

    fun set(prefs: SharedPreferences?, value: Boolean) {
        _state.value = value
        prefs?.edit()?.putBoolean(key, value)?.apply()
    }
}
