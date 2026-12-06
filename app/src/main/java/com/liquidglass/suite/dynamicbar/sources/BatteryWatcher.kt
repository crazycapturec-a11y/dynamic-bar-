package com.liquidglass.suite.dynamicbar.sources

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.StatusAction
import com.liquidglass.suite.dynamicbar.StatusKind

/** What the island should show for one battery reading. Pure, so it is unit tested. */
internal data class BatteryDecision(
    /** Non-null when the charging card should be up. */
    val charging: IslandContent.Charging?,
    /** True when the low-battery pill should be (or stay) shown. */
    val showLow: Boolean,
    /** The new "already warned" latch value. */
    val lowWarned: Boolean,
)

internal object BatteryRules {
    const val LOW_THRESHOLD = 15
    const val RESET_THRESHOLD = 20

    fun percent(level: Int, scale: Int): Int? {
        if (level < 0 || scale <= 0) return null
        return (level * 100f / scale).toInt().coerceIn(0, 100)
    }

    /**
     * @param plugged BatteryManager.EXTRA_PLUGGED (0 = on battery).
     * @param status BatteryManager.EXTRA_STATUS.
     * @param lowWarned whether the low pill was already shown (or dismissed) in this discharge.
     */
    fun decide(
        percent: Int,
        plugged: Int,
        status: Int,
        lowWarned: Boolean,
        chargingCard: Boolean,
        lowAlerts: Boolean,
    ): BatteryDecision {
        if (plugged != 0) {
            val full = status == BatteryManager.BATTERY_STATUS_FULL || percent >= 100
            // Only a wall charger counts as fast; USB ports and wireless pads are slow.
            val fast = plugged == BatteryManager.BATTERY_PLUGGED_AC
            return BatteryDecision(
                charging = if (chargingCard) IslandContent.Charging(percent, fast, full) else null,
                showLow = false,
                lowWarned = false,
            )
        }
        if (!lowAlerts) return BatteryDecision(null, showLow = false, lowWarned = lowWarned)

        if (percent in 1..LOW_THRESHOLD) {
            // Show once per discharge; after that the pill stays until dismissed or plugged in.
            return BatteryDecision(null, showLow = !lowWarned, lowWarned = true)
        }
        val reset = if (percent > RESET_THRESHOLD) false else lowWarned
        return BatteryDecision(null, showLow = false, lowWarned = reset)
    }

    /**
     * True when this reading is the cable coming out: plugged before, not now.
     * The first reading ([wasPlugged] null, e.g. the app starting) never counts.
     */
    fun unplugged(wasPlugged: Boolean?, pluggedNow: Boolean): Boolean = wasPlugged == true && !pluggedNow

    /**
     * Samsung can report the cable as still in for a moment after it is pulled
     * out. A plugged reading this soon after an unplug waits for a second look,
     * so it does not bring the charging card (and its animation) back.
     */
    fun settling(pluggedNow: Boolean, msSinceUnplug: Long): Boolean =
        pluggedNow && msSinceUnplug in 0 until UNPLUG_SETTLE_MS

    const val UNPLUG_SETTLE_MS = 1_500L
    const val UNPLUGGED_PILL_MS = 3_200L
}

/**
 * Battery pills: the charging card stays while the cable is in (and turns into
 * "Full" at 100%), pulling the cable out shows a short "Unplugged" pill, and a
 * low-battery warning survives until you plug in or dismiss it.
 */
object BatteryWatcher {

    private val Red = Color(0xFFFF453A)

    private var receiver: BroadcastReceiver? = null
    private var lastIntent: Intent? = null

    @Volatile
    private var lowWarned = false

    /** Whether the last reading was plugged in; null before the first reading. */
    private var wasPlugged: Boolean? = null
    private var unpluggedAt = -1L
    private val main = Handler(Looper.getMainLooper())
    private val clearUnplugged = Runnable { IslandController.clearStatus(StatusKind.Unplugged) }
    private var appContext: Context? = null

    /** A fresh sticky read: the last broadcast may be the stale "still plugged" one. */
    private val recheck = Runnable {
        val ctx = appContext ?: return@Runnable
        runCatching { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
            .getOrNull()?.let { read(it) }
    }

    fun start(context: Context) {
        if (receiver != null) return
        appContext = context.applicationContext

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
        lastIntent = null
        wasPlugged = null
        unpluggedAt = -1L
        main.removeCallbacks(clearUnplugged)
        main.removeCallbacks(recheck)
        IslandController.clearStatus(StatusKind.Unplugged)
        IslandController.clearStatus(StatusKind.LowBattery)
        IslandController.clearCharging()
        lowWarned = false
    }

    /** Re-applies the last reading, e.g. right after a switch in Settings changes. */
    fun reapply() {
        lastIntent?.let { read(it) }
    }

    /** Called when the warning pill's Dismiss button is tapped. */
    fun dismissLowBattery() {
        lowWarned = true
        IslandController.clearStatus(StatusKind.LowBattery)
    }

    private fun read(intent: Intent) {
        val percent = BatteryRules.percent(
            intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
            intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100),
        ) ?: return

        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val now = SystemClock.elapsedRealtime()
        val sinceUnplug = if (unpluggedAt < 0) -1L else now - unpluggedAt
        if (BatteryRules.settling(plugged != 0, sinceUnplug)) {
            // Look again once the reading has settled; a real re-plug shows then.
            main.removeCallbacks(recheck)
            main.postDelayed(recheck, BatteryRules.UNPLUG_SETTLE_MS - sinceUnplug + 50L)
            return
        }
        lastIntent = intent
        if (BatteryRules.unplugged(wasPlugged, plugged != 0)) {
            unpluggedAt = now
            if (IslandPrefs.charging.value) {
                IslandController.showStatus(
                    IslandContent.Status(
                        kind = StatusKind.Unplugged,
                        title = "Charger unplugged",
                        detail = "$percent%",
                        accent = Color.White,
                    )
                )
                main.removeCallbacks(clearUnplugged)
                main.postDelayed(clearUnplugged, BatteryRules.UNPLUGGED_PILL_MS)
            }
        } else if (plugged != 0 && wasPlugged == false) {
            // Plugged back in: the charging alert takes over from the pill.
            main.removeCallbacks(clearUnplugged)
            IslandController.clearStatus(StatusKind.Unplugged)
        }
        wasPlugged = plugged != 0

        val decision = BatteryRules.decide(
            percent = percent,
            plugged = plugged,
            status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1),
            lowWarned = lowWarned,
            chargingCard = IslandPrefs.charging.value,
            lowAlerts = IslandPrefs.batteryAlerts.value,
        )
        val wasWarned = lowWarned
        lowWarned = decision.lowWarned

        val card = decision.charging
        if (card != null) {
            IslandController.showCharging(card.percent, card.fast, card.full)
        } else {
            IslandController.clearCharging()
        }

        when {
            decision.showLow -> IslandController.showStatus(
                IslandContent.Status(
                    kind = StatusKind.LowBattery,
                    title = "Battery low",
                    detail = "$percent% left \u2014 plug in soon",
                    accent = Red,
                    action = StatusAction.Dismiss,
                )
            )
            // Leave a pill that is already up alone while we stay in the low band.
            wasWarned && decision.lowWarned && percent in 1..BatteryRules.LOW_THRESHOLD &&
                IslandPrefs.batteryAlerts.value -> Unit
            else -> IslandController.clearStatus(StatusKind.LowBattery)
        }
    }
}
