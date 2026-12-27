package com.liquidglass.suite.launcher

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.dynamicbar.AiApps
import com.liquidglass.suite.ui.AppFont
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.a11yLabel
import com.liquidglass.suite.ui.FrostedBackdrop
import com.liquidglass.suite.ui.WindowBlur

private val CardShape = RoundedCornerShape(26.dp)
private val Faint = Color.White.copy(alpha = 0.55f)

/**
 * iOS Search (Spotlight): pull down on the home screen. A \u201cSearch\u201d field at
 * the top, Siri Suggestions (the apps you open most) in a glass card, recent
 * searches, and while typing: matching apps, \u201cAsk\u201d rows for installed AI
 * apps, the web and the Play Store. The keyboard opens straight away.
 */
@Composable
internal fun SpotlightSearch(
    apps: List<AppEntry>,
    style: IconStyle,
    onDismiss: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    /** "Search or Ask" when it comes out of the Dynamic Island (iOS 27). */
    placeholder: String = "Search",
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val launches by HomePrefs.launches.collectAsState()
    val recent by HomePrefs.recentSearches.collectAsState()
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val blurs = remember { WindowBlur.supported(context) } || FrostedBackdrop.image != null

    val suggestions = remember(apps, launches) { SearchMath.suggestions(apps, { it.key }, launches) }
    val results = remember(apps, query) { SearchMath.rank(apps, { it.label }, query) }
    val aiApps = remember(apps) {
        val installed = apps.map { it.packageName }.toSet()
        AiApps.chat.filterKeys { it in installed }.toList()
    }

    // iOS: the results card drops in from under the field.
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, spring(0.82f, 380f))
    }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    BackHandler { onDismiss() }

    fun close() {
        keyboard?.hide()
        onDismiss()
    }
    fun launch(app: AppEntry) {
        if (query.isNotBlank()) HomePrefs.addRecentSearch(query)
        keyboard?.hide()
        onLaunch(app)
        onDismiss()
    }
    fun runQuery(action: (Context, String) -> Unit) {
        val q = query.trim()
        if (q.isEmpty()) return
        HomePrefs.addRecentSearch(q)
        keyboard?.hide()
        action(context, q)
        onDismiss()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (blurs) 0.30f else 0.70f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = ::close,
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp)
                .padding(top = 8.dp, bottom = 10.dp),
        ) {
            // The field.
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { runCatching { focus.requestFocus() }; keyboard?.show() },
                    )
                    .a11yLabel(placeholder)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MagnifierGlyph(Modifier.size(16.dp), Color.White.copy(alpha = 0.75f))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 17.sp, fontFamily = AppFont),
                    cursorBrush = SolidColor(Color(0xFF0A84FF)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        val top = results.firstOrNull()
                        if (top != null) launch(top) else runQuery(::searchWeb)
                    }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text(placeholder, color = Faint, fontSize = 17.sp)
                        inner()
                    },
                )
                if (query.isNotEmpty()) {
                    AccessibleIconButton(
                        label = "Clear search",
                        visualSize = 20.dp,
                        background = Color.White.copy(alpha = 0.35f),
                        onClick = { query = "" },
                    ) {
                        Text("\u00D7", color = Color.Black.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    AccessibleIconButton(
                        label = "Voice search",
                        visualSize = 22.dp,
                        onClick = {
                            keyboard?.hide()
                            openVoice(context)
                            onDismiss()
                        },
                    ) {
                        MicGlyph(Modifier.size(22.dp), Color.White.copy(alpha = 0.75f))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .graphicsLayer {
                        alpha = appear.value.coerceIn(0f, 1f)
                        translationY = (1f - appear.value) * -24.dp.toPx()
                        val s = 0.96f + 0.04f * appear.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CardShape)
                    .background(Color(0xFF1C1C1E).copy(alpha = if (blurs) 0.55f else 0.86f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), CardShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
            ) {
                if (query.isBlank()) {
                    SectionLabel(if (com.liquidglass.suite.BuildConfig.PLAY_STORE) "Suggested Apps" else "Siri Suggestions")
                    AppRows(suggestions, style, ::launch) { keyboard?.hide(); onLongPress(it) }
                    if (recent.isNotEmpty()) {
                        Divider()
                        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { SectionLabel("Recent Searches") }
                            Text(
                                "Clear",
                                color = Color(0xFF0A84FF),
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable(role = Role.Button, onClickLabel = "Clear recent searches") { HomePrefs.clearRecentSearches() }
                                    .a11yLabel("Clear recent searches"),
                            )
                        }
                        recent.forEach { item ->
                            ResultRow(item, leading = { MagnifierGlyph(Modifier.size(15.dp), Faint) }) { query = item }
                        }
                    }
                } else {
                    if (results.isNotEmpty()) {
                        // iOS Spotlight leads with one "Top Hit", then the rest.
                        SectionLabel("Top Hit")
                        AppRows(results.take(1), style, ::launch) { keyboard?.hide(); onLongPress(it) }
                        if (results.size > 1) {
                            SectionLabel("Applications")
                            AppRows(results.drop(1).take(7), style, ::launch) { keyboard?.hide(); onLongPress(it) }
                        }
                        Divider()
                    }
                    aiApps.forEach { (pkg, name) ->
                        val app = apps.firstOrNull { it.packageName == pkg }
                        ResultRow(
                            "Ask $name",
                            subtitle = "\u201C${query.trim()}\u201D",
                            leading = { if (app != null) AppIcon(app, 28.dp, style) },
                        ) { runQuery { ctx, q -> askAi(ctx, pkg, q) } }
                    }
                    ResultRow(
                        "Search Web",
                        subtitle = "\u201C${query.trim()}\u201D",
                        leading = { MagnifierGlyph(Modifier.size(18.dp), Color(0xFF0A84FF)) },
                    ) { runQuery(::searchWeb) }
                    ResultRow(
                        "Search in Play Store",
                        leading = { MagnifierGlyph(Modifier.size(18.dp), Color(0xFF30D158)) },
                    ) { runQuery(::searchStore) }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.6f),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.14f))
    )
}

/** Rows of four icons with names, like the Siri Suggestions block. */
@Composable
private fun AppRows(
    apps: List<AppEntry>,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
) {
    apps.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
            row.forEach { app ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    AppCell(app, style, onLaunch, onLongPress)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ResultRow(
    title: String,
    subtitle: String? = null,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(role = Role.Button, onClickLabel = title, onClick = onClick)
            .a11yLabel(if (subtitle == null) title else "$title, $subtitle")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { leading() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, color = Faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MagnifierGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.13f
        drawCircle(color, radius = size.minDimension * 0.32f, center = Offset(size.width * 0.42f, size.height * 0.42f), style = Stroke(stroke))
        drawLine(color, Offset(size.width * 0.66f, size.height * 0.66f), Offset(size.width * 0.9f, size.height * 0.9f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun MicGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.1f
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.36f, h * 0.08f),
            size = androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.5f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.14f),
        )
        drawArc(
            color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.22f),
            size = androidx.compose.ui.geometry.Size(w * 0.56f, h * 0.5f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(color, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.9f), stroke, StrokeCap.Round)
    }
}

private fun start(context: Context, intent: Intent): Boolean = runCatching {
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

private fun searchWeb(context: Context, query: String) {
    if (start(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))) return
    start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
}

private fun searchStore(context: Context, query: String) {
    if (start(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(query))))) return
    start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=" + Uri.encode(query))))
}

/** Hands the question to the AI app (most accept shared text); else just opens it. */
private fun askAi(context: Context, packageName: String, query: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .setPackage(packageName)
        .putExtra(Intent.EXTRA_TEXT, query)
    if (start(context, send)) return
    context.packageManager.getLaunchIntentForPackage(packageName)?.let { start(context, it) }
}

private fun openVoice(context: Context) {
    if (start(context, Intent(Intent.ACTION_VOICE_COMMAND))) return
    start(context, Intent("android.speech.action.WEB_SEARCH"))
}
