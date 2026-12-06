package com.liquidglass.suite.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.liquidglass.suite.lockscreen.DepthCaptureService
import com.liquidglass.suite.ui.Backdrop
import com.liquidglass.suite.ui.BackdropArea
import com.liquidglass.suite.ui.LiquidGlassTheme
import com.liquidglass.suite.ui.LocalBackdrop
import com.liquidglass.suite.ui.LocalGlassStyle
import com.liquidglass.suite.ui.backdropArea
import com.liquidglass.suite.ui.motionBlur
import com.liquidglass.suite.ui.rememberBackdropImages
import com.liquidglass.suite.ui.rememberGlassStyle
import com.liquidglass.suite.ui.setMotionContent

/**
 * iOS 27 Notification Centre over any app (TikTok, YouTube …), opened by
 * pulling down on the left side of the status bar. On our home screen the
 * same panel opens inside the home screen instead.
 *
 * It draws its own wallpaper, so unlike Control Centre it needs no
 * screenshot first and opens at once.
 */
class NotificationCentreActivity : ComponentActivity() {

    private var closing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setMotionContent {
            LiquidGlassTheme {
                val drop = remember { Animatable(0f) }
                BackHandler { closing = true }
                LaunchedEffect(closing) {
                    if (closing) {
                        drop.animateTo(0f, tween(220))
                        finishQuietly()
                    } else {
                        drop.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 380f))
                    }
                }
                // The same Liquid Glass as the home screen: cards bend the wallpaper.
                val glassStyle = rememberGlassStyle()
                val picture = com.liquidglass.suite.launcher.rememberCentreWallpaper()
                val images = rememberBackdropImages(picture, glassStyle.blur)
                val area = remember { BackdropArea() }
                val backdrop = remember(images) { images?.let { Backdrop(it, area) } }
                CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassStyle provides glassStyle) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .backdropArea(area)
                            .graphicsLayer {
                                // iOS: the sheet slides down from the top edge.
                                val f = drop.value
                                translationY = -size.height * (1f - f)
                                alpha = (f * 1.6f).coerceIn(0f, 1f)
                                motionBlur(1f - f, 16.dp)
                            },
                    ) {
                        NotificationCentre(onDismiss = { closing = true }, wallpaper = picture)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // A notification opened its app, or the screen went off: go away.
        if (!isChangingConfigurations) finishQuietly()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        finishQuietly()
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

        fun open(context: Context) {
            val now = SystemClock.uptimeMillis()
            if (now - openedAt < 400L) return
            openedAt = now
            val app = context.applicationContext
            // Accessibility helper's context: Android lets it open screens over any app.
            val starter = DepthCaptureService.overlayContext() ?: app
            runCatching {
                starter.startActivity(
                    Intent(app, NotificationCentreActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            }
        }
    }
}
