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
import androidx.compose.foundation.layout.widthIn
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liquidglass.suite.ui.AppFont
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.a11yClickAction
import androidx.compose.runtime.CompositionLocalProvider
import com.liquidglass.suite.ui.Backdrop
import com.liquidglass.suite.ui.BackdropArea
import com.liquidglass.suite.ui.BlurArea
import com.liquidglass.suite.ui.GlassArea
import com.liquidglass.suite.ui.LocalBackdrop
import com.liquidglass.suite.ui.LocalGlassStyle
import com.liquidglass.suite.ui.backdropArea
import com.liquidglass.suite.ui.glass
import com.liquidglass.suite.ui.rememberBackdropImages
import com.liquidglass.suite.ui.rememberGlassStyle
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import com.liquidglass.suite.ui.ControlCenter
import com.liquidglass.suite.ui.FrostedBackdrop
import com.liquidglass.suite.ui.FrostedLayer
import com.liquidglass.suite.ui.GlassPrefs
import com.liquidglass.suite.ui.UiPrefs
import com.liquidglass.suite.ui.WallpaperBlurEffect
import com.liquidglass.suite.ui.motionBlur

private val DockCorner = 38.dp
private val Dim = Color(0xFFC7CCD6)

/** Which of the two iOS panels is pulled down, if any. */
private enum class HomePanel { None, Notification, Control }

@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val simpleUi = UiPrefs.simple

    LaunchedEffect(Unit) {
        AppRepository.load(context)
        LayoutStore.init(context)
        HomePrefs.init(context)
    }

    // iOS 27 Focus Home Screens: swap layouts when Do Not Disturb (or a
    // Samsung Mode) turns on or off, and on the schedule while home is open.
    val focusLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(focusLifecycle) {
        focusLifecycle.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                FocusHome.evaluate(context)
                delay(30_000L)
            }
        }
    }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: android.content.Intent?) {
                FocusHome.evaluate(context)
            }
        }
        val filter = android.content.IntentFilter(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val apps by AppRepository.apps.collectAsState()
    val folders by LayoutStore.folders.collectAsState()
    val dockKeys by LayoutStore.dock.collectAsState()
    val order by LayoutStore.order.collectAsState()
    val widgets by LayoutStore.widgets.collectAsState()
    val hidden by LayoutStore.hidden.collectAsState()
    val style by HomePrefs.iconStyle.collectAsState()
    val large by HomePrefs.largeIcons.collectAsState()
    val iphoneIcons by HomePrefs.iosIcons.collectAsState()

    var searching by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(HomePanel.None) }
    var menuApp by remember { mutableStateOf<AppEntry?>(null) }
    val menuAnchor = PressedIcon.rect
    var openFolder by remember { mutableStateOf<Folder?>(null) }
    var defaultHome by remember { mutableStateOf(isDefaultHome(context)) }
    // iOS jiggle mode: long-press the home screen, then drag, add (+) or remove (–).
    var editing by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf(false) }
    var resizing by remember { mutableStateOf<HomeWidget?>(null) }
    var customising by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<AppEntry?>(null) }

    val byKey = remember(apps) { apps.associateBy { it.key } }

    // The iPhone's own first Home Screen (see HomeDefaults): applied once on
    // this version, and again from Settings → Launcher → Reset Home Screen.
    val freshNeeded by LayoutStore.freshNeeded.collectAsState()
    LaunchedEffect(apps.isNotEmpty(), freshNeeded) {
        if (apps.isEmpty() || !freshNeeded) return@LaunchedEffect
        val fresh = withContext(Dispatchers.Default) { HomeDefaults.build(context, apps) }
        LayoutStore.applyFresh(fresh)
        // iOS 26 Liquid Glass: clear icons.
        HomePrefs.setIconStyle(IconStyle.Clear)
    }
    val dockApps = remember(dockKeys, apps) { dockKeys.mapNotNull { byKey[it] }.take(4) }

    // Like iOS, an app in the dock is not on the pages too, and removed apps
    // live on only in the App Library. Simple mode keeps every app except the
    // dock apps, but flattens folders/widgets into a plain app grid.
    val offPages = remember(hidden, dockApps) { hidden + dockApps.map { it.key } }
    val items = remember(order, apps, folders, widgets, offPages, dockApps, simpleUi) {
        if (simpleUi) {
            HomeGrid.simpleItems(order, apps, dockApps.map { it.key }.toSet())
        } else {
            HomeGrid.items(order, apps, folders, widgets, offPages)
        }
    }
    val tokens = remember(items) { items.map { HomeGrid.token(it) } }
    val spots = remember(items) { HomeGrid.pack(items.map { HomeGrid.span(it) }) }
    val pageCount = HomeGrid.pageCount(spots)
    // Full UI: Today View, Home pages, App Library. Simple UI: Home pages and
    // a flat App Library only, with no widget or folder browsing to learn.
    val showToday = !simpleUi
    val firstHomePage = if (showToday) 1 else 0
    val pagerPageCount = pageCount + if (showToday) 2 else 1
    val pagerState = rememberPagerState(initialPage = firstHomePage, pageCount = { pagerPageCount })
    LaunchedEffect(simpleUi) {
        val target = firstHomePage.coerceIn(0, pagerPageCount - 1)
        if (pagerState.currentPage != target || pagerState.currentPage >= pagerPageCount) {
            pagerState.scrollToPage(target)
        }
    }
    val todayWidgets by LayoutStore.today.collectAsState()
    var todayEditing by remember { mutableStateOf(false) }
    var galleryForToday by remember { mutableStateOf(false) }

    val kinds = remember(widgets, todayWidgets) { (widgets + todayWidgets).map { it.kind }.toSet() }
    val widgetData = rememberHomeWidgetData(kinds)
    val clear = style == IconStyle.Clear

    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    LaunchedEffect(Unit) {
        defaultHome = isDefaultHome(context)
    }

    // Phones without window blur (Samsung): screenshot + blur just before a
    // panel opens, so it still sits on frosted glass. See FrostedBackdrop.
    var capturing by remember { mutableStateOf(false) }
    fun frostThen(action: () -> Unit) {
        if (capturing) return
        if (!FrostedBackdrop.needed(context) || !FrostedBackdrop.canCapture()) {
            action()
            return
        }
        capturing = true
        scope.launch {
            FrostedBackdrop.capture(context)
            capturing = false
            action()
        }
    }
    // Control Centre / Notification Centre follow the finger like iOS: the
    // panel slides down and the home screen blurs as far as it is pulled.
    val panelProgress = remember { Animatable(0f) }
    var shownPanel by remember { mutableStateOf(HomePanel.None) }
    val panelSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 420f)
    fun openPanel(target: HomePanel) = frostThen {
        shownPanel = target
        panel = target
        scope.launch { panelProgress.animateTo(1f, panelSpring) }
    }
    LaunchedEffect(panel) {
        if (panel == HomePanel.None && shownPanel != HomePanel.None) {
            panelProgress.animateTo(0f, panelSpring)
            if (panel == HomePanel.None) shownPanel = HomePanel.None
        }
    }

    // iOS: coming back from an app, the home screen settles in from a zoom.
    val returnZoom = remember { Animatable(1f) }
    // …and opening one, it zooms in and blurs as the app grows out of its icon.
    val launchZoom = remember { Animatable(0f) }
    val homeLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val launches by HomeSignals.launches.collectAsState()
    LaunchedEffect(launches, simpleUi) {
        if (launches == 0 || simpleUi) return@LaunchedEffect
        launchZoom.animateTo(1f, tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        // The app did not open (or was very quick to close): settle back.
        kotlinx.coroutines.delay(1_200)
        if (homeLifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            launchZoom.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 300f))
        }
    }
    DisposableEffect(homeLifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && HomeReturn.launched) {
                HomeReturn.launched = false
                scope.launch {
                    launchZoom.snapTo(0f)
                    returnZoom.snapTo(0f)
                    returnZoom.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 260f))
                }
            }
        }
        homeLifecycle.lifecycle.addObserver(observer)
        onDispose { homeLifecycle.lifecycle.removeObserver(observer) }
    }
    fun openMenu(app: AppEntry) = frostThen { menuApp = app }
    fun openSearch() = frostThen { searching = true }

    // Drop the frozen picture once everything has closed (after the fade-out),
    // so the next panel never shows an old screen.
    val anythingOpen = panel != HomePanel.None || menuApp != null || searching
    LaunchedEffect(anythingOpen) {
        if (!anythingOpen && FrostedBackdrop.image != null) {
            kotlinx.coroutines.delay(400)
            FrostedBackdrop.clear()
        }
    }

    // Home button / home swipe: everything that is open closes.
    val homePresses by HomeSignals.homePresses.collectAsState()
    LaunchedEffect(homePresses) {
        if (homePresses == 0) return@LaunchedEffect
        val nothingOpen = panel == HomePanel.None && !editing && !todayEditing && menuApp == null &&
            !searching && openFolder == null
        // iOS: Home on an empty home screen goes back to the first page.
        val homePage = if (simpleUi) 0 else 1
        if (nothingOpen && pagerState.currentPage != homePage) pagerState.animateScrollToPage(homePage)
        todayEditing = false
        panel = HomePanel.None
        editing = false
        menuApp = null
        searching = false
        openFolder = null
    }

    // Swipe down from the very top-left edge: the island's corner strip catches
    // it before Samsung's panel and asks for our Notification Centre.
    val notificationPulls by HomeSignals.notificationPulls.collectAsState()
    LaunchedEffect(notificationPulls) {
        if (notificationPulls == 0) return@LaunchedEffect
        if (editing || panel == HomePanel.Notification) return@LaunchedEffect
        menuApp = null
        searching = false
        openFolder = null
        shownPanel = HomePanel.Notification
        panel = HomePanel.Notification
        panelProgress.animateTo(1f, panelSpring)
    }

    BackHandler(enabled = editing) { editing = false }
    BackHandler(enabled = todayEditing) { todayEditing = false }
    BackHandler(enabled = panel != HomePanel.None) { panel = HomePanel.None }
    BackHandler(enabled = menuApp != null) { menuApp = null }

    // Liquid Glass on the home screen (dock, folders, widgets) picks up the
    // wallpaper: the "Wallpaper for glass" picture, else the system wallpaper.
    val homeGlassStyle = rememberGlassStyle()
    val homePicture = rememberHomeGlassPicture()
    val homeImages = rememberBackdropImages(homePicture, homeGlassStyle.blur)
    val homeArea = remember { BackdropArea() }
    val homeBackdrop = remember(homeImages) { homeImages?.let { Backdrop(it, homeArea) } }
    CompositionLocalProvider(LocalBackdrop provides homeBackdrop, LocalGlassStyle provides homeGlassStyle) {
    Box(
        Modifier
            .fillMaxSize()
            .backdropArea(homeArea)
            // iOS gestures: pull down from the top edge for Notification Centre
            // (left) or Control Centre (right corner); pull down anywhere else
            // on the page for Search.
            .pointerInput(editing, panel) {
                if (editing || panel != HomePanel.None) return@pointerInput
                var pulled = 0f
                var target = HomePanel.None
                // The top strip belongs to Samsung's own panel, so start the pull
                // anywhere in the top fifth of the screen (below the status bar).
                val topZone = maxOf(140.dp.toPx(), size.height * 0.22f)
                val travel = size.height * 0.42f
                val velocity = androidx.compose.ui.input.pointer.util.VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        pulled = 0f
                        velocity.resetTracking()
                        target = when {
                            offset.y >= topZone -> HomePanel.None
                            offset.x > size.width * 0.6f -> HomePanel.Control
                            else -> HomePanel.Notification
                        }
                        if (target != HomePanel.None) {
                            shownPanel = target
                            // Samsung: freeze-frame the screen for the frosted glass
                            // before the panel has moved.
                            if (FrostedBackdrop.needed(context) && FrostedBackdrop.canCapture()) {
                                scope.launch { FrostedBackdrop.capture(context) }
                            }
                        }
                    },
                    onVerticalDrag = { change, delta ->
                        pulled += delta
                        velocity.addPosition(change.uptimeMillis, change.position)
                        if (target != HomePanel.None) {
                            change.consume()
                            scope.launch { panelProgress.snapTo((pulled / travel).coerceIn(0f, 1f)) }
                        }
                    },
                    onDragCancel = {
                        if (target != HomePanel.None) {
                            scope.launch { panelProgress.animateTo(0f, panelSpring) }
                            shownPanel = HomePanel.None
                        }
                    },
                    onDragEnd = {
                        val speed = velocity.calculateVelocity().y
                        if (target != HomePanel.None) {
                            val open = panelProgress.value > 0.35f || speed > 1200f
                            if (open) {
                                panel = target
                                scope.launch { panelProgress.animateTo(1f, panelSpring) }
                            } else {
                                scope.launch {
                                    panelProgress.animateTo(0f, panelSpring)
                                    if (panel == HomePanel.None) shownPanel = HomePanel.None
                                }
                            }
                        } else if (pulled > 110f || speed > 1400f) {
                            openSearch()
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
                    // iOS barely touches the wallpaper: a whisper of shade behind
                    // the status bar and the dock only.
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        0.12f to Color.Transparent,
                        0.86f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.20f),
                    )
                )
        )

        // Frosted home screen behind an open panel, like iOS (Android 12+): the
        // icons blur in the app and the wallpaper blurs through the window.
        // Both follow Blur & Liquid Glass → Blur strength.
        val blurStrength by GlassPrefs.blur.collectAsState()
        val otherFrost by animateFloatAsState(
            targetValue = if (menuApp != null || searching || openFolder != null) 1f else 0f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
            label = "otherFrost",
        )
        val frostLevel = maxOf(otherFrost, panelProgress.value.coerceIn(0f, 1f))
        val panelBlur = ((6f + blurStrength * 40f) * frostLevel).dp
        val frosted = frostLevel > 0.04f
        WallpaperBlurEffect(active = frosted)

        Column(
            Modifier
                .fillMaxSize()
                .blur(panelBlur)
                .graphicsLayer {
                    // Back from an app: settle in from a slight zoom (iOS).
                    val z = if (simpleUi) 1f else returnZoom.value
                    // Opening an app: the icons zoom past you and blur (iOS).
                    val l = if (simpleUi) 0f else launchZoom.value
                    val sc = (1.08f - 0.08f * z) * (1f + 0.14f * l)
                    scaleX = sc
                    scaleY = sc
                    alpha = (0.35f + 0.65f * z) * (1f - 0.45f * l)
                    motionBlur(if (simpleUi) 0f else maxOf(1f - z, l), 18.dp)
                    // A pulled panel pushes the icons back a touch.
                    val back = 1f - 0.04f * frostLevel
                    scaleX *= back
                    scaleY *= back
                }
                .navigationBarsPadding(),
        ) {
            // Android's own status bar (transparent) sits above the home screen. When
            // "Hide status bar" is on, this spacer shrinks to nothing with it.
            Spacer(Modifier.statusBarsPadding())
            if (editing) {
                EditBar(
                    onAddWidget = { gallery = true },
                    onCustomise = { customising = true },
                    onSettings = onOpenSettings,
                    onDone = { editing = false },
                )
            } else if (!defaultHome) {
                SetDefaultChip { defaultHome = openHomeSettings(context) }
            } else {
                // iOS has nothing above the icons but the status bar.
                Spacer(Modifier.height(EditBarHeight))
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                key = { it },
                // iOS paging: a soft spring that settles with a hint of bounce.
                flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapAnimationSpec = spring(dampingRatio = 0.86f, stiffness = 300f),
                ),
            ) { index ->
                val page = index - if (showToday) 1 else 0
                if (showToday && index == 0) {
                    TodayView(
                        widgets = todayWidgets,
                        data = widgetData,
                        clear = clear,
                        editing = todayEditing,
                        onSearch = { openSearch() },
                        onOpen = { widget ->
                            openWidget(
                                context = context,
                                widget = widget,
                                data = widgetData,
                                ask = { askPermissions.launch(it) },
                                refreshWeather = { scope.launch { WeatherRepo.refresh(context, force = true) } },
                            )
                        },
                        onRemove = { LayoutStore.removeTodayWidget(it.id) },
                        onAdd = {
                            galleryForToday = true
                            gallery = true
                        },
                        onEdit = { todayEditing = it },
                    )
                } else if (page < pageCount) {
                    GridPage(
                        page = page,
                        items = items,
                        tokens = tokens,
                        spots = spots,
                        byKey = byKey,
                        style = style,
                        large = large,
                        widgetData = widgetData,
                        editing = editing,
                        onEdit = { editing = it },
                        onLaunch = { AppRepository.launch(context, it) },
                        onAppMenu = { openMenu(it) },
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
                        onRemoveApp = { removing = it },
                        onDrop = { token, row, col ->
                            // iOS: drop an app on a folder to file it, a widget on
                            // a same-size widget to make a Smart Stack.
                            val targetIndex = spots.indices.firstOrNull {
                                spots[it].page == page && spots[it].contains(row, col) && tokens[it] != token
                            }
                            val target = targetIndex?.let { items[it] }
                            val dragged = items.firstOrNull { HomeGrid.token(it) == token }
                            when {
                                target is HomeItem.FolderItem && token.startsWith("app:") ->
                                    LayoutStore.addToFolder(token.removePrefix("app:"), target.folder.id)
                                target is HomeItem.WidgetItem && dragged is HomeItem.WidgetItem &&
                                    dragged.widget.size == target.widget.size ->
                                    LayoutStore.stackWidgets(target.widget.id, dragged.widget.id)
                                else -> LayoutStore.setOrder(
                                    HomeGrid.dropTarget(tokens, spots, token, page, row, col)
                                )
                            }
                        },
                        onDropBefore = { token ->
                            val lastBefore = spots.indices.lastOrNull { spots[it].page == page - 1 }
                            val order = if (lastBefore != null) {
                                HomeGrid.moveAfter(tokens, token, tokens[lastBefore])
                            } else {
                                HomeGrid.move(tokens, token, tokens.firstOrNull())
                            }
                            LayoutStore.setOrder(order)
                        },
                        onDropAfter = { token ->
                            val firstNext = spots.indices.firstOrNull { spots[it].page == page + 1 }
                            val order = if (firstNext != null) {
                                HomeGrid.move(tokens, token, tokens[firstNext])
                            } else {
                                (tokens - token) + token
                            }
                            LayoutStore.setOrder(order)
                        },
                    )
                } else {
                    AppLibraryView(
                        apps = apps,
                        style = style,
                        onLaunch = { AppRepository.launch(context, it) },
                        onLongPress = { openMenu(it) },
                    )
                }
            }

            // iOS 26: the Search pill above the dock turns into page dots while
            // the pages move (and in jiggle mode). Today View and App Library
            // show neither.
            val onHomePages = pagerState.currentPage in firstHomePage..(firstHomePage + pageCount - 1)
            val showDots = !simpleUi && (pagerState.isScrollInProgress || editing)
            val dotsLevel by animateFloatAsState(if (showDots) 1f else 0f, tween(180), label = "dotsLevel")
            // Follows the finger: fully shown on Home Screen pages, gone on Today View and App Library.
            val bottomLevel by remember(pageCount, simpleUi) {
                derivedStateOf {
                    if (simpleUi) {
                        1f
                    } else {
                        val pageOffset = pagerState.currentPage + pagerState.currentPageOffsetFraction
                        when {
                            pageOffset < 1f -> pageOffset.coerceIn(0f, 1f)
                            pageOffset > pageCount -> (pageCount + 1 - pageOffset).coerceIn(0f, 1f)
                            else -> 1f
                        }
                    }
                }
            }
            if (!simpleUi) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .graphicsLayer { alpha = bottomLevel },
                    contentAlignment = Alignment.Center,
                ) {
                    if (dotsLevel < 0.99f) {
                        Box(Modifier.graphicsLayer { alpha = 1f - dotsLevel; scaleX = 1f - 0.2f * dotsLevel }) {
                            SearchPill { if (onHomePages) openSearch() }
                        }
                    }
                    // iOS hides the dots when there is only one Home Screen page.
                    if (dotsLevel > 0.01f && pageCount > 1) {
                        Box(Modifier.graphicsLayer { alpha = dotsLevel }) {
                            PageDots(
                                page = (pagerState.currentPage - firstHomePage).coerceIn(0, pageCount - 1),
                                count = pageCount,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // iOS: Today View and App Library slide over the dock, so it sinks
            // away on those pages and comes back on the Home Screen pages.
            Box(
                Modifier.graphicsLayer {
                    alpha = bottomLevel
                    translationY = (1f - bottomLevel) * 40.dp.toPx()
                },
            ) {
                GlassArea(BlurArea.Dock) {
                    Dock(
                        apps = dockApps,
                        style = style,
                        onLaunch = { AppRepository.launch(context, it) },
                        onLongPress = { openMenu(it) },
                    )
                }
                if (bottomLevel < 0.5f) {
                    // Hidden: taps where it was must not open dock apps.
                    Box(
                        Modifier
                            .matchParentSize()
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // iOS banners for new notifications, above the pages and dock.
        if (!editing && panel == HomePanel.None && !searching && menuApp == null) {
            HomeBanners(Modifier.align(Alignment.TopCenter))
        }

        FrostedLayer(visible = shownPanel != HomePanel.None || menuApp != null || searching)

        if (searching) {
            SpotlightSearch(
                apps = apps,
                style = style,
                onDismiss = { searching = false },
                onLaunch = { AppRepository.launch(context, it) },
                onLongPress = { searching = false; openMenu(it) },
            )
        }

        val menu = menuApp
        if (menu != null) {
            AppMenu(
                app = menu,
                anchor = menuAnchor,
                style = style,
                folders = folders,
                pinned = menu.key in dockKeys,
                onPages = menu.key !in hidden,
                onDismiss = { menuApp = null },
                onEdit = { editing = true; menuApp = null },
                onInfo = { openAppInfo(context, menu); menuApp = null },
                onPin = {
                    if (menu.key in dockKeys) LayoutStore.unpin(menu.key) else LayoutStore.pin(menu.key)
                    menuApp = null
                },
                onNewFolder = {
                    LayoutStore.createFolder("New Folder", menu.key)
                    menuApp = null
                },
                onAddToFolder = { folder ->
                    LayoutStore.addToFolder(menu.key, folder.id)
                    menuApp = null
                },
                onRemove = { removing = menu; menuApp = null },
                onAddToHome = { LayoutStore.unhide(menu.key); menuApp = null },
            )
        }

        val toRemove = removing
        if (toRemove != null) {
            RemoveAppAlert(
                app = toRemove,
                onDelete = { AppRepository.uninstall(context, toRemove); removing = null },
                onRemoveFromHome = {
                    if (toRemove.key in dockKeys) LayoutStore.unpin(toRemove.key)
                    LayoutStore.hide(toRemove.key)
                    removing = null
                },
                onCancel = { removing = null },
            )
        }

        if (customising) {
            HomeCustomiseSheet(
                style = style,
                large = large,
                onStyle = { HomePrefs.setIconStyle(it) },
                onLarge = { HomePrefs.setLargeIcons(it) },
                onDismiss = { customising = false },
                iphone = iphoneIcons,
                onIphone = { HomePrefs.setIosIcons(it) },
            )
        }

        if (gallery) {
            WidgetGallery(
                data = widgetData,
                clear = clear,
                onDismiss = { gallery = false; galleryForToday = false },
                onAdd = { kind, size ->
                    if (galleryForToday) {
                        LayoutStore.addTodayWidget(kind, size)
                    } else {
                        val page = (pagerState.currentPage - firstHomePage).coerceIn(0, pageCount - 1)
                        val index = spots.indexOfFirst { it.page == page }.takeIf { it >= 0 } ?: tokens.size
                        LayoutStore.addWidget(kind, size, tokens, index)
                    }
                    galleryForToday = false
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

        if (shownPanel != HomePanel.None) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val f = panelProgress.value
                        // Notification Centre slides down like a sheet; Control
                        // Centre grows out of the top-right corner (iOS).
                        if (shownPanel == HomePanel.Control) {
                            val sc = 0.86f + 0.14f * f
                            scaleX = sc
                            scaleY = sc
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.85f, 0f)
                            translationY = -size.height * 0.08f * (1f - f)
                        } else {
                            translationY = -size.height * (1f - f)
                        }
                        alpha = (f * 1.6f).coerceIn(0f, 1f)
                        motionBlur(1f - f, 16.dp)
                    }
            ) {
                if (shownPanel == HomePanel.Notification) {
                    // Cards bend the same blurred lock wallpaper they sit on.
                    val centreStyle = com.liquidglass.suite.ui.rememberGlassStyle()
                    val centrePicture = rememberCentreWallpaper()
                    val centreImages = com.liquidglass.suite.ui.rememberBackdropImages(centrePicture, centreStyle.blur)
                    val centreArea = remember { com.liquidglass.suite.ui.BackdropArea() }
                    val centreBackdrop = remember(centreImages) {
                        centreImages?.let { com.liquidglass.suite.ui.Backdrop(it, centreArea) }
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.liquidglass.suite.ui.LocalBackdrop provides centreBackdrop,
                        com.liquidglass.suite.ui.LocalGlassStyle provides centreStyle,
                    ) {
                        Box(Modifier.fillMaxSize().backdropArea(centreArea)) {
                            NotificationCentre(onDismiss = { panel = HomePanel.None }, wallpaper = centrePicture)
                        }
                    }
                } else {
                    ControlCenter(onDismiss = { panel = HomePanel.None })
                }
            }
        }

        // iOS: the folder zooms open over the blurred home screen.
        var shownFolder by remember { mutableStateOf<Folder?>(null) }
        if (openFolder != null) shownFolder = openFolder
        val folderOpen by animateFloatAsState(
            targetValue = if (openFolder != null) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
            label = "folderZoom",
            finishedListener = { if (it == 0f) shownFolder = null },
        )
        val folder = shownFolder
        if (folder != null) {
            GlassArea(BlurArea.Folders) {
                FolderDialog(
                    folder = folder,
                    members = folder.keys.mapNotNull { byKey[it] },
                    style = style,
                    progress = folderOpen,
                    onDismiss = { openFolder = null },
                    onLaunch = { AppRepository.launch(context, it) },
                    onRename = { name -> LayoutStore.renameFolder(folder.id, name) },
                )
            }
        }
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
    large: Boolean,
    widgetData: HomeWidgetData,
    editing: Boolean,
    onEdit: (Boolean) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onAppMenu: (AppEntry) -> Unit,
    onFolder: (Folder) -> Unit,
    onWidget: (HomeWidget) -> Unit,
    onRemoveWidget: (HomeWidget) -> Unit,
    onRemoveFolder: (Folder) -> Unit,
    onRemoveApp: (AppEntry) -> Unit,
    onDrop: (token: String, row: Int, col: Int) -> Unit,
    onDropBefore: (token: String) -> Unit,
    onDropAfter: (token: String) -> Unit,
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
                    removable = true,
                    isWidget = items[index] is HomeItem.WidgetItem,
                    onRemove = {
                        when (val item = items[index]) {
                            is HomeItem.WidgetItem -> onRemoveWidget(item.widget)
                            is HomeItem.FolderItem -> onRemoveFolder(item.folder)
                            is HomeItem.AppItem -> onRemoveApp(item.app)
                        }
                    },
                    onDrop = { row, col -> onDrop(token, row, col) },
                    onDropBefore = { onDropBefore(token) },
                    onDropAfter = { onDropAfter(token) },
                ) {
                    when (val item = items[index]) {
                        is HomeItem.AppItem -> AppCell(item.app, style, onLaunch, onAppMenu, editing, large)
                        is HomeItem.FolderItem -> FolderCell(
                            folder = item.folder,
                            members = item.folder.keys.mapNotNull { byKey[it] },
                            style = style,
                            editing = editing,
                            onClick = { onFolder(item.folder) },
                            onLongPress = { onEdit(true) },
                        )
                        is HomeItem.WidgetItem -> GlassArea(BlurArea.Widgets) {
                            WidgetCell(
                                widget = item.widget,
                                data = widgetData,
                                clear = style == IconStyle.Clear,
                                editing = editing,
                                onClick = { onWidget(item.widget) },
                                onLongPress = { if (!editing) onEdit(true) },
                            )
                        }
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
    isWidget: Boolean = false,
    onRemove: () -> Unit,
    onDrop: (row: Int, col: Int) -> Unit,
    onDropBefore: () -> Unit,
    onDropAfter: () -> Unit,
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
                        val landed = base.value + drag
                        drag = Offset.Zero
                        dragging = false
                        val pageWidth = cellWpx * HomeGrid.COLS
                        // Dragging past the page edge moves the item to the page
                        // before or after it, as iOS does when you hold at the edge.
                        if (x + cellWpx * 0.2f < 0f) {
                            onDropBefore()
                            scope.launch {
                                base.snapTo(landed)
                                delay(48L)
                                val now = currentSpot
                                base.animateTo(Offset(now.col * cellWpx, now.row * cellHpx), spring(dampingRatio = 0.8f, stiffness = 500f))
                            }
                        } else if (x > pageWidth + cellWpx * 0.2f) {
                            onDropAfter()
                            scope.launch {
                                base.snapTo(landed)
                                delay(48L)
                                val now = currentSpot
                                base.animateTo(Offset(now.col * cellWpx, now.row * cellHpx), spring(dampingRatio = 0.8f, stiffness = 500f))
                            }
                        } else {
                            val col = ((x + cellWpx / 2f) / cellWpx).toInt().coerceIn(0, HomeGrid.COLS - s.cols)
                            val row = ((y + cellHpx / 2f) / cellHpx).toInt().coerceIn(0, HomeGrid.ROWS - s.rows)
                            currentDrop(row, col)
                            scope.launch {
                                base.snapTo(landed)
                                // Let the new order land, then settle into the item's (new) cell.
                                delay(48L)
                                val now = currentSpot
                                base.animateTo(Offset(now.col * cellWpx, now.row * cellHpx), spring(dampingRatio = 0.8f, stiffness = 500f))
                            }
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
            AccessibleIconButton(
                label = "Remove",
                visualSize = 22.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = if (isWidget) 2.dp else 6.dp, top = if (isWidget) 2.dp else 4.dp)
                    .shadow(2.dp, CircleShape),
                background = Color(0xFFF4F4F6),
                onClick = onRemove,
            ) {
                // iOS badge: a light circle with a grey minus.
                Icon(painterResource(R.drawable.ic_cc_remove), contentDescription = null, tint = Color(0xFF6C6C70), modifier = Modifier.size(14.dp))
            }
        }
    }
}

/** The iOS jiggle: a quick rotation back and forth, slightly out of step per item. */
@Composable
private fun rememberWiggle(seed: Int, degrees: Float): Float {
    if (UiPrefs.simple) return 0f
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
    editing: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val kinds = widget.kinds
    var member by remember(widget.id, kinds) { mutableStateOf(0) }
    val shown = if (kinds.size > 1) {
        widget.copy(kind = kinds[member % kinds.size], stack = emptyList())
    } else {
        widget
    }
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp)
            .padding(top = 6.dp, bottom = 2.dp)
            .a11yClickAction(
                label = "${widget.kind.title} widget",
                enabled = !editing,
                action = onClick,
            )
            .semantics {
                if (!editing) {
                    this.onLongClick(action = {
                        onLongPress()
                        true
                    })
                }
            }
            .pointerInput(widget.id) {
                detectTapGestures(onTap = { onClick() }, onLongPress = { onLongPress() })
            }
            .pointerInput(widget.id, kinds.size, editing, member) {
                // Swipe a Smart Stack up or down to bring the next widget forward.
                if (editing || kinds.size <= 1) return@pointerInput
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { change, delta ->
                        change.consume()
                        pulled += delta
                    },
                    onDragEnd = {
                        if (pulled < -26f) member = (member + 1) % kinds.size
                        else if (pulled > 26f) member = (member - 1 + kinds.size) % kinds.size
                    },
                )
            },
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HomeWidgetView(shown, data, clear, Modifier.weight(1f))
            Spacer(Modifier.height(4.dp))
            Text(
                text = widgetLabel(shown.kind),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
            )
        }
        if (kinds.size > 1) {
            // The stack indicator iOS shows down the right edge.
            Column(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                repeat(kinds.size) { index ->
                    Box(
                        Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == member % kinds.size) Color.White.copy(alpha = 0.9f)
                                else Color.White.copy(alpha = 0.32f)
                            ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AppCell(
    app: AppEntry,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    editing: Boolean = false,
    large: Boolean = false,
    showLabel: Boolean = !large,
) {
    val view = LocalView.current
    var bounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // Pressing an icon dims it a little, like iOS.
    var pressed by remember { mutableStateOf(false) }
    val dim by animateFloatAsState(if (pressed) 0.55f else 1f, tween(90), label = "iconPress")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(app.key, editing) {
            if (editing) return@pointerInput
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onTap = {
                    bounds?.let { b ->
                        IconBounds.record(
                            view,
                            android.graphics.Rect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt()),
                        )
                    }
                    onLaunch(app)
                },
                onLongPress = {
                    pressed = false
                    PressedIcon.rect = bounds
                    onLongPress(app)
                },
            )
        }
        .semantics {
            contentDescription = app.label
            role = Role.Button
            if (!editing) {
                this.onClick(action = {
                    onLaunch(app)
                    true
                })
                this.onLongClick(action = {
                    PressedIcon.rect = bounds
                    onLongPress(app)
                    true
                })
            }
        },
    ) {
        Box {
            AppIcon(
                app,
                if (large) LargeIconSize else IconSize,
                style,
                Modifier
                    .onGloballyPositioned { bounds = it.boundsInRoot() }
                    .graphicsLayer { alpha = dim },
            )
            IconBadge(rememberBadge(listOf(app.packageName)), Modifier.align(Alignment.TopEnd))
        }
        if (showLabel) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = app.label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = LabelStyle,
                modifier = Modifier.width(76.dp),
            )
        }
    }
}

/** The unread count for these apps (0 = no badge), or 0 when badges are off. */
@Composable
private fun rememberBadge(packages: List<String>): Int {
    val on by HomePrefs.badges.collectAsState()
    val counts by com.liquidglass.suite.dynamicbar.sources.BadgeStore.counts.collectAsState()
    if (!on) return 0
    return packages.sumOf { counts[it] ?: 0 }
}

/** iPhone red badge with the unread count, on the icon's top-right corner. */
@Composable
private fun IconBadge(count: Int, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(
        if (count > 0) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "badge",
    )
    // The number stays while the badge shrinks away.
    val last = remember { intArrayOf(0) }
    if (count > 0) last[0] = count
    if (shown <= 0.01f) return
    Box(
        modifier
            .offset(x = 7.dp, y = (-7).dp)
            .graphicsLayer {
                scaleX = shown
                scaleY = shown
            }
            .height(23.dp)
            .widthIn(min = 23.dp)
            .clip(CircleShape)
            .background(Color(0xFFFF3B30))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            com.liquidglass.suite.dynamicbar.sources.BadgeStore.label(last[0]),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The long-pressed icon's place on screen, so its menu can open beside it. */
private object PressedIcon {
    var rect by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
}

private val IconSize = 60.dp
private val LargeIconSize = 68.dp
private val EditBarHeight = 46.dp
private val LabelStyle = TextStyle(
    fontFamily = AppFont,
    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 3f),
)

@Composable
private fun FolderCell(
    folder: Folder,
    members: List<AppEntry>,
    style: IconStyle,
    editing: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val openFolder = onClick
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(folder.id, editing) {
            if (editing) return@pointerInput
            detectTapGestures(onTap = { openFolder() }, onLongPress = { onLongPress() })
        }
        .semantics {
            contentDescription = folder.name
            role = Role.Button
            if (!editing) {
                this.onClick(action = {
                    openFolder()
                    true
                })
                this.onLongClick(action = {
                    onLongPress()
                    true
                })
            }
        },
    ) {
        Box {
            FolderIcon(folder, members, IconSize, style)
            // iOS: a folder's badge adds up the apps inside it.
            IconBadge(rememberBadge(members.map { it.packageName }.distinct()), Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = folder.name,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(70.dp),
        )
    }
}

/**
 * iOS 18 jiggle-mode bar: “Edit” on the left opens Add Widget / Customise,
 * “Done” on the right leaves jiggle mode.
 */
@Composable
private fun EditBar(
    onAddWidget: () -> Unit,
    onCustomise: () -> Unit,
    onSettings: () -> Unit,
    onDone: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().height(EditBarHeight).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            EditPill("Edit") { menu = !menu }
            Spacer(Modifier.weight(1f))
            EditPill("Done", onClick = onDone)
        }
        if (menu) {
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, with(LocalDensity.current) { (EditBarHeight - 4.dp).roundToPx() }),
                onDismissRequest = { menu = false },
                properties = PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier
                        .width(230.dp)
                        .shadow(24.dp, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(MenuColor)
                ) {
                    MenuItem("Add Widget", R.drawable.ic_cc_add) { menu = false; onAddWidget() }
                    MenuDivider()
                    MenuItem("Customise", R.drawable.ic_set_grid) { menu = false; onCustomise() }
                    MenuDivider()
                    MenuItem("Lidox Settings", R.drawable.ic_set_tune) { menu = false; onSettings() }
                }
            }
        }
    }
}

@Composable
private fun EditPill(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.24f))
            .border(0.6.dp, Color.White.copy(alpha = 0.30f), CircleShape)
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .padding(horizontal = 18.dp, vertical = 7.dp),
    )
}

private val MenuColor = Color(0xF0262629)

@Composable
private fun MenuItem(label: String, icon: Int?, color: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = color, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (icon != null) {
            Spacer(Modifier.width(10.dp))
            Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun MenuDivider() {
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.14f)))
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
                .glass(corner = DockCorner, tint = Color.White.copy(alpha = 0.10f))
                .height(86.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            apps.forEach { app ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    AppCell(app, style, onLaunch, onLongPress, showLabel = false)
                }
            }
        }
    }
}

@Composable
private fun PageDots(page: Int, count: Int) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .padding(horizontal = 3.5.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == page) Color.White.copy(alpha = 0.92f)
                        else Color.White.copy(alpha = 0.32f)
                    )
            )
        }
    }
}

/** iOS 26 Search pill: a small Liquid Glass capsule with just the magnifier. */
@Composable
private fun SearchPill(onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClickLabel = "Search", onClick = onClick)
            .semantics { contentDescription = "Search" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(32.dp)
                .width(46.dp)
                .glass(corner = 16.dp, tint = Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            MagnifyingGlass(Color.White.copy(alpha = 0.92f), 15.dp)
        }
    }
}

/* ------------------------------------------------------------------ */
/* Top bar                                                             */
/* ------------------------------------------------------------------ */

/** Shown until Lidox is the default home app. */
@Composable
private fun SetDefaultChip(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(EditBarHeight).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f))
                .clickable(role = Role.Button, onClickLabel = "Set as home app", onClick = onClick)
                .semantics { contentDescription = "Set as home app" }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF30D158)))
            Spacer(Modifier.width(7.dp))
            Text("Set as home app", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/* ------------------------------------------------------------------ */
/* App library                                                         */
/* ------------------------------------------------------------------ */

/* ------------------------------------------------------------------ */
/* Search                                                              */
/* ------------------------------------------------------------------ */

/* ------------------------------------------------------------------ */
/* Menus                                                               */
/* ------------------------------------------------------------------ */

/**
 * The iOS long-press menu: the home screen blurs, the icon stays lifted where
 * it was and the menu opens right beside it.
 */
@Composable
private fun AppMenu(
    app: AppEntry,
    anchor: androidx.compose.ui.geometry.Rect?,
    style: IconStyle,
    folders: List<Folder>,
    pinned: Boolean,
    onPages: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onInfo: () -> Unit,
    onPin: () -> Unit,
    onNewFolder: () -> Unit,
    onAddToFolder: (Folder) -> Unit,
    onRemove: () -> Unit,
    onAddToHome: () -> Unit,
) {
    val density = LocalDensity.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(app.key) { appear.animateTo(1f, spring(0.72f, 420f)) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.18f * appear.value))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val rect = anchor ?: androidx.compose.ui.geometry.Rect(
            Offset(screenW / 2f - 90f, screenH / 2f - 220f),
            androidx.compose.ui.geometry.Size(180f, 180f),
        )
        val menuW = with(density) { 250.dp.toPx() }
        val below = rect.center.y < screenH * 0.55f
        val left = rect.left.coerceIn(with(density) { 12.dp.toPx() }, screenW - menuW - with(density) { 12.dp.toPx() })
        val gap = with(density) { 10.dp.toPx() }

        // The lifted icon, a touch bigger, exactly over the real one.
        Box(
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                .graphicsLayer {
                    val s = 1f + 0.08f * appear.value
                    scaleX = s
                    scaleY = s
                }
        ) {
            AppIcon(app, with(density) { rect.width.toDp() }, style)
        }

        Column(
            Modifier
                .offset {
                    IntOffset(
                        left.roundToInt(),
                        if (below) (rect.bottom + gap).roundToInt() else 0,
                    )
                }
                .then(
                    // Above the icon: the box reaches down to just above it, so
                    // the menu stays inside its bounds (and stays tappable).
                    if (below) Modifier else Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minHeight = 0))
                        val bottom = (rect.top - gap).roundToInt()
                            .coerceIn(placeable.height, maxOf(placeable.height, constraints.maxHeight))
                        layout(placeable.width, bottom) {
                            placeable.place(0, bottom - placeable.height)
                        }
                    }
                )
                .width(250.dp)
                .graphicsLayer {
                    alpha = appear.value.coerceIn(0f, 1f)
                    val s = 0.6f + 0.4f * appear.value
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.15f, if (below) 0f else 1f)
                }
                .shadow(28.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(MenuColor)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            MenuItem("Edit Home Screen", R.drawable.ic_set_grid, onClick = onEdit)
            MenuDivider()
            MenuItem(if (pinned) "Remove from Dock" else "Add to Dock", R.drawable.ic_set_fit, onClick = onPin)
            MenuDivider()
            MenuItem("New Folder", R.drawable.ic_cc_add, onClick = onNewFolder)
            folders.forEach { folder ->
                MenuDivider()
                MenuItem("Move to \u201C${folder.name}\u201D", null) { onAddToFolder(folder) }
            }
            MenuDivider()
            MenuItem("App Info", R.drawable.ic_set_tune, onClick = onInfo)
            Box(Modifier.fillMaxWidth().height(7.dp).background(Color.Black.copy(alpha = 0.25f)))
            if (onPages) {
                MenuItem("Remove App", R.drawable.ic_cc_remove, color = IosRed, onClick = onRemove)
            } else {
                MenuItem("Add to Home Screen", R.drawable.ic_cc_add, onClick = onAddToHome)
            }
        }
    }
}

private val IosRed = Color(0xFFFF453A)
private val IosBlueText = Color(0xFF0A84FF)

/** iOS \u201cRemove \u2018App\u2019?\u201d alert. */
@Composable
private fun RemoveAppAlert(
    app: AppEntry,
    onDelete: () -> Unit,
    onRemoveFromHome: () -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .width(270.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xF22C2C2E)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Remove \u201C${app.label}\u201D?",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
            )
            Text(
                "Removing from Home Screen will keep the app in your App Library.",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 18.dp),
            )
            AlertButton("Delete App", IosRed, bold = false, onClick = onDelete)
            AlertButton("Remove from Home Screen", IosBlueText, bold = false, onClick = onRemoveFromHome)
            AlertButton("Cancel", IosBlueText, bold = true, onClick = onCancel)
        }
    }
}

@Composable
private fun AlertButton(label: String, color: Color, bold: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.18f)))
    Text(
        label,
        color = color,
        fontSize = 17.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    )
}

@Composable
private fun FolderDialog(
    folder: Folder,
    members: List<AppEntry>,
    style: IconStyle,
    onDismiss: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onRename: (String) -> Unit,
    progress: Float = 1f,
) {
    // iOS: tap the folder's name to rename it in place.
    var renaming by remember(folder.id) { mutableStateOf(false) }
    var draft by remember(folder.id) { mutableStateOf(folder.name) }
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(renaming) {
        if (renaming) runCatching { titleFocus.requestFocus() }
    }
    fun close() {
        if (renaming) onRename(draft)
        onDismiss()
    }
    BackHandler(onBack = ::close)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.18f))
            .pointerInput(Unit) { detectTapGestures(onTap = { close() }) }
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = 0.35f + 0.65f * progress
                    scaleX = s
                    scaleY = s
                    motionBlur(1f - progress, 12.dp)
                }
                .glass(corner = 34.dp, tint = Color.White.copy(alpha = 0.10f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (renaming) {
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    ),
                    cursorBrush = SolidColor(Color(0xFF0A84FF)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        onRename(draft)
                        renaming = false
                    }),
                    modifier = Modifier
                        .width(220.dp)
                        .focusRequester(titleFocus),
                )
            } else {
                Text(
                    folder.name,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable {
                            draft = folder.name
                            renaming = true
                        }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            // An opened iOS folder lays its apps out four across and pages
            // horizontally, with dots under the last row.
            val perPage = 12
            val pages = ((members.size + perPage - 1) / perPage).coerceAtLeast(1)
            val pageState = rememberPagerState(pageCount = { pages })
            HorizontalPager(
                state = pageState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp),
            ) { pageIndex ->
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    for (row in 0 until 3) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            for (col in 0 until 4) {
                                val index = pageIndex * perPage + row * 4 + col
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    members.getOrNull(index)?.let { app ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .padding(vertical = 4.dp)
                                                .pointerInput(app.key) {
                                                    detectTapGestures(onTap = { onLaunch(app) })
                                                },
                                        ) {
                                            AppIcon(app, 58.dp, style)
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = app.label,
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                                style = LabelStyle,
                                                modifier = Modifier.width(72.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (pages > 1) {
                Row(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(pages) { index ->
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index == pageState.currentPage) Color.White.copy(alpha = 0.9f)
                                    else Color.White.copy(alpha = 0.3f)
                                ),
                        )
                    }
                }
            }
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
