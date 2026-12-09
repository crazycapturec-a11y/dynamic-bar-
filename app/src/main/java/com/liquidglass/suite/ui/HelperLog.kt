package com.liquidglass.suite.ui

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short diary of the two accessibility helpers (connected, stopped, a
 * switch that could not be found) plus Android's own record of why the app
 * last stopped. Shown in Settings → Control Centre → Helper report, with Copy,
 * so a problem on the phone can be sent to the developer.
 */
object HelperLog {

    private const val PREFS = "helper_log"
    private const val KEY = "lines"
    private const val MAX_LINES = 30

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "") ?: ""
        _lines.value = saved.split('\n').filter { it.isNotBlank() }
    }

    /** Adds one line, saved at once (the process may be about to stop). */
    fun note(context: Context, text: String) {
        runCatching {
            load(context)
            val stamp = SimpleDateFormat("d MMM HH:mm:ss", Locale.US).format(Date())
            val next = (_lines.value + "$stamp  ${text.replace('\n', ' ')}").takeLast(MAX_LINES)
            _lines.value = next
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, next.joinToString("\n")).commit()
        }
    }

    fun clear(context: Context) {
        _lines.value = emptyList()
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }

    /** Everything, as text to copy: status, the diary and the last app stops. */
    fun report(context: Context): String {
        load(context)
        val out = StringBuilder()
        out.append("Lidox helper report\n")
        out.append("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}\n")
        out.append("App ${com.liquidglass.suite.BuildConfig.VERSION_NAME} (${com.liquidglass.suite.BuildConfig.VERSION_CODE})\n")
        out.append("Depth helper: ${DepthCaptureService.status(context)}")
        out.append("  (switched on: ${DepthCaptureService.isEnabled(context)}, bound: ${DepthCaptureService.isRunning})\n")
        if (!com.liquidglass.suite.BuildConfig.PLAY_STORE) {
            out.append("Switches helper: ${SwitchService.status(context)}")
            out.append("  (switched on: ${SwitchService.isEnabled(context)}, bound: ${SwitchService.instance != null})\n")
        }
        out.append("Top-edge strips: ${EdgeStrips.stripsCount} of 2\n")
        out.append("Island: ${com.liquidglass.suite.dynamicbar.IslandController.blinksLastMinute()} show/hide changes in the last minute\n")
        if (!com.liquidglass.suite.BuildConfig.PLAY_STORE) {
            out.append("Auto repair: ${HelperRepair.possible(context)}\n")
        }
        out.append("Game Mode: ${com.liquidglass.suite.dynamicbar.GameMode.describe(context)}\n")
        out.append("\n").append(com.liquidglass.suite.dynamicbar.IslandMotionLog.report())
        out.append("\nDiary:\n")
        if (_lines.value.isEmpty()) out.append("  (empty)\n")
        _lines.value.forEach { out.append("  ").append(it).append('\n') }
        val crash = com.liquidglass.suite.CrashShield.last.value
        if (crash.isNotEmpty()) out.append("\nLast problem:\n").append(crash).append('\n')
        out.append("\nLast app stops (Android):\n")
        out.append(exits(context))
        return out.toString()
    }

    private fun exits(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return "  (needs Android 11)\n"
        return runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val list = manager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
            if (list.isEmpty()) return "  (none)\n"
            val format = SimpleDateFormat("d MMM HH:mm:ss", Locale.US)
            list.joinToString("") { info ->
                "  ${format.format(Date(info.timestamp))}  ${reason(info.reason)}" +
                    (info.description?.let { " \u2014 ${it.take(300)}" } ?: "") + "\n"
            }
        }.getOrElse { "  (could not read: ${it.javaClass.simpleName})\n" }
    }

    private fun reason(code: Int): String = when (code) {
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_ANR -> "not responding"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "stopped by user / update"
        ApplicationExitInfo.REASON_USER_STOPPED -> "force stopped"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "too much battery/CPU"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission changed"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dependency died"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by system"
        ApplicationExitInfo.REASON_EXIT_SELF -> "exited"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "start failed"
        ApplicationExitInfo.REASON_OTHER -> "other"
        16 -> "app updated"
        else -> "reason $code"
    }
}
