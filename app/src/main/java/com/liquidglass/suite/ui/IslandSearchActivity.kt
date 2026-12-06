package com.liquidglass.suite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.launcher.AppRepository
import com.liquidglass.suite.launcher.HomePrefs
import com.liquidglass.suite.launcher.SpotlightSearch
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * iOS 27 "Search or Ask": pull the Dynamic Island down and a search bar grows
 * out of it, over any app, with Siri Suggestions (your most used apps), app
 * results, "Ask" rows for the AI apps you have, the web and the Play Store.
 * The keyboard opens straight away.
 */
class IslandSearchActivity : ComponentActivity() {

    private var closing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        if (WindowBlur.supported(this)) WindowBlur.set(this, (GlassPrefs.blur.value * 90f + 20f).toInt())
        AppRepository.load(this)
        setMotionContent {
            LiquidGlassTheme {
                val apps by AppRepository.apps.collectAsState()
                val style by HomePrefs.iconStyle.collectAsState()
                val grow = remember { Animatable(0f) }
                LaunchedEffect(closing) {
                    if (closing) {
                        grow.animateTo(0f, tween(160))
                        finishQuietly()
                    } else {
                        grow.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 420f))
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    FrostedLayer(visible = !closing)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val f = grow.value
                                // Grows down out of the island at the top centre.
                                val scale = 0.6f + 0.4f * f
                                scaleX = scale
                                scaleY = 0.3f + 0.7f * f
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                alpha = (f * 1.5f).coerceIn(0f, 1f)
                                motionBlur(1f - f, 14.dp)
                            },
                    ) {
                        SpotlightSearch(
                            apps = apps,
                            style = style,
                            onDismiss = { closing = true },
                            onLaunch = { AppRepository.launch(this@IslandSearchActivity, it) },
                            onLongPress = { AppRepository.launch(this@IslandSearchActivity, it) },
                            placeholder = "Search or Ask",
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // An app or the web opened from a result: go away instead of waiting behind it.
        if (!isChangingConfigurations) finishQuietly()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        finishQuietly()
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) FrostedBackdrop.clear()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun finishQuietly() {
        if (isFinishing) return
        finish()
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var opening = false

        /** Same as Control Centre: blurred snapshot first (island hidden), then open. */
        fun open(context: Context) {
            if (opening) return
            opening = true
            val app = context.applicationContext
            scope.launch {
                try {
                    if (FrostedBackdrop.needed(app) && FrostedBackdrop.canCapture()) {
                        IslandController.setCaptureHidden(true)
                        try {
                            FrostedBackdrop.capture(app)
                        } finally {
                            IslandController.setCaptureHidden(false)
                        }
                    }
                    val starter = DepthCaptureService.overlayContext() ?: app
                    runCatching {
                        starter.startActivity(
                            Intent(app, IslandSearchActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                        )
                    }
                } finally {
                    opening = false
                }
            }
        }
    }
}
