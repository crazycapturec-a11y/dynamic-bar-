package com.liquidglass.suite.ui

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Turns a helper off and on again in Android's own list, for the case Android
 * leaves at: the switch shows ON but the helper is not running (it does that
 * after an error or an update), which used to need a trip to Accessibility
 * settings.
 *
 * Android only lets an app write that list with the secure settings permission,
 * granted once over USB (see Settings → Lock screen). Without it nothing is
 * touched and [possible] is false.
 */
object HelperRepair {

    fun possible(context: Context): Boolean = runCatching {
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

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

    private fun same(flattened: String, ours: ComponentName): Boolean {
        val other = ComponentName.unflattenFromString(flattened.trim()) ?: return false
        return other.packageName == ours.packageName && other.className == ours.className
    }
}
