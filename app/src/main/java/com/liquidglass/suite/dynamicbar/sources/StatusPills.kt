package com.liquidglass.suite.dynamicbar.sources

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.app.NotificationManager
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.Color
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.StatusAction
import com.liquidglass.suite.dynamicbar.StatusKind
import com.liquidglass.suite.notify.SmartPrefs

/**
 * The small iOS-style pills that slide out when something changes: ringer
 * flipping to silent, the torch coming on, a VPN connecting or headphones going
 * in. Each one is a separate watcher so it can be switched off on its own.
 */
object StatusPills {

    fun start(context: Context) {
        val pills = IslandPrefs.pills.value
        if (pills && IslandPrefs.ringerPill.value) RingerPill.start(context)
        if (pills && IslandPrefs.torchPill.value) TorchPill.start(context)
        if (pills && IslandPrefs.vpnPill.value) VpnPill.start(context)
        // The headphone watcher also drives the Play suggestion.
        if ((pills && IslandPrefs.headsetPill.value) || IslandPrefs.playSuggestion.value) HeadsetPill.start(context)
        if (pills && SmartPrefs.focusPill.value) FocusPill.start(context)
        if (SmartPrefs.privacyDots.value) PrivacyWatch.start(context)
        // Hotspot, watches / accessories, the music card's output line.
        SystemEvents.start(context)
    }

    fun stop(context: Context) {
        RingerPill.stop(context)
        TorchPill.stop(context)
        VpnPill.stop(context)
        HeadsetPill.stop(context)
        FocusPill.stop(context)
        PrivacyWatch.stop(context)
        SystemEvents.stop(context)
    }
}

/* ------------------------------------------------------------------ */
/* Focus: Do Not Disturb on / off                                      */
/* ------------------------------------------------------------------ */

private object FocusPill {

    private const val SHOW_MS = 3_500L
    private var receiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())

    fun start(context: Context) {
        if (receiver != null) return
        val app = context.applicationContext
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                show(manager.currentInterruptionFilter)
            }
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                app,
                r,
                IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onSuccess { receiver = r }
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.applicationContext.unregisterReceiver(it) } }
        receiver = null
        handler.removeCallbacksAndMessages(null)
        IslandController.clearStatus(StatusKind.Focus)
    }

    private fun show(filter: Int) {
        val on = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        IslandController.showStatus(
            IslandContent.Status(
                kind = StatusKind.Focus,
                title = if (on) "Do Not Disturb" else "Focus Off",
                detail = when (filter) {
                    NotificationManager.INTERRUPTION_FILTER_NONE -> "Total silence"
                    NotificationManager.INTERRUPTION_FILTER_ALARMS -> "Alarms only"
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "Priority only"
                    else -> "Notifications are back on"
                },
                accent = if (on) Color(0xFF5E5CE6) else Color(0xFF8E8E93),
            )
        )
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ IslandController.clearStatus(StatusKind.Focus) }, IslandPrefs.systemHoldMs(SHOW_MS))
    }
}

/* ------------------------------------------------------------------ */
/* Ringer: silent / vibrate / back on                                  */
/* ------------------------------------------------------------------ */

private object RingerPill {

    private const val SHOW_MS = 3_500L
    private var receiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())

    fun start(context: Context) {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val mode = intent?.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1) ?: -1
                if (mode >= 0) show(mode)
            }
        }
        runCatching {
            context.registerReceiver(r, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION))
        }.onSuccess { receiver = r }
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        handler.removeCallbacksAndMessages(null)
        IslandController.clearStatus(StatusKind.Ringer)
    }

    private fun show(mode: Int) {
        val title: String
        val detail: String
        val accent: Color
        when (mode) {
            AudioManager.RINGER_MODE_SILENT -> {
                title = "Silent"
                detail = "Ringer off \u2014 alarms still ring"
                accent = Color(0xFFFF9F0A)
            }

            AudioManager.RINGER_MODE_VIBRATE -> {
                title = "Vibrate"
                detail = "Calls and alerts vibrate"
                accent = Color(0xFFBF5AF2)
            }

            else -> {
                title = "Ringer on"
                detail = "Sound is back on"
                accent = Color(0xFF30D158)
            }
        }
        IslandController.showStatus(
            IslandContent.Status(StatusKind.Ringer, title, detail, accent)
        )
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ IslandController.clearStatus(StatusKind.Ringer) }, IslandPrefs.systemHoldMs(SHOW_MS))
    }
}

/* ------------------------------------------------------------------ */
/* Torch: stays while the light is on                                  */
/* ------------------------------------------------------------------ */

private object TorchPill {

    private var manager: CameraManager? = null
    private var callback: CameraManager.TorchCallback? = null

    fun start(context: Context) {
        if (callback != null) return
        val cameras = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return

        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                // Keep the Control Centre tile in step with the real light.
                QuickSettings.syncTorch(enabled)
                if (enabled) {
                    IslandController.showStatus(
                        IslandContent.Status(
                            kind = StatusKind.Torch,
                            title = "Torch on",
                            detail = "Flashlight is on",
                            accent = Color(0xFFFFD60A),
                            action = StatusAction.TurnOffTorch,
                        )
                    )
                } else {
                    IslandController.clearStatus(StatusKind.Torch)
                }
            }
        }

        runCatching { cameras.registerTorchCallback(cb, Handler(Looper.getMainLooper())) }
            .onSuccess {
                manager = cameras
                callback = cb
            }
    }

    fun stop(context: Context) {
        val cameras = manager
        val cb = callback
        if (cameras != null && cb != null) {
            runCatching { cameras.unregisterTorchCallback(cb) }
        }
        manager = null
        callback = null
        IslandController.clearStatus(StatusKind.Torch)
    }
}

/* ------------------------------------------------------------------ */
/* VPN: a short pill when a tunnel comes up                            */
/* ------------------------------------------------------------------ */

private object VpnPill {

    private const val SHOW_MS = 6_000L
    private var receiver: BroadcastReceiver? = null
    private var connected = false
    private val handler = Handler(Looper.getMainLooper())

    fun start(context: Context) {
        if (receiver != null) return
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        connected = hasVpn(manager)

        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val now = hasVpn(manager)
                if (now == connected) return
                connected = now
                if (now) show() else hide()
            }
        }
        // CONNECTIVITY_ACTION still fires for runtime receivers on every network change.
        @Suppress("DEPRECATION")
        runCatching {
            context.registerReceiver(r, IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION))
        }.onSuccess { receiver = r }
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        connected = false
        handler.removeCallbacksAndMessages(null)
        IslandController.clearStatus(StatusKind.Vpn)
    }

    private fun hasVpn(manager: ConnectivityManager): Boolean = runCatching {
        manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }.getOrDefault(false)

    private fun show() {
        IslandController.showStatus(
            IslandContent.Status(
                kind = StatusKind.Vpn,
                title = "VPN on",
                detail = "Traffic is routed through your VPN",
                accent = Color(0xFF5B8CFF),
            )
        )
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ IslandController.clearStatus(StatusKind.Vpn) }, IslandPrefs.systemHoldMs(SHOW_MS))
    }

    private fun hide() {
        handler.removeCallbacksAndMessages(null)
        IslandController.clearStatus(StatusKind.Vpn)
    }
}

/* ------------------------------------------------------------------ */
/* Headphones / buds going in and out                                  */
/* ------------------------------------------------------------------ */

private object HeadsetPill {

    private const val SHOW_MS = 5_000L
    private const val SUGGEST_MS = 8_000L
    private val accent = Color(0xFFBF5AF2)
    private val Headsets = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_USB_HEADSET,
    )

    private var manager: AudioManager? = null
    private var callback: AudioDeviceCallback? = null
    private var current = ""
    private val handler = Handler(Looper.getMainLooper())
    /** Separate, so showing a pill does not cancel the battery look-up. */
    private val batteryHandler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null

    fun start(context: Context) {
        if (callback != null) return
        appContext = context.applicationContext
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        current = describe(audio)

        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
        }

        runCatching { audio.registerAudioDeviceCallback(cb, handler) }
            .onSuccess {
                manager = audio
                callback = cb
            }
    }

    fun stop(context: Context) {
        val audio = manager
        val cb = callback
        if (audio != null && cb != null) {
            runCatching { audio.unregisterAudioDeviceCallback(cb) }
        }
        manager = null
        callback = null
        current = ""
        handler.removeCallbacksAndMessages(null)
        batteryHandler.removeCallbacksAndMessages(null)
        appContext = null
        IslandController.clearStatus(StatusKind.Headset)
    }

    private fun refresh() {
        val audio = manager ?: return
        val label = describe(audio)
        if (label == current) return

        val wasConnected = current.isNotEmpty()
        current = label
        if (label.isEmpty()) {
            if (!wasConnected) return
            if (!pillOn()) return
            show("Headphones out", "Audio is back on the speaker")
            return
        }
        // iPhone: connecting buds or a speaker suggests the last song, tap to play.
        val last = IslandController.lastPlayed.value
        val playing = IslandController.nowPlaying.value?.playing == true
        if (IslandPrefs.playSuggestion.value && last != null && !playing) {
            show(
                title = last.title,
                detail = "$label connected" + if (last.artist.isNotBlank()) " \u00b7 ${last.artist}" else "",
                action = StatusAction.PlayMusic,
                artwork = last.artwork,
                showMs = SUGGEST_MS,
                color = last.accent,
            )
        } else if (pillOn()) {
            show("$label connected", "Audio switched to $label")
            lookUpBattery(label)
        }
    }

    /**
     * AirPods-style: once the buds report their charge (a second or two after
     * connecting), the pill shows it with a battery ring.
     */
    private fun lookUpBattery(label: String) {
        val context = appContext ?: return
        batteryHandler.removeCallbacksAndMessages(null)
        val attempts = longArrayOf(900L, 2_500L, 4_200L)
        attempts.forEach { wait ->
            batteryHandler.postDelayed({
                if (current != label) return@postDelayed
                val shown = IslandController.content.value as? IslandContent.Status
                if (shown == null || shown.kind != StatusKind.Headset || shown.action != null) return@postDelayed
                if (leadingPercentOf(shown.detail) != null) return@postDelayed
                val devices = runCatching {
                    com.liquidglass.suite.lockscreen.LockData.bluetoothDevices(context)
                }.getOrDefault(emptyList())
                val buds = devices.firstOrNull { it.name.equals(label, ignoreCase = true) }
                    ?: devices.firstOrNull { it.kind == com.liquidglass.suite.lockscreen.BtDevice.Kind.Headphones }
                    ?: return@postDelayed
                IslandController.showStatus(
                    IslandContent.Status(StatusKind.Headset, shown.title, "${buds.percent}% \u00b7 $label", accent)
                )
            }, wait)
        }
    }

    private fun leadingPercentOf(text: String): Int? =
        Regex("""^\s*(\d{1,3})\s*%""").find(text)?.groupValues?.get(1)?.toIntOrNull()

    private fun pillOn(): Boolean = IslandPrefs.pills.value && IslandPrefs.headsetPill.value

    private fun show(
        title: String,
        detail: String,
        action: StatusAction? = null,
        artwork: androidx.compose.ui.graphics.ImageBitmap? = null,
        showMs: Long = SHOW_MS,
        color: Color = accent,
    ) {
        IslandController.showStatus(
            IslandContent.Status(StatusKind.Headset, title, detail, color, action, artwork)
        )
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ IslandController.clearStatus(StatusKind.Headset) }, IslandPrefs.systemHoldMs(showMs))
    }

    private fun describe(audio: AudioManager): String {
        val devices = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrDefault(emptyArray())
        val device = devices.firstOrNull { it.type in Headsets } ?: return ""
        val name = device.productName.toString()
        if (name.isNotBlank() && name != "null") return name
        return when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            -> "Buds"

            AudioDeviceInfo.TYPE_USB_HEADSET -> "Headset"
            else -> "Headphones"
        }
    }
}
