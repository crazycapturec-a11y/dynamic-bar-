package com.liquidglass.suite.standby

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import com.liquidglass.suite.prefs.BooleanPref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** StandBy settings: on by default, plus the last view, clock face, colours and photo frame URIs. */
object StandByPrefs {

    private const val FILE = "standby_prefs"
    private const val KEY_PHOTOS = "photo_uris"

    private var prefs: SharedPreferences? = null

    private val enabledPref = BooleanPref("enabled", true)
    val enabled: StateFlow<Boolean> = enabledPref.state

    /** iOS Night Mode: everything turns dim red in a dark room. */
    private val nightPref = BooleanPref("night_mode", true)
    val nightMode: StateFlow<Boolean> = nightPref.state

    /** 0 = widgets, 1 = clock, 2 = photos, 3 = Now Playing. */
    private val _view = MutableStateFlow(1)
    val view: StateFlow<Int> = _view.asStateFlow()

    private val _face = MutableStateFlow(0)
    val face: StateFlow<Int> = _face.asStateFlow()

    /** Colour per clock face (index into [StandByColours]). */
    private val _colours = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val colours: StateFlow<Map<Int, Int>> = _colours.asStateFlow()

    private val _photos = MutableStateFlow<List<String>>(emptyList())
    val photos: StateFlow<List<String>> = _photos.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        enabledPref.load(store)
        nightPref.load(store)
        _view.value = store.getInt("view", 1)
        _face.value = store.getInt("face", 0)
        _colours.value = (0 until 8).associateWith { store.getInt("colour_$it", -1) }.filterValues { it >= 0 }
        _photos.value = store.getString(KEY_PHOTOS, "")
            .orEmpty()
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    fun setEnabled(value: Boolean) = enabledPref.set(prefs, value)

    fun setNightMode(value: Boolean) = nightPref.set(prefs, value)

    fun setView(value: Int) {
        if (_view.value == value) return
        _view.value = value
        prefs?.edit()?.putInt("view", value)?.apply()
    }

    fun setFace(value: Int) {
        if (_face.value == value) return
        _face.value = value
        prefs?.edit()?.putInt("face", value)?.apply()
    }

    fun setColour(face: Int, colour: Int) {
        _colours.value = _colours.value + (face to colour)
        prefs?.edit()?.putInt("colour_$face", colour)?.apply()
    }

    fun addPhotos(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val resolver = context.applicationContext.contentResolver
        uris.forEach { uri ->
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val merged = (_photos.value + uris.map { it.toString() }).distinct().take(24)
        _photos.value = merged
        prefs?.edit()?.putString(KEY_PHOTOS, merged.joinToString("\n"))?.apply()
    }

    fun clearPhotos() {
        _photos.value = emptyList()
        prefs?.edit()?.remove(KEY_PHOTOS)?.apply()
    }
}
