package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandCalmTest {

    private val pill = 126f to 37f
    private val wide = 230f to 37f

    private fun IslandCalm.at(t: Long, size: Pair<Float, Float>, user: Boolean = false) =
        update(t, size.first, size.second, user)

    @Test
    fun aPillThatShowsOnceIsNeverHeld() {
        val calm = IslandCalm()
        calm.at(0, pill)
        assertEquals(wide, calm.at(1_000, wide))
        assertEquals(pill, calm.at(4_000, pill))
        assertFalse(calm.holding)
    }

    @Test
    fun flippingBackAndForthHoldsTheBiggerSizeThenLetsGo() {
        val calm = IslandCalm()
        calm.at(0, pill)
        calm.at(2_000, wide)
        calm.at(4_000, pill)
        // Fourth change, back to a size it had before for the second time: held.
        assertEquals(wide, calm.at(6_000, wide))
        assertTrue(calm.holding)
        assertEquals(wide, calm.at(8_000, pill))
        // Quiet for long enough: settles on what is wanted.
        assertEquals(pill, calm.at(8_000 + IslandCalm.QUIET_MS, pill))
        assertFalse(calm.holding)
    }

    @Test
    fun openingTheIslandIsNeverHeldAndStartsOver() {
        val calm = IslandCalm()
        calm.at(0, pill)
        calm.at(1_000, wide)
        calm.at(2_000, pill)
        calm.at(3_000, wide)
        assertTrue(calm.holding)
        val open = 370f to 194f
        assertEquals(open, calm.at(3_500, open, user = true))
        assertFalse(calm.holding)
        assertEquals(pill, calm.at(4_000, pill))
    }
}
