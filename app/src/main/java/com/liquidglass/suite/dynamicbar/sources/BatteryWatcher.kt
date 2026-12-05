package com.liquidglass.suite.dynamicbar.sources

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.ui.graphics.Color
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.StatusAction
import com.liquidglass.suite.dynamicbar.StatusKind

/**
 * Battery pills: the charging card stays while the cable is in (and turns into
 * "Full" at 100%), and a low-battery warning survives until you plug in or
 * dismiss it.
 */
object BatteryWatcher {

    private const val LOW_THRESHOLD = 15
    private const val RESET_THRESHOLD = 20
    private val Red = Color(0xFFFF453A)

    private var receiver: BroadcastReceiver? = null

    @Volatile
    private var lowWarned = false

    fun start(context: Context) {
        if (receiver != null) return

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

        // Sticky read so launching the app while charging still shows the card.
        runCatching {
            context.registerReceiver(null, filter)?.let { read(it) }
        }

        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent != null) read(intent)
            }
        }
        context.registerReceiver(r, filter)
        receiver = r
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        IslandController.clearStatus(StatusKind.LowBattery)
        lowWarned = false
    }

    /** Called when the warning pill's Dismiss button is tapped. */
    fun dismissLowBattery() {
        lowWarned = true
        IslandController.clearStatus(StatusKind.LowBattery)
    }

    private fun read(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return

        val percent = (level * 100f / scale).toInt().coerceIn(0, 100)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = plugged != 0
        val full = charging &&
            (status == BatteryManager.BATTERY_STATUS_FULL || percent >= 100)

        // AC and USB both mean a real charger; DC is a slow car / OTG feed.
        val fast = plugged == BatteryManager.BATTERY_PLUGGED_AC ||
            plugged == BatteryManager.BATTERY_PLUGGED_USB

        if (charging) {
            lowWarned = false
            if (IslandPrefs.charging.value) {
                IslandController.showCharging(percent, fast, full)
            } else {
                IslandController.clearCharging()
            }
            IslandController.clearStatus(StatusKind.LowBattery)
            return
        }

        IslandController.clearCharging()

        if (!IslandPrefs.batteryAlerts.value) {
            IslandController.clearStatus(StatusKind.LowBattery)
            return
        }

        if (percent in 1..LOW_THRESHOLD) {
            if (!lowWarned) {
                IslandController.showStatus(
                    IslandContent.Status(
                        kind = StatusKind.LowBattery,
                        title = "Battery low",
                        detail = "$percent% left \u2014 plug in soon",
                        accent = Red,
                        action = StatusAction.Dismiss,
                    )
                )
                lowWarned = true
            }
        } else {
            if (percent > RESET_THRESHOLD) lowWarned = false
            IslandController.clearStatus(StatusKind.LowBattery)
        }
    }
}
