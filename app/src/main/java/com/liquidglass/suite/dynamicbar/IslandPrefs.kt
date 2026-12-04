package com.liquidglass.suite.dynamicbar

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Width multiplier and vertical offset of the overlay, in device pixels. */
data class IslandGeometry(val widthScale: Float = 1f, val offsetY: Int = 0)

/**
 * Small persisted settings store shared by the settings screen and the overlay
 * service. Everything is a StateFlow so changes apply without a restart.
 */
object IslandPrefs {

    private const val FILE = "island_prefs"

    private var prefs: android.content.SharedPreferences? = null

    private val _geometry = MutableStateFlow(IslandGeometry())
    val geometry: StateFlow<IslandGeometry> = _geometry.asStateFlow()

    private val _music = MutableStateFlow(true)
    val music: StateFlow<Boolean> = _music.asStateFlow()

    private val _calls = MutableStateFlow(true)
    val calls: StateFlow<Boolean> = _calls.asStateFlow()

    private val _notices = MutableStateFlow(true)
    val notices: StateFlow<Boolean> = _notices.asStateFlow()

    private val _charging = MutableStateFlow(true)
    val charging: StateFlow<Boolean> = _charging.asStateFlow()

    private val _autoAnchor = MutableStateFlow(true)
    val autoAnchor: StateFlow<Boolean> = _autoAnchor.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        _geometry.value = IslandGeometry(
            widthScale = p.getFloat("width_scale", 1f),
            offsetY = p.getInt("offset_y", 0),
        )
        _music.value = p.getBoolean("music", true)
        _calls.value = p.getBoolean("calls", true)
        _notices.value = p.getBoolean("notices", true)
        _charging.value = p.getBoolean("charging", true)
        _autoAnchor.value = p.getBoolean("auto_anchor", true)
    }

    fun setGeometry(geometry: IslandGeometry) {
        _geometry.value = geometry
        prefs?.edit()
            ?.putFloat("width_scale", geometry.widthScale)
            ?.putInt("offset_y", geometry.offsetY)
            ?.apply()
    }

    fun setMusic(value: Boolean) {
        _music.value = value
        prefs?.edit()?.putBoolean("music", value)?.apply()
    }

    fun setCalls(value: Boolean) {
        _calls.value = value
        prefs?.edit()?.putBoolean("calls", value)?.apply()
    }

    fun setNotices(value: Boolean) {
        _notices.value = value
        prefs?.edit()?.putBoolean("notices", value)?.apply()
    }

    fun setCharging(value: Boolean) {
        _charging.value = value
        prefs?.edit()?.putBoolean("charging", value)?.apply()
    }

    fun setAutoAnchor(value: Boolean) {
        _autoAnchor.value = value
        prefs?.edit()?.putBoolean("auto_anchor", value)?.apply()
    }
}
