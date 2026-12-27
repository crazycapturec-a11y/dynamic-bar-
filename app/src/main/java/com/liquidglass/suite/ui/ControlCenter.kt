package com.liquidglass.suite.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import com.liquidglass.suite.dynamicbar.Artwork
import com.liquidglass.suite.dynamicbar.ScrubBar
import com.liquidglass.suite.lockscreen.LockData
import com.liquidglass.suite.lockscreen.rememberLivePosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.aspectRatio
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.delay

// iOS system colours.
private val IosBlue = Color(0xFF0A84FF)
private val IosOrange = Color(0xFFFF9F0A)
private val IosGreen = Color(0xFF30D158)
private val IosRed = Color(0xFFFF3B30)
private val IosPurple = Color(0xFF5E5CE6)
private val IosYellow = Color(0xFFFFD60A)
private val SunYellow = Color(0xFFFFB800)
private val Ink = Color(0xFF1C1C1E)
private val SliderIcon = Color(0xFF8E8E93)

/**
 * iOS 18/26 Control Centre: swipe down from the right of the home screen.
 *
 * Paged like iOS: Favourites (the 2 × 2 connectivity block, the compact
 * now-playing tile, the user's round controls and the tall brightness and
 * volume sliders), Now Playing (the full player) and Connectivity (large
 * labelled switches). The page icons sit down the right edge and a swipe
 * up or down on empty space turns the page. \u201cOn\u201d controls turn white
 * with a coloured glyph, as on iOS. Switches Android keeps for itself open
 * the system panel that owns them.
 */
@Composable
fun ControlCenter(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val music by IslandController.nowPlaying.collectAsState()

    var state by remember { mutableStateOf(QuickSettings.read(context)) }
    var net by remember { mutableStateOf(readNet(context)) }
    var canWrite by remember { mutableStateOf(QuickSettings.canWriteSettings(context)) }
    var brightness by remember { mutableFloatStateOf(QuickSettings.systemBrightness(context)) }

    // Tapped switches show their new state at once (see PendingSwitches);
    // a switch the helper is still pressing ignores more taps.
    var holds by remember { mutableStateOf<Map<SystemSwitch, PendingSwitches.Hold>>(emptyMap()) }
    var inFlight by remember { mutableStateOf<Set<SystemSwitch>>(emptySet()) }
    fun shown(real: QuickSettings.State): QuickSettings.State {
        if (holds.isEmpty()) return real
        val (state, waiting) = PendingSwitches.apply(real, holds, android.os.SystemClock.elapsedRealtime())
        if (waiting.size != holds.size) holds = waiting
        return state
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            canWrite = QuickSettings.canWriteSettings(context)
            if (canWrite) brightness = QuickSettings.systemBrightness(context)
            var tick = 0
            while (true) {
                state = shown(QuickSettings.read(context))
                if (tick % 3 == 0) net = withContext(Dispatchers.IO) { readNet(context) }
                tick++
                delay(1_000L)
            }
        }
    }

    fun refresh() {
        state = shown(QuickSettings.read(context))
    }

    // A short message at the top of the panel (never a jump to Settings).
    var message by remember { mutableStateOf<CcMessage?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            delay(5_000L)
            message = null
        }
    }

    // Real switches: the switches helper presses the same switch in the
    // phone's own panel, hidden behind ours, and our panel stays open.
    // Bluetooth alone can still use Android's own Allow pop-up without it.
    fun flip(switch: SystemSwitch, fallback: (() -> Unit)? = null) {
        if (SystemToggles.available()) {
            // Tapping again while the helper is still busy would only switch it back.
            if (switch in inFlight) return
            PendingSwitches.value(switch, state)?.let { current ->
                val hold = PendingSwitches.Hold(!current, android.os.SystemClock.elapsedRealtime() + PendingSwitches.HOLD_MS)
                holds = holds + (switch to hold)
                state = PendingSwitches.with(switch, state, !current)
            }
            inFlight = inFlight + switch
            SystemToggles.press(switch) { ok ->
                inFlight = inFlight - switch
                if (ok) {
                    refresh()
                } else {
                    holds = holds - switch
                    refresh()
                    message = CcMessage(
                        "Couldn\u2019t switch ${switch.label}",
                        "Details saved in Settings \u2192 Control Centre \u2192 Helper report.",
                        setup = false,
                    )
                }
            }
        } else if (fallback != null) {
            fallback()
        } else if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
            ConnectivityLists.openSystemSwitchFallback(context, switch)
            onDismiss()
        } else {
            message = CcMessage(
                "Turn on the switches helper",
                "Needed to switch ${switch.label} here. One time only.",
                setup = true,
            )
        }
    }
    fun hasDndAccess(): Boolean = runCatching {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
            .isNotificationPolicyAccessGranted
    }.getOrDefault(false)

    // Bluetooth: Android's one-tap “Allow” popup turns it on or off for real.
    val bluetoothRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh()
    }
    // Never leaves for the Settings app: Android's popup when it can, else the
    // phone's own quick panel, where Bluetooth can always be switched.
    fun bluetoothFallback(message: String) {
        val pulled = QuickSettings.expandSystemPanel(context)
        android.widget.Toast.makeText(
            context,
            if (pulled) message else "$message Use the phone's quick panel.",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
    fun askBluetooth() {
        val turnOn = !QuickSettings.bluetoothOn(context)
        val launched = runCatching { bluetoothRequest.launch(QuickSettings.bluetoothRequest(turnOn)) }.isSuccess
        if (!launched) {
            bluetoothFallback(
                if (turnOn) "This phone has no Bluetooth popup for apps." else "Android doesn't let apps turn Bluetooth off.",
            )
        }
    }
    val nearbyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) askBluetooth() else bluetoothFallback("Allow \u201cNearby devices\u201d to switch Bluetooth here.")
    }
    fun toggleBluetooth() {
        if (QuickSettings.canRequestBluetooth(context)) {
            askBluetooth()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            nearbyPermission.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    var playerOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = playerOpen) { playerOpen = false }
    // Hold the connectivity block (or tap between its buttons): the big iOS card.
    var connOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = connOpen) { connOpen = false }
    var hotspot by remember { mutableStateOf(false) }
    LaunchedEffect(connOpen) {
        while (connOpen) {
            hotspot = withContext(Dispatchers.IO) { ConnectivityLists.hotspotOn(context) }
            delay(1_500L)
        }
    }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    // iOS edit mode: + makes the controls jiggle, − removes one, the list
    // below adds more. Saved, so the layout survives restarts.
    val tilesRaw by ControlCenterPrefs.tilesRaw.collectAsState()
    val tiles = remember(tilesRaw) { ControlCenterPrefs.tiles() }
    val showMusic by ControlCenterPrefs.showMusic.collectAsState()
    var editing by remember { mutableStateOf(false) }
    // iOS 18 pages Control Centre: Favourites, Now Playing, Connectivity.
    var page by remember { mutableIntStateOf(0) }
    BackHandler(enabled = editing && !playerOpen) { editing = false }
    // The big player covers the panel completely: fade and sink the controls
    // behind it so nothing shows through the glass.
    val behind by animateFloatAsState(if (playerOpen || connOpen) 1f else 0f, spring(0.9f, 420f), label = "behind")
    val blurs = remember { WindowBlur.supported(context) } || FrostedBackdrop.image != null

    // Swiping up always closes, even when the controls fill the screen and
    // scroll: once the list is at its end, the rest of the swipe closes it.
    val density = LocalDensity.current
    val dismissNow by rememberUpdatedState(onDismiss)
    val closeOnOverscroll = remember(density) {
        val threshold = with(density) { 90.dp.toPx() }
        object : NestedScrollConnection {
            var pulled = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f) {
                    pulled -= available.y
                    if (pulled > threshold) {
                        pulled = 0f
                        dismissNow()
                    }
                } else if (consumed.y != 0f || available.y > 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pulled = 0f
                // A quick flick up past the end closes too.
                if (available.y < -1500f) dismissNow()
                return Velocity.Zero
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            // The home screen behind is blurred on Android 12+ (see HomeScreen);
            // older versions cannot blur, so they get a darker tint instead.
            .background(Color.Black.copy(alpha = if (blurs) 0.34f else 0.74f))
            .nestedScroll(closeOnOverscroll)
            .pointerInput(Unit) {
                // iOS: swipe up anywhere puts Control Centre away. (Pages turn
                // with the dots on the right.)
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { _, delta -> pulled += delta },
                    onDragEnd = { if (pulled < -70f) dismissNow() },
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp),
        ) {
            val gap = 14.dp
            // Sideways (a video app turned the phone): iOS spreads Control Centre
            // over two halves instead of one tall column.
            val wide = maxWidth > maxHeight
            val unit = if (wide) {
                // Two halves of 4 units, the gap between them and room for the page icons.
                val byWidth = (maxWidth - gap * 8 - 44.dp) / 8
                // Left half: the top bar, the 2 × 2 row and the sliders (4 units high).
                val byHeight = (maxHeight - 64.dp - CloseBarHeight - gap * 3) / 4
                minOf(byWidth, byHeight).coerceIn(48.dp, 70.dp)
            } else {
                // Room on the right for the iOS page icons.
                val byWidth = (maxWidth - gap * 3 - 30.dp) / 4
                // Top bar, the 2 × 2 media/connectivity row, the control row and the sliders.
                val tileRows = (tiles.size + 3) / 4
                val rows = 2 + tileRows.coerceAtLeast(1) + 2
                val byHeight = (maxHeight - 120.dp - gap * rows) / rows
                minOf(byWidth, byHeight).coerceIn(50.dp, 78.dp)
            }
            val pill = unit * 2 + gap
            val tall = unit * 2 + gap
            val half = unit * 4 + gap * 3

            // The Favourites page in pieces, laid out in one column upright or
            // in two halves sideways.
            val favouritesTop: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth()) {
                            // iOS Favourites: the connectivity block top-left, now
                            // playing top-right.
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gap),
                            ) {
                                ConnectivityModule(
                                    state = state,
                                    size = tall,
                                    gap = gap,
                                    onAirplane = { flip(SystemSwitch.Airplane) },
                                    onCellular = { flip(SystemSwitch.MobileData) },
                                    onWifi = { flip(SystemSwitch.Wifi) },
                                    onBluetooth = { flip(SystemSwitch.Bluetooth) { toggleBluetooth() } },
                                    onExpand = {
                                        if (!editing) {
                                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                            connOpen = true
                                        }
                                    },
                                )
                                if (showMusic) {
                                    MediaTile(
                                        music = music,
                                        modifier = Modifier.weight(1f).height(tall),
                                        onExpand = { if (!editing) playerOpen = true },
                                        onOutput = { QuickSettings.openCast(context) },
                                    )
                                }
                            }
                }
            }
            val favouritesTiles: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth()) {
                // iOS Favourites: the small round controls, chosen by the user.
                TileGrid(
                    tiles = tiles,
                    editing = editing,
                    unit = unit,
                    gap = gap,
                    isOn = { tile -> CcTileActions.isOn(context, tile, state) },
                    onRemove = { tile -> ControlCenterPrefs.setTiles(CcLayout.remove(tiles, tile)) },
                    onLongPress = { editing = true },
                ) { tile ->
                    val viaPanel = when (tile) {
                        CcTile.LowPower -> SystemSwitch.PowerSaving
                        CcTile.Hotspot -> SystemSwitch.Hotspot
                        CcTile.Location -> SystemSwitch.Location
                        CcTile.DarkMode -> SystemSwitch.DarkMode
                        CcTile.DndHour -> if (hasDndAccess()) null else SystemSwitch.DoNotDisturb
                        else -> null
                    }
                    if (viaPanel != null) {
                        flip(viaPanel)
                    } else {
                        val close = CcTileActions.perform(context, tile, state) { toast(context, it) }
                        refresh()
                        if (close) onDismiss()
                    }
                }
                if (editing) {
                    Spacer(Modifier.height(gap))
                    AddControls(
                        missing = CcLayout.missing(tiles),
                        showMusic = showMusic,
                        onAdd = { tile -> ControlCenterPrefs.setTiles(CcLayout.add(tiles, tile)) },
                        onMusic = { ControlCenterPrefs.setShowMusic(it) },
                        onReset = { ControlCenterPrefs.setTiles(CcLayout.DEFAULT) },
                    )
                }
                }
            }
            val favouritesSliders: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    VerticalSlider(
                        value = brightness,
                        onValueChange = { value ->
                            brightness = value
                            if (!QuickSettings.setSystemBrightness(context, value)) {
                                applyWindowBrightness(context, value)
                            }
                        },
                        icon = R.drawable.ic_cc_brightness,
                        iconTint = SliderIcon,
                        label = "Brightness",
                        width = unit,
                        height = tall,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        CcPill(
                            icon = R.drawable.ic_cc_person,
                            title = "Focus",
                            subtitle = if (state.silent) "Do Not Disturb" else null,
                            on = state.silent,
                            width = pill,
                            height = unit,
                            onColor = IosPurple,
                            trailing = R.drawable.ic_cc_unfold,
                        ) {
                            if (hasDndAccess()) {
                                QuickSettings.setSilent(context, !state.silent)
                                refresh()
                            } else {
                                flip(SystemSwitch.DoNotDisturb)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            CircleButton(
                                icon = R.drawable.ic_cc_rotation_lock,
                                label = "Rotation lock",
                                size = unit,
                                background = if (state.rotationLocked) Color.White else null,
                                tint = if (state.rotationLocked) IosRed else Color.White,
                            ) {
                                if (QuickSettings.canWriteSettings(context)) {
                                    QuickSettings.setRotationLocked(context, !state.rotationLocked)
                                    refresh()
                                } else {
                                    flip(SystemSwitch.Rotation)
                                }
                            }
                            CircleButton(
                                icon = R.drawable.ic_cc_airplane,
                                label = "Aeroplane mode",
                                size = unit,
                                background = if (state.airplane) IosOrange else null,
                            ) { flip(SystemSwitch.Airplane) }
                        }
                    }
                    VerticalSlider(
                        value = state.volume.toFloat() / state.volumeMax.coerceAtLeast(1).toFloat(),
                        onValueChange = { value ->
                            val volume = Math.round(value * state.volumeMax).coerceIn(0, state.volumeMax)
                            QuickSettings.setVolume(context, volume)
                            state = state.copy(volume = volume)
                        },
                        icon = R.drawable.ic_cc_volume,
                        iconTint = SliderIcon,
                        label = "Volume",
                        width = unit,
                        height = tall,
                    )
                }

            }
            val favouritesHint: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth()) {
                if (!canWrite && !editing) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Allow \u201cModify system settings\u201d so brightness and rotation lock work everywhere \u203A",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { QuickSettings.openWriteSettings(context) }
                            .padding(vertical = 6.dp),
                    )
                }
                }
            }


            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .width(if (wide) half * 2 + gap * 2 else half)
                    .graphicsLayer {
                        alpha = 1f - behind
                        val shrink = 1f - 0.06f * behind
                        scaleX = shrink
                        scaleY = shrink
                    }
                    .verticalScroll(rememberScrollState())
                    // iOS: a tap on empty space between the controls closes too
                    // (or leaves edit mode).
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (editing) editing = false else dismissNow() },
                    ),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleButton(
                        icon = if (editing) R.drawable.ic_cc_check else R.drawable.ic_cc_add,
                        label = if (editing) "Done" else "Edit controls",
                        size = 34.dp,
                        background = if (editing) Color.White else null,
                        tint = if (editing) Ink else Color.White,
                    ) {
                        editing = !editing
                        if (editing) page = 0
                    }
                    Spacer(Modifier.weight(1f))
                    if (editing) {
                        Text(
                            "Edit Controls",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                    }
                    CircleButton(R.drawable.ic_cc_power, "Power menu", size = 34.dp) {
                        if (!DepthCaptureService.openPowerMenu()) {
                            needsAccessibility(context, "the power menu")
                        }
                    }
                }

                Crossfade(targetState = page, animationSpec = tween(200), label = "ccPage") { current ->
                    Column(Modifier.fillMaxWidth()) {
                        if (current == 0) {
                            if (wide) {
                                // iOS landscape: two halves side by side, so everything
                                // fits the short screen instead of a cut-off column.
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap * 2)) {
                                    Column(Modifier.width(half)) {
                                        favouritesTop()
                                        Spacer(Modifier.height(gap))
                                        favouritesSliders()
                                    }
                                    Column(Modifier.width(half)) {
                                        favouritesTiles()
                                        favouritesHint()
                                    }
                                }
                            } else {
                                favouritesTop()
                                Spacer(Modifier.height(gap))
                                favouritesTiles()
                                Spacer(Modifier.height(gap))
                                favouritesSliders()
                                favouritesHint()
                            }
                        } else if (current == 1) {
                            // iOS Now Playing page: the player owns the panel.
                            MediaCard(
                                music = music,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .then(if (wide) Modifier.width(half + unit * 2) else Modifier.fillMaxWidth())
                                    .height(tall * 2 + gap),
                                onExpand = { if (!editing) playerOpen = true },
                                onOutput = { QuickSettings.openCast(context) },
                            )
                        } else {
                            // iOS Connectivity page: large labelled controls.
                            Box(Modifier.width(half).align(Alignment.CenterHorizontally)) {
                            ConnectivityPage(
                                state = state,
                                net = net,
                                unit = unit,
                                gap = gap,
                                onAirplane = { flip(SystemSwitch.Airplane) },
                                onCellular = { flip(SystemSwitch.MobileData) },
                                onWifi = { flip(SystemSwitch.Wifi) },
                                onBluetooth = { flip(SystemSwitch.Bluetooth) { toggleBluetooth() } },
                                onVpn = { openVpnSettings(context) },
                            )
                            }
                        }
                        // Room above the close bar.
                        Spacer(Modifier.height(CloseBarHeight + 8.dp))
                    }
                }
            }
            // Page icons down the right edge, like iOS 18.
            Column(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ControlCenterPages(page = page, onPage = { page = it })
            }
        }

        // Always-there way out: a bar at the bottom. Tap it or swipe it up.
        if (!playerOpen && !connOpen) {
            CloseBar(
                modifier = Modifier.align(Alignment.BottomCenter),
                onClose = { if (editing) editing = false else onDismiss() },
                label = if (editing) "Done" else "Close",
            )
        }

        // Tap the player: it grows into the big iOS now-playing card.
        AnimatedVisibility(
            visible = playerOpen,
            enter = fadeIn(tween(180)) + scaleIn(spring(0.78f, 380f), initialScale = 0.86f, transformOrigin = TransformOrigin(0.5f, 0.22f)),
            exit = fadeOut(tween(150)) + scaleOut(tween(180), targetScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 0.22f)),
        ) {
            ExpandedPlayer(
                music = music,
                volume = state.volume.toFloat() / state.volumeMax.coerceAtLeast(1).toFloat(),
                onVolume = { value ->
                    val volume = Math.round(value * state.volumeMax).coerceIn(0, state.volumeMax)
                    QuickSettings.setVolume(context, volume)
                    state = state.copy(volume = volume)
                },
                onOutput = { QuickSettings.openCast(context) },
                onOpenApp = {
                    music?.packageName?.let { pkg ->
                        context.packageManager.getLaunchIntentForPackage(pkg)?.let { intent ->
                            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            onDismiss()
                        }
                    }
                },
                onClose = { playerOpen = false },
            )
        }

        // Hold the connectivity block: it grows into the big iOS card.
        AnimatedVisibility(
            visible = connOpen,
            enter = fadeIn(tween(180)) + scaleIn(spring(0.78f, 380f), initialScale = 0.5f, transformOrigin = TransformOrigin(0.22f, 0.2f)),
            exit = fadeOut(tween(150)) + scaleOut(tween(180), targetScale = 0.6f, transformOrigin = TransformOrigin(0.22f, 0.2f)),
        ) {
            ExpandedConnectivity(
                state = state,
                net = net,
                hotspot = hotspot,
                onAirplane = { flip(SystemSwitch.Airplane) },
                onCellular = { flip(SystemSwitch.MobileData) },
                onWifi = { flip(SystemSwitch.Wifi) },
                onBluetooth = { flip(SystemSwitch.Bluetooth) { toggleBluetooth() } },
                onHotspot = { flip(SystemSwitch.Hotspot) { ConnectivityLists.openHotspotSettings(context) } },
                onQuickShare = { if (!ConnectivityLists.openQuickShare(context)) flip(SystemSwitch.QuickShare) },
                onClose = { connOpen = false },
            )
        }

        // The message pill, iOS style, at the top.
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(160)) + scaleIn(spring(0.7f, 420f), initialScale = 0.9f),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 18.dp, end = 18.dp),
        ) {
            val shown = message
            if (shown != null) {
                CcMessagePill(shown) {
                    message = null
                    // Straight to the switch in Accessibility settings.
                    SwitchSetup.open(context)
                }
            }
        }
    }
}

/** A short note at the top of Control Centre. */
private data class CcMessage(val title: String, val detail: String, val setup: Boolean)

@Composable
private fun CcMessagePill(message: CcMessage, onSetup: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF1C1C1E).copy(alpha = 0.92f))
            .border(0.8.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(start = 18.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(message.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(message.detail, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        }
        if (message.setup) {
            Spacer(Modifier.width(8.dp))
            Text(
                "Set up",
                color = Color.Black,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onSetup)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

private val CloseBarHeight = 56.dp

/** Bottom bar: the grabber line; tap or swipe up to close (Done while editing). */
@Composable
private fun CloseBar(modifier: Modifier, label: String, onClose: () -> Unit) {
    val close by rememberUpdatedState(onClose)
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(CloseBarHeight)
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { change, delta ->
                        change.consume()
                        pulled -= delta
                    },
                    onDragEnd = { if (pulled > 24.dp.toPx()) close() },
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = label,
                onClick = { close() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(42.dp)
                .height(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.6f)),
        )
    }
}

/* ------------------------------------------------------------------ */
/* Status and blocks                                                   */
/* ------------------------------------------------------------------ */

/** What the status row and pills show beyond the plain switches. */
private data class NetInfo(
    val carrier: String = "",
    val signal: Int = -1,
    val hasSim: Boolean = false,
    val wifiName: String? = null,
    val vpn: Boolean = false,
    val btName: String? = null,
    val battery: Int = 0,
    val charging: Boolean = false,
)

@Suppress("DEPRECATION")
private fun readNet(context: Context): NetInfo {
    val telephony = runCatching { context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager }.getOrNull()
    val carrier = runCatching { telephony?.networkOperatorName.orEmpty() }.getOrDefault("")
    val hasSim = runCatching { telephony?.simState == TelephonyManager.SIM_STATE_READY }.getOrDefault(false)
    val signal = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) telephony?.signalStrength?.level ?: -1 else -1
    }.getOrDefault(-1)
    val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val vpn = runCatching {
        connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }.getOrDefault(false)
    // The network name needs location access on Android 8.1+; without it Android
    // reports "<unknown ssid>" and the pill just says Connected.
    val wifiName = runCatching {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifi?.connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != "0x" }
    }.getOrNull()
    val battery = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    return NetInfo(
        carrier = carrier,
        signal = signal,
        hasSim = hasSim,
        wifiName = wifiName,
        vpn = vpn,
        btName = runCatching { LockData.connectedDeviceName(context) }.getOrNull(),
        battery = if (level >= 0 && scale > 0) level * 100 / scale else 0,
        charging = plugged != 0,
    )
}

private fun openVpnSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** Signal, carrier, Wi-Fi, VPN, rotation lock and battery, like the iOS status row. */
@Composable
private fun StatusRow(net: NetInfo, state: QuickSettings.State) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (net.hasSim) {
            SignalBars(net.signal)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = net.carrier.ifBlank { if (state.airplane) "Aeroplane Mode" else "No Service" },
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (state.wifi) {
            Spacer(Modifier.width(6.dp))
            Icon(painterResource(R.drawable.ic_cc_wifi), "Wi-Fi", tint = Color.White, modifier = Modifier.size(16.dp))
        }
        if (net.vpn) {
            Spacer(Modifier.width(6.dp))
            Text(
                "VPN",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                    .padding(horizontal = 3.dp, vertical = 0.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        if (state.rotationLocked) {
            Icon(painterResource(R.drawable.ic_cc_rotation_lock), "Rotation locked", tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text("${net.battery}%", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(5.dp))
        BatteryGlyph(net.battery, net.charging)
    }
}

@Composable
private fun SignalBars(level: Int) {
    Canvas(Modifier.size(width = 18.dp, height = 12.dp)) {
        val bars = 4
        val gapPx = size.width * 0.08f
        val barWidth = (size.width - gapPx * (bars - 1)) / bars
        for (i in 0 until bars) {
            val h = size.height * (0.4f + 0.2f * i)
            drawRoundRect(
                color = if (i < level.coerceAtLeast(0) || level >= 4) Color.White else Color.White.copy(alpha = 0.3f),
                topLeft = Offset(i * (barWidth + gapPx), size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth * 0.3f),
            )
        }
    }
}

@Composable
private fun BatteryGlyph(percent: Int, charging: Boolean) {
    Canvas(Modifier.size(width = 26.dp, height = 12.dp)) {
        val body = Size(size.width * 0.9f, size.height)
        val stroke = size.height * 0.09f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.45f),
            size = body,
            cornerRadius = CornerRadius(size.height * 0.3f),
            style = Stroke(stroke),
        )
        val inset = stroke * 1.8f
        val fillWidth = (body.width - inset * 2) * (percent.coerceIn(0, 100) / 100f)
        drawRoundRect(
            color = when {
                charging -> IosGreen
                percent <= 20 -> IosRed
                else -> Color.White
            },
            topLeft = Offset(inset, inset),
            size = Size(fillWidth, body.height - inset * 2),
            cornerRadius = CornerRadius(size.height * 0.18f),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.45f),
            topLeft = Offset(body.width + size.width * 0.02f, size.height * 0.32f),
            size = Size(size.width * 0.06f, size.height * 0.36f),
            cornerRadius = CornerRadius(size.width * 0.03f),
        )
    }
}

/** Wide glass now-playing card: artwork, title, AirPlay, controls and a scrub bar with times. */
@Composable
private fun MediaCard(
    music: IslandContent.Music?,
    modifier: Modifier,
    onExpand: () -> Unit,
    onOutput: () -> Unit,
) {
    val enabled = music != null
    Column(
        modifier
            .liquidGlass(RoundedCornerShape(32.dp), fill = 0.07f, border = 0.42f, elevation = 8.dp)
            .clip(RoundedCornerShape(32.dp))
            .clickable(onClickLabel = "Open player", onClick = onExpand)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(music?.artwork, 46.dp, 10.dp, description = music?.title ?: "Music artwork")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = music?.title ?: "Not Playing",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = music?.artist?.takeIf { it.isNotBlank() } ?: "Music",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AccessibleIconButton(
                label = "Audio output",
                visualSize = 36.dp,
                background = Color.White.copy(alpha = 0.14f),
                onClick = onOutput,
            ) {
                Icon(painterResource(R.drawable.ic_cc_airplay), null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(38.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tint = Color.White.copy(alpha = if (enabled) 0.95f else 0.35f)
            PlainIcon(R.drawable.ic_cc_previous, "Previous", tint, 28.dp, enabled) { MediaActions.previous() }
            PlainIcon(
                if (music?.playing == true) R.drawable.ic_cc_pause else R.drawable.ic_cc_play,
                if (music?.playing == true) "Pause" else "Play",
                tint,
                34.dp,
                enabled,
            ) { MediaActions.toggle() }
            PlainIcon(R.drawable.ic_cc_next, "Next", tint, 28.dp, enabled) { MediaActions.next() }
        }
        Spacer(Modifier.weight(1f))
        if (music != null && music.durationMs > 0) {
            val position = rememberLivePosition(music)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(clockText(position), color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    ScrubBar(position, music.durationMs, Color.White) { MediaActions.seekTo(it) }
                }
                Spacer(Modifier.width(8.dp))
                Text("-" + clockText(music.durationMs - position), color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
            }
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
            )
        }
    }
}

/**
 * The iOS 2 × 2 connectivity block: aeroplane, mobile data, Wi-Fi and
 * Bluetooth as four round switches inside one glass square.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ConnectivityModule(
    state: QuickSettings.State,
    size: Dp,
    gap: Dp,
    onAirplane: () -> Unit,
    onCellular: () -> Unit,
    onWifi: () -> Unit,
    onBluetooth: () -> Unit,
    onExpand: () -> Unit,
) {
    val button = (size - gap * 2.5f) / 2
    Column(
        Modifier
            .size(size)
            .liquidGlass(RoundedCornerShape(size * 0.26f), fill = 0.05f, border = 0.35f, elevation = 8.dp)
            .clip(RoundedCornerShape(size * 0.26f))
            // iOS: hold the block (or tap between the buttons) for the big card.
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Show all connections",
                onLongClick = onExpand,
                onClick = onExpand,
            )
            .padding(gap),
        verticalArrangement = Arrangement.spacedBy(gap / 2),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap / 2)) {
            CircleButton(
                icon = R.drawable.ic_cc_airplane,
                label = "Aeroplane mode",
                size = button,
                background = if (state.airplane) IosOrange else null,
                onLongClick = onExpand,
                onClick = onAirplane,
            )
            CircleButton(
                icon = R.drawable.ic_cc_cellular,
                label = "Mobile data",
                size = button,
                background = if (state.mobileData && !state.airplane) IosGreen else null,
                onLongClick = onExpand,
                onClick = onCellular,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap / 2)) {
            CircleButton(
                icon = R.drawable.ic_cc_wifi,
                label = "Wi-Fi",
                size = button,
                background = if (state.wifi) IosBlue else null,
                onLongClick = onExpand,
                onClick = onWifi,
            )
            CircleButton(
                icon = R.drawable.ic_cc_bluetooth,
                label = "Bluetooth",
                size = button,
                background = if (state.bluetooth) IosBlue else null,
                onLongClick = onExpand,
                onClick = onBluetooth,
            )
        }
    }
}

/** The compact now-playing tile that shares the top row with connectivity. */
@Composable
private fun MediaTile(
    music: IslandContent.Music?,
    modifier: Modifier,
    onExpand: () -> Unit,
    onOutput: () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier
            .liquidGlass(shape, fill = 0.07f, border = 0.42f, elevation = 8.dp)
            .clip(shape)
            .clickable(onClickLabel = "Open player", onClick = onExpand)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(music?.artwork, 32.dp, 8.dp, description = music?.title ?: "Music artwork")
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    music?.title ?: "Not Playing",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    music?.artist?.takeIf { it.isNotBlank() } ?: "Music",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val enabled = music != null
            val tint = Color.White.copy(alpha = if (enabled) 0.95f else 0.35f)
            PlainIcon(R.drawable.ic_cc_previous, "Previous", tint, 20.dp, enabled) { MediaActions.previous() }
            PlainIcon(
                if (music?.playing == true) R.drawable.ic_cc_pause else R.drawable.ic_cc_play,
                if (music?.playing == true) "Pause" else "Play",
                tint,
                26.dp,
                enabled,
            ) { MediaActions.toggle() }
            PlainIcon(R.drawable.ic_cc_next, "Next", tint, 20.dp, enabled) { MediaActions.next() }
        }
        Spacer(Modifier.height(6.dp))
        val fraction = if (music != null && music.durationMs > 0) {
            (rememberLivePosition(music).toFloat() / music.durationMs).coerceIn(0f, 1f)
        } else 0f
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}

/** iOS 18's Connectivity page: four large labelled switches and VPN. */
@Composable
private fun ConnectivityPage(
    state: QuickSettings.State,
    net: NetInfo,
    unit: Dp,
    gap: Dp,
    onAirplane: () -> Unit,
    onCellular: () -> Unit,
    onWifi: () -> Unit,
    onBluetooth: () -> Unit,
    onVpn: () -> Unit,
) {
    val pill = unit * 2 + gap
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            CcPill(
                icon = R.drawable.ic_cc_airplane,
                title = "Aeroplane",
                subtitle = if (state.airplane) "On" else "Off",
                on = state.airplane,
                width = pill,
                height = unit,
                onColor = IosOrange,
                onClick = onAirplane,
            )
            CcPill(
                icon = R.drawable.ic_cc_cellular,
                title = "Mobile Data",
                subtitle = when {
                    state.airplane -> "Aeroplane Mode"
                    state.mobileData -> net.carrier.ifBlank { "On" }
                    else -> "Off"
                },
                on = state.mobileData && !state.airplane,
                width = pill,
                height = unit,
                onColor = IosGreen,
                onClick = onCellular,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            CcPill(
                icon = R.drawable.ic_cc_wifi,
                title = "Wi-Fi",
                subtitle = if (state.wifi) net.wifiName ?: "Connected" else "Off",
                on = state.wifi,
                width = pill,
                height = unit,
                onClick = onWifi,
            )
            CcPill(
                icon = R.drawable.ic_cc_bluetooth,
                title = "Bluetooth",
                subtitle = if (state.bluetooth) net.btName ?: "On" else "Off",
                on = state.bluetooth,
                width = pill,
                height = unit,
                onClick = onBluetooth,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            CcPill(
                icon = R.drawable.ic_cc_vpn,
                title = "VPN",
                subtitle = if (net.vpn) "Connected" else "Not Connected",
                on = net.vpn,
                width = pill,
                height = unit,
                onClick = onVpn,
            )
        }
    }
}

/** The iOS page icons down the right edge: Favourites, Now Playing, Connectivity. */
@Composable
private fun ControlCenterPages(page: Int, onPage: (Int) -> Unit) {
    val icons = listOf(R.drawable.ic_cc_heart, R.drawable.ic_cc_note, R.drawable.ic_cc_wifi)
    val labels = listOf("Favourites", "Now Playing", "Connectivity")
    icons.forEachIndexed { index, icon ->
        val selected = index == page
        AccessibleIconButton(
            label = labels[index],
            visualSize = 30.dp,
            background = if (selected) Color.White else Color.White.copy(alpha = 0.16f),
            onClick = { onPage(index) },
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = if (selected) Ink else Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/**
 * iOS 26 pill: round icon, title and subtitle. Glass when off; white with a
 * coloured icon circle when on.
 */
@Composable
private fun CcPill(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String?,
    on: Boolean,
    width: Dp,
    height: Dp,
    onColor: Color = IosBlue,
    onIcon: Color = Color.White,
    @DrawableRes trailing: Int? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(height / 2)
    val surface = if (on) {
        Modifier.shadow(6.dp, shape, clip = false).clip(shape).background(Color.White)
    } else {
        Modifier.liquidGlass(shape, fill = 0.07f, border = 0.42f, elevation = 6.dp)
    }
    val text = if (on) Ink else Color.White
    Row(
        Modifier
            .size(width, height)
            .then(surface)
            .clickable(role = Role.Button, onClickLabel = title, onClick = onClick)
            .padding(start = height * 0.14f, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val circle = height * 0.68f
        Box(
            Modifier
                .size(circle)
                .clip(CircleShape)
                .background(if (on) onColor else Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, tint = if (on) onIcon else Color.White, modifier = Modifier.size(circle * 0.52f))
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, color = text.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Icon(painterResource(trailing), null, tint = text.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
        }
    }
}

/* ------------------------------------------------------------------ */
/* Controls                                                            */
/* ------------------------------------------------------------------ */

/**
 * Round Control Centre button. With no [background] it is a glass circle;
 * with one it is a solid circle (an "on" switch).
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun CircleButton(
    @DrawableRes icon: Int,
    label: String,
    size: Dp,
    background: Color? = null,
    tint: Color = Color.White,
    flat: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val base = Modifier.size(size)
    val styled = when {
        background == null ->
            base.liquidGlass(CircleShape, fill = 0.07f, border = 0.42f, elevation = 6.dp)
        flat -> base.clip(CircleShape).background(background)
        else -> base
            .shadow(6.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(background)
    }
    Box(
        Modifier
            .defaultMinSize(minWidth = A11yTouchTarget, minHeight = A11yTouchTarget)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        role = Role.Button,
                        onClickLabel = label,
                        onLongClick = onLongClick,
                        onClick = onClick,
                    ).a11yLabel(label)
                } else {
                    Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick).a11yLabel(label)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(styled, contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.44f),
            )
        }
    }
}

@Composable
private fun PlainIcon(
    @DrawableRes icon: Int,
    label: String,
    tint: Color,
    size: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    AccessibleIconButton(
        label = label,
        visualSize = size,
        enabled = enabled,
        onClick = onClick,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

/** Tall iOS slider: white fill rises from the bottom; drag or tap to set. */
@Composable
private fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    @DrawableRes icon: Int,
    iconTint: Color,
    label: String,
    width: Dp,
    height: Dp,
) {
    val current by rememberUpdatedState(value)
    val onChange by rememberUpdatedState(onValueChange)
    val level = value.coerceIn(0f, 1f)

    Box(
        Modifier
            .size(width, height)
            .liquidGlass(RoundedCornerShape(width / 2), fill = 0.07f, border = 0.42f, elevation = 6.dp)
            .a11ySlider(label, level, onValueChange)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onChange((1f - offset.y / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = current },
                    onVerticalDrag = { change, delta ->
                        change.consume()
                        dragged = (dragged - delta / size.height).coerceIn(0f, 1f)
                        onChange(dragged)
                    },
                )
            },
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(level)
                .background(Color.White.copy(alpha = 0.96f)),
        )
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            // Coloured on the white fill, white on the glass.
            tint = if (level > 0.2f) iconTint else Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = width * 0.26f)
                .size(width * 0.42f),
        )
    }
}

/* ------------------------------------------------------------------ */
/* Helpers                                                             */
/* ------------------------------------------------------------------ */

private fun toast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

private fun needsAccessibility(context: Context, what: String) {
    toast(context, "Turn on \u201c${OurHelper.Depth.switchName}\u201d in Accessibility to open $what from here")
    DepthCaptureService.openSettings(context)
}

private fun findActivity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** Fallback without "Modify system settings": brightness for this screen only. */
private fun applyWindowBrightness(context: Context, value: Float) {
    val activity = findActivity(context) ?: return
    val attributes = activity.window.attributes
    attributes.screenBrightness = value.coerceIn(0.02f, 1f)
    activity.window.attributes = attributes
}

/**
 * The big now-playing card Control Centre opens when the player is tapped, as
 * on iOS: large artwork, title and artist, the scrub bar, big transport
 * controls, a volume slider and the audio output button. Tap outside or swipe
 * down to put it back.
 */
@Composable
private fun ExpandedPlayer(
    music: IslandContent.Music?,
    volume: Float,
    onVolume: (Float) -> Unit,
    onOutput: () -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    val shape = RoundedCornerShape(44.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { _, delta -> pulled += delta },
                    onDragEnd = { if (kotlin.math.abs(pulled) > 90f) onClose() },
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .padding(top = 44.dp)
                .fillMaxWidth()
                .liquidGlass(shape, fill = 0.10f, border = 0.42f, elevation = 18.dp)
                .clip(shape)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf((music?.accent ?: Color(0xFF3A3A3C)).copy(alpha = 0.42f), Color.Black.copy(alpha = 0.62f))
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = 26.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.86f)
                    .aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(22.dp), clip = false)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClickLabel = "Open app", onClick = onOpenApp),
                contentAlignment = Alignment.Center,
            ) {
                val art = music?.artwork
                if (art != null) {
                    Image(
                        bitmap = art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painterResource(R.drawable.ic_cc_play),
                        null,
                        tint = Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
            Spacer(Modifier.height(26.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = music?.title ?: "Not Playing",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = music?.artist?.takeIf { it.isNotBlank() } ?: "Music",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AccessibleIconButton(
                    label = "Audio output",
                    visualSize = 40.dp,
                    background = Color.White.copy(alpha = 0.14f),
                    onClick = onOutput,
                ) {
                    Icon(painterResource(R.drawable.ic_cc_airplay), null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            if (music != null && music.durationMs > 0) {
                val position = rememberLivePosition(music)
                ScrubBar(position, music.durationMs, Color.White) { MediaActions.seekTo(it) }
                Row(Modifier.fillMaxWidth()) {
                    Text(clockText(position), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text("-" + clockText(music.durationMs - position), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val enabled = music != null
                val tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f)
                PlainIcon(R.drawable.ic_cc_previous, "Previous", tint, 40.dp, enabled) { MediaActions.previous() }
                PlainIcon(
                    if (music?.playing == true) R.drawable.ic_cc_pause else R.drawable.ic_cc_play,
                    if (music?.playing == true) "Pause" else "Play",
                    tint,
                    52.dp,
                    enabled,
                ) { MediaActions.toggle() }
                PlainIcon(R.drawable.ic_cc_next, "Next", tint, 40.dp, enabled) { MediaActions.next() }
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_cc_volume), null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                HorizontalLevel(volume, onVolume, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Icon(painterResource(R.drawable.ic_cc_volume), "Volume", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** A thin iOS level bar that you drag anywhere along, like the player volume. */
@Composable
private fun HorizontalLevel(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val onChange by rememberUpdatedState(onValueChange)
    var dragging by remember { mutableStateOf(false) }
    val thickness by androidx.compose.animation.core.animateDpAsState(if (dragging) 12.dp else 7.dp, label = "levelThickness")
    Box(
        modifier
            .height(A11yTouchTarget)
            .a11ySlider("Volume", value, onValueChange)
            .pointerInput(Unit) {
                detectTapGestures { offset -> onChange((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        onChange((offset.x / size.width).coerceIn(0f, 1f))
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    change.consume()
                    onChange((change.position.x / size.width).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(thickness)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(value.coerceIn(0f, 1f))
                    .background(Color.White)
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Editable round controls                                             */
/* ------------------------------------------------------------------ */

/**
 * The round controls in rows of four. In edit mode they jiggle like iOS and
 * carry a − badge; a long press anywhere on them starts edit mode.
 */
@Composable
private fun TileGrid(
    tiles: List<CcTile>,
    editing: Boolean,
    unit: Dp,
    gap: Dp,
    isOn: (CcTile) -> Boolean,
    onRemove: (CcTile) -> Unit,
    onLongPress: () -> Unit,
    onClick: (CcTile) -> Unit,
) {
    if (tiles.isEmpty()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(unit)
                .defaultMinSize(minHeight = A11yTouchTarget)
                .clip(RoundedCornerShape(unit / 2))
                .background(Color.White.copy(alpha = 0.06f))
                .clickable(onClick = onLongPress)
                .a11yLabel("Add controls"),
            contentAlignment = Alignment.Center,
        ) {
            Text("Tap + to add controls", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        }
        return
    }
    // Gesture handlers outlive recompositions: always call the latest callbacks.
    val remove by rememberUpdatedState(onRemove)
    val click by rememberUpdatedState(onClick)
    val longPress by rememberUpdatedState(onLongPress)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { tile ->
                    key(tile.id) {
                        val on = isOn(tile)
                        val wobble = jiggle(editing, tile.ordinal)
                        Box(
                            Modifier
                                .size(unit)
                                .graphicsLayer { rotationZ = wobble }
                                .a11yClickAction(
                                    label = "${tile.label}, ${if (on) "on" else "off"}${if (editing) ", remove" else ""}",
                                    action = { if (editing) remove(tile) else click(tile) },
                                )
                                .semantics {
                                    stateDescription = if (on) "On" else "Off"
                                    if (!editing) {
                                        this.onLongClick(action = {
                                            longPress()
                                            true
                                        })
                                    }
                                }
                                .pointerInput(editing) {
                                    detectTapGestures(
                                        onLongPress = { if (!editing) longPress() },
                                        onTap = { if (editing) remove(tile) else click(tile) },
                                    )
                                },
                        ) {
                            TileFace(tile, on, unit)
                            if (editing) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .size(22.dp)
                                        .shadow(3.dp, CircleShape)
                                        .clip(CircleShape)
                                        // iOS edit badge: a light circle with a grey minus.
                                        .background(Color(0xFFF4F4F6)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_cc_minus),
                                        contentDescription = null,
                                        tint = Color(0xFF6C6C70),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileFace(tile: CcTile, on: Boolean, size: Dp) {
    val onColor = when (tile) {
        CcTile.Torch -> IosYellow
        CcTile.LowPower -> IosYellow
        CcTile.Location, CcTile.Hotspot -> IosBlue
        CcTile.Ringer -> IosRed
        CcTile.DndHour -> IosPurple
        else -> Color.White
    }
    val base = Modifier.size(size)
    val styled = if (on) {
        base.shadow(6.dp, CircleShape, clip = false).clip(CircleShape).background(onColor)
    } else {
        base.liquidGlass(CircleShape, fill = 0.07f, border = 0.42f, elevation = 6.dp)
    }
    Box(styled, contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(tile.icon),
            contentDescription = null,
            tint = if (on) (if (onColor == Color.White || onColor == IosYellow) Ink else Color.White) else Color.White,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

/** A small, slightly different wobble per control, like iOS edit mode. */
@Composable
private fun jiggle(active: Boolean, seed: Int): Float {
    if (!active) return 0f
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(seed) {
        val period = 260f + (seed * 37) % 60
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val t = (now - start) / 1_000_000f
                angle = 1.6f * kotlin.math.sin(t / period * 2f * Math.PI.toFloat() + seed)
            }
        }
    }
    return angle
}

/** iOS "Add a Control": every control that is not in the panel yet. */
@Composable
private fun AddControls(
    missing: List<CcTile>,
    showMusic: Boolean,
    onAdd: (CcTile) -> Unit,
    onMusic: (Boolean) -> Unit,
    onReset: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .liquidGlass(shape, fill = 0.10f, border = 0.36f, elevation = 8.dp)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(vertical = 8.dp),
    ) {
        Text(
            "ADD A CONTROL",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        AddRow(
            icon = R.drawable.ic_cc_note,
            label = if (showMusic) "Hide Now Playing" else "Show Now Playing",
            adding = !showMusic,
        ) { onMusic(!showMusic) }
        missing.forEach { tile ->
            key(tile.id) { AddRow(tile.icon, tile.label, adding = true) { onAdd(tile) } }
        }
        Text(
            "Reset Controls",
            color = IosBlue,
            fontSize = 15.sp,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = A11yTouchTarget)
                .clickable(onClick = onReset)
                .a11yLabel("Reset controls")
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun AddRow(@DrawableRes icon: Int, label: String, adding: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = A11yTouchTarget)
            .clickable(onClick = onClick)
            .a11yLabel(if (adding) "Add $label" else "Remove $label")
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (adding) IosGreen else IosRed),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (adding) R.drawable.ic_cc_add else R.drawable.ic_cc_minus),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/* ------------------------------------------------------------------ */
/* The big connectivity card (hold the 2 x 2 block)                    */
/* ------------------------------------------------------------------ */

private enum class ConnList { Wifi, Bluetooth }

/**
 * iOS: holding the connectivity block grows it into a big card with six
 * labelled controls: Aeroplane Mode, Quick Share (Android's AirDrop), Mobile
 * Data, Personal Hotspot, Wi-Fi and Bluetooth. Holding Wi-Fi or Bluetooth
 * shows nearby networks or paired devices.
 */
@Composable
private fun ExpandedConnectivity(
    state: QuickSettings.State,
    net: NetInfo,
    hotspot: Boolean,
    onAirplane: () -> Unit,
    onCellular: () -> Unit,
    onWifi: () -> Unit,
    onBluetooth: () -> Unit,
    onHotspot: () -> Unit,
    onQuickShare: () -> Unit,
    onClose: () -> Unit,
) {
    var list by remember { mutableStateOf<ConnList?>(null) }
    BackHandler(enabled = list != null) { list = null }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val shape = RoundedCornerShape(44.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { _, delta -> pulled += delta },
                    onDragEnd = { if (kotlin.math.abs(pulled) > 90f) onClose() },
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .padding(top = 44.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .liquidGlass(shape, fill = 0.10f, border = 0.42f, elevation = 18.dp)
                .clip(shape)
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f))
                .padding(horizontal = 18.dp, vertical = 26.dp),
        ) {
            Crossfade(targetState = list, label = "connList") { shown ->
                when (shown) {
                    null -> Column {
                        Row(Modifier.fillMaxWidth()) {
                            ConnBig(
                                R.drawable.ic_cc_airplane, "Aeroplane Mode", if (state.airplane) "On" else "Off",
                                if (state.airplane) IosOrange else null, Modifier.weight(1f), onClick = onAirplane,
                            )
                            ConnBig(
                                R.drawable.ic_cc_quickshare, "Quick Share", "Nearby sharing",
                                null, Modifier.weight(1f), onClick = onQuickShare,
                            )
                        }
                        Spacer(Modifier.height(22.dp))
                        Row(Modifier.fillMaxWidth()) {
                            val dataOn = state.mobileData && !state.airplane
                            ConnBig(
                                R.drawable.ic_cc_cellular, "Mobile Data",
                                when {
                                    state.airplane -> "Aeroplane Mode"
                                    dataOn -> net.carrier.ifBlank { "On" }
                                    else -> "Off"
                                },
                                if (dataOn) IosGreen else null, Modifier.weight(1f), onClick = onCellular,
                            )
                            ConnBig(
                                R.drawable.ic_cc_hotspot, "Personal Hotspot", if (hotspot) "Discoverable" else "Not Discoverable",
                                if (hotspot) IosGreen else null, Modifier.weight(1f), onClick = onHotspot,
                            )
                        }
                        Spacer(Modifier.height(22.dp))
                        Row(Modifier.fillMaxWidth()) {
                            ConnBig(
                                R.drawable.ic_cc_wifi, "Wi-Fi",
                                if (state.wifi) net.wifiName ?: "On" else "Off",
                                if (state.wifi) IosBlue else null, Modifier.weight(1f),
                                onLongClick = {
                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    list = ConnList.Wifi
                                },
                                onClick = onWifi,
                            )
                            ConnBig(
                                R.drawable.ic_cc_bluetooth, "Bluetooth",
                                if (state.bluetooth) net.btName ?: "On" else "Off",
                                if (state.bluetooth) IosBlue else null, Modifier.weight(1f),
                                onLongClick = {
                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    list = ConnList.Bluetooth
                                },
                                onClick = onBluetooth,
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Hold Wi-Fi or Bluetooth for networks and devices",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    ConnList.Wifi -> WifiListCard(state.wifi, onToggle = onWifi, onBack = { list = null })
                    ConnList.Bluetooth -> BluetoothListCard(state.bluetooth, onToggle = onBluetooth, onBack = { list = null })
                }
            }
        }
    }
}

/** One of the six big controls: a round switch with its name and state under it. */
@Composable
private fun ConnBig(
    @DrawableRes icon: Int,
    title: String,
    status: String,
    onColor: Color?,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        CircleButton(icon = icon, label = title, size = 64.dp, background = onColor, onLongClick = onLongClick, onClick = onClick)
        Spacer(Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            status,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** The list's top line: back, the name and its on/off switch. */
@Composable
private fun ConnListHeader(title: String, on: Boolean, onToggle: () -> Unit, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            "\u2039",
            color = Color.White,
            fontSize = 30.sp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .padding(horizontal = 10.dp),
        )
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = on,
            onCheckedChange = { onToggle() },
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedTrackColor = IosGreen,
                checkedThumbColor = Color.White,
                checkedBorderColor = Color.Transparent,
            ),
        )
    }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color.White.copy(alpha = 0.18f)))
}

@Composable
private fun ConnRow(
    title: String,
    trailing: String? = null,
    @DrawableRes leading: Int? = null,
    @DrawableRes icon: Int? = null,
    iconAlpha: Float = 1f,
    @DrawableRes lock: Int? = null,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(22.dp)) {
            if (leading != null) Icon(painterResource(leading), null, tint = IosBlue, modifier = Modifier.size(16.dp))
        }
        Text(
            title,
            color = if (accent) IosBlue else Color.White,
            fontSize = 15.sp,
            fontWeight = if (leading != null) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(trailing, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, maxLines = 1)
            Spacer(Modifier.width(8.dp))
        }
        if (lock != null) {
            Icon(painterResource(lock), null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(8.dp))
        }
        if (icon != null) {
            Icon(painterResource(icon), null, tint = Color.White.copy(alpha = iconAlpha), modifier = Modifier.size(17.dp))
        }
    }
}

/** iOS Wi-Fi menu: nearby networks; tap one to connect in Android's own Wi-Fi panel. */
@Composable
private fun WifiListCard(on: Boolean, onToggle: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ConnectivityLists.hasWifiListPermission(context)) }
    var spots by remember { mutableStateOf<List<WifiSpot>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(on) {
        ConnectivityLists.startScan(context)
        while (true) {
            allowed = ConnectivityLists.hasWifiListPermission(context)
            spots = withContext(Dispatchers.IO) { ConnectivityLists.wifiSpots(context) }
            loaded = true
            delay(2_500L)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        ConnListHeader("Wi-Fi", on, onToggle, onBack)
        Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            when {
                !on -> ConnNote("Wi-Fi is off.")
                !allowed -> {
                    ConnNote("Android shows nearby networks only to apps with precise location.")
                    ConnRow("Allow to see networks", accent = true) {
                        ConnectivityLists.askPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                }
                spots.isEmpty() -> ConnNote(if (loaded) "No networks found." else "Looking for networks\u2026")
                else -> {
                    Text(
                        "Networks",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 2.dp),
                    )
                    spots.forEach { spot ->
                        ConnRow(
                            title = spot.ssid,
                            leading = if (spot.connected) R.drawable.ic_cc_check else null,
                            icon = R.drawable.ic_cc_wifi,
                            iconAlpha = 0.35f + 0.65f * (spot.level.coerceIn(0, 3) / 3f),
                            lock = if (spot.secured) R.drawable.ic_cc_lock else null,
                        ) { ConnectivityLists.openWifiPanel(context) }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color.White.copy(alpha = 0.18f)))
        ConnRow("Wi-Fi Settings\u2026") { ConnectivityLists.openWifiSettings(context) }
    }
}

/** iOS Bluetooth menu: paired devices; tap one to connect in Bluetooth settings. */
@Composable
private fun BluetoothListCard(on: Boolean, onToggle: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ConnectivityLists.hasBluetoothPermission(context)) }
    var spots by remember { mutableStateOf<List<BtSpot>>(emptyList()) }
    LaunchedEffect(on) {
        while (true) {
            allowed = ConnectivityLists.hasBluetoothPermission(context)
            spots = withContext(Dispatchers.IO) { ConnectivityLists.btSpots(context) }
            delay(2_000L)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        ConnListHeader("Bluetooth", on, onToggle, onBack)
        Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            when {
                !on -> ConnNote("Bluetooth is off.")
                !allowed -> {
                    ConnNote("Allow \u201cNearby devices\u201d so Lidox can list your Bluetooth devices.")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        ConnRow("Allow Nearby devices", accent = true) {
                            ConnectivityLists.askPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    }
                }
                spots.isEmpty() -> ConnNote("No paired devices.")
                else -> {
                    Text(
                        "Devices",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 2.dp),
                    )
                    spots.forEach { spot ->
                        ConnRow(
                            title = spot.name,
                            leading = if (spot.connected) R.drawable.ic_cc_check else null,
                            trailing = if (spot.connected) "Connected" else "Not Connected",
                            icon = R.drawable.ic_cc_bluetooth,
                            iconAlpha = if (spot.connected) 1f else 0.5f,
                        ) { ConnectivityLists.openBluetoothSettings(context) }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color.White.copy(alpha = 0.18f)))
        ConnRow("Bluetooth Settings\u2026") { ConnectivityLists.openBluetoothSettings(context) }
    }
}

@Composable
private fun ConnNote(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.6f),
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 14.dp),
    )
}
