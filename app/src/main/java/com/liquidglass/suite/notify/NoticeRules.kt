package com.liquidglass.suite.notify

import android.app.Notification
import android.app.NotificationManager

/** What the user picked for one app on Filter → Apps. */
enum class AppRule(val label: String, val hint: String) {
    Default("Default", "Filters apply as usual."),
    NoBanners("No banners", "No pop-up in the island; still on the Lock Screen."),
    CenterOnly("Center only", "Only in Notification Center, never on the Lock Screen."),
    Summary("Summary", "Waits for the next Scheduled Summary."),
    Hide("Hide", "Never shown by Liquid Glass."),
    NoFilter("No filter", "Always shown, filters are skipped."),
}

/** Where a notification may appear. */
enum class Verdict {
    /** Island pop-up and Lock Screen. */
    Show,

    /** Lock Screen, but no island pop-up. */
    NoBanner,

    /** Notification Center only. */
    CenterOnly,

    /** Held for the Scheduled Summary. */
    Summary,

    /** Not shown at all (and removed from the shade if the user asked for that). */
    Hide,
    ;

    val popsUp: Boolean get() = this == Show
    val onLockScreen: Boolean get() = this == Show || this == NoBanner
    val inCenter: Boolean get() = this != Hide
}

/** The parts of a posted notification the rules look at. */
data class NoticeFacts(
    val packageName: String,
    val title: String,
    val body: String,
    val category: String? = null,
    val importance: Int = NotificationManager.IMPORTANCE_UNSPECIFIED,
    val ongoing: Boolean = false,
    val foregroundService: Boolean = false,
    val postedAt: Long = 0L,
)

/** The user's Filter & Summary settings, as plain values. */
data class FilterConfig(
    val ads: Boolean = true,
    val screenshots: Boolean = true,
    val systemNoise: Boolean = true,
    val counters: Boolean = true,
    val quietCenterOnly: Boolean = false,
    val keywords: Set<String> = emptySet(),
    val rules: Map<String, AppRule> = emptyMap(),
    val summaryOn: Boolean = false,
    val summaryApps: Set<String> = emptySet(),
)

/**
 * Decides where a notification goes. Pure, so every rule is unit tested.
 * Order: per-app rule, keywords, the filters, the summary, quiet ones.
 */
object NoticeRules {

    private const val DUPLICATE_WINDOW_MS = 10 * 60_000L

    fun verdict(facts: NoticeFacts, config: FilterConfig, previous: NoticeFacts? = null): Verdict {
        val rule = config.rules[facts.packageName] ?: AppRule.Default
        when (rule) {
            AppRule.NoFilter -> return Verdict.Show
            AppRule.Hide -> return Verdict.Hide
            else -> Unit
        }
        if (matchesKeyword(facts, config.keywords)) return Verdict.Hide
        if (config.ads && isAd(facts)) return Verdict.Hide
        if (config.screenshots && isScreenshot(facts)) return Verdict.Hide
        if (config.systemNoise && isSystemNoise(facts)) return Verdict.Hide
        if (config.counters && (isCounter(facts) || isDuplicate(facts, previous))) return Verdict.Hide

        val wantsSummary = rule == AppRule.Summary ||
            (config.summaryOn && facts.packageName in config.summaryApps)
        if (wantsSummary && !isUrgent(facts)) {
            // A Summary rule with summaries switched off still keeps the app quiet.
            return if (config.summaryOn) Verdict.Summary else Verdict.CenterOnly
        }
        when (rule) {
            AppRule.CenterOnly -> return Verdict.CenterOnly
            AppRule.NoBanners -> return Verdict.NoBanner
            else -> Unit
        }
        if (config.quietCenterOnly && isQuiet(facts)) return Verdict.CenterOnly
        return Verdict.Show
    }

    /** Messages from people, calls, alarms and reminders never wait for a summary. */
    fun isUrgent(facts: NoticeFacts): Boolean = facts.category in setOf(
        Notification.CATEGORY_MESSAGE,
        Notification.CATEGORY_CALL,
        Notification.CATEGORY_ALARM,
        Notification.CATEGORY_REMINDER,
        Notification.CATEGORY_EVENT,
        Notification.CATEGORY_NAVIGATION,
    ) || facts.packageName in Messengers

    fun matchesKeyword(facts: NoticeFacts, keywords: Set<String>): Boolean {
        if (keywords.isEmpty()) return false
        val text = "${facts.title}\n${facts.body}".lowercase()
        return keywords.any { word ->
            val needle = word.trim().lowercase()
            needle.isNotEmpty() && text.contains(needle)
        }
    }

    private val adPatterns = listOf(
        Regex("""\b\d{1,2}\s?% off\b"""),
        Regex("""\b(up to|save|get)\s+\d{1,3}\s?%"""),
        Regex("""\b(promo|promo code|coupon|voucher|discount|cashback|cash back)\b"""),
        Regex("""\b(flash sale|big sale|mega sale|on sale|sale ends|limited[- ]time|today only|last chance)\b"""),
        Regex("""\b(special offer|exclusive offer|best deal|hot deal|deals? of the day|free shipping|free delivery)\b"""),
        Regex("""\b(buy now|shop now|order now|claim (your|now)|redeem)\b"""),
        Regex("""^(tip|did you know)[:!?\s]"""),
    )

    private val adPackages = setOf(
        "com.samsung.android.app.tips",
        "com.samsung.android.voc",
        "com.samsung.android.mobileservice",
        "com.samsung.android.app.spage",
    )

    fun isAd(facts: NoticeFacts): Boolean {
        if (facts.category == Notification.CATEGORY_MESSAGE || facts.category == Notification.CATEGORY_CALL) {
            return false
        }
        if (facts.packageName in Messengers) return false
        if (facts.packageName in adPackages) return true
        if (facts.category == Notification.CATEGORY_PROMO) return true
        val text = "${facts.title}\n${facts.body}".lowercase()
        return adPatterns.any { it.containsMatchIn(text) }
    }

    private val screenshotPackages = setOf(
        "com.samsung.android.app.smartcapture",
        "com.sec.android.app.screenrecorder",
        "com.samsung.android.app.screenrecorder",
        "com.miui.screenrecorder",
        "com.android.systemui",
        "com.google.android.apps.photos",
    )

    fun isScreenshot(facts: NoticeFacts): Boolean {
        val title = facts.title.lowercase()
        val about = title.contains("screenshot") || title.contains("screen recording") ||
            title.contains("screen recorder") || title.contains("recording saved")
        if (!about) return false
        return facts.packageName in screenshotPackages || title.contains("saved") ||
            title.contains("captured") || title.startsWith("screenshot") || title.startsWith("screen recording")
    }

    private val noisePackages = setOf(
        "com.samsung.android.lool",
        "com.samsung.android.sm",
        "com.samsung.android.sm.devicesecurity",
        "com.samsung.android.dynamiclock",
        "com.wssyncmldm",
        "com.sec.android.soagent",
    )

    private val noiseTitles = listOf(
        "usb debugging", "usb for file transfer", "charging this device via usb", "usb tethering",
        "running in the background", "is running", "are running", "displaying over other apps",
        "using battery", "app updated", "apps updated", "updates available", "update available",
        "successfully installed", "successfully updated", "installed", "device care", "android system",
        "checking for updates", "optimised", "optimized", "keyboard", "choose input method",
        "wireless debugging", "sim card", "sensors off", "more notification", "more notifications",
    )

    fun isSystemNoise(facts: NoticeFacts): Boolean {
        if (facts.category == Notification.CATEGORY_CALL || facts.category == Notification.CATEGORY_NAVIGATION) {
            return false
        }
        if (facts.packageName in noisePackages) return true
        val title = facts.title.lowercase()
        val systemish = facts.packageName == "android" || facts.packageName == "com.android.systemui" ||
            facts.packageName == "com.android.vending" || facts.packageName == "com.android.settings" ||
            facts.packageName.startsWith("com.samsung.android.") || facts.packageName == "com.google.android.gms"
        if (systemish && noiseTitles.any { title.contains(it) }) return true
        // Plain "app is running" foreground-service notices from any app.
        if (facts.foregroundService && facts.category == Notification.CATEGORY_SERVICE) return true
        return title.endsWith("is running in the background") || title.endsWith("running in background")
    }

    private val counterPattern = Regex(
        """^\d+\+?\s+(new\s+|unread\s+)*(messages?|notifications?|e-?mails?|chats?|updates?|alerts?|items?)(\s+from\s+\d+\s+chats?)?\.?$"""
    )

    /** "5 unread messages" with nothing else in it. */
    fun isCounter(facts: NoticeFacts): Boolean {
        val title = facts.title.trim().lowercase()
        val body = facts.body.trim().lowercase()
        if (counterPattern.matches(title) && (body.isEmpty() || counterPattern.matches(body))) return true
        if (body.isNotEmpty() && counterPattern.matches(body) && title.isEmpty()) return true
        return false
    }

    /** The same text from the same app again within a few minutes. */
    fun isDuplicate(facts: NoticeFacts, previous: NoticeFacts?): Boolean {
        previous ?: return false
        if (previous.packageName != facts.packageName) return false
        if (previous.title != facts.title || previous.body != facts.body) return false
        val gap = facts.postedAt - previous.postedAt
        return gap in 0..DUPLICATE_WINDOW_MS
    }

    /** Apps that asked to be silent: low or min importance channels. */
    fun isQuiet(facts: NoticeFacts): Boolean =
        facts.importance != NotificationManager.IMPORTANCE_UNSPECIFIED &&
            facts.importance <= NotificationManager.IMPORTANCE_LOW

    /** Chat apps: shown first when notifications are grouped, never treated as ads. */
    val Messengers = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.thunderdog.challegram",
        "com.facebook.orca",
        "com.instagram.android",
        "com.viber.voip",
        "org.thoughtcrime.securesms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.discord",
        "com.snapchat.android",
        "jp.naver.line.android",
        "com.imo.android.imoim",
        "com.skype.raider",
        "com.microsoft.teams",
        "com.Slack",
    )

    fun isMessenger(packageName: String, category: String?): Boolean =
        packageName in Messengers || category == Notification.CATEGORY_MESSAGE
}
