package com.liquidglass.suite.ui

import com.liquidglass.suite.BuildConfig
import com.liquidglass.suite.dynamicbar.MotionStyle
import com.liquidglass.suite.dynamicbar.OpenSize
import com.liquidglass.suite.dynamicbar.UnlockStyle
import com.liquidglass.suite.lockscreen.DepthCaptureService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayComplianceTest {

    @Test
    fun controlCenterScreenshotTileMatchesDistribution() {
        if (BuildConfig.PLAY_STORE) {
            assertFalse(CcTile.Screenshot in CcLayout.DEFAULT)
            assertFalse(CcTile.Screenshot in CcLayout.decode("torch,screenshot"))
            assertFalse(CcTile.Screenshot in CcLayout.missing(emptyList()))
        } else {
            assertTrue(CcTile.Screenshot in CcLayout.DEFAULT)
        }
    }

    @Test
    fun accessibilityScreenCaptureDisabledOnPlay() {
        if (BuildConfig.PLAY_STORE) {
            assertFalse(DepthCaptureService.canCapture)
            assertFalse(SystemToggles.available())
        }
    }

    @Test
    fun trademarkStringsAreCleanOnPlay() {
        val allLabels = OpenSize.labels + UnlockStyle.labels + MotionStyle.labels
        if (BuildConfig.PLAY_STORE) {
            val banned = listOf("iPhone", "iOS", "Face ID", "Siri", "Apple")
            allLabels.forEach { label ->
                banned.forEach { term ->
                    assertFalse("Unexpected trademark '$term' in '$label'", label.contains(term, ignoreCase = true))
                }
            }
        } else {
            assertTrue("iPhone" in OpenSize.labels)
            assertTrue("Face ID square" in UnlockStyle.labels)
            assertTrue("iOS" in MotionStyle.labels)
        }
    }

    @Test
    fun privacyUrlsAreHttps() {
        assertTrue(PrivacyLinks.SITE_PRIVACY_URL.startsWith("https://"))
        assertTrue(PrivacyLinks.REPO_PRIVACY_URL.startsWith("https://"))
    }
}
