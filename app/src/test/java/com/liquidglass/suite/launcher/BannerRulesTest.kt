package com.liquidglass.suite.launcher

import android.app.Notification
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.notify.Verdict
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerRulesTest {

    private val now = 1_000_000L

    private fun notice(
        verdict: Verdict = Verdict.Show,
        category: String? = null,
        ongoing: Boolean = false,
        postedAt: Long = now - 1_000,
        title: String = "Amma",
    ) = ActiveNotice(
        key = "k",
        packageName = "com.whatsapp",
        app = "WhatsApp",
        title = title,
        body = "Dinner is ready",
        postedAt = postedAt,
        icon = null,
        contentIntent = null,
        category = category,
        ongoing = ongoing,
        verdict = verdict,
    )

    @Test
    fun freshMessageGetsABanner() {
        assertTrue(BannerRules.wants(notice(), now))
    }

    @Test
    fun noBannerForMutedMediaOngoingOrOld() {
        assertFalse(BannerRules.wants(notice(verdict = Verdict.NoBanner), now))
        assertFalse(BannerRules.wants(notice(category = Notification.CATEGORY_TRANSPORT), now))
        assertFalse(BannerRules.wants(notice(ongoing = true), now))
        assertFalse(BannerRules.wants(notice(postedAt = now - 60_000), now))
    }
}
