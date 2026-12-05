package com.liquidglass.suite.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpFinderTest {

    @Test
    fun findsCommonCodes() {
        assertEquals("482913", OtpFinder.find("Google", "G-482913 is your Google verification code."))
        assertEquals("1234", OtpFinder.find("Bank", "Your OTP is 1234. Do not share it."))
        assertEquals("123456", OtpFinder.find("WhatsApp", "Your WhatsApp code: 123-456"))
        assertEquals("998877", OtpFinder.find("Login", "Use 998 877 to sign in"))
        assertEquals("55120", OtpFinder.find("PickMe", "உங்கள் குறியீடு 55120"))
    }

    @Test
    fun skipsMessagesWithoutCodes() {
        assertNull(OtpFinder.find("Mom", "Call me at 5 pm"))
        assertNull(OtpFinder.find("Shop", "Your order total is Rs 4500"))
        assertNull(OtpFinder.find("Bank", "Payment of LKR 12000 received"))
        assertNull(OtpFinder.find("Promo", "50% off with code"))
        assertNull(OtpFinder.find(null, null))
    }

    @Test
    fun picksTheNumberClosestToTheKeyword() {
        assertEquals("7731", OtpFinder.find("Daraz", "Order 20241 shipped. Your delivery PIN 7731"))
    }
}
