package com.liquidglass.suite.dynamicbar.sources

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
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
 *
 * [start] and [stop] are idempotent; the island service calls them whenever the
 * Calls switch changes, and Settings calls [refresh] after a permission grant.
 */
object PhoneWatcher {

    private var manager: TelephonyManager? = null
    private var callback: Any? = null
    private var appContext: Context? = null
    private var startedAt = 0L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    fun canAnswer(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // READ_PHONE_STATE is checked just below.
    fun start(context: Context) {
        if (callback != null || !IslandPrefs.calls.value) return
        val app = context.applicationContext
        if (!hasPermission(app)) return

        val telephony = app.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        appContext = app

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) = handle(state)
            }
            runCatching {
                telephony.registerTelephonyCallback(ContextCompat.getMainExecutor(app), cb)
            }.onSuccess {
                callback = cb
                manager = telephony
            }
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) = handle(state)
            }
            @Suppress("DEPRECATION")
            runCatching { telephony.listen(listener, PhoneStateListener.LISTEN_CALL_STATE) }
                .onSuccess {
                    callback = listener
                    manager = telephony
                }
        }
    }

    fun stop() {
        val telephony = manager
        when (val cb = callback) {
            null -> Unit
            is PhoneStateListener -> {
                @Suppress("DEPRECATION")
                runCatching { telephony?.listen(cb, PhoneStateListener.LISTEN_NONE) }
            }
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && cb is TelephonyCallback) {
                runCatching { telephony?.unregisterTelephonyCallback(cb) }
            }
        }
        callback = null
        manager = null
        startedAt = 0L
        IslandController.setCall(null)
    }

    /** Re-registers so a permission granted after the service started takes effect. */
    fun refresh(context: Context) {
        stop()
        start(context)
    }

    private fun handle(state: Int) {
        // Read every time: the answer permission can be granted mid-session.
        val answer = appContext?.let { canAnswer(it) } ?: false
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
                if (startedAt == 0L) startedAt = SystemClock.elapsedRealtime()
                IslandController.setCall(
                    IslandContent.Call(
                        name = "On call",
                        incoming = false,
                        startedAt = startedAt,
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
