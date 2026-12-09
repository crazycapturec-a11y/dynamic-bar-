package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowCardTest {

    @Test
    fun `empty names make no link`() {
        assertNull(FollowLinks.instagram(""))
        assertNull(FollowLinks.instagram("   "))
        assertNull(FollowLinks.tiktok(""))
        assertNull(FollowLinks.facebook(""))
    }

    @Test
    fun `at sign and spaces are removed`() {
        assertEquals("https://www.instagram.com/lidox/", FollowLinks.instagram(" @lidox "))
        assertEquals("https://www.tiktok.com/@lidox", FollowLinks.tiktok("@lidox/"))
        assertEquals("https://www.facebook.com/lidox", FollowLinks.facebook(" lidox "))
    }

    @Test
    fun `full facebook link is kept`() {
        assertEquals(
            "https://www.facebook.com/lidoxhud",
            FollowLinks.facebook("https://www.facebook.com/lidoxhud"),
        )
    }

    @Test
    fun `card shows once per version`() {
        assertTrue(FollowCardGate.shouldShow(null, "1.71"))
        assertFalse(FollowCardGate.shouldShow("1.71", "1.71"))
        assertTrue(FollowCardGate.shouldShow("1.70", "1.71"))
    }

    @Test
    fun `blank version never shows`() {
        assertFalse(FollowCardGate.shouldShow(null, ""))
    }

    @Test
    fun `every named network gets one button`() {
        // Names are compiled in, so only the shape is checked here.
        FollowLinks.buttons().forEach { (label, url, _) ->
            assertTrue(label.isNotBlank())
            assertTrue(url.startsWith("https://"))
        }
    }
}
