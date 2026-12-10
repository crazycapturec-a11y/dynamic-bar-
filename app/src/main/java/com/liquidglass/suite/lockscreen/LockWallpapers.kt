package com.liquidglass.suite.lockscreen

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * The user's saved lock screens, like the iOS lock screen gallery: photos kept
 * in app storage, one of which is the phone's real lock wallpaper. Switching
 * sets it with WallpaperManager (the normal SET_WALLPAPER permission), so the
 * system lock screen, the depth effect and Liquid Glass all follow it.
 */
object LockWallpapers {

    private const val DIR = "lock_walls"
    private const val PREFS = "lock_walls"
    private const val KEY_CURRENT = "current"
    private const val MAX_EDGE = 2400

    private val _files = MutableStateFlow<List<File>>(emptyList())
    val files: StateFlow<List<File>> = _files.asStateFlow()

    private val _current = MutableStateFlow<String?>(null)
    /** File name of the lock screen in use, when it is one of ours. */
    val current: StateFlow<String?> = _current.asStateFlow()

    fun load(context: Context) {
        _files.value = dir(context).listFiles { f -> f.isFile && f.name.endsWith(".jpg") }
            ?.sortedBy { it.name }
            .orEmpty()
        _current.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CURRENT, null)
    }

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    /** The file of the current gallery wallpaper if it still exists on disk. */
    fun currentFile(context: Context): File? {
        val name = _current.value
            ?: context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CURRENT, null)
            ?: return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    /** Copies a picked photo in. Blocking. Returns the new file, or null. */
    fun add(context: Context, uri: Uri): File? {
        val bitmap = runCatching { decode(context, uri) }.getOrNull() ?: return null
        val file = File(dir(context), "wall_${System.currentTimeMillis()}.jpg")
        val ok = runCatching {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        }.isSuccess
        load(context)
        return file.takeIf { ok }
    }

    /** Copies an existing local photo (e.g., Wallpaper for glass) into the gallery. Blocking. */
    fun addFile(context: Context, sourceFile: File): File? {
        if (!sourceFile.isFile) return null
        val file = File(dir(context), "wall_${System.currentTimeMillis()}.jpg")
        val ok = runCatching { sourceFile.copyTo(file, overwrite = true) }.isSuccess
        load(context)
        return file.takeIf { ok }
    }

    fun remove(context: Context, file: File) {
        file.delete()
        if (_current.value == file.name) setCurrent(context, null)
        load(context)
    }

    /**
     * Makes [file] the phone's lock wallpaper (and the home wallpaper too when
     * [alsoHome]). Blocking. False if Android refused.
     */
    fun apply(context: Context, file: File, alsoHome: Boolean): Boolean {
        val bitmap = runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() ?: return false
        val manager = WallpaperManager.getInstance(context)
        val (screenW, screenH) = WallpaperDepth.realDisplaySize(context)
        val lockCrop = WallpaperDepth.centerCropAndroidRect(bitmap.width, bitmap.height, screenW, screenH)
        val ok = runCatching {
            if (alsoHome) {
                manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
            }
            manager.setBitmap(bitmap, lockCrop, true, WallpaperManager.FLAG_LOCK)
            true
        }.getOrElse {
            val which = if (alsoHome) {
                WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM
            } else {
                WallpaperManager.FLAG_LOCK
            }
            runCatching { manager.setBitmap(bitmap, null, true, which) }.isSuccess
        }
        if (ok) setCurrent(context, file.name)
        return ok
    }

    private fun setCurrent(context: Context, name: String?) {
        _current.value = name
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CURRENT, name).apply()
    }

    /** A small copy for the gallery cards. Blocking. */
    fun thumbnail(file: File, targetHeight: Int = 900): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outHeight / (sample * 2) >= targetHeight) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    private fun decode(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_EDGE) {
                    val ratio = MAX_EDGE.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * ratio).toInt().coerceAtLeast(1),
                        (info.size.height * ratio).toInt().coerceAtLeast(1),
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
}
