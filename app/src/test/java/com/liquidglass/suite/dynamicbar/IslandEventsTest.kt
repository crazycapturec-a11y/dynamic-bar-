package com.liquidglass.suite.dynamicbar

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.54 island events: switching activities, live activity looks, the glow colours. */
class IslandEventsTest {

    private val playing = IslandContent.Music(title = "Song", artist = "Artist", playing = true)
    private val timer = IslandContent.Timer(endsAt = 10_000L, totalMs = 60_000L)
    private val call = IslandContent.Call(name = "Mum", incoming = false)
    private val ringing = IslandContent.Call(name = "Mum", incoming = true)
    private val notice = IslandContent.Notice(app = "Chat", title = "Hi", body = "There")
    private fun live(key: String, kind: LiveKind) =
        IslandContent.Live(key = key, kind = kind, app = "App", packageName = "a", title = "t", detail = "d", short = "4 min")

    @Test
    fun `no choice keeps the normal order`() {
        val a = arrange(playing, listOf(timer), null)
        assertEquals(playing, a.primary)
        assertEquals(listOf(timer), a.extras)
    }

    @Test
    fun `chosen bubble takes the island and the island moves out`() {
        val a = arrange(playing, listOf(timer), "timer")
        assertEquals(timer, a.primary)
        assertEquals(listOf(playing), a.extras)
        assertTrue(a.focusFound)
    }

    @Test
    fun `three activities rotate`() {
        val ride = live("ride", LiveKind.Ride)
        val a = arrange(playing, listOf(timer, ride), "live:ride")
        assertEquals(ride, a.primary)
        assertEquals(listOf(timer, playing), a.extras)
    }

    @Test
    fun `notifications and ringing calls are never pushed aside`() {
        assertEquals(notice, arrange(notice, listOf(playing), "music").primary)
        assertEquals(ringing, arrange(ringing, listOf(playing), "music").primary)
        // A live call can be swapped by the user.
        assertEquals(playing, arrange(call, listOf(playing), "music").primary)
    }

    @Test
    fun `a choice that ended is forgotten`() {
        assertFalse(arrange(playing, listOf(timer), "live:gone").focusFound)
    }

    @Test
    fun `two live activities can both show`() {
        val nav = live("nav", LiveKind.Navigation)
        val share = live("share", LiveKind.Transfer)
        val extras = pickExtras(nav, null, null, null, emptyList(), nav, moreLives = listOf(nav, share))
        assertEquals(listOf(share), extras)
    }

    @Test
    fun `delivery steps from the words`() {
        assertEquals(1, LiveShapes.deliveryStep("Your order is being prepared - Preparing", null))
        assertEquals(2, LiveShapes.deliveryStep("Rider is on the way", null))
        assertEquals(3, LiveShapes.deliveryStep("Order delivered. Enjoy your meal", null))
        assertEquals(0, LiveShapes.deliveryStep("Order placed", null))
        assertEquals(2, LiveShapes.deliveryStep("Order update", 0.6f))
    }

    @Test
    fun `flight codes and ride progress`() {
        assertEquals("SFO" to "JFK", LiveShapes.flightCodes("UA 1 SFO \u2192 JFK lands 6:40"))
        assertEquals("CMB" to "DXB", LiveShapes.flightCodes("CMB-DXB Boarding"))
        assertNull(LiveShapes.flightCodes("Your ride"))
        assertEquals(0.5f, LiveShapes.rideProgress(0.5f, "x"), 0.001f)
        assertTrue(LiveShapes.rideProgress(null, "2 min") > LiveShapes.rideProgress(null, "15 min"))
    }

    @Test
    fun `buttons get symbols`() {
        assertEquals(GlyphKind.Pause, LiveShapes.buttonGlyph("Pause"))
        assertEquals(GlyphKind.Play, LiveShapes.buttonGlyph("Resume"))
        assertEquals(GlyphKind.Close, LiveShapes.buttonGlyph("Cancel"))
        assertNull(LiveShapes.buttonGlyph("Call driver"))
        assertTrue(LiveShapes.endsIt("Exit navigation"))
        // Whole words only.
        assertNull(LiveShapes.buttonGlyph("Send"))
        assertNull(LiveShapes.buttonGlyph("Extend delivery"))
        assertFalse(LiveShapes.endsIt("Send message"))
    }

    @Test
    fun `glow follows the app style`() {
        assertEquals(0xFF3D7BFF to 0xFFA54BFF, IslandLook.glowColors(0))
        assertEquals(0xFF19E6C1 to 0xFFFF4FD8, IslandLook.glowColors(1))
        assertEquals(0xFF00E5FF to 0xFF00FFA3, IslandLook.glowColors(2))
        assertEquals(3, IslandLook.labels.size)
    }

    @Test
    fun `paused charging has its own alert`() {
        val card = IslandContent.Charging(80, fast = false, paused = true, since = 5L)
        assertEquals("charging:paused:5", alertFor(card)?.key)
        val status = IslandContent.Status(StatusKind.Payment, "Done", "Coffee", Color.Green)
        assertEquals(AlertStyle.Card, alertFor(status)?.style)
    }
}
