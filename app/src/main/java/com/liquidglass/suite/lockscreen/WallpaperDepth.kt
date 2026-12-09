package com.liquidglass.suite.lockscreen

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Splits the user's wallpaper into two layers: the photo, and the person (or
 * object) ML Kit finds in it. Drawing the clock between the two is what makes
 * the clock slip behind the subject on the lock screen, like the iOS depth
 * effect. The model runs on-device; nothing is uploaded.
 *
 * Reading the wallpaper's pixels needs storage access: READ_EXTERNAL_STORAGE on
 * Android 8.1–12, and all-files access on 13+ (which this app does not ask for).
 * When it cannot be read, [load] returns null.
 *
 * Android 11+ has a second route that needs no storage access: with the
 * [DepthCaptureService] accessibility service on, the lock screen takes one
 * screenshot of the bare lock wallpaper ([fromCapture]). Only the cut-out
 * person is kept, on disk, keyed to the wallpaper ID, so it is reused until
 * the wallpaper changes. Captured layers are screen-aligned: the system keeps
 * drawing the real wallpaper and only the person is painted over the clock.
 */
object WallpaperDepth {

    data class Layers(
        /** The wallpaper itself, or null when the system draws it behind the window. */
        val background: ImageBitmap?,
        /** The subject cut out of the photo, or null when there is nobody. */
        val foreground: ImageBitmap?,
        /** True when [foreground] matches the screen exactly (from a screenshot). */
        val screenAligned: Boolean = false,
    )

    private var cacheKey: String? = null
    private var cache: Layers? = null

    /** True when this app is allowed to read the wallpaper bitmap. */
    fun canRead(context: Context): Boolean = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1 -> true
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2 ->
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        com.liquidglass.suite.BuildConfig.PLAY_STORE -> false
        else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
    }

    /** True when a runtime prompt can grant [canRead] (Android 8.1–12 only). */
    fun canRequest(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 &&
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2

    /** Blocking; call from a background dispatcher. */
    @Synchronized
    fun load(context: Context, depth: Boolean): Layers? {
        if (!canRead(context)) return null
        val key = cacheKey(context, depth)
        cache?.let { if (cacheKey == key) return it }

        val source = wallpaper(context) ?: return null
        val scaled = downscale(source, MAX_EDGE)
        val foreground = if (depth) runCatching { cutSubject(scaled) }.getOrNull() else null
        val layers = Layers(scaled.asImageBitmap(), foreground?.asImageBitmap())
        cache = layers
        cacheKey = key
        return layers
    }

    /* ---------------- Screenshot route (accessibility, Android 11+) ---------------- */

    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Ticks when our gallery changes the lock wallpaper, so the lock screen reloads its layers. */
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    fun bump() {
        _version.value += 1
    }

    /** Changes whenever the lock (or home) wallpaper or the screen size changes. */
    fun lockWallpaperKey(context: Context): String {
        val metrics = context.resources.displayMetrics
        val ids = runCatching {
            val manager = WallpaperManager.getInstance(context)
            "${manager.getWallpaperId(WallpaperManager.FLAG_LOCK)}-${manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)}"
        }.getOrDefault("unknown")
        return "$ids-${metrics.widthPixels}x${metrics.heightPixels}"
    }

    /** True when the lock screen uses the same picture as the home screen. */
    fun lockSharesHomeWallpaper(context: Context): Boolean = runCatching {
        WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_LOCK) < 0
    }.getOrDefault(false)

    /** The saved cut-out for the current wallpaper, or null if a new screenshot is needed. */
    fun cachedCapture(context: Context): Layers? {
        val prefs = capturePrefs(context)
        if (prefs.getString(KEY_WALLPAPER, null) != lockWallpaperKey(context)) return null
        // Saved before v1.42 without the plain picture Notification Centre needs: take it once more.
        if (prefs.getString(KEY_PLAIN, null) == null) return null
        if (prefs.getBoolean(KEY_NO_SUBJECT, false)) return Layers(null, null, screenAligned = true)
        val file = subjectFile(context)
        val bitmap = runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() ?: return null
        return Layers(null, bitmap.asImageBitmap(), screenAligned = true)
    }

    /**
     * Cuts the person out of a screenshot of the bare wallpaper and saves it.
     * Blocking; call from a background dispatcher. If segmentation fails (for
     * example the ML Kit model is still downloading) nothing is saved, so the
     * next lock screen tries again.
     */
    fun fromCapture(context: Context, screenshot: Bitmap): Layers {
        val key = lockWallpaperKey(context)
        val scaled = downscale(screenshot, CAPTURE_EDGE)
        // The bare lock wallpaper itself, small: Notification Centre shows it blurred, like iOS.
        runCatching {
            val plain = lockPlainFile(context)
            plain.parentFile?.mkdirs()
            plain.outputStream().use { downscale(scaled, PLAIN_EDGE).compress(Bitmap.CompressFormat.JPEG, 85, it) }
            capturePrefs(context).edit().putString(KEY_PLAIN, key).apply()
        }
        val result = runCatching { cutSubject(scaled) }
        if (result.isFailure) return Layers(null, null, screenAligned = true)
        val subject = result.getOrNull()

        val file = subjectFile(context)
        val saved = if (subject != null) {
            runCatching {
                file.parentFile?.mkdirs()
                file.outputStream().use { subject.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.isSuccess
        } else {
            file.delete()
            true
        }
        if (saved) {
            capturePrefs(context).edit()
                .putString(KEY_WALLPAPER, key)
                .putBoolean(KEY_NO_SUBJECT, subject == null)
                .apply()
        }
        return Layers(null, subject?.asImageBitmap(), screenAligned = true)
    }

    /**
     * After our lock screen gallery sets [file] as the wallpaper: build the
     * depth cut-out straight from the picture (cropped the way Android fills the
     * screen), so the clock goes behind the subject without a new screenshot.
     * Blocking.
     */
    fun fromFile(context: Context, file: File): Layers? = runCatching {
        val source = BitmapFactory.decodeFile(file.path) ?: return null
        val metrics = context.resources.displayMetrics
        val screenW = metrics.widthPixels.toFloat()
        val screenH = metrics.heightPixels.toFloat()
        val scale = maxOf(screenW / source.width, screenH / source.height)
        val cropW = (screenW / scale).toInt().coerceIn(1, source.width)
        val cropH = (screenH / scale).toInt().coerceIn(1, source.height)
        val cropped = Bitmap.createBitmap(
            source,
            (source.width - cropW) / 2,
            (source.height - cropH) / 2,
            cropW,
            cropH,
        )
        fromCapture(context, cropped)
    }.getOrNull()

    /** Forgets the saved cut-out so the next lock screen takes a new screenshot. */
    fun clearCapture(context: Context) {
        capturePrefs(context).edit().clear().apply()
        subjectFile(context).delete()
    }

    private fun capturePrefs(context: Context) =
        context.getSharedPreferences("depth_capture", Context.MODE_PRIVATE)

    private fun subjectFile(context: Context) = File(File(context.filesDir, "depth"), "subject.png")

    private fun lockPlainFile(context: Context) = File(File(context.filesDir, "depth"), "lock_plain.jpg")

    /**
     * The lock screen wallpaper as the helper last saw it (for Notification
     * Centre's background), or null when there is none for the current one. Blocking.
     */
    fun lockWallpaper(context: Context): Bitmap? {
        if (capturePrefs(context).getString(KEY_PLAIN, null) != lockWallpaperKey(context)) return null
        return runCatching { BitmapFactory.decodeFile(lockPlainFile(context).path) }.getOrNull()
    }

    private const val KEY_WALLPAPER = "wallpaper"
    private const val KEY_NO_SUBJECT = "no_subject"
    private const val KEY_PLAIN = "plain_wallpaper"
    private const val PLAIN_EDGE = 720
    private const val CAPTURE_EDGE = 1600

    /* ---------------- Direct route (storage permission) ---------------- */

    private fun cacheKey(context: Context, depth: Boolean): String = runCatching {
        val manager = WallpaperManager.getInstance(context)
        "${manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)}-$depth"
    }.getOrDefault("$depth")

    // Only called after canRead() confirmed the storage permission it needs.
    /** The home (system) wallpaper when Android lets us read it, shrunk; else null. Blocking. */
    fun homeWallpaper(context: Context): Bitmap? {
        if (!canRead(context)) return null
        return wallpaper(context)?.let { downscale(it, CAPTURE_EDGE) }
    }

    @SuppressLint("MissingPermission")
    private fun wallpaper(context: Context): Bitmap? = runCatching {
        val manager = WallpaperManager.getInstance(context)
        val drawable = manager.drawable ?: return@runCatching null
        (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap()
    }.getOrNull()

    private fun downscale(source: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= maxEdge) return source
        val ratio = maxEdge.toFloat() / longest
        val width = (source.width * ratio).toInt().coerceAtLeast(1)
        val height = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    /** Returns the subject with everything else transparent, or null if none. */
    private fun cutSubject(bitmap: Bitmap): Bitmap? {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            val result = Tasks.await(
                segmenter.process(InputImage.fromBitmap(bitmap, 0)),
                20,
                TimeUnit.SECONDS,
            )
            val foreground = result.foregroundBitmap ?: return null
            val cut = if (foreground.width != bitmap.width || foreground.height != bitmap.height) {
                Bitmap.createScaledBitmap(foreground, bitmap.width, bitmap.height, true)
            } else {
                foreground
            }
            return if (hasSubject(cut)) cut else null
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private fun hasSubject(bitmap: Bitmap): Boolean {
        val step = 8
        val row = IntArray(bitmap.width)
        var y = 0
        while (y < bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            var x = 0
            while (x < row.size) {
                if (row[x] ushr 24 > 24) return true
                x += step
            }
            y += step
        }
        return false
    }

    private const val MAX_EDGE = 900
}
