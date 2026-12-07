package com.liquidglass.suite.ui

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.liquidglass.suite.prefs.BooleanPref
import com.liquidglass.suite.prefs.FloatPref
import com.liquidglass.suite.prefs.asPref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** The look of every glass surface, as plain numbers (0–1 unless noted). */
data class GlassStyle(
    val blur: Float = 0.56f,
    val liquid: Boolean = true,
    val refraction: Float = 0.5f,
    /** Width of the bending rim in dp. */
    val edge: Float = 16f,
    val highlight: Float = 0.5f,
    val rainbow: Float = 0.3f,
    val clarity: Float = 0.5f,
    /** How frosted this part of the screen is, 0 (clear) – 2 (heavy); 1 = Blur strength. */
    val frost: Float = 1f,
)

/** Parts of the screen whose blur can be set on their own. */
enum class BlurArea(val key: String, val label: String) {
    LockCards("blur_lock_cards", "Lock screen notifications"),
    LockWidgets("blur_lock_widgets", "Lock screen widgets & player"),
    Dock("blur_dock", "Dock"),
    Folders("blur_folders", "Folders"),
    Widgets("blur_widgets", "Home screen widgets"),
}

/** Blur & Liquid Glass settings, and the picture the glass is made from. */
object GlassPrefs {

    private const val FILE = "glass_prefs"

    private var prefs: SharedPreferences? = null

    private val blurPref = FloatPref("blur", 0.56f)
    private val liquidPref = BooleanPref("liquid", true)
    private val refractionPref = FloatPref("refraction", 0.5f)
    private val edgePref = FloatPref("edge", 16f)
    private val highlightPref = FloatPref("highlight", 0.5f)
    private val rainbowPref = FloatPref("rainbow", 0.3f)
    private val clarityPref = FloatPref("clarity", 0.5f)
    private val lockGlassPref = BooleanPref("lock_glass", true)
    private val appearancePref = FloatPref("appearance", LiquidGlassLook.DEFAULT)
    private val areaPrefs = BlurArea.values().associateWith { FloatPref(it.key, 0.5f) }
    private val iosFontPref = BooleanPref("ios_font", true)

    private val all = listOf(
        blurPref, liquidPref.asPref(), refractionPref, edgePref, highlightPref, rainbowPref, clarityPref,
        lockGlassPref.asPref(), appearancePref, iosFontPref.asPref(),
    ) + areaPrefs.values

    val blur: StateFlow<Float> = blurPref.state
    val liquid: StateFlow<Boolean> = liquidPref.state
    val refraction: StateFlow<Float> = refractionPref.state
    val edge: StateFlow<Float> = edgePref.state
    val highlight: StateFlow<Float> = highlightPref.state
    val rainbow: StateFlow<Float> = rainbowPref.state
    val clarity: StateFlow<Float> = clarityPref.state

    /** iOS 27 Liquid Glass slider: 0 = Ultra-Clear … 1 = Fully Tinted. */
    val appearance: StateFlow<Float> = appearancePref.state

    /**
     * Moves every glass surface at once, like iOS 27's Liquid Glass slider:
     * the island, Notification Centre, lock screen cards, Control Centre,
     * dock, folders and widgets. The fine sliders can still be moved after.
     */
    fun setAppearance(value: Float) {
        val v = value.coerceIn(0f, 1f)
        appearancePref.set(prefs, v)
        val mix = LiquidGlassLook.mix(v)
        setBlur(mix.blur)
        setClarity(mix.clarity)
        setHighlight(mix.highlight)
        setRefraction(mix.refraction)
        com.liquidglass.suite.notify.NotifyPrefs.setCentreGlass(mix.cardTint)
        com.liquidglass.suite.dynamicbar.IslandPrefs.setGlassTint(mix.islandTint)
    }

    /** Glass (rather than flat dark) cards and widgets on the lock screen. */
    val lockGlass: StateFlow<Boolean> = lockGlassPref.state

    /** Inter (the iPhone-like face) on or off; see [appTypography]. */
    val iosFont: StateFlow<Boolean> = iosFontPref.state

    /** Bumped whenever the glass picture changes, so screens reload it. */
    private val _wallpaperVersion = MutableStateFlow(0L)
    val wallpaperVersion: StateFlow<Long> = _wallpaperVersion.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        all.forEach { it.load(store) }
        _wallpaperVersion.value = wallpaperFile(context).takeIf { it.exists() }?.lastModified() ?: 0L
    }

    fun setBlur(value: Float) = blurPref.set(prefs, value.coerceIn(0f, 1f))
    fun setLiquid(value: Boolean) = liquidPref.set(prefs, value)
    fun setRefraction(value: Float) = refractionPref.set(prefs, value.coerceIn(0f, 1f))
    fun setEdge(value: Float) = edgePref.set(prefs, value.coerceIn(4f, 32f))
    fun setHighlight(value: Float) = highlightPref.set(prefs, value.coerceIn(0f, 1f))
    fun setRainbow(value: Float) = rainbowPref.set(prefs, value.coerceIn(0f, 1f))
    fun setClarity(value: Float) = clarityPref.set(prefs, value.coerceIn(0f, 1f))
    fun setLockGlass(value: Boolean) = lockGlassPref.set(prefs, value)

    fun setIosFont(value: Boolean) = iosFontPref.set(prefs, value)

    /** 0–1 slider for one part of the screen; 0.5 follows Blur strength. */
    fun areaBlur(area: BlurArea): StateFlow<Float> = areaPrefs.getValue(area).state
    fun setAreaBlur(area: BlurArea, value: Float) = areaPrefs.getValue(area).set(prefs, value.coerceIn(0f, 1f))
    fun resetAreas() = BlurArea.values().forEach { setAreaBlur(it, 0.5f) }

    fun resetLook() {
        val d = GlassStyle()
        setRefraction(d.refraction)
        setEdge(d.edge)
        setHighlight(d.highlight)
        setRainbow(d.rainbow)
        setClarity(d.clarity)
    }

    fun style(): GlassStyle = GlassStyle(
        blur = blur.value,
        liquid = liquid.value,
        refraction = refraction.value,
        edge = edge.value,
        highlight = highlight.value,
        rainbow = rainbow.value,
        clarity = clarity.value,
    )

    /* ---------------- The picture the glass is made from ---------------- */

    private const val MAX_EDGE = 1600

    fun wallpaperFile(context: Context): File = File(File(context.filesDir, "glass"), "wallpaper.jpg")

    fun hasWallpaper(context: Context): Boolean = wallpaperFile(context).exists()

    /** Copies (and shrinks) a picked image into app storage. Blocking. */
    fun importWallpaper(context: Context, uri: Uri): Boolean {
        val bitmap = runCatching { decode(context, uri) }.getOrNull() ?: return false
        val file = wallpaperFile(context)
        val ok = runCatching {
            file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }.isSuccess
        if (ok) _wallpaperVersion.value = file.lastModified().coerceAtLeast(_wallpaperVersion.value + 1)
        return ok
    }

    fun clearWallpaper(context: Context) {
        wallpaperFile(context).delete()
        _wallpaperVersion.value = 0L
    }

    /** The saved picture, or null. Blocking. */
    fun loadWallpaper(context: Context): Bitmap? {
        val file = wallpaperFile(context)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull()
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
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
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } ?: return null
        val longest = maxOf(raw.width, raw.height)
        if (longest <= MAX_EDGE) return raw
        val ratio = MAX_EDGE.toFloat() / longest
        return Bitmap.createScaledBitmap(
            raw,
            (raw.width * ratio).toInt().coerceAtLeast(1),
            (raw.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }
}

/**
 * iOS 27 Liquid Glass slider, as plain numbers. Ultra-Clear: almost only the
 * glass rim, strong bending and bright highlights. Fully Tinted: frosted,
 * high-contrast panes that read well over busy wallpapers.
 */
object LiquidGlassLook {

    const val DEFAULT = 0.45f

    data class Mix(
        val blur: Float,
        val clarity: Float,
        val highlight: Float,
        val refraction: Float,
        /** Notification card fill, 0–1. */
        val cardTint: Float,
        /** Open island glass, 0–100. */
        val islandTint: Int,
    )

    fun mix(value: Float): Mix {
        val v = value.coerceIn(0f, 1f)
        return Mix(
            blur = 0.22f + 0.70f * v,
            clarity = 1f - 0.85f * v,
            highlight = 0.70f - 0.30f * v,
            refraction = 0.75f - 0.40f * v,
            cardTint = 0.04f + 0.92f * v,
            islandTint = (v * 100f).toInt().coerceIn(0, 100),
        )
    }

    fun label(value: Float): String = when {
        value < 0.15f -> "Ultra-Clear"
        value < 0.40f -> "Clear"
        value < 0.62f -> "Balanced"
        value < 0.86f -> "Tinted"
        else -> "Fully Tinted"
    }
}
