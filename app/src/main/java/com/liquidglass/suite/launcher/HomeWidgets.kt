package com.liquidglass.suite.launcher

import android.content.Context
import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.liquidglass.suite.R
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.dynamicbar.Artwork
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.lockscreen.BtDevice
import com.liquidglass.suite.lockscreen.DeviceGlyph
import com.liquidglass.suite.lockscreen.LockData
import com.liquidglass.suite.lockscreen.LockStyle
import com.liquidglass.suite.lockscreen.UpcomingEvent
import com.liquidglass.suite.lockscreen.WeatherGlyph
import com.liquidglass.suite.ui.glass
import com.liquidglass.suite.ui.rememberStatusSnapshot
import com.liquidglass.suite.weather.HourForecast
import com.liquidglass.suite.weather.Sky
import com.liquidglass.suite.weather.WeatherCodes
import com.liquidglass.suite.weather.WeatherRepo
import com.liquidglass.suite.weather.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val WidgetCorner = 24.dp
private val SoftWhite = Color.White.copy(alpha = 0.66f)
private val IosRed = Color(0xFFFF453A)
private val IosOrange = Color(0xFFFF9F0A)
private val IosGreen = Color(0xFF30D158)

/** Everything the home widgets show, refreshed every minute while the home screen is in front. */
data class HomeWidgetData(
    val weather: WeatherSnapshot? = null,
    val fahrenheit: Boolean = false,
    val hasLocation: Boolean = false,
    val music: IslandContent.Music? = null,
    val devices: List<BtDevice> = emptyList(),
    val hasBluetooth: Boolean = true,
    val event: UpcomingEvent? = null,
    val hasCalendar: Boolean = false,
)

@Composable
fun rememberHomeWidgetData(kinds: Set<WidgetKind>): HomeWidgetData {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    remember {
        WeatherRepo.init(context)
        LockStyle.init(context)
        true
    }
    val weather by WeatherRepo.state.collectAsState()
    val fahrenheit by LockStyle.fahrenheit.collectAsState()
    val music by IslandController.nowPlaying.collectAsState()
    var devices by remember { mutableStateOf<List<BtDevice>>(emptyList()) }
    var event by remember { mutableStateOf<UpcomingEvent?>(null) }
    var hasLocation by remember { mutableStateOf(WeatherRepo.hasLocationPermission(context)) }
    var hasCalendar by remember { mutableStateOf(LockData.hasCalendarPermission(context)) }
    var hasBluetooth by remember { mutableStateOf(LockData.hasBluetoothPermission(context)) }

    LaunchedEffect(lifecycleOwner, kinds) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                hasLocation = WeatherRepo.hasLocationPermission(context)
                hasCalendar = LockData.hasCalendarPermission(context)
                hasBluetooth = LockData.hasBluetoothPermission(context)
                if (WidgetKind.Batteries in kinds) {
                    devices = withContext(Dispatchers.IO) { LockData.bluetoothDevices(context) }
                }
                if (WidgetKind.Calendar in kinds || WidgetKind.UpNext in kinds) {
                    event = withContext(Dispatchers.IO) { LockData.nextEvent(context) }
                }
                if (WidgetKind.Weather in kinds && hasLocation) {
                    runCatching { WeatherRepo.refresh(context) }
                }
                delay(60_000L)
            }
        }
    }

    return HomeWidgetData(
        weather = weather,
        fahrenheit = fahrenheit,
        hasLocation = hasLocation,
        music = music,
        devices = devices,
        hasBluetooth = hasBluetooth,
        event = event,
        hasCalendar = hasCalendar,
    )
}

/** Wall-clock time that only ticks while the home screen is in front. */
@Composable
private fun rememberNow(periodMs: Long): Long {
    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner, periodMs) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(periodMs - now % periodMs + 5L)
            }
        }
    }
    return now
}

/** Name under the widget, like iOS. */
fun widgetLabel(kind: WidgetKind): String = when (kind) {
    WidgetKind.Music -> "Music"
    WidgetKind.UpNext -> "Calendar"
    else -> kind.title
}

/** One widget, filling the box it is given. */
@Composable
fun HomeWidgetView(widget: HomeWidget, data: HomeWidgetData, clear: Boolean, modifier: Modifier = Modifier) {
    val tint = when {
        clear -> Color.White.copy(alpha = 0.05f)
        widget.kind == WidgetKind.Weather -> Color(0xFF2F6FD6).copy(alpha = 0.42f)
        widget.kind == WidgetKind.Music -> Color(0xFF6B3FD0).copy(alpha = 0.45f)
        else -> Color(0xFF15171C).copy(alpha = 0.30f)
    }
    // iOS paints the Weather widget with the sky itself, not glass.
    val sky = if (widget.kind == WidgetKind.Weather && !clear) skyBrush(data.weather) else null
    WidgetSurface(tint, clear, modifier, sky) {
        when (widget.kind) {
            WidgetKind.Weather -> WeatherWidget(widget.size, data)
            WidgetKind.Music -> MusicWidget(widget.size, data.music)
            WidgetKind.Batteries -> BatteriesWidget(widget.size, data)
            WidgetKind.Clock -> ClockWidget(widget.size)
            WidgetKind.Calendar -> CalendarWidget(widget.size, data)
            WidgetKind.UpNext -> UpNextWidget(widget.size, data)
        }
    }
}

@Composable
private fun WidgetSurface(
    tint: Color,
    clear: Boolean,
    modifier: Modifier,
    fill: Brush? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(WidgetCorner)
    Box(
        if (fill != null) {
            modifier
                .fillMaxSize()
                .shadow(10.dp, shape, clip = false)
                .clip(shape)
                .background(fill)
                .padding(14.dp)
        } else {
            modifier
                .fillMaxSize()
                .glass(corner = WidgetCorner, tint = tint, clear = clear)
                .padding(14.dp)
        },
        content = content,
    )
}

/** The iOS Weather widget background: a sky gradient for the conditions and time of day. */
private fun skyBrush(weather: WeatherSnapshot?): Brush {
    val (top, bottom) = when {
        weather == null -> Color(0xFF2E6CC8) to Color(0xFF5A9BE6)
        !weather.isDay -> Color(0xFF0B1630) to Color(0xFF26355C)
        weather.sky == Sky.Clear || weather.sky == Sky.PartlyCloudy -> Color(0xFF2B79D6) to Color(0xFF64ADEE)
        weather.sky == Sky.Rain || weather.sky == Sky.Drizzle || weather.sky == Sky.Storm -> Color(0xFF34465A) to Color(0xFF627488)
        else -> Color(0xFF51698A) to Color(0xFF8399B3)
    }
    return Brush.verticalGradient(listOf(top, bottom))
}

/* ------------------------------------------------------------------ */
/* Weather                                                             */
/* ------------------------------------------------------------------ */

@Composable
private fun WeatherWidget(size: WidgetSize, data: HomeWidgetData) {
    val weather = data.weather
    if (weather == null) {
        // The iOS layout with dashes until the first forecast arrives.
        Column(Modifier.fillMaxSize()) {
            CityLine("My Location")
            Text("--\u00b0", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.weight(1f))
            if (size != WidgetSize.Small) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("Now", "+1", "+2", "+3", "+4", "+5").forEach { hour ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(hour, color = SoftWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            WeatherGlyph(Sky.PartlyCloudy, true, 18.dp, color = Color.White.copy(alpha = 0.55f))
                            Spacer(Modifier.height(4.dp))
                            Text("--\u00b0", color = SoftWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            } else {
                WeatherGlyph(Sky.PartlyCloudy, true, 20.dp)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                if (data.hasLocation) "Updating\u2026" else "Tap to allow location",
                color = SoftWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 15.sp,
            )
        }
        return
    }
    val f = data.fahrenheit
    when (size) {
        WidgetSize.Small -> Column(Modifier.fillMaxSize()) {
            CityLine(weather.city)
            Text(WeatherCodes.degrees(weather.temperatureC, f), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.weight(1f))
            WeatherGlyph(weather.sky, weather.isDay, 20.dp)
            Spacer(Modifier.height(3.dp))
            Text(weather.sky.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            HighLow(weather, f)
        }
        WidgetSize.Medium -> Column(Modifier.fillMaxSize()) {
            WeatherHeader(weather, f)
            Spacer(Modifier.weight(1f))
            HourlyRow(weather.hourly.take(6), f)
        }
        WidgetSize.Large -> Column(Modifier.fillMaxSize()) {
            WeatherHeader(weather, f)
            Spacer(Modifier.height(12.dp))
            HourlyRow(weather.hourly.take(6), f)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(Color.White.copy(alpha = 0.25f)))
            Spacer(Modifier.height(6.dp))
            val later = weather.hourly.drop(6).take(5)
            val low = weather.hourly.minOfOrNull { it.temperatureC } ?: weather.lowC
            val high = weather.hourly.maxOfOrNull { it.temperatureC } ?: weather.highC
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                later.forEach { hour -> HourBarRow(hour, low, high, f) }
            }
        }
    }
}

@Composable
private fun CityLine(city: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            city,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(3.dp))
        // Location arrow, like the iOS widget.
        Canvas(Modifier.size(9.dp)) {
            val s = this.size.minDimension
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(s, 0f)
                lineTo(0f, s * 0.45f)
                lineTo(s * 0.5f, s * 0.5f)
                lineTo(s * 0.55f, s)
                close()
            }
            drawPath(path, Color.White)
        }
    }
}

@Composable
private fun HighLow(weather: WeatherSnapshot, f: Boolean) {
    Text(
        "H:${WeatherCodes.degrees(weather.highC, f)} L:${WeatherCodes.degrees(weather.lowC, f)}",
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
    )
}

@Composable
private fun WeatherHeader(weather: WeatherSnapshot, f: Boolean) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            CityLine(weather.city)
            Text(WeatherCodes.degrees(weather.temperatureC, f), color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Light)
        }
        Column(horizontalAlignment = Alignment.End) {
            WeatherGlyph(weather.sky, weather.isDay, 20.dp)
            Spacer(Modifier.height(3.dp))
            Text(weather.sky.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            HighLow(weather, f)
        }
    }
}

@Composable
private fun HourlyRow(hours: List<HourForecast>, f: Boolean) {
    val context = LocalContext.current
    val h24 = remember { DateFormat.is24HourFormat(context) }
    if (hours.isEmpty()) {
        Text("Hourly forecast after the next update", color = SoftWhite, fontSize = 11.sp)
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        hours.forEachIndexed { index, hour ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (index == 0) "Now" else hourLabel(hour.hour, h24),
                    color = SoftWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                WeatherGlyph(hour.sky, hour.isDay, 18.dp)
                Spacer(Modifier.height(4.dp))
                Text(WeatherCodes.degrees(hour.temperatureC, f), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun HourBarRow(hour: HourForecast, low: Double, high: Double, f: Boolean) {
    val context = LocalContext.current
    val h24 = remember { DateFormat.is24HourFormat(context) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(hourLabel(hour.hour, h24), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(48.dp))
        WeatherGlyph(hour.sky, hour.isDay, 18.dp)
        Spacer(Modifier.width(10.dp))
        val span = (high - low).takeIf { it > 0.1 } ?: 1.0
        val fraction = ((hour.temperatureC - low) / span).toFloat().coerceIn(0f, 1f)
        Box(
            Modifier
                .weight(1f)
                .height(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.25f + 0.75f * fraction)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF7ED3FF), Color(0xFFFFC24B)))),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(WeatherCodes.degrees(hour.temperatureC, f), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

private fun hourLabel(hour: Int, h24: Boolean): String = when {
    h24 -> "%02d".format(Locale.US, hour)
    hour == 0 -> "12AM"
    hour < 12 -> "${hour}AM"
    hour == 12 -> "12PM"
    else -> "${hour - 12}PM"
}

/* ------------------------------------------------------------------ */
/* Music                                                               */
/* ------------------------------------------------------------------ */

@Composable
private fun MusicWidget(size: WidgetSize, music: IslandContent.Music?) {
    val context = LocalContext.current
    val title = music?.title ?: "Not Playing"
    val artist = music?.artist?.takeIf { it.isNotBlank() } ?: "Music"
    val playing = music?.playing == true
    val onPlay = {
        if (music != null) MediaActions.toggle() else openMusicApp(context)
    }
    when (size) {
        WidgetSize.Small -> Column(Modifier.fillMaxSize()) {
            Row {
                Artwork(music?.artwork, 50.dp, 12.dp)
                Spacer(Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_cc_waveform), null, tint = SoftWhite, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, color = SoftWhite, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(7.dp))
            PlayPill(playing, onPlay)
        }
        WidgetSize.Medium -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.fillMaxHeight().aspectRatio(1f)) {
                Artwork(music?.artwork, maxHeight, 16.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(artist, color = SoftWhite, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                if (music != null) {
                    MusicProgress(music)
                    Spacer(Modifier.height(6.dp))
                }
                MusicControls(playing, music != null, onPlay)
            }
        }
        WidgetSize.Large -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true)) {
                Artwork(music?.artwork, maxHeight, 18.dp)
            }
            Spacer(Modifier.height(10.dp))
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, color = SoftWhite, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (music != null) {
                Spacer(Modifier.height(8.dp))
                MusicProgress(music)
            }
            Spacer(Modifier.height(6.dp))
            MusicControls(playing, music != null, onPlay)
        }
    }
}

@Composable
private fun PlayPill(playing: Boolean, onClick: () -> Unit) {
    val label = if (playing) "Pause" else "Play"
    AccessibleTextButton(
        label = label,
        onClick = onClick,
        background = Color.White.copy(alpha = 0.22f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(if (playing) R.drawable.ic_cc_pause else R.drawable.ic_cc_play),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MusicControls(playing: Boolean, enabled: Boolean, onPlay: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        ControlGlyph(R.drawable.ic_cc_previous, 24.dp, enabled) { MediaActions.previous() }
        ControlGlyph(if (playing) R.drawable.ic_cc_pause else R.drawable.ic_cc_play, 30.dp, true, onPlay)
        ControlGlyph(R.drawable.ic_cc_next, 24.dp, enabled) { MediaActions.next() }
    }
}

@Composable
private fun ControlGlyph(icon: Int, size: Dp, enabled: Boolean, onClick: () -> Unit) {
    val label = when (icon) {
        R.drawable.ic_cc_previous -> "Previous"
        R.drawable.ic_cc_next -> "Next"
        R.drawable.ic_cc_pause -> "Pause"
        else -> "Play"
    }
    AccessibleIconButton(
        label = label,
        visualSize = size + 12.dp,
        enabled = enabled,
        onClick = onClick,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f),
            modifier = Modifier.size(size),
        )
    }
}

@Composable
private fun MusicProgress(music: IslandContent.Music) {
    if (music.durationMs <= 0) return
    rememberNow(1_000L)
    val position = if (music.playing && music.positionUpdatedAt > 0L) {
        music.positionMs + ((SystemClock.elapsedRealtime() - music.positionUpdatedAt) * music.speed).toLong()
    } else {
        music.positionMs
    }
    val fraction = (position.toFloat() / music.durationMs).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.22f)),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Color.White))
    }
}

private fun openMusicApp(context: Context) {
    val intent = android.content.Intent.makeMainSelectorActivity(
        android.content.Intent.ACTION_MAIN,
        android.content.Intent.CATEGORY_APP_MUSIC,
    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/* ------------------------------------------------------------------ */
/* Batteries                                                           */
/* ------------------------------------------------------------------ */

private data class Charge(val name: String, val percent: Int, val charging: Boolean, val kind: BtDevice.Kind?)

@Composable
private fun BatteriesWidget(size: WidgetSize, data: HomeWidgetData) {
    val status = rememberStatusSnapshot()
    val all = listOf(Charge("This phone", status.batteryPercent, status.charging, null)) +
        data.devices.map { Charge(it.name, it.percent, false, it.kind) }
    when (size) {
        WidgetSize.Small -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            all.take(4).chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    pair.forEach { ChargeRing(it, 52.dp) }
                    if (pair.size == 1 && all.size > 1) Spacer(Modifier.size(52.dp))
                }
            }
        }
        WidgetSize.Medium -> Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            all.take(4).forEach { charge ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ChargeRing(charge, 58.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("${charge.percent}%", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        WidgetSize.Large -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            all.take(5).forEach { charge ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChargeRing(charge, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(charge.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(charge.percent / 100f)
                                    .clip(CircleShape)
                                    .background(chargeColor(charge.percent)),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("${charge.percent}%", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (!data.hasBluetooth) {
                Text("Tap to show Bluetooth devices", color = SoftWhite, fontSize = 11.sp)
            }
        }
    }
}

private fun chargeColor(percent: Int): Color = when {
    percent <= 20 -> IosRed
    else -> IosGreen
}

@Composable
private fun ChargeRing(charge: Charge, size: Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.09f
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(Color.White.copy(alpha = 0.18f), -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(
                chargeColor(charge.percent),
                -90f,
                360f * charge.percent.coerceIn(0, 100) / 100f,
                false,
                Offset(inset, inset),
                arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        val kind = charge.kind
        if (kind == null) {
            Canvas(Modifier.size(size * 0.36f)) {
                val s = this.size.minDimension
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(s * 0.26f, 0f),
                    size = Size(s * 0.48f, s),
                    cornerRadius = CornerRadius(s * 0.1f),
                    style = Stroke(s * 0.1f),
                )
            }
        } else {
            DeviceGlyph(kind, size * 0.38f)
        }
        if (charge.charging) {
            Icon(
                painterResource(R.drawable.ic_cc_bolt),
                null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).size(size * 0.28f),
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Clock                                                               */
/* ------------------------------------------------------------------ */

@Composable
private fun ClockWidget(size: WidgetSize) {
    val context = LocalContext.current
    val now = rememberNow(1_000L)
    val calendar = remember(now) { Calendar.getInstance().apply { timeInMillis = now } }
    when (size) {
        WidgetSize.Small -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AnalogFace(calendar, Modifier.fillMaxSize())
        }
        else -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            AnalogFace(calendar, Modifier.fillMaxHeight().aspectRatio(1f))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Local", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    DateFormat.getTimeFormat(context).format(calendar.time),
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Light,
                    maxLines = 1,
                )
                Text(
                    DateFormat.format("EEEE, d MMMM", calendar).toString(),
                    color = SoftWhite,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AnalogFace(calendar: Calendar, modifier: Modifier) {
    val hours = calendar.get(Calendar.HOUR) + calendar.get(Calendar.MINUTE) / 60f
    val minutes = calendar.get(Calendar.MINUTE) + calendar.get(Calendar.SECOND) / 60f
    val seconds = calendar.get(Calendar.SECOND).toFloat()
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().aspectRatio(1f)) {
            val r = this.size.minDimension / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(Color.Black.copy(alpha = 0.22f), r, c)
            for (i in 0 until 60) {
                val major = i % 5 == 0
                val angle = Math.toRadians(i * 6.0 - 90.0)
                val outer = r * 0.94f
                val inner = if (major) r * 0.80f else r * 0.88f
                drawLine(
                    Color.White.copy(alpha = if (major) 0.95f else 0.4f),
                    Offset(c.x + inner * cos(angle).toFloat(), c.y + inner * sin(angle).toFloat()),
                    Offset(c.x + outer * cos(angle).toFloat(), c.y + outer * sin(angle).toFloat()),
                    strokeWidth = if (major) r * 0.035f else r * 0.015f,
                    cap = StrokeCap.Round,
                )
            }
            hand(c, r * 0.48f, hours * 30f, r * 0.07f, Color.White)
            hand(c, r * 0.74f, minutes * 6f, r * 0.05f, Color.White)
            hand(c, r * 0.82f, seconds * 6f, r * 0.018f, IosOrange)
            drawCircle(IosOrange, r * 0.05f, c)
            drawCircle(Color.Black, r * 0.02f, c)
        }
    }
}

private fun DrawScope.hand(center: Offset, length: Float, degrees: Float, width: Float, color: Color) {
    val angle = Math.toRadians(degrees - 90.0)
    drawLine(
        color,
        center,
        Offset(center.x + length * cos(angle).toFloat(), center.y + length * sin(angle).toFloat()),
        strokeWidth = width,
        cap = StrokeCap.Round,
    )
}

/* ------------------------------------------------------------------ */
/* Calendar and Up Next                                                */
/* ------------------------------------------------------------------ */

@Composable
private fun CalendarWidget(size: WidgetSize, data: HomeWidgetData) {
    val now = rememberNow(60_000L)
    val calendar = remember(now / 60_000L) { Calendar.getInstance() }
    val weekday = DateFormat.format("EEEE", calendar).toString().uppercase(Locale.getDefault())
    val day = calendar.get(Calendar.DAY_OF_MONTH).toString()
    val dayBlock: @Composable () -> Unit = {
        Column {
            Text(weekday, color = IosRed, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(day, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light, lineHeight = 42.sp)
        }
    }
    when (size) {
        WidgetSize.Small -> Column(Modifier.fillMaxSize()) {
            dayBlock()
            Spacer(Modifier.weight(1f))
            EventLines(data, now, compact = true)
        }
        else -> Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                dayBlock()
                Spacer(Modifier.weight(1f))
                EventLines(data, now, compact = true)
            }
            Spacer(Modifier.width(12.dp))
            MiniMonth(calendar, Modifier.weight(1.1f).fillMaxHeight())
        }
    }
}

@Composable
private fun MiniMonth(today: Calendar, modifier: Modifier) {
    val first = (today.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
    val days = today.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDay = first.firstDayOfWeek
    val lead = (first.get(Calendar.DAY_OF_WEEK) - firstDay + 7) % 7
    val cells = List(lead) { 0 } + (1..days).toList()
    val rows = cells.chunked(7)
    val names = (0 until 7).map { i ->
        val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, (firstDay - 1 + i) % 7 + 1) }
        DateFormat.format("EEE", c).toString().take(1)
    }
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Text(
            DateFormat.format("MMMM", today).toString().uppercase(Locale.getDefault()),
            color = IosRed,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
        Row(Modifier.fillMaxWidth()) {
            names.forEach { Text(it, color = SoftWhite, fontSize = 8.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        rows.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val d = week.getOrNull(i) ?: 0
                    val isToday = d == today.get(Calendar.DAY_OF_MONTH)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (d > 0) {
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(if (isToday) IosRed else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(d.toString(), color = Color.White, fontSize = 8.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventLines(data: HomeWidgetData, now: Long, compact: Boolean) {
    val context = LocalContext.current
    val event = data.event
    when {
        !data.hasCalendar -> Text("Tap to show your events", color = SoftWhite, fontSize = 12.sp, lineHeight = 15.sp)
        event == null -> Text("No more events today", color = SoftWhite, fontSize = 12.sp, lineHeight = 15.sp)
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(if (compact) 30.dp else 40.dp).clip(CircleShape).background(IosOrange))
            Spacer(Modifier.width(7.dp))
            Column {
                Text(event.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                Text(eventTime(context, event, now), color = SoftWhite, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun UpNextWidget(size: WidgetSize, data: HomeWidgetData) {
    val context = LocalContext.current
    val now = rememberNow(60_000L)
    val event = data.event
    Column(Modifier.fillMaxSize()) {
        Text("UP NEXT", color = IosOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        when {
            !data.hasCalendar -> Text("Tap to show your events", color = SoftWhite, fontSize = 13.sp)
            event == null -> {
                Text("No more events", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Enjoy the rest of your day", color = SoftWhite, fontSize = 12.sp)
            }
            else -> {
                Text(
                    event.title,
                    color = Color.White,
                    fontSize = if (size == WidgetSize.Small) 16.sp else 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(eventTime(context, event, now), color = SoftWhite, fontSize = 13.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        if (event != null && !event.allDay) {
            val minutes = ((event.begin - now) / 60_000L).toInt()
            val label = when {
                minutes <= 0 -> "Now"
                minutes < 60 -> "in $minutes min"
                else -> "in ${(minutes / 60f).roundToInt()} h"
            }
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun eventTime(context: Context, event: UpcomingEvent, now: Long): String {
    if (event.allDay) return "All day"
    val format = DateFormat.getTimeFormat(context)
    val start = format.format(java.util.Date(event.begin))
    val end = format.format(java.util.Date(event.end))
    val today = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_YEAR)
    val day = Calendar.getInstance().apply { timeInMillis = event.begin }.get(Calendar.DAY_OF_YEAR)
    val prefix = if (day != today) "Tomorrow " else ""
    return "$prefix$start \u2013 $end"
}
