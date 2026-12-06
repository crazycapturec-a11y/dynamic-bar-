package com.liquidglass.suite.dynamicbar.sources

import com.liquidglass.suite.dynamicbar.ChargeHold
import com.liquidglass.suite.dynamicbar.IslandContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargePopupTest {

    private fun card(percent: Int, full: Boolean = false) = IslandContent.Charging(percent, fast = false, full = full)

    @Test
    fun plugInShowsForTwoSecondsThenGoes() {
        val popup = ChargePopup { 2_000L }
        assertEquals(ChargePopup.Act.Show(card(40), 2_000L), popup.read(card(40), first = false))
        assertTrue(popup.read(card(41), first = false) is ChargePopup.Act.Update)
        assertEquals(ChargePopup.Act.Hide, popup.timeUp())
        // Still charging: percent changes stay quiet.
        assertEquals(ChargePopup.Act.None, popup.read(card(42), first = false))
        assertEquals(ChargePopup.Act.None, popup.timeUp())
    }

    @Test
    fun fullPopsUpOnceForTwoSeconds() {
        val popup = ChargePopup { 2_000L }
        popup.read(card(98), first = false)
        popup.timeUp()
        assertEquals(ChargePopup.Act.Show(card(100, full = true), ChargeHold.FULL_MS), popup.read(card(100, full = true), first = false))
        assertEquals(ChargePopup.Act.Hide, popup.timeUp())
        assertEquals(ChargePopup.Act.None, popup.read(card(100, full = true), first = false))
    }

    @Test
    fun pluggingInWhenFullDoesNotPopTwice() {
        val popup = ChargePopup { 2_000L }
        popup.read(card(100, full = true), first = false)
        popup.timeUp()
        assertEquals(ChargePopup.Act.None, popup.read(card(100, full = true), first = false))
    }

    @Test
    fun unplugAndReplugShowsAgain() {
        val popup = ChargePopup { 2_000L }
        popup.read(card(50), first = false)
        popup.timeUp()
        assertEquals(ChargePopup.Act.Hide, popup.read(null, first = false))
        assertTrue(popup.read(card(50), first = false) is ChargePopup.Act.Show)
    }

    @Test
    fun alreadyChargingAtStartIsQuiet() {
        val popup = ChargePopup { 2_000L }
        assertEquals(ChargePopup.Act.None, popup.read(card(60), first = true))
    }

    @Test
    fun alwaysKeepsTheCardUp() {
        val popup = ChargePopup { null }
        assertEquals(ChargePopup.Act.Show(card(60), null), popup.read(card(60), first = true))
        assertTrue(popup.read(card(61), first = false) is ChargePopup.Act.Update)
    }

    @Test
    fun holdChoices() {
        assertEquals(2_000L, ChargeHold.millis(ChargeHold.TWO))
        assertEquals(5_000L, ChargeHold.millis(ChargeHold.FIVE))
        assertNull(ChargeHold.millis(ChargeHold.UNTIL_UNPLUGGED))
        assertEquals(4, ChargeHold.labels.size)
    }
}
