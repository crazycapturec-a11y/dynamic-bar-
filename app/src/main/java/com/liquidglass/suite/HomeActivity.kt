package com.liquidglass.suite

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import com.liquidglass.suite.ui.setMotionContent
import androidx.activity.enableEdgeToEdge
import com.liquidglass.suite.launcher.HomeScreen
import com.liquidglass.suite.launcher.HomeSignals
import com.liquidglass.suite.ui.LiquidGlassTheme

/**
 * The home screen. Registered with the HOME intent filter so the user can make
 * it the default launcher; it draws over the real wallpaper.
 */
class HomeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Transparent system bars with white icons over the wallpaper. The real
        // status bar stays visible: hiding it and drawing a copy left two clocks
        // on screen on phones (Samsung) that keep showing the system one.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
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

    override fun onResume() {
        super.onResume()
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
