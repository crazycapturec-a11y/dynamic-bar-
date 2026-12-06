package com.liquidglass.suite.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Dark icons: the app's colours kept, the bright background pulled down. */
private val DarkFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.62f, 0f, 0f, 0f, 0f,
            0f, 0.62f, 0f, 0f, 0f,
            0f, 0f, 0.62f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    ).apply { timesAssign(ColorMatrix().apply { setToSaturation(1.15f) }) }
)

@Composable
fun AppIcon(
    app: AppEntry,
    size: Dp,
    style: IconStyle,
    modifier: Modifier = Modifier,
) {
    // The iOS app icon corner: about 22.4% of the side.
    val shape = RoundedCornerShape(size * 0.2237f)
    if (style == IconStyle.Clear || style == IconStyle.Light) {
        ClearIcon(app, size, shape, modifier, light = style == IconStyle.Light)
        return
    }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
    ) {
        val icon = app.icon
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                colorFilter = when (style) {
                    IconStyle.Tinted -> Grayscale
                    IconStyle.Dark -> DarkFilter
                    else -> null
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF4C8BFF), Color(0xFFB05BFF))
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = Color.White,
                    fontSize = (size.value * 0.36f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        when (style) {
            IconStyle.Glass -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.20f),
                                0.38f to Color.Transparent,
                                1f to Color.White.copy(alpha = 0.06f),
                            )
                        )
                )
                // iOS 26 edge light: bright at the top, fading round the sides.
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(
                            0.7.dp,
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.42f),
                                0.5f to Color.White.copy(alpha = 0.08f),
                                1f to Color.White.copy(alpha = 0.22f),
                            ),
                            shape,
                        )
                )
            }

            IconStyle.Tinted -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF10151F).copy(alpha = 0.42f))
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
                )
            }

            IconStyle.Dark -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.12f),
                                1f to Color.Black.copy(alpha = 0.34f),
                            )
                        )
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(0.7.dp, Color.White.copy(alpha = 0.14f), shape)
                )
            }

            IconStyle.Original, IconStyle.Clear, IconStyle.Light -> Unit
        }
    }
}

/**
 * iOS 26 “Clear” icon: a frosted, see-through glass tile with the app's glyph
 * in white. The glyph is the app's themed (monochrome) icon on Android 13+,
 * else the foreground layer of its adaptive icon; apps with neither show a
 * faded grey version of their normal icon.
 */
@Composable
private fun ClearIcon(app: AppEntry, size: Dp, shape: RoundedCornerShape, modifier: Modifier, light: Boolean = false) {
    val tileTop = if (light) 0.82f else 0.30f
    val tileMid = if (light) 0.64f else 0.10f
    val tileBottom = if (light) 0.74f else 0.18f
    val glyphColor = if (light) Color(0xFF2C2C2E) else Color.White
    val context = LocalContext.current
    var glyph by remember(app.key) { mutableStateOf(AppRepository.cachedGlyph(app.key)) }
    LaunchedEffect(app.key) {
        // New glyphs are drawn off the main thread, then cached.
        if (!AppRepository.hasGlyph(app.key)) {
            glyph = withContext(Dispatchers.IO) { AppRepository.glyph(context, app) }
        }
    }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = tileTop),
                    0.5f to Color.White.copy(alpha = tileMid),
                    1f to Color.White.copy(alpha = tileBottom),
                )
            )
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.70f), Color.White.copy(alpha = 0.18f))), shape),
        contentAlignment = Alignment.Center,
    ) {
        val white: ImageBitmap? = glyph
        val icon = app.icon
        when {
            white != null -> Image(
                bitmap = white,
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(glyphColor),
                modifier = Modifier.fillMaxSize(),
            )
            icon != null -> Image(
                bitmap = icon,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                colorFilter = Grayscale,
                alpha = 0.55f,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Text(
                text = app.label.take(1).uppercase(),
                color = glyphColor,
                fontSize = (size.value * 0.4f).sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun FolderIcon(
    folder: Folder,
    members: List<AppEntry>,
    size: Dp,
    style: IconStyle,
    modifier: Modifier = Modifier,
) {
    // iOS folders are the same squircle as an app icon, holding a 3 × 3 grid
    // of mini icons (nine show; the rest wait inside).
    val shape = RoundedCornerShape(size * 0.2237f)
    val inset = size * 0.085f
    val gap = size * 0.030f
    val mini = (size - inset * 2 - gap * 2) / 3f
    Box(
        modifier
            .size(size)
            .clip(shape)
            // iOS 27: with Clear, Tinted, Light or Dark icons the folder is a
            // matching frosted-glass pane.
            .background(Brush.verticalGradient(folderFill(style)))
            .border(0.8.dp, Color.White.copy(alpha = folderRim(style)), shape)
            .padding(inset),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in 0 until 3) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    for (col in 0 until 3) {
                        Box(Modifier.size(mini)) {
                            members.getOrNull(row * 3 + col)?.let { app ->
                                AppIcon(app, mini, style)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun folderFill(style: IconStyle): List<Color> = when (style) {
    IconStyle.Tinted -> listOf(Color(0xFF1C2230).copy(alpha = 0.58f), Color(0xFF10141C).copy(alpha = 0.46f))
    IconStyle.Light -> listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.44f))
    IconStyle.Dark -> listOf(Color.Black.copy(alpha = 0.52f), Color.Black.copy(alpha = 0.40f))
    IconStyle.Clear -> listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f))
    IconStyle.Glass, IconStyle.Original -> listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.12f))
}

internal fun folderRim(style: IconStyle): Float = when (style) {
    IconStyle.Light -> 0.62f
    IconStyle.Clear -> 0.42f
    IconStyle.Dark, IconStyle.Tinted -> 0.16f
    IconStyle.Glass, IconStyle.Original -> 0.26f
}

@Composable
fun AppLabel(text: String, width: Dp, color: Color = Color.White) {
    Text(
        text = text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.width(width),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}
