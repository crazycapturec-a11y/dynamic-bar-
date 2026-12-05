package com.liquidglass.suite.prefs

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persisted values exposed as [StateFlow]s, next to [BooleanPref]. Each settings
 * object owns a few of these and loads them once from its SharedPreferences file.
 */
interface Pref {
    fun load(prefs: SharedPreferences)
}

class FloatPref(private val key: String, private val default: Float) : Pref {
    private val _state = MutableStateFlow(default)
    val state: StateFlow<Float> = _state.asStateFlow()
    val value: Float get() = _state.value

    override fun load(prefs: SharedPreferences) {
        _state.value = runCatching { prefs.getFloat(key, default) }.getOrDefault(default)
    }

    fun set(prefs: SharedPreferences?, value: Float) {
        _state.value = value
        prefs?.edit()?.putFloat(key, value)?.apply()
    }
}

class IntPref(private val key: String, private val default: Int) : Pref {
    private val _state = MutableStateFlow(default)
    val state: StateFlow<Int> = _state.asStateFlow()
    val value: Int get() = _state.value

    override fun load(prefs: SharedPreferences) {
        _state.value = runCatching { prefs.getInt(key, default) }.getOrDefault(default)
    }

    fun set(prefs: SharedPreferences?, value: Int) {
        _state.value = value
        prefs?.edit()?.putInt(key, value)?.apply()
    }
}

class StringPref(private val key: String, private val default: String) : Pref {
    private val _state = MutableStateFlow(default)
    val state: StateFlow<String> = _state.asStateFlow()
    val value: String get() = _state.value

    override fun load(prefs: SharedPreferences) {
        _state.value = runCatching { prefs.getString(key, default) }.getOrNull() ?: default
    }

    fun set(prefs: SharedPreferences?, value: String) {
        _state.value = value
        prefs?.edit()?.putString(key, value)?.apply()
    }
}

/** An unordered set of strings (keywords, package names). */
class StringSetPref(private val key: String) : Pref {
    private val _state = MutableStateFlow<Set<String>>(emptySet())
    val state: StateFlow<Set<String>> = _state.asStateFlow()
    val value: Set<String> get() = _state.value

    override fun load(prefs: SharedPreferences) {
        // getStringSet returns the store's own instance; never keep or mutate it.
        _state.value = runCatching { prefs.getStringSet(key, null)?.toSet() }.getOrNull() ?: emptySet()
    }

    fun set(prefs: SharedPreferences?, value: Set<String>) {
        _state.value = value.toSet()
        prefs?.edit()?.putStringSet(key, HashSet(value))?.apply()
    }
}

/** Lets [BooleanPref] sit in the same lists as the others. */
fun BooleanPref.asPref(): Pref = object : Pref {
    override fun load(prefs: SharedPreferences) = this@asPref.load(prefs)
}
