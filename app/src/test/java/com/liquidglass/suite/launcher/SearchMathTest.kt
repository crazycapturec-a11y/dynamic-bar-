package com.liquidglass.suite.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchMathTest {

    @Test
    fun mostOpenedAppsAreSuggestedFirst() {
        val apps = listOf("a", "b", "c", "d")
        val counts = mapOf("c" to 5, "b" to 2)
        assertEquals(listOf("c", "b", "a"), SearchMath.suggestions(apps, { it }, counts, max = 3))
    }

    @Test
    fun rankPrefersPrefixThenWordThenContains() {
        val apps = listOf("YouTube Music", "Music", "Samsung Music", "Amusic")
        assertEquals(listOf("Music", "Samsung Music", "YouTube Music", "Amusic"), SearchMath.rank(apps, { it }, "mus"))
    }

    @Test
    fun blankQueryHasNoResults() {
        assertEquals(emptyList<String>(), SearchMath.rank(listOf("Music"), { it }, "  "))
    }

    @Test
    fun recentSearchesMoveToFrontWithoutDuplicates() {
        val recent = SearchMath.remember(listOf("maps", "weather"), "Weather")
        assertEquals(listOf("Weather", "maps"), recent)
    }

    @Test
    fun bumpCounts() {
        assertEquals(mapOf("x" to 2), SearchMath.bump(mapOf("x" to 1), "x"))
    }
}
