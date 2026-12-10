package com.liquidglass.suite.lockscreen

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.liquidglass.suite.prefs.StringSetPref
import kotlinx.coroutines.flow.StateFlow

/** One piece of Android UI that duplicates Liquid Glass. */
enum class ClutterItem(val title: String, val hint: String) {
    Clock(
        "Android lock screen clock",
        "Lock screen \u2192 Clock style: pick the thinnest clock and set its colour fully transparent.",
    ),
    Shortcuts(
        "Android lock screen shortcuts",
        "Lock screen \u2192 Shortcuts: turn them off. Lidox has its own torch and camera.",
    ),
    LockNotifications(
        "Lock screen notifications",
        "Notifications \u2192 Lock screen notifications: switch off or show icons only. Lidox shows them instead.",
    ),
    StatusIcons(
        "Notification icons in status bar",
        "Notifications \u2192 Advanced settings \u2192 Show notification icons: None.",
    ),
    NowBar(
        "Music in Now bar",
        "Lock screen \u2192 Now bar: turn off Media. The Lidox player shows it instead.",
    ),
}

/**
 * Android does not let an app switch these off itself, so each one opens the
 * right Settings screen with a hint. Where the setting can be read, its real
 * state is shown; otherwise the user confirms when they come back.
 */
object Clutter {

    private const val FILE = "clutter"
    private const val HEADS_UP = "heads_up_notifications_enabled"

    private var prefs: SharedPreferences? = null
    private val confirmedPref = StringSetPref("confirmed")

    val confirmed: StateFlow<Set<String>> = confirmedPref.state

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        confirmedPref.load(store)
    }

    /** True / false when Android reports the setting, null when it cannot be read. */
    fun detected(context: Context, item: ClutterItem): Boolean? = when (item) {
        ClutterItem.LockNotifications -> runCatching {
            Settings.Secure.getInt(context.contentResolver, "lock_screen_show_notifications") == 0
        }.getOrNull()
        else -> null
    }

    fun isHidden(context: Context, item: ClutterItem, confirmed: Set<String>): Boolean =
        detected(context, item) ?: (item.name in confirmed)

    fun confirm(item: ClutterItem, hidden: Boolean) {
        val next = if (hidden) confirmed.value + item.name else confirmed.value - item.name
        confirmedPref.set(prefs, next)
    }

    fun resetAll() = confirmedPref.set(prefs, emptySet())

    /** Opens the Settings screen for [item] and shows its hint. */
    fun open(context: Context, item: ClutterItem) {
        val candidates = when (item) {
            ClutterItem.Clock, ClutterItem.Shortcuts, ClutterItem.NowBar -> listOf(
                Intent().setClassName("com.android.settings", "com.android.settings.Settings\$LockscreenSettingsActivity"),
                Intent("com.samsung.settings.LOCKSCREEN_SETTINGS"),
                Intent(Settings.ACTION_SECURITY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )
            ClutterItem.LockNotifications, ClutterItem.StatusIcons -> listOf(
                Intent("android.settings.NOTIFICATION_SETTINGS"),
                Intent().setClassName("com.android.settings", "com.android.settings.Settings\$ConfigureNotificationSettingsActivity"),
                Intent(Settings.ACTION_SETTINGS),
            )
        }
        val opened = candidates.any { intent ->
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        if (opened) Toast.makeText(context, item.hint, Toast.LENGTH_LONG).show()
    }

    /* ---------------- Heads-up notifications ---------------- */

    /** Granted once over USB: adb shell pm grant <package> android.permission.WRITE_SECURE_SETTINGS */
    fun canHideHeadsUp(context: Context): Boolean =
        !com.liquidglass.suite.BuildConfig.PLAY_STORE &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun headsUpHidden(context: Context): Boolean = runCatching {
        Settings.Global.getInt(context.contentResolver, HEADS_UP, 1) == 0
    }.getOrDefault(false)

    fun setHeadsUpHidden(context: Context, hidden: Boolean): Boolean {
        if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return false
        return runCatching {
            Settings.Global.putInt(context.contentResolver, HEADS_UP, if (hidden) 0 else 1)
        }.getOrDefault(false)
    }

    fun adbCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
}
