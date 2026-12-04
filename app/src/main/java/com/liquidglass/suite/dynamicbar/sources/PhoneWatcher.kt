package com.liquidglass.suite.dynamicbar.sources

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs

/**
 * Real call state: ringing, active and idle. Answer / decline are attempted
 * through TelecomManager when ANSWER_PHONE_CALLS is granted; otherwise the
 * island only shows the call and tapping it opens the dialer.
 */
object PhoneWatcher {

    private var callback: Any? = null
    private var startedAt = 0L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    fun canAnswer(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED

    fun start(context: Context) {
        if (callback != null || !hasPermission(context) || !IslandPrefs.calls.value) return

        val manager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        val answer = canAnswer(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    handle(state, answer)
                }
            }
            runCatching {
                manager.registerTelephonyCallback(ContextCompat.getMainExecutor(context), cb)
            }
            callback = cb
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handle(state, answer)
                }
            }
            @Suppress("DEPRECATION")
            runCatching { manager.listen(listener, PhoneStateListener.LISTEN_CALL_STATE) }
            callback = listener
        }
    }

    private fun handle(state: Int, answer: Boolean) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                startedAt = 0L
                IslandController.setCall(
                    IslandContent.Call(
                        name = "Incoming call",
                        incoming = true,
                        canAnswer = answer,
                    )
                )
            }

            TelephonyManager.CALL_STATE_OFFHOOK -> {
                if (startedAt == 0L) startedAt = System.currentTimeMillis()
                IslandController.setCall(
                    IslandContent.Call(
                        name = "On call",
                        incoming = false,
                        startedAtMs = startedAt,
                        canAnswer = answer,
                    )
                )
            }

            else -> {
                startedAt = 0L
                IslandController.setCall(null)
            }
        }
    }
}
