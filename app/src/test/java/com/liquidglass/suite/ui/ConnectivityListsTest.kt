package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityListsTest {

    @Test
    fun oneRowPerNetworkConnectedFirstThenStrongest() {
        val list = ConnectivityLists.arrangeWifi(
            listOf(
                WifiSpot("Cafe", 1, true, false),
                WifiSpot("Home", 2, true, false),
                WifiSpot("Cafe", 3, true, false),
                WifiSpot("Open", 3, false, false),
            ),
            current = "Home",
        )
        assertEquals(listOf("Home", "Cafe", "Open"), list.map { it.ssid })
        assertTrue(list.first().connected)
        assertEquals(3, list[1].level)
    }

    @Test
    fun connectedNetworkMissingFromScanStillShows() {
        val list = ConnectivityLists.arrangeWifi(listOf(WifiSpot("Other", 2, true, false)), current = "Home")
        assertEquals("Home", list.first().ssid)
        assertTrue(list.first().connected)
    }
}
