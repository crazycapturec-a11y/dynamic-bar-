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
import com.liquidglass.suite.dynamicbar.sources.LiveActivities
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.dynamicbar.sources.NotificationRelay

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
    /** Pull the island down: Control Centre. */
    OpenControlCenter,
    /** Double-tap the island: a screenshot without the island in it. */
    Screenshot,
    /** AirPlay button on the player: the phone's cast / audio output screen. */
    Cast,
    /** ☆ on the player: the app's own Like / Favourite button. */
    ToggleLike,
    /** Orange button on the timer: pause / carry on. */
    PauseTimer,
    /** Pull the island down (iOS 27): the "Search or Ask" bar. */
    OpenSearch,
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
            IslandAction.OpenSettings -> {
                AppLaunch.start(context, Intent(context, com.liquidglass.suite.MainActivity::class.java))
            }
            IslandAction.Screenshot -> IslandScreenshot.take(context)
            IslandAction.Cast -> QuickSettings.openCast(context)
            IslandAction.OpenControlCenter ->
                com.liquidglass.suite.ui.PanelOverlay.show(context, com.liquidglass.suite.ui.PanelKind.Control)
            IslandAction.ToggleLike -> {
                val music = IslandController.content.value as? IslandContent.Music
                    ?: IslandController.nowPlaying.value
                // A player without a Like button: open it, so the song can be saved there.
                if (!MediaActions.like(music?.likeAction)) {
                    if (!AppLaunch.app(context, music?.packageName)) goHome(context)
                }
            }
            IslandAction.PauseTimer -> IslandController.toggleTimerPause()
            IslandAction.OpenSearch -> com.liquidglass.suite.ui.IslandSearchActivity.open(context)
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
        if (AppLaunch.send(context, LiveActivities.intentFor(live.key))) return
        AppLaunch.app(context, live.packageName)
    }

    private fun openSource(context: Context) {
        when (val content = IslandController.content.value) {
            is IslandContent.Call -> {
                val call = com.liquidglass.suite.dynamicbar.sources.CallNotices.current
                val app = call?.takeIf { !it.telephony }?.packageName
                if (!AppLaunch.app(context, app)) CallActions.openCallScreen(context)
            }
            is IslandContent.Live -> openLive(context, content)
            is IslandContent.Notice -> {
                IslandController.clearNotice()
                // Like tapping it in the shade: straight into that chat / email / post.
                val key = content.key
                if (key != null && NotificationRelay.open(context, key)) return
                if (!AppLaunch.app(context, content.packageName)) goHome(context)
            }
            is IslandContent.Music -> if (!AppLaunch.app(context, content.packageName)) goHome(context)
            else -> goHome(context)
        }
    }

    private fun goHome(context: Context) {
        AppLaunch.start(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
    }
}
