package com.liquidglass.suite.dynamicbar

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.liquidglass.suite.lockscreen.DepthCaptureService

/**
 * Opens apps from the island. The island lives in a service window, and
 * Android blocks activity starts from the background unless the start comes
 * from the bound accessibility service or explicitly passes on our right to
 * start activities (Android 14+), so every launch goes through here.
 */
object AppLaunch {

    /** Sender-side permission to start the activity behind a PendingIntent (Android 14+). */
    fun options(): Bundle? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            .toBundle()
    } else {
        null
    }

    /** Sends an app's own intent (a notification tap, a call's Answer). */
    fun send(context: Context?, intent: PendingIntent?): Boolean {
        if (intent == null) return false
        val host = DepthCaptureService.overlayContext() ?: context
        return runCatching { intent.send(host, 0, null, null, null, null, options()) }.isSuccess ||
            runCatching { intent.send() }.isSuccess
    }

    /** Starts an activity, from the accessibility service when it is on. */
    fun start(context: Context, intent: Intent): Boolean {
        val launch = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val host = DepthCaptureService.overlayContext()
        if (host != null && runCatching { host.startActivity(launch) }.isSuccess) return true
        return runCatching { context.startActivity(launch) }.isSuccess
    }

    /** Opens an app at its main screen. */
    fun app(context: Context, packageName: String?): Boolean {
        val intent = packageName?.let { context.packageManager.getLaunchIntentForPackage(it) } ?: return false
        return start(context, intent)
    }
}
