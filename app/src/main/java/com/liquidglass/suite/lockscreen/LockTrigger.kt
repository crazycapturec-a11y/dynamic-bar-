package com.liquidglass.suite.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.liquidglass.suite.standby.StandByActivity

/**
 * Watches the screen going on. When the phone is locked we put the iOS-style
 * lock screen on top of the real keyguard; swiping it up drops back to the
 * system keyguard, so the PIN / pattern / fingerprint still decide access.
 */
object LockTrigger {

    private var receiver: BroadcastReceiver? = null

    @Volatile
    var showing: Boolean = false

    fun start(context: Context) {
        if (receiver != null) return
        val app = context.applicationContext
        val watcher = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> show(app, preview = false)
                    Intent.ACTION_SCREEN_OFF -> showing = false
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(app, watcher, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onSuccess { receiver = watcher }
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.applicationContext.unregisterReceiver(it) } }
        receiver = null
    }

    fun show(context: Context, preview: Boolean) {
        LockPrefs.init(context)
        if (!preview && !LockPrefs.enabled.value) return
        if (showing) return
        // StandBy is already the lock screen while charging; do not cover it.
        if (!preview && StandByActivity.visible) return
        // Starting an activity from the background needs the overlay grant,
        // which is also why the island asks for it.
        if (!preview && !Settings.canDrawOverlays(context)) return

        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (!preview && keyguard?.isKeyguardLocked != true) return

        val intent = Intent(context, LockActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            .putExtra(LockActivity.EXTRA_PREVIEW, preview)
        runCatching { context.startActivity(intent) }
    }
}
