package com.liquidglass.suite.dynamicbar

import android.app.NotificationManager
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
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
        val mobileData: Boolean = false,
        val rotationLocked: Boolean = false,
        val batterySaver: Boolean = false,
        /** Ringer on vibrate or silent. */
        val ringerMuted: Boolean = false,
    )

    @Volatile
    private var torchOn = false

    /** Last known torch state (the privacy dot ignores the camera while the torch holds it). */
    val isTorchOn: Boolean get() = torchOn

    fun read(context: Context): State {
        watchTorch(context)
        val wifi = runCatching {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)

        val airplane = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        }.getOrDefault(false)

        val bluetooth = bluetoothOn(context)

        val silent = runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        }.getOrDefault(false)

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val volume = runCatching { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        val max = runCatching { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
            .coerceAtLeast(1)

        val mobileData = runCatching {
            Settings.Global.getInt(context.contentResolver, "mobile_data", 0) == 1
        }.getOrDefault(false)

        val rotationLocked = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0
        }.getOrDefault(false)

        val batterySaver = runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
        }.getOrDefault(false)

        val ringerMuted = runCatching { audio.ringerMode != AudioManager.RINGER_MODE_NORMAL }
            .getOrDefault(false)

        return State(
            wifi = wifi,
            bluetooth = bluetooth,
            airplane = airplane,
            silent = silent,
            torch = torchOn,
            volume = volume,
            volumeMax = max,
            mobileData = mobileData,
            rotationLocked = rotationLocked,
            batterySaver = batterySaver,
            ringerMuted = ringerMuted,
        )
    }

    @Volatile
    private var torchWatcher: CameraManager.TorchCallback? = null

    /**
     * Keeps [torchOn] in step with the real flash, whoever switches it, for the
     * life of the process. Independent of the Torch pill switch, so the Control
     * Centre tile and the lock screen button never toggle the wrong way.
     */
    @Synchronized
    fun watchTorch(context: Context) {
        if (torchWatcher != null) return
        val manager = context.applicationContext
            .getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == flashCamera(manager)) torchOn = enabled
            }
        }
        runCatching { manager.registerTorchCallback(callback, Handler(Looper.getMainLooper())) }
            .onSuccess { torchWatcher = callback }
        runCatching { loadTorchLevels(context.applicationContext) }
    }

    /** True when the phone has a flash we can drive. */
    fun hasTorch(context: Context): Boolean {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        return flashCamera(manager) != null
    }

    /** Flips the torch and returns its new state (unchanged when there is no flash). */
    fun toggleTorch(context: Context): Boolean {
        watchTorch(context)
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return torchOn
        val camera = flashCamera(manager) ?: return torchOn

        val next = !torchOn
        runCatching { manager.setTorchMode(camera, next) }
            .onSuccess { torchOn = next }
        return torchOn
    }

    /** The back camera with a flash, or any camera with one. */
    private fun flashCamera(manager: CameraManager): String? = runCatching {
        val withFlash = manager.cameraIdList.filter { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        withFlash.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    }.getOrNull()

    /**
     * Torch brightness steps (Android 13+ phones that support it), or 1 when
     * the flash is only on / off. Read once; the island's torch card shows a
     * brightness bar when this is above 1.
     */
    @Volatile
    var torchMaxLevel: Int = 1
        private set

    @Volatile
    var torchLevel: Int = 1
        private set

    fun loadTorchLevels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val camera = flashCamera(manager) ?: return
        runCatching {
            val max = manager.getCameraCharacteristics(camera)
                .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            torchMaxLevel = max.coerceAtLeast(1)
            torchLevel = manager.getTorchStrengthLevel(camera).coerceIn(1, torchMaxLevel)
        }
    }

    /** Sets the torch brightness (1..[torchMaxLevel]); turns it on if it was off. */
    fun setTorchLevel(context: Context, level: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || torchMaxLevel <= 1) return
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val camera = flashCamera(manager) ?: return
        val value = level.coerceIn(1, torchMaxLevel)
        runCatching { manager.turnOnTorchWithStrengthLevel(camera, value) }
            .onSuccess {
                torchLevel = value
                torchOn = true
            }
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

    /** "Modify system settings": needed for system-wide brightness and rotation lock. */
    fun canWriteSettings(context: Context): Boolean = Settings.System.canWrite(context)

    fun openWriteSettings(context: Context) {
        start(
            context,
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")),
        )
    }

    /** Screen brightness 0..1 as the system sees it. */
    fun systemBrightness(context: Context): Float = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
    }.getOrDefault(0.5f).coerceIn(0f, 1f)

    /** Sets system brightness (turning auto-brightness off). False without write access. */
    fun setSystemBrightness(context: Context, value: Float): Boolean {
        if (!canWriteSettings(context)) return false
        return runCatching {
            val resolver = context.contentResolver
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS,
                (value.coerceIn(0.02f, 1f) * 255).toInt(),
            )
            true
        }.getOrDefault(false)
    }

    /** Locks or unlocks auto-rotate; opens the permission screen when not allowed. */
    fun setRotationLocked(context: Context, locked: Boolean): Boolean {
        if (!canWriteSettings(context)) {
            openWriteSettings(context)
            return false
        }
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (locked) 0 else 1,
            )
            true
        }.getOrDefault(false)
    }

    /**
     * Mutes or unmutes the ringer. Silent needs Do Not Disturb access on
     * Android 7+, so without it "muted" means vibrate.
     */
    fun setRingerMuted(context: Context, muted: Boolean) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val mode = when {
            !muted -> AudioManager.RINGER_MODE_NORMAL
            notifications?.isNotificationPolicyAccessGranted == true -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_VIBRATE
        }
        runCatching { audio.ringerMode = mode }
    }

    fun openMobileData(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            start(context, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        ) {
            return
        }
        start(context, Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))
    }

    fun openBatterySaver(context: Context) {
        start(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
    }

    fun openCast(context: Context) {
        if (!start(context, Intent(Settings.ACTION_CAST_SETTINGS))) {
            start(context, Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }
    }

    /** The phone's calculator: the standard category first, then common packages. */
    fun openCalculator(context: Context): Boolean {
        val selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
        if (start(context, selector)) return true
        val known = listOf(
            "com.sec.android.app.popupcalculator",
            "com.google.android.calculator",
            "com.android.calculator2",
            "com.miui.calculator",
            "com.oneplus.calculator",
        )
        for (pkg in known) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
            if (start(context, launch)) return true
        }
        return false
    }

    /**
     * Android's own “Allow <app> to turn Bluetooth on/off?” request. Apps may
     * not flip Bluetooth silently on Android 13+, but this system popup does it
     * with one tap. Needs BLUETOOTH_CONNECT on Android 12+.
     */
    fun bluetoothRequest(turnOn: Boolean): Intent =
        Intent(if (turnOn) BLUETOOTH_REQUEST_ENABLE else BLUETOOTH_REQUEST_DISABLE)

    private const val BLUETOOTH_REQUEST_ENABLE = "android.bluetooth.adapter.action.REQUEST_ENABLE"
    private const val BLUETOOTH_REQUEST_DISABLE = "android.bluetooth.adapter.action.REQUEST_DISABLE"

    /**
     * Whether Bluetooth is on right now. The adapter knows best (no permission
     * needed); the raw setting is only a fallback. Samsung keeps values other
     * than 1 there, which made the tile think Bluetooth was on while it was
     * off — so tapping it asked to turn it OFF, which Samsung cannot do, and
     * the app fell back to Bluetooth settings.
     */
    @SuppressLint("MissingPermission")
    fun bluetoothOn(context: Context): Boolean {
        val adapter = runCatching { context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter }.getOrNull()
        adapter?.let { a -> runCatching { return a.isEnabled } }
        return runCatching {
            Settings.Global.getInt(context.contentResolver, "bluetooth_on", 0) == 1
        }.getOrDefault(false)
    }

    /**
     * Pulls down the phone's own quick panel (where Bluetooth can always be
     * switched) instead of leaving for the Settings app. False when the phone
     * does not allow it.
     */
    @SuppressLint("WrongConstant")
    fun expandSystemPanel(context: Context): Boolean = runCatching {
        val manager = context.getSystemService("statusbar") ?: return false
        com.liquidglass.suite.lockscreen.DepthCaptureService.allowShade()
        manager.javaClass.getMethod("expandSettingsPanel").invoke(manager)
        true
    }.getOrDefault(false)

    /** True when the Bluetooth popup may be shown (Android 12+ asks for Nearby devices first). */
    fun canRequestBluetooth(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    /** The small Wi-Fi sheet with the on/off switch (Android 10+), else Wi-Fi settings. */
    fun openWifiPanel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            start(context, Intent(Settings.Panel.ACTION_WIFI))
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
