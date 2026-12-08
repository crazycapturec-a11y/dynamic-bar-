package com.liquidglass.suite.dynamicbar.sources

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import com.liquidglass.suite.dynamicbar.ChargeHold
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
        watts: Int? = null,
        etaText: String? = null,
    ): BatteryDecision {
        if (plugged != 0) {
            val full = status == BatteryManager.BATTERY_STATUS_FULL || percent >= 100
            // Only a wall charger counts as fast; USB ports and wireless pads are slow.
            val fast = plugged == BatteryManager.BATTERY_PLUGGED_AC
            val wireless = plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS
            // Cable in but the phone stopped charging (Protect battery, too warm): On Hold.
            val paused = !full && status == BatteryManager.BATTERY_STATUS_NOT_CHARGING
            return BatteryDecision(
                charging = if (chargingCard) {
                    IslandContent.Charging(
                        percent = percent,
                        fast = fast,
                        full = full,
                        wireless = wireless,
                        paused = paused,
                        watts = if (full || paused) null else watts,
                        etaText = if (full || paused) null else etaText,
                    )
                } else {
                    null
                },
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

    /** Formats [BatteryManager.computeChargeTimeRemaining] ms into a compact human ETA. */
    fun formatChargeEta(ms: Long): String? {
        if (ms <= 0L || ms > 24 * 60 * 60_000L) return null
        val totalMinutes = ((ms + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "~$hours hr $mins min left"
            hours > 0 -> "~$hours hr left"
            else -> "~$mins min left"
        }
    }

    /**
     * Estimates charge power in watts from [BATTERY_PROPERTY_CURRENT_NOW] (uA on most
     * devices, mA on a few) and [EXTRA_VOLTAGE] (mV). Null when invalid or too tiny.
     */
    fun estimateWatts(currentNow: Int, voltageMv: Int): Int? {
        if (voltageMv !in 2_500..25_000 || currentNow == Int.MIN_VALUE) return null
        val mag = abs(currentNow).toFloat()
        if (mag < 100f) return null
        // Android API specifies microamps, though a handful of OEM HALs report milliamps.
        val amps = if (mag >= 20_000f) mag / 1_000_000f else mag / 1_000f
        val watts = (amps * (voltageMv / 1_000f)).roundToInt()
        return watts.takeIf { it in 2..240 }
    }

    /** Subtitle shown on the expanded charging card. */
    fun chargeSubtitle(
        full: Boolean,
        paused: Boolean,
        wireless: Boolean,
        watts: Int?,
        etaText: String?,
    ): String = when {
        full -> "You can unplug"
        paused -> "Paused to protect the battery"
        else -> {
            val parts = buildList {
                if (watts != null) add("${watts}W")
                if (!etaText.isNullOrBlank()) add(etaText)
            }
            if (parts.isNotEmpty()) {
                parts.joinToString(" \u00b7 ")
            } else if (wireless) {
                "On the charging pad"
            } else {
                "Plugged in"
            }
        }
    }
}

/**
 * Plug in → the charging animation shows for a moment ([ChargeHold], 2 s by
 * default) and goes away, like iOS; reaching 100% while plugged in pops up
 * "Fully charged" once for 2 s. "Always" keeps the old card until unplugged.
 * Pure (no Android), so it is unit tested.
 */
internal class ChargePopup(
    /** Clock for the plug-in grace time (elapsedRealtime on the phone, fake in tests). */
    private val now: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val holdMs: () -> Long?,
) {

    sealed interface Act {
        /** Show [card]; hide it again after [hideAfterMs] (null = keep it up). */
        data class Show(val card: IslandContent.Charging, val hideAfterMs: Long?) : Act
        /** Update the card already on screen (percent changed). */
        data class Update(val card: IslandContent.Charging) : Act
        data object Hide : Act
        data object None : Act
    }

    private var session = false
    private var visible = false
    private var fullShown = false
    private var pausedShown = false
    private var sessionStart = 0L

    /**
     * Samsung often says "not charging" for a moment right after the cable goes
     * in. That is not "On Hold": for the first seconds of a plug-in it counts as charging.
     */
    private fun steady(card: IslandContent.Charging): IslandContent.Charging =
        if (card.paused && now() - sessionStart < PAUSE_GRACE_MS) card.copy(paused = false) else card

    /** One battery reading; [reading] is null when unplugged (or charging cards are off). */
    fun read(reading: IslandContent.Charging?, first: Boolean): Act {
        if (reading == null) {
            session = false
            visible = false
            fullShown = false
            pausedShown = false
            return Act.Hide
        }
        val hold = holdMs()
        if (!session) {
            session = true
            sessionStart = now()
            val card = steady(reading)
            fullShown = card.full
            // Already on hold when the island started: no popup for that.
            pausedShown = reading.paused && first
            // Already charging when the island started: no replay (unless "Always").
            if (first && hold != null) return Act.None
            visible = true
            return Act.Show(card, hold)
        }
        val card = steady(reading)
        if (visible) {
            if (card.full) fullShown = true
            if (card.paused) pausedShown = true
            return Act.Update(card)
        }
        if (card.full && !fullShown) {
            fullShown = true
            visible = true
            return Act.Show(card, ChargeHold.FULL_MS)
        }
        // Charging stopped to protect the battery: "Charging On Hold" once, like the iPhone.
        if (card.paused && !pausedShown) {
            pausedShown = true
            visible = true
            return Act.Show(card, ChargeHold.FULL_MS)
        }
        return Act.None
    }

    /** The hide timer fired. */
    fun timeUp(): Act {
        if (!visible) return Act.None
        visible = false
        return Act.Hide
    }

    private companion object {
        /** How long after plugging in a "not charging" reading is ignored. */
        const val PAUSE_GRACE_MS = 15_000L
    }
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
    private val popup = ChargePopup { ChargeHold.millis(IslandPrefs.chargeHold.value) }
    private val hideCharging = Runnable { apply(popup.timeUp()) }

    private fun apply(act: ChargePopup.Act) {
        when (act) {
            is ChargePopup.Act.Show -> {
                main.removeCallbacks(hideCharging)
                // A fresh start time, so the plug-in (or "Fully charged") animation plays.
                IslandController.clearCharging()
                val card = act.card
                IslandController.showCharging(
                    card.percent, card.fast, card.full, act.hideAfterMs ?: 3_000L,
                    card.wireless, card.paused, card.watts, card.etaText,
                )
                act.hideAfterMs?.let { main.postDelayed(hideCharging, it) }
            }
            is ChargePopup.Act.Update -> {
                val card = act.card
                val alertMs = IslandController.chargingAlertMs() ?: 3_000L
                IslandController.showCharging(
                    card.percent, card.fast, card.full, alertMs,
                    card.wireless, card.paused, card.watts, card.etaText,
                )
            }
            ChargePopup.Act.Hide -> {
                main.removeCallbacks(hideCharging)
                IslandController.clearCharging()
            }
            ChargePopup.Act.None -> Unit
        }
    }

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
        main.removeCallbacks(hideCharging)
        popup.read(null, first = false)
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
        val firstReading = wasPlugged == null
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
                main.postDelayed(clearUnplugged, IslandPrefs.systemHoldMs(BatteryRules.UNPLUGGED_PILL_MS))
            }
        } else if (plugged != 0 && wasPlugged == false) {
            // Plugged back in: the charging alert takes over from the pill.
            main.removeCallbacks(clearUnplugged)
            IslandController.clearStatus(StatusKind.Unplugged)
        }
        wasPlugged = plugged != 0

        val bm = appContext?.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val watts = if (plugged != 0 && bm != null) {
            val currentNow = runCatching { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }
                .getOrDefault(0)
            val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            BatteryRules.estimateWatts(currentNow, voltageMv)
        } else {
            null
        }
        val etaText = if (plugged != 0 && bm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { bm.computeChargeTimeRemaining() }.getOrNull()?.let(BatteryRules::formatChargeEta)
        } else {
            null
        }

        val decision = BatteryRules.decide(
            percent = percent,
            plugged = plugged,
            status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1),
            lowWarned = lowWarned,
            chargingCard = IslandPrefs.charging.value,
            lowAlerts = IslandPrefs.batteryAlerts.value,
            watts = watts,
            etaText = etaText,
        )
        val wasWarned = lowWarned
        lowWarned = decision.lowWarned

        apply(popup.read(decision.charging, firstReading))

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
