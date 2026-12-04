package com.liquidglass.suite.dynamicbar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Everything the dynamic bar can show. The island renders each state with its
 * own pill and expanded layout.
 */
sealed interface BarState {

    data object Idle : BarState

    data class Music(val title: String, val artist: String) : BarState

    data class Timer(val totalMs: Long) : BarState

    data class Call(val name: String) : BarState

    data class Charging(val percent: Int) : BarState
}

/**
 * Single source of truth shared by the control center and the overlay service.
 */
object DynamicBarController {

    private val _state = MutableStateFlow<BarState>(BarState.Idle)
    val state: StateFlow<BarState> = _state.asStateFlow()

    fun set(value: BarState) {
        _state.value = value
    }

    fun idle() = set(BarState.Idle)

    fun demoMusic() = set(BarState.Music("Midnight Drive", "Neon Waves"))

    fun demoTimer() = set(BarState.Timer(5 * 60_000L))

    fun demoCall() = set(BarState.Call("Aarthi"))

    fun demoCharging() = set(BarState.Charging(72))
}
