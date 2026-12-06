package com.liquidglass.suite.dynamicbar.sources

import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.LiveKind
import com.liquidglass.suite.dynamicbar.pickContent
import com.liquidglass.suite.dynamicbar.pickSecondary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveRulesTest {

    private fun classify(
        pkg: String,
        category: String? = null,
        ongoing: Boolean = true,
        promoted: Boolean = false,
        chrono: Boolean = false,
        countDown: Boolean = false,
        media: Boolean = false,
        text: String = "",
    ) = LiveRules.classify(pkg, category, ongoing, promoted, chrono, countDown, media, text)

    @Test
    fun `maps guidance is navigation but location sharing is not`() {
        assertEquals(LiveKind.Navigation, classify("com.google.android.apps.maps", text = "250 m Turn left onto Main St"))
        assertNull(classify("com.google.android.apps.maps", text = "Sharing your location"))
        assertEquals(LiveKind.Navigation, classify("any.app", category = "navigation", text = "Go"))
    }

    @Test
    fun `clock timers and stopwatches`() {
        val clock = "com.google.android.deskclock"
        assertEquals(LiveKind.Timer, classify(clock, chrono = true, countDown = true))
        assertEquals(LiveKind.Stopwatch, classify(clock, chrono = true))
        assertEquals(LiveKind.Timer, classify(clock, text = "Timer paused"))
        assertNull(classify(clock, text = "Upcoming alarm"))
    }

    @Test
    fun `rides, deliveries and live updates`() {
        assertEquals(LiveKind.Ride, classify("com.pickme.passenger", text = "Driver arriving in 4 min"))
        assertEquals(LiveKind.Delivery, classify("com.ubercab.eats", text = "Order on the way"))
        assertEquals(LiveKind.Update, classify("some.app", ongoing = false, promoted = true, text = "Boarding 10:40"))
    }

    @Test
    fun `calls, media and ordinary notifications are never live`() {
        assertNull(classify("com.spotify.music", media = true, text = "Song"))
        assertNull(classify("com.whatsapp", category = "call", text = "Ongoing call"))
        assertNull(classify("com.ubercab", ongoing = false, text = "Your receipt"))
        assertNull(classify("random.app", text = "Syncing"))
    }

    @Test
    fun `short labels pick distance, minutes or a clock time`() {
        assertEquals("250 m", LiveRules.short(LiveKind.Navigation, "250 m", "Turn left"))
        assertEquals("1.2 km", LiveRules.short(LiveKind.Navigation, "Turn right", "in 1.2 km"))
        assertEquals("4 min", LiveRules.short(LiveKind.Ride, "Driver arriving", "Arrives in 4 mins"))
        assertEquals("12:45", LiveRules.short(LiveKind.Delivery, "Arriving by 12:45", ""))
        assertEquals("Preparing", LiveRules.short(LiveKind.Delivery, "Preparing", "Your order"))
        assertEquals(0.5f, LiveRules.progress(5, 10)!!, 0.0001f)
        assertNull(LiveRules.progress(5, 0))
    }

    private fun live(kind: LiveKind) = IslandContent.Live(
        key = kind.name, kind = kind, app = "App", packageName = "p", title = "t", detail = "d", short = "s",
    )

    @Test
    fun `navigation beats music, a ride waits behind it and splits into the bubble`() {
        val music = IslandContent.Music("Song", "Artist", playing = true)
        val nav = live(LiveKind.Navigation)
        assertEquals(nav, pickContent(music, null, null, null, null, emptyList(), nav))
        val ride = live(LiveKind.Ride)
        assertEquals(music, pickContent(music, null, null, null, null, emptyList(), ride))
        assertEquals(ride, pickSecondary(music, music, null, null, emptyList(), ride))
    }
}
