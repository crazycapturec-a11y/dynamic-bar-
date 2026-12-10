package com.liquidglass.suite.dynamicbar

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import com.liquidglass.suite.ui.HelperLog
import com.liquidglass.suite.ui.HelperRepair
import com.liquidglass.suite.ui.OurHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Game Mode: while a game is in front, Lidox's two accessibility helpers get
 * out of the way, and 5 seconds after you leave the game they come back.
 *
 *  - **Off** (with the one-time PC permission, WRITE_SECURE_SETTINGS): the
 *    helpers are really switched off in Android's list, so games that look for
 *    Accessibility apps do not see them, and switched back on afterwards.
 *  - **Pause** (without it): Android does not let an app switch its helper back
 *    on, so the helpers stay on but do nothing (no top-edge strips, no
 *    swipes, no panel catching) until the game is left.
 *
 * Which app is in front comes from Usage access (works while the helpers are
 * off) or, without it, from the helper's own window events.
 */
object GameMode {

    enum class State { Idle, Paused, Off }

    private const val FILE = "game_mode"
    private const val KEY_ON = "on"
    private const val KEY_ADDED = "added"
    private const val KEY_REMOVED = "removed"
    private const val KEY_TURNED_OFF = "turned_off"
    private const val KEY_TOAST = "toast"

    /** How long out of the game before the helpers come back (the user's 5 s). */
    const val BACK_AFTER_MS = 5_000L
    /** In a game (or 5 s after one) the app has to react quickly. */
    private const val POLL_MS = 1_000L
    /**
     * Otherwise there is nothing to react to, so the check idles: the old
     * 1-second loop ran for the whole life of the island, which kept the main
     * thread and Usage access busy on an overlay that is always on.
     */
    private const val IDLE_POLL_MS = 5_000L

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null
    private val main = Handler(Looper.getMainLooper())

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _added = MutableStateFlow<Set<String>>(emptySet())
    /** Apps the user added as games. */
    val added: StateFlow<Set<String>> = _added.asStateFlow()

    private val _removed = MutableStateFlow<Set<String>>(emptySet())
    /** Play Store games the user said are not games. */
    val removed: StateFlow<Set<String>> = _removed.asStateFlow()

    private val _toasts = MutableStateFlow(true)
    /** A short "Helper off / back on" message. */
    val toasts: StateFlow<Boolean> = _toasts.asStateFlow()

    private val _state = MutableStateFlow(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _game = MutableStateFlow<String?>(null)
    /** The game in front right now (or the one just left, until the helpers are back). */
    val game: StateFlow<String?> = _game.asStateFlow()

    /** True while the helpers must do nothing (Pause mode). */
    val paused: Boolean get() = _state.value == State.Paused

    private var running = false
    private var lastForeground: String? = null
    private var leftAt = 0L
    private val gameCache = HashMap<String, Boolean>()

    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        appContext = app
        val p = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        _enabled.value = p.getBoolean(KEY_ON, true)
        _added.value = p.getStringSet(KEY_ADDED, emptySet()).orEmpty().toSet()
        _removed.value = p.getStringSet(KEY_REMOVED, emptySet()).orEmpty().toSet()
        _toasts.value = p.getBoolean(KEY_TOAST, true)
    }

    fun setEnabled(context: Context, on: Boolean) {
        init(context)
        _enabled.value = on
        prefs?.edit()?.putBoolean(KEY_ON, on)?.apply()
        if (!on) leaveGame(force = true)
    }

    fun setToasts(context: Context, on: Boolean) {
        init(context)
        _toasts.value = on
        prefs?.edit()?.putBoolean(KEY_TOAST, on)?.apply()
    }

    /** The user's own choice for [packageName]: true = a game, false = not a game. */
    fun setGame(context: Context, packageName: String, isGame: Boolean) {
        init(context)
        val auto = autoGame(context, packageName)
        _added.value = if (isGame && !auto) _added.value + packageName else _added.value - packageName
        _removed.value = if (!isGame && auto) _removed.value + packageName else _removed.value - packageName
        prefs?.edit()
            ?.putStringSet(KEY_ADDED, _added.value)
            ?.putStringSet(KEY_REMOVED, _removed.value)
            ?.apply()
    }

    fun isGame(context: Context, packageName: String): Boolean = GameRules.isGame(
        packageName = packageName,
        ownPackage = context.packageName,
        autoGame = autoGame(context, packageName),
        added = _added.value,
        removed = _removed.value,
    )

    /** Play Store category "Game" (or the old "is a game" flag). */
    fun autoGame(context: Context, packageName: String): Boolean = gameCache.getOrPut(packageName) {
        runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            @Suppress("DEPRECATION")
            info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        }.getOrDefault(false)
    }

    /** Every launchable app, games first, for the Settings list. */
    fun launchableApps(context: Context): List<Pair<String, String>> = runCatching {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != context.packageName }
            .distinctBy { it.first }
            .sortedWith(compareBy({ !isGame(context, it.first) }, { it.second.lowercase() }))
    }.getOrDefault(emptyList())

    /** Usage access: which app is in front, even while the helpers are off (not used on Play). */
    fun hasUsageAccess(context: Context): Boolean {
        if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return false
        return runCatching {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun openUsageAccess(context: Context) {
        if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return
        runCatching {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Real off / on is possible (PC permission + Usage access to see the game end). */
    fun canSwitchOff(context: Context): Boolean = HelperRepair.possible(context) && hasUsageAccess(context)

    // ------------------------------------------------------------------ engine

    fun start(context: Context) {
        init(context)
        if (running) return
        running = true
        // Lidox stopped (or the phone restarted) during a game: put the helpers back.
        restoreLeftovers()
        main.post(poll)
    }

    fun stop() {
        running = false
        main.removeCallbacks(poll)
        leaveGame(force = true)
    }

    /** The helper saw a new window in front (used when there is no Usage access). */
    fun onWindow(context: Context, packageName: String) {
        init(context)
        if (hasUsageAccess(context)) return
        onForeground(packageName)
    }

    private val poll = object : Runnable {
        override fun run() {
            if (!running) return
            runCatching { tick() }
            // Slow down whenever no game is involved; speed up while one is.
            main.postDelayed(this, if (_state.value == State.Idle) IDLE_POLL_MS else POLL_MS)
        }
    }

    private fun tick() {
        val context = appContext ?: return
        if (!_enabled.value) return
        if (hasUsageAccess(context)) {
            val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (power?.isInteractive == false) return
            usageForeground(context)?.let { onForeground(it) }
        }
        // Out of the game long enough: the helpers come back.
        if (_state.value != State.Idle && lastForeground?.let { isGame(context, it) } != true) {
            if (leftAt == 0L) leftAt = SystemClock.elapsedRealtime()
            if (SystemClock.elapsedRealtime() - leftAt >= BACK_AFTER_MS) leaveGame(force = false)
        }
    }

    private var lastQuery = 0L

    /** Newest "app came to the front" event from Usage access. */
    private fun usageForeground(context: Context): String? {
        val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val from = if (lastQuery == 0L) now - 60_000L else lastQuery - 2_000L
        lastQuery = now
        val events = usage.queryEvents(from, now)
        val event = UsageEvents.Event()
        var newest: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            @Suppress("DEPRECATION")
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) newest = event.packageName
        }
        return newest
    }

    private fun onForeground(packageName: String) {
        val context = appContext ?: return
        if (!_enabled.value) return
        // The notification shade, the keyboard, our own panels over a game: still in the game.
        if (GameRules.passesThrough(packageName, keyboards(context))) return
        if (packageName == lastForeground) return
        lastForeground = packageName
        if (isGame(context, packageName)) {
            leftAt = 0L
            enterGame(packageName)
        } else if (_state.value != State.Idle) {
            leftAt = SystemClock.elapsedRealtime()
        }
    }

    private fun keyboards(context: Context): Set<String> = runCatching {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
            ?.split(':')?.map { it.substringBefore('/') }?.toSet()
    }.getOrNull().orEmpty()

    private fun enterGame(packageName: String) {
        val context = appContext ?: return
        _game.value = packageName
        if (_state.value != State.Idle) return
        if (canSwitchOff(context)) {
            val off = OurHelper.values().filter { HelperRepair.enabled(context, it) }
            prefs?.edit()?.putStringSet(KEY_TURNED_OFF, off.map { it.name }.toSet())?.commit()
            off.forEach { HelperRepair.setEnabled(context, it, false) }
            _state.value = State.Off
            HelperLog.note(context, "Game Mode: helpers off for $packageName (${off.joinToString { it.title }})")
            toast(context, "Game Mode: Lidox helper off")
        } else {
            _state.value = State.Paused
            com.liquidglass.suite.ui.EdgeStrips.refresh()
            HelperLog.note(context, "Game Mode: helpers paused for $packageName")
            toast(context, "Game Mode: Lidox helper paused")
        }
    }

    private fun leaveGame(force: Boolean) {
        val context = appContext ?: return
        val was = _state.value
        if (was == State.Idle) {
            _game.value = null
            return
        }
        _state.value = State.Idle
        _game.value = null
        leftAt = 0L
        if (was == State.Off) {
            restoreLeftovers()
        } else {
            com.liquidglass.suite.ui.EdgeStrips.refresh()
        }
        HelperLog.note(context, "Game Mode: helpers back" + if (force) " (Game Mode stopped)" else "")
        if (!force) toast(context, "Lidox helper back on")
    }

    /** Switches back on every helper Game Mode switched off. */
    private fun restoreLeftovers() {
        val context = appContext ?: return
        val names = prefs?.getStringSet(KEY_TURNED_OFF, emptySet()).orEmpty()
        if (names.isEmpty()) return
        names.mapNotNull { name -> OurHelper.values().firstOrNull { it.name == name } }
            .forEach { HelperRepair.setEnabled(context, it, true) }
        prefs?.edit()?.remove(KEY_TURNED_OFF)?.commit()
    }

    private fun toast(context: Context, text: String) {
        if (!_toasts.value) return
        main.post { runCatching { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() } }
    }

    /** Short status line for Settings and the helper report. */
    fun describe(context: Context): String = when (_state.value) {
        State.Off -> "Helpers off: ${label(context, _game.value)}"
        State.Paused -> "Helpers paused: ${label(context, _game.value)}"
        State.Idle -> if (!_enabled.value) "Off" else if (canSwitchOff(context)) "Ready (real off/on)" else "Ready (pause only)"
    }

    fun label(context: Context, packageName: String?): String {
        packageName ?: return "a game"
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }
}

/** Pure Game Mode rules (unit tested). */
internal object GameRules {

    private val PassThrough = setOf("com.android.systemui", "android", "com.samsung.android.game.gametools", "com.samsung.android.game.gos")

    fun isGame(packageName: String, ownPackage: String, autoGame: Boolean, added: Set<String>, removed: Set<String>): Boolean =
        when {
            packageName == ownPackage -> false
            packageName in added -> true
            packageName in removed -> false
            else -> autoGame
        }

    /** Windows that show over a game without leaving it (shade, keyboard, Game Booster panel). */
    fun passesThrough(packageName: String, keyboards: Set<String>): Boolean =
        packageName in PassThrough || packageName in keyboards
}
