package com.liquidglass.suite.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liquidglass.suite.R
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.a11yLabel

private val SheetColor = Color(0xF21C1C1E)
private val SheetShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
private val IosBlue = Color(0xFF0A84FF)

/** A tap on a widget: ask for what it needs first, else open the matching app. */
fun openWidget(
    context: Context,
    widget: HomeWidget,
    data: HomeWidgetData,
    ask: (Array<String>) -> Unit,
    refreshWeather: () -> Unit,
) {
    fun start(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    when (widget.kind) {
        WidgetKind.Weather ->
            if (!data.hasLocation) ask(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)) else refreshWeather()
        WidgetKind.Music -> {
            val player = data.music?.packageName
            if (player != null) {
                AppRepository.launchPackage(context, player)
            } else {
                start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            }
        }
        WidgetKind.Batteries ->
            if (!data.hasBluetooth && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ask(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
            } else {
                start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        WidgetKind.Clock -> start(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        WidgetKind.Calendar, WidgetKind.UpNext ->
            if (!data.hasCalendar) {
                ask(arrayOf(Manifest.permission.READ_CALENDAR))
            } else {
                start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
            }
    }
}

/** Bottom sheet holding [content], dimming the home screen behind. */
@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(SheetShape)
                    .background(SheetColor)
                    .border(0.8.dp, Color.White.copy(alpha = 0.12f), SheetShape)
                    // Taps inside the sheet must not dismiss it.
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 38.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.3f))
                )
                Spacer(Modifier.height(10.dp))
                content()
            }
        }
    }
}

@Composable
private fun SheetHeader(title: String, onBack: (() -> Unit)?, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            RoundIcon(R.drawable.ic_set_back, "Back", onBack)
        } else {
            Spacer(Modifier.size(48.dp))
        }
        Text(
            title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        RoundIcon(R.drawable.ic_cc_close, "Close", onClose)
    }
}

@Composable
private fun RoundIcon(icon: Int, label: String, onClick: () -> Unit) {
    AccessibleIconButton(
        label = label,
        visualSize = 34.dp,
        background = Color.White.copy(alpha = 0.14f),
        onClick = onClick,
    ) {
        Icon(painterResource(icon), null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/**
 * The iOS widget gallery: pick a widget, then its size (small, medium or
 * large) with a live preview, then \u201cAdd Widget\u201d.
 */
@Composable
fun WidgetGallery(
    data: HomeWidgetData,
    clear: Boolean,
    onDismiss: () -> Unit,
    onAdd: (WidgetKind, WidgetSize) -> Unit,
) {
    var picked by remember { mutableStateOf<WidgetKind?>(null) }
    val kind = picked
    if (kind != null) {
        WidgetSizeSheet(
            kind = kind,
            initial = kind.sizes.first(),
            data = data,
            clear = clear,
            confirm = "Add Widget",
            onDismiss = onDismiss,
            onBack = { picked = null },
            onConfirm = { onAdd(kind, it) },
        )
        return
    }
    Sheet(onDismiss) {
        SheetHeader("Widgets", onBack = null, onClose = onDismiss)
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .height(470.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WidgetKind.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    pair.forEach { item ->
                        Column(
                            Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(role = Role.Button, onClickLabel = item.title) { picked = item }
                                .semantics {
                                    contentDescription = item.title
                                    selected = picked == item
                                }
                                .padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(140.dp)) {
                                HomeWidgetView(
                                    HomeWidget("preview", item, WidgetSize.Small),
                                    data,
                                    clear,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(item.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                item.sizes.joinToString(" \u00b7 ") { it.label },
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 11.sp,
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Size picker with a live preview; used to add a widget and to resize one in jiggle mode. */
@Composable
fun WidgetSizeSheet(
    kind: WidgetKind,
    initial: WidgetSize,
    data: HomeWidgetData,
    clear: Boolean,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (WidgetSize) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    var size by remember(kind) { mutableStateOf(initial.takeIf { it in kind.sizes } ?: kind.sizes.first()) }
    Sheet(onDismiss) {
        SheetHeader(kind.title, onBack = onBack, onClose = onDismiss)
        Spacer(Modifier.height(6.dp))
        Text(
            kind.blurb,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(330.dp), contentAlignment = Alignment.Center) {
            val wide = (maxWidth - 8.dp).coerceAtMost(330.dp)
            val unit = wide / 2
            val w = if (size.cols > 2) wide else unit
            val h = (if (size.rows > 2) wide else unit * 0.92f).coerceAtMost(maxHeight)
            Box(Modifier.size(w, h)) {
                HomeWidgetView(HomeWidget("preview", kind, size), data, clear)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            kind.sizes.forEach { option ->
                val selected = option == size
                AccessibleTextButton(
                    label = option.label,
                    role = Role.Tab,
                    selected = selected,
                    background = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                    onClick = { size = option },
                ) {
                    Text(
                        option.label,
                        color = if (selected) Color.Black else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(CircleShape)
                .background(IosBlue)
                .clickable(role = Role.Button, onClickLabel = confirm) { onConfirm(size) }
                .a11yLabel(confirm)
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (confirm == "Add Widget") {
                Icon(painterResource(R.drawable.ic_cc_add), null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(confirm, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
    }
}

/**
 * iOS 18 \u201cCustomise\u201d: icon size (Small with names, Large without) and the
 * icon look (Default, Glass, Clear, Tinted), applied live.
 */
@Composable
fun HomeCustomiseSheet(
    style: IconStyle,
    large: Boolean,
    onStyle: (IconStyle) -> Unit,
    onLarge: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    iphone: Boolean = true,
    onIphone: (Boolean) -> Unit = {},
) {
    Sheet(onDismiss) {
        SheetHeader("Customise", onBack = null, onClose = onDismiss)
        Spacer(Modifier.height(18.dp))
        val iphoneLabel = if (com.liquidglass.suite.BuildConfig.PLAY_STORE) "Glass icons" else "iPhone icons"
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(role = Role.Switch, onClickLabel = iphoneLabel) { onIphone(!iphone) }
                .semantics {
                    contentDescription = iphoneLabel
                    this.toggleableState = if (iphone) ToggleableState.On else ToggleableState.Off
                    role = Role.Switch
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (com.liquidglass.suite.BuildConfig.PLAY_STORE) "Glass icons" else "iPhone icons",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
                        "Phone, Messages, Camera, Photos, Settings and other built-in apps get rounded glass icons."
                    } else {
                        "Phone, Messages, Camera, Photos, Settings and other built-in apps get iPhone-style icons."
                    },
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            androidx.compose.material3.Switch(checked = iphone, onCheckedChange = { onIphone(it) })
        }
        Spacer(Modifier.height(10.dp))
        // iPhone red number badges on app icons.
        val badges by HomePrefs.badges.collectAsState()
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(role = Role.Switch, onClickLabel = "Notification badges") { HomePrefs.setBadges(!badges) }
                .semantics {
                    contentDescription = "Notification badges"
                    this.toggleableState = if (badges) ToggleableState.On else ToggleableState.Off
                    role = Role.Switch
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Notification badges", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "A red number on each app icon with how many notifications it has.",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            androidx.compose.material3.Switch(checked = badges, onCheckedChange = { HomePrefs.setBadges(it) })
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .padding(3.dp),
        ) {
            listOf(false to "Small", true to "Large").forEach { (value, label) ->
                val selected = value == large
                AccessibleTextButton(
                    label = label,
                    modifier = Modifier.weight(1f),
                    role = Role.Tab,
                    selected = selected,
                    background = if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent,
                    onClick = { onLarge(value) },
                ) {
                    Text(
                        label,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                IconStyle.Original to "Default",
                IconStyle.Glass to "Glass",
                IconStyle.Clear to "Clear",
                IconStyle.Tinted to "Tinted",
                IconStyle.Light to "Light",
                IconStyle.Dark to "Dark",
            ).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            row.forEach { (option, label) ->
                val selected = option == style
                Column(
                    Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Tab, onClickLabel = label) { onStyle(option) }
                        .semantics {
                            contentDescription = label
                            this.selected = selected
                        }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    StyleSample(option, selected)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
            }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
                "Large icons hide the app names."
            } else {
                "Large icons hide the app names, like iOS."
            },
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun StyleSample(style: IconStyle, selected: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    val fill = when (style) {
        IconStyle.Original -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF34C759), Color(0xFF0A84FF)))
        IconStyle.Glass -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color(0xFF5AC8FA).copy(alpha = 0.85f), Color(0xFF5E5CE6).copy(alpha = 0.85f))
        )
        IconStyle.Clear -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f))
        )
        IconStyle.Tinted -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF3A3A3C), Color(0xFF1C1C1E)))
        IconStyle.Light -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.6f))
        )
        IconStyle.Dark -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF1C1C1E), Color(0xFF000000)))
    }
    Box(
        Modifier
            .size(58.dp)
            .border(
                if (selected) 2.dp else 0.dp,
                if (selected) Color.White else Color.Transparent,
                RoundedCornerShape(17.dp),
            )
            .padding(4.dp)
            .clip(shape)
            .background(fill)
            .border(0.6.dp, Color.White.copy(alpha = if (style == IconStyle.Original) 0f else 0.35f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(
                    when (style) {
                        IconStyle.Tinted -> Color(0xFFB0B0B5)
                        IconStyle.Light -> Color(0xFF3A3A3C)
                        IconStyle.Dark -> Color(0xFF30D158)
                        else -> Color.White
                    }
                )
        )
    }
}
