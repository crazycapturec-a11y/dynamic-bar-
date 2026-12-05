package com.liquidglass.suite

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.IslandService
import com.liquidglass.suite.notify.SummaryScheduler

/**
 * Brings the island back after a reboot or an app update if the user had it
 * switched on. Both broadcasts are allowed to start a foreground service from
 * the background.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                // Alarms do not survive a reboot or an update: set the next summary again.
                SummaryScheduler.reschedule(context)
                IslandPrefs.init(context)
                if (!IslandPrefs.enabled.value) return
                if (!Settings.canDrawOverlays(context)) return
                runCatching { IslandService.start(context) }
            }
        }
    }
}
