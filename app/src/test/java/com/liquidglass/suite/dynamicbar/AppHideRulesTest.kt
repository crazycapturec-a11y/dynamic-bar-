package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppHideRulesTest {

    @Test
    fun `camera hides island unless in call or torch only`() {
        assertTrue(AppHideRules.shouldHide(cameraActive = true, hideInCamera = true, inCall = false, foregroundPkg = null, hiddenApps = emptySet()))
        assertFalse(AppHideRules.shouldHide(cameraActive = true, hideInCamera = false, inCall = false, foregroundPkg = null, hiddenApps = emptySet()))
        assertFalse(AppHideRules.shouldHide(cameraActive = true, hideInCamera = true, inCall = true, foregroundPkg = null, hiddenApps = emptySet()))
    }

    @Test
    fun `chosen foreground apps and camera packages hide the island`() {
        assertTrue(
            AppHideRules.shouldHide(
                cameraActive = false,
                hideInCamera = false,
                inCall = false,
                foregroundPkg = "com.google.android.youtube",
                hiddenApps = setOf("com.google.android.youtube"),
            ),
        )
        assertTrue(
            AppHideRules.shouldHide(
                cameraActive = false,
                hideInCamera = true,
                inCall = false,
                foregroundPkg = "com.google.android.GoogleCamera",
                hiddenApps = emptySet(),
            ),
        )
        assertFalse(AppHideRules.isCameraPackage("com.spotify.music"))
        assertTrue(AppHideRules.isCameraPackage("com.sec.android.app.camera"))
    }
}
