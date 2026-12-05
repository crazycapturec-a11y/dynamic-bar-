package com.liquidglass.suite.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Real-time blur of whatever is behind a window: on the home screen that is
 * the system wallpaper. Android 12+ (and only when the phone has cross-window
 * blur switched on, which most do unless battery saver is on).
 */
object WindowBlur {

    /** The biggest radius, reached with Blur strength at 100%. */
    val MaxRadius = 110.dp

    fun supported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val manager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        return runCatching { manager.isCrossWindowBlurEnabled }.getOrDefault(false)
    }

    /** Blurs everything behind [activity]'s window by [radiusPx]; 0 turns it off. */
    fun set(activity: Activity, radiusPx: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val window = activity.window ?: return
        runCatching {
            if (radiusPx > 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
            val attributes = window.attributes
            if (attributes.blurBehindRadius != radiusPx) {
                attributes.blurBehindRadius = radiusPx
                window.attributes = attributes
            }
        }
    }
}

internal tailrec fun Context.hostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.hostActivity()
    else -> null
}

/**
 * Blurs the wallpaper behind this screen while [active], easing in and out
 * like iOS. The strength follows Blur & Liquid Glass → Blur strength.
 */
@Composable
fun WallpaperBlurEffect(active: Boolean) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val strength by GlassPrefs.blur.collectAsState()
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(if (active) 320 else 240),
        label = "wallpaperBlur",
    )
    val maxPx = with(density) { WindowBlur.MaxRadius.toPx() }
    LaunchedEffect(progress, strength) {
        val activity = context.hostActivity() ?: return@LaunchedEffect
        WindowBlur.set(activity, (maxPx * strength * progress).roundToInt())
    }
    DisposableEffect(Unit) {
        onDispose { context.hostActivity()?.let { WindowBlur.set(it, 0) } }
    }
}
