package com.liquidglass.suite

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.liquidglass.suite.launcher.HomeScreen
import com.liquidglass.suite.ui.LiquidGlassTheme

/**
 * The home screen. Registered with the HOME intent filter so the user can make
 * it the default launcher; it draws over the real wallpaper.
 */
class HomeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiquidGlassTheme {
                HomeScreen(
                    onOpenSettings = {
                        startActivity(Intent(this, MainActivity::class.java))
                    }
                )
            }
        }
    }

    override fun onBackPressed() {
        // A launcher never closes on back.
        moveTaskToBack(true)
    }
}
