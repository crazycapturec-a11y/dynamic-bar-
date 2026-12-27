package com.liquidglass.suite.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liquidglass.suite.BuildConfig
import com.liquidglass.suite.HomeActivity
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.DynamicIsland
import com.liquidglass.suite.dynamicbar.IslandActions
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandGeometry
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.IslandService
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.dynamicbar.sources.PhoneWatcher
import com.liquidglass.suite.launcher.HomePrefs
import com.liquidglass.suite.launcher.IconStyle
import com.liquidglass.suite.launcher.LayoutStore
import com.liquidglass.suite.lockscreen.DepthCaptureService
import com.liquidglass.suite.lockscreen.Clutter
import com.liquidglass.suite.lockscreen.ClutterItem
import com.liquidglass.suite.lockscreen.LockPrefs
import com.liquidglass.suite.lockscreen.LockStyle
import com.liquidglass.suite.lockscreen.LockTrigger
import com.liquidglass.suite.lockscreen.WallpaperDepth
import com.liquidglass.suite.standby.StandByPrefs
import com.liquidglass.suite.standby.StandByTrigger
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The pages of the settings app. */
private enum class Page(val title: String, val parentName: String? = null) {
    Main("Settings"),
    Behavior("Dynamic Island"),
    Notifications("Dynamic Island"),
    Position("Position & Camera"),
    LockScreen("Lock Screen"),
    ClockWidgets("Clock & Widgets", "LockScreen"),
    SystemClutter("Hide System Clutter", "LockScreen"),
    FilterSummary("Filter & Summary", "LockScreen"),
    HideInApps("Hide in Apps", "Behavior"),
    BlurGlass("Blur & Liquid Glass"),
    Smart("Smart Features"),
    History("Notification History", "Smart"),
    ControlCenter("Control Center"),
    Launcher("Launcher"),
    Permissions("Permissions"),
    Privacy("Privacy Policy"),
    Tips("Tips"),
    GameMode("Game Mode"),
    ;

    /** The page the back button returns to. */
    val parent: Page get() = parentName?.let { Page.valueOf(it) } ?: Main

    /** How many levels below Main: decides which way pages slide. */
    val depth: Int get() = if (this == Main) 0 else parent.depth + 1
}

/** Permission state, re-read every time the app comes back to the front. */
private class Access(
    val overlay: Boolean,
    val listener: Boolean,
    val phone: Boolean,
    val answer: Boolean,
    val post: Boolean,
    val writeSettings: Boolean,
    val wallpaper: Boolean,
    val depthHelper: Boolean,
) {
    /** The three the island itself depends on. */
    val coreMissing: Int get() = listOf(overlay, listener, phone && answer).count { !it }
}

private fun readAccess(context: android.content.Context) = Access(
    overlay = Settings.canDrawOverlays(context),
    listener = listenerEnabled(context),
    phone = PhoneWatcher.hasPermission(context),
    answer = PhoneWatcher.canAnswer(context),
    post = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED,
    writeSettings = QuickSettings.canWriteSettings(context),
    wallpaper = WallpaperDepth.canRead(context),
    depthHelper = DepthCaptureService.isEnabled(context),
)

@Composable
fun LiquidGlassApp() {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        HomePrefs.init(context)
        LockPrefs.init(context)
        StandByPrefs.init(context)
    }

    var access by remember { mutableStateOf(readAccess(context)) }
    fun refresh() {
        access = readAccess(context)
    }

    val running by IslandService.running.collectAsState()

    val resultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refresh() }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refresh()
        // A grant made while the island is running takes effect without a restart.
        if (running) PhoneWatcher.refresh(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val actions = remember(context) {
        SettingsActions(
            context = context,
            launchIntent = { intent -> runCatching { resultLauncher.launch(intent) } },
            requestPermissions = { list -> if (list.isNotEmpty()) permissionLauncher.launch(list.toTypedArray()) },
        )
    }

    // First open after a new install: the step-by-step guide, once, like a login.
    val guidePending by Onboarding.pending.collectAsState()
    if (guidePending) {
        val appStyleNow by IslandPrefs.appStyle.collectAsState()
        LaunchedEffect(appStyleNow) { SetUi.style = appStyleNow }
        OnboardingFlow(
            readChecks = {
                val now = readAccess(context)
                GuideChecks(
                    overlay = now.overlay,
                    listener = now.listener,
                    phone = now.phone && now.answer,
                    post = now.post,
                    depthHelper = now.depthHelper,
                    switchHelper = SwitchService.isEnabled(context),
                    usage = com.liquidglass.suite.dynamicbar.GameMode.hasUsageAccess(context),
                    island = IslandService.running.value,
                )
            },
            actions = GuideActions(
                overlay = { actions.askOverlay() },
                listener = { actions.askListener() },
                phone = { actions.askPhone(readAccess(context)) },
                post = { actions.askPost() },
                depthHelper = { DepthCaptureService.openSettings(context) },
                switchHelper = { SwitchSetup.open(context) },
                appInfo = { SwitchSetup.openAppInfo(context) },
                usage = { com.liquidglass.suite.dynamicbar.GameMode.openUsageAccess(context) },
                island = { actions.startIsland(readAccess(context)) },
            ),
            onFinish = {
                Onboarding.finish(context)
                refresh()
            },
        )
        return
    }

    var pageName by rememberSaveable { mutableStateOf(Page.Main.name) }
    val page = Page.valueOf(pageName)
    val mainScroll = rememberScrollState()
    BackHandler(enabled = page != Page.Main) { pageName = page.parent.name }
    val open: (Page) -> Unit = { pageName = it.name }
    // Launcher page tab: Home or Motion (the island's animations live there).
    var launcherTab by rememberSaveable { mutableIntStateOf(0) }
    val back: () -> Unit = { pageName = Page.valueOf(pageName).parent.name }

    // Settings → App style: every screen recolours at once.
    val appStyle by IslandPrefs.appStyle.collectAsState()
    val simpleUi = UiPrefs.simple
    LaunchedEffect(appStyle) { SetUi.style = appStyle }

    Box(Modifier.fillMaxSize().background(SetUi.BgBottom)) {
        GraphiteBackground(Modifier.fillMaxSize())
        AnimatedContent(
            targetState = page,
            // Futuristic page change: the new page zooms up out of the glass
            // while the old one swells and fades, with a short slide for direction.
            transitionSpec = {
                if (simpleUi) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(100))
                } else {
                    val deeper = targetState.depth > initialState.depth
                    (
                        slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 320f)) { if (deeper) it / 3 else -it / 3 } +
                            scaleIn(spring(dampingRatio = 0.72f, stiffness = 280f), initialScale = 0.9f) +
                            fadeIn(tween(260))
                        ) togetherWith (
                        scaleOut(tween(220), targetScale = 1.06f) +
                            slideOutHorizontally(tween(260)) { if (deeper) -it / 5 else it / 5 } +
                            fadeOut(tween(180))
                        )
                }
            },
            label = "settingsPage",
        ) { shown ->
            when (shown) {
                Page.Main -> MainPage(access, running, actions, mainScroll, open)
                Page.Behavior -> SettingsPage(shown.title, back) {
                    BehaviorPage(
                        access,
                        actions,
                        openMotion = { launcherTab = 1; open(Page.Launcher) },
                        openHideInApps = { open(Page.HideInApps) },
                    )
                }
                Page.Notifications -> SettingsPage(shown.title, back) {
                    BehaviorPage(
                        access,
                        actions,
                        startTab = 1,
                        openMotion = { launcherTab = 1; open(Page.Launcher) },
                        openHideInApps = { open(Page.HideInApps) },
                    )
                }
                Page.HideInApps -> SettingsPage(shown.title, back) { HideInAppsPage() }
                Page.Position -> SettingsPage(shown.title, back) { PositionPage() }
                Page.LockScreen -> SettingsPage(shown.title, back) { LockScreenPage(access, actions, open) }
                Page.ClockWidgets -> ClockWidgetsScreen(back) { actions.ask(it) }
                Page.SystemClutter -> SettingsPage(shown.title, back) { ClutterPage() }
                Page.FilterSummary -> SettingsPage(shown.title, back) { FilterSummaryPage() }
                Page.BlurGlass -> SettingsPage(shown.title, back) { BlurGlassPage() }
                Page.Smart -> SettingsPage(shown.title, back) { SmartFeaturesPage { open(Page.History) } }
                Page.History -> SettingsPage(shown.title, back) { HistoryPage() }
                Page.ControlCenter -> SettingsPage(shown.title, back) { ControlCenterPage(access, actions) }
                Page.Launcher -> SettingsPage(shown.title, back) { LauncherPage(launcherTab) { launcherTab = it } }
                Page.Permissions -> SettingsPage(shown.title, back) { PermissionsPage(access, actions) }
                Page.Privacy -> SettingsPage(shown.title, back) { PrivacyPolicyPage() }
                Page.Tips -> SettingsPage(shown.title, back) { TipsPage() }
                Page.GameMode -> SettingsPage(shown.title, back) { GameModePage() }
            }
        }
    }
}

/** Everything that leaves the app to ask Android for something. */
private class SettingsActions(
    val context: android.content.Context,
    private val launchIntent: (Intent) -> Unit,
    private val requestPermissions: (List<String>) -> Unit,
) {
    private fun packageUri() = Uri.parse("package:${context.packageName}")

    fun askOverlay() = launchIntent(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri()))

    fun askListener() = launchIntent(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun askWriteSettings() = launchIntent(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri()))

    fun openAndroidSettings() = launchIntent(Intent(Settings.ACTION_SETTINGS))

    fun askPhone(access: Access) {
        val wanted = mutableListOf<String>()
        if (!access.phone) wanted += android.Manifest.permission.READ_PHONE_STATE
        if (!access.answer) wanted += android.Manifest.permission.ANSWER_PHONE_CALLS
        requestPermissions(wanted)
    }

    fun askPost() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(listOf(android.Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    fun askWallpaper() = requestPermissions(listOf(android.Manifest.permission.READ_EXTERNAL_STORAGE))

    fun startIsland(access: Access) {
        // Android 13+: without this the "Island is on" notification is hidden.
        if (!access.post) askPost()
        IslandService.start(context)
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    /** Runtime permissions for lock screen widgets (location, Bluetooth, calendar). */
    fun ask(permissions: List<String>) = requestPermissions(permissions)
}

// ---------------------------------------------------------------------------------------------
// Main page
// ---------------------------------------------------------------------------------------------

@Composable
private fun MainPage(
    access: Access,
    running: Boolean,
    actions: SettingsActions,
    scroll: ScrollState,
    open: (Page) -> Unit,
) {
    val autoAnchor by IslandPrefs.autoAnchor.collectAsState()
    val lockEnabled by LockPrefs.enabled.collectAsState()
    val iconStyle by HomePrefs.iconStyle.collectAsState()
    val notices by IslandPrefs.notices.collectAsState()
    val noticeTime by IslandPrefs.noticeTime.collectAsState()
    val appStyle by IslandPrefs.appStyle.collectAsState()
    val simpleUi = UiPrefs.simple

    // Live numbers for the stats row.
    val music by IslandPrefs.music.collectAsState()
    val calls by IslandPrefs.calls.collectAsState()
    val charging by IslandPrefs.charging.collectAsState()
    val battery by IslandPrefs.batteryAlerts.collectAsState()
    val pills by IslandPrefs.pills.collectAsState()
    val aiGlow by IslandPrefs.aiGlow.collectAsState()
    val beatRing by IslandPrefs.beatRing.collectAsState()
    val unlockAnim by IslandPrefs.unlockAnimation.collectAsState()
    val liveActs by IslandPrefs.liveActivities.collectAsState()
    val standBy by StandByPrefs.enabled.collectAsState()
    val content by IslandController.content.collectAsState()
    val secondary by IslandController.secondary.collectAsState()
    val tertiary by IslandController.tertiary.collectAsState()
    val featuresOn = listOf(
        music, calls, notices, charging, battery, pills, aiGlow, beatRing, unlockAnim, liveActs, lockEnabled, standBy,
    ).count { it }
    val liveNow = (if (content != IslandContent.Idle) 1 else 0) + listOfNotNull(secondary, tertiary).size
    val missing = access.coreMissing
    val on = running && access.overlay

    CompositionLocalProvider(LocalStagger provides remember { Stagger() }) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scroll)
                .padding(horizontal = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    LargeTitle("Lidox")
                    Text(
                        "Settings \u00b7 v${BuildConfig.VERSION_NAME}",
                        color = SetUi.Dim,
                        fontSize = 14.sp,
                        fontFamily = SetUi.Font,
                        modifier = Modifier.padding(start = 7.dp, bottom = 14.dp),
                    )
                }
                AppLogo()
            }

            // A new version downloaded in the background: one tap to install.
            UpdateBanner()

            // Once after each update: a short follow card with a Skip.
            // Simple UI removes this promotional card, not any app feature.
            if (!simpleUi) FollowBanner()

            // Hero: the living orb, the island's state and the master switch.
            Row(
                Modifier
                    .riseIn()
                    .setCard(SetUi.CardShape)
                    .touchGlow()
                    .padding(start = 14.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusOrb(on)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (on) "Island is live" else "Island is off",
                        color = SetUi.Text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SetUi.Font,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = when {
                            !access.overlay -> "Needs \u201cdisplay over other apps\u201d"
                            on && liveNow > 0 -> "$liveNow live on the island now"
                            on -> "Resting on your camera"
                            else -> "Turn it on with the switch"
                        },
                        color = SetUi.Dim,
                        fontSize = 13.5.sp,
                        fontFamily = SetUi.Font,
                    )
                    Spacer(Modifier.height(9.dp))
                    StatusChip(
                        text = when {
                            on && missing == 0 -> "All systems on"
                            on -> "$missing permission${if (missing == 1) "" else "s"} missing"
                            else -> "Offline"
                        },
                        color = when {
                            on && missing == 0 -> SetUi.Green
                            on -> SetUi.Orange
                            else -> SetUi.Danger
                        },
                    )
                }
                Spacer(Modifier.width(8.dp))
                IosSwitch(
                    checked = on,
                    label = "Island",
                    onCheckedChange = { turnOn ->
                        when {
                            !turnOn -> IslandService.stop(actions.context)
                            access.overlay -> actions.startIsland(access)
                            else -> actions.askOverlay()
                        }
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            GlowButton("Turn everything on") {
                IslandPrefs.setMusic(true)
                IslandPrefs.setCalls(true)
                IslandPrefs.setNotices(true)
                IslandPrefs.setCharging(true)
                IslandPrefs.setBatteryAlerts(true)
                IslandPrefs.setPills(true)
                IslandPrefs.setRingerPill(true)
                IslandPrefs.setTorchPill(true)
                IslandPrefs.setVpnPill(true)
                IslandPrefs.setHeadsetPill(true)
                IslandPrefs.setAutoAnchor(true)
                LockPrefs.setEnabled(true)
                LockPrefs.setDepth(true)
                StandByPrefs.setEnabled(true)
                if (access.overlay) actions.startIsland(access)
                if (access.coreMissing > 0) {
                    actions.toast("Allow the permissions below to finish")
                    open(Page.Permissions)
                } else {
                    actions.toast("Everything is on")
                }
            }
            if (!simpleUi) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(featuresOn, "Features on", Modifier.weight(1f))
                    StatCard(liveNow, "Live now", Modifier.weight(1f))
                    StatCard(if (missing == 0) 100 else ((3 - missing).coerceAtLeast(0) * 100 / 3), "Permissions", Modifier.weight(1f), suffix = "%")
                }
            }

            SectionHeader("Island")
            TileRow { m ->
                GlassTile("Dynamic Island", R.drawable.ic_set_tune, SetUi.Indigo, m, value = "General") { open(Page.Behavior) }
                GlassTile(
                    "Notifications",
                    R.drawable.ic_set_bell,
                    SetUi.Red,
                    m,
                    value = if (notices && access.listener) {
                        "On \u00b7 " + com.liquidglass.suite.dynamicbar.NoticeTime.labels[noticeTime.coerceIn(0, 4)]
                    } else {
                        "Off"
                    },
                ) { open(Page.Notifications) }
            }
            RowGap()
            NavRow(
                "Position & Camera",
                R.drawable.ic_set_fit,
                SetUi.Blue,
                value = if (autoAnchor) "On camera" else "Centre",
            ) { open(Page.Position) }

            SectionHeader("System")
            TileRow { m ->
                GlassTile("Lock Screen", R.drawable.ic_cc_lock, SetUi.Blue, m, value = onOff(lockEnabled)) { open(Page.LockScreen) }
                GlassTile("Control Center", R.drawable.ic_set_toggle, SetUi.Indigo, m, value = "On") { open(Page.ControlCenter) }
            }
            RowGap()
            TileRow { m ->
                GlassTile("Launcher", R.drawable.ic_set_grid, SetUi.Teal, m, value = iconStyle.name) { open(Page.Launcher) }
                GlassTile("Blur & Glass", R.drawable.ic_cc_brightness, SetUi.Blue, m, value = "Liquid Glass") { open(Page.BlurGlass) }
            }
            RowGap()
            NavRow(
                "Smart Features",
                R.drawable.ic_cc_bolt,
                SetUi.Purple,
                subtitle = "Codes, edge lighting, history, mute",
            ) { open(Page.Smart) }
            RowGap()
            val gameOn by com.liquidglass.suite.dynamicbar.GameMode.enabled.collectAsState()
            NavRow(
                "Game Mode",
                R.drawable.ic_set_shield,
                SetUi.Red,
                value = onOff(gameOn),
                subtitle = "Helper off in games, back 5 s after",
            ) { open(Page.GameMode) }

            SectionHeader("App style")
            SegmentedCard(AppStyle.labels, appStyle.coerceIn(0, AppStyle.labels.size - 1)) { IslandPrefs.setAppStyle(it) }
            Footnote(
                when (appStyle) {
                    AppStyle.AURORA -> "Aurora: green, pink and teal light drifting behind clear glass."
                    AppStyle.HUD -> "HUD: a sci-fi screen with a grid, a scan line, cut corners and a terminal font."
                    else -> "Neon: deep blue and purple glow, like the Lidox icon."
                }
            )

            SectionHeader("General")
            ToggleRow(
                title = "Simple UI",
                checked = simpleUi,
                onCheckedChange = { UiPrefs.setSimple(it) },
                subtitle = "Fewer animations and decorative effects",
                icon = R.drawable.ic_set_tune,
                tint = SetUi.Teal,
            )
            RowGap()
            TileRow { m ->
                GlassTile(
                    "Permissions",
                    R.drawable.ic_set_shield,
                    SetUi.Green,
                    m,
                    value = if (missing == 0) "All set" else "$missing missing",
                ) { open(Page.Permissions) }
                GlassTile("Tips", R.drawable.ic_set_bulb, SetUi.Orange, m, value = "Gestures & tricks") { open(Page.Tips) }
            }
            RowGap()
            SetRow(
                "Privacy Policy",
                subtitle = "On-device processing, permissions & disclosures",
                icon = R.drawable.ic_set_shield,
                tint = SetUi.Blue,
                chevron = true,
                onClick = { open(Page.Privacy) },
            )
            if (!BuildConfig.PLAY_STORE) RowGap()
            SoftwareUpdateRow()

            Spacer(Modifier.height(26.dp))
            // Tapping the version 7 times shows the one-time guide again on the next open (for testing).
            val versionContext = LocalContext.current
            var versionTaps by remember { mutableIntStateOf(0) }
            Text(
                text = "Lidox \u00b7 Version ${BuildConfig.VERSION_NAME}",
                color = SetUi.Dim,
                fontSize = 13.sp,
                fontFamily = SetUi.Font,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                        versionTaps++
                        if (versionTaps >= 7) {
                            versionTaps = 0
                            Onboarding.showAgain(versionContext)
                            Toast.makeText(versionContext, "Setup guide", Toast.LENGTH_SHORT).show()
                        }
                    },
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** App logo for the header card. */
@Composable
private fun AppLogo() {
    Box(
        Modifier
            .size(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // Lidox: the app icon.
        Image(painterResource(R.drawable.lidox_logo), contentDescription = null, modifier = Modifier.size(54.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Island pages
// ---------------------------------------------------------------------------------------------

@Composable
private fun BehaviorPage(
    access: Access,
    actions: SettingsActions,
    startTab: Int = 0,
    openMotion: () -> Unit = {},
    openHideInApps: () -> Unit = {},
) {
    val music by IslandPrefs.music.collectAsState()
    val calls by IslandPrefs.calls.collectAsState()
    val charging by IslandPrefs.charging.collectAsState()
    val battery by IslandPrefs.batteryAlerts.collectAsState()
    val pills by IslandPrefs.pills.collectAsState()
    val hudPill by IslandPrefs.hudPill.collectAsState()
    val ringer by IslandPrefs.ringerPill.collectAsState()
    val torch by IslandPrefs.torchPill.collectAsState()
    val vpn by IslandPrefs.vpnPill.collectAsState()
    val headset by IslandPrefs.headsetPill.collectAsState()
    val aiGlow by IslandPrefs.aiGlow.collectAsState()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(startTab) }

    Segmented(listOf("General", "Notifications"), tab, { tab = it })
    Spacer(Modifier.height(14.dp))

    if (tab == 0) {
        val pull by IslandPrefs.pullAction.collectAsState()
        SectionHeader("Pull down on the island")
        SegmentedCard(com.liquidglass.suite.dynamicbar.PullAction.labels, pull) { IslandPrefs.setPullAction(it) }
        Footnote(
            if (pull == com.liquidglass.suite.dynamicbar.PullAction.SEARCH) {
                if (BuildConfig.PLAY_STORE) {
                    "A Search or Ask bar grows out of the Dynamic Bar, with your apps, AI apps and the web. " +
                        "Control Centre still opens from the right half of the top edge."
                } else {
                    "iOS 27: a Search or Ask bar grows out of the island, with your apps, AI apps and the web. " +
                        "Control Centre still opens from the right half of the top edge."
                }
            } else {
                "Control Centre opens from the island and from the right half of the top edge, in every app."
            }
        )
        RowGap()
        NavRow(
            "Animations",
            R.drawable.ic_set_tune,
            SetUi.Indigo,
            value = "Launcher \u203a Motion",
            subtitle = "Style and speed of the island, with a live preview.",
            onClick = openMotion,
        )
        RowGap()
        ToggleRow(
            title = "Music player",
            subtitle = if (access.listener) "Any player, with artwork and controls." else "Needs notification access.",
            checked = music,
            onCheckedChange = { IslandPrefs.setMusic(it) },
        )
        RowGap()
        val beatRing by IslandPrefs.beatRing.collectAsState()
        ToggleRow(
            title = "Rainbow beat ring",
            subtitle = "A rainbow runs round the island and pulses to the beat while music plays.",
            checked = beatRing,
            onCheckedChange = { IslandPrefs.setBeatRing(it) },
        )
        RowGap()
        val unlockAnim by IslandPrefs.unlockAnimation.collectAsState()
        val hideIdle by IslandPrefs.hideWhenIdle.collectAsState()
        val idleDrawer by IslandPrefs.idleDrawer.collectAsState()
        val hideCamera by IslandPrefs.hideInCamera.collectAsState()
        val hiddenApps by IslandPrefs.hiddenApps.collectAsState()
        ToggleRow(
            title = "Only when something is running",
            subtitle = "With nothing live, the island shrinks into the camera and hides. Music, calls, timers, notifications and the unlock bring it back.",
            checked = hideIdle,
            onCheckedChange = { IslandPrefs.setHideWhenIdle(it) },
        )
        RowGap()
        ToggleRow(
            title = "Quick actions on tap",
            subtitle = if (BuildConfig.PLAY_STORE) {
                "Tap the resting pill to open Stopwatch, 5m Timer and Torch."
            } else {
                "Tap the resting pill to open Stopwatch, 5m Timer, Torch and Screenshot."
            },
            checked = idleDrawer,
            onCheckedChange = { IslandPrefs.setIdleDrawer(it) },
        )
        RowGap()
        NavRow(
            "Hide in apps",
            R.drawable.ic_set_fit,
            SetUi.Indigo,
            value = when {
                hideCamera && hiddenApps.isNotEmpty() -> "Camera + ${hiddenApps.size}"
                hideCamera -> "Camera"
                hiddenApps.isNotEmpty() -> "${hiddenApps.size} apps"
                else -> "Off"
            },
            subtitle = "Hide the island automatically while the camera or chosen fullscreen apps are open.",
            onClick = openHideInApps,
        )
        RowGap()
        val liveOn by IslandPrefs.liveActivities.collectAsState()
        ToggleRow(
            title = "Live Activities",
            subtitle = "Navigation turns, rides and deliveries on their way, and Clock timers and stopwatches from other apps stay in the island.",
            checked = liveOn,
            onCheckedChange = { IslandPrefs.setLiveActivities(it) },
        )
        RowGap()
        ToggleRow(
            title = if (BuildConfig.PLAY_STORE) "Biometric unlock animation" else "Face ID unlock animation",
            subtitle = "Scan and tick in the island every time you unlock \u2014 fingerprint, face or PIN.",
            checked = unlockAnim,
            onCheckedChange = { IslandPrefs.setUnlockAnimation(it) },
        )
        if (unlockAnim) {
            val unlockStyle by IslandPrefs.unlockStyle.collectAsState()
            RowGap()
            SegmentedCard(com.liquidglass.suite.dynamicbar.UnlockStyle.labels, unlockStyle) { IslandPrefs.setUnlockStyle(it) }
        }
        RowGap()
        val appAuth by IslandPrefs.appAuth.collectAsState()
        ToggleRow(
            title = if (BuildConfig.PLAY_STORE) "Biometric prompt in apps" else "Face ID in apps",
            subtitle = if (BuildConfig.PLAY_STORE) {
                "When an app asks for your fingerprint or face (banking, Wallet, passwords), the bar opens " +
                    "into an authentication badge, then shows a tick. Needs the accessibility helper."
            } else {
                "When an app asks for your fingerprint or face (banking, Google Pay, passwords), the island opens " +
                    "into the iPhone Face ID square, then shows a tick. Needs the accessibility helper."
            },
            checked = appAuth,
            onCheckedChange = { IslandPrefs.setAppAuth(it) },
        )
        if (appAuth && !com.liquidglass.suite.lockscreen.DepthCaptureService.isEnabled(context)) {
            RowGap()
            SetRow(
                "Needs the accessibility helper",
                subtitle = "It tells the island when Android\u2019s fingerprint box is open.",
                action = "Turn on",
                onClick = { com.liquidglass.suite.lockscreen.DepthCaptureService.openSettings(context) },
            )
        }
        RowGap()
        ToggleRow(
            title = "Calls",
            subtitle = if (access.phone) "Ringing and active calls, answer from the island." else "Needs the phone permission.",
            checked = calls,
            onCheckedChange = { IslandPrefs.setCalls(it) },
        )
        RowGap()
        val callBar by IslandPrefs.callBar.collectAsState()
        Text(
            "Green call bar",
            color = SetUi.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = SetUi.Font,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp, top = 4.dp),
        )
        SegmentedCard(com.liquidglass.suite.dynamicbar.CallBarStyle.labels, callBar) { IslandPrefs.setCallBar(it) }
        Footnote(
            if (BuildConfig.PLAY_STORE) {
                "In a call, when you leave the call screen: Green pill = a green pill with the call time at the top-left. " +
                    "Full bar = green across the top, \u201cTap to return to call\u201d. Tap either one to go back to the call. Best with the helper on."
            } else {
                "In a call, when you leave the call screen: Green pill = a green pill with the call time at the top-left, like iPhone X to 13. " +
                    "Full bar = green across the top, \u201cTap to return to call\u201d. Tap either one to go back to the call. Best with the helper on."
            },
        )
        RowGap()
        ToggleRow(
            title = "Charging",
            subtitle = "A short animation when you plug in, and \u201cFully charged\u201d at 100%.",
            checked = charging,
            onCheckedChange = { IslandPrefs.setCharging(it) },
        )
        if (charging) {
            val hold by IslandPrefs.chargeHold.collectAsState()
            RowGap()
            SetRow(
                "Charging animation stays",
                subtitle = if (hold == com.liquidglass.suite.dynamicbar.ChargeHold.UNTIL_UNPLUGGED) {
                    "Stays in the island until you unplug."
                } else if (BuildConfig.PLAY_STORE) {
                    "Then the bar returns to its resting pill."
                } else {
                    "Then the island goes back to normal, like iPhone."
                },
            )
            RowGap()
            SegmentedCard(com.liquidglass.suite.dynamicbar.ChargeHold.labels, hold) { IslandPrefs.setChargeHold(it) }
        }
        RowGap()
        ToggleRow(
            title = "Low battery",
            subtitle = "A warning pill under 15%.",
            checked = battery,
            onCheckedChange = { IslandPrefs.setBatteryAlerts(it) },
        )
        if (!com.liquidglass.suite.lockscreen.DepthCaptureService.isEnabled(context)) {
            SectionHeader("Touch the island")
            SetRow(
                "Turn on the accessibility helper",
                subtitle = "Android puts the status bar above normal overlays, so taps on the island can get lost. " +
                    "With the helper on, the island sits above the status bar and always answers your touch.",
                action = "Turn on",
                onClick = { com.liquidglass.suite.lockscreen.DepthCaptureService.openSettings(context) },
            )
            Footnote(
                if (BuildConfig.PLAY_STORE) {
                    "Android shows a warning when you turn this on. The optional Accessibility helper only " +
                        "keeps the bar steady and opens Control Centre from the top edge. Nothing leaves your phone."
                } else {
                    "Android shows a warning when you turn this on. It is normal for a launcher: " +
                        "the helper keeps the island on top and reads only the phone's quick panel, " +
                        "and only after you tap a switch. Nothing leaves your phone."
                },
            )
        }
        if (!access.listener || !access.phone || !access.answer) {
            SectionHeader("Needs access")
            if (!access.listener) {
                SetRow("Notification access", action = "Allow", onClick = { actions.askListener() })
                RowGap()
            }
            if (!access.phone || !access.answer) {
                SetRow("Phone", action = "Allow", onClick = { actions.askPhone(access) })
            }
        }
        SectionHeader("Live Pills")
        ToggleRow(
            title = "Live pills",
            subtitle = when {
                !pills -> "Off \u2014 no extra pills."
                BuildConfig.PLAY_STORE -> "Short pills for system changes."
                else -> "Short pills for system changes, like iOS."
            },
            checked = pills,
            onCheckedChange = { IslandPrefs.setPills(it) },
        )
        RowGap()
        ToggleRow(
            "Volume & brightness",
            hudPill,
            { IslandPrefs.setHudPill(it) },
            subtitle = "Live level bar in the island when you adjust media volume or brightness.",
        )
        RowGap()
        ToggleRow("Ringer mode", ringer, { IslandPrefs.setRingerPill(it) }, subtitle = "Silent, vibrate and ringer back on.")
        RowGap()
        ToggleRow("Torch", torch, { IslandPrefs.setTorchPill(it) }, subtitle = "Stays while the flashlight is on.")
        RowGap()
        ToggleRow("VPN", vpn, { IslandPrefs.setVpnPill(it) }, subtitle = "When a tunnel comes up.")
        RowGap()
        ToggleRow("Headphones", headset, { IslandPrefs.setHeadsetPill(it) }, subtitle = "Buds or cable going in and out.")
        RowGap()
        val suggest by IslandPrefs.playSuggestion.collectAsState()
        ToggleRow(
            "Play suggestion",
            suggest,
            { IslandPrefs.setPlaySuggestion(it) },
            subtitle = if (BuildConfig.PLAY_STORE) {
                "Buds, headphones or a speaker connect: the bar offers your last song \u2014 tap Play."
            } else {
                "Buds, headphones or a speaker connect: the island offers your last song \u2014 tap Play, like iPhone."
            },
        )
        RowGap()
        ToggleRow(
            "AI glow",
            aiGlow,
            { IslandPrefs.setAiGlow(it) },
            subtitle = if (BuildConfig.PLAY_STORE) {
                "Assistant-style rainbow glow while Gemini, ChatGPT, Claude, Bixby or another assistant is open."
            } else {
                "Siri-style rainbow while Gemini, ChatGPT, Claude, Bixby or another assistant is open."
            },
        )
        if (aiGlow && !com.liquidglass.suite.lockscreen.DepthCaptureService.isEnabled(context)) {
            RowGap()
            SetRow(
                "Needs the accessibility helper",
                subtitle = "It tells the island which app is in front.",
                action = "Turn on",
                onClick = { com.liquidglass.suite.lockscreen.DepthCaptureService.openSettings(context) },
            )
        }
        Footnote("The pills slide out of the island for a moment. The torch pill stays until you switch the light off.")

        SectionHeader("Screenshots")
        val hideShots by IslandPrefs.hideInScreenshots.collectAsState()
        ToggleRow(
            "Hide island in screenshots",
            hideShots,
            { IslandPrefs.setHideInScreenshots(it) },
            subtitle = "Keeps the island out of every screenshot and screen recording. Some phones show a black " +
                "patch in its place \u2014 turn this off if yours does.",
        )
        if (!BuildConfig.PLAY_STORE) {
            Footnote(
                "Double-tap the island, or use Screenshot in Control Centre: the island steps aside, the screenshot is " +
                    "taken, and it comes back. These need the accessibility helper.",
            )
        }
    } else {
        IslandNotificationsTab(access, actions)
    }
}

@Composable
private fun IslandNotificationsTab(access: Access, actions: SettingsActions) {
    val notices by IslandPrefs.notices.collectAsState()
    val banners by com.liquidglass.suite.notify.NotifyPrefs.bannersEverywhere.collectAsState()
    val outline by IslandPrefs.noticeOutline.collectAsState()

    val fromLeft by IslandPrefs.slideFromLeft.collectAsState()
    ToggleRow(
        title = "Slide in from the left",
        subtitle = if (BuildConfig.PLAY_STORE) {
            "Banners, the Lock Screen and Notification Centre bring new notifications in from the left side of the screen."
        } else {
            "iOS 27: banners, the Lock Screen and Notification Centre bring new notifications in from the left side of the screen."
        },
        checked = fromLeft,
        onCheckedChange = { IslandPrefs.setSlideFromLeft(it) },
    )

    SectionHeader("Notification style")
    GroupCard {
        if (banners) {
            BannerStylePreview()
        } else {
            // Replays whenever the choice changes.
            androidx.compose.runtime.key("style", outline) {
                IslandDemo(demoNotice("style$outline"), PreviewGradient)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    SegmentedCard(listOf("In island", "Banner"), if (banners) 1 else 0) { choice ->
        val banner = choice == 1
        com.liquidglass.suite.notify.NotifyPrefs.setBannersEverywhere(banner)
        com.liquidglass.suite.notify.NotifyPrefs.setHomeBanners(banner)
        if (!banner && !notices) IslandPrefs.setNotices(true)
    }
    Footnote(
        if (banners) {
            if (BuildConfig.PLAY_STORE) {
                "New notifications slide down as glass banners over any app and the home screen. Pull one down to reply."
            } else {
                "New notifications slide down as iOS banners over any app and the home screen. Pull one down to reply."
            }
        } else {
            "New notifications come out of the Dynamic Island. Tap for the card, long-press to open the chat."
        }
    )

    SectionHeader("Notification time")
    val noticeTime by IslandPrefs.noticeTime.collectAsState()
    SegmentedCard(com.liquidglass.suite.dynamicbar.NoticeTime.labels, noticeTime) { IslandPrefs.setNoticeTime(it) }
    Footnote(
        if (noticeTime == com.liquidglass.suite.dynamicbar.NoticeTime.UNTIL_TAP) {
            "A new notification stays in the island (or as a banner) until you tap it. System pills like Silent or headphones stay 10 seconds."
        } else {
            "How long a new notification stays in the island or as a banner. System pills like Silent, headphones and low battery stay this long too."
        }
    )

    SectionHeader("Notification outline")
    GroupCard {
        androidx.compose.runtime.key("outline", outline) {
            IslandDemo(demoNotice("outline$outline"), DarkPreview)
        }
    }
    Spacer(Modifier.height(6.dp))
    SegmentedCard(com.liquidglass.suite.dynamicbar.NoticeOutline.labels, outline) { IslandPrefs.setNoticeOutline(it) }
    Footnote(
        if (outline == com.liquidglass.suite.dynamicbar.NoticeOutline.GLOW) {
            "Glow: a soft ring in the app\u2019s own colour \u2014 green for WhatsApp, pink for Instagram, blue for Messenger."
        } else {
            "Glass: a thin frosted rim, bright along the top like light on glass."
        }
    )

    SectionHeader("More")
    ToggleRow(
        title = "Notifications in the island",
        subtitle = "New notifications slide out of the island.",
        checked = notices,
        onCheckedChange = { IslandPrefs.setNotices(it) },
    )
    RowGap()
    if (access.listener) {
        SetRow("Notification access", value = "Allowed")
    } else {
        SetRow(
            "Notification access",
            subtitle = "Needed for notifications and the music player.",
            action = "Allow",
            onClick = { actions.askListener() },
        )
    }
    Footnote("Notifications stay on your phone. Nothing is sent anywhere.")
}

/** Launcher → Motion: how the Dynamic Island moves, with a live preview of it opening and closing. */
@Composable
private fun IslandMotionTab() {
    val style by IslandPrefs.motionStyle.collectAsState()
    val speed by IslandPrefs.motionSpeed.collectAsState()
    val blur by IslandPrefs.motionBlur.collectAsState()
    // Each play starts a song, opens the island into its card and folds it back.
    var plays by remember { mutableIntStateOf(1) }

    SectionHeader("Dynamic Island")
    GroupCard(padding = 10.dp) {
        Box(
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) { plays++ },
        ) {
            IslandMotionPreview(plays)
        }
    }
    Footnote("Tap the preview to replay.")

    SectionHeader("Island animation")
    SegmentedCard(com.liquidglass.suite.dynamicbar.MotionStyle.labels, style) {
        IslandPrefs.setMotionStyle(it)
        plays++
    }
    Footnote(
        when (style) {
            com.liquidglass.suite.dynamicbar.MotionStyle.SMOOTH -> "Smooth: glides into place with no bounce."
            com.liquidglass.suite.dynamicbar.MotionStyle.BOUNCY -> "Bouncy: stretches and wobbles more, like jelly."
            else -> if (BuildConfig.PLAY_STORE) {
                "Snappy: the soft, slightly springy motion of the Dynamic Bar."
            } else {
                "iOS: the soft, slightly springy feel of the iPhone Dynamic Island."
            }
        }
    )

    SectionHeader("Island speed")
    SegmentedCard(com.liquidglass.suite.dynamicbar.MotionSpeed.labels, speed) {
        IslandPrefs.setMotionSpeed(it)
        plays++
    }

    SectionHeader("Blur")
    ToggleRow(
        title = "Motion blur",
        subtitle = if (BuildConfig.PLAY_STORE) {
            "Things soften smoothly while they move and sharpen as they land across the bar, cards, banners, folders, Control Centre and opening apps."
        } else {
            "Things are soft while they move and sharpen as they land, like iOS: the island, notification cards, banners, folders, Control Centre and opening apps."
        },
        checked = blur,
        onCheckedChange = {
            IslandPrefs.setMotionBlur(it)
            plays++
        },
    )
    Footnote("Blur needs Android 12 or newer.")
}

private fun demoNotice(key: String) = IslandContent.Notice(
    app = "Messages",
    title = "Anna",
    body = "Sent you the photos",
    key = key,
)

private val PreviewGradient = Brush.linearGradient(listOf(Color(0xFF4A3A9C), Color(0xFF235282), Color(0xFF16224E)))
private val DarkPreview = Brush.linearGradient(listOf(Color(0xFF1C1C1E), Color(0xFF111113)))

/** A live island on a little wallpaper, for the settings previews (taps do nothing). */
@Composable
private fun IslandDemo(content: IslandContent, background: Brush) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .padding(top = 14.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        DynamicIsland(
            content = content,
            widthScale = liveWidthScale(),
            onAction = {},
            onSeek = {},
        )
    }
}

/** Banner style: the resting island with an iOS glass banner under it. */
@Composable
private fun BannerStylePreview() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(PreviewGradient)
            .padding(top = 16.dp, start = 12.dp, end = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(118.dp).height(34.dp).background(Color.Black, CircleShape))
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(42.dp)) {
                    Box(
                        Modifier.size(40.dp).background(Color(0xFFA77BF3), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text("A", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(15.dp)
                            .background(Color(0xFF30D158), RoundedCornerShape(4.dp)),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Anna", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sent you the photos", color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp)
                }
                Text("now", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun PositionPage() {
    val context = LocalContext.current
    val geometry by IslandPrefs.geometry.collectAsState()
    val autoAnchor by IslandPrefs.autoAnchor.collectAsState()
    val content by IslandController.content.collectAsState()

    SetRow(
        title = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
        subtitle = "Android ${Build.VERSION.RELEASE} \u00b7 " + if (autoAnchor) "camera found" else "placed by hand",
        icon = R.drawable.ic_set_fit,
        tint = SetUi.Gray,
    )

    SectionHeader("Preview")
    GroupCard {
        IslandPreviewBox(content)
        Spacer(Modifier.height(10.dp))
        Text(
            text = hint(content),
            color = SetUi.Dim,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    SectionHeader("Island position")
    SegmentedCard(listOf("On camera", "Centre"), if (autoAnchor) 0 else 1) { IslandPrefs.setAutoAnchor(it == 0) }
    Footnote(
        if (autoAnchor) {
            "Centred on the camera hole your phone reports. Fine-tune it with the sliders below."
        } else {
            "Centred at the top of the screen. Move it by hand with the sliders below."
        }
    )

    SectionHeader("Move by hand")
    val maxY = IslandGeometry.MAX_SHIFT_Y
    val maxX = IslandGeometry.MAX_SHIFT_X
    IosSlider(
        label = "Up / Down",
        value = ((geometry.offsetY + maxY) / (2f * maxY)).coerceIn(0f, 1f),
        onValueChange = { IslandPrefs.setGeometry(geometry.copy(offsetY = (-maxY + it * 2 * maxY).roundToInt())) },
        valueText = when {
            geometry.offsetY > 0 -> "\u2193 ${geometry.offsetY} dp"
            geometry.offsetY < 0 -> "\u2191 ${-geometry.offsetY} dp"
            else -> "0 dp"
        },
    )
    RowGap()
    IosSlider(
        label = "Left / Right",
        value = ((geometry.offsetX + maxX) / (2f * maxX)).coerceIn(0f, 1f),
        onValueChange = { IslandPrefs.setGeometry(geometry.copy(offsetX = (-maxX + it * 2 * maxX).roundToInt())) },
        valueText = when {
            geometry.offsetX > 0 -> "\u2192 ${geometry.offsetX} dp"
            geometry.offsetX < 0 -> "\u2190 ${-geometry.offsetX} dp"
            else -> "0 dp"
        },
    )
    Footnote("The island moves live while you drag, so you can line it up over the camera.")
    RowGap()
    SetRow("Reset position", onClick = { IslandPrefs.setGeometry(IslandGeometry()) })

    // Island size: from the real screen (like each iPhone size), or by hand.
    val autoSize by IslandPrefs.autoSize.collectAsState()
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    SectionHeader("Island size")
    SegmentedCard(listOf("Automatic", "By hand"), if (autoSize) 0 else 1) { IslandPrefs.setAutoSize(it == 0) }
    if (!autoSize) {
        RowGap()
        IosSlider(
            label = "Width",
            value = ((geometry.widthScale - 0.8f) / 0.5f).coerceIn(0f, 1f),
            onValueChange = { IslandPrefs.setGeometry(geometry.copy(widthScale = 0.8f + it * 0.5f)) },
            valueText = "${(geometry.widthScale * 100).roundToInt()}%",
        )
    }
    Footnote(
        if (autoSize) {
            val auto = com.liquidglass.suite.dynamicbar.IslandSizing.autoScale(screenWidthDp)
            "Sized from your real screen ($screenWidthDp dp wide): ${(auto * 100).roundToInt()}% here. " +
                if (BuildConfig.PLAY_STORE) "Smaller phones get a narrower pill." else "Smaller phones get a narrower island, like on iPhone."
        } else {
            "The resting island\u2019s width. The open island has its own size below."
        }
    )

    // Open island: the compact card for music, calls, timers, notifications, everything.
    val openSize by IslandPrefs.openSize.collectAsState()
    SectionHeader("Open island size")
    GroupCard(padding = 10.dp) { OpenIslandPreview() }
    RowGap()
    SegmentedCard(com.liquidglass.suite.dynamicbar.OpenSize.labels, openSize) { IslandPrefs.setOpenSize(it) }
    Footnote(
        when (openSize) {
            com.liquidglass.suite.dynamicbar.OpenSize.SMALLER ->
                if (BuildConfig.PLAY_STORE) "A bit narrower with more room at the sides."
                else "A bit narrower than iPhone, with more room at the sides."
            com.liquidglass.suite.dynamicbar.OpenSize.BIGGER -> "Almost touching the screen edges."
            else ->
                if (BuildConfig.PLAY_STORE) "Standard: a card just inside the screen edges, with the camera inside it at the top."
                else "Like iPhone: a card just inside the screen edges, with the camera inside it at the top."
        } + " Applies when the island opens: music, calls, timers, notifications and everything else."
    )

    // Liquid Glass: the open card see-through, or black.
    val look by IslandPrefs.islandLook.collectAsState()
    val tint by IslandPrefs.glassTint.collectAsState()
    SectionHeader("Open island look")
    SegmentedCard(com.liquidglass.suite.dynamicbar.IslandLook.labels, look) { IslandPrefs.setIslandLook(it) }
    if (look == com.liquidglass.suite.dynamicbar.IslandLook.GLASS) {
        RowGap()
        IosSlider(
            label = "Glass",
            value = tint / 100f,
            onValueChange = { IslandPrefs.setGlassTint((it * 100).roundToInt()) },
            valueText = when {
                tint < 34 -> "Clear"
                tint < 67 -> "Balanced"
                else -> "Tinted"
            },
        )
    }
    Footnote(
        if (look == com.liquidglass.suite.dynamicbar.IslandLook.GLASS) {
            if (BuildConfig.PLAY_STORE) {
                "Glass: the open bar is translucent frosted glass. Clear shows more of what is behind; " +
                    "Tinted is easier to read. The small pill stays black over the camera."
            } else {
                "Glass: the open island is see-through, like the iOS 27 concept. Clear shows more of what is behind; " +
                    "Tinted is easier to read. The small island stays black over the camera."
            }
        } else if (look == com.liquidglass.suite.dynamicbar.IslandLook.GLOW) {
            if (BuildConfig.PLAY_STORE) {
                "Glow: dark background with a soft light round the open bar in your App style colours " +
                    "(Neon, Aurora or HUD) that slowly turns."
            } else {
                "Glow: black like the iPhone, with a soft light round the open island in your App style colours " +
                    "(Neon, Aurora or HUD) that slowly turns."
            }
        } else {
            if (BuildConfig.PLAY_STORE) "Black: a solid dark pill around the camera cutout."
            else "Black: the solid black island of the iPhone 14 to 17."
        }
    )
    RowGap()
    SetRow(
        "Try it",
        subtitle = "Starts a 5-minute timer in the island.",
        action = "Start",
        onClick = { IslandActions.startTimer(context, 5) },
    )
}

/** The island on a wallpaper-like gradient, like the preview boxes in the reference. */
@Composable
private fun IslandPreviewBox(content: IslandContent) {
    val context = LocalContext.current
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF4A3A9C), Color(0xFF235282), Color(0xFF16224E))
                )
            )
            .padding(top = 16.dp, bottom = 26.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        DynamicIsland(
            content = content,
            widthScale = liveWidthScale(),
            onAction = { IslandActions.handle(context, it) },
            onSeek = { MediaActions.seekTo(it) },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// System pages
// ---------------------------------------------------------------------------------------------

@Composable
private fun LockScreenPage(access: Access, actions: SettingsActions, open: (Page) -> Unit) {
    val context = LocalContext.current
    val lockEnabled by LockPrefs.enabled.collectAsState()
    val lockDepth by LockPrefs.depth.collectAsState()
    val standby by StandByPrefs.enabled.collectAsState()
    val customClock by LockStyle.customClock.collectAsState()
    val clutter by Clutter.confirmed.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    ToggleRow(
        title = if (BuildConfig.PLAY_STORE) "Custom lock screen" else "iOS-style lock screen",
        subtitle = "Glass clock, widgets and grouped notifications over your lock screen.",
        checked = lockEnabled,
        onCheckedChange = { LockPrefs.setEnabled(it) },
    )
    Spacer(Modifier.height(14.dp))
    Segmented(listOf("General", "Notifications", "Cards", "Depth"), tab, { tab = it })
    Spacer(Modifier.height(14.dp))

    if (tab == 1) {
        LockNotificationsTab(openFilter = { open(Page.FilterSummary) })
    } else if (tab == 2) {
        LockCardsTab(openGlass = { open(Page.BlurGlass) })
    } else if (tab == 0) {
        NavRow(
            "Clock & Widgets",
            R.drawable.ic_set_tune,
            SetUi.Indigo,
            value = if (customClock) (if (BuildConfig.PLAY_STORE) "Custom" else "iOS") else "Android",
        ) { open(Page.ClockWidgets) }
        RowGap()
        val hiddenCount = ClutterItem.entries.count { Clutter.isHidden(context, it, clutter) }
        NavRow(
            "Hide System Clutter",
            R.drawable.ic_set_shield,
            SetUi.Gray,
            value = "$hiddenCount/${ClutterItem.entries.size}",
        ) { open(Page.SystemClutter) }
        Spacer(Modifier.height(14.dp))
        SetRow(
            "Preview lock screen",
            subtitle = "See it without locking the phone.",
            action = "Open",
            onClick = { LockTrigger.show(context, preview = true) },
        )
        Footnote("Swipe up on it and your normal PIN or fingerprint screen is right there.")

        SectionHeader("StandBy")
        ToggleRow(
            title = "StandBy",
            subtitle = "Charging and locked: big clock and widgets.",
            checked = standby,
            onCheckedChange = { StandByPrefs.setEnabled(it) },
        )
        RowGap()
        val standbyNight by StandByPrefs.nightMode.collectAsState()
        ToggleRow(
            title = "Night Mode",
            subtitle = "In a dark room StandBy turns dim red, so it doesn't light up the bedroom.",
            checked = standbyNight,
            onCheckedChange = { StandByPrefs.setNightMode(it) },
        )
        val standbyPhotos by StandByPrefs.photos.collectAsState()
        val pickStandByPhotos = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            StandByPrefs.addPhotos(context, uris)
        }
        RowGap()
        SetRow(
            "StandBy photos",
            value = if (standbyPhotos.isEmpty()) "Wallpaper" else "${standbyPhotos.size} chosen",
            subtitle = "Shown in StandBy\u2019s Photo Frame view with a corner clock.",
            action = "Choose",
            onClick = { pickStandByPhotos.launch(arrayOf("image/*")) },
        )
        if (standbyPhotos.isNotEmpty()) {
            RowGap()
            SetRow(
                "Clear StandBy photos",
                action = "Clear",
                onClick = { StandByPrefs.clearPhotos() },
            )
        }
        RowGap()
        SetRow("Preview StandBy", action = "Open", onClick = { StandByTrigger.show(context, preview = true) })
        Footnote(
            "Swipe sideways for Widgets, Clock, Photos and Now Playing. On the clock, swipe up or down for " +
                "Digital, Analog, Solar or Floating, and long press to change its colour. Swipe a widget " +
                "up or down for the next one. Pull the cable or tap the screen to leave StandBy."
        )
    } else {
        val diagnostics by WallpaperDepth.diagnostics.collectAsState()
        val depthVersion by WallpaperDepth.version.collectAsState()
        val helperRunning by DepthCaptureService.connected.collectAsState()
        LaunchedEffect(lockDepth, depthVersion) {
            if (lockDepth) WallpaperDepth.ensureModelInstalled(context)
            WallpaperDepth.refreshDiagnostics(context)
        }
        val pickDepthPhoto = rememberDepthPhotoPicker { WallpaperDepth.refreshDiagnostics(context) }

        ToggleRow(
            title = "Clock behind the person",
            subtitle = "The person in your wallpaper stands in front of the clock.",
            checked = lockDepth,
            onCheckedChange = { on ->
                LockPrefs.setDepth(on)
                if (on) WallpaperDepth.ensureModelInstalled(context)
            },
        )
        if (lockDepth) {
            RowGap()
            SetRow(
                "Choose lock photo with depth",
                subtitle = "Sets your lock wallpaper and cuts out the subject from the clean photo.",
                action = "Choose",
                onClick = pickDepthPhoto,
            )
            RowGap()
            when (diagnostics.state) {
                WallpaperDepth.DepthState.Ready -> SetRow(
                    "Depth status",
                    subtitle = "Subject cut-out is ready for your lock screen clock.",
                    value = "Ready \u2713",
                )
                WallpaperDepth.DepthState.ModelDownloading -> SetRow(
                    "Depth AI model",
                    subtitle = "Downloading the on-device segmentation model (~15 MB). Keep internet on briefly.",
                    value = "Downloading\u2026",
                )
                WallpaperDepth.DepthState.NoSubject -> SetRow(
                    "Depth status",
                    subtitle = "No person or clear foreground object overlapped the clock area, or Android\u2019s clock covered them. Pick a portrait photo above or tap Redo depth.",
                    value = "No subject",
                )
                WallpaperDepth.DepthState.Error -> SetRow(
                    "Depth status",
                    subtitle = diagnostics.detail,
                    action = "Retry",
                    onClick = {
                        WallpaperDepth.clearCapture(context)
                        WallpaperDepth.ensureModelInstalled(context)
                        WallpaperDepth.bump()
                    },
                )
                WallpaperDepth.DepthState.Idle -> SetRow(
                    "Depth status",
                    subtitle = "Waiting for a photo from above or the next lock screen.",
                    value = "Idle",
                )
            }
        }
        val needsHelper = !access.wallpaper && DepthCaptureService.canCapture
        if (needsHelper) {
            RowGap()
            if (access.depthHelper) {
                SetRow(
                    "Accessibility helper",
                    subtitle = if (helperRunning) null else "Switched on in Settings, but not running. Tap to toggle it off and on again.",
                    value = if (helperRunning) "Running \u2713" else null,
                    action = if (helperRunning) null else "Open",
                    onClick = if (helperRunning) null else ({ DepthCaptureService.openSettings(context) }),
                )
                RowGap()
                SetRow(
                    "Redo depth",
                    subtitle = "After you change the wallpaper or make the Android clock transparent.",
                    action = "Reset",
                    onClick = {
                        WallpaperDepth.clearCapture(context)
                        WallpaperDepth.ensureModelInstalled(context)
                        WallpaperDepth.bump()
                        actions.toast("Lock the phone to capture the new depth effect")
                    },
                )
                Footnote(
                    if (ClutterItem.Clock.name !in clutter) {
                        "Tip: Make the Android lock clock transparent in Hide System Clutter so it doesn\u2019t block the subject during capture, or use Choose lock photo with depth above."
                    } else {
                        "The helper looks at your lock wallpaper once, and again only when it changes."
                    },
                )
            } else {
                SetRow(
                    "Accessibility helper",
                    subtitle = "Needed only to auto-capture your existing system lock wallpaper on Android 13+.",
                    action = "Turn On",
                    onClick = { DepthCaptureService.openSettings(context) },
                )
                Footnote(
                    "In Accessibility open Installed apps \u2192 ${OurHelper.Depth.switchName} and switch it on."
                )
                SectionHeader("\u201cApp was denied access\u201d?")
                GroupCard(padding = 18.dp) {
                    listOf(
                        "Close the message.",
                        "Open your phone\u2019s Settings \u2192 Apps \u2192 Lidox Hub.",
                        "Tap \u22EE (top right) \u2192 Allow restricted settings and confirm.",
                        "Come back and turn the helper on again.",
                    ).forEachIndexed { index, step ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("${index + 1}.", color = SetUi.Dim, fontSize = 15.sp, modifier = Modifier.width(22.dp))
                            Text(step, color = SetUi.Text, fontSize = 15.sp, lineHeight = 20.sp)
                        }
                    }
                }
                RowGap()
                SetRow("Open phone Settings", chevron = true, onClick = { actions.openAndroidSettings() })
                Footnote(
                    "Go through Settings \u2192 Apps. If App info is opened from another app, some phones hide the \u22EE menu."
                )
            }
        } else if (!access.wallpaper && WallpaperDepth.canRequest()) {
            RowGap()
            SetRow("Wallpaper access", action = "Allow", onClick = { actions.askWallpaper() })
        } else if (!access.wallpaper) {
            Footnote(
                if (BuildConfig.PLAY_STORE) {
                    "Use Choose lock photo with depth above (or long-press the lock screen to open Lock Screen Gallery) for clean on-device depth on Android 13+."
                } else {
                    "Not available on this Android version."
                },
            )
        } else {
            Footnote("Your wallpaper can be read directly, so no helper is needed.")
        }
    }
}

@Composable
private fun ControlCenterPage(access: Access, actions: SettingsActions) {
    val context = LocalContext.current
    val handle by ControlCenterPrefs.handle.collectAsState()
    val replace by ControlCenterPrefs.replaceShade.collectAsState()
    val strips by ControlCenterPrefs.showStrips.collectAsState()
    val running by com.liquidglass.suite.lockscreen.DepthCaptureService.connected.collectAsState()
    val lastProblem by com.liquidglass.suite.CrashShield.last.collectAsState()
    // One place that puts either helper back, and one coroutine scope for its taps.
    val repairScope = androidx.compose.runtime.rememberCoroutineScope()
    val canRepair = HelperRepair.possible(context)
    val helper = when {
        running -> com.liquidglass.suite.lockscreen.HelperStatus.Running
        access.depthHelper -> com.liquidglass.suite.lockscreen.HelperStatus.Stopped
        else -> com.liquidglass.suite.lockscreen.HelperStatus.Off
    }
    ToggleRow(
        title = "Open from any app",
        subtitle = if (BuildConfig.PLAY_STORE) {
            "In every app: pull down on the right half of the top edge for our Control Centre, on the left half for our Notification Centre, instead of the phone\u2019s default panels."
        } else {
            "In every app: pull down on the right half of the top edge for our Control Centre, on the left half for our Notification Centre, instead of Samsung\u2019s panels. They follow your finger like iOS."
        },
        checked = handle,
        onCheckedChange = { ControlCenterPrefs.setHandle(it) },
    )
    RowGap()
    when (helper) {
        com.liquidglass.suite.lockscreen.HelperStatus.Running ->
            SetRow("Accessibility helper", value = "Running \u2713")
        com.liquidglass.suite.lockscreen.HelperStatus.Stopped -> SetRow(
            if (BuildConfig.PLAY_STORE) "Accessibility helper has stopped" else "Depth helper has stopped",
            subtitle = if (canRepair) {
                "Android shows it ON, but it is not running (Android stops it after an error). " +
                    "Tap Fix and the app switches it off and on again for you."
            } else {
                "Android shows it ON, but it is not running (Android stops it after an error). " +
                    "Open it, turn \u201c${context.getString(R.string.depth_service_label)}\u201d OFF, then ON again."
            },
            action = if (canRepair) "Fix" else "Open",
            titleColor = Color(0xFFFF453A),
            onClick = {
                if (!canRepair) {
                    com.liquidglass.suite.lockscreen.DepthCaptureService.openSettings(context)
                } else {
                    repairScope.launch {
                        val ok = HelperRepair.repair(context, OurHelper.Depth)
                        actions.toast(
                            if (ok) "Helper is running again"
                            else "Could not put it back \u2014 open Accessibility and toggle it",
                        )
                    }
                }
            },
        )
        com.liquidglass.suite.lockscreen.HelperStatus.Off -> SetRow(
            "Needs the accessibility helper",
            subtitle = "Only the helper can sit above the status bar to catch the swipe.",
            action = "Turn on",
            onClick = { com.liquidglass.suite.lockscreen.DepthCaptureService.openSettings(context) },
        )
    }
    if (!BuildConfig.PLAY_STORE) {
        // The second helper: makes the Control Centre switches really switch.
        RowGap()
        val switches by SwitchService.connected.collectAsState()
        val switchesEnabled = SwitchService.isEnabled(context)
        when {
            switches -> SetRow("Control Centre switches", value = "Running \u2713")
            switchesEnabled -> SetRow(
                "Switches helper has stopped",
                subtitle = if (canRepair) {
                    "Android shows it ON, but it is not running (Android stops it after an error). " +
                        "Tap Fix and the app switches it off and on again for you."
                } else {
                    "Android shows it ON, but it is not running (Android stops it after an error). " +
                        "Open it, turn \u201cLidox Control Centre switches\u201d OFF, then ON again."
                },
                action = "Fix",
                titleColor = Color(0xFFFF453A),
                onClick = {
                    if (!canRepair) {
                        SwitchSetup.open(context)
                    } else {
                        repairScope.launch {
                            val ok = HelperRepair.repair(context, OurHelper.Switches)
                            actions.toast(
                                if (ok) "Switches helper is running again"
                                else "Could not put it back \u2014 turn it off and on in Accessibility",
                            )
                        }
                    }
                },
            )
            else -> SetRow(
                "Control Centre switches",
                subtitle = "Turn on \u201cLidox Control Centre switches\u201d so Wi-Fi, Bluetooth, Mobile data and the rest switch right in our Control Centre.",
                action = "Turn on",
                titleColor = Color(0xFFFF9F0A),
                onClick = { SwitchSetup.open(context) },
            )
        }
        if (!switches) {
            RowGap()
            SetRow(
                "It turns off by itself?",
                subtitle = "1. Tap Open \u2192 App info \u2192 \u22ee (top right) \u2192 Allow restricted settings.\n" +
                    "2. Back to Turn on above, switch it ON and tap Allow.\n" +
                    "3. Samsung: App info \u2192 Battery \u2192 Unrestricted.\n" +
                    "Still off? Copy the Helper report below and send it.",
                action = "Open",
                onClick = { SwitchSetup.openAppInfo(context) },
            )
        }
        // Either helper stuck: this one row puts whichever is not running back,
        // so nobody has to go through Accessibility settings twice.
        val anyHelperStopped = (access.depthHelper && !running) || (switchesEnabled && !switches)
        if (anyHelperStopped) {
            RowGap()
            SetRow(
                "Put the helpers back",
                subtitle = if (canRepair) {
                    "A helper is switched on in Android but not running. One tap switches it off and on again \u2014 no trip to Accessibility."
                } else {
                    "Turn the helpers OFF and ON in Accessibility, or allow the one-time secure settings permission (see the Lock screen page) and this row does it for you."
                },
                action = if (canRepair) "Fix" else "Open",
                titleColor = Color(0xFFFF9F0A),
                onClick = {
                    if (!canRepair) {
                        com.liquidglass.suite.lockscreen.DepthCaptureService.openSettings(context)
                    } else {
                        repairScope.launch {
                            val results = HelperRepair.repairStopped(context)
                            val fixed = results.count { it.second }
                            actions.toast(
                                when {
                                    results.isEmpty() -> "Nothing was stuck"
                                    fixed == results.size -> "Helpers are running again"
                                    else -> "Fixed $fixed of ${results.size} \u2014 see the Helper report"
                                },
                            )
                        }
                    }
                },
            )
        }
    }
    RowGap()
    val clipboardReport = androidx.compose.ui.platform.LocalClipboardManager.current
    LaunchedEffect(Unit) { HelperLog.load(context) }
    val diary by HelperLog.lines.collectAsState()
    SetRow(
        "Helper report",
        subtitle = diary.takeLast(3).joinToString("\n").ifEmpty { "Nothing written yet." },
        action = "Copy",
        onClick = {
            clipboardReport.setText(androidx.compose.ui.text.AnnotatedString(HelperLog.report(context)))
            actions.toast("Copied \u2014 send it to the developer")
        },
    )
    if (handle) {
        RowGap()
        ToggleRow(
            title = "Always replace Samsung\u2019s panel",
            subtitle = "If Samsung\u2019s panel still opens somehow, close it at once and show ours. Buttons that open Samsung\u2019s panel on purpose still work.",
            checked = replace,
            onCheckedChange = { ControlCenterPrefs.setReplaceShade(it) },
        )
        RowGap()
        ToggleRow(
            title = "Show touch strips (test)",
            subtitle = "Paints the strips at the top: red = Control Centre, blue = Notification Centre, grey = switched off (lock screen). No colour at all = the helper isn\u2019t running.",
            checked = strips,
            onCheckedChange = { ControlCenterPrefs.setShowStrips(it) },
        )
    }
    if (lastProblem.isNotEmpty()) {
        RowGap()
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        SetRow(
            "Last problem",
            subtitle = lastProblem,
            action = "Copy",
            onClick = {
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(lastProblem))
                actions.toast("Copied \u2014 send it to the developer")
            },
        )
        RowGap()
        SetRow("Clear last problem", onClick = { com.liquidglass.suite.CrashShield.clear() })
    }
    RowGap()
    SetRow(
        "Try it now",
        action = "Open",
        onClick = { PanelOverlay.show(context, PanelKind.Control) },
    )
    RowGap()
    SetRow(
        "Open home screen",
        subtitle = "On the Lidox home screen, pull down on the right for Control Center.",
        action = "Open",
        onClick = { runCatching { context.startActivity(Intent(context, HomeActivity::class.java)) } },
    )
    Footnote(
        "Tap + at the top of Control Center to add or remove controls \u2014 Low Power, Hotspot, Dark Mode, Do Not Disturb, Voice Memos, Code Scanner and more. Tap a control with \u2013 to remove it."
    )

    SectionHeader("Brightness & rotation")
    if (access.writeSettings) {
        SetRow("Modify system settings", value = "Allowed")
    } else {
        SetRow(
            "Modify system settings",
            subtitle = "Lets the brightness slider and rotation lock change the phone.",
            action = "Allow",
            onClick = { actions.askWriteSettings() },
        )
    }
    Footnote(
        if (BuildConfig.PLAY_STORE) {
            "Tap Wi-Fi, Mobile data, Aeroplane mode or Hotspot to open Android\u2019s quick settings panel directly; Bluetooth, Brightness, Torch, Volume and Rotation lock adjust right inside Control Centre."
        } else {
            "Wi-Fi, Bluetooth, mobile data, aeroplane mode and the rest are switched by the Control Centre switches helper, which presses the same switch in the phone\u2019s quick panel \u2014 apps aren\u2019t allowed to switch them directly."
        },
    )
}

@Composable
private fun LauncherPage(tab: Int = 0, onTab: (Int) -> Unit = {}) {
    Segmented(listOf("Home", "Motion"), tab, onTab)
    Spacer(Modifier.height(14.dp))
    if (tab == 1) IslandMotionTab() else LauncherHomeTab()
}

@Composable
private fun LauncherHomeTab() {
    val context = LocalContext.current
    val iconStyle by HomePrefs.iconStyle.collectAsState()

    SetRow(
        "Home screen",
        subtitle = "4\u00d76 grid, dock, folders, App Library and search.",
        action = "Open",
        onClick = { runCatching { context.startActivity(Intent(context, HomeActivity::class.java)) } },
    )
    RowGap()
    SetRow(
        "Default home app",
        action = "Change",
        onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } },
    )
    Footnote("Make Lidox your home app so the Home button opens it.")

    SectionHeader("Status bar")
    val hideStatusBar by HomePrefs.hideStatusBar.collectAsState()
    ToggleRow(
        "Hide status bar",
        hideStatusBar,
        onCheckedChange = { HomePrefs.setHideStatusBar(it) },
        subtitle = "Home screen only: the phone's clock, battery and icons go away, so only the island shows at the top. Swipe down from the top to see them for a moment.",
    )
    Footnote("Other apps keep their status bar. If your phone still shows it on the Home screen, turn this back off.")

    SectionHeader("Icon style")
    val styles = listOf(IconStyle.Original, IconStyle.Glass, IconStyle.Clear, IconStyle.Tinted, IconStyle.Light, IconStyle.Dark)
    val styleNames = listOf("Default", "Glass", "Clear", "Tinted", "Light", "Dark")
    SegmentedCard(styleNames.take(3), styles.take(3).indexOf(iconStyle)) {
        HomePrefs.setIconStyle(styles[it])
    }
    RowGap()
    SegmentedCard(styleNames.drop(3), styles.drop(3).indexOf(iconStyle)) {
        HomePrefs.setIconStyle(styles[it + 3])
    }
    Footnote(
        "Now: " + styleNames[styles.indexOf(iconStyle).coerceAtLeast(0)] + ". " +
            "Clear: see-through glass with white glyphs. Tinted: smoky grey. Light: milky white glass with dark glyphs. " +
            "Dark: the app's colours on dark tiles. With Clear, Tinted, Light or Dark, folders turn into matching frosted-glass panes."
    )

    FocusHomeSection()

    SectionHeader("Layout")
    SetRow(
        "Reset Home Screen",
        titleColor = SetUi.Danger,
        onClick = { LayoutStore.requestFresh(context) },
    )
    Footnote(
        if (BuildConfig.PLAY_STORE) {
            "Goes back to the default layout: Phone, Browser, Messages and Music in the dock, widgets and starter apps on page one, everything else after."
        } else {
            "Goes back to the iPhone layout: Phone, Browser, Messages and Music in the dock, widgets and the usual apps on page one, everything else after."
        },
    )

    SectionHeader("Widgets")
    Footnote(
        "Swipe right from the first page for Today View. Long-press an empty spot on the home screen (or choose Edit Home Screen on an app) to jiggle. " +
            "Tap + to add Weather, Music, Batteries, Clock, Calendar or Up Next in small, medium or large, " +
            "drag to move, tap a widget to resize it and \u2013 to remove it."
    )
}

/** iOS 27: a second Home Screen linked to Focus (Do Not Disturb, a schedule, or always). */
@Composable
private fun FocusHomeSection() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { com.liquidglass.suite.launcher.FocusHome.init(context) }
    val trigger by com.liquidglass.suite.launcher.FocusHome.trigger.collectAsState()
    val start by com.liquidglass.suite.launcher.FocusHome.startHour.collectAsState()
    val end by com.liquidglass.suite.launcher.FocusHome.endHour.collectAsState()
    val focusNow by LayoutStore.focusLayout.collectAsState()
    val triggers = com.liquidglass.suite.launcher.FocusRules.Trigger.entries

    SectionHeader("Focus Home Screen")
    SegmentedCard(triggers.map { if (it.label == "Do Not Disturb") "DND" else it.label }, triggers.indexOf(trigger)) {
        com.liquidglass.suite.launcher.FocusHome.setTrigger(context, triggers[it])
    }
    if (trigger == com.liquidglass.suite.launcher.FocusRules.Trigger.Schedule) {
        RowGap()
        IosSlider(
            "From",
            start / 23f,
            { com.liquidglass.suite.launcher.FocusHome.setHours(context, (it * 23).roundToInt(), end) },
            hourText(start),
        )
        RowGap()
        IosSlider(
            "To",
            end / 23f,
            { com.liquidglass.suite.launcher.FocusHome.setHours(context, start, (it * 23).roundToInt()) },
            hourText(end),
        )
    }
    RowGap()
    SetRow("Showing now", value = if (focusNow) "Focus Home Screen" else "Normal Home Screen")
    Footnote(
        "A second Home Screen with its own apps, widgets, folders, dock, icon style and Liquid Glass level. " +
            "To set it up: choose Always, arrange the Home Screen the way you want it (for example only work apps and big widgets), " +
            "then choose DND (Do Not Disturb, or a Samsung Mode like Work or Sleep that turns it on) or Schedule. " +
            "Your normal Home Screen comes back by itself. Off always shows the normal one."
    )
}

private fun hourText(hour: Int): String = hour.toString().padStart(2, '0') + ":00"

// ---------------------------------------------------------------------------------------------
// General pages
// ---------------------------------------------------------------------------------------------

@Composable
private fun PermissionRow(title: String, why: String, granted: Boolean, onAllow: () -> Unit) {
    if (granted) {
        SetRow(title, subtitle = why, value = "Allowed")
    } else {
        SetRow(title, subtitle = why, action = "Allow", onClick = onAllow)
    }
    RowGap()
}

@Composable
private fun PermissionsPage(access: Access, actions: SettingsActions) {
    val context = LocalContext.current
    SectionHeader("Island")
    PermissionRow("Display over other apps", "Draws the island over everything.", access.overlay) { actions.askOverlay() }
    PermissionRow("Notification access", "Notifications and the music player.", access.listener) { actions.askListener() }
    PermissionRow("Phone", "Shows calls and answers them.", access.phone && access.answer) { actions.askPhone(access) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PermissionRow("Notifications", "Keeps the island running in the background.", access.post) { actions.askPost() }
    }

    SectionHeader("Extras")
    PermissionRow(
        "Modify system settings",
        "Brightness and rotation lock in Control Center.",
        access.writeSettings,
    ) { actions.askWriteSettings() }
    if (BuildConfig.PLAY_STORE) {
        PermissionRow(
            "Accessibility helper",
            "Optional: keeps the bar interactive above the status bar and adds top-edge shortcuts.",
            access.depthHelper,
        ) { DepthCaptureService.openSettings(context) }
    }
    if (!access.wallpaper && DepthCaptureService.canCapture) {
        PermissionRow(
            "Accessibility helper",
            "Lets the clock go behind the person in your wallpaper.",
            access.depthHelper,
        ) { DepthCaptureService.openSettings(context) }
    } else if (!access.wallpaper && WallpaperDepth.canRequest()) {
        PermissionRow("Wallpaper access", "For the depth effect on the lock screen.", false) { actions.askWallpaper() }
    }
    Footnote("Everything stays on your phone.")
}

@Composable
private fun TipsPage() {
    val tips = listOf(
        "Tap the island" to "Opens the card for whatever is live: player, call, timer or charging. Tap again to close.",
        "Long-press the island" to "Opens the app behind it: Music, the call, the chat or the trip.",
        "Pull the island down" to "Control Centre or Search, and it stretches under your finger. Push up to close the card.",
        "Two things at once" to "Music plus a timer or a call: the second one splits off into a small bubble beside the island.",
        "Control Center" to "In any app, swipe down from the right half of the top edge (left half: Notification Centre).",
        "Notification Center" to "Swipe down from the left or middle of the top edge.",
        "Depth effect" to "Pick a wallpaper with one clear person or pet. After changing it, use Lock Screen \u2192 Depth \u2192 Redo depth.",
        "StandBy" to "Charge the phone while it is locked to get the big clock.",
    )
    tips.forEachIndexed { index, (title, text) ->
        if (index > 0) RowGap()
        SetRow(title, subtitle = text)
    }
    Footnote("Android 8+ \u00b7 no root \u00b7 everything stays on device")
}

private fun listenerEnabled(context: android.content.Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun hint(content: IslandContent): String = when (content) {
    IslandContent.Idle -> "Nothing live right now \u2014 this is the resting pill on your camera."
    is IslandContent.Music -> "Playing from your media session. Tap for the player, long-press to open the music app."
    is IslandContent.Call -> "A call is ringing or active. Tap for Answer / Decline, long-press for the call screen."
    is IslandContent.Charging -> "Charger plugged in."
    is IslandContent.Timer -> "Timer running. Tap for the countdown."
    is IslandContent.Stopwatch -> "Stopwatch running. Tap for laps and controls."
    is IslandContent.Notice -> "A notification just arrived."
    is IslandContent.Status -> "A quick status pill. Tap it for the card."
    is IslandContent.Live -> "${content.app}: ${content.kind.label.lowercase()} live activity. Tap for the card, long-press to open the app."
}
