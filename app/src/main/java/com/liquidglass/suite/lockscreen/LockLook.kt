package com.liquidglass.suite.lockscreen

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.ui.GlassPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The clock look from Clock & Widgets, live. */
@Composable
fun rememberClockLook(): ClockLook {
    val font by LockStyle.fontName.collectAsState()
    val weight by LockStyle.weight.collectAsState()
    val shape by LockStyle.shapeName.collectAsState()
    val d0 by LockStyle.drops[0].collectAsState()
    val d1 by LockStyle.drops[1].collectAsState()
    val d2 by LockStyle.drops[2].collectAsState()
    val d3 by LockStyle.drops[3].collectAsState()
    val material by LockStyle.materialName.collectAsState()
    val color by LockStyle.colorIndex.collectAsState()
    val hue by LockStyle.hue.collectAsState()
    return remember(font, weight, shape, d0, d1, d2, d3, material, color, hue) {
        ClockLook(
            font = LockStyle.font(),
            weight = weight,
            shape = LockStyle.shape(),
            drops = listOf(d0, d1, d2, d3),
            material = LockStyle.material(),
            color = clockColor(color, hue),
        )
    }
}

/** The chosen widgets, live. */
@Composable
fun rememberLockWidgets(): List<LockWidget> {
    val raw by LockStyle.widgetsRaw.collectAsState()
    return remember(raw) { LockLayout.decodeWidgets(raw) }
}

@Composable
fun rememberWidgetOffsets(): Map<LockWidget, Pair<Int, Int>> {
    val raw by LockStyle.offsetsRaw.collectAsState()
    return remember(raw) { LockLayout.decodeOffsets(raw) }
}

/** The "Wallpaper for glass" picture, reloaded when the user changes it; null when none is set. */
@Composable
fun rememberGlassWallpaper(): Bitmap? {
    val context = LocalContext.current
    val version by GlassPrefs.wallpaperVersion.collectAsState()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(version) {
        bitmap = withContext(Dispatchers.IO) { runCatching { GlassPrefs.loadWallpaper(context) }.getOrNull() }
    }
    return bitmap
}

/** Notification card colour from the Cards page. */
@Composable
fun rememberCardColor(): Color {
    val hue by NotifyPrefs.cardHue.collectAsState()
    val saturation by NotifyPrefs.cardSaturation.collectAsState()
    val brightness by NotifyPrefs.cardBrightness.collectAsState()
    val opacity by NotifyPrefs.cardOpacity.collectAsState()
    return remember(hue, saturation, brightness, opacity) { cardColor(hue, saturation, brightness, opacity) }
}

/** Card fill: the chosen colour, a little see-through so the glass shows at the edges. */
fun cardColor(hue: Float, saturation: Float, brightness: Float, opacity: Float): Color =
    Color.hsv(hue.coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), brightness.coerceIn(0f, 1f), alpha = 0.72f * opacity.coerceIn(0f, 1f))

/** Dark text on light cards, white on dark ones. */
fun cardTextColor(brightness: Float, saturation: Float): Color =
    if (brightness > 0.7f && saturation < 0.35f) Color(0xFF111114) else Color.White

/** The lock screen's card look (colour, text colour, glass, Hide text). */
@Composable
fun rememberLockCardStyle(): CardStyle {
    val brightness by NotifyPrefs.cardBrightness.collectAsState()
    val saturation by NotifyPrefs.cardSaturation.collectAsState()
    val hideText by NotifyPrefs.hideText.collectAsState()
    val lockGlass by com.liquidglass.suite.ui.GlassPrefs.lockGlass.collectAsState()
    val fill = rememberCardColor()
    return CardStyle(fill = fill, text = cardTextColor(brightness, saturation), glass = lockGlass, hideText = hideText)
}
