package com.liquidglass.suite.lockscreen

import android.content.Context
import android.content.SharedPreferences
import com.liquidglass.suite.prefs.BooleanPref
import kotlinx.coroutines.flow.StateFlow

/**
 * Lock screen switches. Both are on by default; turning the first one off stops
 * the overlay from appearing over the system keyguard at all.
 */
object LockPrefs {

    private const val FILE = "lock_prefs"

    private var prefs: SharedPreferences? = null

    private val enabledPref = BooleanPref("enabled", true)
    private val depthPref = BooleanPref("depth", true)

    val enabled: StateFlow<Boolean> = enabledPref.state
    val depth: StateFlow<Boolean> = depthPref.state

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        enabledPref.load(store)
        depthPref.load(store)
    }

    fun setEnabled(value: Boolean) = enabledPref.set(prefs, value)
    fun setDepth(value: Boolean) = depthPref.set(prefs, value)
}
