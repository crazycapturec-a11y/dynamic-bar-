package com.liquidglass.suite.dynamicbar.sources

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRulesTest {

    @Test
    fun `generic call titles are not taken as the caller's name`() {
        assertTrue(CallRules.isGeneric("Incoming call"))
        assertTrue(CallRules.isGeneric("Ongoing call"))
        assertTrue(CallRules.isGeneric("  "))
        assertFalse(CallRules.isGeneric("Amma"))
        assertFalse(CallRules.isGeneric("+94 77 123 4567"))
    }

    @Test
    fun `call buttons are recognised by their titles`() {
        assertTrue(CallRules.isAnswer("Answer"))
        assertTrue(CallRules.isAnswer("ACCEPT"))
        assertTrue(CallRules.isDecline("Decline"))
        assertTrue(CallRules.isDecline("Reject"))
        assertTrue(CallRules.isHangUp("Hang up"))
        assertTrue(CallRules.isHangUp("End call"))
        assertFalse(CallRules.isAnswer("Decline"))
    }
}
