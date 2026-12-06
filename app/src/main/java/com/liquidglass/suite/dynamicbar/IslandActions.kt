package com.liquidglass.suite.dynamicbar

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.liquidglass.suite.dynamicbar.sources.BatteryWatcher
import com.liquidglass.suite.dynamicbar.sources.CallActions
import com.liquidglass.suite.dynamicbar.sources.LiveActivities
import com.liquidglass.suite.dynamicbar.sources.MediaActions

enum class IslandAction {
    PlayPause,
    Next,
    Previous,
    Answer,
    Decline,
    OpenSource,
    DismissNotice,
    CancelTimer,
    ToggleTorch,
    DismissStatus,
    PlaySuggested,
    CopyCode,
    /** Long press on the idle island: its settings. */
    OpenSettings,
}

/** Routes taps inside the island to the right system action. */
object IslandActions {

    fun handle(context: Context, action: IslandAction) {
        when (action) {
            IslandAction.PlayPause -> MediaActions.toggle()
            IslandAction.Next -> MediaActions.next()
            IslandAction.Previous -> MediaActions.previous()
            IslandAction.Answer -> CallActions.answer(context)
            IslandAction.Decline -> CallActions.decline(context)
            IslandAction.DismissNotice -> IslandController.clearNotice()
            IslandAction.CancelTimer -> IslandController.cancelTimer()
            IslandAction.ToggleTorch -> QuickSettings.toggleTorch(context)
            IslandAction.DismissStatus -> dismissStatus()
            IslandAction.OpenSource -> openSource(context)
            IslandAction.CopyCode -> {
                val status = IslandController.content.value as? IslandContent.Status
                if (status?.kind == StatusKind.Code) {
                    SecurityCodes.copy(context, status.title)
                    IslandController.clearStatus(StatusKind.Code)
                }
            }
            IslandAction.OpenSettings -> runCatching {
                context.startActivity(
                    Intent(context, com.liquidglass.suite.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            IslandAction.PlaySuggested -> {
                MediaActions.resume(context)
                IslandController.clearStatus(StatusKind.Headset)
            }
        }
    }

    /** Starts the island timer; when it ends the phone plays the notification sound and buzzes. */
    fun startTimer(context: Context, minutes: Int) {
        val app = context.applicationContext
        IslandController.startTimer(minutes) { alertTimerDone(app) }
    }

    private fun alertTimerDone(context: Context) {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(context, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                play()
            }
        }
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1))
        }
    }

    private fun dismissStatus() {
        val status = IslandController.content.value as? IslandContent.Status ?: return
        if (status.kind == StatusKind.LowBattery) {
            BatteryWatcher.dismissLowBattery()
        } else {
            IslandController.clearStatus(status.kind)
        }
    }

    /** Opens what the app's own notification opens (the trip, the route, the timer). */
    fun openLive(context: Context, live: IslandContent.Live) {
        val pending = LiveActivities.intentFor(live.key)
        val sent = pending != null && runCatching {
            val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle()
            } else {
                null
            }
            pending.send(context, 0, null, null, null, null, options)
        }.isSuccess
        if (sent) return
        val intent = context.packageManager.getLaunchIntentForPackage(live.packageName) ?: return
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun openSource(context: Context) {
        val content = IslandController.content.value
        if (content is IslandContent.Call) {
            val call = com.liquidglass.suite.dynamicbar.sources.CallNotices.current
            val app = call?.takeIf { !it.telephony }?.packageName
                ?.let { context.packageManager.getLaunchIntentForPackage(it) }
            if (app != null) {
                runCatching { context.startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            } else {
                CallActions.openCallScreen(context)
            }
            return
        }
        if (content is IslandContent.Live) {
            openLive(context, content)
            return
        }

        val target = when (content) {
            is IslandContent.Music -> content.packageName
            is IslandContent.Notice -> content.packageName
            else -> null
        }
        IslandController.clearNotice()

        val intent = target?.let { context.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
