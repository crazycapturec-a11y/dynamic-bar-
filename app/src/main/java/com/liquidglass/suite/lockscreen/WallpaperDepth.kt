package com.liquidglass.suite.lockscreen

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Environment
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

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
 * Android 11+ has two routes that need no storage access:
 * 1. Picking a lock photo in Lock Gallery or Lock Screen -> Depth ([fromFile]),
 *    which works on all builds (including Google Play) from the uncropped photo.
 * 2. In direct builds with [DepthCaptureService] on, the lock screen takes one
 *    screenshot of the bare lock wallpaper ([fromCapture]).
 */
object WallpaperDepth {

    data class Layers(
        /** The wallpaper itself, or null when the system draws it behind the window. */
        val background: ImageBitmap?,
        /** The subject cut out of the photo, or null when there is nobody. */
        val foreground: ImageBitmap?,
        /** True when [foreground] matches the screen exactly (from a screenshot or screen-cropped file). */
        val screenAligned: Boolean = false,
    )

    enum class DepthState { Idle, ModelDownloading, Ready, NoSubject, Error }

    data class Diagnostics(
        val state: DepthState = DepthState.Idle,
        val hasSubject: Boolean = false,
        val detail: String = "",
    )

    private val _diagnostics = MutableStateFlow(Diagnostics())
    val diagnostics: StateFlow<Diagnostics> = _diagnostics.asStateFlow()

    private var cacheKey: String? = null
    private var cache: Layers? = null

    @Volatile
    private var modelRequested = false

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
        val foreground = if (depth) {
            runCatching { cutSubject(scaled) }
                .onFailure { handleSegmentError(context, it) }
                .getOrNull()
        } else {
            null
        }
        val layers = Layers(scaled.asImageBitmap(), foreground?.asImageBitmap())
        if (depth) {
            _diagnostics.value = if (foreground != null) {
                Diagnostics(DepthState.Ready, hasSubject = true, detail = "Subject cut out from wallpaper")
            } else {
                Diagnostics(DepthState.NoSubject, hasSubject = false, detail = "No clear subject detected in wallpaper")
            }
        }
        cache = layers
        cacheKey = key
        return layers
    }

    /* ---------------- Physical display size & crop helpers ---------------- */

    /** Physical display width and height in pixels (including system bars). */
    fun realDisplaySize(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = wm.maximumWindowMetrics.bounds
                if (bounds.width() > 0 && bounds.height() > 0) {
                    return bounds.width() to bounds.height()
                }
            } else {
                val metrics = DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay?.getRealMetrics(metrics)
                if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                    return metrics.widthPixels to metrics.heightPixels
                }
            }
        }
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels.coerceAtLeast(1) to metrics.heightPixels.coerceAtLeast(1)
    }

    /* ---------------- ML Kit model warm-up ---------------- */

    /**
     * Checks whether Play Services has downloaded the optional ML Kit Subject
     * Segmentation model; if not, requests download ahead of time so the first
     * lock screen capture does not fail silently.
     */
    fun ensureModelInstalled(context: Context) {
        if (modelRequested) return
        val app = context.applicationContext
        runCatching {
            val client = ModuleInstall.getClient(app)
            val segmenter = SubjectSegmentation.getClient(
                SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
            )
            client.areModulesAvailable(segmenter)
                .addOnSuccessListener { availability ->
                    if (availability.areModulesAvailable()) {
                        modelRequested = true
                        runCatching { segmenter.close() }
                        if (_diagnostics.value.state == DepthState.ModelDownloading) {
                            refreshDiagnostics(app)
                            bump()
                        }
                        return@addOnSuccessListener
                    }
                    modelRequested = true
                    _diagnostics.value = Diagnostics(
                        DepthState.ModelDownloading,
                        hasSubject = _diagnostics.value.hasSubject,
                        detail = "Downloading on-device depth model\u2026",
                    )
                    val request = ModuleInstallRequest.newBuilder()
                        .addApi(segmenter)
                        .setListener { update ->
                            when (update.installState) {
                                InstallState.STATE_COMPLETED -> {
                                    runCatching { segmenter.close() }
                                    refreshDiagnostics(app)
                                    bump()
                                }
                                InstallState.STATE_FAILED,
                                InstallState.STATE_CANCELED -> {
                                    modelRequested = false
                                    runCatching { segmenter.close() }
                                    _diagnostics.value = Diagnostics(
                                        DepthState.Error,
                                        hasSubject = false,
                                        detail = "Could not download the depth model. Check internet and try again.",
                                    )
                                }
                            }
                        }
                        .build()
                    client.installModules(request)
                        .addOnSuccessListener { response ->
                            if (response.areModulesAlreadyInstalled()) {
                                runCatching { segmenter.close() }
                                refreshDiagnostics(app)
                                bump()
                            }
                        }
                        .addOnFailureListener {
                            modelRequested = false
                            runCatching { segmenter.close() }
                        }
                }
                .addOnFailureListener {
                    runCatching { segmenter.close() }
                }
        }
    }

    private fun handleSegmentError(context: Context, error: Throwable) {
        val msg = error.message.orEmpty()
        if (msg.contains("download", ignoreCase = true) ||
            msg.contains("module", ignoreCase = true) ||
            msg.contains("unavailable", ignoreCase = true)
        ) {
            modelRequested = false
            ensureModelInstalled(context)
            _diagnostics.value = Diagnostics(
                DepthState.ModelDownloading,
                hasSubject = false,
                detail = "Downloading on-device depth model\u2026",
            )
        } else {
            _diagnostics.value = Diagnostics(
                DepthState.Error,
                hasSubject = false,
                detail = "Depth segmentation failed (${error.javaClass.simpleName}).",
            )
        }
    }

    /* ---------------- Screenshot & photo routes (Android 11+) ---------------- */

    private val _version = MutableStateFlow(0)

    /** Ticks when our gallery or depth picker changes the lock wallpaper, so the lock screen reloads its layers. */
    val version: StateFlow<Int> = _version

    fun bump() {
        _version.value += 1
    }

    /** Changes whenever the lock (or home) wallpaper or the physical screen size changes. */
    fun lockWallpaperKey(context: Context): String {
        val (w, h) = realDisplaySize(context)
        val ids = runCatching {
            val manager = WallpaperManager.getInstance(context)
            "${manager.getWallpaperId(WallpaperManager.FLAG_LOCK)}-${manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)}"
        }.getOrDefault("unknown")
        return "$ids-${w}x$h"
    }

    /** True when the lock screen uses the same picture as the home screen. */
    fun lockSharesHomeWallpaper(context: Context): Boolean = runCatching {
        WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_LOCK) < 0
    }.getOrDefault(false)

    /** Updates [diagnostics] from the persisted capture state on disk. */
    fun refreshDiagnostics(context: Context) {
        val prefs = capturePrefs(context)
        val key = lockWallpaperKey(context)
        val savedKey = prefs.getString(KEY_WALLPAPER, null)
        if (savedKey == key && prefs.getString(KEY_PLAIN, null) != null) {
            if (prefs.getBoolean(KEY_NO_SUBJECT, false)) {
                _diagnostics.value = Diagnostics(
                    DepthState.NoSubject,
                    hasSubject = false,
                    detail = "No person or foreground object found in this wallpaper",
                )
                return
            }
            if (subjectFile(context).exists()) {
                _diagnostics.value = Diagnostics(
                    DepthState.Ready,
                    hasSubject = true,
                    detail = "Subject cut-out ready",
                )
                return
            }
        }
        if (_diagnostics.value.state != DepthState.ModelDownloading) {
            _diagnostics.value = Diagnostics(DepthState.Idle, hasSubject = false, detail = "")
        }
    }

    /** The saved cut-out for the current wallpaper, or null if a new capture is needed. */
    fun cachedCapture(context: Context): Layers? {
        val prefs = capturePrefs(context)
        if (prefs.getString(KEY_WALLPAPER, null) != lockWallpaperKey(context)) return null
        // Saved before v1.42 without the plain picture Notification Centre needs: take it once more.
        if (prefs.getString(KEY_PLAIN, null) == null) return null
        if (prefs.getBoolean(KEY_NO_SUBJECT, false)) {
            _diagnostics.value = Diagnostics(
                DepthState.NoSubject,
                hasSubject = false,
                detail = "No person or foreground object found in this wallpaper",
            )
            return Layers(null, null, screenAligned = true)
        }
        val file = subjectFile(context)
        val bitmap = runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() ?: return null
        _diagnostics.value = Diagnostics(DepthState.Ready, hasSubject = true, detail = "Subject cut-out ready")
        return Layers(null, bitmap.asImageBitmap(), screenAligned = true)
    }

    /**
     * Cuts the person out of a screenshot of the bare wallpaper and saves it.
     * Blocking; call from a background dispatcher. Blank/dark frames or transient
     * model-download failures are not cached so the next wake retries cleanly.
     */
    fun fromCapture(
        context: Context,
        screenshot: Bitmap,
        noSubjectThreshold: Int = MAX_NO_SUBJECT_TRIES,
    ): Layers {
        val key = lockWallpaperKey(context)
        val scaled = downscale(screenshot, CAPTURE_EDGE)
        if (isMostlyDark(scaled)) {
            _diagnostics.value = Diagnostics(
                DepthState.Error,
                hasSubject = false,
                detail = "Screen was dark during capture; lock again to retry",
            )
            return Layers(null, null, screenAligned = true)
        }
        // The bare lock wallpaper itself, small: Notification Centre & Glass clock use it blurred.
        runCatching {
            val plain = lockPlainFile(context)
            plain.parentFile?.mkdirs()
            plain.outputStream().use { downscale(scaled, PLAIN_EDGE).compress(Bitmap.CompressFormat.JPEG, 85, it) }
            capturePrefs(context).edit().putString(KEY_PLAIN, key).apply()
        }
        val result = runCatching { cutSubject(scaled) }
        if (result.isFailure) {
            handleSegmentError(context, result.exceptionOrNull() ?: RuntimeException("Segmentation failed"))
            return Layers(null, null, screenAligned = true)
        }
        val subject = result.getOrNull()

        val file = subjectFile(context)
        if (subject != null) {
            val saved = runCatching {
                file.parentFile?.mkdirs()
                file.outputStream().use { subject.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.isSuccess
            if (saved) {
                capturePrefs(context).edit()
                    .putString(KEY_WALLPAPER, key)
                    .putBoolean(KEY_NO_SUBJECT, false)
                    .putInt(KEY_EMPTY_TRIES, 0)
                    .apply()
                _diagnostics.value = Diagnostics(
                    DepthState.Ready,
                    hasSubject = true,
                    detail = "Subject cut-out ready",
                )
            }
        } else {
            file.delete()
            val prefs = capturePrefs(context)
            val prevKey = prefs.getString(KEY_WALLPAPER, null)
            val tries = if (prevKey == key) prefs.getInt(KEY_EMPTY_TRIES, 0) + 1 else 1
            val lockout = DepthMath.shouldLockOutEmpty(tries, noSubjectThreshold)
            prefs.edit()
                .putString(KEY_WALLPAPER, key)
                .putBoolean(KEY_NO_SUBJECT, lockout)
                .putInt(KEY_EMPTY_TRIES, tries)
                .apply()
            _diagnostics.value = Diagnostics(
                DepthState.NoSubject,
                hasSubject = false,
                detail = "No person or clear subject found in this wallpaper",
            )
        }
        return Layers(null, subject?.asImageBitmap(), screenAligned = true)
    }

    /**
     * After Lock Gallery or the Depth photo picker sets [file] as the lock
     * wallpaper: build the depth cut-out straight from the uncropped photo
     * (cropped to physical display dimensions just like Android's lock screen),
     * so the clock goes behind the subject cleanly without a screenshot. Blocking.
     */
    fun fromFile(context: Context, file: File): Layers? = runCatching {
        val source = BitmapFactory.decodeFile(file.path) ?: return null
        val (screenW, screenH) = realDisplaySize(context)
        val crop = DepthMath.centerCrop(source.width, source.height, screenW, screenH)
        val cropped = Bitmap.createBitmap(
            source,
            crop.left,
            crop.top,
            crop.width.coerceIn(1, source.width - crop.left),
            crop.height.coerceIn(1, source.height - crop.top),
        )
        // Only one direct photo check is needed: no screenshot race can happen here.
        fromCapture(context, cropped, noSubjectThreshold = 1)
    }.getOrNull()

    /**
     * Segments [bitmap] for Lock Screen previews (Clock & Widgets preview or Preview Lock Screen)
     * without overwriting the system lock wallpaper capture cache. Cached on disk by [cacheTag].
     * Blocking.
     */
    @Synchronized
    fun previewLayers(context: Context, bitmap: Bitmap, cacheTag: String): Layers {
        val prefs = capturePrefs(context)
        val previewFile = previewSubjectFile(context)
        if (prefs.getString(KEY_PREVIEW_TAG, null) == cacheTag) {
            if (prefs.getBoolean(KEY_PREVIEW_EMPTY, false)) {
                return Layers(bitmap.asImageBitmap(), null, screenAligned = false)
            }
            val cached = runCatching { BitmapFactory.decodeFile(previewFile.path) }.getOrNull()
            if (cached != null) {
                return Layers(bitmap.asImageBitmap(), cached.asImageBitmap(), screenAligned = false)
            }
        }
        val scaled = downscale(bitmap, MAX_EDGE)
        val result = runCatching { cutSubject(scaled) }
        if (result.isFailure) {
            handleSegmentError(context, result.exceptionOrNull() ?: RuntimeException("Segmentation failed"))
            return Layers(bitmap.asImageBitmap(), null, screenAligned = false)
        }
        val subject = result.getOrNull()
        if (subject != null) {
            val saved = runCatching {
                previewFile.parentFile?.mkdirs()
                previewFile.outputStream().use { subject.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.isSuccess
            if (saved) {
                prefs.edit()
                    .putString(KEY_PREVIEW_TAG, cacheTag)
                    .putBoolean(KEY_PREVIEW_EMPTY, false)
                    .apply()
            }
        } else {
            previewFile.delete()
            prefs.edit()
                .putString(KEY_PREVIEW_TAG, cacheTag)
                .putBoolean(KEY_PREVIEW_EMPTY, true)
                .apply()
        }
        return Layers(bitmap.asImageBitmap(), subject?.asImageBitmap(), screenAligned = false)
    }

    /** Forgets the saved cut-out so the next lock screen takes a new capture. */
    fun clearCapture(context: Context) {
        capturePrefs(context).edit().clear().apply()
        subjectFile(context).delete()
        previewSubjectFile(context).delete()
        _diagnostics.value = Diagnostics(DepthState.Idle, hasSubject = false, detail = "")
    }

    private fun capturePrefs(context: Context) =
        context.getSharedPreferences("depth_capture", Context.MODE_PRIVATE)

    private fun subjectFile(context: Context) = File(File(context.filesDir, "depth"), "subject.png")

    private fun previewSubjectFile(context: Context) = File(File(context.filesDir, "depth"), "preview_subject.png")

    private fun lockPlainFile(context: Context) = File(File(context.filesDir, "depth"), "lock_plain.jpg")

    /**
     * The lock screen wallpaper as the helper last saw it (for Notification
     * Centre and Lock Clock Glass backdrop), or null when there is none for the current one. Blocking.
     */
    fun lockWallpaper(context: Context): Bitmap? {
        if (capturePrefs(context).getString(KEY_PLAIN, null) != lockWallpaperKey(context)) return null
        return runCatching { BitmapFactory.decodeFile(lockPlainFile(context).path) }.getOrNull()
    }

    private const val KEY_WALLPAPER = "wallpaper"
    private const val KEY_NO_SUBJECT = "no_subject"
    private const val KEY_EMPTY_TRIES = "empty_tries"
    private const val KEY_PLAIN = "plain_wallpaper"
    private const val KEY_PREVIEW_TAG = "preview_tag"
    private const val KEY_PREVIEW_EMPTY = "preview_empty"
    private const val MAX_NO_SUBJECT_TRIES = 2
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
            val safe = if (bitmap.config == Bitmap.Config.ARGB_8888) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
            }
            val result = Tasks.await(
                segmenter.process(InputImage.fromBitmap(safe, 0)),
                20,
                TimeUnit.SECONDS,
            )
            val foreground = result.foregroundBitmap ?: return null
            val cut = if (foreground.width != safe.width || foreground.height != safe.height) {
                Bitmap.createScaledBitmap(foreground, safe.width, safe.height, true)
            } else {
                foreground
            }
            return if (hasSubject(cut)) cut else null
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private fun hasSubject(bitmap: Bitmap): Boolean {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return false
        val step = 8
        val row = IntArray(width)
        var visible = 0
        var y = 0
        while (y < height) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1)
            visible += DepthMath.countVisibleAlpha(row, step)
            if (visible >= MIN_SUBJECT_SAMPLES) return true
            y += step
        }
        return false
    }

    private const val MIN_SUBJECT_SAMPLES = 12

    private fun isMostlyDark(bitmap: Bitmap): Boolean {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return true
        val stepY = (height / 24).coerceAtLeast(1)
        val stepX = (width / 24).coerceAtLeast(1)
        val row = IntArray(width)
        val sampled = ArrayList<Int>(24 * 24)
        var y = 0
        while (y < height) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1)
            var x = 0
            while (x < width) {
                sampled += row[x]
                x += stepX
            }
            y += stepY
        }
        return DepthMath.isMostlyDarkPixels(sampled.toIntArray())
    }

    /** Helper returning Android Rect for WallpaperManager crop hints. */
    fun centerCropAndroidRect(sourceWidth: Int, sourceHeight: Int, targetWidth: Int, targetHeight: Int): Rect {
        val crop = DepthMath.centerCrop(sourceWidth, sourceHeight, targetWidth, targetHeight)
        return Rect(crop.left, crop.top, crop.right, crop.bottom)
    }

    private const val MAX_EDGE = 900
}

/** Pure JVM math for depth cropping, subject detection, and capture retries. */
object DepthMath {

    data class CropBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    fun centerCrop(sourceWidth: Int, sourceHeight: Int, targetWidth: Int, targetHeight: Int): CropBox {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) {
            return CropBox(0, 0, sourceWidth.coerceAtLeast(1), sourceHeight.coerceAtLeast(1))
        }
        val scale = maxOf(targetWidth.toFloat() / sourceWidth, targetHeight.toFloat() / sourceHeight)
        val cropW = (targetWidth / scale).roundToInt().coerceIn(1, sourceWidth)
        val cropH = (targetHeight / scale).roundToInt().coerceIn(1, sourceHeight)
        val left = ((sourceWidth - cropW) / 2).coerceIn(0, sourceWidth - cropW)
        val top = ((sourceHeight - cropH) / 2).coerceIn(0, sourceHeight - cropH)
        return CropBox(left, top, left + cropW, top + cropH)
    }

    fun countVisibleAlpha(pixels: IntArray, step: Int = 1): Int {
        val stride = step.coerceAtLeast(1)
        var count = 0
        var i = 0
        while (i < pixels.size) {
            if ((pixels[i] ushr 24) > 24) count++
            i += stride
        }
        return count
    }

    fun hasSubjectAlpha(pixels: IntArray, step: Int = 1, minPixels: Int = 4): Boolean =
        countVisibleAlpha(pixels, step) >= minPixels

    fun isMostlyDarkPixels(pixels: IntArray): Boolean {
        if (pixels.isEmpty()) return true
        var dark = 0
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            if (maxOf(r, g, b) < 16) dark++
        }
        return dark * 100 >= pixels.size * 96
    }

    fun shouldLockOutEmpty(tries: Int, maxTries: Int = 2): Boolean = tries >= maxTries
}
