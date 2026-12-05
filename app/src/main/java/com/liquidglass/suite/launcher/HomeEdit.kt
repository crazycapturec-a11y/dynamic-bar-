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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liquidglass.suite.R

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
            Spacer(Modifier.size(34.dp))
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
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), label, tint = Color.White, modifier = Modifier.size(18.dp))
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
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { picked = item }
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
                Text(
                    option.label,
                    color = if (selected) Color.Black else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.14f))
                        .clickable { size = option }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(IosBlue)
                .clickable { onConfirm(size) }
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
