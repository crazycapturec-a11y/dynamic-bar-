package com.liquidglass.suite.standby

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.liquidglass.suite.ui.LiquidGlassTheme

/**
 * iOS StandBy. It opens over the keyguard when the charger goes in, keeps the
 * screen awake, and closes as soon as the cable is pulled or the screen is
 * tapped. It never unlocks anything: the real keyguard stays underneath.
 */
class StandByActivity : ComponentActivity() {

    private var powerWatcher: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StandByPrefs.init(this)

        val preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
        if (!preview && !isCharging(this)) {
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        // A nightstand screen stays lit while the cable is in.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        visible = true
        current = this
        if (!preview) watchPower()

        setContent {
            LiquidGlassTheme {
                StandByScreen(onClose = { finish() })
            }
        }
    }

    private fun watchPower() {
        val watcher = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_POWER_DISCONNECTED) finish()
            }
        }
        val filter = IntentFilter(Intent.ACTION_POWER_DISCONNECTED)
        runCatching {
            ContextCompat.registerReceiver(this, watcher, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onSuccess { powerWatcher = watcher }
    }

    override fun onDestroy() {
        powerWatcher?.let { runCatching { unregisterReceiver(it) } }
        powerWatcher = null
        if (current === this) current = null
        visible = false
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PREVIEW = "preview"

        /** Kept so the lock screen overlay does not fight StandBy for the screen. */
        @Volatile
        var visible: Boolean = false
            private set

        @Volatile
        private var current: StandByActivity? = null

        /** Closes StandBy when the cable comes out. */
        fun dismiss(context: Context) {
            current?.finish()
        }
    }
}

internal fun isCharging(context: Context): Boolean {
    val status = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull() ?: return false
    val plugged = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    val state = status.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    return plugged != 0 ||
        state == BatteryManager.BATTERY_STATUS_CHARGING ||
        state == BatteryManager.BATTERY_STATUS_FULL
}

internal fun isLocked(context: Context): Boolean {
    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    return keyguard?.isKeyguardLocked == true
}
