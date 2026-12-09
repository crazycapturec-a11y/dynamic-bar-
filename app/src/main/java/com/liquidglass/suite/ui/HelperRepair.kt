package com.liquidglass.suite.ui

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One of the app's two accessibility helpers. */
enum class OurHelper(
    /** Short name for the diary and toasts. */
    val title: String,
    /** What the switch is called in Android's Accessibility list. */
    val switchName: String,
    val service: Class<out AccessibilityService>,
) {
    Depth("Depth helper", "Lidox lock screen depth", DepthCaptureService::class.java),
    Switches("Switches helper", "Lidox Control Centre switches", SwitchService::class.java),
}

/**
 * Turns a helper off and on again in Android's own list, for the case Android
 * leaves it at: the switch shows ON but the helper is not running (it does
 * that after an error or an update), which used to need a trip to Accessibility
 * settings. Both helpers are handled the same way, and [repairStopped] puts
 * every one that is stuck back at once.
 *
 * Android only lets an app write that list with the secure settings permission,
 * granted once over USB (see Settings → Lock screen). Without it nothing is
 * touched and [possible] is false.
 */
object HelperRepair {

    fun possible(context: Context): Boolean = !com.liquidglass.suite.BuildConfig.PLAY_STORE && runCatching {
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** Helpers Android shows as ON but which are not running. */
    fun stopped(context: Context): List<OurHelper> =
        OurHelper.values()
            .filter { !(com.liquidglass.suite.BuildConfig.PLAY_STORE && it == OurHelper.Switches) }
            .filter { enabled(context, it.service) && !bound(it) }

    fun isStopped(context: Context, helper: OurHelper): Boolean =
        enabled(context, helper.service) && !bound(helper)

    /** Whether Android has [helper] switched on (bound or not). */
    fun enabled(context: Context, helper: OurHelper): Boolean = enabled(context, helper.service)

    /** Puts one helper back. False when Android does not allow it or refused. */
    suspend fun repair(context: Context, helper: OurHelper): Boolean {
        val fixed = bounce(context, helper.service)
        HelperLog.note(
            context,
            "${helper.title}: " + if (fixed) "put back by the app" else "could not be put back",
        )
        return fixed
    }

    /** Every helper that is switched on but not running, put back one after another. */
    suspend fun repairStopped(context: Context): List<Pair<OurHelper, Boolean>> =
        stopped(context).map { it to repair(context, it) }

    private fun bound(helper: OurHelper): Boolean = when (helper) {
        OurHelper.Depth -> DepthCaptureService.isRunning
        OurHelper.Switches -> SwitchService.instance != null
    }

    private fun enabled(context: Context, service: Class<out AccessibilityService>): Boolean {
        val ours = ComponentName(context, service)
        val list = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull() ?: return false
        return list.split(':').any { same(it, ours) }
    }

    /** Off, then on again. True when Android now has it switched back on. */
    suspend fun bounce(context: Context, service: Class<out AccessibilityService>): Boolean =
        withContext(Dispatchers.IO) {
            if (!possible(context)) return@withContext false
            runCatching {
                val ours = ComponentName(context, service)
                val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                val current = Settings.Secure.getString(context.contentResolver, key).orEmpty()
                val entries = current.split(':').filter { it.isNotBlank() }
                if (entries.none { same(it, ours) }) return@withContext false
                // Remove ours, let Android notice, then add it back. Other apps'
                // helpers are copied across untouched.
                val without = entries.filterNot { same(it, ours) }
                Settings.Secure.putString(context.contentResolver, key, without.joinToString(":"))
                delay(500L)
                Settings.Secure.putString(
                    context.contentResolver,
                    key,
                    (without + ours.flattenToString()).joinToString(":"),
                )
                val now = Settings.Secure.getString(context.contentResolver, key).orEmpty()
                now.split(':').any { same(it, ours) }
            }.getOrDefault(false)
        }

    /**
     * Game Mode: switches [helper] off or back on in Android's list. Needs the
     * secure settings permission; other apps' helpers are copied across untouched.
     */
    fun setEnabled(context: Context, helper: OurHelper, on: Boolean): Boolean {
        if (!possible(context)) return false
        return runCatching {
            val ours = ComponentName(context, helper.service)
            val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            val current = Settings.Secure.getString(context.contentResolver, key).orEmpty()
            val entries = current.split(':').filter { it.isNotBlank() }
            val without = entries.filterNot { same(it, ours) }
            val next = if (on) without + ours.flattenToString() else without
            Settings.Secure.putString(context.contentResolver, key, next.joinToString(":"))
            if (on) Settings.Secure.putString(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, "1")
            true
        }.getOrDefault(false)
    }

    private fun same(flattened: String, ours: ComponentName): Boolean {
        val other = ComponentName.unflattenFromString(flattened.trim()) ?: return false
        return other.packageName == ours.packageName && other.className == ours.className
    }
}
