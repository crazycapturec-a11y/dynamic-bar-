package com.liquidglass.suite.launcher

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.liquidglass.suite.lockscreen.WallpaperDepth
import com.liquidglass.suite.ui.GlassPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The picture home-screen glass is cut from: the "Wallpaper for glass" the user
 * picked, else the system wallpaper (when Android lets us read it). Null means
 * the glass falls back to a frosted tint.
 */
@Composable
fun rememberHomeGlassPicture(): Bitmap? {
    val context = LocalContext.current
    val version by GlassPrefs.wallpaperVersion.collectAsState()
    val depthVersion by WallpaperDepth.version.collectAsState()
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(version, depthVersion) {
        picture = withContext(Dispatchers.IO) {
            runCatching { GlassPrefs.loadWallpaper(context) ?: WallpaperDepth.homeWallpaper(context) }.getOrNull()
        }
    }
    return picture
}
