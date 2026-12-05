package com.liquidglass.suite.lockscreen

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract
import androidx.core.content.ContextCompat

/** A connected Bluetooth device that reports its charge. */
data class BtDevice(val name: String, val percent: Int, val kind: Kind) {
    enum class Kind { Headphones, Watch, Other }
}

/** The next calendar event within a day. */
data class UpcomingEvent(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

object LockData {

    fun hasBluetoothPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCalendarPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Charge of connected headphones, watches and the like. Android has no
     * public call for it; the battery level that Settings shows is read the
     * same way Settings does, and simply skipped where a phone hides it.
     */
    // Only called after hasBluetoothPermission().
    @SuppressLint("MissingPermission")
    fun bluetoothDevices(context: Context): List<BtDevice> {
        if (!hasBluetoothPermission(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return emptyList()
        val bonded = runCatching { adapter.bondedDevices?.toList() }.getOrNull() ?: return emptyList()
        return bonded.mapNotNull { device ->
            if (!isConnected(device)) return@mapNotNull null
            val level = batteryLevel(device)
            if (level !in 0..100) return@mapNotNull null
            val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching { device.alias }.getOrNull()
            } else {
                null
            }
            val name = alias ?: runCatching { device.name }.getOrNull() ?: "Device"
            BtDevice(name, level, kindOf(device))
        }.sortedBy { it.kind.ordinal }
    }

    /** Name of the first connected Bluetooth device (for Control Centre), or null. */
    @SuppressLint("MissingPermission")
    fun connectedDeviceName(context: Context): String? {
        if (!hasBluetoothPermission(context)) return null
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return null
        val bonded = runCatching { adapter.bondedDevices?.toList() }.getOrNull() ?: return null
        val device = bonded.firstOrNull { isConnected(it) } ?: return null
        val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { device.alias }.getOrNull()
        } else {
            null
        }
        return alias ?: runCatching { device.name }.getOrNull()
    }

    private fun isConnected(device: BluetoothDevice): Boolean = runCatching {
        val method = device.javaClass.methods.firstOrNull { it.name == "isConnected" && it.parameterCount == 0 }
        method?.invoke(device) as? Boolean ?: false
    }.getOrDefault(false)

    private fun batteryLevel(device: BluetoothDevice): Int = runCatching {
        val method = device.javaClass.methods.firstOrNull { it.name == "getBatteryLevel" && it.parameterCount == 0 }
        (method?.invoke(device) as? Int) ?: -1
    }.getOrDefault(-1)

    @SuppressLint("MissingPermission")
    private fun kindOf(device: BluetoothDevice): BtDevice.Kind {
        val major = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
        return when (major) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> BtDevice.Kind.Headphones
            BluetoothClass.Device.Major.WEARABLE -> BtDevice.Kind.Watch
            else -> BtDevice.Kind.Other
        }
    }

    /** The next event that has not ended, within 24 hours. Timed events beat all-day ones. */
    fun nextEvent(context: Context, now: Long = System.currentTimeMillis()): UpcomingEvent? {
        if (!hasCalendarPermission(context)) return null
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now - 60 * 60_000L)
        ContentUris.appendId(builder, now + 24 * 60 * 60_000L)
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        val events = mutableListOf<UpcomingEvent>()
        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext() && events.size < 20) {
                    val title = cursor.getString(0)?.trim().orEmpty().ifEmpty { "Event" }
                    val begin = cursor.getLong(1)
                    val end = cursor.getLong(2)
                    val allDay = cursor.getInt(3) == 1
                    if (end > now) events += UpcomingEvent(title, begin, end, allDay)
                }
            }
        }
        return events.firstOrNull { !it.allDay } ?: events.firstOrNull()
    }
}
