package com.liquidglass.suite.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Icon
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.liquidglass.suite.R
import com.liquidglass.suite.weather.WeatherRepo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        AppRepository.load(context)
        LayoutStore.init(context)
        HomePrefs.init(context)
    }

    val apps by AppRepository.apps.collectAsState()
    val folders by LayoutStore.folders.collectAsState()
    val dockKeys by LayoutStore.dock.collectAsState()
    val order by LayoutStore.order.collectAsState()
    val widgets by LayoutStore.widgets.collectAsState()
    val style by HomePrefs.iconStyle.collectAsState()

    var searching by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(HomePanel.None) }
    var menuApp by remember { mutableStateOf<AppEntry?>(null) }
    var openFolder by remember { mutableStateOf<Folder?>(null) }
    var defaultHome by remember { mutableStateOf(isDefaultHome(context)) }
    // iOS jiggle mode: long-press the home screen, then drag, add (+) or remove (–).
    var editing by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf(false) }
    var resizing by remember { mutableStateOf<HomeWidget?>(null) }

    val byKey = remember(apps) { apps.associateBy { it.key } }

    val dockApps = remember(dockKeys, apps) {
        val pinned = dockKeys.mapNotNull { byKey[it] }.take(4)
        val filler = apps.filter { it.key !in dockKeys && pinned.none { p -> p.key == it.key } }
        (pinned + filler).take(4)
    }

    val items = remember(order, apps, folders, widgets) { HomeGrid.items(order, apps, folders, widgets) }
    val tokens = remember(items) { items.map { HomeGrid.token(it) } }
    val spots = remember(items) { HomeGrid.pack(items.map { HomeGrid.span(it) }) }
    val pageCount = HomeGrid.pageCount(spots)
    val pagerState = rememberPagerState(pageCount = { pageCount + 1 })

    val kinds = remember(widgets) { widgets.map { it.kind }.toSet() }
    val widgetData = rememberHomeWidgetData(kinds)
    val clear = style == IconStyle.Clear

    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    LaunchedEffect(Unit) {
        defaultHome = isDefaultHome(context)
    }

    BackHandler(enabled = editing) { editing = false }

    Box(
        Modifier
            .fillMaxSize()
            // Pull down for a panel. The right corner is Control Centre, the rest
            // of the screen is Notification Centre, the way iOS splits it.
            .pointerInput(editing) {
                if (editing) return@pointerInput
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
            if (editing) {
                EditBar(onAdd = { gallery = true }, onDone = { editing = false })
            } else {
                TopBar(
                    defaultHome = defaultHome,
                    onSettings = onOpenSettings,
                    onSetDefault = { defaultHome = openHomeSettings(context) },
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                key = { it },
            ) { page ->
                if (page < pageCount) {
                    GridPage(
                        page = page,
                        items = items,
                        tokens = tokens,
                        spots = spots,
                        byKey = byKey,
                        style = style,
                        widgetData = widgetData,
                        editing = editing,
                        onEdit = { editing = it },
                        onLaunch = { AppRepository.launch(context, it) },
                        onAppMenu = { menuApp = it },
                        onFolder = { openFolder = it },
                        onWidget = { widget ->
                            if (editing) {
                                resizing = widget
                            } else {
                                openWidget(
                                    context = context,
                                    widget = widget,
                                    data = widgetData,
                                    ask = { askPermissions.launch(it) },
                                    refreshWeather = { scope.launch { WeatherRepo.refresh(context, force = true) } },
                                )
                            }
                        },
                        onRemoveWidget = { LayoutStore.removeWidget(it.id) },
                        onRemoveFolder = { LayoutStore.deleteFolder(it.id) },
                        onDrop = { token, row, col ->
                            LayoutStore.setOrder(HomeGrid.dropTarget(tokens, spots, token, page, row, col))
                        },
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

            PageDots(page = pagerState.currentPage, count = pageCount + 1)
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
                onEdit = { editing = true; menuApp = null },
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

        if (gallery) {
            WidgetGallery(
                data = widgetData,
                clear = clear,
                onDismiss = { gallery = false },
                onAdd = { kind, size ->
                    val page = pagerState.currentPage.coerceAtMost(pageCount - 1)
                    val index = spots.indexOfFirst { it.page == page }.takeIf { it >= 0 } ?: tokens.size
                    LayoutStore.addWidget(kind, size, tokens, index)
                    gallery = false
                },
            )
        }

        val sizing = resizing
        if (sizing != null) {
            WidgetSizeSheet(
                kind = sizing.kind,
                initial = sizing.size,
                data = widgetData,
                clear = clear,
                confirm = "Done",
                onDismiss = { resizing = null },
                onConfirm = { size ->
                    LayoutStore.resizeWidget(sizing.id, size)
                    resizing = null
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

/**
 * One home page: a 4 × 6 grid where apps take one cell and widgets 2 × 2,
 * 4 × 2 or 4 × 4. In jiggle mode every item wiggles and can be dragged to a
 * new cell; widgets and folders get a remove badge.
 */
@Composable
private fun GridPage(
    page: Int,
    items: List<HomeItem>,
    tokens: List<String>,
    spots: List<GridSpot>,
    byKey: Map<String, AppEntry>,
    style: IconStyle,
    widgetData: HomeWidgetData,
    editing: Boolean,
    onEdit: (Boolean) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onAppMenu: (AppEntry) -> Unit,
    onFolder: (Folder) -> Unit,
    onWidget: (HomeWidget) -> Unit,
    onRemoveWidget: (HomeWidget) -> Unit,
    onRemoveFolder: (Folder) -> Unit,
    onDrop: (token: String, row: Int, col: Int) -> Unit,
) {
    val density = LocalDensity.current
    val onPage = remember(spots, page) { spots.indices.filter { spots[it].page == page } }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        val cellW = maxWidth / HomeGrid.COLS
        val cellH = maxHeight / HomeGrid.ROWS
        val cellWpx = with(density) { cellW.toPx() }
        val cellHpx = with(density) { cellH.toPx() }

        // Empty space: long-press starts jiggle mode, a tap ends it.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(editing, onPage, cellWpx, cellHpx) {
                    fun onItem(offset: Offset): Boolean {
                        val row = (offset.y / cellHpx).toInt()
                        val col = (offset.x / cellWpx).toInt()
                        return onPage.any { spots[it].contains(row, col) }
                    }
                    detectTapGestures(
                        onTap = { offset -> if (editing && !onItem(offset)) onEdit(false) },
                        onLongPress = { offset -> if (!editing && !onItem(offset)) onEdit(true) },
                    )
                }
        )

        onPage.forEachIndexed { order, index ->
            val token = tokens[index]
            val spot = spots[index]
            key(token) {
                GridItem(
                    spot = spot,
                    cellW = cellW,
                    cellH = cellH,
                    cellWpx = cellWpx,
                    cellHpx = cellHpx,
                    editing = editing,
                    seed = order,
                    removable = items[index] !is HomeItem.AppItem,
                    onRemove = {
                        when (val item = items[index]) {
                            is HomeItem.WidgetItem -> onRemoveWidget(item.widget)
                            is HomeItem.FolderItem -> onRemoveFolder(item.folder)
                            is HomeItem.AppItem -> Unit
                        }
                    },
                    onDrop = { row, col -> onDrop(token, row, col) },
                ) {
                    when (val item = items[index]) {
                        is HomeItem.AppItem -> AppCell(item.app, style, onLaunch, onAppMenu, editing)
                        is HomeItem.FolderItem -> FolderCell(
                            folder = item.folder,
                            members = item.folder.keys.mapNotNull { byKey[it] },
                            style = style,
                            editing = editing,
                            onClick = { onFolder(item.folder) },
                            onLongPress = { onEdit(true) },
                        )
                        is HomeItem.WidgetItem -> WidgetCell(
                            widget = item.widget,
                            data = widgetData,
                            clear = style == IconStyle.Clear,
                            onClick = { onWidget(item.widget) },
                            onLongPress = { if (!editing) onEdit(true) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GridItem(
    spot: GridSpot,
    cellW: Dp,
    cellH: Dp,
    cellWpx: Float,
    cellHpx: Float,
    editing: Boolean,
    seed: Int,
    removable: Boolean,
    onRemove: () -> Unit,
    onDrop: (row: Int, col: Int) -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val target = Offset(spot.col * cellWpx, spot.row * cellHpx)
    val base = remember { Animatable(target, Offset.VectorConverter) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    val currentSpot by rememberUpdatedState(spot)
    val currentDrop by rememberUpdatedState(onDrop)

    LaunchedEffect(target) {
        if (!dragging) base.animateTo(target, spring(dampingRatio = 0.8f, stiffness = 500f))
    }

    val wiggle = if (editing && !dragging) rememberWiggle(seed, if (spot.cols > 1) 0.7f else 1.8f) else 0f
    val lift by animateFloatAsState(if (dragging) 1.08f else 1f, label = "lift")

    Box(
        Modifier
            .offset { IntOffset((base.value.x + drag.x).roundToInt(), (base.value.y + drag.y).roundToInt()) }
            .size(cellW * spot.cols, cellH * spot.rows)
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                rotationZ = wiggle
                scaleX = lift
                scaleY = lift
            }
            .pointerInput(editing, cellWpx, cellHpx) {
                if (!editing) return@pointerInput
                detectDragGestures(
                    onDragStart = { dragging = true },
                    onDrag = { change, amount ->
                        change.consume()
                        drag += amount
                    },
                    onDragEnd = {
                        val s = currentSpot
                        val x = base.value.x + drag.x
                        val y = base.value.y + drag.y
                        val col = ((x + cellWpx / 2f) / cellWpx).toInt().coerceIn(0, HomeGrid.COLS - s.cols)
                        val row = ((y + cellHpx / 2f) / cellHpx).toInt().coerceIn(0, HomeGrid.ROWS - s.rows)
                        val landed = base.value + drag
                        drag = Offset.Zero
                        dragging = false
                        currentDrop(row, col)
                        scope.launch {
                            base.snapTo(landed)
                            // Let the new order land, then settle into the item's (new) cell.
                            delay(48L)
                            val now = currentSpot
                            base.animateTo(Offset(now.col * cellWpx, now.row * cellHpx), spring(dampingRatio = 0.8f, stiffness = 500f))
                        }
                    },
                    onDragCancel = {
                        val landed = base.value + drag
                        scope.launch {
                            base.snapTo(landed)
                            base.animateTo(Offset(currentSpot.col * cellWpx, currentSpot.row * cellHpx))
                        }
                        drag = Offset.Zero
                        dragging = false
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (editing && removable) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 2.dp, top = 2.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF5A5A60).copy(alpha = 0.92f))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_cc_remove), "Remove", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/** The iOS jiggle: a quick rotation back and forth, slightly out of step per item. */
@Composable
private fun rememberWiggle(seed: Int, degrees: Float): Float {
    val transition = rememberInfiniteTransition(label = "jiggle")
    val angle by transition.animateFloat(
        initialValue = if (seed % 2 == 0) -degrees else degrees,
        targetValue = if (seed % 2 == 0) degrees else -degrees,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 120 + (seed % 3) * 18, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "jiggleAngle",
    )
    return angle
}

@Composable
private fun WidgetCell(
    widget: HomeWidget,
    data: HomeWidgetData,
    clear: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp)
            .padding(top = 6.dp, bottom = 2.dp)
            .pointerInput(widget.id) {
                detectTapGestures(onTap = { onClick() }, onLongPress = { onLongPress() })
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HomeWidgetView(widget, data, clear, Modifier.weight(1f))
        Spacer(Modifier.height(4.dp))
        Text(
            text = widgetLabel(widget.kind),
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun AppCell(
    app: AppEntry,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    editing: Boolean = false,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(app.key, editing) {
            if (editing) return@pointerInput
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
    editing: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(folder.id, editing) {
            if (editing) return@pointerInput
            detectTapGestures(onTap = { onClick() }, onLongPress = { onLongPress() })
        },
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

/** Jiggle-mode bar: + opens the widget gallery, Done leaves jiggle mode. */
@Composable
private fun EditBar(onAdd: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
                .border(0.8.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_cc_add), "Add widget", tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "Done",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
                .border(0.8.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onDone)
                .padding(horizontal = 18.dp, vertical = 8.dp),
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
    onEdit: () -> Unit,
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
            MenuRow("Edit Home Screen") { onEdit() }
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
