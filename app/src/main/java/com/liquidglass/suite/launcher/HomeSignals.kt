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

    private val _visible = MutableStateFlow(false)

    /** The Liquid Glass home screen is on screen (resumed). */
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    fun setVisible(value: Boolean) {
        _visible.value = value
    }

    private val _notificationPulls = MutableStateFlow(0)

    /**
     * Goes up when a swipe down from the top-left edge (caught by the island's
     * corner strip, before Samsung's panel) asks for Notification Centre.
     */
    val notificationPulls: StateFlow<Int> = _notificationPulls.asStateFlow()

    fun pullNotifications() {
        _notificationPulls.value += 1
    }
}
