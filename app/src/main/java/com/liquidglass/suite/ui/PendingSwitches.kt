package com.liquidglass.suite.ui

import com.liquidglass.suite.dynamicbar.QuickSettings

/**
 * iOS: a Control Centre switch changes the moment you tap it. Our helper needs
 * a second or two to press Samsung's switch, and Wi-Fi or Bluetooth take a
 * moment more to really turn on, so the button used to sit unchanged and got
 * tapped again (switching it straight back). Now the button shows the new
 * state at once and keeps showing it until the phone catches up, or until
 * [Hold.until] passes when the switch never moved.
 */
internal object PendingSwitches {

    /** How long a tapped switch waits for the phone to catch up (Wi-Fi has to connect). */
    const val HOLD_MS = 6_000L

    data class Hold(val target: Boolean, val until: Long)

    /** The switch's state in [state], or null for switches Control Centre doesn't show. */
    fun value(switch: SystemSwitch, state: QuickSettings.State): Boolean? = when (switch) {
        SystemSwitch.Wifi -> state.wifi
        SystemSwitch.Bluetooth -> state.bluetooth
        SystemSwitch.Airplane -> state.airplane
        SystemSwitch.MobileData -> state.mobileData
        SystemSwitch.Rotation -> state.rotationLocked
        SystemSwitch.PowerSaving -> state.batterySaver
        SystemSwitch.DoNotDisturb -> state.silent
        SystemSwitch.Hotspot, SystemSwitch.Location, SystemSwitch.DarkMode, SystemSwitch.QuickShare -> null
    }

    fun with(switch: SystemSwitch, state: QuickSettings.State, on: Boolean): QuickSettings.State = when (switch) {
        SystemSwitch.Wifi -> state.copy(wifi = on)
        SystemSwitch.Bluetooth -> state.copy(bluetooth = on)
        SystemSwitch.Airplane -> state.copy(airplane = on)
        SystemSwitch.MobileData -> state.copy(mobileData = on)
        SystemSwitch.Rotation -> state.copy(rotationLocked = on)
        SystemSwitch.PowerSaving -> state.copy(batterySaver = on)
        SystemSwitch.DoNotDisturb -> state.copy(silent = on)
        SystemSwitch.Hotspot, SystemSwitch.Location, SystemSwitch.DarkMode, SystemSwitch.QuickShare -> state
    }

    /**
     * What to show for the [real] state: switches still on their way keep the
     * tapped state. Returns the state to show and the holds still waiting.
     */
    fun apply(
        real: QuickSettings.State,
        holds: Map<SystemSwitch, Hold>,
        now: Long,
    ): Pair<QuickSettings.State, Map<SystemSwitch, Hold>> {
        var shown = real
        val waiting = HashMap<SystemSwitch, Hold>()
        for ((switch, hold) in holds) {
            val actual = value(switch, real) ?: continue
            // Caught up, or it never moved: show the truth again.
            if (actual == hold.target || now > hold.until) continue
            shown = with(switch, shown, hold.target)
            waiting[switch] = hold
        }
        return shown to waiting
    }
}
