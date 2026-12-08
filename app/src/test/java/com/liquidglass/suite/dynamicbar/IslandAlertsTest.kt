package com.liquidglass.suite.dynamicbar

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandAlertsTest {

    private val playing = IslandContent.Music(title = "Song", artist = "Artist", playing = true)
    private val call = IslandContent.Call(name = "Anna", incoming = false)
    private val timer = IslandContent.Timer(endsAt = 10_000L, totalMs = 60_000L)

    private fun status(kind: StatusKind, title: String = kind.name) =
        IslandContent.Status(kind, title, "", Color.White)

    @Test
    fun `long running activities do not pop open`() {
        assertNull(alertFor(IslandContent.Idle))
        assertNull(alertFor(playing))
        assertNull(alertFor(call))
        assertNull(alertFor(timer))
        assertNull(alertFor(IslandContent.Stopwatch(running = true)))
    }

    @Test
    fun `volume and brightness HUD pulse on every adjustment`() {
        val volLow = IslandContent.Status(StatusKind.Volume, "Volume", "40%", Color.White, since = 100L, level = 0.4f)
        val volHigh = IslandContent.Status(StatusKind.Volume, "Volume", "60%", Color.White, since = 200L, level = 0.6f)
        val a = alertFor(volLow)!!
        val b = alertFor(volHigh)!!
        assertEquals(AlertStyle.Wide, a.style)
        assertEquals("status:Volume", a.key)
        assertEquals(HUD_ALERT_MS, a.durationMs)
        assertNotEquals(a.pulse, b.pulse)
    }

    @Test
    fun `charging alerts on plug in and again when full, not on every percent`() {
        val a = alertFor(IslandContent.Charging(41, fast = true))!!
        val b = alertFor(IslandContent.Charging(42, fast = true))!!
        val full = alertFor(IslandContent.Charging(100, fast = false, full = true))!!
        assertEquals(a.key, b.key)
        assertNotEquals(a.key, full.key)
        assertEquals(AlertStyle.Wide, a.style)
        // A new plug-in is a new alert.
        val again = alertFor(IslandContent.Charging(41, fast = true, since = 99L))!!
        assertNotEquals(a.key, again.key)
    }

    @Test
    fun `unplugging is a short wide pill, not the charging alert`() {
        val unplugged = alertFor(status(StatusKind.Unplugged, "Charger unplugged"))!!
        assertEquals(AlertStyle.Wide, unplugged.style)
        assertTrue(unplugged.key.startsWith("status:Unplugged"))
    }

    @Test
    fun `ringer changes are separate alerts`() {
        val silent = alertFor(status(StatusKind.Ringer, "Silent"))!!
        val ring = alertFor(status(StatusKind.Ringer, "Ringer on"))!!
        assertNotEquals(silent.key, ring.key)
        assertEquals(AlertStyle.Wide, silent.style)
    }

    @Test
    fun `timer done opens a shaking card`() {
        val alert = alertFor(status(StatusKind.TimerDone))!!
        assertEquals(AlertStyle.Card, alert.style)
        assertTrue(alert.shake)
    }

    @Test
    fun `each notification is its own alert`() {
        val one = alertFor(IslandContent.Notice("Chat", "Anna", "Hi", key = "1"))!!
        val two = alertFor(IslandContent.Notice("Chat", "Anna", "Hi", key = "2"))!!
        assertNotEquals(one.key, two.key)
        assertEquals(AlertStyle.Card, one.style)
    }

    @Test
    fun `percent is read from the start of the detail`() {
        assertEquals(15, leadingPercent("15% left \u2014 plug in soon"))
        assertNull(leadingPercent("left 15%"))
        assertEquals(100, leadingPercent("250%"))
    }

    @Test
    fun `bubble shows the other long running activity`() {
        assertSame(playing, pickSecondary(call, playing, call, null, emptyList()))
        assertSame(timer, pickSecondary(playing, playing, null, timer, emptyList()))
    }

    @Test
    fun `no bubble for the same activity or for short events`() {
        assertNull(pickSecondary(playing, playing, null, null, emptyList()))
        assertNull(pickSecondary(playing, playing.copy(playing = false), null, null, listOf(status(StatusKind.Ringer))))
    }

    @Test
    fun `torch can sit in the bubble`() {
        val torch = status(StatusKind.Torch)
        assertSame(torch, pickSecondary(playing, playing, null, null, listOf(torch)))
        assertNull(pickSecondary(torch, null, null, null, listOf(torch)))
    }

    @Test
    fun notificationTimeSetsHowLongItStays() {
        val notice = IslandContent.Notice("Chat", "Anna", "Hi", key = "1")
        assertEquals(8_000L, alertFor(notice, noticeMs = 8_000L)!!.durationMs)
        // "Until I tap": it stays (a day) until tapped or removed.
        assertEquals(UNTIL_TAPPED_MS, alertFor(notice, noticeMs = null)!!.durationMs)
        // System pills follow it too, and never stay for ever.
        assertEquals(10_000L, alertFor(status(StatusKind.Ringer, "Silent"), systemMs = 10_000L)!!.durationMs)
        // The timer alarm keeps its own long alert.
        assertEquals(TIMER_DONE_ALERT_MS, alertFor(status(StatusKind.TimerDone), systemMs = 3_000L)!!.durationMs)
    }

    @Test
    fun noticeTimeChoices() {
        assertEquals(3_000L, NoticeTime.millis(NoticeTime.THREE))
        assertEquals(5_000L, NoticeTime.millis(NoticeTime.FIVE))
        assertEquals(8_000L, NoticeTime.millis(NoticeTime.EIGHT))
        assertEquals(10_000L, NoticeTime.millis(NoticeTime.TEN))
        assertNull(NoticeTime.millis(NoticeTime.UNTIL_TAP))
        assertEquals(10_000L, NoticeTime.systemMillis(NoticeTime.UNTIL_TAP))
        assertEquals(5, NoticeTime.labels.size)
    }
}
