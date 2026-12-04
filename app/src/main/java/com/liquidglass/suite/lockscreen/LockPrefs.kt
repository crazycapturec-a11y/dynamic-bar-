package com.liquidglass.suite.lockscreen

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lock screen switches. Both are on by default; turning the first one off stops
 * the overlay from appearing over the system keyguard at all.
 */
object LockPrefs {

    private const val FILE = "lock_prefs"

    private var prefs: SharedPreferences? = null

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _depth = MutableStateFlow(true)
    val depth: StateFlow<Boolean> = _depth.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        _enabled.value = store.getBoolean("enabled", true)
        _depth.value = store.getBoolean("depth", true)
    }

    fun setEnabled(value: Boolean) {
        _enabled.value = value
        prefs?.edit()?.putBoolean("enabled", value)?.apply()
    }

    fun setDepth(value: Boolean) {
        _depth.value = value
        prefs?.edit()?.putBoolean("depth", value)?.apply()
    }
}
