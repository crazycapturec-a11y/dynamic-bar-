package com.liquidglass.suite.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * iOS sets its type tighter than Android does, and the whole app leans on this
 * one function for that. If the buckets drift, text starts looking like a
 * standard Android app again, so the values are pinned here.
 */
class IosTrackingTest {

    private fun tracking(size: Float) = TextStyle(fontSize = size.sp).iosTracking().letterSpacing.value

    @Test
    fun smallTextIsBarelyTightened() {
        assertEquals(-0.05f, tracking(11f), 0.001f)
        assertEquals(-0.05f, tracking(12f), 0.001f)
    }

    @Test
    fun bodyTextIsTightenedLikeSfPro() {
        assertEquals(-0.15f, tracking(13f), 0.001f)
        assertEquals(-0.15f, tracking(16f), 0.001f)
        assertEquals(-0.2f, tracking(17f), 0.001f)
    }

    @Test
    fun headlinesAreTightenedMoreThanBody() {
        assertEquals(-0.3f, tracking(22f), 0.001f)
        assertEquals(-0.4f, tracking(28f), 0.001f)
        assertEquals(-0.6f, tracking(40f), 0.001f)
        assertEquals(-0.6f, tracking(64f), 0.001f)
    }

    @Test
    fun trackingNeverLoosensAsTextGrows() {
        val sizes = listOf(8f, 11f, 12f, 13f, 16f, 17f, 21f, 22f, 27f, 28f, 39f, 40f, 72f)
        val values = sizes.map { tracking(it) }
        values.zipWithNext().forEach { (smaller, larger) ->
            assertTrue("tracking must not loosen with size: $values", larger <= smaller)
        }
        assertTrue(values.all { it <= 0f })
    }

    @Test
    fun textWithoutASizeIsLeftAlone() {
        // Material styles that never set a size must not get a fabricated one.
        val untouched = TextStyle().iosTracking()
        assertEquals(TextUnit.Unspecified, untouched.letterSpacing)
    }

    @Test
    fun trackingKeepsTheRestOfTheStyle() {
        val style = TextStyle(fontSize = 17.sp, lineHeight = 24.sp).iosTracking()
        assertEquals(17f, style.fontSize.value, 0.001f)
        assertEquals(24f, style.lineHeight.value, 0.001f)
    }
}
