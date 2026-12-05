package com.liquidglass.suite.lockscreen

import android.app.AlarmManager
import androidx.lifecycle.repeatOnLifecycle
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R
import com.liquidglass.suite.ui.TabularDigits
import com.liquidglass.suite.ui.glass
import com.liquidglass.suite.ui.rememberStatusSnapshot
import com.liquidglass.suite.weather.Sky
import com.liquidglass.suite.weather.SunCalc
import com.liquidglass.suite.weather.WeatherCodes
import com.liquidglass.suite.weather.WeatherRepo
import com.liquidglass.suite.weather.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Slot = 72.dp
private val Gap = 10.dp
private val WideWidth = Slot * 2 + Gap
private val WideCorner = 24.dp

/** Live values the widgets show. */
data class WidgetData(
    val batteryPercent: Int = 0,
    val charging: Boolean = false,
    val weather: WeatherSnapshot? = null,
    val fahrenheit: Boolean = false,
    val alarm: Long? = null,
    val devices: List<BtDevice> = emptyList(),
    val sun: Pair<Long, Boolean>? = null,
    val worldZone: String = "Europe/London",
    val event: UpcomingEvent? = null,
    val now: Long = System.currentTimeMillis(),
)

/** Collects everything the chosen widgets need and refreshes it every minute. */
@Composable
fun rememberWidgetData(widgets: List<LockWidget>, weatherInDate: Boolean): WidgetData {
    val context = LocalContext.current
    val status = rememberStatusSnapshot()
    val weather by WeatherRepo.state.collectAsState()
    val place by WeatherRepo.place.collectAsState()
    val fahrenheit by LockStyle.fahrenheit.collectAsState()
    val zone by LockStyle.worldZone.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var devices by remember { mutableStateOf<List<BtDevice>>(emptyList()) }
    var event by remember { mutableStateOf<UpcomingEvent?>(null) }
    var alarm by remember { mutableStateOf<Long?>(null) }
    val wantsWeather = weatherInDate || widgets.any { it.needsWeather }
    val wantsPlace = wantsWeather || LockWidget.Sun in widgets

    // Only refreshes while the lock screen is on screen (battery).
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(widgets, wantsWeather, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                alarm = nextAlarm(context)
                if (LockWidget.Devices in widgets || LockWidget.Batteries in widgets) {
                    devices = withContext(Dispatchers.IO) { LockData.bluetoothDevices(context) }
                }
                if (LockWidget.UpNext in widgets) {
                    event = withContext(Dispatchers.IO) { LockData.nextEvent(context) }
                }
                if (wantsPlace) runCatching { WeatherRepo.refresh(context, wantWeather = wantsWeather) }
                delay(60_000L)
            }
        }
    }

    val sun = remember(place, now / 600_000L) {
        place?.let { (lat, lon) ->
            SunCalc.next(now, LocalDate.now().toEpochDay(), lat, lon)
        }
    }
    return WidgetData(
        batteryPercent = status.batteryPercent,
        charging = status.charging,
        weather = weather,
        fahrenheit = fahrenheit,
        alarm = alarm,
        devices = devices,
        sun = sun,
        worldZone = zone,
        event = event,
        now = now,
    )
}

private fun nextAlarm(context: Context): Long? = runCatching {
    context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
}.getOrNull()

/**
 * The widget row under the clock. In edit mode (settings preview) widgets can be
 * dragged; the selected one gets a white outline.
 */
@Composable
fun WidgetRow(
    widgets: List<LockWidget>,
    data: WidgetData,
    offsets: Map<LockWidget, Pair<Int, Int>>,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
    selected: LockWidget? = null,
    onSelect: (LockWidget) -> Unit = {},
    onMoved: (LockWidget, Int, Int) -> Unit = { _, _, _ -> },
) {
    if (widgets.isEmpty()) return
    val density = LocalDensity.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Gap)) {
        widgets.forEach { widget ->
            val saved = offsets[widget] ?: (0 to 0)
            var live by remember(widget) { mutableStateOf(Offset.Zero) }
            val moved by rememberUpdatedState(onMoved)
            val select by rememberUpdatedState(onSelect)
            val dragModifier = if (editable) {
                Modifier.pointerInput(widget) {
                    detectDragGestures(
                        onDragStart = { select(widget) },
                        onDragEnd = {
                            val dx = with(density) { live.x.toDp().value }.roundToInt()
                            val dy = with(density) { live.y.toDp().value }.roundToInt()
                            live = Offset.Zero
                            if (dx != 0 || dy != 0) moved(widget, dx, dy)
                        },
                        onDragCancel = { live = Offset.Zero },
                        onDrag = { change, amount ->
                            change.consume()
                            live += amount
                        },
                    )
                }
            } else {
                Modifier
            }
            val outline = if (editable && widget == selected) {
                Modifier.border(
                    2.dp,
                    Color.White,
                    if (widget.wide) RoundedCornerShape(WideCorner + 3.dp) else CircleShape,
                ).padding(3.dp)
            } else {
                Modifier
            }
            Box(
                Modifier
                    .offset(
                        x = saved.first.dp + with(density) { live.x.toDp() },
                        y = saved.second.dp + with(density) { live.y.toDp() },
                    )
                    .then(dragModifier)
                    .then(outline),
            ) {
                WidgetTile(widget, data)
            }
        }
    }
}

@Composable
fun WidgetTile(widget: LockWidget, data: WidgetData) {
    if (widget.wide) {
        Box(
            Modifier
                .width(WideWidth)
                .height(Slot)
                .glass(corner = WideCorner, tint = Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            when (widget) {
                LockWidget.UpNext -> UpNextTile(data)
                LockWidget.Forecast -> ForecastTile(data)
                LockWidget.Batteries -> BatteriesTile(data)
                else -> Unit
            }
        }
    } else {
        Box(
            Modifier
                .size(Slot)
                .glass(circle = true, tint = Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            when (widget) {
                LockWidget.Battery -> BatteryTile(data)
                LockWidget.Weather -> WeatherTile(data)
                LockWidget.Date -> DateTile(data)
                LockWidget.Alarm -> AlarmTile(data)
                LockWidget.Devices -> DevicesTile(data)
                LockWidget.Sun -> SunTile(data)
                LockWidget.WorldClock -> WorldClockTile(data)
                else -> Unit
            }
        }
    }
}

/* ---------------- Round tiles ---------------- */

@Composable
private fun BatteryTile(data: WidgetData) {
    Ring(data.batteryPercent / 100f, 58.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (data.charging) {
                Icon(painterResource(R.drawable.ic_cc_bolt), null, tint = Color.White, modifier = Modifier.size(14.dp))
            } else {
                PhoneGlyph(Modifier.size(width = 9.dp, height = 14.dp))
            }
            Spacer(Modifier.height(2.dp))
            SmallValue("${data.batteryPercent}%")
        }
    }
}

@Composable
private fun WeatherTile(data: WidgetData) {
    val weather = data.weather
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        WeatherGlyph(weather?.sky ?: Sky.PartlyCloudy, weather?.isDay ?: true, 26.dp)
        Spacer(Modifier.height(2.dp))
        Text(
            text = weather?.let { WeatherCodes.degrees(it.temperatureC, data.fahrenheit) } ?: "--\u00b0",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            style = TabularDigits,
        )
    }
}

@Composable
private fun DateTile(data: WidgetData) {
    val date = Instant.ofEpochMilli(data.now).atZone(ZoneId.systemDefault())
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = date.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())).uppercase(Locale.getDefault()),
            color = Color(0xFFFF6B6B),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = date.dayOfMonth.toString(),
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 28.sp,
            style = TabularDigits,
        )
    }
}

@Composable
private fun AlarmTile(data: WidgetData) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(painterResource(R.drawable.ic_cc_alarm), null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        SmallValue(data.alarm?.let { clock(it) } ?: "Off")
    }
}

@Composable
private fun DevicesTile(data: WidgetData) {
    val device = data.devices.firstOrNull()
    Ring(device?.let { it.percent / 100f } ?: 0f, 58.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DeviceGlyph(device?.kind ?: BtDevice.Kind.Headphones, 15.dp)
            Spacer(Modifier.height(2.dp))
            SmallValue(device?.let { "${it.percent}%" } ?: "\u2013")
        }
    }
}

@Composable
private fun SunTile(data: WidgetData) {
    val sun = data.sun
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SunGlyph(rising = sun?.second ?: true, size = 24.dp)
        Spacer(Modifier.height(3.dp))
        SmallValue(sun?.let { clock(it.first) } ?: "--:--")
    }
}

@Composable
private fun WorldClockTile(data: WidgetData) {
    val zone = remember(data.worldZone) { runCatching { ZoneId.of(data.worldZone) }.getOrDefault(ZoneId.of("UTC")) }
    val time = Instant.ofEpochMilli(data.now).atZone(zone)
    val city = cityLabel(data.worldZone)
    Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            for (i in 0 until 12) {
                val angle = Math.toRadians(i * 30.0)
                val outer = radius * 0.92f
                val inner = radius * if (i % 3 == 0) 0.76f else 0.84f
                drawLine(
                    Color.White.copy(alpha = if (i % 3 == 0) 0.9f else 0.45f),
                    Offset(center.x + (sin(angle) * inner).toFloat(), center.y - (cos(angle) * inner).toFloat()),
                    Offset(center.x + (sin(angle) * outer).toFloat(), center.y - (cos(angle) * outer).toFloat()),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val minuteAngle = time.minute * 6f
            val hourAngle = (time.hour % 12) * 30f + time.minute * 0.5f
            hand(center, radius * 0.5f, hourAngle, 2.6.dp.toPx())
            hand(center, radius * 0.74f, minuteAngle, 1.8.dp.toPx())
            drawCircle(Color(0xFFFF9F0A), 2.2.dp.toPx(), center)
        }
        Text(
            city,
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
        )
    }
}

private fun DrawScope.hand(center: Offset, length: Float, degrees: Float, width: Float) {
    rotate(degrees, center) {
        drawLine(Color.White, center, Offset(center.x, center.y - length), strokeWidth = width, cap = StrokeCap.Round)
    }
}

/* ---------------- Wide tiles ---------------- */

@Composable
private fun UpNextTile(data: WidgetData) {
    val event = data.event
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
        Text(
            "UP NEXT",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            event?.title ?: "No events",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            when {
                event == null -> "Nothing in the next 24 h"
                event.allDay -> "All day"
                else -> "${clock(event.begin)} \u2013 ${clock(event.end)}"
            },
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
            maxLines = 1,
            style = TabularDigits,
        )
    }
}

@Composable
private fun ForecastTile(data: WidgetData) {
    val weather = data.weather
    Row(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                weather?.city?.ifEmpty { null } ?: "Weather",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                weather?.let { WeatherCodes.degrees(it.temperatureC, data.fahrenheit) } ?: "--\u00b0",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 28.sp,
                style = TabularDigits,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            WeatherGlyph(weather?.sky ?: Sky.PartlyCloudy, weather?.isDay ?: true, 22.dp)
            Spacer(Modifier.height(4.dp))
            Text(
                weather?.let {
                    "H:${WeatherCodes.degrees(it.highC, data.fahrenheit)} L:${WeatherCodes.degrees(it.lowC, data.fahrenheit)}"
                } ?: "H:-- L:--",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TabularDigits,
            )
        }
    }
}

@Composable
private fun BatteriesTile(data: WidgetData) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(data.batteryPercent / 100f, 40.dp, label = "${data.batteryPercent}%") {
            if (data.charging) {
                Icon(painterResource(R.drawable.ic_cc_bolt), null, tint = Color.White, modifier = Modifier.size(13.dp))
            } else {
                PhoneGlyph(Modifier.size(width = 8.dp, height = 13.dp))
            }
        }
        data.devices.take(2).forEach { device ->
            Ring(device.percent / 100f, 40.dp, label = "${device.percent}%") {
                DeviceGlyph(device.kind, 14.dp)
            }
        }
    }
}

/* ---------------- Pieces ---------------- */

@Composable
private fun SmallValue(text: String) {
    Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = TabularDigits, maxLines = 1)
}

/** Progress ring with content inside, and an optional label underneath. */
@Composable
private fun Ring(progress: Float, size: Dp, label: String? = null, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = (size.toPx() / 14f).coerceIn(2.5f, 5.dp.toPx())
                val inset = stroke / 2f
                val arc = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(Color.White.copy(alpha = 0.22f), -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                drawArc(
                    Color.White,
                    -90f,
                    360f * progress.coerceIn(0f, 1f),
                    false,
                    Offset(inset, inset),
                    arc,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            content()
        }
        if (label != null) {
            Spacer(Modifier.height(2.dp))
            Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, style = TabularDigits)
        }
    }
}

@Composable
private fun PhoneGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val stroke = 1.4.dp.toPx()
        drawRoundRect(
            Color.White,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            style = Stroke(stroke),
        )
        drawLine(
            Color.White,
            Offset(size.width * 0.35f, size.height - stroke * 2.4f),
            Offset(size.width * 0.65f, size.height - stroke * 2.4f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** Headphones or a watch, drawn with strokes. */
@Composable
fun DeviceGlyph(kind: BtDevice.Kind, size: Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = s * 0.12f
        when (kind) {
            BtDevice.Kind.Watch -> {
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(s * 0.22f, s * 0.2f),
                    size = Size(s * 0.56f, s * 0.6f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.16f),
                    style = Stroke(stroke),
                )
                drawLine(Color.White, Offset(s * 0.38f, 0f), Offset(s * 0.62f, 0f), stroke * 1.6f)
                drawLine(Color.White, Offset(s * 0.38f, s), Offset(s * 0.62f, s), stroke * 1.6f)
            }
            else -> {
                drawArc(
                    Color.White,
                    180f,
                    180f,
                    false,
                    Offset(s * 0.12f, s * 0.1f),
                    Size(s * 0.76f, s * 0.76f),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(s * 0.06f, s * 0.5f),
                    size = Size(s * 0.22f, s * 0.42f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.08f),
                )
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(s * 0.72f, s * 0.5f),
                    size = Size(s * 0.22f, s * 0.42f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.08f),
                )
            }
        }
    }
}

/** Sun over the horizon with an arrow up (sunrise) or down (sunset). */
@Composable
private fun SunGlyph(rising: Boolean, size: Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = s * 0.08f
        val horizon = s * 0.72f
        val center = Offset(s / 2f, horizon)
        drawArc(
            Color.White,
            180f,
            180f,
            true,
            Offset(center.x - s * 0.2f, center.y - s * 0.2f),
            Size(s * 0.4f, s * 0.4f),
        )
        for (i in 0..4) {
            val angle = Math.toRadians(180.0 + 22.5 + i * 33.75)
            drawLine(
                Color.White,
                Offset(center.x + (cos(angle) * s * 0.28f).toFloat(), center.y + (sin(angle) * s * 0.28f).toFloat()),
                Offset(center.x + (cos(angle) * s * 0.38f).toFloat(), center.y + (sin(angle) * s * 0.38f).toFloat()),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        drawLine(Color.White, Offset(s * 0.05f, horizon), Offset(s * 0.95f, horizon), stroke, StrokeCap.Round)
        val arrowTop = if (rising) s * 0.80f else s * 0.98f
        val arrowBottom = if (rising) s * 0.98f else s * 0.80f
        val path = Path().apply {
            moveTo(s / 2f - s * 0.09f, arrowBottom)
            lineTo(s / 2f, arrowTop)
            lineTo(s / 2f + s * 0.09f, arrowBottom)
        }
        drawPath(path, Color.White, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** Monochrome weather symbol, like the iOS lock-screen widgets. */
@Composable
fun WeatherGlyph(sky: Sky, isDay: Boolean, size: Dp, color: Color = Color.White) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        fun sun(center: Offset, radius: Float) {
            drawCircle(color, radius, center)
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                drawLine(
                    color,
                    Offset(center.x + (cos(angle) * radius * 1.45f).toFloat(), center.y + (sin(angle) * radius * 1.45f).toFloat()),
                    Offset(center.x + (cos(angle) * radius * 1.95f).toFloat(), center.y + (sin(angle) * radius * 1.95f).toFloat()),
                    strokeWidth = s * 0.07f,
                    cap = StrokeCap.Round,
                )
            }
        }
        fun moon(center: Offset, radius: Float) {
            val path = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(center, radius))
            }
            val cut = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(center.x + radius * 0.55f, center.y - radius * 0.35f), radius * 0.9f))
            }
            val crescent = Path().apply { op(path, cut, androidx.compose.ui.graphics.PathOperation.Difference) }
            drawPath(crescent, color)
        }
        fun cloud(top: Float, alpha: Float = 1f) {
            val c = color.copy(alpha = color.alpha * alpha)
            drawCircle(c, s * 0.17f, Offset(s * 0.34f, top + s * 0.2f))
            drawCircle(c, s * 0.22f, Offset(s * 0.56f, top + s * 0.14f))
            drawRoundRect(
                c,
                topLeft = Offset(s * 0.14f, top + s * 0.18f),
                size = Size(s * 0.72f, s * 0.22f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.11f),
            )
        }
        fun drops(top: Float, snow: Boolean) {
            for (i in 0..2) {
                val x = s * (0.32f + i * 0.18f)
                if (snow) {
                    drawCircle(color, s * 0.045f, Offset(x, top + s * 0.08f))
                } else {
                    drawLine(color, Offset(x, top), Offset(x - s * 0.06f, top + s * 0.18f), s * 0.07f, StrokeCap.Round)
                }
            }
        }
        when (sky) {
            Sky.Clear -> if (isDay) sun(Offset(s / 2f, s / 2f), s * 0.2f) else moon(Offset(s / 2f, s / 2f), s * 0.32f)
            Sky.PartlyCloudy -> {
                if (isDay) sun(Offset(s * 0.62f, s * 0.32f), s * 0.13f) else moon(Offset(s * 0.64f, s * 0.3f), s * 0.2f)
                cloud(s * 0.36f)
            }
            Sky.Cloudy -> {
                cloud(s * 0.16f, 0.55f)
                cloud(s * 0.34f)
            }
            Sky.Fog -> {
                cloud(s * 0.12f)
                for (i in 0..1) {
                    val y = s * (0.66f + i * 0.14f)
                    drawLine(color, Offset(s * 0.16f, y), Offset(s * 0.84f, y), s * 0.07f, StrokeCap.Round)
                }
            }
            Sky.Drizzle, Sky.Rain -> {
                cloud(s * 0.1f)
                drops(s * 0.66f, snow = false)
            }
            Sky.Snow -> {
                cloud(s * 0.1f)
                drops(s * 0.68f, snow = true)
            }
            Sky.Storm -> {
                cloud(s * 0.08f)
                val bolt = Path().apply {
                    moveTo(s * 0.54f, s * 0.56f)
                    lineTo(s * 0.4f, s * 0.78f)
                    lineTo(s * 0.52f, s * 0.78f)
                    lineTo(s * 0.44f, s * 0.98f)
                    lineTo(s * 0.64f, s * 0.7f)
                    lineTo(s * 0.52f, s * 0.7f)
                    close()
                }
                drawPath(bolt, color)
            }
        }
    }
}

private fun clock(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

/** "Europe/London" → "LON". */
fun cityLabel(zone: String): String =
    zone.substringAfterLast('/').replace('_', ' ').take(3).uppercase(Locale.getDefault())

/** Cities for the World Clock widget. */
val WorldCities = listOf(
    "London" to "Europe/London",
    "New York" to "America/New_York",
    "Los Angeles" to "America/Los_Angeles",
    "Toronto" to "America/Toronto",
    "S\u00e3o Paulo" to "America/Sao_Paulo",
    "Paris" to "Europe/Paris",
    "Berlin" to "Europe/Berlin",
    "Moscow" to "Europe/Moscow",
    "Dubai" to "Asia/Dubai",
    "Colombo" to "Asia/Colombo",
    "Delhi" to "Asia/Kolkata",
    "Singapore" to "Asia/Singapore",
    "Tokyo" to "Asia/Tokyo",
    "Seoul" to "Asia/Seoul",
    "Sydney" to "Australia/Sydney",
    "Auckland" to "Pacific/Auckland",
)
