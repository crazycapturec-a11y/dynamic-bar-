package com.liquidglass.suite.lockscreen

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import com.liquidglass.suite.R
import com.liquidglass.suite.prefs.BooleanPref
import com.liquidglass.suite.prefs.FloatPref
import com.liquidglass.suite.prefs.IntPref
import com.liquidglass.suite.prefs.StringPref
import com.liquidglass.suite.prefs.asPref
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** Clock typefaces, each with digit-only files from thin to heavy. */
enum class ClockFont(val label: String, val weights: List<Int>) {
    Classic(
        "Classic",
        listOf(R.font.clock_inter_100, R.font.clock_inter_300, R.font.clock_inter_500, R.font.clock_inter_700, R.font.clock_inter_900),
    ),
    Rounded(
        "Rounded",
        listOf(R.font.clock_nunito_200, R.font.clock_nunito_400, R.font.clock_nunito_600, R.font.clock_nunito_800, R.font.clock_nunito_900),
    ),
    Serif(
        "Serif",
        listOf(R.font.clock_serif_100, R.font.clock_serif_300, R.font.clock_serif_500, R.font.clock_serif_700, R.font.clock_serif_900),
    ),
    Condensed(
        "Condensed",
        listOf(
            R.font.clock_oswald_200, R.font.clock_oswald_300, R.font.clock_oswald_400,
            R.font.clock_oswald_500, R.font.clock_oswald_600, R.font.clock_oswald_700,
        ),
    ),
    ;

    /** The font file for a 0–1 weight setting. */
    fun fontFor(weight: Float): Int = weights[LockLayout.weightIndex(weight, weights.size)]
}

enum class ClockShape(val label: String) { Even("Even"), Spider("Spider-Man") }

enum class ClockMaterial(val label: String) { Solid("Solid"), Glass("Glass"), Clear("Clear") }

/** Lock screen widgets. Round ones take one of the four slots, wide ones two. */
enum class LockWidget(val title: String, val subtitle: String, val wide: Boolean = false) {
    Battery("Battery", "Charge ring"),
    Weather("Weather", "Current temperature"),
    Date("Date", "Weekday and day"),
    Alarm("Alarm", "Next alarm"),
    Devices("Devices", "Charge of Bluetooth headphones or watch"),
    Sun("Sunrise and Sunset", "Time of the next sunrise or sunset"),
    WorldClock("World Clock", "Analog clock of another city"),
    UpNext("Up Next", "Wide: next calendar event", wide = true),
    Forecast("Forecast", "Wide: city, temperature, high and low", wide = true),
    Batteries("Batteries", "Wide: phone and Bluetooth devices", wide = true),
    ;

    val slots: Int get() = if (wide) 2 else 1
    val needsWeather: Boolean get() = this == Weather || this == Forecast
    val needsLocation: Boolean get() = needsWeather || this == Sun
}

/** Everything that decides how the clock is drawn. */
data class ClockLook(
    val font: ClockFont = ClockFont.Condensed,
    val weight: Float = 0.6f,
    val shape: ClockShape = ClockShape.Even,
    val drops: List<Float> = listOf(1f, 1f, 1f, 1f),
    val material: ClockMaterial = ClockMaterial.Glass,
    val color: Color = Color.White,
)

/**
 * Clock & Widgets settings for the lock screen. Widget positions are offsets
 * in dp from each widget's place in the row, stored as JSON.
 */
object LockStyle {

    private const val FILE = "lock_style"

    private var prefs: SharedPreferences? = null

    private val customClockPref = BooleanPref("custom_clock", true)
    private val fontPref = StringPref("font", ClockFont.Condensed.name)
    private val weightPref = FloatPref("weight", 0.6f)
    private val sizePref = FloatPref("size", 0.6f)
    private val shapePref = StringPref("shape", ClockShape.Even.name)
    private val dropPrefs = List(4) { FloatPref("drop_$it", 1f) }
    private val materialPref = StringPref("material", ClockMaterial.Glass.name)
    private val colorPref = IntPref("color", 0)
    /** Custom colour from the hue slider of the Customise sheet; below 0 = use a preset dot. */
    private val huePref = FloatPref("hue", -1f)
    private val weatherInDatePref = BooleanPref("weather_in_date", false)
    private val widgetsPref = StringPref("widgets", LockWidget.Battery.name)
    private val offsetsPref = StringPref("offsets", "{}")
    private val worldZonePref = StringPref("world_zone", "Europe/London")
    private val fahrenheitPref = BooleanPref("fahrenheit", false)

    private val all = listOf(
        customClockPref.asPref(), fontPref, weightPref, sizePref, shapePref, materialPref, colorPref, huePref,
        weatherInDatePref.asPref(), widgetsPref, offsetsPref, worldZonePref, fahrenheitPref.asPref(),
    ) + dropPrefs

    val customClock: StateFlow<Boolean> = customClockPref.state
    val fontName: StateFlow<String> = fontPref.state
    val weight: StateFlow<Float> = weightPref.state
    val size: StateFlow<Float> = sizePref.state
    val shapeName: StateFlow<String> = shapePref.state
    val drops: List<StateFlow<Float>> = dropPrefs.map { it.state }
    val materialName: StateFlow<String> = materialPref.state
    val colorIndex: StateFlow<Int> = colorPref.state
    val hue: StateFlow<Float> = huePref.state
    val weatherInDate: StateFlow<Boolean> = weatherInDatePref.state
    val widgetsRaw: StateFlow<String> = widgetsPref.state
    val offsetsRaw: StateFlow<String> = offsetsPref.state
    val worldZone: StateFlow<String> = worldZonePref.state
    val fahrenheit: StateFlow<Boolean> = fahrenheitPref.state

    /** White, blue, sky, mint, yellow, peach, pink, lavender. */
    val Colors = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFBFD7FF),
        Color(0xFF8FD3FF),
        Color(0xFFB4F0C8),
        Color(0xFFFFE08A),
        Color(0xFFFFB98A),
        Color(0xFFFFC2D6),
        Color(0xFFD4C2FF),
    )

    /** Spider-Man preset: digits hanging at different lengths. */
    val SpiderPreset = listOf(0.86f, 1f, 0.62f, 0.78f)

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        all.forEach { it.load(store) }
    }

    fun font(): ClockFont = enumOr(fontName.value, ClockFont.Condensed)
    fun shape(): ClockShape = enumOr(shapeName.value, ClockShape.Even)
    fun material(): ClockMaterial = enumOr(materialName.value, ClockMaterial.Glass)

    fun setCustomClock(value: Boolean) = customClockPref.set(prefs, value)
    fun setFont(value: ClockFont) = fontPref.set(prefs, value.name)
    fun setWeight(value: Float) = weightPref.set(prefs, value.coerceIn(0f, 1f))
    fun setSize(value: Float) = sizePref.set(prefs, value.coerceIn(0f, 1f))
    fun setMaterial(value: ClockMaterial) = materialPref.set(prefs, value.name)
    fun setColor(index: Int) {
        colorPref.set(prefs, index.coerceIn(0, Colors.lastIndex))
        huePref.set(prefs, -1f)
    }

    fun setHue(value: Float) = huePref.set(prefs, value.coerceIn(0f, 360f))
    fun setWeatherInDate(value: Boolean) = weatherInDatePref.set(prefs, value)
    fun setWorldZone(value: String) = worldZonePref.set(prefs, value)
    fun setFahrenheit(value: Boolean) = fahrenheitPref.set(prefs, value)

    fun setShape(value: ClockShape) {
        shapePref.set(prefs, value.name)
        // The first switch to Spider-Man starts from the preset, not from four equal digits.
        if (value == ClockShape.Spider && dropPrefs.all { it.value >= 0.999f }) applySpiderPreset()
    }

    fun setDrop(index: Int, value: Float) {
        dropPrefs.getOrNull(index)?.set(prefs, LockLayout.clampDrop(value))
    }

    fun applySpiderPreset() = SpiderPreset.forEachIndexed { i, v -> setDrop(i, v) }

    /* ---------------- Widgets ---------------- */

    fun widgets(): List<LockWidget> = LockLayout.decodeWidgets(widgetsRaw.value)

    /** Turns a widget on (if it fits in the free slots) or off. Returns false when it did not fit. */
    fun setWidget(widget: LockWidget, on: Boolean): Boolean {
        val current = widgets()
        val next = if (on) {
            if (!LockLayout.canAdd(current, widget)) return false
            current + widget
        } else {
            current - widget
        }
        widgetsPref.set(prefs, LockLayout.encodeWidgets(next))
        return true
    }

    fun offsets(): Map<LockWidget, Pair<Int, Int>> = LockLayout.decodeOffsets(offsetsRaw.value)

    fun moveWidget(widget: LockWidget, dx: Int, dy: Int) {
        val map = offsets().toMutableMap()
        val (x, y) = map[widget] ?: (0 to 0)
        map[widget] = LockLayout.clampOffset(x + dx, y + dy)
        saveOffsets(map)
    }

    fun resetWidget(widget: LockWidget) = saveOffsets(offsets() - widget)

    fun resetAllWidgets() = saveOffsets(emptyMap())

    private fun saveOffsets(map: Map<LockWidget, Pair<Int, Int>>) {
        val json = JSONObject()
        map.forEach { (widget, offset) ->
            if (offset.first != 0 || offset.second != 0) json.put(widget.name, "${offset.first},${offset.second}")
        }
        offsetsPref.set(prefs, json.toString())
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
}

/** Slot, offset and weight maths. Pure, unit tested. */
object LockLayout {

    const val SLOTS = 4
    const val MIN_DROP = 0.4f
    const val MAX_OFFSET = 240

    fun slotsUsed(widgets: List<LockWidget>): Int = widgets.sumOf { it.slots }

    fun freeSlots(widgets: List<LockWidget>): Int = (SLOTS - slotsUsed(widgets)).coerceAtLeast(0)

    fun canAdd(widgets: List<LockWidget>, widget: LockWidget): Boolean =
        widget !in widgets && slotsUsed(widgets) + widget.slots <= SLOTS

    fun weightIndex(weight: Float, count: Int): Int {
        if (count <= 1) return 0
        return Math.round(weight.coerceIn(0f, 1f) * (count - 1)).coerceIn(0, count - 1)
    }

    fun clampDrop(value: Float): Float = value.coerceIn(MIN_DROP, 1f)

    fun clampOffset(x: Int, y: Int): Pair<Int, Int> =
        x.coerceIn(-MAX_OFFSET, MAX_OFFSET) to y.coerceIn(-MAX_OFFSET, MAX_OFFSET)

    /** Unknown names are skipped and the list is cut to what fits in the slots. */
    fun decodeWidgets(raw: String): List<LockWidget> {
        val out = mutableListOf<LockWidget>()
        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { name ->
            val widget = runCatching { LockWidget.valueOf(name) }.getOrNull() ?: return@forEach
            if (canAdd(out, widget)) out += widget
        }
        return out
    }

    fun encodeWidgets(widgets: List<LockWidget>): String = widgets.distinct().joinToString(",") { it.name }

    fun decodeOffsets(raw: String): Map<LockWidget, Pair<Int, Int>> = runCatching {
        val json = JSONObject(raw)
        val out = mutableMapOf<LockWidget, Pair<Int, Int>>()
        json.keys().forEach { key ->
            val widget = runCatching { LockWidget.valueOf(key) }.getOrNull() ?: return@forEach
            val parts = json.optString(key).split(',')
            val x = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return@forEach
            val y = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: return@forEach
            out[widget] = clampOffset(x, y)
        }
        out.toMap()
    }.getOrDefault(emptyMap())

    /** Which digit a horizontal position falls on (or is nearest to), given each digit's span. */
    fun digitAt(x: Float, spans: List<ClosedFloatingPointRange<Float>>): Int? {
        if (spans.isEmpty()) return null
        var best = 0
        var bestDistance = Float.MAX_VALUE
        spans.forEachIndexed { index, span ->
            val distance = when {
                x < span.start -> span.start - x
                x > span.endInclusive -> x - span.endInclusive
                else -> 0f
            }
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }
}
