package com.liquidglass.suite.dynamicbar

/**
 * Decides whether an AI app is in front from "window came to the front" events.
 * Overlays that do not replace the app underneath (the keyboard, the
 * notification shade, our own island window) leave the answer unchanged, so
 * typing a prompt into ChatGPT does not switch the glow off.
 */
object AiFocus {

    private val passThrough = setOf(
        "com.android.systemui",
        "android",
        "com.samsung.android.app.cocktailbarservice",
        "com.samsung.android.app.aodservice",
    )

    /**
     * [className] is the window's class: an Activity for real screens (our own
     * home screen counts as "not AI"), a view class for overlays like the island.
     */
    fun next(
        current: Boolean,
        packageName: String,
        ownPackage: String,
        isKeyboard: Boolean,
        className: String? = null,
    ): Boolean = when {
        isKeyboard || packageName in passThrough -> current
        packageName == ownPackage -> if (className?.endsWith("Activity") == true) false else current
        else -> AiApps.isAi(packageName)
    }
}
