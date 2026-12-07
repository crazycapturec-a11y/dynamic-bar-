package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.LiveKind
import java.util.concurrent.ConcurrentHashMap

/**
 * What decides whether an ongoing notification is a live activity, and what
 * the island says about it. Free of Android types so it is unit tested.
 */
internal object LiveRules {

    val NavPackages = setOf(
        "com.google.android.apps.maps", "com.google.android.apps.mapslite", "com.waze",
        "com.here.app.maps", "net.osmand", "net.osmand.plus", "app.organicmaps", "com.sygic.aura",
        "com.mapswithme.maps.pro", "ru.yandex.yandexnavi", "com.tomtom.gplay.navapp",
    )

    val RidePackages = setOf(
        "com.ubercab", "ee.mtakso.client", "com.pickme.passenger", "com.lyft.android",
        "com.grabtaxi.passenger", "com.olacabs.customer", "sinet.startup.inDriver", "com.careem.acma",
        "com.gojek.app", "com.didiglobal.passenger", "com.kangaroo.cabs",
    )

    val DeliveryPackages = setOf(
        "com.ubercab.eats", "com.dd.doordash", "com.grubhub.android", "com.application.zomato",
        "in.swiggy.android", "com.global.foodpanda.android", "com.deliveroo.orderapp",
        "com.daraz.android", "com.amazon.mShop.android.shopping", "com.instacart.client",
        "com.dominos", "com.Dominos", "com.dominospizza", "com.pizzahut.lk", "com.kfc.lk",
        "com.postmates.android", "com.wolt.android", "com.glovo", "com.talabat",
    )

    val ClockPackages = setOf(
        "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage",
        "com.oneplus.deskclock", "com.coloros.alarmclock", "com.miui.clock", "com.huawei.deskclock",
        "com.motorola.timeweatherwidget", "com.asus.deskclock", "com.oplus.alarmclock",
    )

    /** Quick Share (Samsung and Google), Nearby and Bluetooth file transfers. */
    val TransferPackages = setOf(
        "com.samsung.android.app.sharelive", "com.samsung.android.aware.service", "com.android.bluetooth",
        "com.google.android.bluetooth", "com.samsung.android.bluetooth", "com.google.android.gms",
        "com.google.android.apps.nearby", "com.android.nfc", "com.xiaomi.mi_connect_service",
        "com.oplus.owork", "com.coloros.oshare", "com.huawei.android.instantshare",
    )

    /** Airline and flight-tracker apps. */
    val FlightPackages = setOf(
        "com.flightaware.android.liveFlightTracker", "com.flightradar24free", "com.flightradar24pro",
        "com.tripit", "com.app.tripit", "com.emirates.ek.android", "com.qatarairways.android",
        "com.aa.android", "com.delta.mobile.android", "com.united.mobile.android", "com.singaporeair.mobile",
        "com.srilankan.airlines", "com.mihin.app", "com.airasia.mobile", "com.indigo.mobile", "com.goindigo.android",
        "com.ba.mobile", "com.lufthansa.android.lufthansa", "com.afklm.mobile.android.gomobile.klm",
        "com.turkishairlines.mobile", "com.etihad.app", "com.cathaypacific.mobile", "com.flydubai.android",
        "com.google.android.apps.travel.onthego",
    )

    private val RecorderHints = listOf("recorder", "voicenote", "soundrecorder", "screenrecord", "smartcapture", "recordings")
    private val TransferWords = listOf(
        "quick share", "nearby share", "sending", "receiving", "transferring", "sharing file", "files to", "file to",
        "files from", "file from", "bluetooth share",
    )
    private val FlightWords = listOf("gate", "boarding", "departs", "departure", "lands", "landing", "arrives", "terminal", "take off", "takeoff")

    /** Notification categories by their string values (some are newer than our compile SDK). */
    private const val CAT_NAVIGATION = "navigation"
    private const val CAT_STOPWATCH = "stopwatch"
    private const val CAT_CALL = "call"
    private const val CAT_TRANSPORT = "transport"
    private const val CAT_ALARM = "alarm"

    /**
     * [promoted]: an Android 16 Live Update or a Samsung Now Bar notification.
     * [text]: title and body together.
     */
    fun classify(
        packageName: String,
        category: String?,
        ongoing: Boolean,
        promoted: Boolean,
        chronometer: Boolean,
        countDown: Boolean,
        media: Boolean,
        text: String,
        /** The notification has a progress bar. */
        hasProgress: Boolean = false,
    ): LiveKind? {
        if (media || category == CAT_CALL || category == CAT_TRANSPORT || category == CAT_ALARM) return null
        if (!ongoing && !promoted) return null
        val words = text.lowercase()
        val pkg = packageName.lowercase()
        return when {
            category == CAT_NAVIGATION -> LiveKind.Navigation
            // Maps apps also keep "sharing location" / "running" notifications: only real guidance counts.
            packageName in NavPackages ->
                if (Distance.containsMatchIn(words) || Turns.any { it in words }) LiveKind.Navigation else null
            packageName in ClockPackages -> when {
                chronometer && countDown -> LiveKind.Timer
                chronometer -> LiveKind.Stopwatch
                "stopwatch" in words -> LiveKind.Stopwatch
                "timer" in words -> LiveKind.Timer
                else -> null
            }
            category == CAT_STOPWATCH -> LiveKind.Stopwatch
            // Screen recorder / voice recorder: the red dot and the running time.
            RecorderHints.any { it in pkg } && ("record" in words || chronometer) -> LiveKind.Recording
            packageName == "com.android.systemui" && "recording" in words -> LiveKind.Recording
            // Quick Share / Bluetooth: only real transfers (Play services posts a lot of other things).
            isTransfer(packageName, words, hasProgress) -> LiveKind.Transfer
            packageName in RidePackages -> LiveKind.Ride
            packageName in DeliveryPackages -> LiveKind.Delivery
            packageName in FlightPackages -> LiveKind.Flight
            "flight" in words && FlightWords.any { it in words } -> LiveKind.Flight
            promoted -> LiveKind.Update
            chronometer && countDown -> LiveKind.Timer
            else -> null
        }
    }

    private fun isTransfer(packageName: String, words: String, hasProgress: Boolean): Boolean {
        val named = "quick share" in words || "nearby share" in words || "bluetooth share" in words
        val moving = TransferWords.any { it in words }
        return when (packageName) {
            // Play services: only with Quick Share / Nearby in the words, or a moving file with a bar.
            "com.google.android.gms" -> named || (hasProgress && moving)
            in TransferPackages -> moving || (hasProgress && named)
            else -> named && hasProgress
        }
    }

    private val Turns = listOf("turn ", "head ", "continue", "roundabout", "exit", "keep left", "keep right", "arriv")
    private val Distance = Regex("""(\d+(?:[.,]\d+)?)\s*(km|mi|ft|yd|m)\b""", RegexOption.IGNORE_CASE)
    private val Minutes = Regex("""(\d+)\s*(?:-\s*\d+\s*)?(min|mins|minutes|minute)\b""", RegexOption.IGNORE_CASE)
    private val Percent = Regex("""(\d{1,3})\s*%""")
    private val ClockTime = Regex("""\b(\d{1,2}[:.]\d{2})(?:\s*([ap]\.?m\.?))?""", RegexOption.IGNORE_CASE)

    /** The few characters the compact island shows next to the camera. */
    fun short(kind: LiveKind, title: String, detail: String): String {
        val both = listOf(title, detail)
        val found = when (kind) {
            LiveKind.Navigation -> both.firstNotNullOfOrNull { Distance.find(it) }
                ?.let { "${it.groupValues[1]} ${it.groupValues[2].lowercase()}" }
            LiveKind.Ride, LiveKind.Delivery, LiveKind.Update ->
                both.firstNotNullOfOrNull { Minutes.find(it) }?.let { "${it.groupValues[1]} min" }
                    ?: both.firstNotNullOfOrNull { ClockTime.find(it) }?.value?.trim()
            LiveKind.Timer, LiveKind.Stopwatch, LiveKind.Recording ->
                both.firstNotNullOfOrNull { ClockTime.find(it) }?.groupValues?.get(1)
            LiveKind.Transfer -> both.firstNotNullOfOrNull { Percent.find(it) }?.let { "${it.groupValues[1]}%" }
            LiveKind.Flight -> both.firstNotNullOfOrNull { Minutes.find(it) }?.let { "${it.groupValues[1]} min" }
                ?: both.firstNotNullOfOrNull { ClockTime.find(it) }?.value?.trim()
        }
        if (found != null) return found
        val first = title.ifBlank { detail }.trim()
        return if (first.length <= 12) first else first.take(11).trimEnd() + "\u2026"
    }

    /** 0..1 from progress / max, or null. */
    fun progress(progress: Int, max: Int): Float? =
        if (max > 0) (progress.toFloat() / max).coerceIn(0f, 1f) else null

    fun accent(kind: LiveKind): Long = when (kind) {
        LiveKind.Navigation -> 0xFF30D158
        LiveKind.Ride -> 0xFFFFFFFF
        LiveKind.Delivery -> 0xFFFF9F0A
        LiveKind.Timer, LiveKind.Stopwatch -> 0xFFFF9F0A
        LiveKind.Update -> 0xFF0A84FF
        LiveKind.Transfer -> 0xFF0A84FF
        LiveKind.Recording -> 0xFFFF453A
        LiveKind.Flight -> 0xFFFFD60A
    }

    /** Button words that mean the activity is paused (it offers to carry on). */
    fun pausedBy(buttons: List<String>): Boolean = buttons.any {
        val b = it.lowercase()
        "resume" in b || b == "start" || "continue" in b || b == "play"
    }

    /** Buttons worth showing in the island: not Reply / Mark as read / Settings. */
    fun usefulButton(label: String, typesText: Boolean): Boolean {
        val b = label.trim().lowercase()
        if (b.isEmpty() || typesText) return false
        return Skipped.none { it in b }
    }

    private val Skipped = listOf("reply", "mark as read", "settings", "mute", "snooze", "turn off notifications", "hide")
}

/**
 * Turns ongoing notifications from navigation, ride, delivery and Clock apps
 * (and Android 16 Live Updates) into island live activities.
 */
object LiveActivities {

    /** Android 16 Notification.FLAG_PROMOTED_ONGOING. */
    private const val FLAG_PROMOTED_ONGOING = 0x00040000
    private const val EXTRA_REQUEST_PROMOTED = "android.requestPromotedOngoing"
    /** Samsung One UI Live Notifications (Now Bar). */
    private const val SAMSUNG_PREFIX = "android.ongoingActivityNoti"

    private val intents = ConcurrentHashMap<String, PendingIntent>()
    private val buttons = ConcurrentHashMap<String, List<PendingIntent>>()

    /** Presses the live activity's own button [index] (as shown in the island). */
    fun press(key: String, index: Int): Boolean {
        val intent = buttons[key]?.getOrNull(index) ?: return false
        return com.liquidglass.suite.dynamicbar.AppLaunch.send(null, intent)
    }

    /** Tap on the live activity: what the app itself opens from the notification. */
    fun intentFor(key: String): PendingIntent? = intents[key]

    /** Returns true when the notification became (or stayed) a live activity. */
    fun onPosted(context: Context, sbn: StatusBarNotification, appLabel: String, appIcon: ImageBitmap?): Boolean {
        if (!IslandPrefs.liveActivities.value) {
            onRemoved(sbn.key)
            return false
        }
        val n = sbn.notification
        val extras = n.extras ?: Bundle.EMPTY
        val samsung = extras.keySet().any { it.startsWith(SAMSUNG_PREFIX) }
        val promoted = (n.flags and FLAG_PROMOTED_ONGOING) != 0 ||
            extras.getBoolean(EXTRA_REQUEST_PROMOTED, false) || samsung
        val title = samsungText(extras, "primaryInfo") ?: text(extras, Notification.EXTRA_TITLE)
        val detail = samsungText(extras, "secondaryInfo")
            ?: text(extras, Notification.EXTRA_TEXT).ifBlank { text(extras, Notification.EXTRA_SUB_TEXT) }
        val media = extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
            n.category == Notification.CATEGORY_TRANSPORT
        val chronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val countDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
        val kind = LiveRules.classify(
            packageName = sbn.packageName,
            category = n.category,
            ongoing = sbn.isOngoing || (n.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0,
            promoted = promoted,
            chronometer = chronometer,
            countDown = countDown,
            media = media,
            text = "$title $detail",
            hasProgress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 ||
                extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false),
        )
        if (kind == null || (title.isBlank() && detail.isBlank() && !chronometer)) {
            onRemoved(sbn.key)
            return false
        }
        val progress = LiveRules.progress(
            extras.getInt(Notification.EXTRA_PROGRESS, 0),
            extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0),
        ) ?: LiveRules.progress(
            extras.getInt("$SAMSUNG_PREFIX.progress", 0),
            extras.getInt("$SAMSUNG_PREFIX.progressMax", 0),
        )
        n.contentIntent?.let { intents[sbn.key] = it }
        // The app's own buttons (Pause / Cancel, Exit navigation, Stop sharing, Call driver).
        val actions = n.actions.orEmpty().filter {
            LiveRules.usefulButton(it.title?.toString().orEmpty(), !it.remoteInputs.isNullOrEmpty()) && it.actionIntent != null
        }.take(2)
        buttons[sbn.key] = actions.map { it.actionIntent }
        val labels = actions.map { it.title.toString().trim() }
        val shortText = if (kind == LiveKind.Transfer && progress != null) {
            "${(progress * 100).toInt()}%"
        } else {
            LiveRules.short(kind, title, detail)
        }
        IslandController.setLive(
            IslandContent.Live(
                key = sbn.key,
                kind = kind,
                app = appLabel,
                packageName = sbn.packageName,
                icon = appIcon,
                art = largeIcon(context, n),
                title = title.ifBlank { appLabel },
                detail = detail,
                short = shortText,
                progress = progress,
                chronoBase = if (chronometer) n.`when` else 0L,
                countDown = countDown,
                accent = Color(LiveRules.accent(kind)),
                buttons = labels,
                paused = LiveRules.pausedBy(labels),
            )
        )
        return true
    }

    fun onRemoved(key: String) {
        intents.remove(key)
        buttons.remove(key)
        IslandController.clearLive(key)
    }

    fun clear() {
        intents.clear()
        buttons.clear()
        IslandController.clearAllLive()
    }

    private fun text(extras: Bundle, key: String): String =
        extras.getCharSequence(key)?.toString()?.trim().orEmpty()

    private fun samsungText(extras: Bundle, name: String): String? =
        extras.getCharSequence("$SAMSUNG_PREFIX.$name")?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    private fun largeIcon(context: Context, n: Notification): ImageBitmap? = runCatching {
        val icon: Icon = n.getLargeIcon() ?: return null
        val drawable = icon.loadDrawable(context) ?: return null
        drawable.toBitmap(96).asImageBitmap()
    }.getOrNull()

    private fun Drawable.toBitmap(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, size, size)
        draw(canvas)
        return bitmap
    }
}
