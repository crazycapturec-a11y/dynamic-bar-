package com.liquidglass.suite.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.ScreenState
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
        val power = app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        ScreenState.set(power?.isInteractive != false)
        if (isLocked(app)) IslandController.showLocked() else IslandController.clearLock()
        val watcher = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> {
                        ScreenState.set(true)
                        com.liquidglass.suite.dynamicbar.sources.NotificationRelay.refreshMedia()
                        if (isLocked(app)) IslandController.showLocked() else IslandController.clearLock()
                        show(app, preview = false)
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        ScreenState.set(false)
                        showing = false
                        IslandController.showLocked(force = true)
                    }
                    // Unlocked (PIN, fingerprint, face — on Samsung's lock screen or
                    // ours): the island plays the Face ID unlock.
                    Intent.ACTION_USER_PRESENT -> {
                        ScreenState.set(true)
                        IslandController.showUnlocked()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            ContextCompat.registerReceiver(app, watcher, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onSuccess { receiver = watcher }
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.applicationContext.unregisterReceiver(it) } }
        receiver = null
    }

    private fun isLocked(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true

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
