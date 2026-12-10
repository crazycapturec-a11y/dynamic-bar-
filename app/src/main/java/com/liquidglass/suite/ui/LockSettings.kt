package com.liquidglass.suite.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.launcher.AppRepository
import com.liquidglass.suite.lockscreen.CardStyle
import com.liquidglass.suite.lockscreen.ClockMaterial
import com.liquidglass.suite.lockscreen.ClockShape
import com.liquidglass.suite.lockscreen.Clutter
import com.liquidglass.suite.lockscreen.ClutterItem
import com.liquidglass.suite.lockscreen.LockClock
import com.liquidglass.suite.lockscreen.LockData
import com.liquidglass.suite.lockscreen.LockLayout
import com.liquidglass.suite.lockscreen.LockPrefs
import com.liquidglass.suite.lockscreen.LockStyle
import com.liquidglass.suite.lockscreen.LockWallpapers
import com.liquidglass.suite.lockscreen.LockWidget
import com.liquidglass.suite.lockscreen.NoticeCard
import com.liquidglass.suite.lockscreen.WallpaperDepth
import com.liquidglass.suite.lockscreen.WidgetRow
import com.liquidglass.suite.lockscreen.WorldCities
import com.liquidglass.suite.lockscreen.cardColor
import com.liquidglass.suite.lockscreen.cardTextColor
import com.liquidglass.suite.lockscreen.rememberClockLook
import com.liquidglass.suite.lockscreen.rememberGlassWallpaper
import com.liquidglass.suite.lockscreen.rememberLockWidgets
import com.liquidglass.suite.lockscreen.rememberWidgetData
import com.liquidglass.suite.lockscreen.rememberWidgetOffsets
import com.liquidglass.suite.notify.AppRule
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.notify.SummaryMath
import com.liquidglass.suite.notify.SummaryScheduler
import com.liquidglass.suite.weather.WeatherRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.liquidglass.suite.lockscreen.ClockFont as LockFont

/* ================================================================== */
/* Shared pieces                                                       */
/* ================================================================== */

private val WeightNames = listOf("Thin", "Light", "Regular", "Medium", "Bold", "Heavy")

private fun percent(value: Float) = "${(value * 100).toInt()}%"

/** A row of colour dots; the selected one gets a white ring. */
@Composable
internal fun ColorDots(colors: List<Color>, selected: Int, onSelect: (Int) -> Unit) {
    GroupCard(padding = 14.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            colors.forEachIndexed { index, color ->
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .border(2.dp, if (index == selected) Color.White else Color.Transparent, CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable { onSelect(index) },
                )
            }
        }
    }
}

/** Horizontally scrolling choice chips. */
@Composable
internal fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, label ->
            val on = index == selected
            Text(
                label,
                color = if (on) Color(0xFF1C1C1E) else SetUi.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) Color.White else Color.White.copy(alpha = 0.10f))
                    .border(0.8.dp, SetUi.Rim, CircleShape)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** Small round button with a text glyph, used for the position arrows. */
@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(0.8.dp, SetUi.Rim, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = SetUi.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Runtime permissions a lock screen widget needs and does not have yet. */
internal fun missingPermissions(context: Context, widget: LockWidget?, weatherInDate: Boolean = false): List<String> {
    val out = mutableListOf<String>()
    if ((widget?.needsLocation == true || weatherInDate) && !WeatherRepo.hasLocationPermission(context)) {
        out += Manifest.permission.ACCESS_COARSE_LOCATION
    }
    if ((widget == LockWidget.Devices || widget == LockWidget.Batteries) &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !LockData.hasBluetoothPermission(context)
    ) {
        out += Manifest.permission.BLUETOOTH_CONNECT
    }
    if (widget == LockWidget.UpNext && !LockData.hasCalendarPermission(context)) {
        out += Manifest.permission.READ_CALENDAR
    }
    return out
}

/** Picks a picture for "Wallpaper for glass" and stores a copy. */
@Composable
internal fun rememberWallpaperPicker(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { GlassPrefs.importWallpaper(context, uri) }
                if (!ok) Toast.makeText(context, "Couldn\u2019t open that picture", Toast.LENGTH_SHORT).show()
            }
        }
    }
    return {
        runCatching {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}

/** Picks a photo, sets it as lock screen wallpaper, and extracts the depth cutout. */
@Composable
internal fun rememberDepthPhotoPicker(onDone: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            WallpaperDepth.ensureModelInstalled(context)
            val result = withContext(Dispatchers.IO) {
                val file = LockWallpapers.add(context, uri) ?: return@withContext null
                val applied = LockWallpapers.apply(context, file, alsoHome = false)
                if (!applied) return@withContext false
                WallpaperDepth.clearCapture(context)
                val layers = WallpaperDepth.fromFile(context, file)
                WallpaperDepth.bump()
                layers?.foreground != null
            }
            val msg = when (result) {
                null -> "Couldn\u2019t open that photo"
                true -> "Lock wallpaper & depth effect ready"
                false -> if (WallpaperDepth.diagnostics.value.state == WallpaperDepth.DepthState.ModelDownloading) {
                    "Downloading depth AI model \u2014 lock the phone in a moment"
                } else {
                    "Wallpaper applied, but no person or clear subject was detected"
                }
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onDone(result == true)
        }
    }
    return {
        runCatching {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}

@Composable
private fun WallpaperRow() {
    val context = LocalContext.current
    val version by GlassPrefs.wallpaperVersion.collectAsState()
    val has = remember(version) { GlassPrefs.hasWallpaper(context) }
    val pick = rememberWallpaperPicker()
    SetRow(
        "Wallpaper for glass",
        subtitle = if (has) "Glass shows this picture blurred behind it." else "Pick the same picture as your lock screen.",
        action = if (has) "Change" else "Choose",
        onClick = pick,
    )
    if (has) {
        RowGap()
        SetRow("Remove wallpaper", titleColor = SetUi.Danger, onClick = { GlassPrefs.clearWallpaper(context) })
    }
}

/* ================================================================== */
/* Clock & Widgets                                                     */
/* ================================================================== */

/** The Clock & Widgets page, with the preview pinned on top. */
@Composable
internal fun ClockWidgetsScreen(onBack: () -> Unit, ask: (List<String>) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    val widgets = rememberLockWidgets()
    val selected = widgets.firstOrNull { it.name == selectedName } ?: widgets.firstOrNull()

    SettingsPage(
        title = "Clock & Widgets",
        onBack = onBack,
        sticky = {
            LockPreview(
                showWidgets = tab == 1,
                selected = selected,
                onSelect = { selectedName = it.name },
            )
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("Clock", "Widgets"), tab, { tab = it })
        },
    ) {
        val custom by LockStyle.customClock.collectAsState()
        ToggleRow(
            title = if (com.liquidglass.suite.BuildConfig.PLAY_STORE) "Custom lock clock" else "iOS-style clock",
            subtitle = "Own clock, date and widgets. The Android clock is hidden behind it.",
            checked = custom,
            onCheckedChange = { LockStyle.setCustomClock(it) },
        )
        if (tab == 0) ClockTab() else WidgetsTab(selected, { selectedName = it.name }, ask)
    }
}

/** A small lock screen: wallpaper, date, clock, depth subject, and (on the Widgets tab) widgets. */
@Composable
private fun LockPreview(showWidgets: Boolean, selected: LockWidget?, onSelect: (LockWidget) -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val look = rememberClockLook()
    val size by LockStyle.size.collectAsState()
    val depth by LockPrefs.depth.collectAsState()
    val depthVersion by WallpaperDepth.version.collectAsState()
    val glassVersion by GlassPrefs.wallpaperVersion.collectAsState()
    val widgets = rememberLockWidgets()
    val offsets = rememberWidgetOffsets()
    val weatherInDate by LockStyle.weatherInDate.collectAsState()
    val data = rememberWidgetData(widgets, weatherInDate)
    val glassStyle = rememberGlassStyle()
    val glassWallpaper = rememberGlassWallpaper()
    var fallbackWallpaper by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(glassVersion, depthVersion) {
        fallbackWallpaper = if (glassWallpaper == null) {
            withContext(Dispatchers.IO) {
                WallpaperDepth.lockWallpaper(context) ?: WallpaperDepth.homeWallpaper(context)
            }
        } else {
            null
        }
    }
    val previewWallpaper = glassWallpaper ?: fallbackWallpaper
    var previewSubject by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(depth, previewWallpaper, glassVersion, depthVersion) {
        if (!depth || previewWallpaper == null) {
            previewSubject = null
            return@LaunchedEffect
        }
        WallpaperDepth.ensureModelInstalled(context)
        val tag = if (glassWallpaper != null) {
            "glass_$glassVersion"
        } else {
            "lock_${WallpaperDepth.lockWallpaperKey(context)}_$depthVersion"
        }
        previewSubject = withContext(Dispatchers.Default) {
            WallpaperDepth.previewLayers(context, previewWallpaper, tag).foreground
        }
    }
    val images = rememberBackdropImages(previewWallpaper, glassStyle.blur)
    val area = remember { BackdropArea() }
    val backdrop = remember(images) { images?.let { Backdrop(it, area) } }
    val date = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()) }
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val shape = RoundedCornerShape(28.dp)
    var clockColumnBottom by remember { mutableStateOf(0.dp) }

    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassStyle provides glassStyle) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(if (showWidgets) 300.dp else 250.dp)
                .clip(shape)
                .border(0.8.dp, SetUi.Rim, shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF3A4A6B), Color(0xFF6B4A7A), Color(0xFF243048)))),
        ) {
            val boxHeight = maxHeight
            if (previewWallpaper != null) {
                Image(
                    bitmap = remember(previewWallpaper) { previewWallpaper.asImageBitmap() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().backdropArea(area),
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .onGloballyPositioned { coordinates ->
                        clockColumnBottom = with(density) { coordinates.size.height.toDp() }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                LockClock(
                    time = time,
                    look = look,
                    modifier = Modifier
                        .fillMaxWidth(0.30f + 0.36f * size)
                        .height(boxHeight * (0.22f + 0.22f * size)),
                    onDigitDrag = if (look.shape == ClockShape.Spider) {
                        { index, fraction -> LockStyle.setDrop(index, look.drops[index] + fraction) }
                    } else {
                        null
                    },
                )
            }
            val person = previewSubject
            if (depth && person != null) {
                Image(
                    bitmap = person,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (showWidgets && widgets.isNotEmpty() && clockColumnBottom > 0.dp) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = clockColumnBottom + 8.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // Drawn at phone size and scaled down, so drags are measured in real dp.
                    Box(
                        Modifier.graphicsLayer {
                            scaleX = 0.66f
                            scaleY = 0.66f
                        },
                    ) {
                        WidgetRow(
                            widgets = widgets,
                            data = data,
                            offsets = offsets,
                            editable = true,
                            selected = selected,
                            onSelect = onSelect,
                            onMoved = { widget, dx, dy -> LockStyle.moveWidget(widget, dx, dy) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ClockTab() {
    val context = LocalContext.current
    val fontName by LockStyle.fontName.collectAsState()
    val weight by LockStyle.weight.collectAsState()
    val size by LockStyle.size.collectAsState()
    val shapeName by LockStyle.shapeName.collectAsState()
    val materialName by LockStyle.materialName.collectAsState()
    val colorIndex by LockStyle.colorIndex.collectAsState()
    val customHue by LockStyle.hue.collectAsState()
    val depth by LockPrefs.depth.collectAsState()
    val diagnostics by WallpaperDepth.diagnostics.collectAsState()
    val depthVersion by WallpaperDepth.version.collectAsState()
    val glassVersion by GlassPrefs.wallpaperVersion.collectAsState()
    val drops = LockStyle.drops.map { it.collectAsState().value }
    val confirmed by Clutter.confirmed.collectAsState()
    val scope = rememberCoroutineScope()
    val pickDepthPhoto = rememberDepthPhotoPicker()

    SectionHeader("Font")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LockFont.entries.forEach { font ->
            val on = font.name == fontName
            val family = remember(font) { FontFamily(Font(font.fontFor(0.6f))) }
            Column(
                Modifier
                    .weight(1f)
                    .setCard(RoundedCornerShape(20.dp))
                    .border(2.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(20.dp))
                    .clickable { LockStyle.setFont(font) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("12", color = SetUi.Text, fontSize = 34.sp, style = TextStyle(fontFamily = family))
                Text(font.label, color = SetUi.Dim, fontSize = 12.sp)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    IosSlider("Weight", weight, { LockStyle.setWeight(it) }, WeightNames[LockLayout.weightIndex(weight, WeightNames.size)])
    RowGap()
    IosSlider("Size", size, { LockStyle.setSize(it) }, percent(size))

    SectionHeader("Style")
    val spider = shapeName == ClockShape.Spider.name
    SegmentedCard(ClockShape.entries.map { it.label }, if (spider) 1 else 0) {
        LockStyle.setShape(ClockShape.entries[it])
    }
    if (spider) {
        listOf("Hour 1st", "Hour 2nd", "Minute 1st", "Minute 2nd").forEachIndexed { index, label ->
            RowGap()
            val drop = drops[index]
            // The slider shows how far the digit hangs, from its shortest to full length.
            val shown = (drop - LockLayout.MIN_DROP) / (1f - LockLayout.MIN_DROP)
            IosSlider(label, shown, { LockStyle.setDrop(index, LockLayout.MIN_DROP + it * (1f - LockLayout.MIN_DROP)) }, percent(drop))
        }
        RowGap()
        SetRow("Default preset", action = "Apply", onClick = { LockStyle.applySpiderPreset() })
        Footnote("You can also drag the digits up and down in the preview.")
    }

    SectionHeader("Material")
    SegmentedCard(ClockMaterial.entries.map { it.label }, ClockMaterial.entries.indexOfFirst { it.name == materialName }.coerceAtLeast(0)) {
        LockStyle.setMaterial(ClockMaterial.entries[it])
    }
    RowGap()
    WallpaperRow()
    RowGap()
    ToggleRow(
        title = "Depth effect",
        subtitle = "The person in your wallpaper stands in front of the clock.",
        checked = depth,
        onCheckedChange = { on ->
            LockPrefs.setDepth(on)
            if (on) WallpaperDepth.ensureModelInstalled(context)
        },
    )
    if (depth) {
        RowGap()
        SetRow(
            "Lock photo with depth",
            subtitle = "Sets your lock wallpaper and cuts out the subject directly.",
            action = "Choose",
            onClick = pickDepthPhoto,
        )
        val hasGlassWall = remember(glassVersion) { GlassPrefs.hasWallpaper(context) }
        val hasGalleryWall = remember(glassVersion, depthVersion) {
            LockWallpapers.currentFile(context) != null
        }
        if (hasGlassWall && !hasGalleryWall) {
            RowGap()
            SetRow(
                "Use glass wallpaper for depth",
                subtitle = "Applies your Wallpaper for glass to the lock screen so depth matches.",
                action = "Apply",
                onClick = {
                    scope.launch {
                        WallpaperDepth.ensureModelInstalled(context)
                        val hasSubject = withContext(Dispatchers.IO) {
                            val copied = LockWallpapers.addFile(context, GlassPrefs.wallpaperFile(context))
                                ?: return@withContext null
                            if (!LockWallpapers.apply(context, copied, alsoHome = false)) return@withContext false
                            WallpaperDepth.clearCapture(context)
                            val layers = WallpaperDepth.fromFile(context, copied)
                            WallpaperDepth.bump()
                            layers?.foreground != null
                        }
                        val msg = when (hasSubject) {
                            null -> "Couldn\u2019t apply wallpaper"
                            true -> "Lock wallpaper & depth effect ready"
                            false -> "Lock wallpaper applied, no clear subject detected"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                },
            )
        }
        if (diagnostics.state == WallpaperDepth.DepthState.ModelDownloading) {
            Footnote("Downloading the on-device depth AI model\u2026 keep internet on briefly.")
        }
    }

    SectionHeader("Color")
    ColorDots(LockStyle.Colors, if (customHue >= 0f) -1 else colorIndex) { LockStyle.setColor(it) }

    SectionHeader("System clock")
    val done = ClutterItem.Clock.name in confirmed
    SetRow(
        "Make the Android clock transparent",
        subtitle = ClutterItem.Clock.hint,
        action = if (done) "Done" else "Open",
        onClick = {
            Clutter.open(context, ClutterItem.Clock)
            Clutter.confirm(ClutterItem.Clock, true)
        },
    )
}

@Composable
private fun ColumnScope.WidgetsTab(selected: LockWidget?, onSelect: (LockWidget) -> Unit, ask: (List<String>) -> Unit) {
    val context = LocalContext.current
    val widgets = rememberLockWidgets()
    val weatherInDate by LockStyle.weatherInDate.collectAsState()
    val fahrenheit by LockStyle.fahrenheit.collectAsState()
    val zone by LockStyle.worldZone.collectAsState()

    SectionHeader("Widgets")
    ToggleRow(
        title = "Weather next to date",
        subtitle = "Doesn\u2019t take a widget slot.",
        checked = weatherInDate,
        onCheckedChange = { on ->
            LockStyle.setWeatherInDate(on)
            if (on) ask(missingPermissions(context, null, weatherInDate = true))
        },
    )
    LockWidget.entries.forEach { widget ->
        RowGap()
        ToggleRow(
            title = widget.title,
            subtitle = widget.subtitle,
            checked = widget in widgets,
            onCheckedChange = { on ->
                if (!LockStyle.setWidget(widget, on)) {
                    Toast.makeText(context, "No free slot. Turn another widget off first.", Toast.LENGTH_SHORT).show()
                } else if (on) {
                    onSelect(widget)
                    ask(missingPermissions(context, widget))
                }
            },
        )
    }
    Footnote(
        "4 slots: round widgets take one, wide ones take two. Free: ${LockLayout.freeSlots(widgets)}. " +
            "Weather uses the free Open-Meteo service with your rough location."
    )
    RowGap()
    ToggleRow("Fahrenheit", checked = fahrenheit, onCheckedChange = { LockStyle.setFahrenheit(it) })

    if (LockWidget.WorldClock in widgets) {
        SectionHeader("World Clock city")
        Chips(WorldCities.map { it.first }, WorldCities.indexOfFirst { it.second == zone }) {
            LockStyle.setWorldZone(WorldCities[it].second)
        }
    }

    if (widgets.isNotEmpty() && selected != null) {
        SectionHeader("Position")
        Chips(widgets.map { it.title }, widgets.indexOf(selected)) { onSelect(widgets[it]) }
        Spacer(Modifier.height(10.dp))
        GroupCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Horizontal", color = SetUi.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                StepButton("\u2039") { LockStyle.moveWidget(selected, -8, 0) }
                Spacer(Modifier.width(10.dp))
                StepButton("\u203A") { LockStyle.moveWidget(selected, 8, 0) }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vertical", color = SetUi.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                StepButton("\u02C4") { LockStyle.moveWidget(selected, 0, -8) }
                Spacer(Modifier.width(10.dp))
                StepButton("\u02C5") { LockStyle.moveWidget(selected, 0, 8) }
            }
        }
        RowGap()
        SetRow("Reset position", action = "Reset", onClick = { LockStyle.resetWidget(selected) })
        RowGap()
        SetRow("Put all back in a row", action = "Reset", onClick = { LockStyle.resetAllWidgets() })
        Footnote("Or drag a widget in the preview.")
    }
}

/* ================================================================== */
/* Hide System Clutter                                                 */
/* ================================================================== */

@Composable
internal fun ColumnScope.ClutterPage() {
    val context = LocalContext.current
    val confirmed by Clutter.confirmed.collectAsState()
    // The item whose Settings screen is open; asked about when the user comes back.
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var guided by rememberSaveable { mutableStateOf(false) }
    var returned by remember { mutableStateOf(false) }
    var resumes by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumes++
                if (pending != null) returned = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var headsUpHidden by remember { mutableStateOf(Clutter.headsUpHidden(context)) }
    LaunchedEffect(resumes) { headsUpHidden = Clutter.headsUpHidden(context) }

    fun openNext() {
        val next = ClutterItem.entries.firstOrNull { !Clutter.isHidden(context, it, Clutter.confirmed.value) }
        if (next == null) {
            guided = false
            pending = null
            Toast.makeText(context, "Everything is hidden", Toast.LENGTH_SHORT).show()
        } else {
            pending = next.name
            returned = false
            Clutter.open(context, next)
        }
    }

    val asking = ClutterItem.entries.firstOrNull { it.name == pending }
    if (asking != null && returned) {
        GroupCard(padding = 16.dp) {
            Text("Did you hide \u201c${asking.title}\u201d?", color = SetUi.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(asking.hint, color = SetUi.Dim, fontSize = 14.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Yes" to true, "Not yet" to false).forEach { (label, yes) ->
                    Text(
                        label,
                        color = if (yes) Color(0xFF1C1C1E) else SetUi.Text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (yes) Color.White else Color.White.copy(alpha = 0.12f))
                            .clickable {
                                Clutter.confirm(asking, yes)
                                returned = false
                                pending = null
                                if (guided && yes) openNext() else guided = false
                            }
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    SetRow(
        "Hide everything",
        subtitle = "Opens each Android setting in turn, with a hint for what to switch off.",
        action = "Start",
        onClick = {
            guided = true
            openNext()
        },
    )
    if (!com.liquidglass.suite.BuildConfig.PLAY_STORE) {
        RowGap()
        val canHeadsUp = Clutter.canHideHeadsUp(context)
        ToggleRow(
            title = "Hide heads-up notifications",
            subtitle = if (canHeadsUp) "The island shows them instead." else "Needs a one-time permission from a computer.",
            checked = headsUpHidden,
            onCheckedChange = { on ->
                if (canHeadsUp && Clutter.setHeadsUpHidden(context, on)) {
                    headsUpHidden = on
                } else {
                    Toast.makeText(context, "Grant the permission first (command below)", Toast.LENGTH_SHORT).show()
                }
            },
        )
        if (!canHeadsUp) {
            val clipboard = LocalClipboardManager.current
            val command = Clutter.adbCommand(context)
            SetRow(
                command,
                action = "Copy",
                onClick = {
                    clipboard.setText(AnnotatedString(command))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
    Footnote(
        "Android doesn\u2019t let apps switch these off themselves, so Lidox takes you to each " +
            "setting. Samsung\u2019s Now bar and lock clock can only be hidden there."
    )

    SectionHeader("Android lock screen")
    ClutterItem.entries.forEach { item ->
        val hidden = Clutter.isHidden(context, item, confirmed)
        SetRow(
            item.title,
            value = if (hidden) "Hidden" else "Check",
            chevron = true,
            onClick = {
                guided = false
                pending = item.name
                returned = false
                Clutter.open(context, item)
            },
        )
        RowGap()
    }
    SetRow("Start over", titleColor = SetUi.Dim, onClick = { Clutter.resetAll() })
}

/* ================================================================== */
/* Lock Screen: Notifications and Cards tabs                           */
/* ================================================================== */

@Composable
internal fun LockNotificationsTab(openFilter: () -> Unit) {
    val ios by NotifyPrefs.iosNotifications.collectAsState()
    val group by NotifyPrefs.groupByApp.collectAsState()
    val messengers by NotifyPrefs.messengersFirst.collectAsState()
    val hideText by NotifyPrefs.hideText.collectAsState()
    val player by NotifyPrefs.lockPlayer.collectAsState()
    val playerArt by NotifyPrefs.lockPlayerArt.collectAsState()
    val live by NotifyPrefs.liveActivities.collectAsState()
    val summary by NotifyPrefs.summary.collectAsState()

    val play = com.liquidglass.suite.BuildConfig.PLAY_STORE
    ToggleRow(
        title = if (play) "Grouped lock notifications" else "iOS-style notifications",
        subtitle = "Grouped by app, messengers first, tap a stack to expand it.",
        checked = ios,
        onCheckedChange = { NotifyPrefs.setIosNotifications(it) },
    )
    if (ios) {
        SectionHeader("Display As")
        val displayAs by NotifyPrefs.displayAs.collectAsState()
        SegmentedCard(com.liquidglass.suite.notify.DisplayAs.labels, displayAs) { NotifyPrefs.setDisplayAs(it) }
        Footnote(
            when (displayAs) {
                com.liquidglass.suite.notify.DisplayAs.COUNT -> "Count: only \u201c8 Notifications\u201d at the bottom. Tap it to see them."
                com.liquidglass.suite.notify.DisplayAs.LIST ->
                    if (play) "List: each app\u2019s notifications in its own group."
                    else "List: each app\u2019s notifications in its own group, like older iPhones."
                else ->
                    if (play) "Stack: one pile at the bottom, newest on top and \u201c6 more from \u2026\u201d under it. Tap to see them all."
                    else "Stack: one pile at the bottom, the newest on top and \u201c6 more from \u2026\u201d under it, like iOS 16 and later. Tap to see them all."
            },
        )
        RowGap()
        ToggleRow("Group by app", checked = group, onCheckedChange = { NotifyPrefs.setGroupByApp(it) })
        RowGap()
        ToggleRow("Messengers first", checked = messengers, onCheckedChange = { NotifyPrefs.setMessengersFirst(it) })
    }
    RowGap()
    ToggleRow(
        title = "Hide text",
        subtitle = "Only the sender is shown until you unlock.",
        checked = hideText,
        onCheckedChange = { NotifyPrefs.setHideText(it) },
    )
    RowGap()
    NavRow("Filter & Summary", R.drawable.ic_set_bell, SetUi.Red, value = if (summary) "Summary on" else null, onClick = openFilter)

    RowGap()
    val alwaysOnLock by NotifyPrefs.alwaysOnLock.collectAsState()
    ToggleRow(
        title = "Always show on this lock screen",
        subtitle = "Show cards even when Android\u2019s own lock screen setting hides notifications (Samsung: Settings \u203A Lock screen \u203A Notifications).",
        checked = alwaysOnLock,
        onCheckedChange = { NotifyPrefs.setAlwaysOnLock(it) },
    )
    RowGap()
    val homeBanners by NotifyPrefs.homeBanners.collectAsState()
    ToggleRow(
        title = "Banners on the home screen",
        subtitle = if (play) {
            "On the Lidox home screen, new notifications slide down as glass banners instead of coming out of the bar."
        } else {
            "On the Lidox home screen, new notifications slide down as iOS cards instead of coming out of the island."
        },
        checked = homeBanners,
        onCheckedChange = { NotifyPrefs.setHomeBanners(it) },
    )
    RowGap()
    val everywhere by NotifyPrefs.bannersEverywhere.collectAsState()
    ToggleRow(
        title = "Banners over every app",
        subtitle = if (play) {
            "Off: new notifications come out of the Dynamic Bar. On: glass banners slide down over any app instead. Pull one down to reply."
        } else {
            "Off: new notifications come out of the Dynamic Island. On: iOS banners slide down over any app instead. Pull one down to reply."
        },
        checked = everywhere,
        onCheckedChange = { NotifyPrefs.setBannersEverywhere(it) },
    )

    SectionHeader("Notification Centre")
    val centreGlass by NotifyPrefs.centreGlass.collectAsState()
    IosSlider(
        "Liquid Glass",
        centreGlass,
        { NotifyPrefs.setCentreGlass(it) },
        when {
            centreGlass < 0.2f -> "Transparent"
            centreGlass > 0.7f -> "More Tinted"
            else -> "Standard"
        },
    )
    RowGap()
    val compactClock by NotifyPrefs.centreCompactClock.collectAsState()
    ToggleRow(
        title = "Compact clock",
        subtitle = if (play) {
            "Compact time next to the date so more wallpaper shows. Off: the big Liquid Glass clock."
        } else {
            "iOS 27: a small time next to the date, so the wallpaper gets the whole screen. Off: the big Liquid Glass clock."
        },
        checked = compactClock,
        onCheckedChange = { NotifyPrefs.setCentreCompactClock(it) },
    )
    Footnote("Swipe down from the top-left of the Lidox home screen. Drag the slider left for clearer glass, right for more tint and easier reading.")

    SectionHeader("Show Previews")
    val previews by NotifyPrefs.showPreviews.collectAsState()
    SegmentedCard(com.liquidglass.suite.notify.ShowPreviews.labels, previews) { NotifyPrefs.setShowPreviews(it) }
    Footnote("When Unlocked: the lock screen shows only the app and \u201cNotification\u201d until your face or fingerprint unlocks the phone, then the messages open up. Long-press a card for the full message, picture and Reply.")
    RowGap()
    val stay by NotifyPrefs.stayAfterUnlock.collectAsState()
    ToggleRow(
        title = "Stay on lock screen after unlock",
        subtitle = if (play) {
            "Biometric unlock reveals notifications; swipe up to dismiss the lock screen."
        } else {
            "Like iPhone: Face ID / fingerprint shows the messages; swipe up to go in."
        },
        checked = stay,
        onCheckedChange = { NotifyPrefs.setStayAfterUnlock(it) },
    )

    SectionHeader("More on the lock screen")
    ToggleRow(
        title = "Lock screen player",
        subtitle = "Artwork, scrub bar and controls for what\u2019s playing.",
        checked = player,
        onCheckedChange = { NotifyPrefs.setLockPlayer(it) },
    )
    if (player) {
        RowGap()
        ToggleRow(
            title = "Big album art",
            subtitle = if (play) {
                "Large artwork in the middle of the lock screen. Tap the art to switch to the compact player."
            } else {
                "Large artwork in the middle of the lock screen, like iOS. Tap the art to switch to the compact player."
            },
            checked = playerArt,
            onCheckedChange = { NotifyPrefs.setLockPlayerArt(it) },
        )
    }
    RowGap()
    ToggleRow(
        title = "Live Activities on lock screen",
        subtitle = "Navigation, rides, deliveries and timers stay on top.",
        checked = live,
        onCheckedChange = { NotifyPrefs.setLiveActivities(it) },
    )
}

@Composable
internal fun LockCardsTab(openGlass: () -> Unit) {
    val preset by NotifyPrefs.cardPreset.collectAsState()
    val hue by NotifyPrefs.cardHue.collectAsState()
    val saturation by NotifyPrefs.cardSaturation.collectAsState()
    val brightness by NotifyPrefs.cardBrightness.collectAsState()
    val opacity by NotifyPrefs.cardOpacity.collectAsState()
    val raise by NotifyPrefs.raiseDp.collectAsState()
    val blur by GlassPrefs.blur.collectAsState()
    val lockGlass by GlassPrefs.lockGlass.collectAsState()
    val glassStyle = rememberGlassStyle()
    val wallpaper = rememberGlassWallpaper()
    val stripes = rememberStripes()
    val images = rememberBackdropImages(wallpaper ?: stripes, glassStyle.blur)
    val area = remember { BackdropArea() }
    val backdrop = remember(images) { images?.let { Backdrop(it, area) } }
    val style = CardStyle(
        fill = cardColor(hue, saturation, brightness, opacity),
        text = cardTextColor(brightness, saturation),
        glass = lockGlass,
    )
    val sample = remember {
        ActiveNotice(
            key = "preview",
            packageName = "preview",
            app = "Messages",
            title = "Max",
            body = "Message",
            postedAt = System.currentTimeMillis(),
            icon = null,
            contentIntent = null,
            visibility = android.app.Notification.VISIBILITY_PRIVATE,
        )
    }

    SectionHeader("Preview")
    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassStyle provides glassStyle) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(26.dp))
                .backdropArea(area),
        ) {
            val picture = images
            if (picture != null) {
                Image(picture.clearImage, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.align(Alignment.Center).padding(horizontal = 16.dp)) {
                NoticeCard(sample, style, count = 3) {}
            }
        }
    }

    SectionHeader("Color")
    ColorDots(NotifyPrefs.Presets.map { cardColor(it.hue, it.saturation, it.brightness, 1f).copy(alpha = 1f) }, preset) {
        NotifyPrefs.applyPreset(it)
    }
    RowGap()
    IosSlider("Hue", hue / 360f, { NotifyPrefs.setCardHue(it * 360f) }, "${hue.toInt()}\u00b0")
    RowGap()
    IosSlider("Saturation", saturation, { NotifyPrefs.setCardSaturation(it) }, percent(saturation))
    RowGap()
    IosSlider("Brightness", brightness, { NotifyPrefs.setCardBrightness(it) }, percent(brightness))
    RowGap()
    IosSlider("Opacity", (opacity - 0.2f) / 0.8f, { NotifyPrefs.setCardOpacity(0.2f + it * 0.8f) }, percent(opacity))

    SectionHeader("Position")
    IosSlider("Raise notifications", raise / 80f, { NotifyPrefs.setRaiseDp((it * 80).toInt()) }, "+${raise} dp")
    Footnote("Lifts the notifications so they don\u2019t sit on the fingerprint sensor.")
    RowGap()
    NavRow("Blur & Liquid Glass", R.drawable.ic_glass, SetUi.Teal, value = percent(blur), onClick = openGlass)
}

/* ================================================================== */
/* Filter & Summary                                                    */
/* ================================================================== */

@Composable
internal fun ColumnScope.FilterSummaryPage() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { AppRepository.load(context) }
    Segmented(listOf("Filter", "Summary"), tab, { tab = it })
    Spacer(Modifier.height(6.dp))
    if (tab == 0) FilterTab() else SummaryTab()
}

@Composable
private fun ColumnScope.FilterTab() {
    val ads by NotifyPrefs.filterAds.collectAsState()
    val shots by NotifyPrefs.filterScreenshots.collectAsState()
    val system by NotifyPrefs.filterSystem.collectAsState()
    val counters by NotifyPrefs.filterCounters.collectAsState()
    val quiet by NotifyPrefs.quietCenterOnly.collectAsState()
    val remove by NotifyPrefs.removeFromShade.collectAsState()
    val keywords by NotifyPrefs.keywords.collectAsState()
    val rulesJson by NotifyPrefs.rulesJson.collectAsState()
    val rules = remember(rulesJson) { NotifyPrefs.rules() }

    SectionHeader("Filters")
    ToggleRow("Ads", checked = ads, onCheckedChange = { NotifyPrefs.setFilterAds(it) }, subtitle = "Offers, sales and promo codes.")
    RowGap()
    ToggleRow("Screenshots & recordings", checked = shots, onCheckedChange = { NotifyPrefs.setFilterScreenshots(it) })
    RowGap()
    ToggleRow(
        "System noise",
        checked = system,
        onCheckedChange = { NotifyPrefs.setFilterSystem(it) },
        subtitle = "\u201cRunning in background\u201d, USB, sync and similar.",
    )
    RowGap()
    ToggleRow("Counters & duplicates", checked = counters, onCheckedChange = { NotifyPrefs.setFilterCounters(it) })
    RowGap()
    ToggleRow(
        "Quiet ones \u2014 Center only",
        checked = quiet,
        onCheckedChange = { NotifyPrefs.setQuietCenterOnly(it) },
        subtitle = "Silent notifications skip the island and lock screen.",
    )
    RowGap()
    ToggleRow("Remove from shade", checked = remove, onCheckedChange = { NotifyPrefs.setRemoveFromShade(it) })
    Footnote(
        "Filtered notifications stay in the Android shade unless \u201cRemove from shade\u201d is on. " +
            "Calls, alarms and people you message always come through."
    )

    SectionHeader("Keyword filters")
    var draft by remember { mutableStateOf("") }
    Row(
        Modifier.setCard().padding(start = 18.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
            if (draft.isEmpty()) Text("Add a word or phrase", color = SetUi.Dim, fontSize = 16.sp)
            BasicTextField(
                value = draft,
                onValueChange = { draft = it.take(40) },
                singleLine = true,
                textStyle = TextStyle(color = SetUi.Text, fontSize = 16.sp, fontFamily = AppFont),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    NotifyPrefs.addKeyword(draft)
                    draft = ""
                }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            "Add",
            color = if (draft.isBlank()) SetUi.Dim else SetUi.Text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(enabled = draft.isNotBlank()) {
                    NotifyPrefs.addKeyword(draft)
                    draft = ""
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
    keywords.sorted().forEach { word ->
        RowGap()
        SetRow(word, action = "Remove", onClick = { NotifyPrefs.removeKeyword(word) })
    }
    Footnote("Notifications containing these words are filtered.")

    SectionHeader("Per-app rules")
    AppList(
        trailing = { app -> (rules[app] ?: AppRule.Default).label },
        expanded = { app ->
            val current = rules[app] ?: AppRule.Default
            Chips(AppRule.entries.map { it.label }, AppRule.entries.indexOf(current)) {
                NotifyPrefs.setRule(app, AppRule.entries[it])
            }
            Text(current.hint, color = SetUi.Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        },
        pinned = rules.keys,
    )
}

@Composable
private fun ColumnScope.SummaryTab() {
    val context = LocalContext.current
    val on by NotifyPrefs.summary.collectAsState()
    val raw by NotifyPrefs.summaryTimesRaw.collectAsState()
    val apps by NotifyPrefs.summaryApps.collectAsState()
    val times = remember(raw) { SummaryMath.decodeTimes(raw) }

    fun saveTimes(next: List<Int>) {
        NotifyPrefs.setSummaryTimes(next)
        SummaryScheduler.reschedule(context)
    }

    fun pick(initial: Int, done: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> done(h * 60 + m) }, initial / 60, initial % 60, true).show()
    }

    Spacer(Modifier.height(8.dp))
    ToggleRow(
        title = "Scheduled Summary",
        subtitle = "Get the apps you pick in one notification, at the times you choose.",
        checked = on,
        onCheckedChange = {
            NotifyPrefs.setSummary(it)
            SummaryScheduler.reschedule(context)
        },
    )
    if (!on) return

    SectionHeader("Times")
    times.forEachIndexed { index, minutes ->
        SetRow(
            "Summary ${index + 1}",
            value = SummaryMath.label(minutes),
            onClick = { pick(minutes) { picked -> saveTimes(times.toMutableList().also { it[index] = picked }) } },
            trailing = {
                if (times.size > 1) {
                    Text(
                        "Remove",
                        color = SetUi.Danger,
                        fontSize = 15.sp,
                        modifier = Modifier.clickable { saveTimes(times.filterIndexed { i, _ -> i != index }) },
                    )
                }
            },
        )
        RowGap()
    }
    if (times.size < 6) {
        SetRow("Add Summary", action = "Add", onClick = { saveTimes(times + SummaryMath.suggestNew(times)) })
    }

    SectionHeader("Apps in Summary")
    AppList(
        trailing = { app -> if (app in apps) "In Summary" else "" },
        onTap = { app -> NotifyPrefs.setSummaryApps(if (app in apps) apps - app else apps + app) },
        pinned = apps,
    )
    Footnote("People, calls, alarms and reminders still arrive immediately.")
}

/**
 * Installed apps with a search box. [pinned] apps are listed first; at most 40
 * rows are shown so the page stays light.
 */
@Composable
private fun ColumnScope.AppList(
    trailing: (String) -> String,
    pinned: Set<String>,
    onTap: ((String) -> Unit)? = null,
    expanded: (@Composable ColumnScope.(String) -> Unit)? = null,
) {
    val all by AppRepository.apps.collectAsState()
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val apps = remember(all, query, pinned) {
        all.distinctBy { it.packageName }
            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
            .sortedWith(compareBy({ it.packageName !in pinned }, { it.label.lowercase(Locale.getDefault()) }))
            .take(40)
    }
    Row(Modifier.setCard().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search apps", color = SetUi.Dim, fontSize = 16.sp)
            BasicTextField(
                value = query,
                onValueChange = { query = it.take(30) },
                singleLine = true,
                textStyle = TextStyle(color = SetUi.Text, fontSize = 16.sp, fontFamily = AppFont),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    apps.forEach { app ->
        RowGap()
        Column(Modifier.setCard().clickable {
            if (onTap != null) onTap(app.packageName) else open = if (open == app.packageName) null else app.packageName
        }.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f))) {
                    app.icon?.let { Image(it, null, modifier = Modifier.fillMaxSize()) }
                }
                Spacer(Modifier.width(12.dp))
                Text(app.label, color = SetUi.Text, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text(trailing(app.packageName), color = SetUi.Dim, fontSize = 14.sp)
            }
            if (expanded != null && open == app.packageName) {
                Spacer(Modifier.height(10.dp))
                expanded(app.packageName)
            }
        }
    }
    if (all.isEmpty()) Footnote("Loading apps\u2026")
}

/* ================================================================== */
/* Blur & Liquid Glass                                                 */
/* ================================================================== */

@Composable
internal fun ColumnScope.BlurGlassPage() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val blur by GlassPrefs.blur.collectAsState()
    val liquid by GlassPrefs.liquid.collectAsState()
    val refraction by GlassPrefs.refraction.collectAsState()
    val edge by GlassPrefs.edge.collectAsState()
    val highlight by GlassPrefs.highlight.collectAsState()
    val rainbow by GlassPrefs.rainbow.collectAsState()
    val clarity by GlassPrefs.clarity.collectAsState()
    val lockGlass by GlassPrefs.lockGlass.collectAsState()
    val appearance by GlassPrefs.appearance.collectAsState()

    // Type: tight geometric tracking, in Inter or in the phone's font.
    val iosFont by GlassPrefs.iosFont.collectAsState()
    val play = com.liquidglass.suite.BuildConfig.PLAY_STORE
    SectionHeader("Text")
    ToggleRow(
        if (play) "Glass typography" else "iOS font",
        iosFont,
        { GlassPrefs.setIosFont(it) },
        subtitle = if (play) {
            "Inter font with tight geometric tracking. Off keeps your phone's own font."
        } else {
            "Inter, the closest free relative of the iPhone's SF Pro, set with iOS tracking. Off keeps your phone's own font."
        },
        tint = SetUi.Blue,
    )
    Spacer(Modifier.height(12.dp))

    SectionHeader("Liquid Glass")
    IosSlider(
        "Ultra-Clear \u2194 Fully Tinted",
        appearance,
        { GlassPrefs.setAppearance(it) },
        LiquidGlassLook.label(appearance),
    )
    Footnote(
        if (play) {
            "Changes every glass surface at once: the open bar, Control Centre, Notification Centre, " +
                "lock screen, dock, folders and widgets. Ultra-Clear shows almost only the glass edges; " +
                "Fully Tinted is frosted and easy to read over busy wallpapers. Fine-tune with the sliders below."
        } else {
            "Changes everything at once, like iOS 27: the open island, Control Centre, Notification Centre, " +
                "lock screen, dock, folders and widgets. Ultra-Clear shows almost only the glass edges; " +
                "Fully Tinted is frosted and easy to read over busy wallpapers. Fine-tune with the sliders below."
        },
    )
    Spacer(Modifier.height(12.dp))

    IosSlider("Blur strength", blur, { GlassPrefs.setBlur(it) }, percent(blur))
    Spacer(Modifier.height(12.dp))
    Segmented(listOf("Blur", "Liquid Glass"), tab, { tab = it })
    Spacer(Modifier.height(12.dp))

    if (tab == 0) {
        val context = LocalContext.current
        // Re-read when the page comes back (after turning the helper on).
        var mode by remember { mutableStateOf(FrostedBackdrop.mode(context)) }
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
        LaunchedEffect(lifecycle) {
            lifecycle.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                mode = FrostedBackdrop.mode(context)
            }
        }
        when (mode) {
            FrostedBackdrop.Mode.Live -> SetRow("Home screen blur", value = "Live")
            FrostedBackdrop.Mode.Snapshot -> SetRow(
                "Home screen blur",
                subtitle = "Your phone switches Android\u2019s live blur off, so Lidox blurs a snapshot instead.",
                value = "On",
            )
            FrostedBackdrop.Mode.None -> if (play) {
                SetRow(
                    "Home screen blur",
                    subtitle = "Your phone switches Android\u2019s live window blur off for apps; Lidox uses clean translucent glass.",
                    value = "Glass",
                )
            } else {
                SetRow(
                    "Turn on home screen blur",
                    subtitle = "Your phone (Samsung and some others) switches Android\u2019s live blur off for apps. " +
                        "Turn on the Lidox helper in Accessibility and the home screen blurs a snapshot instead.",
                    action = "Turn on",
                    onClick = { com.liquidglass.suite.lockscreen.DepthCaptureService.openSettings(context) },
                )
            }
        }
        Footnote("Blur strength sets how much the home screen blurs behind Control Centre, Notification Centre, Search, folders and the app menu. Lock screen glass uses the picture below.")
        SectionHeader("Blur in each place")
        BlurArea.values().forEachIndexed { index, area ->
            if (index > 0) RowGap()
            val amount by GlassPrefs.areaBlur(area).collectAsState()
            IosSlider(area.label, amount, { GlassPrefs.setAreaBlur(area, it) }, frostLabel(amount))
        }
        RowGap()
        SetRow("Reset places", titleColor = SetUi.Danger, onClick = { GlassPrefs.resetAreas() })
        Footnote("Left is clear glass, the middle follows Blur strength, right is heavy frost. Home screen glass uses your Wallpaper for glass (or the home wallpaper when the app may read it).")
        RowGap()
        WallpaperRow()
        RowGap()
        ToggleRow(
            title = "Pop-up notifications",
            subtitle = "Glass behind lock screen notifications and pop-ups.",
            checked = lockGlass,
            onCheckedChange = { GlassPrefs.setLockGlass(it) },
        )
    } else {
        ToggleRow(
            title = "Liquid Glass",
            subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "Bends the picture at the edges like real glass."
            } else {
                "Needs Android 13 to bend light; frosted glass is used instead."
            },
            checked = liquid,
            onCheckedChange = { GlassPrefs.setLiquid(it) },
        )
        Spacer(Modifier.height(12.dp))
        GlassPreview()
        SectionHeader("Look")
        IosSlider("Refraction", refraction, { GlassPrefs.setRefraction(it) }, percent(refraction))
        RowGap()
        IosSlider("Edge", (edge - 4f) / 28f, { GlassPrefs.setEdge(4f + it * 28f) }, "${edge.toInt()} dp")
        RowGap()
        IosSlider("Highlight", highlight, { GlassPrefs.setHighlight(it) }, percent(highlight))
        RowGap()
        IosSlider("Rainbow", rainbow, { GlassPrefs.setRainbow(it) }, percent(rainbow))
        RowGap()
        IosSlider("Clarity", clarity, { GlassPrefs.setClarity(it) }, percent(clarity))
        RowGap()
        SetRow("Reset look", titleColor = SetUi.Danger, onClick = { GlassPrefs.resetLook() })
    }
}

/** A rectangle and a circle of glass over a busy striped picture. */
@Composable
private fun GlassPreview() {
    val stripes = rememberStripes()
    val style = rememberGlassStyle()
    val images = rememberBackdropImages(stripes, style.blur)
    val area = remember { BackdropArea() }
    val backdrop = remember(images) { images?.let { Backdrop(it, area) } }
    val shape = RoundedCornerShape(26.dp)
    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassStyle provides style) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.8f)
                .clip(shape)
                .border(0.8.dp, SetUi.Rim, shape),
        ) {
            Image(
                bitmap = remember(stripes) { stripes.asImageBitmap() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().backdropArea(area),
            )
            Row(
                Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(Modifier.width(150.dp).height(82.dp).glass(corner = 26.dp))
                Box(Modifier.size(82.dp).glass(circle = true))
            }
        }
    }
}

/** Diagonal stripes with a few colour blobs: makes refraction easy to see. */
@Composable
private fun rememberStripes(): Bitmap = remember {
    val width = 540
    val height = 300
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.rgb(28, 30, 40))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.strokeWidth = 16f
    var x = -height.toFloat()
    var i = 0
    val stripeColors = intArrayOf(
        android.graphics.Color.rgb(245, 245, 250),
        android.graphics.Color.rgb(40, 44, 58),
    )
    while (x < width + height) {
        paint.color = stripeColors[i % 2]
        canvas.drawLine(x, height.toFloat(), x + height, 0f, paint)
        x += 22f
        i++
    }
    val blobs = listOf(
        Triple(120f, 90f, android.graphics.Color.rgb(255, 92, 120)),
        Triple(300f, 210f, android.graphics.Color.rgb(64, 156, 255)),
        Triple(450f, 80f, android.graphics.Color.rgb(255, 196, 64)),
        Triple(220f, 40f, android.graphics.Color.rgb(90, 220, 150)),
    )
    blobs.forEach { (cx, cy, color) ->
        paint.color = color
        paint.alpha = 220
        canvas.drawCircle(cx, cy, 62f, paint)
    }
    bitmap
}


private fun frostLabel(amount: Float): String = when {
    amount < 0.12f -> "Clear"
    amount < 0.42f -> "Light"
    amount <= 0.58f -> "Normal"
    amount < 0.85f -> "Strong"
    else -> "Heavy"
}
