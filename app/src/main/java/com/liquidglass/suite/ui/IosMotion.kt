package com.liquidglass.suite.ui

import android.os.Build
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// iOS motion blur. On iPhone, things that move in or out (the Dynamic Island's
// contents, banners, cards, Control Centre, an app zooming open) are soft
// while they travel and come into focus as they land. Call [motionBlur] inside
// a graphicsLayer with how far the thing still is from resting: 1 = fully
// blurred, 0 = sharp.
//
// The blur is a render effect of Android 12 (API 31). `BlurEffect` itself is a
// plain value object, but the effect is only ever handed to a RenderNode from
// API 31 up, and `Modifier.blur` is a no-op below it, so phones on Android 8-11
// (minSdk 26) get the same motion without the blur instead of a crash.

/** Android applies render-effect blur only from 12 (API 31). */
val renderEffectSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Blurs this layer by [amount] (0..1) of [max]; no blur (and no cost) once it is sharp. */
fun GraphicsLayerScope.motionBlur(amount: Float, max: Dp = 14.dp) {
    // Settings → Dynamic Island → Animations → Motion blur.
    val on = com.liquidglass.suite.dynamicbar.IslandPrefs.motionBlur.value
    if (!on || !renderEffectSupported) {
        renderEffect = null
        return
    }
    val radius = amount.coerceIn(0f, 1f) * max.toPx()
    renderEffect = if (radius >= 0.5f) BlurEffect(radius, radius, TileMode.Decal) else null
}
