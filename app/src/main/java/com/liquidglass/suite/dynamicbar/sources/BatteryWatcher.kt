package com.liquidglass.suite.dynamicbar.sources

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs

/** Turns plugging the charger in into a short charging card on the island. */
object BatteryWatcher {

    private const val CARD_MS = 5_000L

    private var receiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())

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
        handler.removeCallbacksAndMessages(null)
    }

    private fun read(intent: Intent) {
        if (!IslandPrefs.charging.value) return

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        if (plugged == 0 || level < 0 || scale <= 0) return

        val percent = (level * 100f / scale).toInt().coerceIn(0, 100)
        val fast = plugged == BatteryManager.BATTERY_PLUGGED_AC ||
            plugged == BatteryManager.BATTERY_PLUGGED_USB

        IslandController.showCharging(percent, fast)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ IslandController.clearCharging() }, CARD_MS)
    }
}
