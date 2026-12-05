package com.liquidglass.suite.lockscreen

import android.app.Activity
import android.app.AlarmManager
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.BatteryManager
import com.liquidglass.suite.ui.AppFont
import androidx.core.content.res.ResourcesCompat
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import android.graphics.Typeface
import android.graphics.Shader
import android.graphics.Rect
import android.graphics.Path
import android.graphics.Paint
import android.graphics.Matrix
import android.graphics.LinearGradient
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.dynamicbar.sources.NoticeStore
import com.liquidglass.suite.launcher.AppRepository
import com.liquidglass.suite.ui.StatusSnapshot
import com.liquidglass.suite.ui.TabularDigits
import com.liquidglass.suite.ui.liquidGlass
import com.liquidglass.suite.ui.rememberStatusSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val AUTO_DISMISS_MS = 45_000L

/** Time for the window to show the bare wallpaper before the depth screenshot. */
private const val CAPTURE_SETTLE_MS = 700L

private val TextShadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 10f)

/** Passing a TextStyle replaces the theme style, so it must carry the app font itself. */
private val ShadowedText = TextStyle(fontFamily = AppFont, shadow = TextShadow)

@Composable
fun LockScreenHost(onClose: () -> Unit) {
    val context = LocalContext.current
    val depth by LockPrefs.depth.collectAsState()
    val notices by NoticeStore.items.collectAsState()
    var layers by remember { mutableStateOf<WallpaperDepth.Layers?>(null) }
    var capturing by remember { mutableStateOf(false) }
    // Honour "Notifications on lock screen" / "Sensitive content" and each
    // notification's visibility before anything is drawn over the keyguard.
    val policy = remember { LockPrivacy.policy(context) }
    val lockSafe = remember(notices, policy) { LockPrivacy.filter(notices, policy) }

    LaunchedEffect(depth) {
        layers = null
        // 1. Android 8.1–12 with photo access: read the wallpaper directly.
        val direct = withContext(Dispatchers.IO) { WallpaperDepth.load(context, depth) }
        if (direct != null || !depth) {
            layers = direct
            return@LaunchedEffect
        }
        // 2. A cut-out saved from an earlier screenshot of this wallpaper.
        val cached = withContext(Dispatchers.IO) { WallpaperDepth.cachedCapture(context) }
        if (cached != null) {
            layers = cached
            return@LaunchedEffect
        }
        // 3. Take that screenshot now (accessibility service, Android 11+). Only
        // while locked, so the picture behind the window is the lock wallpaper.
        val lockWallpaperShowing = isKeyguardLocked(context) || WallpaperDepth.lockSharesHomeWallpaper(context)
        if (!DepthCaptureService.isRunning || !DepthCaptureService.canCapture || !lockWallpaperShowing) {
            return@LaunchedEffect
        }
        val activity = context.findActivity()
        val bars = activity?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        capturing = true
        bars?.hide(WindowInsetsCompat.Type.statusBars())
        delay(CAPTURE_SETTLE_MS)
        val shot = DepthCaptureService.captureScreen()
        bars?.show(WindowInsetsCompat.Type.statusBars())
        capturing = false
        if (shot != null) {
            layers = withContext(Dispatchers.Default) { WallpaperDepth.fromCapture(context, shot) }
        }
    }

    // Never trap the user: if nobody touches it, step back to the real lock screen.
    LaunchedEffect(Unit) {
        delay(AUTO_DISMISS_MS)
        onClose()
    }

    if (capturing) {
        // Draw nothing: the system paints the bare lock wallpaper for the screenshot.
        Box(Modifier.fillMaxSize())
        return
    }

    LockScreen(
        layers = layers,
        notices = lockSafe,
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
    val density = LocalDensity.current
    val snapshot = rememberStatusSnapshot()
    var drag by remember { mutableFloatStateOf(0f) }
    val pull by animateFloatAsState(
        targetValue = drag,
        animationSpec = spring(stiffness = 900f),
        label = "lockPull",
    )
    val threshold = with(density) { 110.dp.toPx() }
    var torchOn by remember { mutableStateOf(QuickSettings.read(context).torch) }
    // Where the clock ends, so the widgets can sit right under it (on top of the person).
    var clockBottom by remember { mutableStateOf(0.dp) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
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
        val screenHeight = maxHeight
        // Leave room for notifications when there are some.
        val clockHeight = screenHeight * (if (notices.isEmpty()) 0.40f else 0.33f)

        // Wallpaper read from storage (older Android). Otherwise the window is
        // transparent and the system draws the real wallpaper behind it.
        val background = layers?.background
        if (background != null) {
            Image(
                bitmap = background,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Soft shade at the bottom so notifications stay readable on bright photos.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.6f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.40f),
                    )
                )
        )

        // Lock glyph, date and the big glass clock. The person cut out of the
        // wallpaper is painted after this, so the clock sits behind them.
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationY = pull * 0.45f }
                .statusBarsPadding()
                .padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_cc_lock),
                contentDescription = "Locked",
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.height(14.dp))
            DateLine()
            Spacer(Modifier.height(8.dp))
            GlassClock(
                time = snapshot.time,
                modifier = Modifier
                    .fillMaxWidth(0.64f)
                    .height(clockHeight)
                    .onGloballyPositioned { coordinates ->
                        val bottom = coordinates.positionInRoot().y - pull * 0.45f + coordinates.size.height
                        clockBottom = with(density) { bottom.toDp() }
                    },
            )
        }

        val person = layers?.foreground
        if (person != null) {
            Image(
                bitmap = person,
                contentDescription = null,
                // A screenshot matches the screen pixel for pixel; a wallpaper
                // file is cropped the same way as the background above.
                contentScale = if (layers?.screenAligned == true) ContentScale.FillBounds else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Widgets just under the clock, over the person, like the Samsung / iOS lock screen.
        if (clockBottom > 0.dp) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationY = pull * 0.45f }
                    .padding(top = clockBottom + 22.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                WidgetRow(snapshot)
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = pull * 0.45f }
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (notices.isNotEmpty()) {
                NoticeStack(notices) { notice -> openNotice(context, notice, onClose) }
                Spacer(Modifier.height(22.dp))
            }
            if (snapshot.charging) {
                ChargingLine(snapshot)
                Spacer(Modifier.height(16.dp))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockCircleButton(R.drawable.ic_cc_torch, "Torch", active = torchOn) {
                    torchOn = toggleTorch(context)
                }
                LockCircleButton(R.drawable.ic_cc_camera, "Camera") { openCamera(context) }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Clock                                                               */
/* ------------------------------------------------------------------ */

@Composable
private fun DateLine() {
    val text = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
    }
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.95f),
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        style = ShadowedText,
    )
}

/**
 * The tall glass clock (like the iOS 26 / One UI 8 lock screen): narrow digits
 * stretched so their actual outlines fill the box, drawn as a translucent body
 * with a bevelled rim and a soft shadow so the wallpaper shows through.
 */
@Composable
private fun GlassClock(time: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val painter = remember {
        val typeface = runCatching { ResourcesCompat.getFont(context, R.font.oswald_medium) }.getOrNull()
        GlassClockPainter(typeface ?: Typeface.DEFAULT_BOLD)
    }
    Canvas(modifier) {
        drawIntoCanvas { canvas ->
            painter.draw(canvas.nativeCanvas, time, size.width, size.height, density)
        }
    }
}

/** Builds the stretched outline of the time once per change and paints the glass layers. */
private class GlassClockPainter(typeface: Typeface) {
    private val measure = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = 200f
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bevel = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bounds = Rect()
    private val outline = Path()
    private val matrix = Matrix()
    private var key = ""

    fun draw(canvas: android.graphics.Canvas, time: String, width: Float, height: Float, density: Float) {
        if (width <= 0f || height <= 0f || time.isEmpty()) return
        val newKey = "$time-$width-$height"
        if (newKey != key) {
            key = newKey
            rebuild(time, width, height, density)
        }
        if (outline.isEmpty) return

        // 1. Soft shadow under the digits.
        canvas.drawPath(outline, shadow)
        // 2. Translucent glass body.
        canvas.drawPath(outline, body)
        // 3. Bevel inside the edges: dark lower-right, light upper-left.
        canvas.save()
        canvas.clipPath(outline)
        canvas.translate(1.6f * density, 2.2f * density)
        bevel.color = android.graphics.Color.argb(110, 0, 0, 0)
        canvas.drawPath(outline, bevel)
        canvas.translate(-3.0f * density, -4.0f * density)
        bevel.color = android.graphics.Color.argb(90, 255, 255, 255)
        canvas.drawPath(outline, bevel)
        canvas.restore()
        // 4. Bright rim.
        canvas.drawPath(outline, rim)
    }

    private fun rebuild(time: String, width: Float, height: Float, density: Float) {
        outline.reset()
        measure.getTextBounds(time, 0, time.length, bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return

        val scaleY = height / bounds.height()
        // Stretch, but not so far that the curves turn into slabs.
        val scaleX = minOf(width / bounds.width(), scaleY / 1.2f).coerceAtLeast(scaleY / 3.6f)
        val drawnWidth = bounds.width() * scaleX
        measure.getTextPath(time, 0, time.length, -bounds.left.toFloat(), -bounds.top.toFloat(), outline)
        matrix.setScale(scaleX, scaleY)
        matrix.postTranslate((width - drawnWidth) / 2f, 0f)
        outline.transform(matrix)

        shadow.color = android.graphics.Color.argb(60, 0, 0, 0)
        shadow.setShadowLayer(18f * density, 0f, 5f * density, android.graphics.Color.argb(150, 0, 0, 0))
        body.shader = LinearGradient(
            0f, 0f, 0f, height,
            intArrayOf(
                android.graphics.Color.argb(62, 255, 255, 255),
                android.graphics.Color.argb(26, 255, 255, 255),
                android.graphics.Color.argb(46, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        bevel.strokeWidth = 3.2f * density
        rim.strokeWidth = 1.5f * density
        rim.shader = LinearGradient(
            0f, 0f, width, height,
            intArrayOf(
                android.graphics.Color.argb(245, 255, 255, 255),
                android.graphics.Color.argb(110, 255, 255, 255),
                android.graphics.Color.argb(190, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
}

/* ------------------------------------------------------------------ */
/* Widgets                                                             */
/* ------------------------------------------------------------------ */

@Composable
private fun WidgetRow(snapshot: StatusSnapshot) {
    val context = LocalContext.current
    val alarm = remember {
        runCatching {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).nextAlarmClock
        }.getOrNull()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RingWidget(
            progress = snapshot.batteryPercent / 100f,
            icon = if (snapshot.charging) R.drawable.ic_cc_bolt else null,
            label = "${snapshot.batteryPercent}%",
        )
        if (alarm != null) {
            val time = remember(alarm) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(alarm.triggerTime))
            }
            RingWidget(progress = null, icon = R.drawable.ic_cc_alarm, label = time)
        }
    }
}

/** Glass widget with a ring (or plain icon) above a short label, like the iOS battery widget. */
@Composable
private fun RingWidget(progress: Float?, @DrawableRes icon: Int?, label: String) {
    Column(
        Modifier
            .width(128.dp)
            .liquidGlass(RoundedCornerShape(22.dp), fill = 0.20f, border = 0.62f, elevation = 10.dp)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 3.4.dp.toPx()
                val inset = stroke / 2f
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = Color.White.copy(alpha = 0.22f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke),
                )
                if (progress != null) {
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            style = TabularDigits,
        )
    }
}

/** "⚡ 44%" and "45 m until full" under the notifications while charging. */
@Composable
private fun ChargingLine(snapshot: StatusSnapshot) {
    val context = LocalContext.current
    var remainingMs by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(snapshot.batteryPercent) {
        while (true) {
            remainingMs = chargeTimeRemaining(context)
            delay(60_000L)
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_cc_bolt),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "${snapshot.batteryPercent}%",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                style = ShadowedText,
            )
        }
        Text(
            text = chargeLabel(remainingMs, snapshot.batteryPercent),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            style = ShadowedText,
        )
    }
}

private fun chargeTimeRemaining(context: Context): Long {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return -1L
    val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return -1L
    return runCatching { battery.computeChargeTimeRemaining() }.getOrDefault(-1L)
}

private fun chargeLabel(remainingMs: Long, percent: Int): String {
    if (percent >= 100) return "Charged"
    if (remainingMs <= 0L) return "Charging"
    val minutes = (remainingMs / 60_000L).coerceAtLeast(1L)
    val hours = minutes / 60
    return if (hours > 0) "$hours h ${minutes % 60} m until full" else "$minutes m until full"
}

/* ------------------------------------------------------------------ */
/* Notifications                                                       */
/* ------------------------------------------------------------------ */

/**
 * The newest notification as a dark glass card with the rest stacked behind
 * it, like iOS. Tap the stack to fan it out; tap a card to open it.
 */
@Composable
private fun NoticeStack(notices: List<ActiveNotice>, onOpen: (ActiveNotice) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val sorted = remember(notices) { notices.sortedByDescending { it.postedAt } }

    AnimatedVisibility(visible = expanded, enter = fadeIn(), exit = fadeOut()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Show less",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable { expanded = false }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
            sorted.take(4).forEach { notice ->
                NoticeCard(notice) { onOpen(notice) }
            }
        }
    }

    if (!expanded) {
        val behind = (sorted.size - 1).coerceIn(0, 2)
        Box(Modifier.fillMaxWidth()) {
            // Cards waiting underneath: narrower and a little lower each.
            for (layer in behind downTo 1) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 9.dp * layer)
                        .padding(horizontal = 12.dp * layer)
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp)),
                )
            }
            NoticeCard(sorted.first()) {
                if (sorted.size > 1) expanded = true else onOpen(sorted.first())
            }
        }
        if (behind > 0) Spacer(Modifier.height(9.dp * behind))
    }
}

@Composable
private fun NoticeCard(notice: ActiveNotice, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF26262A).copy(alpha = 0.86f),
                    1f to Color(0xFF111113).copy(alpha = 0.86f),
                )
            )
            .border(
                0.8.dp,
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.45f),
                    1f to Color.White.copy(alpha = 0.12f),
                ),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            notice.icon?.let { icon ->
                Image(bitmap = icon, contentDescription = null, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = notice.app,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = ago(notice.postedAt),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                )
            }
            val line = listOf(notice.title, notice.body)
                .filter { it.isNotBlank() && it != notice.app }
                .joinToString(": ")
            if (line.isNotEmpty()) {
                Text(
                    text = line,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun ago(postedAt: Long): String {
    val minutes = ((System.currentTimeMillis() - postedAt) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 24 * 60 -> "${minutes / 60}h"
        else -> "${minutes / (24 * 60)}d"
    }
}

/* ------------------------------------------------------------------ */
/* Buttons and actions                                                 */
/* ------------------------------------------------------------------ */

@Composable
private fun LockCircleButton(
    @DrawableRes icon: Int,
    label: String,
    active: Boolean = false,
    size: Dp = 52.dp,
    onClick: () -> Unit,
) {
    val base = Modifier.size(size)
    val styled = if (active) {
        base.clip(CircleShape).background(Color.White)
    } else {
        base.liquidGlass(CircleShape, fill = 0.10f, border = 0.50f, elevation = 8.dp)
            .background(Color.Black.copy(alpha = 0.25f), CircleShape)
    }
    Box(styled.clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = if (active) Color(0xFF1C1C1E) else Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Returns the torch state after the tap. */
private fun toggleTorch(context: Context): Boolean {
    if (!QuickSettings.hasTorch(context)) {
        Toast.makeText(context, "Flashlight is not available", Toast.LENGTH_SHORT).show()
        return false
    }
    return QuickSettings.toggleTorch(context)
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
