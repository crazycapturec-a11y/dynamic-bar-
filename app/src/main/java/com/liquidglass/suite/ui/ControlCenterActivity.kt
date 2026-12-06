package com.liquidglass.suite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Control Centre over any app. Opened by pulling down on the right side of
 * the status bar (an invisible strip the island service puts there through
 * the accessibility helper, so Samsung's panel does not get the swipe).
 */
class ControlCenterActivity : ComponentActivity() {

    private var closing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        if (WindowBlur.supported(this)) WindowBlur.set(this, (GlassPrefs.blur.value * 90f + 20f).toInt())
        setContent {
            LiquidGlassTheme {
                val grow = remember { Animatable(0f) }
                val scope = rememberCoroutineScope()
                LaunchedEffect(closing) {
                    if (closing) {
                        grow.animateTo(0f, tween(170))
                        finishQuietly()
                    } else {
                        grow.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 420f))
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    FrostedLayer(visible = !closing)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val f = grow.value
                                val scale = 0.86f + 0.14f * f
                                scaleX = scale
                                scaleY = scale
                                // iOS: Control Centre grows out of the top-right corner.
                                transformOrigin = TransformOrigin(0.85f, 0f)
                                translationY = -size.height * 0.06f * (1f - f)
                                alpha = (f * 1.6f).coerceIn(0f, 1f)
                                motionBlur(1f - f, 16.dp)
                            },
                    ) {
                        ControlCenter(onDismiss = { scope.launch { closing = true } })
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // An app opened from a control, or the screen went off: go away
        // instead of waiting behind it.
        if (!isChangingConfigurations) finishQuietly()
    }

    // Home pressed (button or gesture): close at once.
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

        /**
         * Takes the blurred snapshot first (Samsung has no live blur), with the
         * island hidden so it is not frozen into the picture, then opens.
         */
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
                    // Started from the accessibility helper's context when it is on:
                    // Android lets accessibility services open screens from anywhere.
                    val starter = DepthCaptureService.overlayContext() ?: app
                    runCatching {
                        starter.startActivity(
                            Intent(app, ControlCenterActivity::class.java)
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
