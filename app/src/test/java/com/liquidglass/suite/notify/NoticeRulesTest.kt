package com.liquidglass.suite.notify

import android.app.Notification
import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeRulesTest {

    private fun facts(
        pkg: String = "com.shop",
        title: String = "Hello",
        body: String = "World",
        category: String? = null,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
        at: Long = 1_000_000L,
        foreground: Boolean = false,
    ) = NoticeFacts(pkg, title, body, category, importance, ongoing = foreground, foregroundService = foreground, postedAt = at)

    private val config = FilterConfig()

    @Test
    fun plainNotificationIsShown() {
        assertEquals(Verdict.Show, NoticeRules.verdict(facts(), config))
    }

    @Test
    fun adsAreHiddenUnlessFilterIsOff() {
        val ad = facts(title = "Flash sale!", body = "Up to 50% off everything")
        assertEquals(Verdict.Hide, NoticeRules.verdict(ad, config))
        assertEquals(Verdict.Show, NoticeRules.verdict(ad, config.copy(ads = false)))
    }

    @Test
    fun chatsAreNeverAds() {
        val chat = facts(pkg = "com.whatsapp", title = "Mum", body = "There's a 50% off sale at the shop")
        assertFalse(NoticeRules.isAd(chat))
        assertEquals(Verdict.Show, NoticeRules.verdict(chat, config))
    }

    @Test
    fun screenshotsAreHidden() {
        assertTrue(NoticeRules.isScreenshot(facts(pkg = "com.android.systemui", title = "Screenshot saved")))
        assertFalse(NoticeRules.isScreenshot(facts(title = "Look at this")))
    }

    @Test
    fun systemNoiseIsHidden() {
        assertTrue(NoticeRules.isSystemNoise(facts(pkg = "android", title = "USB debugging connected")))
        assertTrue(NoticeRules.isSystemNoise(facts(pkg = "com.app", title = "Launcher is running in background")))
        assertFalse(NoticeRules.isSystemNoise(facts(pkg = "com.app", title = "Your order is on the way")))
    }

    @Test
    fun countersAndDuplicates() {
        assertTrue(NoticeRules.isCounter(facts(title = "5 new messages", body = "")))
        assertFalse(NoticeRules.isCounter(facts(title = "Anna", body = "5 new messages from me")))
        val first = facts(at = 1_000_000L)
        val again = facts(at = 1_000_000L + 60_000L)
        val later = facts(at = 1_000_000L + 11 * 60_000L)
        assertTrue(NoticeRules.isDuplicate(again, first))
        assertFalse(NoticeRules.isDuplicate(later, first))
        assertEquals(Verdict.Hide, NoticeRules.verdict(again, config, previous = first))
    }

    @Test
    fun keywordsMatchCaseInsensitively() {
        val config = config.copy(keywords = setOf("Spoiler"))
        assertEquals(Verdict.Hide, NoticeRules.verdict(facts(body = "big SPOILER ahead"), config))
        assertEquals(Verdict.Show, NoticeRules.verdict(facts(body = "nothing here"), config))
    }

    @Test
    fun perAppRules() {
        val ad = facts(title = "Promo code inside")
        assertEquals(Verdict.Show, NoticeRules.verdict(ad, config.copy(rules = mapOf("com.shop" to AppRule.NoFilter))))
        assertEquals(Verdict.Hide, NoticeRules.verdict(facts(), config.copy(rules = mapOf("com.shop" to AppRule.Hide))))
        assertEquals(Verdict.NoBanner, NoticeRules.verdict(facts(), config.copy(rules = mapOf("com.shop" to AppRule.NoBanners))))
        assertEquals(Verdict.CenterOnly, NoticeRules.verdict(facts(), config.copy(rules = mapOf("com.shop" to AppRule.CenterOnly))))
    }

    @Test
    fun summaryHoldsAppsButNotUrgentOnes() {
        val summary = config.copy(summaryOn = true, summaryApps = setOf("com.shop", "com.whatsapp"))
        assertEquals(Verdict.Summary, NoticeRules.verdict(facts(), summary))
        assertEquals(Verdict.Show, NoticeRules.verdict(facts(category = Notification.CATEGORY_CALL), summary))
        assertEquals(Verdict.Show, NoticeRules.verdict(facts(pkg = "com.whatsapp"), summary))
        // Summary rule while summaries are off keeps the app quiet instead.
        val off = config.copy(rules = mapOf("com.shop" to AppRule.Summary))
        assertEquals(Verdict.CenterOnly, NoticeRules.verdict(facts(), off))
    }

    @Test
    fun quietOnesGoToCenterOnlyWhenAsked() {
        val quiet = facts(importance = NotificationManager.IMPORTANCE_LOW)
        assertEquals(Verdict.Show, NoticeRules.verdict(quiet, config))
        assertEquals(Verdict.CenterOnly, NoticeRules.verdict(quiet, config.copy(quietCenterOnly = true)))
    }

    @Test
    fun verdictPlaces() {
        assertTrue(Verdict.Show.popsUp && Verdict.Show.onLockScreen)
        assertTrue(!Verdict.NoBanner.popsUp && Verdict.NoBanner.onLockScreen)
        assertTrue(!Verdict.CenterOnly.onLockScreen && Verdict.CenterOnly.inCenter)
        assertFalse(Verdict.Hide.inCenter)
    }
}
