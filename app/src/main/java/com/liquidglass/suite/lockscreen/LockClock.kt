package com.liquidglass.suite.lockscreen

import androidx.compose.runtime.collectAsState
import com.liquidglass.suite.notify.SmartPrefs
import com.liquidglass.suite.notify.Numerals
import android.content.Context
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import com.liquidglass.suite.R
import com.liquidglass.suite.ui.BackdropMath
import com.liquidglass.suite.ui.LocalBackdrop
import java.util.concurrent.ConcurrentHashMap

/** Loaded clock typefaces, shared by the lock screen and the settings previews. */
object ClockFonts {
    private val cache = ConcurrentHashMap<Int, Typeface>()

    fun get(context: Context, resId: Int): Typeface = cache.getOrPut(resId) {
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
            ?: runCatching { ResourcesCompat.getFont(context, R.font.oswald_medium) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD
    }
}

/**
 * The tall lock-screen clock. Digits are stretched so their outlines fill the
 * box; in Spider-Man style each digit hangs to its own length. Glass and Clear
 * show the blurred lock picture inside the digits when one is set.
 *
 * @param onDigitDrag called while a digit is dragged up or down: digit index
 *   (0–3) and the drag as a fraction of the clock height.
 */
@Composable
fun LockClock(
    time: String,
    look: ClockLook,
    modifier: Modifier = Modifier,
    onDigitDrag: ((Int, Float) -> Unit)? = null,
) {
    val context = LocalContext.current
    val backdrop = LocalBackdrop.current
    val painter = remember { ClockPainter() }
    val typeface = remember(look.font, look.weight) { ClockFonts.get(context, look.font.fontFor(look.weight)) }
    var relative by remember { mutableStateOf<Offset?>(null) }
    val drag by rememberUpdatedState(onDigitDrag)
    // Tamil, Sinhala, Devanagari or Arabic digits (Settings → Smart Features).
    val numerals by SmartPrefs.numerals.collectAsState()
    val shown = remember(time, numerals) { Numerals.convert(time, numerals) }

    val dragModifier = if (onDigitDrag != null) {
        Modifier.pointerInput(Unit) {
            var digit: Int? = null
            detectDragGestures(
                onDragStart = { start ->
                    digit = LockLayout.digitAt(start.x, painter.spans)?.plus(painter.spanOffset)
                },
                onDragEnd = { digit = null },
                onDragCancel = { digit = null },
                onDrag = { change, amount ->
                    val index = digit ?: return@detectDragGestures
                    change.consume()
                    drag?.invoke(index, amount.y / size.height.toFloat().coerceAtLeast(1f))
                },
            )
        }
    } else {
        Modifier
    }

    Canvas(
        modifier
            .onGloballyPositioned { coordinates ->
                val area = backdrop?.area?.coordinates
                relative = if (area != null && area.isAttached && coordinates.isAttached) {
                    area.localPositionOf(coordinates, Offset.Zero)
                } else {
                    null
                }
            }
            .then(dragModifier)
    ) {
        val picture = backdrop?.let { b ->
            val offset = relative
            val area = b.area.size
            if (offset == null || area.width <= 0) {
                null
            } else {
                val bitmap = if (look.material == ClockMaterial.Clear) b.images.clear else b.images.frosted
                val crop = BackdropMath.crop(b.images.sourceWidth, b.images.sourceHeight, area.width.toFloat(), area.height.toFloat())
                ClockPicture(bitmap, RectF(crop.left - offset.x, crop.top - offset.y, crop.left - offset.x + crop.width, crop.top - offset.y + crop.height))
            }
        }
        drawIntoCanvas { canvas ->
            painter.draw(canvas.nativeCanvas, shown, look, typeface, size.width, size.height, density, picture)
        }
    }
}

/** The blurred lock picture and where it lands in the clock's coordinates. */
internal class ClockPicture(val bitmap: Bitmap, val destination: RectF)

/** Builds the outline of the time once per change and paints it in the chosen material. */
internal class ClockPainter {
    private val measure = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 200f }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bevel = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val digitBounds = Rect()
    private val textBounds = Rect()
    private val outline = Path()
    private val glyph = Path()
    private val matrix = Matrix()
    private var key = ""

    /** Index of the digit that spans[0] belongs to (1 for "9:41"). */
    var spanOffset = 0
        private set

    /** Horizontal span of each digit of the last drawn time, for hit-testing. */
    @Volatile
    var spans: List<ClosedFloatingPointRange<Float>> = emptyList()
        private set

    fun draw(
        canvas: android.graphics.Canvas,
        time: String,
        look: ClockLook,
        typeface: Typeface,
        width: Float,
        height: Float,
        density: Float,
        picture: ClockPicture?,
    ) {
        if (width <= 0f || height <= 0f || time.isEmpty()) return
        val newKey = "$time|$width|$height|${look.font}|${look.weight}|${look.shape}|${look.drops}|${look.material}|${look.color}|$typeface"
        if (newKey != key) {
            key = newKey
            rebuild(time, look, typeface, width, height, density)
        }
        if (outline.isEmpty) return

        when (look.material) {
            ClockMaterial.Solid -> {
                canvas.drawPath(outline, shadow)
                canvas.drawPath(outline, body)
                drawBevel(canvas, density, dark = 70, light = 60)
            }
            ClockMaterial.Glass, ClockMaterial.Clear -> {
                canvas.drawPath(outline, shadow)
                if (picture != null) {
                    canvas.save()
                    canvas.clipPath(outline)
                    canvas.drawBitmap(picture.bitmap, null, picture.destination, image)
                    canvas.restore()
                }
                canvas.drawPath(outline, body)
                if (look.material == ClockMaterial.Glass) {
                    drawBevel(canvas, density, dark = 110, light = 90)
                } else {
                    drawBevel(canvas, density, dark = 60, light = 120)
                }
                canvas.drawPath(outline, rim)
            }
        }
    }

    private fun drawBevel(canvas: android.graphics.Canvas, density: Float, dark: Int, light: Int) {
        canvas.save()
        canvas.clipPath(outline)
        canvas.translate(1.6f * density, 2.2f * density)
        bevel.color = android.graphics.Color.argb(dark, 0, 0, 0)
        canvas.drawPath(outline, bevel)
        canvas.translate(-3.0f * density, -4.0f * density)
        bevel.color = android.graphics.Color.argb(light, 255, 255, 255)
        canvas.drawPath(outline, bevel)
        canvas.restore()
    }

    private fun rebuild(time: String, look: ClockLook, typeface: Typeface, width: Float, height: Float, density: Float) {
        outline.reset()
        measure.typeface = typeface
        measure.getTextBounds(DIGITS, 0, DIGITS.length, digitBounds)
        measure.getTextBounds(time, 0, time.length, textBounds)
        val digitHeight = digitBounds.height().toFloat()
        if (digitHeight <= 0f || textBounds.width() <= 0) return

        val scaleY = height / digitHeight
        // Stretch tall, but not so far that the curves turn into slabs.
        val scaleX = minOf(width / textBounds.width(), scaleY / 1.15f).coerceAtLeast(scaleY / 3.8f)
        val drawnWidth = textBounds.width() * scaleX
        val startX = (width - drawnWidth) / 2f - textBounds.left * scaleX
        val top = digitBounds.top.toFloat()

        val newSpans = ArrayList<ClosedFloatingPointRange<Float>>(time.length)
        // "9:41" has no first hour digit: start at Hour 2nd so the sliders keep their meaning.
        var digit = (4 - time.count { it.isDigit() }).coerceAtLeast(0)
        val firstDigit = digit
        for (i in time.indices) {
            val ch = time[i]
            val pen = measure.measureText(time, 0, i)
            val advance = measure.measureText(time, i, i + 1)
            val drop = when {
                ch == ':' -> if (look.shape == ClockShape.Spider) 0.6f else 1f
                look.shape == ClockShape.Spider -> LockLayout.clampDrop(look.drops.getOrElse(digit) { 1f })
                else -> 1f
            }
            val isDigit = ch.isDigit()
            if (isDigit) digit++
            glyph.reset()
            measure.getTextPath(time, i, i + 1, pen, 0f, glyph)
            matrix.setTranslate(0f, -top)
            matrix.postScale(scaleX, scaleY * drop)
            matrix.postTranslate(startX, 0f)
            glyph.transform(matrix)
            outline.addPath(glyph)
            if (isDigit) newSpans += (startX + pen * scaleX)..(startX + (pen + advance) * scaleX)
        }
        spans = newSpans
        spanOffset = firstDigit

        val tint = look.color.toArgb()
        val r = android.graphics.Color.red(tint)
        val g = android.graphics.Color.green(tint)
        val b = android.graphics.Color.blue(tint)
        shadow.color = android.graphics.Color.argb(if (look.material == ClockMaterial.Solid) 255 else 60, r, g, b)
        shadow.setShadowLayer(18f * density, 0f, 5f * density, android.graphics.Color.argb(140, 0, 0, 0))
        rim.strokeWidth = 1.5f * density
        bevel.strokeWidth = 3.2f * density
        when (look.material) {
            ClockMaterial.Solid -> {
                body.shader = LinearGradient(
                    0f, 0f, 0f, height,
                    intArrayOf(
                        android.graphics.Color.argb(255, r, g, b),
                        android.graphics.Color.argb(255, (r * 0.86f).toInt(), (g * 0.86f).toInt(), (b * 0.86f).toInt()),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            ClockMaterial.Glass -> {
                body.shader = LinearGradient(
                    0f, 0f, 0f, height,
                    intArrayOf(
                        android.graphics.Color.argb(70, r, g, b),
                        android.graphics.Color.argb(30, r, g, b),
                        android.graphics.Color.argb(52, r, g, b),
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            ClockMaterial.Clear -> {
                body.shader = LinearGradient(
                    0f, 0f, 0f, height,
                    intArrayOf(
                        android.graphics.Color.argb(26, r, g, b),
                        android.graphics.Color.argb(8, r, g, b),
                        android.graphics.Color.argb(20, r, g, b),
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
        }
        rim.shader = LinearGradient(
            0f, 0f, width, height,
            intArrayOf(
                android.graphics.Color.argb(245, r, g, b),
                android.graphics.Color.argb(110, r, g, b),
                android.graphics.Color.argb(190, r, g, b),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private companion object {
        const val DIGITS = "0123456789"
    }
}

/** The clock colour as a Compose colour (for previews). */
fun clockColor(index: Int, hue: Float = -1f): Color =
    if (hue >= 0f) Color.hsv(hue.coerceIn(0f, 360f), 0.42f, 1f) else LockStyle.Colors.getOrElse(index) { Color.White }
