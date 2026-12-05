package com.liquidglass.suite.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liquidglass.suite.ui.AppFont
import com.liquidglass.suite.ui.ControlCenter

private val DockShape = RoundedCornerShape(34.dp)
private val Dim = Color(0xFFC7CCD6)

/** Which of the two iOS panels is pulled down, if any. */
private enum class HomePanel { None, Notification, Control }

@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        AppRepository.load(context)
        LayoutStore.init(context)
        HomePrefs.init(context)
    }

    val apps by AppRepository.apps.collectAsState()
    val folders by LayoutStore.folders.collectAsState()
    val dockKeys by LayoutStore.dock.collectAsState()
    val style by HomePrefs.iconStyle.collectAsState()

    var searching by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(HomePanel.None) }
    var menuApp by remember { mutableStateOf<AppEntry?>(null) }
    var openFolder by remember { mutableStateOf<Folder?>(null) }
    var defaultHome by remember { mutableStateOf(isDefaultHome(context)) }

    val byKey = remember(apps) { apps.associateBy { it.key } }

    val dockApps = remember(dockKeys, apps) {
        val pinned = dockKeys.mapNotNull { byKey[it] }.take(4)
        val filler = apps.filter { it.key !in dockKeys && pinned.none { p -> p.key == it.key } }
        (pinned + filler).take(4)
    }

    val pages = remember(apps, folders) { buildPages(apps, folders) }
    val pagerState = rememberPagerState(pageCount = { pages.size + 1 })

    LaunchedEffect(Unit) {
        defaultHome = isDefaultHome(context)
    }

    Box(
        Modifier
            .fillMaxSize()
            // Pull down for a panel. The right corner is Control Centre, the rest
            // of the screen is Notification Centre, the way iOS splits it.
            .pointerInput(Unit) {
                var pulled = 0f
                var fromRight = false
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        pulled = 0f
                        fromRight = offset.x > size.width * 0.62f
                    },
                    onVerticalDrag = { _, delta -> pulled += delta },
                    onDragEnd = {
                        if (pulled > 130f) {
                            panel = if (fromRight) HomePanel.Control else HomePanel.Notification
                        }
                        pulled = 0f
                    },
                )
            }
    ) {
        // Legibility scrim over the user's wallpaper.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.55f),
                        0.25f to Color.Black.copy(alpha = 0.10f),
                        0.75f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Black.copy(alpha = 0.55f),
                    )
                )
        )

        // Frosted home screen behind an open panel, like iOS (Android 12+).
        val panelBlur by animateDpAsState(
            targetValue = if (panel == HomePanel.None) 0.dp else 28.dp,
            label = "panelBlur",
        )

        Column(
            Modifier
                .fillMaxSize()
                .blur(panelBlur)
                .navigationBarsPadding(),
        ) {
            // Android's own status bar is shown (transparent) above the home screen.
            Spacer(Modifier.statusBarsPadding())
            TopBar(
                defaultHome = defaultHome,
                onSettings = onOpenSettings,
                onSetDefault = { defaultHome = openHomeSettings(context) },
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                key = { it },
            ) { page ->
                if (page < pages.size) {
                    AppPage(
                        items = pages[page],
                        byKey = byKey,
                        style = style,
                        onLaunch = { AppRepository.launch(context, it) },
                        onLongPress = { menuApp = it },
                        onFolder = { openFolder = it },
                    )
                } else {
                    AppLibrary(
                        apps = apps,
                        style = style,
                        onLaunch = { AppRepository.launch(context, it) },
                        onLongPress = { menuApp = it },
                    )
                }
            }

            PageDots(page = pagerState.currentPage, count = pages.size + 1)
            Spacer(Modifier.height(10.dp))
            SearchPill { searching = true }
            Spacer(Modifier.height(10.dp))
            Dock(
                apps = dockApps,
                style = style,
                onLaunch = { AppRepository.launch(context, it) },
                onLongPress = { menuApp = it },
            )
            Spacer(Modifier.height(12.dp))
        }

        if (searching) {
            SearchOverlay(
                apps = apps,
                style = style,
                onDismiss = { searching = false },
                onLaunch = { AppRepository.launch(context, it) },
                onLongPress = { searching = false; menuApp = it },
            )
        }

        val menu = menuApp
        if (menu != null) {
            AppMenu(
                app = menu,
                folders = folders,
                pinned = menu.key in dockKeys,
                onDismiss = { menuApp = null },
                onOpen = { AppRepository.launch(context, menu); menuApp = null },
                onInfo = { openAppInfo(context, menu); menuApp = null },
                onPin = {
                    if (menu.key in dockKeys) LayoutStore.unpin(menu.key) else LayoutStore.pin(menu.key)
                    menuApp = null
                },
                onNewFolder = {
                    LayoutStore.createFolder("Utilities", menu.key)
                    menuApp = null
                },
                onAddToFolder = { folder ->
                    LayoutStore.addToFolder(menu.key, folder.id)
                    menuApp = null
                },
            )
        }

        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = panel == HomePanel.Notification,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            ) {
                NotificationCentre(onDismiss = { panel = HomePanel.None })
            }
            AnimatedVisibility(
                visible = panel == HomePanel.Control,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            ) {
                ControlCenter(onDismiss = { panel = HomePanel.None })
            }
        }

        val folder = openFolder
        if (folder != null) {
            FolderDialog(
                folder = folder,
                members = folder.keys.mapNotNull { byKey[it] },
                style = style,
                onDismiss = { openFolder = null },
                onLaunch = { AppRepository.launch(context, it) },
                onDelete = { LayoutStore.deleteFolder(folder.id); openFolder = null },
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Pages                                                               */
/* ------------------------------------------------------------------ */

private fun buildPages(apps: List<AppEntry>, folders: List<Folder>): List<List<HomeItem>> {
    val grouped = folders.flatMap { it.keys }.toSet()
    val items = buildList<HomeItem> {
        folders.forEach { add(HomeItem.FolderItem(it)) }
        apps.filter { it.key !in grouped }.forEach { add(HomeItem.AppItem(it)) }
    }
    if (items.isEmpty()) return listOf(emptyList())
    return items.chunked(24)
}

@Composable
private fun AppPage(
    items: List<HomeItem>,
    byKey: Map<String, AppEntry>,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onFolder: (Folder) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        for (row in 0 until 6) {
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (col in 0 until 4) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        when (val item = items.getOrNull(row * 4 + col)) {
                            is HomeItem.AppItem -> AppCell(item.app, style, onLaunch, onLongPress)
                            is HomeItem.FolderItem -> FolderCell(
                                folder = item.folder,
                                members = item.folder.keys.mapNotNull { byKey[it] },
                                style = style,
                                onClick = { onFolder(item.folder) },
                            )
                            null -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCell(
    app: AppEntry,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(app.key) {
            detectTapGestures(
                onTap = { onLaunch(app) },
                onLongPress = { onLongPress(app) },
            )
        },
    ) {
        AppIcon(app, 58.dp, style)
        Spacer(Modifier.height(5.dp))
        Text(
            text = app.label,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(70.dp),
        )
    }
}

@Composable
private fun FolderCell(
    folder: Folder,
    members: List<AppEntry>,
    style: IconStyle,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(folder.id) { detectTapGestures(onTap = { onClick() }) },
    ) {
        FolderIcon(folder, members, 58.dp, style)
        Spacer(Modifier.height(5.dp))
        Text(
            text = folder.name,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(70.dp),
        )
    }
}

@Composable
private fun Dock(
    apps: List<AppEntry>,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(DockShape)
                .background(Color.White.copy(alpha = 0.13f))
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), DockShape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            apps.forEach { app ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.pointerInput(app.key) {
                            detectTapGestures(
                                onTap = { onLaunch(app) },
                                onLongPress = { onLongPress(app) },
                            )
                        }
                    ) {
                        AppIcon(app, 56.dp, style)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageDots(page: Int, count: Int) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == page) Color.White.copy(alpha = 0.92f)
                        else Color.White.copy(alpha = 0.32f)
                    )
            )
        }
    }
}

@Composable
private fun SearchPill(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(12.dp)) {
                val stroke = size.minDimension * 0.12f
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = size.minDimension * 0.32f,
                    center = Offset(size.width * 0.42f, size.height * 0.42f),
                    style = Stroke(stroke),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(size.width * 0.64f, size.height * 0.64f),
                    end = Offset(size.width * 0.88f, size.height * 0.88f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            Spacer(Modifier.width(7.dp))
            Text("Search", color = Color.White.copy(alpha = 0.9f), fontSize = 12.5.sp)
        }
    }
}

/* ------------------------------------------------------------------ */
/* Top bar                                                             */
/* ------------------------------------------------------------------ */

@Composable
private fun TopBar(
    defaultHome: Boolean,
    onSettings: () -> Unit,
    onSetDefault: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!defaultHome) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onSetDefault)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF30D158)))
                Spacer(Modifier.width(7.dp))
                Text("Set as home app", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .clickable(onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(15.dp)) {
                val stroke = size.minDimension * 0.13f
                drawCircle(
                    color = Color.White,
                    radius = size.minDimension * 0.22f,
                    style = Stroke(stroke),
                )
                repeat(8) { index ->
                    val angle = index * (Math.PI / 4).toFloat()
                    val inner = size.minDimension * 0.32f
                    val outer = size.minDimension * 0.46f
                    drawLine(
                        color = Color.White,
                        start = Offset(
                            size.width / 2f + inner * kotlin.math.cos(angle),
                            size.height / 2f + inner * kotlin.math.sin(angle),
                        ),
                        end = Offset(
                            size.width / 2f + outer * kotlin.math.cos(angle),
                            size.height / 2f + outer * kotlin.math.sin(angle),
                        ),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* App library                                                         */
/* ------------------------------------------------------------------ */

@Composable
private fun AppLibrary(
    apps: List<AppEntry>,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
) {
    val sections = remember(apps) {
        apps.groupBy { it.label.take(1).uppercase() }.toSortedMap()
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Text(
                text = "App Library",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        }
        sections.forEach { (letter, group) ->
            item(key = "header-$letter") {
                Text(
                    text = letter,
                    color = Dim,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            group.chunked(4).forEachIndexed { index, rowApps ->
                item(key = "row-$letter-$index") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        for (col in 0 until 4) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                rowApps.getOrNull(col)?.let { app ->
                                    AppCell(app, style, onLaunch, onLongPress)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

/* ------------------------------------------------------------------ */
/* Search                                                              */
/* ------------------------------------------------------------------ */

@Composable
private fun SearchOverlay(
    apps: List<AppEntry>,
    style: IconStyle,
    onDismiss: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query, apps) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query, true) }
    }
    val focus = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(16.dp)
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = AppFont),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text("Search apps", color = Dim, fontSize = 15.sp)
                            }
                            inner()
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Cancel",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        modifier = Modifier.clickable(onClick = onDismiss),
                    )
                }

                Spacer(Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(results, key = { it.key }) { app ->
                        AppCell(app, style, onLaunch, onLongPress)
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/* ------------------------------------------------------------------ */
/* Menus                                                               */
/* ------------------------------------------------------------------ */

@Composable
private fun AppMenu(
    app: AppEntry,
    folders: List<Folder>,
    pinned: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onInfo: () -> Unit,
    onPin: () -> Unit,
    onNewFolder: () -> Unit,
    onAddToFolder: (Folder) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xF21A1B20))
                .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app, 40.dp, IconStyle.Glass)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(app.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(app.packageName, color = Dim, fontSize = 10.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.height(12.dp))
            MenuRow("Open") { onOpen() }
            MenuRow(if (pinned) "Remove from dock" else "Add to dock") { onPin() }
            MenuRow("New folder with this app") { onNewFolder() }
            folders.forEach { folder ->
                MenuRow("Move to \u201C${folder.name}\u201D") { onAddToFolder(folder) }
            }
            MenuRow("App info") { onInfo() }
        }
    }
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 13.5.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
    )
}

@Composable
private fun FolderDialog(
    folder: Folder,
    members: List<AppEntry>,
    style: IconStyle,
    onDismiss: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onDelete: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xF214161B))
                .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(folder.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            for (row in 0 until 3) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    for (col in 0 until 3) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            members.getOrNull(row * 3 + col)?.let { app ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .padding(vertical = 6.dp)
                                        .pointerInput(app.key) {
                                            detectTapGestures(onTap = { onLaunch(app) })
                                        },
                                ) {
                                    AppIcon(app, 48.dp, style)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = app.label,
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(70.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Delete folder",
                color = Color(0xFFFF6B6B),
                fontSize = 12.5.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Helpers                                                             */
/* ------------------------------------------------------------------ */

private fun isDefaultHome(context: android.content.Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    return resolved?.activityInfo?.packageName == context.packageName
}

private fun openHomeSettings(context: android.content.Context): Boolean {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
    return isDefaultHome(context)
}

private fun openAppInfo(context: android.content.Context, app: AppEntry) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", app.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
