package com.liquidglass.suite.dynamicbar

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

    private fun openSource(context: Context) {
        val content = IslandController.content.value
        if (content is IslandContent.Call) {
            CallActions.openDialer(context)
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
