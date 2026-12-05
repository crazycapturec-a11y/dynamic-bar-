package com.liquidglass.suite.lockscreen

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.util.concurrent.TimeUnit

/**
 * Splits the user's wallpaper into two layers: the photo, and the person (or
 * object) ML Kit finds in it. Drawing the clock between the two is what makes
 * the clock slip behind the subject on the lock screen, like the iOS depth
 * effect. The model runs on-device; nothing is uploaded.
 *
 * Reading the wallpaper's pixels needs storage access: READ_EXTERNAL_STORAGE on
 * Android 8.1–12, and all-files access on 13+ (which this app does not ask for).
 * When it cannot be read, [load] returns null and the lock screen falls back
 * to the system wallpaper drawn behind its window, without the depth effect.
 */
object WallpaperDepth {

    data class Layers(
        val background: ImageBitmap,
        /** The subject cut out of the photo, or null when there is nobody. */
        val foreground: ImageBitmap?,
    )

    private var cacheKey: String? = null
    private var cache: Layers? = null

    /** True when this app is allowed to read the wallpaper bitmap. */
    fun canRead(context: Context): Boolean = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1 -> true
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2 ->
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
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

    private fun cacheKey(context: Context, depth: Boolean): String = runCatching {
        val manager = WallpaperManager.getInstance(context)
        "${manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)}-$depth"
    }.getOrDefault("$depth")

    // Only called after canRead() confirmed the storage permission it needs.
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
