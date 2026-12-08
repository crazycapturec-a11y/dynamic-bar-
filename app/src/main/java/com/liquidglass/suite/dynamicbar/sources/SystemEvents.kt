package com.liquidglass.suite.dynamicbar.sources

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.StatusKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Android versions of the iPhone's system moments in the island:
 *
 *  - Personal Hotspot on / off,
 *  - a watch, keyboard or other Bluetooth accessory connecting (buds and
 *    speakers are the headphone pill),
 *  - Google / Samsung Wallet tap-to-pay going through (the Apple Pay tick),
 *  - Find Hub / Find My Device (phone ringing, a tracker found).
 */
object SystemEvents {

    fun start(context: Context) {
        val app = context.applicationContext
        HotspotWatch.start(app)
        AccessoryWatch.start(app)
        AudioRoute.start(app)
    }

    fun stop(context: Context) {
        val app = context.applicationContext
        HotspotWatch.stop(app)
        AccessoryWatch.stop(app)
        AudioRoute.stop(app)
    }

    /**
     * A notification that is really a system moment: shows it as a pill and
     * returns true (the normal notification popup is then skipped).
     */
    fun fromNotification(packageName: String, appName: String, title: String, body: String, ongoing: Boolean): Boolean {
        if (!IslandPrefs.pills.value || ongoing) return false
        val kind = SystemEventRules.kindOf(packageName, appName, title, body) ?: return false
        val shown = when (kind) {
            StatusKind.Payment -> IslandContent.Status(
                kind = StatusKind.Payment,
                title = "Done",
                detail = listOf(title, body).filter { it.isNotBlank() }.joinToString(" \u00b7 ").ifBlank { appName },
                accent = Color(0xFF30D158),
            )
            else -> IslandContent.Status(
                kind = StatusKind.FindMy,
                title = title.ifBlank { appName },
                detail = body.ifBlank { appName },
                accent = Color(0xFF30D158),
            )
        }
        Pills.show(shown, PAY_SHOW_MS)
        return true
    }

    private const val PAY_SHOW_MS = 4_500L
}

/** Which notifications are system moments (pure, unit tested). */
internal object SystemEventRules {

    val WalletPackages = setOf(
        "com.google.android.apps.walletnfcrel", "com.samsung.android.spay", "com.samsung.android.samsungpay.gear",
        "com.google.android.apps.nbu.paisa.user", "com.samsung.android.spaylite",
    )

    private val PayWords = listOf("paid", "payment of", "purchase", "spent", "charged", "transaction")
    private val Money = Regex("""(\$|€|£|¥|₹|rs\.?|lkr|usd|eur|gbp|inr)\s?\d""", RegexOption.IGNORE_CASE)
    private val FindPackages = setOf(
        "com.google.android.gms", "com.google.android.apps.adm", "com.samsung.android.fmm", "com.samsung.android.oneconnect",
    )
    private val FindApps = listOf("find hub", "find my device", "smartthings find", "find my mobile")
    private val FindWords = listOf("unknown tracker", "tracker found", "tag found", "is ringing", "ringing your", "find hub", "find my device")

    fun kindOf(packageName: String, appName: String, title: String, body: String): StatusKind? {
        val text = "$title $body".lowercase()
        val app = appName.lowercase()
        if (packageName in WalletPackages && (PayWords.any { it in text } || Money.containsMatchIn(text))) {
            return StatusKind.Payment
        }
        if (FindApps.any { it in app } || (packageName in FindPackages && FindWords.any { it in text })) return StatusKind.FindMy
        return null
    }

    /** Hotspot broadcast: 13 = on, 11 = off (WifiManager.WIFI_AP_STATE_*). */
    fun hotspotOn(state: Int): Boolean? = when (state) {
        13 -> true
        11 -> false
        else -> null
    }
}

/** Shows a short status pill and takes it away again after the Notification time. */
private object Pills {
    private val handler = Handler(Looper.getMainLooper())
    private val clears = HashMap<StatusKind, Runnable>()

    fun show(status: IslandContent.Status, minMs: Long) {
        IslandController.showStatus(status)
        clears.remove(status.kind)?.let { handler.removeCallbacks(it) }
        val clear = Runnable { IslandController.clearStatus(status.kind) }
        clears[status.kind] = clear
        handler.postDelayed(clear, IslandPrefs.systemHoldMs(minMs))
    }

    fun clearAll() {
        handler.removeCallbacksAndMessages(null)
        clears.keys.toList().forEach { IslandController.clearStatus(it) }
        clears.clear()
    }
}

/* ------------------------------------------------------------------ */
/* Personal Hotspot                                                    */
/* ------------------------------------------------------------------ */

private object HotspotWatch {
    private const val ACTION = "android.net.wifi.WIFI_AP_STATE_CHANGED"
    private const val EXTRA = "wifi_state"
    private const val SHOW_MS = 3_500L
    private var receiver: BroadcastReceiver? = null
    private var last: Boolean? = null

    fun start(context: Context) {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val on = SystemEventRules.hotspotOn(intent?.getIntExtra(EXTRA, -1) ?: -1) ?: return
                val before = last
                last = on
                // The sticky first reading is just the current state.
                if (before == null || before == on || isInitialStickyBroadcast) return
                Pills.show(
                    IslandContent.Status(
                        kind = StatusKind.Hotspot,
                        title = if (on) "Hotspot On" else "Hotspot Off",
                        detail = if (on) "Personal Hotspot is sharing your connection" else "Personal Hotspot stopped",
                        accent = if (on) Color(0xFF30D158) else Color(0xFF8E8E93),
                    ),
                    SHOW_MS,
                )
            }
        }
        runCatching {
            ContextCompat.registerReceiver(context, r, IntentFilter(ACTION), ContextCompat.RECEIVER_EXPORTED)
        }.onSuccess { receiver = r }
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        last = null
        IslandController.clearStatus(StatusKind.Hotspot)
    }
}

/* ------------------------------------------------------------------ */
/* Watches, keyboards, cars … over Bluetooth                           */
/* ------------------------------------------------------------------ */

private object AccessoryWatch {
    private const val SHOW_MS = 3_500L
    private var receiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    /** Last state shown per device address, so a watch that blinks its link on and off stays quiet. */
    private val shown = HashMap<String, Boolean>()
    private val pending = HashMap<String, Runnable>()

    fun start(context: Context) {
        if (receiver != null) return
        startedAt = android.os.SystemClock.elapsedRealtime()
        // Android 12+: the name of a Bluetooth device needs \"Nearby devices\".
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val i = intent ?: return
                onEvent(i, i.action == BluetoothDevice.ACTION_ACL_CONNECTED)
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        runCatching {
            ContextCompat.registerReceiver(context, r, filter, ContextCompat.RECEIVER_EXPORTED)
        }.onSuccess { receiver = r }
    }

    fun stop(context: Context) {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        handler.removeCallbacksAndMessages(null)
        pending.clear()
        shown.clear()
        Pills.clearAll()
    }

    @SuppressLint("MissingPermission") // BLUETOOTH_CONNECT is checked before the receiver is registered.
    private fun onEvent(intent: Intent, connected: Boolean) {
        if (!IslandPrefs.pills.value) return
        val found: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val device = found ?: return
        val major = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull() ?: return
        // Buds, speakers and car audio are the headphone pill (with the battery ring).
        if (major == BluetoothClass.Device.Major.AUDIO_VIDEO) return
        val watch = major == BluetoothClass.Device.Major.WEARABLE
        // Phones and computers connect for all sorts of background reasons: only watches and accessories.
        if (!watch && major != BluetoothClass.Device.Major.PERIPHERAL && major != BluetoothClass.Device.Major.HEALTH) return
        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: if (watch) "Watch" else "Accessory"
        val address = runCatching { device.address }.getOrNull() ?: name
        // Devices already connected when the island starts say hello again: quiet.
        if (android.os.SystemClock.elapsedRealtime() - startedAt < START_QUIET_MS) {
            shown[address] = connected
            return
        }
        // Watches drop and re-make their link all the time. Only a change that
        // lasts a few seconds is shown, and only if it differs from the last one shown.
        pending.remove(address)?.let { handler.removeCallbacks(it) }
        if (shown[address] == connected) return
        val show = Runnable {
            pending.remove(address)
            shown[address] = connected
            showPill(connected, watch, name)
        }
        pending[address] = show
        handler.postDelayed(show, if (connected) CONNECT_SETTLE_MS else DISCONNECT_SETTLE_MS)
    }

    private const val START_QUIET_MS = 20_000L
    private const val CONNECT_SETTLE_MS = 2_500L
    private const val DISCONNECT_SETTLE_MS = 15_000L

    private fun showPill(connected: Boolean, watch: Boolean, name: String) {
        if (!IslandPrefs.pills.value) return
        Pills.show(
            IslandContent.Status(
                kind = StatusKind.Bluetooth,
                title = if (connected) "Connected" else "Disconnected",
                detail = (if (watch) "watch \u00b7 " else "") + name,
                accent = if (connected) Color(0xFF0A84FF) else Color(0xFF8E8E93),
            ),
            SHOW_MS,
        )
    }
}

/* ------------------------------------------------------------------ */
/* Where the sound goes (the AirPlay line on the music card)           */
/* ------------------------------------------------------------------ */

object AudioRoute {
    private const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"

    private val _output = MutableStateFlow("Phone")

    /** \"Phone\", or the buds / speaker / headphones the sound plays on. */
    val output: StateFlow<String> = _output.asStateFlow()

    private val _battery = MutableStateFlow<Int?>(null)

    /** Battery percentage of the active Bluetooth audio output, when reported by the device. */
    val battery: StateFlow<Int?> = _battery.asStateFlow()

    private var appContext: Context? = null
    private var manager: AudioManager? = null
    private var callback: AudioDeviceCallback? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())

    private val External = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL, AudioDeviceInfo.TYPE_HDMI,
    )

    private val BluetoothOutputs = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_HEARING_AID,
    )

    fun start(context: Context) {
        if (callback != null) return
        val app = context.applicationContext
        appContext = app
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
        }
        runCatching { audio.registerAudioDeviceCallback(cb, handler) }.onSuccess {
            manager = audio
            callback = cb
            refresh()
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) = refreshBattery()
        }
        runCatching {
            ContextCompat.registerReceiver(app, r, IntentFilter(ACTION_BATTERY_LEVEL_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        }.onSuccess { batteryReceiver = r }
    }

    fun stop(context: Context) {
        val audio = manager
        val cb = callback
        if (audio != null && cb != null) runCatching { audio.unregisterAudioDeviceCallback(cb) }
        batteryReceiver?.let { runCatching { context.applicationContext.unregisterReceiver(it) } }
        batteryReceiver = null
        manager = null
        callback = null
        appContext = null
        _battery.value = null
    }

    private fun refresh() {
        val audio = manager ?: return
        val devices = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrDefault(emptyArray())
        val device = devices.firstOrNull { it.type in External }
        val name = when {
            device == null -> "Phone"
            device.productName.isNullOrBlank() || device.productName.toString() == "null" -> when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Headphones"
                AudioDeviceInfo.TYPE_HDMI -> "TV"
                else -> "Buds"
            }
            else -> device.productName.toString()
        }
        _output.value = name
        if (device != null && device.type in BluetoothOutputs) {
            refreshBattery(name)
            handler.postDelayed({ refreshBattery() }, 1_200L)
        } else {
            _battery.value = null
        }
    }

    private fun refreshBattery(label: String = _output.value) {
        val ctx = appContext ?: return
        if (label == "Phone" || label == "Headphones" || label == "TV") {
            _battery.value = null
            return
        }
        val devices = runCatching {
            com.liquidglass.suite.lockscreen.LockData.bluetoothDevices(ctx)
        }.getOrDefault(emptyList())
        val match = devices.firstOrNull { it.name.equals(label, ignoreCase = true) }
            ?: devices.firstOrNull { it.kind == com.liquidglass.suite.lockscreen.BtDevice.Kind.Headphones }
        _battery.value = match?.percent
    }
}
