package com.liquidglass.suite.dynamicbar.sources

import android.os.BatteryManager
import com.liquidglass.suite.dynamicbar.ChargeHold
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.LiveKind
import com.liquidglass.suite.dynamicbar.StatusKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.54: the new island events that come from the phone and other apps. */
class SystemEventsTest {

    private fun classify(pkg: String, text: String, chrono: Boolean = false, progress: Boolean = false, ongoing: Boolean = true) =
        LiveRules.classify(pkg, null, ongoing, false, chrono, false, false, text, hasProgress = progress)

    @Test
    fun `quick share and bluetooth transfers`() {
        assertEquals(LiveKind.Transfer, classify("com.samsung.android.app.sharelive", "Sending 3 files to Galaxy S24", progress = true))
        assertEquals(LiveKind.Transfer, classify("com.google.android.gms", "Quick Share \u00b7 Receiving photo.jpg", progress = true))
        assertEquals(LiveKind.Transfer, classify("com.android.bluetooth", "Bluetooth share: Receiving file"))
        // Play services' other ongoing notifications are not transfers.
        assertNull(classify("com.google.android.gms", "Checking for updates"))
    }

    @Test
    fun `recorders show the red dot`() {
        assertEquals(LiveKind.Recording, classify("com.sec.android.app.voicenote", "Recording", chrono = true))
        assertEquals(LiveKind.Recording, classify("com.samsung.android.app.smartcapture", "Screen recording 00:12"))
        assertEquals(LiveKind.Recording, classify("com.android.systemui", "Recording screen"))
    }

    @Test
    fun `flights`() {
        assertEquals(LiveKind.Flight, classify("com.flightradar24free", "UL225 CMB to DXB"))
        assertEquals(LiveKind.Flight, classify("some.airline", "Flight UL225 boarding at gate 12"))
    }

    @Test
    fun `live buttons`() {
        assertTrue(LiveRules.pausedBy(listOf("Resume", "Cancel")))
        assertFalse(LiveRules.pausedBy(listOf("Pause", "Cancel")))
        assertFalse(LiveRules.usefulButton("Reply", typesText = false))
        assertFalse(LiveRules.usefulButton("Send", typesText = true))
        assertTrue(LiveRules.usefulButton("Exit navigation", typesText = false))
    }

    @Test
    fun `wallet payments and find my`() {
        assertEquals(
            StatusKind.Payment,
            SystemEventRules.kindOf("com.google.android.apps.walletnfcrel", "Wallet", "Coffee House", "Rs. 850.00 paid with Visa"),
        )
        assertNull(SystemEventRules.kindOf("com.google.android.apps.walletnfcrel", "Wallet", "Add your card", "Set up tap to pay"))
        assertEquals(StatusKind.FindMy, SystemEventRules.kindOf("com.google.android.gms", "Find Hub", "Your phone is ringing", ""))
        assertEquals(StatusKind.FindMy, SystemEventRules.kindOf("com.google.android.gms", "Google", "Unknown tracker travelling with you", ""))
        assertNull(SystemEventRules.kindOf("com.whatsapp", "WhatsApp", "Mum", "Paid?"))
    }

    @Test
    fun `hotspot states`() {
        assertEquals(true, SystemEventRules.hotspotOn(13))
        assertEquals(false, SystemEventRules.hotspotOn(11))
        assertNull(SystemEventRules.hotspotOn(12))
    }

    @Test
    fun `wireless and paused charging`() {
        val wireless = BatteryRules.decide(50, BatteryManager.BATTERY_PLUGGED_WIRELESS, BatteryManager.BATTERY_STATUS_CHARGING, false, true, true)
        assertTrue(wireless.charging!!.wireless)
        val paused = BatteryRules.decide(85, BatteryManager.BATTERY_PLUGGED_AC, BatteryManager.BATTERY_STATUS_NOT_CHARGING, false, true, true)
        assertTrue(paused.charging!!.paused)
        val full = BatteryRules.decide(100, BatteryManager.BATTERY_PLUGGED_AC, BatteryManager.BATTERY_STATUS_NOT_CHARGING, false, true, true)
        assertFalse(full.charging!!.paused)
    }

    @Test
    fun `charging on hold pops up once`() {
        var clock = 0L
        val popup = ChargePopup(now = { clock }) { 2_000L }
        popup.read(IslandContent.Charging(80, false), first = false)
        popup.timeUp()
        clock = 60_000L
        val held = IslandContent.Charging(85, false, paused = true)
        assertEquals(ChargePopup.Act.Show(held, ChargeHold.FULL_MS), popup.read(held, first = false))
        popup.timeUp()
        assertEquals(ChargePopup.Act.None, popup.read(held, first = false))
    }

    @Test
    fun `not charging right after plugging in is not on hold`() {
        var clock = 0L
        val popup = ChargePopup(now = { clock }) { 2_000L }
        val blip = IslandContent.Charging(40, false, paused = true)
        // The plug-in animation says Charging, not On Hold.
        assertEquals(ChargePopup.Act.Show(blip.copy(paused = false), 2_000L), popup.read(blip, first = false))
        popup.timeUp()
        clock = 5_000L
        assertEquals(ChargePopup.Act.None, popup.read(blip, first = false))
        assertEquals(ChargePopup.Act.None, popup.read(IslandContent.Charging(41, false), first = false))
    }

    @Test
    fun `call buttons`() {
        assertTrue(CallRules.isMute("Mute"))
        assertTrue(CallRules.isSpeaker("Speaker"))
        assertTrue(CallRules.isHold("Hold"))
        assertTrue(CallRules.saysOnHold("Call on hold"))
        assertFalse(CallRules.saysOnHold("Ongoing call"))
    }
}
