package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Which glyph spins in the Face ID square. */
enum class AuthKind { Face, Fingerprint }

/** The island's Face ID square: scanning, then (if it worked) the tick. */
data class AuthState(val kind: AuthKind, val done: Boolean)

/** Picks face or fingerprint for this phone ("Pick by itself"). */
object BiometricKind {

    /** Pure, for tests: [strong] / [weak] = a biometric of that class is enrolled. */
    fun choose(hasFinger: Boolean, hasFace: Boolean, strong: Boolean, weak: Boolean): AuthKind = when {
        // Fingerprint sensors are "strong"; most Android face unlock is "weak".
        strong && hasFinger -> AuthKind.Fingerprint
        weak && hasFace -> AuthKind.Face
        hasFinger -> AuthKind.Fingerprint
        else -> AuthKind.Face
    }

    fun detect(context: Context): AuthKind {
        val pm = context.packageManager
        val hasFinger = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val hasFace = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm.hasSystemFeature(PackageManager.FEATURE_FACE)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return choose(hasFinger, hasFace, strong = hasFinger, weak = hasFace)
        val manager = context.getSystemService(BiometricManager::class.java)
            ?: return choose(hasFinger, hasFace, strong = hasFinger, weak = hasFace)
        val strong = runCatching {
            manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
        val weak = runCatching {
            manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
        return choose(hasFinger, hasFace, strong, weak)
    }
}

/** Pure rules for spotting Android's fingerprint / face box (unit tested). */
object AuthRules {
    const val SYSTEM_UI = "com.android.systemui"

    /** Samsung draws its biometric prompt from its own package. */
    private val promptPackages = setOf("com.samsung.android.biometrics.app.setting")

    private val cancelWords = listOf("cancel", "use pin", "use password", "use pattern", "close", "not now")

    fun isPromptWindow(packageName: String, className: String?): Boolean {
        if (packageName in promptPackages) return true
        if (packageName != SYSTEM_UI || className == null) return false
        return className.contains("biometric", ignoreCase = true) || className.contains("AuthContainer", ignoreCase = true)
    }

    /** Windows that do not mean the prompt has gone (the shade, the keyboard, our own overlays). */
    fun keepsWaiting(packageName: String, className: String?, ownPackage: String, isKeyboard: Boolean): Boolean = when {
        isKeyboard -> true
        packageName == SYSTEM_UI || packageName == "android" || packageName in promptPackages -> true
        packageName == ownPackage -> className?.endsWith("Activity") != true
        else -> false
    }

    /** A tap on "Cancel" / "Use PIN" in the prompt: no tick afterwards. */
    fun isCancel(text: String): Boolean {
        val lower = text.lowercase()
        return cancelWords.any { it in lower }
    }

    fun isPromptPackage(packageName: String): Boolean = packageName in promptPackages || packageName == SYSTEM_UI
}

/**
 * An app asks for your fingerprint or face (banking, Google Pay, a password
 * manager): the island opens into the iPhone Face ID square while Android's
 * box is up. Android never tells other apps whether it worked, so this is a
 * best guess: if the box closes without a tap on Cancel / Use PIN, the island
 * shows the tick; otherwise it just closes.
 */
object AuthWatcher {
    private val handler = Handler(Looper.getMainLooper())
    private var waiting = false
    private var cancelled = false
    private var kind = AuthKind.Fingerprint

    private val timeout = Runnable { finish(success = false) }
    private val hide = Runnable { IslandController.setAuth(null) }

    /** A window came to the front (from the accessibility helper). */
    fun onWindow(context: Context, packageName: String, className: String?, ownPackage: String, isKeyboard: Boolean) {
        if (AuthRules.isPromptWindow(packageName, className)) {
            if (!IslandPrefs.appAuth.value || waiting) return
            waiting = true
            cancelled = false
            kind = BiometricKind.detect(context)
            handler.removeCallbacks(hide)
            handler.removeCallbacks(timeout)
            IslandController.setAuth(AuthState(kind, done = false))
            handler.postDelayed(timeout, MAX_WAIT_MS)
            return
        }
        if (!waiting) return
        if (AuthRules.keepsWaiting(packageName, className, ownPackage, isKeyboard)) return
        // Something else is in front now: the box has gone.
        finish(success = !cancelled)
    }

    /** A button was tapped somewhere; only taps inside the prompt count. */
    fun onClick(packageName: String, text: String) {
        if (!waiting || !AuthRules.isPromptPackage(packageName)) return
        if (AuthRules.isCancel(text)) cancelled = true
    }

    /** The accessibility helper went away mid-prompt. */
    fun reset() {
        waiting = false
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(hide)
        IslandController.setAuth(null)
    }

    private fun finish(success: Boolean) {
        waiting = false
        handler.removeCallbacks(timeout)
        if (success) {
            IslandController.setAuth(AuthState(kind, done = true))
            handler.removeCallbacks(hide)
            handler.postDelayed(hide, DONE_SHOW_MS)
        } else {
            IslandController.setAuth(null)
        }
    }

    private const val MAX_WAIT_MS = 45_000L
    private const val DONE_SHOW_MS = 1_300L
}
