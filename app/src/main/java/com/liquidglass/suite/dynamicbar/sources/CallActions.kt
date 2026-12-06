package com.liquidglass.suite.dynamicbar.sources

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.liquidglass.suite.dynamicbar.AnswerCallActivity
import com.liquidglass.suite.dynamicbar.AppLaunch

/** Answer / decline, with a dialer fallback when the permission or API is missing. */
object CallActions {

    private val main = Handler(Looper.getMainLooper())

    /**
     * Answers the ringing call.
     *
     * Phone calls: Android's own answer when the island may manage calls
     * (the only way that works on every phone); otherwise the phone app's
     * Answer button from its notification, and if the phone is still ringing
     * a moment later, the one-time "Allow … to manage phone calls?" popup,
     * which answers the call as soon as you allow it.
     *
     * WhatsApp, Telegram and other app calls: that app's own Answer button.
     */
    fun answer(context: Context) {
        val app = context.applicationContext
        val call = CallNotices.current
        if (call != null && !call.telephony && !PhoneWatcher.isPhoneRinging) {
            if (!CallNotices.send(call.answer)) openCallApp(app, call.packageName)
            return
        }
        if (acceptByTelecom(app)) return

        val sent = CallNotices.send(call?.answer)
        if (!sent) {
            AnswerCallActivity.start(app)
            return
        }
        main.postDelayed({ if (PhoneWatcher.isRinging) AnswerCallActivity.start(app) }, CHECK_MS)
    }

    /** TelecomManager.acceptRingingCall: needs ANSWER_PHONE_CALLS. */
    @SuppressLint("MissingPermission") // Checked on the first line.
    fun acceptByTelecom(context: Context): Boolean {
        if (!hasAnswerPermission(context)) return false
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
        @Suppress("DEPRECATION")
        return runCatching { telecom.acceptRingingCall() }.isSuccess
    }

    private fun openCallApp(context: Context, packageName: String) {
        if (!AppLaunch.app(context, packageName)) openCallScreen(context)
    }

    private const val CHECK_MS = 1_200L

    /** The phone app's call screen (incoming or in a call); the dialer only as a last resort. */
    @SuppressLint("MissingPermission")
    fun openCallScreen(context: Context) {
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val shown = telecom != null && PhoneWatcher.hasPermission(context) &&
            runCatching { telecom.showInCallScreen(false) }.isSuccess
        if (!shown) openDialer(context)
    }

    /**
     * Hangs up or rejects the call. TelecomManager.endCall only exists on
     * Android 9+ and needs ANSWER_PHONE_CALLS; when it is unavailable or the
     * system refuses, the call card stays up (the phone is still ringing) and
     * the dialer opens instead of pretending the call ended.
     */
    @SuppressLint("MissingPermission")
    fun decline(context: Context) {
        val call = CallNotices.current
        val phoneCall = call == null || call.telephony || PhoneWatcher.isPhoneRinging || PhoneWatcher.isOffHook
        if (phoneCall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            hasAnswerPermission(context) && endCallApi28(context)
        ) return
        val button = if (call?.incoming == true) call.decline ?: call.hangUp else call?.hangUp ?: call?.decline
        if (CallNotices.send(button)) return
        openCallScreen(context)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun endCallApi28(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            ?: return false
        return runCatching { telecom.endCall() }.getOrDefault(false)
    }

    fun openDialer(context: Context) {
        AppLaunch.start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
    }

    private fun hasAnswerPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
}
