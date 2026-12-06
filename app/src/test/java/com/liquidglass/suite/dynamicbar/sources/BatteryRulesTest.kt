package com.liquidglass.suite.dynamicbar.sources

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryRulesTest {

    private fun decide(
        percent: Int,
        plugged: Int = 0,
        status: Int = BatteryManager.BATTERY_STATUS_DISCHARGING,
        lowWarned: Boolean = false,
        chargingCard: Boolean = true,
        lowAlerts: Boolean = true,
    ) = BatteryRules.decide(percent, plugged, status, lowWarned, chargingCard, lowAlerts)

    @Test
    fun `percent is scaled and clamped`() {
        assertEquals(50, BatteryRules.percent(level = 50, scale = 100))
        assertEquals(50, BatteryRules.percent(level = 1, scale = 2))
        assertEquals(100, BatteryRules.percent(level = 120, scale = 100))
        assertNull(BatteryRules.percent(level = -1, scale = 100))
        assertNull(BatteryRules.percent(level = 10, scale = 0))
    }

    @Test
    fun `wall charger shows a fast charging card`() {
        val d = decide(percent = 40, plugged = BatteryManager.BATTERY_PLUGGED_AC)
        assertEquals(40, d.charging?.percent)
        assertTrue(d.charging!!.fast)
        assertFalse(d.charging!!.full)
        assertFalse(d.showLow)
        assertFalse(d.lowWarned)
    }

    @Test
    fun `usb and wireless charging are not fast`() {
        assertFalse(decide(percent = 40, plugged = BatteryManager.BATTERY_PLUGGED_USB).charging!!.fast)
        assertFalse(decide(percent = 40, plugged = BatteryManager.BATTERY_PLUGGED_WIRELESS).charging!!.fast)
    }

    @Test
    fun `full when the battery says so or at 100`() {
        assertTrue(decide(percent = 100, plugged = BatteryManager.BATTERY_PLUGGED_AC).charging!!.full)
        assertTrue(
            decide(
                percent = 98,
                plugged = BatteryManager.BATTERY_PLUGGED_AC,
                status = BatteryManager.BATTERY_STATUS_FULL,
            ).charging!!.full
        )
    }

    @Test
    fun `charging card can be switched off`() {
        assertNull(decide(percent = 40, plugged = BatteryManager.BATTERY_PLUGGED_AC, chargingCard = false).charging)
    }

    @Test
    fun `low warning shows once per discharge`() {
        val first = decide(percent = 15)
        assertTrue(first.showLow)
        assertTrue(first.lowWarned)

        val again = decide(percent = 12, lowWarned = first.lowWarned)
        assertFalse(again.showLow)
        assertTrue(again.lowWarned)
    }

    @Test
    fun `warning re-arms only above the reset threshold`() {
        assertTrue(decide(percent = 18, lowWarned = true).lowWarned)
        assertFalse(decide(percent = 21, lowWarned = true).lowWarned)
    }

    @Test
    fun `plugging in re-arms the warning`() {
        assertFalse(decide(percent = 10, plugged = BatteryManager.BATTERY_PLUGGED_AC, lowWarned = true).lowWarned)
    }

    @Test
    fun `no warning at zero percent reading or with alerts off`() {
        assertFalse(decide(percent = 0).showLow)
        assertFalse(decide(percent = 10, lowAlerts = false).showLow)
    }

    @Test
    fun `only the cable coming out counts as unplugging`() {
        assertTrue(BatteryRules.unplugged(wasPlugged = true, pluggedNow = false))
        assertFalse(BatteryRules.unplugged(wasPlugged = false, pluggedNow = false))
        assertFalse(BatteryRules.unplugged(wasPlugged = true, pluggedNow = true))
        assertFalse(BatteryRules.unplugged(wasPlugged = false, pluggedNow = true))
        // The first reading at start-up never alerts.
        assertFalse(BatteryRules.unplugged(wasPlugged = null, pluggedNow = false))
    }

    @Test
    fun `a plugged reading right after unplugging waits to settle`() {
        assertTrue(BatteryRules.settling(pluggedNow = true, msSinceUnplug = 300L))
        assertFalse(BatteryRules.settling(pluggedNow = true, msSinceUnplug = BatteryRules.UNPLUG_SETTLE_MS))
        assertFalse(BatteryRules.settling(pluggedNow = false, msSinceUnplug = 300L))
        assertFalse(BatteryRules.settling(pluggedNow = true, msSinceUnplug = -1L))
    }
}
