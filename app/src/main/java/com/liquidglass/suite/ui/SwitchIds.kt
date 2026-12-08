package com.liquidglass.suite.ui

/**
 * Matching a switch to the tile's resource id.
 *
 * Samsung's (and AOSP's) panel translates its labels, so on a phone set to
 * Tamil, Hindi or anything but English [SwitchLabels] finds nothing and every
 * Control Centre switch fails. Resource ids are not translated — the same
 * `wifi_button` sits under "Wi-Fi" in English and "வைஃபை" in Tamil — so the id
 * is checked first and the text stays as a fallback for panels that expose no
 * ids at all.
 *
 * Pure, and unit tested by [SwitchIdsTest].
 */
internal object SwitchIds {

    /** What a switch is called in a panel's ids, and what rules it out. */
    private class Rule(val parts: List<String>, val not: List<String> = emptyList())

    private val RULES = mapOf(
        // A Wi-Fi hotspot tile's id holds "wifi" too, so it is ruled out here.
        SystemSwitch.Wifi to Rule(listOf("wifi", "wlan"), not = listOf("hotspot", "tether", "sharing")),
        SystemSwitch.Bluetooth to Rule(listOf("bluetooth")),
        SystemSwitch.MobileData to Rule(
            listOf("mobile_data", "mobiledata", "cellular", "mobile_network", "data_connection"),
            not = listOf("hotspot", "wifi", "bluetooth"),
        ),
        SystemSwitch.Airplane to Rule(listOf("airplane", "airplane_mode", "flight_mode", "flight")),
        SystemSwitch.Hotspot to Rule(listOf("hotspot", "tethering", "tether")),
        SystemSwitch.Location to Rule(listOf("location", "gps")),
        SystemSwitch.DarkMode to Rule(listOf("dark", "dark_mode", "night", "night_mode", "night_display")),
        SystemSwitch.PowerSaving to Rule(
            listOf("power_saving", "powersaving", "battery_saver", "low_power", "power_mode"),
        ),
        SystemSwitch.Rotation to Rule(listOf("rotation", "auto_rotate", "autorotate", "rotation_lock")),
        SystemSwitch.DoNotDisturb to Rule(listOf("dnd", "do_not_disturb", "zen", "zen_mode")),
        SystemSwitch.QuickShare to Rule(listOf("quick_share", "nearby", "nearby_share")),
    )

    /** The same value [SwitchLabels.score] uses for an exact label match. */
    private const val MATCH = 3

    /**
     * How well [viewId] names [switch]: 3 when it does, 0 when it does not,
     * belongs to a different switch, or there is no id.
     */
    fun score(switch: SystemSwitch, viewId: String?): Int {
        val rule = RULES[switch] ?: return 0
        val id = normalise(viewId) ?: return 0
        if (rule.not.any { names(id, it) }) return 0
        return if (rule.parts.any { names(id, it) }) MATCH else 0
    }

    /** `com.android.systemui:id/wifi_button` → `wifi_button`; separators become `_`. */
    private fun normalise(viewId: String?): String? {
        val id = viewId?.trim()?.lowercase()?.substringAfterLast('/') ?: return null
        val clean = id.replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return clean.ifEmpty { null }
    }

    /** True when [part] is a whole token run of [id] (`wifi` in `wifi_button`, not in `wifigate`). */
    private fun names(id: String, part: String): Boolean = "_${id}_".contains("_${part}_")
}
