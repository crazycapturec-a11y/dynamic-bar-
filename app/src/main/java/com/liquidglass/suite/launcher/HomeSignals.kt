package com.liquidglass.suite.launcher

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Events from [com.liquidglass.suite.HomeActivity] to the home screen. */
object HomeSignals {
    private val _homePresses = MutableStateFlow(0)

    /** Goes up every time Home is pressed (button or swipe) while this is the launcher. */
    val homePresses: StateFlow<Int> = _homePresses.asStateFlow()

    fun homePressed() {
        _homePresses.value += 1
    }

    private val _launches = MutableStateFlow(0)

    /** Goes up every time an app is opened from the home screen (for the iOS zoom). */
    val launches: StateFlow<Int> = _launches.asStateFlow()

    fun appLaunched() {
        _launches.value += 1
    }
}
