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

    private val _batteryAlerts = MutableStateFlow(true)
    val batteryAlerts: StateFlow<Boolean> = _batteryAlerts.asStateFlow()

    private val _pills = MutableStateFlow(true)
    val pills: StateFlow<Boolean> = _pills.asStateFlow()

    private val _ringerPill = MutableStateFlow(true)
    val ringerPill: StateFlow<Boolean> = _ringerPill.asStateFlow()

    private val _torchPill = MutableStateFlow(true)
    val torchPill: StateFlow<Boolean> = _torchPill.asStateFlow()

    private val _vpnPill = MutableStateFlow(true)
    val vpnPill: StateFlow<Boolean> = _vpnPill.asStateFlow()

    private val _headsetPill = MutableStateFlow(true)
    val headsetPill: StateFlow<Boolean> = _headsetPill.asStateFlow()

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
        _batteryAlerts.value = p.getBoolean("battery_alerts", true)
        _pills.value = p.getBoolean("pills", true)
        _ringerPill.value = p.getBoolean("ringer_pill", true)
        _torchPill.value = p.getBoolean("torch_pill", true)
        _vpnPill.value = p.getBoolean("vpn_pill", true)
        _headsetPill.value = p.getBoolean("headset_pill", true)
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

    fun setBatteryAlerts(value: Boolean) {
        _batteryAlerts.value = value
        prefs?.edit()?.putBoolean("battery_alerts", value)?.apply()
    }

    fun setPills(value: Boolean) {
        _pills.value = value
        prefs?.edit()?.putBoolean("pills", value)?.apply()
    }

    fun setRingerPill(value: Boolean) {
        _ringerPill.value = value
        prefs?.edit()?.putBoolean("ringer_pill", value)?.apply()
    }

    fun setTorchPill(value: Boolean) {
        _torchPill.value = value
        prefs?.edit()?.putBoolean("torch_pill", value)?.apply()
    }

    fun setVpnPill(value: Boolean) {
        _vpnPill.value = value
        prefs?.edit()?.putBoolean("vpn_pill", value)?.apply()
    }

    fun setHeadsetPill(value: Boolean) {
        _headsetPill.value = value
        prefs?.edit()?.putBoolean("headset_pill", value)?.apply()
    }

    fun setAutoAnchor(value: Boolean) {
        _autoAnchor.value = value
        prefs?.edit()?.putBoolean("auto_anchor", value)?.apply()
    }
}
