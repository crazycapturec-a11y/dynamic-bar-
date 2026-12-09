package com.liquidglass.suite

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import com.liquidglass.suite.ui.setMotionContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.liquidglass.suite.launcher.HomePrefs
import com.liquidglass.suite.launcher.HomeScreen
import com.liquidglass.suite.launcher.HomeSignals
import com.liquidglass.suite.ui.LiquidGlassTheme
import kotlinx.coroutines.launch

/**
 * The home screen. Registered with the HOME intent filter so the user can make
 * it the default launcher; it draws over the real wallpaper.
 */
class HomeActivity : ComponentActivity() {

    /** What the switch says right now, so the bar can be put back after focus returns. */
    private var hideBar = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Transparent system bars with white icons over the wallpaper. The real
        // status bar stays visible unless the user turns on "Hide status bar".
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        HomePrefs.init(this)
        applyStatusBar(HomePrefs.hideStatusBar.value)
        // The switch changes the bar at once, without leaving the home screen.
        lifecycleScope.launch {
            HomePrefs.hideStatusBar.collect { applyStatusBar(it) }
        }
        // The window is attached after onCreate; hide again once it is drawn.
        window.decorView.postDelayed({ applyStatusBarNow(hideBar) }, 300L)
        // A launcher never closes on back, and must not push itself behind the
        // last app either (that brought old apps back to the front). Folders and
        // search handle back themselves; otherwise back does nothing here.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = Unit
            },
        )
        setMotionContent {
            LiquidGlassTheme {
                HomeScreen(
                    onOpenSettings = {
                        // Its own task: settings must not live inside the home task, or the
                        // home screen shows up in Recents as a "running" app.
                        startActivity(
                            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                )
            }
        }
    }

    /**
     * Hide or show the phone's status bar on this screen only.
     *
     * The window has no insets controller until it is attached, and a hide
     * request sent before that is dropped without an error. So the request is
     * posted to the decor view, which runs it after the window is attached.
     */
    private fun applyStatusBar(hidden: Boolean) {
        hideBar = hidden
        window.decorView.post { applyStatusBarNow(hidden) }
    }

    private fun applyStatusBarNow(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView) ?: return
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
            // Swipe down from the top still shows it for a moment, like iOS.
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    /** The window is attached and focused here: the first moment a hide sticks. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyStatusBar(hideBar)
    }

    override fun onResume() {
        super.onResume()
        // Coming back to the home screen: put the bar back how the switch says.
        applyStatusBar(HomePrefs.hideStatusBar.value)
        HomeSignals.setVisible(true)
    }

    override fun onPause() {
        HomeSignals.setVisible(false)
        super.onPause()
    }

    // Home pressed while the home screen is already showing: like iOS, it
    // closes Control Centre, folders, search and edit mode.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        HomeSignals.homePressed()
    }
}
