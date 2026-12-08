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
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import android.os.SystemClock
import androidx.compose.runtime.snapshotFlow
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
        setMotionContent {
            LiquidGlassTheme {
                val grow = remember { Animatable(0f) }
                val scope = rememberCoroutineScope()
                LaunchedEffect(closing) {
                    if (closing) {
                        grow.animateTo(0f, tween(170))
                        finishQuietly()
                    } else {
                        // The window is already up (invisible) while the snapshot
                        // finishes; grow in as soon as it is ready.
                        withTimeoutOrNull(READY_WAIT_MS) {
                            snapshotFlow { FrostedBackdrop.busy }.first { !it }
                        }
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
        if (isChangingConfigurations) return
        // The switches helper pulls the phone's own panel down to press a tile,
        // and that covers this panel for a moment. That stop is not the user
        // leaving: stay, so the panel is still there when the tile is pressed.
        if (SystemToggles.pressedRecently()) return
        finishQuietly()
    }

    // Home pressed (button or gesture): close at once.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (SystemToggles.pressedRecently()) return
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
        private var openedAt = 0L

        /** Longest the panel waits (invisible) for the frosted snapshot. */
        private const val READY_WAIT_MS = 650L

        /**
         * Opens at once. The blurred snapshot (Samsung has no live blur) is
         * taken at the same time — usually already started when the finger
         * touched the corner — instead of first, which made it feel slow.
         * The new window stays see-through until the snapshot is ready, so it
         * is not in the picture.
         */
        fun open(context: Context) {
            val now = SystemClock.uptimeMillis()
            if (now - openedAt < 400L) return
            openedAt = now
            val app = context.applicationContext
            FrostedBackdrop.prepare(app)
            // Started from the accessibility helper's context when it is on:
            // Android lets accessibility services open screens from anywhere.
            val starter = DepthCaptureService.overlayContext() ?: app
            runCatching {
                starter.startActivity(
                    Intent(app, ControlCenterActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            }
        }
    }
}
