package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** What the phone app's call notification tells us: who is calling and how to answer. */
data class CallInfo(
    val key: String,
    val packageName: String,
    /** Contact name, or the number when the caller is not a contact. */
    val name: String,
    val photo: ImageBitmap?,
    val answer: PendingIntent?,
    val decline: PendingIntent?,
    val hangUp: PendingIntent?,
    /** A ringing call (it has an Answer button). */
    val incoming: Boolean,
    /** A phone-network call from the dialer, as opposed to WhatsApp, Telegram and the like. */
    val telephony: Boolean,
    /** The call notification's own Mute / Speaker / Hold buttons, when it has them. */
    val mute: PendingIntent? = null,
    val speaker: PendingIntent? = null,
    val hold: PendingIntent? = null,
    /** The notification says the call is on hold. */
    val onHold: Boolean = false,
)

/**
 * Reads call notifications. Android tells apps only *that* the phone rings,
 * not who is calling, and answering needs a permission many people never
 * grant — but the phone app's own call notification carries the caller's name
 * and photo and working Answer / Decline buttons, so the island uses those.
 * WhatsApp, Telegram, Meet and other calling apps post the same kind of
 * notification, so their calls show in the island too.
 */
object CallNotices {

    private val Dialers = setOf(
        "com.samsung.android.incallui", "com.samsung.android.dialer", "com.google.android.dialer",
        "com.android.incallui", "com.android.dialer", "com.android.server.telecom", "com.android.phone",
        "com.oneplus.dialer", "com.miui.voip", "com.android.contacts",
    )

    private const val EXTRA_CALL_PERSON = "android.callPerson"
    private const val EXTRA_ANSWER = "android.answerIntent"
    private const val EXTRA_DECLINE = "android.declineIntent"
    private const val EXTRA_HANG_UP = "android.hangUpIntent"

    @Volatile
    var current: CallInfo? = null
        private set

    /** True when this notification was a call (and the island now knows about it). */
    fun onPosted(context: Context, sbn: StatusBarNotification, appLabel: String): Boolean {
        val n = sbn.notification
        val dialer = sbn.packageName in Dialers
        if (n.category != Notification.CATEGORY_CALL && !(dialer && sbn.isOngoing)) return false
        val extras = n.extras ?: Bundle.EMPTY

        var personName: String? = null
        var personIcon: Icon? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val person = person(extras)
            personName = person?.name?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            personIcon = person?.icon
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val name = personName
            ?: title.takeIf { it.isNotEmpty() && !CallRules.isGeneric(it) }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.takeIf { !CallRules.isGeneric(it) }
            ?: if (dialer) "Unknown" else appLabel

        val actions = n.actions.orEmpty().map { (it.title?.toString().orEmpty()) to it.actionIntent }
        val answer = pending(extras, EXTRA_ANSWER)
            ?: actions.firstOrNull { CallRules.isAnswer(it.first) }?.second
        val decline = pending(extras, EXTRA_DECLINE)
            ?: actions.firstOrNull { CallRules.isDecline(it.first) }?.second
        val hangUp = pending(extras, EXTRA_HANG_UP)
            ?: actions.firstOrNull { CallRules.isHangUp(it.first) }?.second

        val photo = runCatching {
            val icon = personIcon ?: n.getLargeIcon()
            icon?.let { toBitmap(context, it) }
        }.getOrNull()

        val info = CallInfo(
            key = sbn.key,
            packageName = sbn.packageName,
            name = name,
            photo = photo,
            answer = answer,
            decline = decline,
            hangUp = hangUp,
            incoming = answer != null,
            telephony = dialer,
            mute = actions.firstOrNull { CallRules.isMute(it.first) }?.second,
            speaker = actions.firstOrNull { CallRules.isSpeaker(it.first) }?.second,
            hold = actions.firstOrNull { CallRules.isHold(it.first) }?.second,
            onHold = CallRules.saysOnHold(
                title + " " + extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
            ),
        )
        current = info
        PhoneWatcher.rememberContext(context)
        PhoneWatcher.onCallInfo(info)
        return true
    }

    fun onRemoved(key: String) {
        if (current?.key != key) return
        current = null
        PhoneWatcher.onCallInfo(null)
    }

    fun clear() {
        current = null
        PhoneWatcher.onCallInfo(null)
    }

    /** Presses one of the notification's own buttons. */
    fun send(intent: PendingIntent?): Boolean {
        return com.liquidglass.suite.dynamicbar.AppLaunch.send(null, intent)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
    private fun person(extras: Bundle): Person? {
        @Suppress("DEPRECATION")
        return runCatching { extras.get(EXTRA_CALL_PERSON) as? Person }.getOrNull()
    }

    private fun pending(extras: Bundle, key: String): PendingIntent? {
        @Suppress("DEPRECATION")
        return runCatching { extras.get(key) as? PendingIntent }.getOrNull()
    }

    private fun toBitmap(context: Context, icon: Icon): ImageBitmap? {
        val drawable = icon.loadDrawable(context) ?: return null
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, 120, 120)
        drawable.draw(Canvas(bitmap))
        return bitmap.asImageBitmap()
    }
}

/** Words on call notifications (pure, unit tested). */
internal object CallRules {

    private val Generic = listOf(
        "incoming call", "incoming voice call", "incoming video call", "ongoing call", "calling",
        "call in progress", "on call", "dialing", "dialling", "phone", "wi-fi call", "wifi call",
    )

    fun isGeneric(text: String): Boolean {
        val t = text.trim().lowercase()
        return t.isEmpty() || Generic.any { t == it || t.startsWith("$it ") || t.startsWith("$it\u2026") }
    }

    fun isAnswer(title: String): Boolean = title.lowercase().let {
        "answer" in it || "accept" in it || "pick up" in it
    }

    fun isDecline(title: String): Boolean = title.lowercase().let {
        "decline" in it || "reject" in it || "dismiss" in it
    }

    fun isHangUp(title: String): Boolean = title.lowercase().let {
        "hang up" in it || "end call" in it || it == "end" || "hangup" in it
    }

    fun isMute(title: String): Boolean = title.lowercase().let { "mute" in it || it == "mic" }

    fun isSpeaker(title: String): Boolean = title.lowercase().let { "speaker" in it || "loudspeaker" in it }

    fun isHold(title: String): Boolean = title.lowercase().let { "hold" in it }

    fun saysOnHold(text: String): Boolean = text.lowercase().let { "on hold" in it || "call held" in it }
}
