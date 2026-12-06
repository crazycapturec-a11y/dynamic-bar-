package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchLabelsTest {

    @Test
    fun exactLabelsMatchBest() {
        assertEquals(3, SwitchLabels.score(SystemSwitch.Wifi, "Wi-Fi"))
        assertEquals(3, SwitchLabels.score(SystemSwitch.Bluetooth, "Bluetooth"))
        assertEquals(3, SwitchLabels.score(SystemSwitch.Airplane, "Flight mode"))
        assertEquals(3, SwitchLabels.score(SystemSwitch.Hotspot, "Mobile Hotspot"))
    }

    @Test
    fun labelWithStateStillMatches() {
        assertEquals(2, SwitchLabels.score(SystemSwitch.Wifi, "Wi\u2011Fi, MyHome"))
        assertEquals(2, SwitchLabels.score(SystemSwitch.PowerSaving, "Power saving, Off"))
        assertEquals(2, SwitchLabels.score(SystemSwitch.MobileData, "Mobile data,On"))
    }

    @Test
    fun otherSwitchesDoNotMatch() {
        assertEquals(0, SwitchLabels.score(SystemSwitch.Wifi, "Wi-Fi Calling"))
        assertEquals(0, SwitchLabels.score(SystemSwitch.Bluetooth, "Dark mode"))
        assertEquals(0, SwitchLabels.score(SystemSwitch.Location, ""))
        assertTrue(SwitchLabels.score(SystemSwitch.Location, "Location sharing is on in Maps") < 2)
    }
}
