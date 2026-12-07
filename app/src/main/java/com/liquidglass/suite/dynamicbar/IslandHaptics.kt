package com.liquidglass.suite.dynamicbar

import android.annotation.SuppressLint
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * The island's haptics, with an iOS-shaped vocabulary: the iPhone does not use
 * one generic tap for everything, it has a distinct feel per action, and using
 * the same buzz for "open" and "picked something" is what makes an Android copy
 * feel flat.
 *
 * Compose's [androidx.compose.ui.hapticfeedback.HapticFeedbackType] only offers
 * a handful of choices, so this goes through [View.performHapticFeedback] and
 * the platform constants, with a fallback for API levels that lack them
 * (minSdk 26).
 */
@SuppressLint("InlinedApi") // newer constants are inlined ints; available() picks the fallback
internal object IslandHaptics {

    /** The card opens or unfolds: a soft, low tick. */
    fun expand(view: View) = tick(view, HapticFeedbackConstants.CONTEXT_CLICK)

    /** It folds back into the pill: lighter than opening. */
    fun collapse(view: View) = tick(view, HapticFeedbackConstants.KEYBOARD_TAP)

    /** A tap that picks an item or switches activity: crisp and short. */
    fun select(view: View) = tick(view, HapticFeedbackConstants.KEYBOARD_TAP)

    /** Something the user asked for finished (sent, opened, started). */
    fun confirm(view: View) = tick(view, HapticFeedbackConstants.CONFIRM, fallback = HapticFeedbackConstants.LONG_PRESS)

    /** Hold-style actions: copy, peek, settings. */
    fun longPress(view: View) = tick(view, HapticFeedbackConstants.LONG_PRESS)

    /** The second activity splits off to the side. */
    fun split(view: View) = tick(view, HapticFeedbackConstants.GESTURE_START, fallback = HapticFeedbackConstants.KEYBOARD_TAP)

    /** Something appeared on its own (notification, timer, charge). */
    fun alert(view: View) = tick(view, HapticFeedbackConstants.CLOCK_TICK)

    /** A toggle flipped on or off. */
    fun toggle(view: View, on: Boolean) = tick(
        view,
        if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF,
        fallback = HapticFeedbackConstants.KEYBOARD_TAP,
    )

    // The phone's own touch-feedback setting is respected: no flag that forces
    // the motor on for someone who switched haptics off.
    private fun tick(view: View, constant: Int, fallback: Int = HapticFeedbackConstants.VIRTUAL_KEY) {
        val value = if (available(constant)) constant else fallback
        runCatching { view.performHapticFeedback(value) }
    }

    /** The newer constants the vocabulary wants; below these, [tick] falls back. */
    private fun available(constant: Int): Boolean = when (constant) {
        HapticFeedbackConstants.CONFIRM,
        HapticFeedbackConstants.GESTURE_START,
        HapticFeedbackConstants.GESTURE_END,
        -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        HapticFeedbackConstants.TOGGLE_ON,
        HapticFeedbackConstants.TOGGLE_OFF,
        -> Build.VERSION.SDK_INT >= 34

        else -> true
    }
}
