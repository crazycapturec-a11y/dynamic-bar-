package com.liquidglass.suite.ui

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.DrawableRes
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.lockscreen.DepthCaptureService
import com.liquidglass.suite.prefs.BooleanPref
import com.liquidglass.suite.prefs.StringPref
import kotlinx.coroutines.flow.StateFlow

/** The round controls a user can add to (or remove from) Control Centre. */
enum class CcTile(val id: String, val label: String, @DrawableRes val icon: Int) {
    Torch("torch", "Torch", R.drawable.ic_cc_torch),
    Timer("timer", "Timer", R.drawable.ic_cc_timer),
    Calculator("calculator", "Calculator", R.drawable.ic_cc_calculator),
    Camera("camera", "Camera", R.drawable.ic_cc_camera),
    Alarm("alarm", "Alarm", R.drawable.ic_cc_alarm),
    LowPower("low_power", "Low Power Mode", R.drawable.ic_cc_battery_bolt),
    Hotspot("hotspot", "Personal Hotspot", R.drawable.ic_cc_hotspot),
    Location("location", "Location", R.drawable.ic_cc_location),
    DarkMode("dark_mode", "Dark Mode", R.drawable.ic_cc_dark),
    Ringer("ringer", "Silent Mode", R.drawable.ic_cc_bell),
    DndHour("dnd_hour", "Do Not Disturb · 1 hour", R.drawable.ic_cc_moon),
    VoiceMemo("voice_memo", "Voice Memos", R.drawable.ic_cc_mic),
    CodeScanner("code_scanner", "Code Scanner", R.drawable.ic_cc_qr),
    ScreenRecord("screen_record", "Screen Recording", R.drawable.ic_cc_screen_record),
    Screenshot("screenshot", "Screenshot", R.drawable.ic_cc_screenshot),
    ;

    companion object {
        fun of(id: String): CcTile? = values().firstOrNull { it.id == id }
    }
}

/** Pure list edits for the Control Centre controls (unit tested). */
object CcLayout {
    private val allDefault = listOf(CcTile.Torch, CcTile.Timer, CcTile.Calculator, CcTile.Camera, CcTile.Screenshot)

    val DEFAULT: List<CcTile> =
        if (com.liquidglass.suite.BuildConfig.PLAY_STORE) allDefault.filterNot { it == CcTile.Screenshot }
        else allDefault

    fun decode(raw: String): List<CcTile> {
        if (raw.isBlank()) return DEFAULT
        return raw.split(',')
            .mapNotNull { CcTile.of(it.trim()) }
            .filterNot { com.liquidglass.suite.BuildConfig.PLAY_STORE && it == CcTile.Screenshot }
            .distinct()
    }

    fun encode(tiles: List<CcTile>): String = tiles.distinct().joinToString(",") { it.id }

    fun add(tiles: List<CcTile>, tile: CcTile): List<CcTile> =
        if (tile in tiles || (com.liquidglass.suite.BuildConfig.PLAY_STORE && tile == CcTile.Screenshot)) tiles
        else tiles + tile

    fun remove(tiles: List<CcTile>, tile: CcTile): List<CcTile> = tiles - tile

    /** Moves [tile] one place towards the start ([by] = -1) or the end (+1). */
    fun move(tiles: List<CcTile>, tile: CcTile, by: Int): List<CcTile> {
        val from = tiles.indexOf(tile)
        if (from < 0) return tiles
        val to = (from + by).coerceIn(0, tiles.lastIndex)
        if (to == from) return tiles
        return tiles.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun missing(tiles: List<CcTile>): List<CcTile> =
        CcTile.values()
            .filterNot { com.liquidglass.suite.BuildConfig.PLAY_STORE && it == CcTile.Screenshot }
            .filter { it !in tiles }
}

/** Control Centre settings: which controls show and the top-right pull handle. */
object ControlCenterPrefs {
    private var prefs: SharedPreferences? = null

    private val tilesPref = StringPref("cc_tiles", "")
    private val handlePref = BooleanPref("cc_handle", true)
    private val musicPref = BooleanPref("cc_music", true)
    private val replacePref = BooleanPref("cc_replace_shade", true)
    private val stripsPref = BooleanPref("cc_show_strips", false)

    /** Pull down from the top-right corner of any screen opens Control Centre. */
    val handle: StateFlow<Boolean> = handlePref.state
    val showMusic: StateFlow<Boolean> = musicPref.state

    /** Whenever Samsung's panel opens anyway (outside the strips too), close it and show ours. */
    val replaceShade: StateFlow<Boolean> = replacePref.state

    /** Test: paint the top-edge strips (red = Control Centre, blue = Notifications). */
    val showStrips: StateFlow<Boolean> = stripsPref.state
    val tilesRaw: StateFlow<String> = tilesPref.state

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences("control_center", Context.MODE_PRIVATE)
        prefs = store
        tilesPref.load(store)
        handlePref.load(store)
        musicPref.load(store)
        replacePref.load(store)
        stripsPref.load(store)
    }

    fun tiles(): List<CcTile> = CcLayout.decode(tilesPref.value)
    fun setTiles(tiles: List<CcTile>) = tilesPref.set(prefs, CcLayout.encode(tiles).ifEmpty { NONE })
    fun setHandle(value: Boolean) = handlePref.set(prefs, value)
    fun setShowMusic(value: Boolean) = musicPref.set(prefs, value)
    fun setReplaceShade(value: Boolean) = replacePref.set(prefs, value)
    fun setShowStrips(value: Boolean) = stripsPref.set(prefs, value)

    /** Stored when the user removes every control, so the defaults do not come back. */
    private const val NONE = "none"
}

/** What each control does and whether it is "on". */
object CcTileActions {

    fun isOn(context: Context, tile: CcTile, state: QuickSettings.State): Boolean = when (tile) {
        CcTile.Torch -> state.torch
        CcTile.LowPower -> runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
        }.getOrDefault(false)
        CcTile.Location -> runCatching {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) manager.isLocationEnabled
            else manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
        CcTile.DarkMode ->
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        CcTile.Ringer -> state.ringerMuted
        CcTile.DndHour -> state.silent
        else -> false
    }

    /**
     * Runs [tile]. Returns true when the panel should close (an app or a
     * settings screen opened).
     */
    fun perform(context: Context, tile: CcTile, state: QuickSettings.State, toast: (String) -> Unit): Boolean = when (tile) {
        CcTile.Torch -> {
            if (QuickSettings.hasTorch(context)) QuickSettings.toggleTorch(context) else toast("This phone has no flashlight")
            false
        }
        CcTile.Timer -> {
            com.liquidglass.suite.dynamicbar.IslandActions.startTimer(context, 5)
            toast("5-minute timer started")
            true
        }
        CcTile.Calculator -> QuickSettings.openCalculator(context).also { if (!it) toast("No calculator app found") }
        CcTile.Camera -> openFirst(
            context,
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        ).also { if (!it) toast("No camera app found") }
        CcTile.Alarm -> openFirst(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))
        CcTile.LowPower -> openFirst(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        CcTile.Hotspot -> openFirst(
            context,
            Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
        )
        CcTile.Location -> openFirst(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        CcTile.DarkMode -> openFirst(context, Intent(Settings.ACTION_DISPLAY_SETTINGS))
        CcTile.Ringer -> {
            QuickSettings.setRingerMuted(context, !state.ringerMuted)
            false
        }
        CcTile.DndHour -> {
            if (state.silent) {
                QuickSettings.setSilent(context, false)
                cancelDndTimer()
            } else if (QuickSettings.setSilent(context, true)) {
                startDndTimer(context.applicationContext)
                toast("Do Not Disturb until ${hourFromNow()}")
            }
            false
        }
        CcTile.VoiceMemo -> openFirst(
            context,
            Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION),
            context.packageManager.getLaunchIntentForPackage("com.sec.android.app.voicenote"),
        ).also { if (!it) toast("No voice recorder app found") }
        CcTile.CodeScanner -> openFirst(
            context,
            context.packageManager.getLaunchIntentForPackage("com.google.ar.lens"),
            Intent("com.google.android.gms.vision.barcode.SCAN"),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        // Control Centre closes first, the island steps aside, then the shot (disabled on Play).
        CcTile.Screenshot -> if (com.liquidglass.suite.BuildConfig.PLAY_STORE) false else com.liquidglass.suite.dynamicbar.IslandScreenshot.take(context, delayMs = 550L)
        CcTile.ScreenRecord -> {
            // Android has no public "start recording" call: open the phone's
            // own Quick Settings, where Screen recorder lives.
            if (DepthCaptureService.openQuickSettings()) {
                toast("Tap Screen recorder")
                true
            } else {
                toast("Turn on the Lidox helper in Accessibility first")
                false
            }
        }
    }

    private fun openFirst(context: Context, vararg intents: Intent?): Boolean {
        for (intent in intents) {
            if (intent == null) continue
            val ok = runCatching {
                context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    /* Do Not Disturb for one hour: the island service keeps the process alive. */

    private val handler = Handler(Looper.getMainLooper())
    private var dndOff: Runnable? = null

    private fun startDndTimer(context: Context) {
        cancelDndTimer()
        val off = Runnable { QuickSettings.setSilent(context, false) }
        dndOff = off
        handler.postDelayed(off, DND_MS)
    }

    private fun cancelDndTimer() {
        dndOff?.let { handler.removeCallbacks(it) }
        dndOff = null
    }

    private fun hourFromNow(): String =
        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(System.currentTimeMillis() + DND_MS))

    private const val DND_MS = 60 * 60 * 1000L
}
