package com.liquidglass.suite.standby

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Opens StandBy when the charger goes in on a locked phone. Starting an activity
 * from the background needs the "display over other apps" grant, which the
 * island already asks for.
 *
 * Since Android 8 a receiver declared in the manifest never gets
 * POWER_CONNECTED / POWER_DISCONNECTED, so this is registered at runtime by the
 * island service ([register] / [unregister]). StandBy therefore works while the
 * island is running, like the lock screen.
 */
class StandByTrigger : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                StandByPrefs.init(context)
                if (!StandByPrefs.enabled.value) return
                if (!Settings.canDrawOverlays(context)) return
                if (!isLocked(context)) return
                if (!isCharging(context)) return
                show(context)
            }

            Intent.ACTION_POWER_DISCONNECTED -> StandByActivity.dismiss()
        }
    }

    companion object {
        private var registered: StandByTrigger? = null

        fun register(context: Context) {
            if (registered != null) return
            val receiver = StandByTrigger()
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            runCatching {
                ContextCompat.registerReceiver(
                    context.applicationContext,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }.onSuccess { registered = receiver }
        }

        fun unregister(context: Context) {
            registered?.let { runCatching { context.applicationContext.unregisterReceiver(it) } }
            registered = null
        }

        fun show(context: Context, preview: Boolean = false) {
            val intent = Intent(context, StandByActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                .putExtra(StandByActivity.EXTRA_PREVIEW, preview)
            runCatching { context.startActivity(intent) }
        }
    }
}
