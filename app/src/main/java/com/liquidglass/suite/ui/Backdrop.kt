package com.liquidglass.suite.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/* ------------------------------------------------------------------ */
/* Pure maths (unit tested)                                            */
/* ------------------------------------------------------------------ */

/** Where an image lands when drawn with ContentScale.Crop into an area: left, top, width, height. */
data class CropRect(val left: Float, val top: Float, val width: Float, val height: Float)

object BackdropMath {

    fun crop(imageWidth: Int, imageHeight: Int, areaWidth: Float, areaHeight: Float): CropRect {
        if (imageWidth <= 0 || imageHeight <= 0 || areaWidth <= 0f || areaHeight <= 0f) {
            return CropRect(0f, 0f, areaWidth, areaHeight)
        }
        val scale = max(areaWidth / imageWidth, areaHeight / imageHeight)
        val width = imageWidth * scale
        val height = imageHeight * scale
        return CropRect((areaWidth - width) / 2f, (areaHeight - height) / 2f, width, height)
    }

    /**
     * Three box-blur passes over packed ARGB pixels (close to a Gaussian),
     * horizontally then vertically. Returns a new array.
     */
    fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int, passes: Int = 3): IntArray {
        if (radius < 1 || width <= 0 || height <= 0) return pixels.copyOf()
        val source = pixels.copyOf()
        val scratch = IntArray(pixels.size)
        repeat(passes) {
            blurLine(source, scratch, width, height, radius, horizontal = true)
            blurLine(scratch, source, width, height, radius, horizontal = false)
        }
        return source
    }

    private fun blurLine(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int, horizontal: Boolean) {
        val lines = if (horizontal) height else width
        val length = if (horizontal) width else height
        val window = radius * 2 + 1
        for (line in 0 until lines) {
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            fun index(i: Int): Int {
                val clamped = i.coerceIn(0, length - 1)
                return if (horizontal) line * width + clamped else clamped * width + line
            }
            for (i in -radius..radius) {
                val p = src[index(i)]
                a += p ushr 24
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
            }
            for (i in 0 until length) {
                dst[index(i)] = ((a / window) shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
                val outgoing = src[index(i - radius)]
                val incoming = src[index(i + radius + 1)]
                a += (incoming ushr 24) - (outgoing ushr 24)
                r += ((incoming shr 16) and 0xFF) - ((outgoing shr 16) and 0xFF)
                g += ((incoming shr 8) and 0xFF) - ((outgoing shr 8) and 0xFF)
                b += (incoming and 0xFF) - (outgoing and 0xFF)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Backdrop images                                                     */
/* ------------------------------------------------------------------ */

/**
 * The picture behind the glass, pre-blurred twice: [frosted] for normal glass
 * and [clear] for the barely-blurred look. Both are small; the GPU scales them up.
 */
class BackdropImages(
    val frosted: Bitmap,
    val clear: Bitmap,
    /** Size of the original picture, for the crop maths. */
    val sourceWidth: Int,
    val sourceHeight: Int,
    /** Extra-frosted, for parts of the screen set above Blur strength. */
    val heavy: Bitmap = frosted,
) {
    val frostedImage: ImageBitmap = frosted.asImageBitmap()
    val clearImage: ImageBitmap = clear.asImageBitmap()
    val heavyImage: ImageBitmap = if (heavy === frosted) frostedImage else heavy.asImageBitmap()

    /** The two pictures to mix for [frost] (0 clear, 1 frosted, 2 heavy) and how much of the second. */
    fun mix(frost: Float): Triple<Bitmap, Bitmap, Float> = when {
        frost <= 1f -> Triple(clear, frosted, frost.coerceIn(0f, 1f))
        else -> Triple(frosted, heavy, (frost - 1f).coerceIn(0f, 1f))
    }

    fun image(bitmap: Bitmap): ImageBitmap = when {
        bitmap === clear -> clearImage
        bitmap === heavy -> heavyImage
        else -> frostedImage
    }

    companion object {
        /** Blocking; call off the main thread. [blur] is the 0–1 setting. */
        fun from(source: Bitmap, blur: Float): BackdropImages {
            val frosted = blurred(source, targetEdge = 220, radius = (2 + blur * 10).roundToInt())
            val clear = blurred(source, targetEdge = 420, radius = (1 + blur * 3).roundToInt())
            val heavy = blurred(source, targetEdge = 140, radius = (5 + blur * 12).roundToInt())
            return BackdropImages(frosted, clear, source.width, source.height, heavy)
        }

        /** A soft, blurred copy (like iOS behind Notification Centre). Blocking. */
        fun soften(source: Bitmap, targetEdge: Int = 240, radius: Int = 9): Bitmap =
            blurred(source, targetEdge, radius)

        private fun blurred(source: Bitmap, targetEdge: Int, radius: Int): Bitmap {
            val longest = max(source.width, source.height).coerceAtLeast(1)
            val ratio = (targetEdge.toFloat() / longest).coerceAtMost(1f)
            val width = (source.width * ratio).roundToInt().coerceAtLeast(1)
            val height = (source.height * ratio).roundToInt().coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(source, width, height, true)
                .copy(Bitmap.Config.ARGB_8888, true)
            val pixels = IntArray(width * height)
            small.getPixels(pixels, 0, width, 0, 0, width, height)
            val out = BackdropMath.boxBlur(pixels, width, height, radius)
            small.setPixels(out, 0, width, 0, 0, width, height)
            return small
        }
    }
}

/** Builds the blurred backdrop for [source] in the background; null until ready. */
@Composable
fun rememberBackdropImages(source: Bitmap?, blur: Float): BackdropImages? {
    var images by remember(source) { mutableStateOf<BackdropImages?>(null) }
    LaunchedEffect(source, blur) {
        images = if (source == null) {
            null
        } else {
            withContext(Dispatchers.Default) { runCatching { BackdropImages.from(source, blur) }.getOrNull() }
        }
    }
    return images
}

/**
 * The area the backdrop picture covers (a whole screen, or a preview box).
 * Glass inside it finds its own position relative to this area.
 */
@Stable
class BackdropArea {
    var coordinates: LayoutCoordinates? by mutableStateOf(null)
    var size: IntSize by mutableStateOf(IntSize.Zero)
}

/** Marks the composable that draws the backdrop picture full-size (ContentScale.Crop). */
fun Modifier.backdropArea(area: BackdropArea): Modifier = onGloballyPositioned {
    area.coordinates = it
    area.size = it.size
}

class Backdrop(val images: BackdropImages, val area: BackdropArea)

/** The picture behind glass for this part of the screen, or null when there is none. */
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

/** The current Blur & Liquid Glass settings. */
val LocalGlassStyle = compositionLocalOf { GlassStyle() }

@Composable
fun rememberGlassStyle(): GlassStyle {
    val blur by GlassPrefs.blur.collectAsState()
    val liquid by GlassPrefs.liquid.collectAsState()
    val refraction by GlassPrefs.refraction.collectAsState()
    val edge by GlassPrefs.edge.collectAsState()
    val highlight by GlassPrefs.highlight.collectAsState()
    val rainbow by GlassPrefs.rainbow.collectAsState()
    val clarity by GlassPrefs.clarity.collectAsState()
    return remember(blur, liquid, refraction, edge, highlight, rainbow, clarity) {
        GlassStyle(blur, liquid, refraction, edge, highlight, rainbow, clarity)
    }
}

/* ------------------------------------------------------------------ */
/* The glass surface                                                   */
/* ------------------------------------------------------------------ */

/**
 * A Liquid Glass surface. With a backdrop it shows the blurred picture behind
 * it, bent at the rim like a lens on Android 13+ (refraction shader), with a
 * specular highlight and an optional rainbow edge. Without a backdrop it falls
 * back to a translucent frosted fill.
 *
 * @param corner corner radius; ignored when [circle] is true.
 * @param tint colour mixed over the glass; its alpha is scaled by Clarity.
 * @param clear barely-blurred variant (Clear material).
 */
fun Modifier.glass(
    corner: Dp = 22.dp,
    circle: Boolean = false,
    tint: Color = Color.White.copy(alpha = 0.10f),
    clear: Boolean = false,
): Modifier = composed {
    val backdrop = LocalBackdrop.current
    val style = LocalGlassStyle.current
    val density = LocalDensity.current
    if (UiPrefs.simple) {
        val simpleShape = if (circle) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(corner)
        return@composed this
            .clip(simpleShape)
            .background(tint)
            .border(1.dp, Color.White.copy(alpha = 0.16f), simpleShape)
    }
    var relative by remember { mutableStateOf<Offset?>(null) }
    // Typed Any so older Android versions never see the RuntimeShader class outside the SDK checks.
    val shader: Any? = remember(style.liquid) {
        if (style.liquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LensShader.create() else null
    }
    val shape = if (circle) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(corner)
    val edgePx = with(density) { style.edge.dp.toPx() }
    val cornerPx = with(density) { corner.toPx() }
    val rimPx = with(density) { 1.dp.toPx() }

    this
        .onGloballyPositioned { coordinates ->
            val areaCoordinates = backdrop?.area?.coordinates
            relative = if (areaCoordinates != null && areaCoordinates.isAttached && coordinates.isAttached) {
                areaCoordinates.localPositionOf(coordinates, Offset.Zero)
            } else {
                null
            }
        }
        .clip(shape)
        .drawBehind {
            val radius = if (circle) size.minDimension / 2f else cornerPx.coerceAtMost(size.minDimension / 2f)
            val offset = relative
            val areaSize = backdrop?.area?.size
            var drewPicture = false
            if (backdrop != null && offset != null && areaSize != null && areaSize.width > 0) {
                val images = backdrop.images
                // Per-area blur: mix between clear, frosted and heavy pictures.
                val frost = if (clear) 0f else style.frost
                val (base, over, amount) = images.mix(frost)
                val bitmap = if (amount >= 0.98f) over else base
                val crop = BackdropMath.crop(
                    images.sourceWidth,
                    images.sourceHeight,
                    areaSize.width.toFloat(),
                    areaSize.height.toFloat(),
                )
                val lens = shader
                if (lens != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    drewPicture = LensShader.draw(this, lens as RuntimeShader, bitmap, crop, offset, radius, edgePx, style)
                }
                if (!drewPicture) {
                    drawPicture(images.image(bitmap), crop, offset)
                    drewPicture = true
                }
                if (bitmap === base && amount > 0.02f) {
                    drawPicture(images.image(over), crop, offset, alpha = amount)
                }
            }
            // Clarity: clearer glass shows more of the picture, denser glass more of the tint.
            val density01 = 1.25f - style.clarity
            val fallbackFrost = 0.8f + 0.2f * style.frost
            val baseAlpha = if (drewPicture) tint.alpha * density01 else (tint.alpha + 0.06f) * (0.7f + density01 * 0.6f) * fallbackFrost
            drawRect(tint.copy(alpha = baseAlpha.coerceIn(0f, 0.95f)))
            // Soft light falling from the top edge.
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.16f * style.highlight),
                    0.35f to Color.Transparent,
                    1f to Color.White.copy(alpha = 0.05f * style.highlight),
                )
            )
            drawRim(radius, rimPx, style)
        }
}

private fun DrawScope.drawPicture(image: ImageBitmap, crop: CropRect, offset: Offset, alpha: Float = 1f) {
    clipRect {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset((crop.left - offset.x).roundToInt(), (crop.top - offset.y).roundToInt()),
            dstSize = IntSize(crop.width.roundToInt().coerceAtLeast(1), crop.height.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.Low,
            alpha = alpha,
        )
    }
}

/** Bright rim (strong top-left, faint bottom-right) and the rainbow edge. */
private fun DrawScope.drawRim(radius: Float, width: Float, style: GlassStyle) {
    val inset = width / 2f
    val rimSize = androidx.compose.ui.geometry.Size(size.width - width, size.height - width)
    val strength = 0.25f + style.highlight * 0.6f
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = strength),
            0.3f to Color.White.copy(alpha = strength * 0.25f),
            0.7f to Color.White.copy(alpha = strength * 0.12f),
            1f to Color.White.copy(alpha = strength * 0.55f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        topLeft = Offset(inset, inset),
        size = rimSize,
        cornerRadius = CornerRadius(radius - inset),
        style = Stroke(width),
    )
    if (style.rainbow > 0.02f) {
        val alpha = style.rainbow * 0.55f
        drawRoundRect(
            brush = Brush.sweepGradient(
                listOf(
                    Color(0xFFFF6B6B).copy(alpha = alpha),
                    Color(0xFFFFD36B).copy(alpha = alpha * 0.6f),
                    Color(0xFF6BFFB0).copy(alpha = alpha),
                    Color(0xFF6BC7FF).copy(alpha = alpha * 0.6f),
                    Color(0xFFB36BFF).copy(alpha = alpha),
                    Color(0xFFFF6B6B).copy(alpha = alpha),
                ),
                center = Offset(size.width / 2f, size.height / 2f),
            ),
            topLeft = Offset(inset * 2.6f, inset * 2.6f),
            size = androidx.compose.ui.geometry.Size(size.width - width * 2.6f, size.height - width * 2.6f),
            cornerRadius = CornerRadius((radius - inset * 2.6f).coerceAtLeast(0f)),
            style = Stroke(width * 1.3f),
        )
    }
}

/* ------------------------------------------------------------------ */
/* Lens refraction (Android 13+)                                       */
/* ------------------------------------------------------------------ */

/**
 * AGSL shader that samples the backdrop through a rounded-rectangle lens:
 * near the rim the picture is pulled inwards along the edge normal (like the
 * thick edge of iOS 26 glass), with a slight colour split for the rainbow edge.
 */
private object LensShader {

    private const val SOURCE = """
        uniform shader image;
        uniform float2 size;
        uniform float radius;
        uniform float edge;
        uniform float strength;
        uniform float rainbow;

        float box(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r, r);
            return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0, 0.0))) - r;
        }

        half4 main(float2 coord) {
            float2 half_size = size * 0.5;
            float2 p = coord - half_size;
            float d = box(p, half_size, radius);
            float depth = clamp(-d / max(edge, 1.0), 0.0, 1.0);
            float bend = (1.0 - depth) * (1.0 - depth);
            float2 e = float2(1.0, 0.0);
            float2 n = float2(
                box(p + e.xy, half_size, radius) - box(p - e.xy, half_size, radius),
                box(p + e.yx, half_size, radius) - box(p - e.yx, half_size, radius)
            );
            float len = length(n);
            n = len > 0.0001 ? n / len : float2(0.0, 0.0);
            float2 shift = -n * bend * strength * edge;
            half4 color = image.eval(coord + shift);
            if (rainbow > 0.0) {
                half red = image.eval(coord + shift * 1.18).r;
                half blue = image.eval(coord + shift * 0.82).b;
                half amount = half(clamp(rainbow * bend * 1.6, 0.0, 1.0));
                color.r = mix(color.r, red, amount);
                color.b = mix(color.b, blue, amount);
            }
            return color;
        }
    """

    @Volatile
    private var broken = false

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun create(): RuntimeShader? {
        if (broken) return null
        return runCatching { RuntimeShader(SOURCE) }.onFailure { broken = true }.getOrNull()
    }

    /** Returns false if the shader could not draw (the caller then draws the plain picture). */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun draw(
        scope: DrawScope,
        shader: RuntimeShader,
        bitmap: Bitmap,
        crop: CropRect,
        offset: Offset,
        radius: Float,
        edge: Float,
        style: GlassStyle,
    ): Boolean = runCatching {
        val image = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val matrix = Matrix()
        matrix.setScale(crop.width / bitmap.width, crop.height / bitmap.height)
        matrix.postTranslate(crop.left - offset.x, crop.top - offset.y)
        image.setLocalMatrix(matrix)
        shader.setInputShader("image", image)
        shader.setFloatUniform("size", scope.size.width, scope.size.height)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("edge", edge)
        shader.setFloatUniform("strength", 0.15f + style.refraction * 0.85f)
        shader.setFloatUniform("rainbow", style.rainbow)
        scope.drawRect(ShaderBrush(shader))
        true
    }.getOrDefault(false)
}


/** Gives everything inside the blur the user set for [area] (Settings → Blur & Liquid Glass). */
@Composable
fun GlassArea(area: BlurArea, content: @Composable () -> Unit) {
    val amount by GlassPrefs.areaBlur(area).collectAsState()
    val style = LocalGlassStyle.current
    val local = remember(style, amount) { style.copy(frost = amount * 2f) }
    androidx.compose.runtime.CompositionLocalProvider(LocalGlassStyle provides local, content = content)
}
