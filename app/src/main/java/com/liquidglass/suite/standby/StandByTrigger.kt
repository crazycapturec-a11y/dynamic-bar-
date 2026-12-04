package com.liquidglass.suite.standby

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Opens StandBy when the charger goes in on a locked phone. Starting an activity
 * from the background needs the "display over other apps" grant, which the
 * island already asks for.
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

            Intent.ACTION_POWER_DISCONNECTED -> StandByActivity.dismiss(context)
        }
    }

    companion object {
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
