package com.liquidglass.suite.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.liquidglass.suite.MainActivity
import com.liquidglass.suite.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Time and JSON helpers for the summary. Pure, unit tested. */
object SummaryMath {

    const val MAX_TIMES = 6

    fun decodeTimes(raw: String): List<Int> = raw.split(',')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 0 until 24 * 60 }
        .distinct()
        .sorted()
        .take(MAX_TIMES)

    fun encodeTimes(times: List<Int>): String =
        times.filter { it in 0 until 24 * 60 }.distinct().sorted().take(MAX_TIMES).joinToString(",")

    fun label(minutes: Int): String =
        "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}"

    /** The next moment after [nowMillis] that matches one of [times] (minutes after midnight). */
    fun nextAt(nowMillis: Long, times: List<Int>, zone: ZoneId): Long? {
        if (times.isEmpty()) return null
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val today = now.toLocalDate()
        for (dayOffset in 0..1) {
            val day: LocalDate = today.plusDays(dayOffset.toLong())
            for (minutes in times.sorted()) {
                val at = day.atTime(LocalTime.of(minutes / 60, minutes % 60)).atZone(zone).toInstant().toEpochMilli()
                if (at > nowMillis) return at
            }
        }
        return null
    }

    /** A time for a new summary slot: midday between the existing ones, or noon. */
    fun suggestNew(times: List<Int>): Int {
        if (times.isEmpty()) return 12 * 60
        val sorted = times.sorted()
        var bestGap = -1
        var best = 12 * 60
        for (i in sorted.indices) {
            val start = sorted[i]
            val end = if (i + 1 < sorted.size) sorted[i + 1] else sorted[0] + 24 * 60
            val gap = end - start
            if (gap > bestGap) {
                bestGap = gap
                best = (start + gap / 2) % (24 * 60)
            }
        }
        return (best / 15) * 15
    }

    fun decodeRules(raw: String): Map<String, AppRule> = runCatching {
        val json = JSONObject(raw)
        val out = mutableMapOf<String, AppRule>()
        json.keys().forEach { key ->
            val rule = runCatching { AppRule.valueOf(json.getString(key)) }.getOrNull()
            if (rule != null && rule != AppRule.Default) out[key] = rule
        }
        out.toMap()
    }.getOrDefault(emptyMap())
}

/** One notification waiting for the summary. */
data class HeldNotice(val packageName: String, val app: String, val title: String, val body: String, val at: Long)

/**
 * Notifications held back for the Scheduled Summary. Kept on disk as JSON so a
 * restart of the app does not lose them.
 */
object SummaryStore {

    private const val FILE = "summary_store"
    private const val KEY = "held"
    private const val MAX = 60

    private val _held = MutableStateFlow<List<HeldNotice>>(emptyList())
    val held: StateFlow<List<HeldNotice>> = _held.asStateFlow()

    @Volatile
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        _held.value = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                HeldNotice(
                    packageName = o.optString("p"),
                    app = o.optString("a"),
                    title = o.optString("t"),
                    body = o.optString("b"),
                    at = o.optLong("w"),
                )
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(context: Context, notice: HeldNotice) {
        load(context)
        val next = (_held.value.filterNot {
            it.packageName == notice.packageName && it.title == notice.title && it.body == notice.body
        } + notice).takeLast(MAX)
        save(context, next)
    }

    @Synchronized
    fun take(context: Context): List<HeldNotice> {
        load(context)
        val items = _held.value
        save(context, emptyList())
        return items
    }

    private fun save(context: Context, items: List<HeldNotice>) {
        _held.value = items
        val array = JSONArray()
        items.forEach { n ->
            array.put(
                JSONObject()
                    .put("p", n.packageName)
                    .put("a", n.app)
                    .put("t", n.title)
                    .put("b", n.body)
                    .put("w", n.at)
            )
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}

/** Sets the alarm for the next summary and posts the summary when it fires. */
object SummaryScheduler {

    const val CHANNEL_ID = "summary"
    const val NOTIFICATION_TAG = "liquid_summary"
    private const val NOTIFICATION_ID = 7310
    private const val REQUEST = 7311

    fun reschedule(context: Context) {
        val app = context.applicationContext
        NotifyPrefs.init(app)
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(app)
        alarms.cancel(pending)
        if (!NotifyPrefs.summary.value) return
        val at = SummaryMath.nextAt(System.currentTimeMillis(), NotifyPrefs.summaryTimes(), ZoneId.systemDefault())
            ?: return
        // Inexact on purpose: needs no special permission and saves battery.
        runCatching { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending) }
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, SummaryReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Posts everything held as one notification. */
    fun deliver(context: Context) {
        val items = SummaryStore.take(context)
        if (items.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Scheduled Summary", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Notifications from the apps you picked, at the times you chose"
            }
        )
        val apps = items.map { it.app }.distinct()
        val headline = when (apps.size) {
            1 -> apps[0]
            2 -> "${apps[0]} and ${apps[1]}"
            else -> "${apps[0]}, ${apps[1]} and ${apps.size - 2} more"
        }
        val style = NotificationCompat.InboxStyle()
        items.takeLast(7).reversed().forEach { item ->
            val line = listOf(item.title, item.body).filter { it.isNotBlank() }.joinToString(": ")
            style.addLine("${item.app} \u00b7 $line")
        }
        if (items.size > 7) style.setSummaryText("+${items.size - 7} more")
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_glass)
            .setContentTitle("Scheduled Summary")
            .setContentText("${items.size} notifications from $headline")
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .build()
        runCatching { manager.notify(NOTIFICATION_TAG, NOTIFICATION_ID, notification) }
    }
}

class SummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        NotifyPrefs.init(app)
        if (NotifyPrefs.summary.value) SummaryScheduler.deliver(app)
        SummaryScheduler.reschedule(app)
    }
}
