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
}
