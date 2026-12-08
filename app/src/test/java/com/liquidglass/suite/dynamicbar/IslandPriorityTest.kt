package com.liquidglass.suite.dynamicbar

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class IslandPriorityTest {

    private val playing = IslandContent.Music(title = "Song", artist = "Artist", playing = true)
    private val paused = playing.copy(playing = false)
    private val call = IslandContent.Call(name = "Incoming call", incoming = true)
    private val charging = IslandContent.Charging(percent = 50, fast = true)
    private val timer = IslandContent.Timer(endsAt = 10_000L, totalMs = 60_000L)
    private val notice = IslandContent.Notice(app = "Chat", title = "Hi", body = "There")

    private fun status(kind: StatusKind) = IslandContent.Status(kind, kind.name, "", Color.White)

    private fun pick(
        media: IslandContent.Music? = null,
        call: IslandContent.Call? = null,
        charging: IslandContent.Charging? = null,
        timer: IslandContent.Timer? = null,
        notice: IslandContent.Notice? = null,
        statuses: List<IslandContent.Status> = emptyList(),
    ) = pickContent(media, call, charging, timer, notice, statuses)

    @Test
    fun `nothing live is idle`() {
        assertSame(IslandContent.Idle, pick())
    }

    @Test
    fun `a call beats everything`() {
        assertSame(
            call,
            pick(playing, call, charging, timer, notice, listOf(status(StatusKind.TimerDone))),
        )
    }

    @Test
    fun `playing music beats charging, the timer and lingering pills`() {
        assertSame(playing, pick(playing, null, charging, timer, null, listOf(status(StatusKind.Torch))))
    }

    @Test
    fun `notifications and short pills take over playing music for their moment`() {
        assertSame(notice, pick(playing, null, charging, timer, notice))
        val ringer = status(StatusKind.Ringer)
        assertSame(ringer, pick(playing, null, charging, timer, notice, listOf(ringer)))
    }

    @Test
    fun `playing music waits in the bubble while a notification or call is up`() {
        assertSame(playing, pickSecondary(notice, playing, null, null, emptyList()))
        assertSame(playing, pickSecondary(call, playing, call, null, emptyList()))
    }

    @Test
    fun `notifications beat charging`() {
        assertSame(notice, pick(paused, null, charging, timer, notice))
    }

    @Test
    fun `short pills beat notifications`() {
        val ringer = status(StatusKind.Ringer)
        assertSame(ringer, pick(notice = notice, statuses = listOf(ringer)))
    }

    @Test
    fun `lingering pills do not hide notifications or the timer`() {
        val torch = status(StatusKind.Torch)
        val low = status(StatusKind.LowBattery)
        assertSame(notice, pick(notice = notice, timer = timer, statuses = listOf(torch, low)))
        assertSame(timer, pick(timer = timer, statuses = listOf(torch, low)))
    }

    @Test
    fun `lingering pill shows when nothing else does, low battery first`() {
        val torch = status(StatusKind.Torch)
        val low = status(StatusKind.LowBattery)
        assertSame(low, pick(statuses = listOf(torch, low)))
    }

    @Test
    fun `lingering pill beats paused music, paused music beats idle`() {
        val torch = status(StatusKind.Torch)
        assertSame(torch, pick(media = paused, statuses = listOf(torch)))
        assertSame(paused, pick(media = paused))
    }

    @Test
    fun `stopwatch sits below timer, beats paused music, and drops into the bubble behind music`() {
        val stopwatch = IslandContent.Stopwatch(startedAt = 1_000L, accumulatedMs = 1_000L, running = true)
        assertSame(stopwatch, pickContent(media = paused, call = null, charging = null, timer = null, notice = null, statuses = emptyList(), stopwatch = stopwatch))
        assertSame(timer, pickContent(media = null, call = null, charging = null, timer = timer, notice = null, statuses = emptyList(), stopwatch = stopwatch))
        assertSame(stopwatch, pickSecondary(playing, playing, null, null, emptyList(), stopwatch = stopwatch))
    }

    @Test
    fun `most important short pill wins`() {
        val vpn = status(StatusKind.Vpn)
        val headset = status(StatusKind.Headset)
        val done = status(StatusKind.TimerDone)
        assertEquals(StatusKind.TimerDone, (pick(statuses = listOf(vpn, done, headset)) as IslandContent.Status).kind)
        assertEquals(StatusKind.Headset, (pick(statuses = listOf(vpn, headset)) as IslandContent.Status).kind)
    }
}
