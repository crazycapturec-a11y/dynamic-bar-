package com.liquidglass.suite.dynamicbar.sources

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.TelecomManager
import com.liquidglass.suite.dynamicbar.IslandController

/** Answer / decline, with a dialer fallback when the permission is missing. */
object CallActions {

    fun answer(context: Context) {
        if (!PhoneWatcher.canAnswer(context)) {
            openDialer(context)
            return
        }
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        runCatching { telecom?.acceptRingingCall() }
            .onFailure { openDialer(context) }
    }

    @Suppress("DEPRECATION")
    fun decline(context: Context) {
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        runCatching { telecom?.endCall() }
        IslandController.setCall(null)
    }

    fun openDialer(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
