package com.liquidglass.suite.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import com.liquidglass.suite.lockscreen.DepthCaptureService
import android.os.SystemClock
import com.liquidglass.suite.dynamicbar.IslandController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Blur for phones that switch Android's window blur off (Samsung does, even on
 * the newest Android): just before a panel opens, the accessibility helper takes
 * one screenshot of the home screen, which is shrunk and blurred in the app and
 * drawn behind the panel. It looks the same as live blur because nothing behind
 * a panel moves while it is open.
 */
object FrostedBackdrop {

    /** The blurred picture of the screen, while a panel needs it. */
    var image by mutableStateOf<ImageBitmap?>(null)
        private set

    /**
     * The same shot with a light blur. Panels draw this one first and the strong
     * one over it as the pull grows, so the blur deepens with the finger.
     */
    var lightImage by mutableStateOf<ImageBitmap?>(null)
        private set

    /** True when Android itself cannot blur behind our window on this phone. */
    fun needed(context: Context): Boolean = !WindowBlur.supported(context)

    /** True when the screenshot route is available (helper on, Android 11+). */
    fun canCapture(): Boolean = DepthCaptureService.isRunning && DepthCaptureService.canCapture

    /** Which kind of blur this phone gets, for the settings page. */
    fun mode(context: Context): Mode = when {
        !needed(context) -> Mode.Live
        canCapture() -> Mode.Snapshot
        else -> Mode.None
    }

    enum class Mode { Live, Snapshot, None }

    /**
     * Screenshots the screen as it is now and blurs it. Call before the panel
     * appears so the panel is not in the picture. Returns quickly (at most ~0.5 s).
     */
    suspend fun capture(context: Context): Boolean {
        if (!needed(context) || !canCapture()) return false
        val shot = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { DepthCaptureService.captureScreen() } ?: return false
        val strength = GlassPrefs.blur.value
        // Two strengths from one shot: the light one keeps some detail, the strong
        // one is the fully open look. A panel blends them as the pull grows.
        val pair = withContext(Dispatchers.Default) {
            frost(shot, 0.18f, scale = LIGHT_SCALE, radiusBase = 1f, radiusSpan = 3f) to
                frost(shot, strength)
        }
        lightImage = pair.first?.asImageBitmap()
        image = pair.second?.asImageBitmap()
        shot.recycle()
        return image != null || lightImage != null
    }

    fun clear() {
        image = null
        lightImage = null
        takenAt = 0L
    }

    /* ---------- Early snapshot, so panels open without waiting ---------- */

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var takenAt = 0L

    /** True while a snapshot for the next panel is being taken. */
    var busy by mutableStateOf(false)
        private set

    /**
     * Starts the snapshot now (island hidden) without waiting for it. Called
     * when a finger lands on the Control Centre corner and again when the
     * panel opens; a fresh or running snapshot is reused.
     */
    fun prepare(context: Context) {
        val app = context.applicationContext
        if (!needed(app) || !canCapture()) return
        if (job?.isActive == true) return
        if (image != null && SystemClock.uptimeMillis() - takenAt < FRESH_MS) return
        busy = true
        job = scope.launch {
            IslandController.setCaptureHidden(true)
            try {
                if (capture(app)) takenAt = SystemClock.uptimeMillis()
            } finally {
                IslandController.setCaptureHidden(false)
                busy = false
            }
        }
    }

    private fun frost(
        shot: Bitmap,
        strength: Float,
        scale: Int = SCALE,
        radiusBase: Float = 3f,
        radiusSpan: Float = 11f,
    ): Bitmap? = runCatching {
        val width = (shot.width / scale).coerceAtLeast(8)
        val height = (shot.height / scale).coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(shot, width, height, true)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        val radius = (radiusBase + strength * radiusSpan).toInt()
        BoxBlur.blur(pixels, width, height, radius, passes = 3)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, width, 0, 0, width, height)
        if (small !== shot) small.recycle()
        out
    }.getOrNull()

    private const val SCALE = 6

    /** The light copy keeps more detail: a third of the size, not a sixth. */
    private const val LIGHT_SCALE = 3

    /** A snapshot this new still matches the screen. */
    private const val FRESH_MS = 1_500L
    private const val CAPTURE_TIMEOUT_MS = 550L
}

/**
 * Draws [FrostedBackdrop.image] full screen while [visible], fading in and out
 * like the iOS material. Nothing is drawn on phones with live blur.
 */
@Composable
fun FrostedLayer(visible: Boolean, modifier: Modifier = Modifier) {
    val image = FrostedBackdrop.image
    val alpha by animateFloatAsState(
        targetValue = if (visible && image != null) 1f else 0f,
        animationSpec = tween(if (visible) 260 else 220),
        label = "frosted",
    )
    if (image == null || alpha <= 0.001f) return
    Box(modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.10f)))
    }
}

/** Fast separable box blur; three passes look like a Gaussian. */
object BoxBlur {

    fun blur(pixels: IntArray, width: Int, height: Int, radius: Int, passes: Int = 3) {
        if (radius < 1 || width < 2 || height < 2) return
        val buffer = IntArray(pixels.size)
        repeat(passes) {
            horizontal(pixels, buffer, width, height, radius)
            vertical(buffer, pixels, width, height, radius)
        }
    }

    private fun horizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var a = 0; var red = 0; var green = 0; var blue = 0
            for (i in -r..r) {
                val p = src[row + i.coerceIn(0, w - 1)]
                a += p ushr 24; red += (p shr 16) and 0xFF; green += (p shr 8) and 0xFF; blue += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = ((a / div) shl 24) or ((red / div) shl 16) or ((green / div) shl 8) or (blue / div)
                val out = src[row + (x - r).coerceIn(0, w - 1)]
                val inn = src[row + (x + r + 1).coerceIn(0, w - 1)]
                a += (inn ushr 24) - (out ushr 24)
                red += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                green += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                blue += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }

    private fun vertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (x in 0 until w) {
            var a = 0; var red = 0; var green = 0; var blue = 0
            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                a += p ushr 24; red += (p shr 16) and 0xFF; green += (p shr 8) and 0xFF; blue += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = ((a / div) shl 24) or ((red / div) shl 16) or ((green / div) shl 8) or (blue / div)
                val out = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inn = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                a += (inn ushr 24) - (out ushr 24)
                red += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                green += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                blue += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }
}
