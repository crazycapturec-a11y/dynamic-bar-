package com.liquidglass.suite.ui

import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// iOS motion blur. On iPhone, things that move in or out (the Dynamic Island's
// contents, banners, cards, Control Centre, an app zooming open) are soft
// while they travel and come into focus as they land. Call [motionBlur] inside
// a graphicsLayer with how far the thing still is from resting: 1 = fully
// blurred, 0 = sharp. Android 12+; older phones just skip the blur.

/** Blurs this layer by [amount] (0..1) of [max]; no blur (and no cost) once it is sharp. */
fun GraphicsLayerScope.motionBlur(amount: Float, max: Dp = 14.dp) {
    // Settings → Dynamic Island → Animations → Motion blur.
    val on = com.liquidglass.suite.dynamicbar.IslandPrefs.motionBlur.value
    val radius = if (on) amount.coerceIn(0f, 1f) * max.toPx() else 0f
    renderEffect = if (radius >= 0.5f) BlurEffect(radius, radius, TileMode.Decal) else null
}
