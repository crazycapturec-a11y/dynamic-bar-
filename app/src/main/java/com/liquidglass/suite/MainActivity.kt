package com.liquidglass.suite

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import com.liquidglass.suite.ui.setMotionContent
import androidx.activity.enableEdgeToEdge
import com.liquidglass.suite.ui.LiquidGlassApp
import com.liquidglass.suite.ui.LiquidGlassTheme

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
}
