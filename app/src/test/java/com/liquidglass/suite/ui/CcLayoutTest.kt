package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CcLayoutTest {

    @Test
    fun blankMeansDefaults() {
        assertEquals(CcLayout.DEFAULT, CcLayout.decode(""))
    }

    @Test
    fun roundTripsAndDropsUnknownIds() {
        val tiles = listOf(CcTile.Alarm, CcTile.Torch, CcTile.DarkMode)
        assertEquals(tiles, CcLayout.decode(CcLayout.encode(tiles)))
        assertEquals(listOf(CcTile.Torch), CcLayout.decode("torch,bogus,torch"))
        // Everything removed is stored as an unknown id: stays empty.
        assertTrue(CcLayout.decode("none").isEmpty())
    }

    @Test
    fun addRemoveMove() {
        var tiles = CcLayout.DEFAULT
        tiles = CcLayout.add(tiles, CcTile.Hotspot)
        assertEquals(CcTile.Hotspot, tiles.last())
        assertEquals(tiles, CcLayout.add(tiles, CcTile.Hotspot))
        tiles = CcLayout.remove(tiles, CcTile.Torch)
        assertTrue(CcTile.Torch !in tiles)
        assertTrue(CcTile.Torch in CcLayout.missing(tiles))
        val moved = CcLayout.move(tiles, CcTile.Hotspot, -1)
        assertEquals(CcTile.Hotspot, moved[moved.lastIndex - 1])
        assertEquals(moved, CcLayout.move(moved, moved.first(), -1))
    }
}
