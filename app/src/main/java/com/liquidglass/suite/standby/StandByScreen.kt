package com.liquidglass.suite.standby

import android.app.AlarmManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.lockscreen.WallpaperDepth
import com.liquidglass.suite.ui.StatusSnapshot
import com.liquidglass.suite.ui.liquidGlass
import com.liquidglass.suite.ui.rememberStatusSnapshot
import com.liquidglass.suite.weather.WeatherRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** StandBy clock colours (long press a clock to change it). */
internal val StandByColours = listOf(
    Color.White,
    Color(0xFFFF453A),
    Color(0xFFFF9F0A),
    Color(0xFFFFD60A),
    Color(0xFF30D158),
    Color(0xFF64D2FF),
    Color(0xFF0A84FF),
    Color(0xFFBF5AF2),
    Color(0xFFFF375F),
)

/** The iOS 27 StandBy clock faces. */
private enum class Face(val title: String, val defaultColour: Int) {
    Digital("Digital", 0),
    Analog("Analog", 2),
    Solar("Solar", 3),
    Floating("Floating", 5),
}

private val NightRed = Color(0xFFFF3B2F)

/**
 * iOS 27 StandBy, the iPhone Duo way. Swipe sideways between Widgets, the
 * Clock, Photos and Now Playing. On the clock, swipe up or down for another face
 * (Digital, Analog, Solar, Floating) and long press to change its colour.
 * In a dark room everything turns dim red (Night Mode). Tap to leave.
 */
@Composable
fun StandByScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val snapshot = rememberStatusSnapshot()
    val music = IslandController.content.collectAsState().value as? IslandContent.Music
    val nightOn by StandByPrefs.nightMode.collectAsState()
    val now = rememberNow()
    val dark = rememberDarkRoom(nightOn)
    val red by animateFloatAsState(if (dark) 1f else 0f, tween(1200), label = "night")
    LaunchedEffect(Unit) { WeatherRepo.init(context) }

    val pages = if (music != null) 4 else 3
    val savedView = StandByPrefs.view.collectAsState().value
    val pager = rememberPagerState(initialPage = savedView.coerceIn(0, pages - 1)) { pages }
    LaunchedEffect(pager.currentPage) { StandByPrefs.setView(pager.currentPage) }

    val face by StandByPrefs.face.collectAsState()
    val colours by StandByPrefs.colours.collectAsState()
    var colourHint by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(colourHint) {
        if (colourHint != null) {
            delay(1400)
            colourHint = null
        }
    }
    val onLongPress by rememberUpdatedState {
        if (pager.currentPage == 1) {
            val current = colours[face] ?: Face.entries[face].defaultColour
            val next = (current + 1) % StandByColours.size
            StandByPrefs.setColour(face, next)
            colourHint = "Colour ${next + 1} of ${StandByColours.size}"
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = 1f - 0.35f * red
            }
            .drawWithContent {
                drawContent()
                // Night Mode: multiply by red, so white turns red and black stays black.
                if (red > 0.01f) drawRect(lerp(Color.White, NightRed, red), blendMode = BlendMode.Multiply)
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClose() }, onLongPress = { onLongPress() })
            },
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> WidgetsView(snapshot, music, now)
                1 -> ClockView(now, face, colours)
                2 -> PhotoFrameView(now)
                else -> if (music != null) NowPlayingView(music) else Box(Modifier.fillMaxSize())
            }
        }

        // Page dots, like iOS.
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(pages) { index ->
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (index == pager.currentPage) 0.85f else 0.25f))
                )
            }
        }

        colourHint?.let { hint ->
            Text(
                hint,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Clock faces                                                          */
/* ------------------------------------------------------------------ */

@Composable
private fun ClockView(now: Long, face: Int, colours: Map<Int, Int>) {
    val faces = Face.entries
    val pager = rememberPagerState(initialPage = face.coerceIn(0, faces.size - 1)) { faces.size }
    LaunchedEffect(pager.currentPage) { StandByPrefs.setFace(pager.currentPage) }
    Box(Modifier.fillMaxSize()) {
        VerticalPager(pager, Modifier.fillMaxSize()) { page ->
            val kind = faces[page]
            val colour = StandByColours[(colours[page] ?: kind.defaultColour).coerceIn(0, StandByColours.size - 1)]
            when (kind) {
                Face.Digital -> DigitalFace(now, colour)
                Face.Analog -> AnalogFace(now, colour)
                Face.Solar -> SolarFace(now, colour)
                Face.Floating -> FloatingFace(now, colour)
            }
        }
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(faces.size) { index ->
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (index == pager.currentPage) 0.85f else 0.22f))
                )
            }
        }
    }
}

@Composable
private fun DigitalFace(now: Long, colour: Color) {
    val context = LocalContext.current
    val time = timeText(context, now)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val size = fitText(maxWidth * 0.30f, maxHeight * 0.62f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                dateText(now, "EEE d MMM").uppercase(Locale.getDefault()),
                color = colour.copy(alpha = 0.7f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
            )
            Text(
                time,
                color = colour,
                fontSize = size,
                lineHeight = size,
                fontWeight = FontWeight.Thin,
                letterSpacing = (-2).sp,
            )
        }
    }
}

@Composable
private fun FloatingFace(now: Long, colour: Color) {
    val context = LocalContext.current
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hour = if (android.text.format.DateFormat.is24HourFormat(context)) {
        cal.get(Calendar.HOUR_OF_DAY)
    } else {
        (cal.get(Calendar.HOUR) + 11) % 12 + 1
    }
    val minutes = String.format(Locale.getDefault(), "%02d", cal.get(Calendar.MINUTE))
    val deep = lerp(colour, Color.Black, 0.45f)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = fitText(maxWidth * 0.30f, maxHeight * 0.78f)
        val style = TextStyle(
            color = Color.White,
            fontSize = size,
            lineHeight = size,
            fontWeight = FontWeight.Black,
            letterSpacing = (-4).sp,
        )
        // Big bubbly numbers, the minutes floating over the hour, each
        // painted with its own colour fade.
        Text(
            hour.toString(),
            style = style,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = maxWidth * 0.10f)
                .offset(y = -maxHeight * 0.10f)
                .gradientText(Brush.verticalGradient(listOf(colour, deep))),
        )
        Text(
            minutes,
            style = style,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = maxWidth * 0.10f)
                .offset(y = maxHeight * 0.10f)
                .gradientText(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), colour))),
        )
    }
}

@Composable
private fun AnalogFace(now: Long, colour: Color) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val seconds = cal.get(Calendar.SECOND)
    val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
    val hours = cal.get(Calendar.HOUR) + minutes / 60f
    Box(Modifier.fillMaxSize().padding(18.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) {
            val r = size.minDimension / 2f
            val c = center
            drawCircle(Color.White.copy(alpha = 0.06f), r)
            for (i in 0 until 60) {
                val a = i * 6f
                val major = i % 5 == 0
                val inner = if (major) r * 0.84f else r * 0.90f
                drawLine(
                    color = if (major) colour else colour.copy(alpha = 0.4f),
                    start = polar(c, inner, a),
                    end = polar(c, r * 0.96f, a),
                    strokeWidth = if (major) r * 0.022f else r * 0.008f,
                    cap = StrokeCap.Round,
                )
            }
            hand(c, r * 0.50f, hours * 30f, r * 0.05f, colour)
            hand(c, r * 0.78f, minutes * 6f, r * 0.035f, colour)
            hand(c, r * 0.86f, seconds * 6f, r * 0.012f, Color(0xFFFF9F0A))
            drawCircle(Color(0xFFFF9F0A), r * 0.03f, c)
            drawCircle(Color.Black, r * 0.012f, c)
        }
    }
}

@Composable
private fun SolarFace(now: Long, colour: Color) {
    val context = LocalContext.current
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val dayFraction = (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f
    // A simple day: the sun rises at 6:00 and sets at 18:00.
    val sunUp = dayFraction in 0.25f..0.75f
    val sky = when {
        !sunUp -> listOf(Color(0xFF05070F), Color(0xFF0B1230))
        dayFraction < 0.33f || dayFraction > 0.67f -> listOf(Color(0xFF2B1B3D), Color(0xFFB0563A))
        else -> listOf(Color(0xFF0D4C8F), Color(0xFF3F8FD6))
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(sky))) {
        Canvas(Modifier.fillMaxSize()) {
            val horizon = size.height * 0.62f
            val amp = size.height * 0.34f
            val path = Path()
            val steps = 80
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val x = t * size.width
                // The sun's path across a whole day: highest at noon, lowest at midnight.
                val y = horizon - amp * sin((t - 0.25f) * 2f * PI.toFloat())
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, colour.copy(alpha = 0.35f), style = Stroke(width = 2.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, horizon), Offset(size.width, horizon), 1.dp.toPx())
            val sx = dayFraction * size.width
            val sy = horizon - amp * sin((dayFraction - 0.25f) * 2f * PI.toFloat())
            val sun = Offset(sx, sy)
            drawCircle(
                Brush.radialGradient(listOf(colour.copy(alpha = 0.55f), Color.Transparent), center = sun, radius = 70.dp.toPx()),
                70.dp.toPx(),
                sun,
            )
            drawCircle(if (sunUp) colour else colour.copy(alpha = 0.5f), 11.dp.toPx(), sun)
        }
        Column(Modifier.align(Alignment.TopStart).padding(start = 28.dp, top = 22.dp)) {
            Text(timeText(context, now), color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Light)
            Text(
                if (sunUp) "Sunset 18:00" else "Sunrise 06:00",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Widgets                                                              */
/* ------------------------------------------------------------------ */

@Composable
private fun WidgetsView(snapshot: StatusSnapshot, music: IslandContent.Music?, now: Long) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 22.dp)) {
        val wide = maxWidth > maxHeight
        val left: List<@Composable () -> Unit> = listOf(
            { MiniClock(now) },
            { CalendarWidget(now) },
            { WeatherWidget() },
        )
        val right: List<@Composable () -> Unit> = buildList<@Composable () -> Unit> {
            if (music != null) add { MusicWidget(music) }
            add { BatteryWidget(snapshot) }
            add { AlarmWidget() }
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                WidgetStack(left, Modifier.weight(1f).fillMaxHeight())
                WidgetStack(right, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                WidgetStack(left, Modifier.weight(1f).fillMaxWidth())
                WidgetStack(right, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** An iOS Smart Stack: swipe up or down to flip through its widgets. */
@Composable
private fun WidgetStack(widgets: List<@Composable () -> Unit>, modifier: Modifier) {
    val pager = rememberPagerState { widgets.size }
    Box(modifier.liquidGlass(RoundedCornerShape(30.dp), fill = 0.08f, border = 0.26f, elevation = 2.dp)) {
        VerticalPager(pager, Modifier.fillMaxSize()) { page ->
            Box(Modifier.fillMaxSize().padding(18.dp), contentAlignment = Alignment.Center) { widgets[page]() }
        }
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(widgets.size) { index ->
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (index == pager.currentPage) 0.8f else 0.2f))
                )
            }
        }
    }
}

@Composable
private fun MiniClock(now: Long) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val minutes = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
    val hours = cal.get(Calendar.HOUR) + minutes / 60f
    Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) {
        val r = size.minDimension / 2f
        drawCircle(Color.White, r)
        for (i in 0 until 12) {
            drawLine(Color.Black, polar(center, r * 0.80f, i * 30f), polar(center, r * 0.92f, i * 30f), r * 0.03f, StrokeCap.Round)
        }
        hand(center, r * 0.48f, hours * 30f, r * 0.07f, Color.Black)
        hand(center, r * 0.74f, minutes * 6f, r * 0.05f, Color.Black)
        hand(center, r * 0.80f, cal.get(Calendar.SECOND) * 6f, r * 0.018f, Color(0xFFFF9F0A))
        drawCircle(Color(0xFFFF9F0A), r * 0.045f)
    }
}

@Composable
private fun CalendarWidget(now: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            dateText(now, "EEEE").uppercase(Locale.getDefault()),
            color = Color(0xFFFF453A),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
        )
        Text(dateText(now, "d"), color = Color.White, fontSize = 84.sp, lineHeight = 88.sp, fontWeight = FontWeight.Light)
        Text(dateText(now, "MMMM yyyy"), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
    }
}

@Composable
private fun WeatherWidget() {
    val weather by WeatherRepo.state.collectAsState()
    val w = weather
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (w == null) {
            Text("--\u00B0", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
            Text("Weather shows after the home screen loads it", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        } else {
            Text(w.city, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("${w.temperatureC.toInt()}\u00B0", color = Color.White, fontSize = 72.sp, lineHeight = 76.sp, fontWeight = FontWeight.Light)
            Text(w.sky.label, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            Text(
                "H:${w.highC.toInt()}\u00B0  L:${w.lowC.toInt()}\u00B0",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun BatteryWidget(snapshot: StatusSnapshot) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(120.dp)) {
                val stroke = Stroke(width = size.minDimension * 0.09f, cap = StrokeCap.Round)
                drawArc(Color.White.copy(alpha = 0.18f), -90f, 360f, false, style = stroke)
                drawArc(
                    if (snapshot.charging) Color(0xFF30D158) else Color.White,
                    -90f,
                    360f * (snapshot.batteryPercent.coerceIn(0, 100) / 100f),
                    false,
                    style = stroke,
                )
            }
            Text("${snapshot.batteryPercent}%", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Text(if (snapshot.charging) "Charging" else "Battery", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
    }
}

@Composable
private fun AlarmWidget() {
    val context = LocalContext.current
    val next = remember {
        runCatching { (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).nextAlarmClock }.getOrNull()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("\u23F0  ALARM", color = Color(0xFFFF9F0A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Text(
            next?.let { timeText(context, it.triggerTime) } ?: "--:--",
            color = Color.White,
            fontSize = 60.sp,
            lineHeight = 64.sp,
            fontWeight = FontWeight.Light,
        )
        Text(
            next?.let { dateText(it.triggerTime, "EEEE") } ?: "No alarm set",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun MusicWidget(music: IslandContent.Music) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Artwork(music, 86.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(music.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(music.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Controls(music, 30.dp)
        }
    }
}

/* ------------------------------------------------------------------ */
/* Photo Frame                                                          */
/* ------------------------------------------------------------------ */

@Composable
private fun PhotoFrameView(now: Long) {
    val context = LocalContext.current
    val uris by StandByPrefs.photos.collectAsState()
    var frames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var fallbackWallpaper by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(uris) {
        val loaded = withContext(Dispatchers.IO) {
            uris.mapNotNull { raw -> decodeStandByUri(context, raw) }
        }
        frames = loaded
        if (loaded.isEmpty()) {
            fallbackWallpaper = withContext(Dispatchers.IO) {
                WallpaperDepth.homeWallpaper(context)?.asImageBitmap()
            }
        } else {
            fallbackWallpaper = null
        }
    }

    var index by remember(frames.size) { mutableIntStateOf(0) }
    LaunchedEffect(frames.size) {
        if (frames.size <= 1) return@LaunchedEffect
        while (true) {
            delay(10_000L)
            index = (index + 1) % frames.size
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            frames.isNotEmpty() -> {
                val safeIndex = index.coerceIn(0, frames.lastIndex)
                Crossfade(targetState = safeIndex, animationSpec = tween(900), label = "standbyPhoto") { i ->
                    Image(
                        bitmap = frames[i],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            fallbackWallpaper != null -> {
                Image(
                    bitmap = fallbackWallpaper!!,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0C1829), Color(0xFF1F1435), Color(0xFF0A0A0C)),
                            ),
                        ),
                )
                Text(
                    "Choose StandBy photos in Settings \u2192 Lock Screen",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        // Bottom scrim so the corner clock stays readable over bright photos.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(140.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
        )

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 28.dp, bottom = 26.dp),
        ) {
            Text(
                text = timeText(context, now),
                color = Color.White,
                fontSize = 48.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 50.sp,
            )
            Text(
                text = dateText(now, "EEEE, MMM d"),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        if (frames.size > 1) {
            Text(
                text = "${index + 1} / ${frames.size}",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = 30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

private fun decodeStandByUri(context: Context, raw: String): ImageBitmap? = runCatching {
    val uri = Uri.parse(raw)
    val resolver = context.contentResolver
    val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(resolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > 1600) {
                val ratio = longest.toFloat() / 1600f
                decoder.setTargetSampleSize(ratio.toInt().coerceAtLeast(1))
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        val sample = if (longest > 1600) (longest / 1600).coerceAtLeast(1) else 1
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
    bitmap?.asImageBitmap()
}.getOrNull()

/* ------------------------------------------------------------------ */
/* Now Playing                                                          */
/* ------------------------------------------------------------------ */

/** The playing song full screen, like a Live Activity in StandBy. */
@Composable
private fun NowPlayingView(music: IslandContent.Music) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(music.accent.copy(alpha = 0.45f), Color.Black), radius = 1400f)),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(28.dp)) {
            val art = minOf(maxHeight * 0.82f, maxWidth * 0.42f)
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Artwork(music, art)
                Spacer(Modifier.width(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(music.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(music.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(24.dp))
                    Controls(music, 44.dp)
                }
            }
        }
    }
}

@Composable
private fun Artwork(music: IslandContent.Music, size: Dp) {
    val art = music.artwork
    val shape = RoundedCornerShape(size * 0.14f)
    if (art != null) {
        Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(shape))
    } else {
        Box(
            Modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(music.accent, Color(0xFF1C1C1E)))),
            contentAlignment = Alignment.Center,
        ) {
            Text("\u266B", color = Color.White, fontSize = (size.value * 0.4f).sp)
        }
    }
}

@Composable
private fun Controls(music: IslandContent.Music, size: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(size * 0.9f)) {
        ControlButton("\u23EE", size) { MediaActions.previous() }
        ControlButton(if (music.playing) "\u23F8" else "\u25B6", size * 1.2f) { MediaActions.toggle() }
        ControlButton("\u23ED", size) { MediaActions.next() }
    }
}

@Composable
private fun ControlButton(glyph: String, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size * 1.3f)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = Color.White, fontSize = (size.value * 0.8f).sp)
    }
}

/* ------------------------------------------------------------------ */
/* Helpers                                                              */
/* ------------------------------------------------------------------ */

/** The current time, ticking once a second. */
@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L - now % 1000L)
        }
    }
    return now
}

/** True in a dark room (the light sensor), or at night when the phone has no sensor. */
@Composable
private fun rememberDarkRoom(enabled: Boolean): Boolean {
    val context = LocalContext.current
    var dark by remember { mutableStateOf(false) }
    DisposableEffect(enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = if (enabled) manager?.getDefaultSensor(Sensor.TYPE_LIGHT) else null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val lux = event.values.firstOrNull() ?: return
                // A little gap so it does not flicker at the edge.
                dark = if (dark) lux < 8f else lux < 3f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        when {
            !enabled -> dark = false
            sensor != null -> manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            else -> {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                dark = hour >= 22 || hour < 6
            }
        }
        onDispose { manager?.unregisterListener(listener) }
    }
    return dark
}

/** Paints white text with [brush] instead. */
private fun Modifier.gradientText(brush: Brush): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(brush, blendMode = BlendMode.SrcAtop)
    }

@Composable
private fun fitText(byWidth: Dp, byHeight: Dp) = with(LocalDensity.current) { minOf(byWidth, byHeight).toSp() }

private fun timeText(context: Context, millis: Long): String {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

private fun dateText(millis: Long, pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))

private fun polar(c: Offset, radius: Float, degrees: Float): Offset {
    val a = (degrees - 90f) * PI.toFloat() / 180f
    return Offset(c.x + radius * cos(a), c.y + radius * sin(a))
}

private fun DrawScope.hand(c: Offset, length: Float, degrees: Float, width: Float, color: Color) {
    drawLine(color, c, polar(c, length, degrees), width, StrokeCap.Round)
}
