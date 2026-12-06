package com.liquidglass.suite.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.R
import com.liquidglass.suite.notify.EdgeStyle
import com.liquidglass.suite.notify.HistoryItem
import com.liquidglass.suite.notify.HistoryRules
import com.liquidglass.suite.notify.NoticeHistory
import com.liquidglass.suite.notify.Numerals
import com.liquidglass.suite.notify.SmartPrefs

/* ================================================================== */
/* Smart Features                                                      */
/* ================================================================== */

@Composable
internal fun ColumnScope.SmartFeaturesPage(openHistory: () -> Unit) {
    val context = LocalContext.current
    val codePill by SmartPrefs.codePill.collectAsState()
    val autoCopy by SmartPrefs.codeAutoCopy.collectAsState()
    val edge by SmartPrefs.edgeLighting.collectAsState()
    val edgeStyle by SmartPrefs.edgeStyle.collectAsState()
    val readAloud by SmartPrefs.readAloud.collectAsState()
    val history by SmartPrefs.history.collectAsState()
    val historyItems by NoticeHistory.items.collectAsState()
    val focus by SmartPrefs.focusPill.collectAsState()
    val privacy by SmartPrefs.privacyDots.collectAsState()
    val numerals by SmartPrefs.numerals.collectAsState()
    val mutedRaw by SmartPrefs.mutedRaw.collectAsState()
    val muted = remember(mutedRaw) {
        val now = System.currentTimeMillis()
        SmartPrefs.mutedUntil().filterValues { it > now }.toList().sortedBy { it.second }
    }

    SectionHeader("Security codes")
    ToggleRow(
        "Code in the island",
        checked = codePill,
        onCheckedChange = { SmartPrefs.setCodePill(it) },
        subtitle = "A one-time code in a message shows in the island.",
        icon = R.drawable.ic_set_shield,
        tint = SetUi.Green,
    )
    RowGap()
    ToggleRow(
        "Copy automatically",
        checked = autoCopy,
        onCheckedChange = { SmartPrefs.setCodeAutoCopy(it) },
        subtitle = "On: the code goes straight to the clipboard and a small \u201cCopied\u201d pill shows. Off: the island opens with the code and a Copy button.",
    )
    Footnote("Codes are found on this phone only and are never stored or sent anywhere.")

    SectionHeader("Notifications")
    ToggleRow(
        "Edge lighting",
        checked = edge,
        onCheckedChange = { SmartPrefs.setEdgeLighting(it) },
        subtitle = "The screen edges glow when a notification arrives.",
        icon = R.drawable.ic_cc_brightness,
        tint = SetUi.Purple,
    )
    if (edge) {
        RowGap()
        SegmentedCard(listOf("Rainbow", "App colour", "White"), edgeStyle.coerceIn(0, 2)) {
            SmartPrefs.setEdgeStyle(
                when (it) {
                    1 -> EdgeStyle.APP_COLOUR
                    2 -> EdgeStyle.WHITE
                    else -> EdgeStyle.RAINBOW
                }
            )
        }
    }
    RowGap()
    ToggleRow(
        "Announce notifications",
        checked = readAloud,
        onCheckedChange = { SmartPrefs.setReadAloud(it) },
        subtitle = "Read out new notifications while headphones or buds are connected.",
        icon = R.drawable.ic_cc_volume,
        tint = SetUi.Pink,
    )
    RowGap()
    ToggleRow(
        "Notification history",
        checked = history,
        onCheckedChange = { SmartPrefs.setHistory(it) },
        subtitle = "Keep the last ${HistoryRules.MAX} on this phone, searchable.",
        icon = R.drawable.ic_set_bell,
        tint = SetUi.Red,
    )
    RowGap()
    NavRow("Open history", null, SetUi.Gray, value = historyItems.size.toString(), onClick = openHistory)

    if (muted.isNotEmpty()) {
        SectionHeader("Muted apps")
        muted.forEachIndexed { index, (pkg, until) ->
            if (index > 0) RowGap()
            SetRow(
                title = appName(context, pkg),
                subtitle = "Until " + DateUtils.formatDateTime(
                    context,
                    until,
                    DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY,
                ),
                action = "Unmute",
                onClick = { SmartPrefs.unmute(pkg) },
            )
        }
    }
    Footnote("Long-press any notification and choose Mute 1 Hour or Mute Today.")

    SectionHeader("Island")
    ToggleRow(
        "Camera & microphone dot",
        checked = privacy,
        onCheckedChange = { SmartPrefs.setPrivacyDots(it) },
        subtitle = "Green while an app uses the camera, orange for the microphone.",
        icon = R.drawable.ic_cc_camera,
        tint = SetUi.Green,
    )
    RowGap()
    ToggleRow(
        "Focus pill",
        checked = focus,
        onCheckedChange = { SmartPrefs.setFocusPill(it) },
        subtitle = "Do Not Disturb turning on or off shows in the island.",
        icon = R.drawable.ic_cc_moon,
        tint = SetUi.Indigo,
    )
    Footnote("The Focus pill follows \u201cStatus pills\u201d in Behavior.")

    SectionHeader("Lock screen clock digits")
    Numerals.labels.forEachIndexed { index, label ->
        if (index > 0) RowGap()
        SetRow(
            title = label,
            value = Numerals.convert("12:45", index),
            onClick = { SmartPrefs.setNumerals(index) },
            trailing = {
                Text(
                    if (numerals == index) "\u2713" else " ",
                    color = SetUi.Blue,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
    }
    Footnote("The digits change on the lock screen clock; the rest of the phone stays as it is.")
}

/* ================================================================== */
/* Notification History                                                */
/* ================================================================== */

@Composable
internal fun ColumnScope.HistoryPage() {
    val context = LocalContext.current
    val items by NoticeHistory.items.collectAsState()
    val on by SmartPrefs.history.collectAsState()
    var query by remember { mutableStateOf("") }
    val found = remember(items, query) { HistoryRules.search(items, query) }

    Row(
        Modifier.setCard().padding(start = 18.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
            if (query.isEmpty()) Text("Search", color = SetUi.Dim, fontSize = 16.sp)
            BasicTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                singleLine = true,
                textStyle = TextStyle(color = SetUi.Text, fontSize = 16.sp, fontFamily = AppFont),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Text(
                "Clear",
                color = SetUi.Text,
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { query = "" }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }

    if (!on) Footnote("History is off. Turn it on in Smart Features to keep new notifications.")

    if (found.isEmpty()) {
        Spacer(Modifier.height(40.dp))
        Centered(if (items.isEmpty()) "No notifications yet" else "Nothing matches \u201c$query\u201d")
        return
    }

    val shown = found.take(SHOWN_MAX)
    var lastDay = ""
    shown.forEach { item ->
        val day = dayLabel(context, item.postedAt)
        if (day != lastDay) {
            SectionHeader(day)
            lastDay = day
        } else {
            RowGap()
        }
        HistoryRow(context, item) { openApp(context, item.packageName) }
    }
    if (found.size > shown.size) Footnote("Showing the newest $SHOWN_MAX of ${found.size}. Search to find older ones.")

    Spacer(Modifier.height(20.dp))
    SetRow(
        title = "Clear History",
        titleColor = SetUi.Danger,
        onClick = { NoticeHistory.clear() },
    )
}

@Composable
private fun HistoryRow(context: Context, item: HistoryItem, onClick: () -> Unit) {
    SetRow(
        title = item.title.ifBlank { item.app },
        subtitle = buildString {
            if (item.title.isNotBlank()) append(item.app).append(" \u00b7 ")
            append(DateUtils.formatDateTime(context, item.postedAt, DateUtils.FORMAT_SHOW_TIME))
            if (item.body.isNotBlank()) append('\n').append(item.body.take(160))
        },
        onClick = onClick,
    )
}

private const val SHOWN_MAX = 120

private fun dayLabel(context: Context, at: Long): String = when {
    DateUtils.isToday(at) -> "Today"
    DateUtils.isToday(at + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    else -> DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY)
}

private fun appName(context: Context, pkg: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

private fun openApp(context: Context, pkg: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return
    runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
