package com.liquidglass.suite.ui

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.liquidglass.suite.lockscreen.HelperStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Second accessibility helper, only for the Control Centre switches (see
 * [SystemToggles]). It does nothing until a button is tapped; then it pulls
 * the phone's quick panel down behind our Control Centre, presses the same
 * switch there and puts the panel away. It reads only that panel.
 *
 * It is separate from the lock screen depth helper so that one keeps its
 * smaller permission and keeps running whatever happens here.
 */
class SwitchService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
        HelperLog.note(this, "Switches helper connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        _connected.value = false
        HelperLog.note(this, "Switches helper unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        _connected.value = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        internal var instance: SwitchService? = null
            private set

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected

        fun isEnabled(context: Context): Boolean {
            if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return false
            val ours = ComponentName(context, SwitchService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
        }

        fun status(context: Context): HelperStatus = when {
            com.liquidglass.suite.BuildConfig.PLAY_STORE -> HelperStatus.Off
            instance != null -> HelperStatus.Running
            isEnabled(context) -> HelperStatus.Stopped
            else -> HelperStatus.Off
        }
    }
}

/** Opens the places needed to turn the switches helper on. */
object SwitchSetup {

    /** The helper's own switch in Accessibility (Android 12+), else the Accessibility list. */
    fun open(context: Context) {
        if (com.liquidglass.suite.BuildConfig.PLAY_STORE) return
        val component = ComponentName(context, SwitchService::class.java).flattenToString()
        val direct = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            runCatching { context.startActivity(direct) }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    /** App info, where ⋮ → "Allow restricted settings" lives on Android 13+. */
    fun openAppInfo(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
