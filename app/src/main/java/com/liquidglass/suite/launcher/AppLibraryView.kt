package com.liquidglass.suite.launcher

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.ui.AppFont
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.UiPrefs
import com.liquidglass.suite.ui.a11yLabel
import com.liquidglass.suite.ui.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One App Library folder. */
internal data class LibraryFolder(val title: String, val apps: List<AppEntry>)

/** What App Library needs to know about an app beyond its name. */
private data class LibraryInfo(val category: LibraryCategory, val installedAt: Long, val system: Boolean)

/**
 * iOS App Library, the page after the last Home Screen page: a search field,
 * then folders in pairs — Suggestions, Recently Added and one per kind of
 * app. Each folder shows three big icons that open the app, and a cluster of
 * small ones that opens the whole folder. The search field turns the page
 * into an A–Z list.
 */
@Composable
internal fun AppLibraryView(
    apps: List<AppEntry>,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
) {
    val context = LocalContext.current
    val simpleUi = UiPrefs.simple
    val launches by HomePrefs.launches.collectAsState()
    var info by remember { mutableStateOf<Map<String, LibraryInfo>>(emptyMap()) }
    LaunchedEffect(apps) {
        info = withContext(Dispatchers.IO) { loadInfo(context, apps) }
    }
    val moves by HomePrefs.libraryMoves.collectAsState()
    val folders = remember(apps, info, launches, moves) { libraryFolders(apps, info, launches, moves) }

    var searching by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    BackHandler(enabled = openFolder != null) { openFolder = null }
    BackHandler(enabled = searching && openFolder == null) { searching = false }
    LaunchedEffect(simpleUi) {
        if (simpleUi) {
            searching = false
            openFolder = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (simpleUi) {
            LibrarySearch(apps, style, onLaunch, onLongPress, onCancel = {}, simple = true)
        } else if (searching) {
            LibrarySearch(apps, style, onLaunch, onLongPress, onCancel = { searching = false })
        } else {
            BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                val gap = 18.dp
                val tile = (maxWidth - gap) / 2
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(4.dp))
                    TodaySearchField(onClick = { searching = true }, placeholder = "App Library")
                    Spacer(Modifier.height(18.dp))
                    folders.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            pair.forEach { folder ->
                                LibraryTile(
                                    folder = folder,
                                    size = tile,
                                    style = style,
                                    onLaunch = onLaunch,
                                    onLongPress = onLongPress,
                                    onOpen = { openFolder = folder },
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        // A folder zooms open over the blurred library.
        AnimatedVisibility(
            visible = openFolder != null,
            enter = fadeIn(tween(160)) + scaleIn(spring(0.8f, 380f), initialScale = 0.88f),
            exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.92f),
        ) {
            var shown by remember { mutableStateOf<LibraryFolder?>(null) }
            openFolder?.let { shown = it }
            shown?.let { held ->
                // Keep the open folder in step when an app is moved out of it.
                val folder = folders.firstOrNull { it.title == held.title } ?: held
                LibraryFolderSheet(
                    folder = folder,
                    style = style,
                    onLaunch = { openFolder = null; onLaunch(it) },
                    onLongPress = onLongPress,
                    onClose = { openFolder = null },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryTile(
    folder: LibraryFolder,
    size: Dp,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onOpen: () -> Unit,
) {
    val pad = size * 0.09f
    val inner = size * 0.07f
    val big = (size - pad * 2 - inner) / 2
    Column(Modifier.width(size), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(size)
                .glass(corner = size * 0.2f, tint = Color.White.copy(alpha = 0.08f))
                .padding(pad),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(inner)) {
                for (row in 0 until 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(inner)) {
                        for (col in 0 until 2) {
                            val slot = row * 2 + col
                            val app = folder.apps.getOrNull(slot)
                            val cluster = slot == 3 && folder.apps.size > 4
                            Box(Modifier.size(big), contentAlignment = Alignment.Center) {
                                when {
                                    cluster -> MiniCluster(folder.apps.drop(3).take(4), big, style, onOpen)
                                    app != null -> Box(
                                        Modifier
                                            .combinedClickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClickLabel = app.label,
                                                onClick = { onLaunch(app) },
                                                onLongClick = { onLongPress(app) },
                                            )
                                            .semantics {
                                                contentDescription = app.label
                                                role = Role.Button
                                            }
                                    ) { AppIcon(app, big, style) }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            folder.title,
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The bottom-right corner of a folder: four tiny icons; tapping opens the folder. */
@Composable
private fun MiniCluster(apps: List<AppEntry>, size: Dp, style: IconStyle, onOpen: () -> Unit) {
    val gap = size * 0.1f
    val mini = (size - gap) / 2
    Column(
        Modifier.size(size).clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClickLabel = "Open folder",
            onClick = onOpen,
        ).a11yLabel("Open folder"),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        for (row in 0 until 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (col in 0 until 2) {
                    Box(Modifier.size(mini)) {
                        apps.getOrNull(row * 2 + col)?.let { AppIcon(it, mini, style) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryFolderSheet(
    folder: LibraryFolder,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onClose: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<AppEntry?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Close folder",
                onClick = onClose,
            )
            .a11yLabel("Close folder"),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    folder.title,
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val actionLabel = if (editing) "Done" else "Move Apps"
                AccessibleTextButton(
                    label = actionLabel,
                    background = Color.Transparent,
                    onClick = {
                        editing = !editing
                        moving = null
                    },
                ) {
                    Text(
                        actionLabel,
                        color = Color(0xFF0A84FF),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (editing) {
                Text(
                    "Tap an app to put it in another folder.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .glass(corner = 34.dp, tint = Color.White.copy(alpha = 0.10f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 18.dp),
            ) {
                folder.apps.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        for (col in 0 until 4) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                row.getOrNull(col)?.let { app ->
                                    if (editing) {
                                        AppCell(app, style, onLaunch = { moving = it }, onLongPress = { moving = it })
                                    } else {
                                        AppCell(app, style, onLaunch, onLongPress)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        moving?.let { app ->
            MoveSheet(
                app = app,
                current = folder.title,
                onPick = { category ->
                    HomePrefs.moveInLibrary(app.packageName, category)
                    moving = null
                },
                onDismiss = { moving = null },
            )
        }
    }
}

/** "Move “App” to…": every App Library folder, plus back to the automatic one. */
@Composable
private fun MoveSheet(
    app: AppEntry,
    current: String,
    onPick: (LibraryCategory?) -> Unit,
    onDismiss: () -> Unit,
) {
    val moved = HomePrefs.libraryMoves.collectAsState().value.containsKey(app.packageName)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Dismiss",
                onClick = onDismiss,
            )
            .a11yLabel("Dismiss"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 40.dp)
                .fillMaxWidth()
                .glass(corner = 26.dp, tint = Color(0xFF1C1C1E).copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 14.dp),
        ) {
            Text(
                "Move \u201c${app.label}\u201d to",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            )
            Column(Modifier.height(360.dp).verticalScroll(rememberScrollState())) {
                LibraryCategory.entries.forEach { category ->
                    val here = category.title == current
                    Text(
                        category.title + if (here) "  \u2713" else "",
                        color = if (here) Color(0xFF0A84FF) else Color.White,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(role = Role.Button, onClickLabel = category.title) { onPick(category) }
                            .a11yLabel(category.title + if (here) ", selected" else "")
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    )
                }
                if (moved) {
                    Text(
                        "Sort Automatically",
                        color = Color(0xFFFF9F0A),
                        fontSize = 16.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable(role = Role.Button, onClickLabel = "Sort automatically") { onPick(null) }
                                .a11yLabel("Sort automatically")
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                    )
                }
            }
        }
    }
}

/** Search field focused: an A–Z list of every app, filtered as you type. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibrarySearch(
    apps: List<AppEntry>,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onCancel: () -> Unit,
    simple: Boolean = false,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(simple) {
        if (!simple) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    val shown = remember(apps, query) {
        val q = query.trim().lowercase()
        apps.filter { q.isEmpty() || it.label.lowercase().contains(q) }.sortedBy { it.label.lowercase() }
    }
    val sections = remember(shown) {
        shown.groupBy { it.label.firstOrNull()?.uppercaseChar()?.takeIf { c -> c.isLetter() } ?: '#' }.toSortedMap()
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .glass(corner = 24.dp, tint = Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MagnifyingGlass(Color.White.copy(alpha = 0.7f), 15.dp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("App Library", color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it.take(40) },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontFamily = AppFont),
                        cursorBrush = SolidColor(Color(0xFF0A84FF)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            }
            if (!simple) {
                Text(
                    "Cancel",
                    color = Color.White,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(start = 12.dp)
                        .clickable(role = Role.Button, onClickLabel = "Cancel") {
                            keyboard?.hide()
                            onCancel()
                        }
                        .a11yLabel("Cancel"),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            sections.forEach { (letter, group) ->
                item(key = "h-$letter") {
                    Text(
                        letter.toString(),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp),
                    )
                }
                group.forEach { app ->
                    item(key = "a-" + app.key) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .combinedClickable(
                                    onClickLabel = app.label,
                                    onClick = {
                                        keyboard?.hide()
                                        onLaunch(app)
                                    },
                                    onLongClick = { onLongPress(app) },
                                )
                                .a11yLabel(app.label)
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(app, 40.dp, style)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                app.label,
                                color = Color.White,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
}

private fun loadInfo(context: Context, apps: List<AppEntry>): Map<String, LibraryInfo> {
    val pm = context.packageManager
    return apps.map { it.packageName }.distinct().associateWith { pkg ->
        runCatching {
            val ai = pm.getApplicationInfo(pkg, 0)
            val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val installed = runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(0L)
            val label = apps.firstOrNull { it.packageName == pkg }?.label.orEmpty()
            LibraryInfo(LibraryRules.categorise(pkg, label, ai.category, system), installed, system)
        }.getOrDefault(LibraryInfo(LibraryCategory.Other, 0L, false))
    }
}

/** Suggestions, Recently Added, then one folder per category that has apps. */
private fun libraryFolders(
    apps: List<AppEntry>,
    info: Map<String, LibraryInfo>,
    launches: Map<String, Int>,
    moves: Map<String, Int>,
): List<LibraryFolder> {
    if (apps.isEmpty()) return emptyList()
    val byUse = compareByDescending<AppEntry> { launches[it.key] ?: 0 }.thenBy { it.label.lowercase() }
    val out = mutableListOf<LibraryFolder>()
    val suggested = apps.filter { (launches[it.key] ?: 0) > 0 }.sortedWith(byUse).take(8)
    out += LibraryFolder("Suggestions", suggested.ifEmpty { apps.sortedBy { it.label.lowercase() }.take(4) })
    val recent = apps
        .filter { info[it.packageName]?.system == false }
        .sortedByDescending { info[it.packageName]?.installedAt ?: 0L }
        .take(8)
    if (recent.isNotEmpty()) out += LibraryFolder("Recently Added", recent)
    if (info.isEmpty()) return out
    val grouped = apps.groupBy { app ->
        moves[app.packageName]?.let { LibraryCategory.entries.getOrNull(it) }
            ?: info[app.packageName]?.category
            ?: LibraryCategory.Other
    }
    LibraryCategory.entries.forEach { category ->
        val list = grouped[category].orEmpty()
        if (list.isNotEmpty()) out += LibraryFolder(category.title, list.sortedWith(byUse))
    }
    return out
}
