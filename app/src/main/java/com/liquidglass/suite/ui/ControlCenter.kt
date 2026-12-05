package com.liquidglass.suite.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.liquidglass.suite.dynamicbar.IslandActions
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import kotlinx.coroutines.delay

private val TileShape = RoundedCornerShape(22.dp)

/**
 * The Control Centre: swipe down from the right side of the home screen. Every
 * tile reads the real system state; the ones Android will not let an app flip
 * (Wi-Fi, Bluetooth, aeroplane) open the panel that owns the switch.
 */
@Composable
fun ControlCenter(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val music = IslandController.content.collectAsState().value as? IslandContent.Music

    var state by remember { mutableStateOf(QuickSettings.read(context)) }
    var brightness by remember { mutableStateOf(currentBrightness(context)) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                state = QuickSettings.read(context)
                delay(1_500L)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.46f))
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { _, delta -> pulled -= delta },
                    onDragEnd = { if (pulled > 120f) onDismiss() },
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp)
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
        ) {
            IosStatusBar()

            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(44.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f))
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Control Centre",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ToggleTile(
                            label = "Aeroplane",
                            glyph = Glyph.Airplane,
                            on = state.airplane,
                            accent = Glass.Amber,
                            modifier = Modifier.weight(1f),
                        ) { QuickSettings.openAirplane(context) }

                        ToggleTile(
                            label = "Wi-Fi",
                            glyph = Glyph.Wifi,
                            on = state.wifi,
                            accent = Glass.Cyan,
                            modifier = Modifier.weight(1f),
                        ) { QuickSettings.openInternet(context) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ToggleTile(
                            label = "Bluetooth",
                            glyph = Glyph.Bluetooth,
                            on = state.bluetooth,
                            accent = Glass.Cyan,
                            modifier = Modifier.weight(1f),
                        ) { QuickSettings.openBluetooth(context) }

                        ToggleTile(
                            label = "Silence",
                            glyph = Glyph.Moon,
                            on = state.silent,
                            accent = Glass.Violet,
                            modifier = Modifier.weight(1f),
                        ) {
                            QuickSettings.setSilent(context, !state.silent)
                            state = QuickSettings.read(context)
                        }
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        Modifier
                            .liquidGlass(TileShape)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Display",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LiquidSlider(
                            value = brightness,
                            onValueChange = { value ->
                                brightness = value
                                applyBrightness(context, value)
                            },
                            label = "Brightness",
                            accent = Glass.Cyan,
                        )
                    }
                    Column(
                        Modifier
                            .liquidGlass(TileShape)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Sound",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LiquidSlider(
                            value = state.volume.toFloat() / state.volumeMax.toFloat(),
                            onValueChange = { value ->
                                val volume = (value * state.volumeMax).toInt()
                                    .coerceIn(0, state.volumeMax)
                                QuickSettings.setVolume(context, volume)
                                state = state.copy(volume = volume)
                            },
                            label = "Volume",
                            accent = Glass.Mint,
                        )
                    }
                }
            }

            if (music != null) {
                Spacer(Modifier.height(10.dp))
                MediaTile(music)
            }

            Spacer(Modifier.weight(1f))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile(
                    label = "Torch",
                    glyph = Glyph.Flashlight,
                    active = state.torch,
                    modifier = Modifier.weight(1f),
                ) {
                    QuickSettings.toggleTorch(context)
                    state = QuickSettings.read(context)
                }
                ActionTile(
                    label = "Camera",
                    glyph = Glyph.Camera,
                    modifier = Modifier.weight(1f),
                ) {
                    runCatching {
                        context.startActivity(
                            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    onDismiss()
                }
                ActionTile(
                    label = "Timer",
                    glyph = Glyph.Timer,
                    modifier = Modifier.weight(1f),
                ) {
                    IslandActions.startTimer(context, 5)
                    onDismiss()
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(128.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.75f))
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Swipe up or tap outside to close",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 10.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Tiles                                                               */
/* ------------------------------------------------------------------ */

@Composable
private fun ToggleTile(
    label: String,
    glyph: Glyph,
    on: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .liquidGlass(TileShape, fill = if (on) 0.24f else 0.09f)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(if (on) accent else Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(
                glyph = glyph,
                tint = if (on) Color(0xFF10131A) else Color.White,
                dim = 19.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ActionTile(
    label: String,
    glyph: Glyph,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .liquidGlass(RoundedCornerShape(24.dp), fill = if (active) 0.26f else 0.10f)
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlyphIcon(
            glyph = glyph,
            tint = if (active) Glass.Amber else Color.White,
            dim = 22.dp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun MediaTile(music: IslandContent.Music) {
    Row(
        Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(24.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            music.artwork?.let { art ->
                Image(
                    bitmap = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = music.title,
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = music.artist.ifBlank { "Now playing" },
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RoundGlyphButton(if (music.playing) Glyph.Pause else Glyph.Play) { MediaActions.toggle() }
        Spacer(Modifier.width(8.dp))
        RoundGlyphButton(Glyph.Next) { MediaActions.next() }
    }
}

@Composable
private fun RoundGlyphButton(glyph: Glyph, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, Color.White, 15.dp)
    }
}

/* ------------------------------------------------------------------ */
/* Glyphs                                                              */
/* ------------------------------------------------------------------ */

private enum class Glyph { Wifi, Bluetooth, Airplane, Moon, Flashlight, Camera, Timer, Play, Pause, Next }

@Composable
private fun GlyphIcon(glyph: Glyph, tint: Color, dim: Dp) {
    Canvas(
        Modifier
            .size(dim)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (glyph) {
            Glyph.Wifi -> {
                drawArc(
                    color = tint,
                    startAngle = 205f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(w * 0.04f, h * 0.05f),
                    size = Size(w * 0.92f, h * 1.30f),
                    style = stroke,
                )
                drawArc(
                    color = tint,
                    startAngle = 205f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(w * 0.28f, h * 0.32f),
                    size = Size(w * 0.44f, h * 0.74f),
                    style = stroke,
                )
                drawCircle(tint, radius = h * 0.09f, center = Offset(w / 2f, h * 0.92f))
            }

            Glyph.Bluetooth -> {
                val width = w * 0.10f
                drawLine(tint, Offset(w * 0.5f, h * 0.02f), Offset(w * 0.5f, h * 0.98f), width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.02f), Offset(w * 0.82f, h * 0.30f), width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.30f), Offset(w * 0.22f, h * 0.70f), width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.22f, h * 0.30f), Offset(w * 0.82f, h * 0.70f), width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.70f), Offset(w * 0.5f, h * 0.98f), width, StrokeCap.Round)
            }

            Glyph.Airplane -> {
                val path = Path().apply {
                    moveTo(w * 0.50f, h * 0.04f)
                    lineTo(w * 0.62f, h * 0.42f)
                    lineTo(w * 0.96f, h * 0.62f)
                    lineTo(w * 0.96f, h * 0.72f)
                    lineTo(w * 0.62f, h * 0.60f)
                    lineTo(w * 0.58f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.92f)
                    lineTo(w * 0.72f, h * 0.98f)
                    lineTo(w * 0.50f, h * 0.90f)
                    lineTo(w * 0.28f, h * 0.98f)
                    lineTo(w * 0.28f, h * 0.92f)
                    lineTo(w * 0.42f, h * 0.82f)
                    lineTo(w * 0.38f, h * 0.60f)
                    lineTo(w * 0.04f, h * 0.72f)
                    lineTo(w * 0.04f, h * 0.62f)
                    lineTo(w * 0.38f, h * 0.42f)
                    close()
                }
                drawPath(path, tint)
            }

            Glyph.Moon -> {
                drawCircle(tint, radius = w * 0.44f, center = Offset(w * 0.5f, h * 0.5f))
                drawCircle(
                    color = Color.Black,
                    radius = w * 0.38f,
                    center = Offset(w * 0.66f, h * 0.34f),
                    blendMode = BlendMode.Clear,
                )
            }

            Glyph.Flashlight -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.37f, h * 0.42f),
                    size = Size(w * 0.26f, h * 0.50f),
                    cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.29f, h * 0.06f),
                    size = Size(w * 0.42f, h * 0.26f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                )
                drawLine(
                    color = Color.Black.copy(alpha = 0.35f),
                    start = Offset(w * 0.5f, h * 0.44f),
                    end = Offset(w * 0.5f, h * 0.90f),
                    strokeWidth = w * 0.05f,
                    cap = StrokeCap.Round,
                )
            }

            Glyph.Camera -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.06f, h * 0.24f),
                    size = Size(w * 0.88f, h * 0.62f),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                    style = Stroke(width = w * 0.09f),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.38f, h * 0.12f),
                    size = Size(w * 0.24f, h * 0.14f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.18f,
                    center = Offset(w * 0.5f, h * 0.55f),
                    style = Stroke(width = w * 0.09f),
                )
            }

            Glyph.Timer -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.40f,
                    center = Offset(w * 0.5f, h * 0.55f),
                    style = stroke,
                )
                drawLine(tint, Offset(w * 0.5f, h * 0.55f), Offset(w * 0.5f, h * 0.32f), w * 0.10f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.55f), Offset(w * 0.66f, h * 0.62f), w * 0.10f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.06f), Offset(w * 0.66f, h * 0.06f), w * 0.10f, StrokeCap.Round)
            }

            Glyph.Play -> {
                val path = Path().apply {
                    moveTo(w * 0.30f, h * 0.14f)
                    lineTo(w * 0.82f, h * 0.50f)
                    lineTo(w * 0.30f, h * 0.86f)
                    close()
                }
                drawPath(path, tint)
            }

            Glyph.Pause -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.26f, h * 0.16f),
                    size = Size(w * 0.18f, h * 0.68f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.56f, h * 0.16f),
                    size = Size(w * 0.18f, h * 0.68f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                )
            }

            Glyph.Next -> {
                val path = Path().apply {
                    moveTo(w * 0.20f, h * 0.16f)
                    lineTo(w * 0.68f, h * 0.50f)
                    lineTo(w * 0.20f, h * 0.84f)
                    close()
                }
                drawPath(path, tint)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.72f, h * 0.16f),
                    size = Size(w * 0.12f, h * 0.68f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Brightness                                                          */
/* ------------------------------------------------------------------ */

private fun findActivity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun currentBrightness(context: Context): Float {
    val activity = findActivity(context) ?: return 0.65f
    val value = activity.window.attributes.screenBrightness
    return if (value < 0f) 0.65f else value.coerceIn(0.05f, 1f)
}

private fun applyBrightness(context: Context, value: Float) {
    val activity = findActivity(context) ?: return
    val attributes = activity.window.attributes
    attributes.screenBrightness = value.coerceIn(0.05f, 1f)
    activity.window.attributes = attributes
}
