package com.liquidglass.suite.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore

/**
 * The iPhone's out-of-the-box Home Screen, mapped to the apps on this phone:
 *
 * - Dock: Phone, Browser (Safari), Messages, Music.
 * - Page 1: Calendar and Weather widgets on top, then the iOS default apps
 *   (FaceTime, Calendar, Photos, Camera / Mail, Notes, Reminders, Clock /
 *   News, TV, Podcasts, App Store / Maps, Health, Wallet, Settings) as far as
 *   this phone has an equivalent.
 * - Following pages: every other app, A to Z.
 */
internal object HomeDefaults {

    /** Bump to give everyone the fresh layout once more. */
    const val LAYOUT_VERSION = 2

    data class Fresh(val dock: List<String>, val order: List<String>, val widgets: List<HomeWidget>)

    val FreshWidgets = listOf(
        HomeWidget("w-calendar", WidgetKind.Calendar, WidgetSize.Small),
        HomeWidget("w-weather", WidgetKind.Weather, WidgetSize.Small),
    )

    fun build(context: Context, apps: List<AppEntry>): Fresh {
        val finder = Finder(context, apps)
        val dock = listOfNotNull(
            finder.byIntent(Intent(Intent.ACTION_DIAL)),
            finder.byIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            finder.byIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))),
            finder.byCategory(Intent.CATEGORY_APP_MUSIC)
                ?: finder.byPackage("com.google.android.apps.youtube.music", "com.spotify.music", "com.sec.android.app.music"),
        ).distinct()
        val dockKeys = (dock + apps.map { it.key }.filter { it !in dock }).take(LayoutOps.DOCK_SIZE)

        val pageOne = listOfNotNull(
            // FaceTime
            finder.byPackage("com.google.android.apps.tachyon", "com.samsung.android.app.calendar.video"),
            finder.byCategory(Intent.CATEGORY_APP_CALENDAR),
            finder.byCategory(Intent.CATEGORY_APP_GALLERY)
                ?: finder.byPackage("com.sec.android.gallery3d", "com.google.android.apps.photos"),
            finder.byIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            finder.byCategory(Intent.CATEGORY_APP_EMAIL) ?: finder.byPackage("com.google.android.gm"),
            finder.byPackage("com.samsung.android.app.notes", "com.google.android.keep"),
            finder.byPackage("com.samsung.android.app.reminder", "com.google.android.apps.tasks"),
            finder.byIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS)),
            finder.byPackage("com.google.android.apps.magazines", "flipboard.app"),
            finder.byPackage("com.google.android.youtube"),
            finder.byPackage("com.google.android.apps.podcasts", "com.spotify.music"),
            finder.byPackage("com.android.vending", "com.sec.android.app.samsungapps"),
            finder.byCategory(Intent.CATEGORY_APP_MAPS) ?: finder.byPackage("com.google.android.apps.maps"),
            finder.byPackage("com.sec.android.app.shealth", "com.google.android.apps.fitness"),
            finder.byPackage("com.samsung.android.spay", "com.google.android.apps.walletnfcrel"),
            finder.byPackage("com.android.settings"),
        ).distinct().filter { it !in dockKeys }

        return Fresh(dockKeys, freshOrder(FreshWidgets, pageOne, apps, dockKeys.toSet()), FreshWidgets)
    }

    /**
     * Widgets, then the page-one apps, then everything else A to Z. Page one
     * holds 16 apps under the two small widgets; when this phone has fewer of
     * the iOS defaults, the next apps fill it. Pure, unit tested.
     */
    fun freshOrder(
        widgets: List<HomeWidget>,
        pageOne: List<String>,
        apps: List<AppEntry>,
        dock: Set<String>,
    ): List<String> {
        val rest = apps
            .filter { it.key !in dock && it.key !in pageOne }
            .sortedBy { it.label.lowercase() }
            .map { it.key }
        return widgets.map { HomeGrid.widgetToken(it.id) } +
            (pageOne + rest).filter { it !in dock }.distinct().map { HomeGrid.appToken(it) }
    }

    /** Finds the app on this phone that handles an intent, a category or a package. */
    private class Finder(context: Context, apps: List<AppEntry>) {
        private val pm = context.packageManager
        private val byPkg = apps.groupBy { it.packageName }

        fun byPackage(vararg packages: String): String? =
            packages.firstNotNullOfOrNull { byPkg[it]?.firstOrNull()?.key }

        fun byCategory(category: String): String? =
            byIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category))

        fun byIntent(intent: Intent): String? = runCatching {
            val found = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            // The user's default first, then any app that can.
            val preferred = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            val packages = listOfNotNull(preferred) + found.map { it.activityInfo.packageName }
            packages.firstNotNullOfOrNull { pkg -> byPkg[pkg]?.firstOrNull()?.key }
        }.getOrNull()
    }
}

/** App Library folders, in the order iOS shows them after Suggestions / Recently Added. */
enum class LibraryCategory(val title: String) {
    Social("Social"),
    Entertainment("Entertainment"),
    Productivity("Productivity & Finance"),
    Creativity("Creativity"),
    Utilities("Utilities"),
    Information("Information & Reading"),
    Travel("Travel"),
    Shopping("Shopping & Food"),
    Health("Health & Fitness"),
    Games("Games"),
    Other("Other"),
}

/** Sorts apps into App Library folders (pure, unit tested). */
internal object LibraryRules {

    /** [appCategory] is [ApplicationInfo.category]; [system] is a preinstalled app. */
    fun categorise(packageName: String, label: String, appCategory: Int, system: Boolean): LibraryCategory {
        val text = (packageName + " " + label).lowercase()
        fun has(vararg words: String) = words.any { it in text }
        // Clear signals first: a messenger is Social even if it says "productivity".
        if (has("whatsapp", "telegram", "instagram", "facebook", "messenger", "snapchat", "twitter", "discord",
                "signal", "viber", "imo.android", "linkedin", "threads", "reddit", "tiktok", "musically", "wechat")
        ) return LibraryCategory.Social
        when (appCategory) {
            ApplicationInfo.CATEGORY_GAME -> return LibraryCategory.Games
            ApplicationInfo.CATEGORY_SOCIAL -> return LibraryCategory.Social
            ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> return LibraryCategory.Entertainment
            ApplicationInfo.CATEGORY_IMAGE -> return LibraryCategory.Creativity
            ApplicationInfo.CATEGORY_NEWS -> return LibraryCategory.Information
            ApplicationInfo.CATEGORY_MAPS -> return LibraryCategory.Travel
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> return LibraryCategory.Productivity
        }
        return when {
            has("game", "games", "pubg", "freefire", "clash", "candy", "roblox", "minecraft", "chess", "ludo") ->
                LibraryCategory.Games
            has("youtube", "netflix", "spotify", "music", "primevideo", "hotstar", "disney", "player", "video",
                "podcast", "radio", "twitch", ".tv", " tv") -> LibraryCategory.Entertainment
            has("bank", "pay", "wallet", "finance", "money", "docs", "office", "sheets", "slides", "drive",
                "mail", ".gm", "calendar", "notes", "keep", "tasks", "reminder", "outlook", "teams", "zoom",
                "meet", "notion", "word", "excel", "pdf", "scanner") -> LibraryCategory.Productivity
            has("camera", "gallery", "photo", "editor", "canva", "lightroom", "snapseed", "capcut", "picsart",
                "inshot", "studio", "draw", "paint") -> LibraryCategory.Creativity
            has("news", "reader", "book", "kindle", "wiki", "magazine", "dictionary", "translate", "learn",
                "duolingo", "quora") -> LibraryCategory.Information
            has("maps", "uber", "pickme", "booking", "airbnb", "travel", "waze", "flight", "trip", "taxi",
                "bolt", "train") -> LibraryCategory.Travel
            has("amazon", "daraz", "shop", "store.app", "aliexpress", "temu", "shein", "food", "eats",
                "pizza", "kfc", "mcdonald", "ebay", "flipkart") -> LibraryCategory.Shopping
            has("health", "fit", "workout", "yoga", "sleep", "meditat", "step") -> LibraryCategory.Health
            system || has("settings", "clock", "calculator", "files", "myfiles", "contacts", "dialer",
                "phone", "messag", "browser", "chrome", "vpn", "cleaner", "launcher", "compass", "recorder",
                "weather", "store", "vending") -> LibraryCategory.Utilities
            else -> LibraryCategory.Other
        }
    }
}
