package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SwitchIdsTest {

    @Test
    fun englishIdsNameTheirSwitch() {
        assertEquals(3, SwitchIds.score(SystemSwitch.Wifi, "com.android.systemui:id/wifi_button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Wifi, "com.android.systemui:id/wifi_combo"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Bluetooth, "com.android.systemui:id/bluetooth_button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.MobileData, "com.android.systemui:id/mobile_data"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Airplane, "com.android.systemui:id/airplane_mode"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Hotspot, "com.android.systemui:id/hotspot_button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Location, "com.android.systemui:id/location_button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.DarkMode, "com.android.systemui:id/dark_mode_button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.PowerSaving, "com.android.systemui:id/battery_saver"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Rotation, "com.android.systemui:id/rotation_lock"))
        assertEquals(3, SwitchIds.score(SystemSwitch.DoNotDisturb, "com.android.systemui:id/dnd_button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.QuickShare, "com.android.systemui:id/nearby_share"))
    }

    // The reason this exists: a translated panel has translated labels but the
    // same ids, so a Tamil/Hindi phone still finds the right tile.
    @Test
    fun idsIgnoreThePanelLanguage() {
        for (switch in SystemSwitch.values()) {
            val id = "com.android.systemui:id/" + when (switch) {
                SystemSwitch.Wifi -> "wifi_button"
                SystemSwitch.Bluetooth -> "bluetooth_button"
                SystemSwitch.MobileData -> "mobile_data"
                SystemSwitch.Airplane -> "airplane_mode"
                SystemSwitch.Hotspot -> "hotspot_button"
                SystemSwitch.Location -> "location_button"
                SystemSwitch.DarkMode -> "dark_mode_button"
                SystemSwitch.PowerSaving -> "battery_saver"
                SystemSwitch.Rotation -> "rotation_lock"
                SystemSwitch.DoNotDisturb -> "dnd_button"
                SystemSwitch.QuickShare -> "nearby_share"
            }
            assertEquals("$switch should match $id", 3, SwitchIds.score(switch, id))
        }
    }

    @Test
    fun hotspotIdsAreNotWifi() {
        assertEquals(0, SwitchIds.score(SystemSwitch.Wifi, "com.android.systemui:id/wifi_hotspot"))
        assertEquals(0, SwitchIds.score(SystemSwitch.Wifi, "com.android.systemui:id/hotspot_button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Hotspot, "com.android.systemui:id/wifi_hotspot"))
        assertEquals(0, SwitchIds.score(SystemSwitch.MobileData, "com.android.systemui:id/hotspot_button"))
    }

    @Test
    fun otherIdsDoNotMatch() {
        assertEquals(0, SwitchIds.score(SystemSwitch.Wifi, "com.android.systemui:id/brightness_slider"))
        assertEquals(0, SwitchIds.score(SystemSwitch.Bluetooth, "com.android.systemui:id/wifi_button"))
        assertEquals(0, SwitchIds.score(SystemSwitch.Location, null))
        assertEquals(0, SwitchIds.score(SystemSwitch.Location, ""))
        assertEquals(0, SwitchIds.score(SystemSwitch.Location, "com.android.systemui:id/no_id"))
        // A token that merely contains the word is not a match.
        assertEquals(0, SwitchIds.score(SystemSwitch.Wifi, "com.android.systemui:id/wifigate"))
    }

    @Test
    fun idsSurviveOddSpellings() {
        assertEquals(3, SwitchIds.score(SystemSwitch.Wifi, "wifi-button"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Wifi, "WIFI_BUTTON"))
        assertEquals(3, SwitchIds.score(SystemSwitch.Wifi, "com.samsung.android:id/wifi_button_2"))
        assertEquals(3, SwitchIds.score(SystemSwitch.DoNotDisturb, "do not disturb"))
    }
}
