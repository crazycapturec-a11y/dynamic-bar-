package com.liquidglass.suite.lockscreen

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.liquidglass.suite.dynamicbar.AiFocus
import com.liquidglass.suite.dynamicbar.AuthRules
import com.liquidglass.suite.dynamicbar.AuthWatcher
import com.liquidglass.suite.dynamicbar.IslandController
import androidx.annotation.RequiresApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Accessibility helper. Android 13+ does not let apps read the wallpaper, so
 * the lock-screen depth effect cannot get the wallpaper's pixels directly.
 * Instead, the lock screen briefly draws nothing (the system paints the real
 * lock wallpaper behind its window) and this service takes one screenshot of
 * that bare wallpaper. The person in it is cut out on-device and cached; it is
 * only taken again when the wallpaper changes.
 *
 * The service reads no screen content. The only events it receives are
 * "a different window came to the front", used to tell when an assistant or
 * AI app is open so the island can show the Siri glow (see [AiFocus]).
 * It also opens the power menu and the system Quick
 * Settings for the Control Centre buttons that need them.
 */
class DepthCaptureService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // The top-edge strips first, so the island (re-attached when it hears
        // about this connection) ends up on top of them.
        runCatching { com.liquidglass.suite.ui.EdgeStrips.attach(this) }
            .onFailure { com.liquidglass.suite.ui.HelperLog.note(this, "Strips failed: $it") }
        _connected.value = true
        watchScreen()
        com.liquidglass.suite.ui.HelperLog.note(this, "Depth helper connected")
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.liquidglass.suite.ui.EdgeStrips.refresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        // Button taps: only used to see "Cancel" on Android's fingerprint box (disabled on Play).
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return
            val pkg = event.packageName?.toString() ?: return
            if (!AuthRules.isPromptPackage(pkg)) return
            val label = (event.text.joinToString(" ") + " " + (event.contentDescription ?: "")).trim()
            AuthWatcher.onClick(pkg, label)
            return
        }
        // Window changes: the package of the window that came to the front
        // decides the island's Siri glow and the Face ID square.
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // The green call bar hides while the call screen is in front.
        com.liquidglass.suite.dynamicbar.ForegroundApp.set(pkg)
        if (pkg != SYSTEM_UI && pkg != "android" &&
            IslandController.lockBadge.value == com.liquidglass.suite.dynamicbar.LockBadge.Locked
        ) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            if (km?.isKeyguardLocked == false) IslandController.clearLock()
        }
        // Game Mode: a game coming to the front (when there is no Usage access).
        com.liquidglass.suite.dynamicbar.GameMode.onWindow(this, pkg)
        // Paused for a game: the helper does nothing until the game is left.
        if (com.liquidglass.suite.dynamicbar.GameMode.paused) return
        val keyboard = isKeyboard(pkg)
        AuthWatcher.onWindow(this, pkg, event.className?.toString(), packageName, keyboard)
        // A swipe in the Control Centre corner that Samsung's own panel caught
        // anyway: close that panel and open ours instead.
        // An app came to the front (opened, or Home pressed): put our panel away.
        if (!keyboard) com.liquidglass.suite.ui.PanelOverlay.onAppChanged(pkg, packageName)
        val caught = cornerAction
        if (com.liquidglass.suite.ui.SystemToggles.pressing) {
            // Our Control Centre is pressing a switch in Samsung's panel: leave it be.
        } else if (pkg == SYSTEM_UI && caught != null && SystemClock.uptimeMillis() - cornerSwipeAt < CORNER_CATCH_MS) {
            disarmCornerCatch()
            dismissShade()
            caught()
        } else if (pkg == SYSTEM_UI) {
            replaceShade(event)
        }
        val ai = AiFocus.next(
            current = IslandController.aiActive.value,
            packageName = pkg,
            ownPackage = packageName,
            isKeyboard = keyboard,
            className = event.className?.toString(),
        )
        if (ai != IslandController.aiActive.value) IslandController.setAiActive(ai)
    }

    /**
     * Samsung's panel opened without a touch on our strips (they were
     * bypassed somehow): close it and show ours instead. Only for the shade
     * itself, never the volume bar, power menu or a heads-up notification.
     */
    private fun replaceShade(event: AccessibilityEvent) {
        val prefs = com.liquidglass.suite.ui.ControlCenterPrefs
        if (!prefs.handle.value || !prefs.replaceShade.value) return
        if (SystemClock.uptimeMillis() < allowShadeUntil) return
        if (com.liquidglass.suite.ui.PanelOverlay.isShowing) return
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val power = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        if (keyguard?.isKeyguardLocked == true || power?.isInteractive == false) {
            quietShade()
            return
        }
        // Just unlocked (or the screen just came on): Samsung's lock screen is
        // itself the "notification shade" window, and it sends shade events as
        // it slides away. That is not a pull, so never open our Notification
        // Centre for it.
        if (SystemClock.uptimeMillis() < quietUntil) return
        val words = (event.text.joinToString(" ") + " " + (event.contentDescription ?: "")).lowercase()
        val kind = when {
            ShadeRules.isQuickPanel(words) -> com.liquidglass.suite.ui.PanelKind.Control
            ShadeRules.isShade(words) -> {
                // The strip touched last decides, if it was just now.
                val strips = com.liquidglass.suite.ui.EdgeStrips
                if (SystemClock.uptimeMillis() - strips.lastTouchAt < 2_000L) strips.lastKind
                else com.liquidglass.suite.ui.PanelKind.Notifications
            }
            else -> return
        }
        com.liquidglass.suite.ui.HelperLog.note(this, "Samsung panel replaced by ours: $kind")
        dismissShade()
        com.liquidglass.suite.ui.PanelOverlay.show(this, kind)
    }

    /** Screen on/off and unlock: a few quiet seconds for the shade replacement. */
    private var screenWatch: android.content.BroadcastReceiver? = null

    private fun watchScreen() {
        if (screenWatch != null) return
        val watcher = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: android.content.Intent?) {
                quietShade()
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_SCREEN_ON)
            addAction(android.content.Intent.ACTION_SCREEN_OFF)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this, watcher, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onSuccess { screenWatch = watcher }
    }

    private fun stopWatchingScreen() {
        screenWatch?.let { runCatching { unregisterReceiver(it) } }
        screenWatch = null
    }

    private fun isKeyboard(pkg: String): Boolean = runCatching {
        Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
            ?.split(':')
            ?.any { it.substringBefore('/') == pkg } == true
    }.getOrDefault(false)

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        com.liquidglass.suite.ui.HelperLog.note(this, "Depth helper unbound")
        stopWatchingScreen()
        com.liquidglass.suite.ui.EdgeStrips.detach()
        instance = null
        _connected.value = false
        IslandController.setAiActive(false)
        AuthWatcher.reset()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopWatchingScreen()
        com.liquidglass.suite.ui.EdgeStrips.detach()
        instance = null
        _connected.value = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: DepthCaptureService? = null

        /** True while the user has the service switched on and Android has bound it. */
        val isRunning: Boolean get() = instance != null

        private val _connected = kotlinx.coroutines.flow.MutableStateFlow(false)

        /** Live version of [isRunning], so overlays can move into our windows when it connects. */
        val connected: kotlinx.coroutines.flow.StateFlow<Boolean> = _connected

        /**
         * Context whose WindowManager can add TYPE_ACCESSIBILITY_OVERLAY windows.
         * Those sit above the status bar, so the island at the camera can be
         * touched (an app overlay there is under the status bar, which takes the taps).
         */
        fun overlayContext(): Context? = instance

        /** Screenshots need Android 11 (disabled in Play Store builds). */
        val canCapture: Boolean
            get() = !com.liquidglass.suite.BuildConfig.PLAY_STORE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        /** Whether the service is switched on in Accessibility settings (bound or not). */
        /**
         * Off, on and running, or "stopped": the switch shows ON but Android is
         * not running it (after a crash Android leaves it stopped until it is
         * turned off and on again).
         */
        fun status(context: Context): HelperStatus = when {
            instance != null -> HelperStatus.Running
            isEnabled(context) -> HelperStatus.Stopped
            else -> HelperStatus.Off
        }

        fun isEnabled(context: Context): Boolean {
            val ours = ComponentName(context, DepthCaptureService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
        }

        fun openSettings(context: Context) {
            if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
                com.liquidglass.suite.ui.AccessibilityDisclosureActivity.launch(context)
                return
            }
            openSystemSettings(context)
        }

        internal fun openSystemSettings(context: Context) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }

        /** Takes a screenshot of the whole display, or returns null if it cannot. */
        suspend fun captureScreen(): Bitmap? {
            if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return null
            val service = instance ?: return null
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
            return capture(service)
        }

        @RequiresApi(Build.VERSION_CODES.R)
        private suspend fun capture(service: DepthCaptureService): Bitmap? =
            suspendCancellableCoroutine { continuation ->
                val callback = object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        val bitmap = runCatching {
                            val hardware = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            // Hardware bitmaps cannot be read pixel by pixel; ML Kit needs a copy.
                            val copy = hardware?.copy(Bitmap.Config.ARGB_8888, false)
                            hardware?.recycle()
                            copy
                        }.getOrNull()
                        runCatching { result.hardwareBuffer.close() }
                        if (continuation.isActive) continuation.resume(bitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                }
                runCatching {
                    service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor, callback)
                }.onFailure { if (continuation.isActive) continuation.resume(null) }
            }

        /** Opens the system power menu. False when the service is off. */
        fun openPowerMenu(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG) == true

        private const val SYSTEM_UI = "com.android.systemui"
        private const val CORNER_CATCH_MS = 900L

        @Volatile
        private var cornerSwipeAt = 0L

        @Volatile
        private var cornerAction: (() -> Unit)? = null

        /** A finger just went down on one of the island's corner strips. */
        fun armCornerCatch(action: () -> Unit) {
            cornerAction = action
            cornerSwipeAt = SystemClock.uptimeMillis()
        }

        /** Ours opened by itself: nothing to catch. */
        fun disarmCornerCatch() {
            cornerAction = null
            cornerSwipeAt = 0L
        }

        /** Closes the system notification shade / quick panel if it is open (Android 12+). */
        fun dismissShade(): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
            return instance?.performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE) == true
        }

        /** Takes a normal Android screenshot (saved to Gallery, with the phone's own preview). */
        fun systemScreenshot(): Boolean {
            if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
            return instance?.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) == true
        }

        /** Samsung's panel opened on purpose (a Control Centre button): don't replace it. */
        @Volatile
        private var allowShadeUntil = 0L

        /** Until then, shade events are the lock screen going away, not a pull (see replaceShade). */
        @Volatile
        private var quietUntil = 0L

        /** Unlock, screen on/off or our lock screen closing: no Notification Centre for a moment. */
        fun quietShade() {
            quietUntil = SystemClock.uptimeMillis() + UNLOCK_QUIET_MS
        }

        private const val UNLOCK_QUIET_MS = 3_500L

        /** For a few seconds Samsung's panel may stay open (we opened it on purpose). */
        fun allowShade() {
            allowShadeUntil = SystemClock.uptimeMillis() + 15_000L
        }

        /** Pulls down the system Quick Settings (screen recorder, cast, rotation tiles). */
        fun openQuickSettings(): Boolean {
            allowShade()
            return instance?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) == true
        }
    }
}

enum class HelperStatus { Off, Stopped, Running }

/** Which system windows count as Samsung's panel (pure, for tests). */
object ShadeRules {
    fun isQuickPanel(words: String): Boolean =
        words.contains("quick settings") || words.contains("quick panel")

    fun isShade(words: String): Boolean =
        words.contains("notification shade") || words.contains("notification panel") ||
            words.contains("notifications shade")
}
