package com.liquidglass.suite.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings

/** One Wi-Fi network for the big connectivity card's list. */
internal data class WifiSpot(val ssid: String, val level: Int, val secured: Boolean, val connected: Boolean)

/** One paired Bluetooth device for the list. */
internal data class BtSpot(val name: String, val connected: Boolean, val address: String)

/**
 * What the iOS-style big connectivity card shows: Wi-Fi networks nearby,
 * paired Bluetooth devices, Personal Hotspot and Quick Share. Android lets
 * apps read these lists; connecting is done in Android's own small panel.
 */
internal object ConnectivityLists {

    fun hasWifiListPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBluetoothPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Asks for the scan right; a new scan is only a hint (Android limits how often). */
    @Suppress("DEPRECATION")
    fun startScan(context: Context) {
        if (!hasWifiListPermission(context)) return
        runCatching { (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.startScan() }
    }

    /** Nearby networks, strongest first, one row per name; the connected one on top. */
    @SuppressLint("MissingPermission") // Checked first.
    @Suppress("DEPRECATION")
    fun wifiSpots(context: Context): List<WifiSpot> {
        if (!hasWifiListPermission(context)) return emptyList()
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return emptyList()
        val current = runCatching { wifi.connectionInfo?.ssid?.trim('"') }.getOrNull()
            ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != "0x" }
        val results = runCatching { wifi.scanResults.orEmpty() }.getOrDefault(emptyList())
        val raw = results.mapNotNull { r ->
            val name = r.SSID?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val caps = r.capabilities.orEmpty()
            WifiSpot(
                ssid = name,
                level = WifiManager.calculateSignalLevel(r.level, 4),
                secured = "WPA" in caps || "WEP" in caps || "SAE" in caps || "EAP" in caps,
                connected = name == current,
            )
        }
        return arrangeWifi(raw, current)
    }

    /** One row per network name, the connected one first, then strongest. Pure, unit tested. */
    fun arrangeWifi(spots: List<WifiSpot>, current: String?): List<WifiSpot> {
        val best = spots.groupBy { it.ssid }.values.map { same -> same.maxBy { it.level } }
        val list = best.map { it.copy(connected = it.ssid == current) }
            .sortedWith(compareByDescending<WifiSpot> { it.connected }.thenByDescending { it.level }.thenBy { it.ssid.lowercase() })
        // The connected network may be missing from an old scan: still show it.
        return if (current != null && list.none { it.connected }) {
            listOf(WifiSpot(current, 3, true, true)) + list.take(9)
        } else {
            list.take(10)
        }
    }

    /** Paired Bluetooth devices, connected ones first. */
    @SuppressLint("MissingPermission") // Checked first.
    fun btSpots(context: Context): List<BtSpot> {
        if (!hasBluetoothPermission(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return emptyList()
        val bonded = runCatching { adapter.bondedDevices?.toList() }.getOrNull().orEmpty()
        return bonded.map { device ->
            val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { device.alias }.getOrNull() else null
            BtSpot(
                name = alias ?: runCatching { device.name }.getOrNull() ?: device.address,
                connected = isConnected(device),
                address = device.address,
            )
        }.sortedWith(compareByDescending<BtSpot> { it.connected }.thenBy { it.name.lowercase() })
    }

    private fun isConnected(device: BluetoothDevice): Boolean = runCatching {
        val method = device.javaClass.methods.firstOrNull { it.name == "isConnected" && it.parameterCount == 0 }
        method?.invoke(device) as? Boolean ?: false
    }.getOrDefault(false)

    /** Personal Hotspot from Android's sticky hotspot broadcast (13 = on). */
    fun hotspotOn(context: Context): Boolean = runCatching {
        @Suppress("UnspecifiedRegisterReceiverFlag")
        val sticky = context.applicationContext.registerReceiver(null, IntentFilter("android.net.wifi.WIFI_AP_STATE_CHANGED"))
        sticky?.getIntExtra("wifi_state", -1) == 13
    }.getOrDefault(false)

    /** Quick Share (Android's AirDrop): Samsung's app, else Google's sharing settings, else connected devices. */
    fun openQuickShare(context: Context): Boolean {
        val pm = context.packageManager
        val candidates = listOf(
            "com.samsung.android.app.sharelive",
            "com.google.android.gms.nearby.sharing",
        )
        for (pkg in candidates) {
            val launch = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() ?: continue
            if (start(context, launch)) return true
        }
        val google = Intent().setClassName("com.google.android.gms", "com.google.android.gms.nearby.sharing.SharingSettingsActivity")
        if (start(context, google)) return true
        return start(context, Intent("android.settings.CONNECTED_DEVICES_SETTINGS")) ||
            start(context, Intent(Settings.ACTION_WIRELESS_SETTINGS))
    }

    fun openHotspotSettings(context: Context): Boolean =
        start(context, Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")) ||
            start(context, Intent(Settings.ACTION_WIRELESS_SETTINGS))

    fun openWifiSettings(context: Context): Boolean = start(context, Intent(Settings.ACTION_WIFI_SETTINGS))

    fun openBluetoothSettings(context: Context): Boolean = start(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    /** Android's own small Wi-Fi panel (pick a network and connect), else Wi-Fi settings. */
    fun openWifiPanel(context: Context): Boolean =
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && start(context, Intent(Settings.Panel.ACTION_WIFI))) ||
            openWifiSettings(context)

    /** Standard Android panel or Settings fallback for each Control Centre toggle in Play builds. */
    fun openSystemSwitchFallback(context: Context, switch: SystemSwitch): Boolean = when (switch) {
        SystemSwitch.Wifi -> openWifiPanel(context)
        SystemSwitch.MobileData ->
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                start(context, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))) ||
                start(context, Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)) ||
                start(context, Intent(Settings.ACTION_WIRELESS_SETTINGS))
        SystemSwitch.Bluetooth -> openBluetoothSettings(context)
        SystemSwitch.Airplane ->
            start(context, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) ||
                start(context, Intent(Settings.ACTION_WIRELESS_SETTINGS))
        SystemSwitch.Hotspot -> openHotspotSettings(context)
        SystemSwitch.Location -> start(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        SystemSwitch.DarkMode -> start(context, Intent(Settings.ACTION_DISPLAY_SETTINGS))
        SystemSwitch.PowerSaving -> start(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        SystemSwitch.Rotation -> start(context, Intent(Settings.ACTION_DISPLAY_SETTINGS))
        SystemSwitch.DoNotDisturb ->
            start(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) ||
                start(context, Intent("android.settings.ZEN_MODE_SETTINGS"))
        SystemSwitch.QuickShare -> openQuickShare(context)
    }

    fun askPermission(context: Context, permission: String) {
        start(
            context,
            Intent(context, PermissionAskActivity::class.java).putExtra(PermissionAskActivity.EXTRA_PERMISSION, permission),
        )
    }

    private fun start(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
