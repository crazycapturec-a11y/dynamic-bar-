package com.liquidglass.suite.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.liquidglass.suite.MainActivity
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.IslandActions
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.delay

// iOS system colours.
private val IosBlue = Color(0xFF0A84FF)
private val IosOrange = Color(0xFFFF9F0A)
private val IosGreen = Color(0xFF30D158)
private val IosRed = Color(0xFFFF3B30)
private val IosPurple = Color(0xFF5E5CE6)
private val IosYellow = Color(0xFFFFD60A)
private val SunYellow = Color(0xFFFFB800)
private val Ink = Color(0xFF1C1C1E)

/**
 * iOS-style Control Centre: swipe down from the right of the home screen.
 *
 * Layout (4 columns): connectivity block + now playing block, then rotation
 * lock / screen cast / torch / timer beside tall brightness and volume
 * sliders, then battery saver, Focus, calculator, camera, screen recording
 * and silent mode. Every button shows the real system state. Switches Android
 * reserves for itself (aeroplane, mobile data, Wi-Fi, Bluetooth, cast, battery
 * saver) open the system panel that owns them.
 */
@Composable
fun ControlCenter(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val music by IslandController.nowPlaying.collectAsState()

    var state by remember { mutableStateOf(QuickSettings.read(context)) }
    var canWrite by remember { mutableStateOf(QuickSettings.canWriteSettings(context)) }
    var brightness by remember { mutableFloatStateOf(QuickSettings.systemBrightness(context)) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            canWrite = QuickSettings.canWriteSettings(context)
            if (canWrite) brightness = QuickSettings.systemBrightness(context)
            while (true) {
                state = QuickSettings.read(context)
                delay(1_000L)
            }
        }
    }

    fun refresh() {
        state = QuickSettings.read(context)
    }

    Box(
        Modifier
            .fillMaxSize()
            // The home screen behind is blurred on Android 12+ (see HomeScreen);
            // older versions cannot blur, so they get a darker tint instead.
            .background(Color.Black.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.40f else 0.78f))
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
            ),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
        ) {
            val gap = 16.dp
            val cell = ((maxWidth - gap * 3) / 4).coerceAtMost(84.dp)
            val block = cell * 2 + gap

            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .width(cell * 4 + gap * 3)
                    // Taps between buttons should not close the panel.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleButton(R.drawable.ic_cc_add, "Settings", size = 30.dp) {
                        runCatching {
                            context.startActivity(
                                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        onDismiss()
                    }
                    Spacer(Modifier.weight(1f))
                    CircleButton(R.drawable.ic_cc_power, "Power menu", size = 30.dp) {
                        if (!DepthCaptureService.openPowerMenu()) {
                            needsAccessibility(context, "the power menu")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    ConnectivityBlock(block, state, context)
                    NowPlayingBlock(block, music)
                }

                Spacer(Modifier.height(gap))

                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            CircleButton(
                                icon = R.drawable.ic_cc_rotation_lock,
                                label = "Rotation lock",
                                size = cell,
                                background = if (state.rotationLocked) Color.White else null,
                                tint = if (state.rotationLocked) IosRed else Color.White,
                            ) {
                                QuickSettings.setRotationLocked(context, !state.rotationLocked)
                                refresh()
                            }
                            CircleButton(R.drawable.ic_cc_cast, "Screen mirroring", size = cell) {
                                QuickSettings.openCast(context)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            CircleButton(
                                icon = R.drawable.ic_cc_torch,
                                label = "Torch",
                                size = cell,
                                background = if (state.torch) Color.White else null,
                                tint = if (state.torch) Ink else Color.White,
                            ) {
                                if (QuickSettings.hasTorch(context)) {
                                    QuickSettings.toggleTorch(context)
                                    refresh()
                                } else {
                                    toast(context, "This phone has no flashlight")
                                }
                            }
                            CircleButton(R.drawable.ic_cc_timer, "5-minute timer", size = cell) {
                                IslandActions.startTimer(context, 5)
                                toast(context, "5-minute timer started")
                                onDismiss()
                            }
                        }
                    }

                    VerticalSlider(
                        value = brightness,
                        onValueChange = { value ->
                            brightness = value
                            if (!QuickSettings.setSystemBrightness(context, value)) {
                                applyWindowBrightness(context, value)
                            }
                        },
                        icon = R.drawable.ic_cc_brightness,
                        iconTint = SunYellow,
                        label = "Brightness",
                        width = cell,
                        height = block,
                    )

                    VerticalSlider(
                        value = state.volume.toFloat() / state.volumeMax.toFloat(),
                        onValueChange = { value ->
                            val volume = Math.round(value * state.volumeMax).coerceIn(0, state.volumeMax)
                            QuickSettings.setVolume(context, volume)
                            state = state.copy(volume = volume)
                        },
                        icon = R.drawable.ic_cc_volume,
                        iconTint = IosBlue,
                        label = "Volume",
                        width = cell,
                        height = block,
                    )
                }

                Spacer(Modifier.height(gap))

                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    CircleButton(
                        icon = R.drawable.ic_cc_battery_saver,
                        label = "Battery saver",
                        size = cell,
                        background = if (state.batterySaver) IosYellow else null,
                        tint = if (state.batterySaver) Ink else Color.White,
                    ) { QuickSettings.openBatterySaver(context) }
                    CircleButton(
                        icon = R.drawable.ic_cc_focus,
                        label = "Focus",
                        size = cell,
                        background = if (state.silent) Color.White else null,
                        tint = if (state.silent) IosPurple else Color.White,
                    ) {
                        QuickSettings.setSilent(context, !state.silent)
                        refresh()
                    }
                    CircleButton(R.drawable.ic_cc_calculator, "Calculator", size = cell) {
                        if (QuickSettings.openCalculator(context)) onDismiss()
                        else toast(context, "No calculator app found")
                    }
                    CircleButton(R.drawable.ic_cc_camera, "Camera", size = cell) {
                        runCatching {
                            context.startActivity(
                                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        onDismiss()
                    }
                }

                Spacer(Modifier.height(gap))

                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    CircleButton(
                        icon = R.drawable.ic_cc_record,
                        label = "Screen recording",
                        size = cell,
                        background = IosGreen.copy(alpha = 0.22f),
                    ) {
                        // There is no public API to start the system recorder; its
                        // tile lives in the system Quick Settings.
                        if (DepthCaptureService.openQuickSettings()) onDismiss()
                        else needsAccessibility(context, "the screen recorder")
                    }
                    CircleButton(
                        icon = R.drawable.ic_cc_silent,
                        label = "Silent mode",
                        size = cell,
                        background = if (state.ringerMuted) Color.White else null,
                        tint = if (state.ringerMuted) IosRed else Color.White,
                    ) {
                        QuickSettings.setRingerMuted(context, !state.ringerMuted)
                        refresh()
                    }
                }

                if (!canWrite) {
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = "Allow \u201cModify system settings\u201d so brightness and rotation lock work everywhere \u203A",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { QuickSettings.openWriteSettings(context) }
                            .padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Blocks                                                              */
/* ------------------------------------------------------------------ */

@Composable
private fun ConnectivityBlock(size: Dp, state: QuickSettings.State, context: Context) {
    val inner = size * 0.08f
    val button = (size - inner * 3) / 2
    Column(
        Modifier
            .size(size)
            .liquidGlass(RoundedCornerShape(size * 0.24f), fill = 0.07f, border = 0.42f, elevation = 8.dp)
            .padding(inner),
        verticalArrangement = Arrangement.spacedBy(inner),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(inner)) {
            CircleButton(
                icon = R.drawable.ic_cc_airplane,
                label = "Aeroplane mode",
                size = button,
                background = if (state.airplane) IosOrange else Color.White.copy(alpha = 0.10f),
                flat = true,
            ) { QuickSettings.openAirplane(context) }
            CircleButton(
                icon = R.drawable.ic_cc_cellular,
                label = "Mobile data",
                size = button,
                background = if (state.mobileData) IosGreen else Color.White.copy(alpha = 0.10f),
                flat = true,
            ) { QuickSettings.openMobileData(context) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(inner)) {
            CircleButton(
                icon = R.drawable.ic_cc_wifi,
                label = "Wi-Fi",
                size = button,
                background = if (state.wifi) IosBlue else Color.White.copy(alpha = 0.10f),
                flat = true,
            ) { QuickSettings.openInternet(context) }
            CircleButton(
                icon = R.drawable.ic_cc_bluetooth,
                label = "Bluetooth",
                size = button,
                background = if (state.bluetooth) IosBlue else Color.White.copy(alpha = 0.10f),
                flat = true,
            ) { QuickSettings.openBluetooth(context) }
        }
    }
}

@Composable
private fun NowPlayingBlock(size: Dp, music: IslandContent.Music?) {
    val enabled = music != null
    Column(
        Modifier
            .size(size)
            .liquidGlass(RoundedCornerShape(size * 0.24f), fill = 0.07f, border = 0.42f, elevation = 8.dp)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Box(
            Modifier
                .size(size * 0.30f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.12f)),
        ) {
            music?.artwork?.let { art ->
                Image(
                    bitmap = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = music?.title ?: "Not Playing",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (music != null && music.artist.isNotBlank()) {
            Text(
                text = music.artist,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tint = Color.White.copy(alpha = if (enabled) 0.95f else 0.35f)
            PlainIcon(R.drawable.ic_cc_previous, "Previous", tint, 26.dp, enabled) { MediaActions.previous() }
            PlainIcon(
                if (music?.playing == true) R.drawable.ic_cc_pause else R.drawable.ic_cc_play,
                if (music?.playing == true) "Pause" else "Play",
                tint,
                30.dp,
                enabled,
            ) { MediaActions.toggle() }
            PlainIcon(R.drawable.ic_cc_next, "Next", tint, 26.dp, enabled) { MediaActions.next() }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Controls                                                            */
/* ------------------------------------------------------------------ */

/**
 * Round Control Centre button. With no [background] it is a glass circle;
 * with one it is a solid circle (an "on" switch).
 */
@Composable
private fun CircleButton(
    @DrawableRes icon: Int,
    label: String,
    size: Dp,
    background: Color? = null,
    tint: Color = Color.White,
    flat: Boolean = false,
    onClick: () -> Unit,
) {
    val base = Modifier.size(size)
    val styled = when {
        background == null ->
            base.liquidGlass(CircleShape, fill = 0.07f, border = 0.42f, elevation = 6.dp)
        flat -> base.clip(CircleShape).background(background)
        else -> base
            .shadow(6.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(background)
    }
    Box(
        styled.clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

@Composable
private fun PlainIcon(
    @DrawableRes icon: Int,
    label: String,
    tint: Color,
    size: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = label,
        tint = tint,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

/** Tall iOS slider: white fill rises from the bottom; drag or tap to set. */
@Composable
private fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    @DrawableRes icon: Int,
    iconTint: Color,
    label: String,
    width: Dp,
    height: Dp,
) {
    val current by rememberUpdatedState(value)
    val onChange by rememberUpdatedState(onValueChange)
    val level = value.coerceIn(0f, 1f)

    Box(
        Modifier
            .size(width, height)
            .liquidGlass(RoundedCornerShape(width / 2), fill = 0.07f, border = 0.42f, elevation = 6.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onChange((1f - offset.y / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = current },
                    onVerticalDrag = { change, delta ->
                        change.consume()
                        dragged = (dragged - delta / size.height).coerceIn(0f, 1f)
                        onChange(dragged)
                    },
                )
            },
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(level)
                .background(Color.White.copy(alpha = 0.96f)),
        )
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            // Coloured on the white fill, white on the glass.
            tint = if (level > 0.2f) iconTint else Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = width * 0.26f)
                .size(width * 0.42f),
        )
    }
}

/* ------------------------------------------------------------------ */
/* Helpers                                                             */
/* ------------------------------------------------------------------ */

private fun toast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

private fun needsAccessibility(context: Context, what: String) {
    toast(context, "Turn on \u201cLiquid Glass lock screen depth\u201d in Accessibility to open $what from here")
    DepthCaptureService.openSettings(context)
}

private fun findActivity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** Fallback without "Modify system settings": brightness for this screen only. */
private fun applyWindowBrightness(context: Context, value: Float) {
    val activity = findActivity(context) ?: return
    val attributes = activity.window.attributes
    attributes.screenBrightness = value.coerceIn(0.02f, 1f)
    activity.window.attributes = attributes
}
