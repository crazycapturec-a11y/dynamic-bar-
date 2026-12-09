package com.liquidglass.suite.dynamicbar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppHideRulesTest {

    @Test
    fun `camera hides island unless in call or torch only`() {
        assertTrue(
            AppHideRules.shouldHide(
                foregroundPkg = null,
                ownPackage = "com.liquidglass.suite",
                hiddenApps = emptySet(),
                hideInCamera = true,
                cameraBusy = true,
                torchOn = false,
                inCall = false,
            ),
        )
        assertFalse(
            AppHideRules.shouldHide(
                foregroundPkg = null,
                ownPackage = "com.liquidglass.suite",
                hiddenApps = emptySet(),
                hideInCamera = false,
                cameraBusy = true,
                torchOn = false,
                inCall = false,
            ),
        )
        assertFalse(
            AppHideRules.shouldHide(
                foregroundPkg = null,
                ownPackage = "com.liquidglass.suite",
                hiddenApps = emptySet(),
                hideInCamera = true,
                cameraBusy = true,
                torchOn = true,
                inCall = false,
            ),
        )
        assertFalse(
            AppHideRules.shouldHide(
                foregroundPkg = null,
                ownPackage = "com.liquidglass.suite",
                hiddenApps = emptySet(),
                hideInCamera = true,
                cameraBusy = true,
                torchOn = false,
                inCall = true,
            ),
        )
    }

    @Test
    fun `chosen foreground apps and camera packages hide the island, but own app never hides`() {
        assertTrue(
            AppHideRules.shouldHide(
                foregroundPkg = "com.google.android.youtube",
                ownPackage = "com.liquidglass.suite",
                hiddenApps = setOf("com.google.android.youtube"),
                hideInCamera = false,
                cameraBusy = false,
                torchOn = false,
                inCall = false,
            ),
        )
        assertTrue(
            AppHideRules.shouldHide(
                foregroundPkg = "com.google.android.GoogleCamera",
                ownPackage = "com.liquidglass.suite",
                hiddenApps = emptySet(),
                hideInCamera = true,
                cameraBusy = false,
                torchOn = false,
                inCall = false,
            ),
        )
        assertFalse(
            AppHideRules.shouldHide(
                foregroundPkg = "com.liquidglass.suite",
                ownPackage = "com.liquidglass.suite",
                hiddenApps = setOf("com.liquidglass.suite"),
                hideInCamera = true,
                cameraBusy = true,
                torchOn = false,
                inCall = false,
            ),
        )
        assertFalse(AppHideRules.isCameraPackage("com.spotify.music"))
        assertTrue(AppHideRules.isCameraPackage("com.sec.android.app.camera"))
    }

    @Test
    fun `face unlock on keyguard does not hide lock pill unless real camera app is open`() {
        assertFalse(
            AppHideRules.shouldHide(
                foregroundPkg = "com.android.systemui",
                ownPackage = "com.liquidglass.suite",
                hiddenApps = emptySet(),
                hideInCamera = true,
                cameraBusy = true,
                torchOn = false,
                inCall = false,
                keyguardLocked = true,
            ),
        )
        assertTrue(
            AppHideRules.shouldHide(
                foregroundPkg = "com.sec.android.app.camera",
                ownPackage = "com.liquidglass.suite",
                hiddenApps = emptySet(),
                hideInCamera = true,
                cameraBusy = true,
                torchOn = false,
                inCall = false,
                keyguardLocked = true,
            ),
        )
    }
}
