package com.liquidglass.suite.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import com.liquidglass.suite.ui.setMotionContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.liquidglass.suite.ui.LiquidGlassTheme
import androidx.core.content.ContextCompat

/**
 * The iOS-style lock screen. It is an activity shown over the system keyguard
 * (`showWhenLocked`), so the real lock screen and its security stay in place —
 * we only paint the clock, widgets and notifications on top. It dismisses with
 * a swipe up, Back, or after 45 seconds, and whenever the phone is unlocked.
 */
class LockActivity : ComponentActivity() {

    private var unlockWatcher: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LockPrefs.init(this)

        val preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (!preview && keyguard?.isKeyguardLocked != true) {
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

        // Real status bar on top (white icons), navigation bar hidden.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        LockTrigger.showing = true
        unlocked.value = false
        watchUnlock()

        setMotionContent {
            LiquidGlassTheme {
                LockScreenHost(
                    preview = preview,
                    onClose = { finish() },
                )
            }
        }
    }

    /** If the phone is unlocked some other way (fingerprint, smart lock), step aside. */
    private fun watchUnlock() {
        val watcher = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                // iPhone: the lock screen stays for a moment while the island plays
                // Face ID and the hidden previews open up; LockScreenHost then
                // closes it (or waits for a swipe if "stay on lock screen" is on).
                if (intent?.action == Intent.ACTION_USER_PRESENT && !keepOnUnlock) unlocked.value = true
            }
        }
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        runCatching {
            ContextCompat.registerReceiver(this, watcher, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onSuccess { unlockWatcher = watcher }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onDestroy() {
        // Our lock screen going away is not a pull on the shade.
        DepthCaptureService.quietShade()
        unlockWatcher?.let { runCatching { unregisterReceiver(it) } }
        unlockWatcher = null
        LockTrigger.showing = false
        keepOnUnlock = false
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PREVIEW = "preview"

        /** Flips to true when the phone is unlocked while this lock screen is up. */
        val unlocked = kotlinx.coroutines.flow.MutableStateFlow(false)

        /** Set while the clock Customise panel unlocks the phone, so unlocking does not close it. */
        @Volatile
        var keepOnUnlock = false
    }
}
