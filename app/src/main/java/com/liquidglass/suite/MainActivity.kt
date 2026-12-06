package com.liquidglass.suite

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import com.liquidglass.suite.ui.setMotionContent
import androidx.activity.enableEdgeToEdge
import com.liquidglass.suite.ui.LiquidGlassApp
import com.liquidglass.suite.ui.LiquidGlassTheme
import com.liquidglass.suite.update.AppUpdater

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The settings screens are always dark: keep the bar icons white on every phone theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setMotionContent {
            LiquidGlassTheme {
                LiquidGlassApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Software Update: look for a new version every time the app opens.
        AppUpdater.check(this)
    }

    override fun onResume() {
        super.onResume()
        // Back from "Install unknown apps": open the installer straight away.
        AppUpdater.onResume(this)
    }
}
