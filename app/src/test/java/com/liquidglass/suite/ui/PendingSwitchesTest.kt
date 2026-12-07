package com.liquidglass.suite.ui

import com.liquidglass.suite.dynamicbar.QuickSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingSwitchesTest {

    private val off = QuickSettings.State(
        wifi = false, bluetooth = false, airplane = false, silent = false, torch = false, volume = 5, volumeMax = 15,
    )

    @Test
    fun `tapped switch shows the new state before the phone catches up`() {
        val holds = mapOf(SystemSwitch.Bluetooth to PendingSwitches.Hold(target = true, until = 6_000L))
        val (shown, waiting) = PendingSwitches.apply(off, holds, now = 1_000L)
        assertTrue(shown.bluetooth)
        assertEquals(1, waiting.size)
    }

    @Test
    fun `hold ends once the phone matches`() {
        val holds = mapOf(SystemSwitch.Wifi to PendingSwitches.Hold(target = true, until = 6_000L))
        val (shown, waiting) = PendingSwitches.apply(off.copy(wifi = true), holds, now = 2_000L)
        assertTrue(shown.wifi)
        assertTrue(waiting.isEmpty())
    }

    @Test
    fun `hold gives up when the switch never moved`() {
        val holds = mapOf(SystemSwitch.Airplane to PendingSwitches.Hold(target = true, until = 6_000L))
        val (shown, waiting) = PendingSwitches.apply(off, holds, now = 7_000L)
        assertFalse(shown.airplane)
        assertTrue(waiting.isEmpty())
    }

    @Test
    fun `other switches are left alone`() {
        val holds = mapOf(SystemSwitch.MobileData to PendingSwitches.Hold(target = true, until = 6_000L))
        val (shown, _) = PendingSwitches.apply(off.copy(bluetooth = true), holds, now = 1_000L)
        assertTrue(shown.mobileData)
        assertTrue(shown.bluetooth)
        assertFalse(shown.wifi)
    }
}
