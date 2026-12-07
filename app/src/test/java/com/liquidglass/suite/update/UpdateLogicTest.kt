package com.liquidglass.suite.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {

    @Test
    fun phoneTagsOnly() {
        assertEquals(listOf(1, 32), UpdateLogic.versionOf("v1.32"))
        assertNull(UpdateLogic.versionOf("mac-v1.5"))
        assertNull(UpdateLogic.versionOf("v1.32-beta"))
        assertNull(UpdateLogic.versionOf("latest"))
    }

    @Test
    fun comparesNumbersNotText() {
        assertTrue(UpdateLogic.isNewer(listOf(1, 32), listOf(1, 31)))
        assertTrue(UpdateLogic.isNewer(listOf(1, 31), listOf(1, 4)))
        assertTrue(UpdateLogic.isNewer(listOf(2), listOf(1, 99)))
        assertFalse(UpdateLogic.isNewer(listOf(1, 31), listOf(1, 31)))
        assertFalse(UpdateLogic.isNewer(listOf(1, 30), listOf(1, 31)))
        assertEquals(listOf(1, 31), UpdateLogic.parse("1.31"))
    }

    @Test
    fun picksNewestPhoneReleaseWithApk() {
        val json = """
            [
              {"tag_name": "mac-v1.9", "draft": false, "prerelease": false, "body": "",
               "assets": [{"name": "Island-mac.zip", "browser_download_url": "https://x/mac.zip", "size": 5}]},
              {"tag_name": "v1.33", "draft": true, "prerelease": false, "body": "", "assets": []},
              {"tag_name": "v1.31", "draft": false, "prerelease": false, "body": "old",
               "assets": [{"name": "LiquidGlass.apk", "browser_download_url": "https://x/31.apk", "size": 7}]},
              {"tag_name": "v1.32", "draft": false, "prerelease": false, "html_url": "https://x/v1.32",
               "body": "## 1.32\n- **Screenshots** hide the island\n- Software Update in Settings",
               "assets": [{"name": "LiquidGlass.apk", "browser_download_url": "https://x/32.apk", "size": 9}]},
              {"tag_name": "v1.4", "draft": false, "prerelease": false, "body": "",
               "assets": [{"name": "LiquidGlass.apk", "browser_download_url": "https://x/4.apk", "size": 3}]}
            ]
        """.trimIndent()
        val release = UpdateLogic.latest(json)!!
        assertEquals("1.32", release.version)
        assertEquals("https://x/32.apk", release.apkUrl)
        assertEquals(9L, release.apkSize)
        assertEquals("Screenshots hide the island\nSoftware Update in Settings", release.notes)
    }

    @Test
    fun noReleases() {
        assertNull(UpdateLogic.latest("[]"))
    }

    @Test
    fun onlyHttpsOnKnownHostsMayServeAnUpdate() {
        assertTrue(
            UpdateLogic.isAllowedDownloadUrl(
                "https://github.com/crazycapturec-a11y/dynamic-bar-/releases/download/v1.56/LiquidGlass.apk"
            )
        )
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://objects.githubusercontent.com/a/b.apk"))
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/a/b.apk"))
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://github-releases.githubusercontent.com/a/b.apk"))
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://API.GitHub.com/repos/o/r/releases"))
        // http, other hosts, look-alike hosts and non-URLs are all refused.
        assertFalse(UpdateLogic.isAllowedDownloadUrl("http://github.com/o/r/x.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://evil.example/x.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://github.com.evil.example/x.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://evilgithubusercontent.com/x.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://githubusercontent.com.evil.example/x.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("file:///sdcard/x.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("not a url"))
    }
}
