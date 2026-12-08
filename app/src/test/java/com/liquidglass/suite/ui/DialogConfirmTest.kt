package com.liquidglass.suite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogConfirmTest {

    @Test
    fun picksTurnOnOverTurnOnAgainTomorrow() {
        val buttons = listOf("Turn on again tomorrow", "Turn on")
        assertEquals(1, DialogConfirm.pick(buttons))
    }

    @Test
    fun picksOkOrAllow() {
        assertEquals(0, DialogConfirm.pick(listOf("OK", "Cancel")))
        assertEquals(1, DialogConfirm.pick(listOf("Cancel", "Allow")))
    }

    @Test
    fun ignoresCancelOnly() {
        assertNull(DialogConfirm.pick(listOf("Cancel", "No")))
    }

    @Test
    fun scoresTurnOnHighest() {
        assertTrue(DialogConfirm.score("Turn on") > DialogConfirm.score("Turn on again tomorrow"))
    }
}
