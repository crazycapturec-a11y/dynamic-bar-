package com.liquidglass.suite.dynamicbar.sources

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

/** Answer / decline, with a dialer fallback when the permission or API is missing. */
object CallActions {

    // The permission is checked on the line above each call; lint cannot see
    // through the helper.
    /**
     * Answers the ringing call: the phone app's own Answer button from its
     * notification first (needs no permission and works on Samsung), then
     * Android's answer call, and failing both the incoming-call screen itself
     * — never the dial pad.
     */
    @SuppressLint("MissingPermission")
    fun answer(context: Context) {
        if (CallNotices.send(CallNotices.current?.answer)) return
        if (hasAnswerPermission(context)) {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            @Suppress("DEPRECATION")
            val accepted = telecom != null && runCatching { telecom.acceptRingingCall() }.isSuccess
            if (accepted) return
        }
        openCallScreen(context)
    }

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
        val button = if (call?.incoming == true) call.decline ?: call.hangUp else call?.hangUp ?: call?.decline
        if (CallNotices.send(button)) return
        val ended = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            hasAnswerPermission(context) &&
            endCallApi28(context)
        if (!ended) openCallScreen(context)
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
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun hasAnswerPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
}
