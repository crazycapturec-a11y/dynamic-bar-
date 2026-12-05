package com.liquidglass.suite.dynamicbar

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings

/**
 * The real switches behind the Control Centre tiles. Android 10+ does not let a
 * normal app flip Wi-Fi or Bluetooth itself, so those tiles show the true state
 * and open the system panel that owns the switch. Torch, volume, silence and
 * screen brightness are driven directly, with no extra permission.
 */
object QuickSettings {

    data class State(
        val wifi: Boolean,
        val bluetooth: Boolean,
        val airplane: Boolean,
        val silent: Boolean,
        val torch: Boolean,
        val volume: Int,
        val volumeMax: Int,
    )

    @Volatile
    private var torchOn = false

    fun read(context: Context): State {
        val wifi = runCatching {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)

        val airplane = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        }.getOrDefault(false)

        // Reading the raw setting avoids the BLUETOOTH_CONNECT runtime prompt.
        val bluetooth = runCatching {
            Settings.Global.getInt(context.contentResolver, "bluetooth_on", 0) == 1
        }.getOrDefault(false)

        val silent = runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        }.getOrDefault(false)

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val volume = runCatching { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        val max = runCatching { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
            .coerceAtLeast(1)

        return State(
            wifi = wifi,
            bluetooth = bluetooth,
            airplane = airplane,
            silent = silent,
            torch = torchOn,
            volume = volume,
            volumeMax = max,
        )
    }

    fun toggleTorch(context: Context): Boolean {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return torchOn
        val camera = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return torchOn

        val next = !torchOn
        runCatching { manager.setTorchMode(camera, next) }
            .onSuccess { torchOn = next }
        return torchOn
    }

    /** The torch's real state, pushed here by the camera torch callback. */
    fun syncTorch(on: Boolean) {
        torchOn = on
    }

    fun setVolume(context: Context, volume: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0) }
    }

    /** Turns Do Not Disturb on or off; falls back to the access screen it needs. */
    fun setSilent(context: Context, on: Boolean): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        if (!manager.isNotificationPolicyAccessGranted) {
            start(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return false
        }
        return runCatching {
            manager.setInterruptionFilter(
                if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            true
        }.getOrDefault(false)
    }

    fun openInternet(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            start(context, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        ) {
            return
        }
        start(context, Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    fun openBluetooth(context: Context) {
        start(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    fun openAirplane(context: Context) {
        start(context, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
    }

    private fun start(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
