package com.liquidglass.suite.dynamicbar

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** iOS 27: up to three live activities (the island plus a bubble either side). */
class IslandExtrasTest {

    private val playing = IslandContent.Music(title = "Song", artist = "Artist", playing = true)
    private val call = IslandContent.Call(name = "Mum", incoming = false)
    private val timer = IslandContent.Timer(endsAt = 10_000L, totalMs = 60_000L)
    private val torch = IslandContent.Status(StatusKind.Torch, "Torch", "", Color.White)

    @Test
    fun callMusicAndTimerAllShow() {
        // The call takes the island; music goes right, the timer left.
        val extras = pickExtras(call, playing, call, timer, emptyList())
        assertEquals(listOf(playing, timer), extras)
    }

    @Test
    fun neverMoreThanTwoBubbles() {
        val extras = pickExtras(call, playing, call, timer, listOf(torch))
        assertEquals(2, extras.size)
    }

    @Test
    fun noDuplicatesOfTheIsland() {
        assertTrue(pickExtras(playing, playing, null, null, emptyList()).isEmpty())
        assertEquals(listOf(timer), pickExtras(playing, playing, null, timer, emptyList()))
    }

    @Test
    fun secondaryIsTheFirstExtra() {
        assertEquals(playing, pickSecondary(call, playing, call, timer, emptyList()))
    }
}
