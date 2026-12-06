package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRulesTest {

    private val own = "com.liquidglass.suite"

    @Test
    fun spotsTheFingerprintBox() {
        assertTrue(AuthRules.isPromptWindow("com.samsung.android.biometrics.app.setting", null))
        assertTrue(AuthRules.isPromptWindow("com.android.systemui", "com.android.systemui.biometrics.AuthContainerView"))
        assertTrue(AuthRules.isPromptWindow("com.android.systemui", "com.android.systemui.biometrics.ui.BiometricPromptLayout"))
        assertFalse(AuthRules.isPromptWindow("com.android.systemui", "com.android.systemui.shade.NotificationShadeWindowView"))
        assertFalse(AuthRules.isPromptWindow("com.android.systemui", null))
        assertFalse(AuthRules.isPromptWindow("com.bank.app", "com.bank.app.LoginActivity"))
    }

    @Test
    fun theAppComingBackEndsTheWait() {
        assertFalse(AuthRules.keepsWaiting("com.bank.app", "com.bank.app.HomeActivity", own, isKeyboard = false))
        assertTrue(AuthRules.keepsWaiting("com.android.systemui", "android.widget.FrameLayout", own, isKeyboard = false))
        assertTrue(AuthRules.keepsWaiting("com.google.android.inputmethod.latin", null, own, isKeyboard = true))
        // Our own island window changing size is not the prompt closing...
        assertTrue(AuthRules.keepsWaiting(own, "android.widget.FrameLayout", own, isKeyboard = false))
        // ...but our app's screen coming to the front is.
        assertFalse(AuthRules.keepsWaiting(own, "com.liquidglass.suite.MainActivity", own, isKeyboard = false))
    }

    @Test
    fun cancelButtons() {
        assertTrue(AuthRules.isCancel("Cancel"))
        assertTrue(AuthRules.isCancel("Use PIN"))
        assertTrue(AuthRules.isCancel("Use password"))
        assertFalse(AuthRules.isCancel("Confirm"))
        assertFalse(AuthRules.isCancel(""))
    }

    @Test
    fun picksFaceOrFingerprint() {
        assertEquals(AuthKind.Fingerprint, BiometricKind.choose(hasFinger = true, hasFace = true, strong = true, weak = true))
        assertEquals(AuthKind.Face, BiometricKind.choose(hasFinger = true, hasFace = true, strong = false, weak = true))
        assertEquals(AuthKind.Fingerprint, BiometricKind.choose(hasFinger = true, hasFace = false, strong = false, weak = false))
        assertEquals(AuthKind.Face, BiometricKind.choose(hasFinger = false, hasFace = true, strong = false, weak = false))
    }
}
