package com.liquidglass.suite.lockscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockLayoutTest {

    @Test
    fun slotsCountWideWidgetsTwice() {
        val widgets = listOf(LockWidget.Battery, LockWidget.Forecast)
        assertEquals(3, LockLayout.slotsUsed(widgets))
        assertEquals(1, LockLayout.freeSlots(widgets))
        assertTrue(LockLayout.canAdd(widgets, LockWidget.Alarm))
        assertFalse(LockLayout.canAdd(widgets, LockWidget.UpNext))
        assertFalse(LockLayout.canAdd(widgets, LockWidget.Battery))
    }

    @Test
    fun decodeSkipsUnknownAndOverflow() {
        val decoded = LockLayout.decodeWidgets("Battery,Bogus,Forecast,UpNext,Alarm,Weather")
        assertEquals(listOf(LockWidget.Battery, LockWidget.Forecast, LockWidget.Alarm), decoded)
        assertEquals("Battery,Forecast,Alarm", LockLayout.encodeWidgets(decoded))
    }

    @Test
    fun offsetsAreClamped() {
        val offsets = LockLayout.decodeOffsets("""{"Battery":"10,-20","Alarm":"999,0","Nope":"1,1","Sun":"x"}""")
        assertEquals(10 to -20, offsets[LockWidget.Battery])
        assertEquals(LockLayout.MAX_OFFSET to 0, offsets[LockWidget.Alarm])
        assertEquals(2, offsets.size)
        assertTrue(LockLayout.decodeOffsets("garbage").isEmpty())
    }

    @Test
    fun weightsAndDrops() {
        assertEquals(0, LockLayout.weightIndex(0f, 5))
        assertEquals(2, LockLayout.weightIndex(0.5f, 5))
        assertEquals(4, LockLayout.weightIndex(1f, 5))
        assertEquals(0, LockLayout.weightIndex(0.7f, 1))
        assertEquals(LockLayout.MIN_DROP, LockLayout.clampDrop(0f), 0f)
        assertEquals(1f, LockLayout.clampDrop(3f), 0f)
    }

    @Test
    fun digitHitTesting() {
        val spans = listOf(0f..10f, 12f..22f, 30f..40f, 42f..52f)
        assertEquals(0, LockLayout.digitAt(5f, spans))
        assertEquals(1, LockLayout.digitAt(25f, spans))
        assertEquals(3, LockLayout.digitAt(80f, spans))
        assertNull(LockLayout.digitAt(5f, emptyList()))
    }

    @Test
    fun noticesGroupByAppWithMessengersFirst() {
        fun n(pkg: String, at: Long) = com.liquidglass.suite.dynamicbar.sources.ActiveNotice(
            key = "$pkg$at", packageName = pkg, app = pkg, title = "t", body = "b",
            postedAt = at, icon = null, contentIntent = null,
        )
        val list = listOf(n("com.shop", 30), n("com.whatsapp", 10), n("com.shop", 20), n("com.news", 25))
        val grouped = NoticeGrouping.arrange(list, group = true, messengersFirst = true)
        assertEquals(listOf("com.whatsapp", "com.shop", "com.news"), grouped.map { it.first().packageName })
        assertEquals(listOf(30L, 20L), grouped[1].map { it.postedAt })
        val flat = NoticeGrouping.arrange(list, group = false, messengersFirst = false)
        assertEquals(listOf(30L, 25L, 20L, 10L), flat.map { it.first().postedAt })
    }

    @Test
    fun cityLabels() {
        assertEquals("LON", cityLabel("Europe/London"))
        assertEquals("NEW", cityLabel("America/New_York"))
        assertTrue(WorldCities.all { it.second.contains('/') })
    }
}
