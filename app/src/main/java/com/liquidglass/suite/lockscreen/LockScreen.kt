package com.liquidglass.suite.lockscreen

import android.app.Activity
import android.app.AlarmManager
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.dynamicbar.sources.NoticeStore
import com.liquidglass.suite.launcher.AppRepository
import com.liquidglass.suite.ui.IosStatusBar
import com.liquidglass.suite.ui.StatusSnapshot
import com.liquidglass.suite.ui.rememberStatusSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val AUTO_DISMISS_MS = 45_000L

private val ClockShadow = Shadow(Color.Black.copy(alpha = 0.28f), Offset(0f, 2f), 12f)

@Composable
fun LockScreenHost(onClose: () -> Unit) {
    val context = LocalContext.current
    val depth by LockPrefs.depth.collectAsState()
    val notices by NoticeStore.items.collectAsState()
    var layers by remember { mutableStateOf<WallpaperDepth.Layers?>(null) }
    // Honour "Notifications on lock screen" / "Sensitive content" and each
    // notification's visibility before anything is drawn over the keyguard.
    val policy = remember { LockPrivacy.policy(context) }
    val lockSafe = remember(notices, policy) { LockPrivacy.filter(notices, policy) }

    LaunchedEffect(depth) {
        layers = withContext(Dispatchers.IO) { WallpaperDepth.load(context, depth) }
    }

    // Never trap the user: if nobody touches it, step back to the real lock screen.
    LaunchedEffect(Unit) {
        delay(AUTO_DISMISS_MS)
        onClose()
    }

    LockScreen(
        layers = layers,
        notices = lockSafe.take(4),
        onClose = onClose,
    )
}

@Composable
private fun LockScreen(
    layers: WallpaperDepth.Layers?,
    notices: List<ActiveNotice>,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val snapshot = rememberStatusSnapshot()
    var drag by remember { mutableFloatStateOf(0f) }
    val pull by animateFloatAsState(
        targetValue = drag,
        animationSpec = spring(stiffness = 900f),
        label = "lockPull",
    )
    val threshold = with(LocalDensity.current) { 110.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = pull * 0.45f }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, delta ->
                        drag = (drag + delta).coerceAtMost(0f)
                    },
                    onDragEnd = {
                        if (drag < -threshold) onClose() else drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                )
            },
    ) {
        val background = layers?.background
        if (background != null) {
            Image(
                bitmap = background,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // No bitmap (still loading, or the wallpaper is unreadable on Android
        // 13+): the window is transparent, so the system wallpaper shows through.

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.32f),
                        0.42f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.62f),
                    )
                )
        )

        // Clock first: the subject layer is painted over it below.
        LockClock(time = snapshot.time)

        layers?.foreground?.let { person ->
            Image(
                bitmap = person,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            LockWidgets(snapshot)
            if (notices.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                notices.forEach { notice ->
                    LockNoticeCard(notice) { openNotice(context, notice, onClose) }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockCircleButton(Glyph.Flashlight) { toggleTorch(context) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .width(112.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.62f))
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(
                        text = "Swipe up",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                LockCircleButton(Glyph.Camera) { openCamera(context) }
            }
        }

        IosStatusBar(Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun LockClock(time: String) {
    val dateText = remember {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 46.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LockGlyph()
        Spacer(Modifier.height(18.dp))
        Text(
            text = dateText,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(shadow = ClockShadow),
        )
        Spacer(Modifier.height(2.dp))
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val clockSize = (maxWidth.value * 0.27f).coerceIn(58f, 100f).sp
            Text(
                text = time,
                color = Color.White,
                fontSize = clockSize,
                lineHeight = clockSize,
                fontWeight = FontWeight.Light,
                letterSpacing = (-2).sp,
                style = TextStyle(shadow = ClockShadow),
            )
        }
    }
}

@Composable
private fun LockGlyph() {
    Canvas(Modifier.size(20.dp, 26.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.14f, cap = StrokeCap.Round)
        drawArc(
            color = Color.White.copy(alpha = 0.92f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.2f, h * 0.04f),
            size = Size(w * 0.6f, h * 0.66f),
            style = stroke,
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.92f),
            topLeft = Offset(0f, h * 0.44f),
            size = Size(w, h * 0.54f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
        )
    }
}

@Composable
private fun LockWidgets(snapshot: StatusSnapshot) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassTile(Modifier.weight(1f)) {
            BatteryTile(snapshot)
        }
        GlassTile(Modifier.weight(1f)) {
            AlarmTile()
        }
    }
}

@Composable
private fun GlassTile(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .border(0.8.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content,
    )
}

@Composable
private fun BatteryTile(snapshot: StatusSnapshot) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(26.dp)) {
            val stroke = Stroke(width = size.minDimension * 0.13f, cap = StrokeCap.Round)
            drawArc(
                color = Color.White.copy(alpha = 0.28f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = if (snapshot.charging) Color(0xFF34C759) else Color.White,
                startAngle = -90f,
                sweepAngle = 360f * (snapshot.batteryPercent.coerceIn(0, 100) / 100f),
                useCenter = false,
                style = stroke,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "${snapshot.batteryPercent}%",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (snapshot.charging) "Charging" else "Battery",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun AlarmTile() {
    val context = LocalContext.current
    val next = remember {
        runCatching {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).nextAlarmClock
        }.getOrNull()
    }
    val label = remember(next) {
        next?.let {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it.triggerTime))
        } ?: "--:--"
    }
    Column {
        Text(
            text = label,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = if (next != null) "Alarm" else "No alarm",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun LockNoticeCard(notice: ActiveNotice, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .border(0.8.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.14f))
        ) {
            notice.icon?.let { icon ->
                Image(
                    bitmap = icon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = notice.app,
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = notice.title,
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (notice.body.isNotEmpty()) {
                Text(
                    text = notice.body,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private enum class Glyph { Flashlight, Camera }

@Composable
private fun LockCircleButton(glyph: Glyph, onClick: () -> Unit) {
    Box(
        Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.18f))
            .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val w = size.width
            val h = size.height
            when (glyph) {
                Glyph.Flashlight -> {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w * 0.28f, h * 0.04f),
                        size = Size(w * 0.44f, h * 0.24f),
                        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w * 0.37f, h * 0.28f),
                        size = Size(w * 0.26f, h * 0.16f),
                        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(w * 0.5f, h * 0.44f),
                        end = Offset(w * 0.5f, h * 0.94f),
                        strokeWidth = w * 0.16f,
                        cap = StrokeCap.Round,
                    )
                }

                Glyph.Camera -> {
                    drawCircle(
                        color = Color.White,
                        radius = w * 0.34f,
                        center = Offset(w * 0.5f, h * 0.56f),
                        style = Stroke(width = w * 0.10f),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = w * 0.14f,
                        center = Offset(w * 0.5f, h * 0.56f),
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w * 0.14f, h * 0.12f),
                        size = Size(w * 0.26f, h * 0.12f),
                        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                    )
                }
            }
        }
    }
}

private fun toggleTorch(context: Context) {
    if (!QuickSettings.hasTorch(context)) {
        Toast.makeText(context, "Flashlight is not available", Toast.LENGTH_SHORT).show()
        return
    }
    QuickSettings.toggleTorch(context)
}

/** Opens the camera that is allowed over the keyguard while locked, the normal one otherwise. */
private fun openCamera(context: Context) {
    val locked = isKeyguardLocked(context)
    val action = if (locked) {
        MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
    } else {
        MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
    }
    val opened = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!opened && locked) {
        runCatching {
            context.startActivity(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/**
 * Opening a notification needs the phone unlocked first, so ask the system to
 * dismiss the keyguard (PIN / fingerprint) and only then fire its action. If
 * the user backs out, the lock screen stays.
 */
private fun openNotice(context: Context, notice: ActiveNotice, onDone: () -> Unit) {
    val open = {
        val sent = runCatching { notice.contentIntent!!.send() }.isSuccess
        if (!sent) AppRepository.launchPackage(context, notice.packageName)
        onDone()
    }
    val activity = context.findActivity()
    val keyguard = context.getSystemService(KeyguardManager::class.java)
    if (activity == null || keyguard == null || !keyguard.isKeyguardLocked) {
        open()
        return
    }
    keyguard.requestDismissKeyguard(
        activity,
        object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = open()
        },
    )
}

private fun isKeyguardLocked(context: Context): Boolean =
    context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
