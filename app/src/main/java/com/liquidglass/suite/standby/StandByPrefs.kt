package com.liquidglass.suite.standby

import android.content.Context
import android.content.SharedPreferences
import com.liquidglass.suite.prefs.BooleanPref
import kotlinx.coroutines.flow.StateFlow

/** StandBy switch, on by default. */
object StandByPrefs {

    private const val FILE = "standby_prefs"

    private var prefs: SharedPreferences? = null

    private val enabledPref = BooleanPref("enabled", true)
    val enabled: StateFlow<Boolean> = enabledPref.state

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        enabledPref.load(store)
    }

    fun setEnabled(value: Boolean) = enabledPref.set(prefs, value)
}
