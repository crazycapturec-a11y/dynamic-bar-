package com.liquidglass.suite.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liquidglass.suite.dynamicbar.DynamicIsland
import com.liquidglass.suite.dynamicbar.IslandActions
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.IslandGeometry
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.IslandService
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.dynamicbar.sources.PhoneWatcher
import com.liquidglass.suite.BuildConfig
import com.liquidglass.suite.HomeActivity
import com.liquidglass.suite.launcher.HomePrefs
import com.liquidglass.suite.launcher.IconStyle
import com.liquidglass.suite.lockscreen.LockPrefs
import com.liquidglass.suite.lockscreen.LockTrigger
import com.liquidglass.suite.lockscreen.DepthCaptureService
import com.liquidglass.suite.lockscreen.WallpaperDepth
import com.liquidglass.suite.standby.StandByPrefs
import com.liquidglass.suite.standby.StandByTrigger

@Composable
fun LiquidGlassApp() {
    val context = LocalContext.current
    val content by IslandController.content.collectAsState()
    val running by IslandService.running.collectAsState()
    val geometry by IslandPrefs.geometry.collectAsState()
    val showMusic by IslandPrefs.music.collectAsState()
    val showCalls by IslandPrefs.calls.collectAsState()
    val showNotices by IslandPrefs.notices.collectAsState()
    val showCharging by IslandPrefs.charging.collectAsState()
    val showBattery by IslandPrefs.batteryAlerts.collectAsState()
    val showPills by IslandPrefs.pills.collectAsState()
    val showRinger by IslandPrefs.ringerPill.collectAsState()
    val showTorch by IslandPrefs.torchPill.collectAsState()
    val showVpn by IslandPrefs.vpnPill.collectAsState()
    val showHeadset by IslandPrefs.headsetPill.collectAsState()
    val iconStyle by HomePrefs.iconStyle.collectAsState()
    val autoAnchor by IslandPrefs.autoAnchor.collectAsState()
    val lockEnabled by LockPrefs.enabled.collectAsState()
    val lockDepth by LockPrefs.depth.collectAsState()
    val standby by StandByPrefs.enabled.collectAsState()

    androidx.compose.runtime.LaunchedEffect(Unit) {
        HomePrefs.init(context)
        LockPrefs.init(context)
        StandByPrefs.init(context)
    }

    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var canNotify by remember { mutableStateOf(listenerEnabled(context)) }
    var canPhone by remember { mutableStateOf(PhoneWatcher.hasPermission(context)) }
    var canAnswer by remember { mutableStateOf(PhoneWatcher.canAnswer(context)) }

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { canOverlay = Settings.canDrawOverlays(context) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        canPhone = PhoneWatcher.hasPermission(context)
        canAnswer = PhoneWatcher.canAnswer(context)
        // A grant made while the island is running takes effect without a restart.
        if (running) PhoneWatcher.refresh(context)
    }

    // Android 13+: without this the "Island is on" notification is hidden.
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    var canReadWallpaper by remember { mutableStateOf(WallpaperDepth.canRead(context)) }
    var depthHelper by remember { mutableStateOf(DepthCaptureService.isEnabled(context)) }
    val wallpaperLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { canReadWallpaper = WallpaperDepth.canRead(context) }

    fun startIsland() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        IslandService.start(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canOverlay = Settings.canDrawOverlays(context)
                canNotify = listenerEnabled(context)
                canPhone = PhoneWatcher.hasPermission(context)
                canAnswer = PhoneWatcher.canAnswer(context)
                canReadWallpaper = WallpaperDepth.canRead(context)
                depthHelper = DepthCaptureService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun askOverlay() {
        runCatching {
            overlayLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
            )
        }
    }

    fun askListener() {
        runCatching {
            overlayLauncher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    fun askPhone() {
        val wanted = mutableListOf<String>()
        if (!canPhone) wanted += android.Manifest.permission.READ_PHONE_STATE
        if (!canAnswer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            wanted += android.Manifest.permission.ANSWER_PHONE_CALLS
        }
        if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
    }

    Box(Modifier.fillMaxSize().background(Glass.Background)) {
        LiquidBackground(Modifier.fillMaxSize())

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Glass.Mint))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "ISLAND",
                    color = Glass.Text.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.weight(1f))
                Text("v${BuildConfig.VERSION_NAME}", color = Glass.TextDim, fontSize = 11.sp)
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "Live\nIsland",
                color = Glass.Text,
                fontSize = 38.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.2).sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "A real island over your status bar \u2014 music, calls, charging and notifications from the system, not demos.",
                color = Glass.TextDim,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )

            Spacer(Modifier.height(20.dp))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("PREVIEW")
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = if (running) "live" else "inside this screen",
                        color = Glass.TextDim,
                        fontSize = 10.sp,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    DynamicIsland(
                        content = content,
                        widthScale = geometry.widthScale,
                        onAction = { IslandActions.handle(context, it) },
                        onSeek = { MediaActions.seekTo(it) },
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = hint(content),
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Show over other apps",
                            color = Glass.Text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = when {
                                !canOverlay -> "Needs the \"display over other apps\" permission."
                                running -> "Running. Tap the pill anywhere to open it."
                                else -> "Permission granted \u2014 switch it on."
                            },
                            color = Glass.TextDim,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    GlassSwitch(
                        checked = running && canOverlay,
                        onCheckedChange = { on ->
                            if (on) {
                                if (canOverlay) startIsland() else askOverlay()
                            } else {
                                IslandService.stop(context)
                            }
                        },
                    )
                }
                Spacer(Modifier.height(14.dp))
                if (!canOverlay) {
                    GlassButton("Allow overlay", onClick = { askOverlay() }, modifier = Modifier.fillMaxWidth())
                } else if (running) {
                    GlassButton(
                        "Stop island",
                        onClick = { IslandService.stop(context) },
                        modifier = Modifier.fillMaxWidth(),
                        primary = false,
                    )
                } else {
                    GlassButton(
                        "Start island",
                        onClick = { startIsland() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionLabel("SOURCES")
                Spacer(Modifier.height(10.dp))
                SourceRow(
                    title = "Music",
                    subtitle = if (canNotify) "Any player through the media session" else "Needs notification access",
                    enabled = showMusic,
                    onEnabledChange = { IslandPrefs.setMusic(it) },
                )
                SourceRow(
                    title = "Calls",
                    subtitle = if (canPhone) "Ringing and active calls" else "Needs phone permission",
                    enabled = showCalls,
                    onEnabledChange = { IslandPrefs.setCalls(it) },
                )
                SourceRow(
                    title = "Notifications",
                    subtitle = if (canNotify) "Preview every notification" else "Needs notification access",
                    enabled = showNotices,
                    onEnabledChange = { IslandPrefs.setNotices(it) },
                )
                SourceRow(
                    title = "Charging",
                    subtitle = "Card when you plug in",
                    enabled = showCharging,
                    onEnabledChange = { IslandPrefs.setCharging(it) },
                )
                SourceRow(
                    title = "Battery alerts",
                    subtitle = "Warning pill under 15%",
                    enabled = showBattery,
                    onEnabledChange = { IslandPrefs.setBatteryAlerts(it) },
                )

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!canNotify) {
                        GlassButton(
                            "Notification access",
                            onClick = { askListener() },
                            modifier = Modifier.weight(1f),
                            primary = false,
                        )
                    }
                    if (!canPhone || !canAnswer) {
                        GlassButton(
                            "Phone access",
                            onClick = { askPhone() },
                            modifier = Modifier.weight(1f),
                            primary = false,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionLabel("LIVE PILLS")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Short pills that slide out for things iOS shows too: the ringer flipping to silent, the torch coming on, a VPN connecting and headphones going in. The torch pill stays until you switch the light off.",
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                SourceRow(
                    title = "All live pills",
                    subtitle = if (showPills) "Watching the system" else "Off \u2014 no extra pills",
                    enabled = showPills,
                    onEnabledChange = { IslandPrefs.setPills(it) },
                )
                SourceRow(
                    title = "Ringer mode",
                    subtitle = "Silent, vibrate and ringer back on",
                    enabled = showRinger,
                    onEnabledChange = { IslandPrefs.setRingerPill(it) },
                )
                SourceRow(
                    title = "Torch",
                    subtitle = "Stays while the flashlight is on",
                    enabled = showTorch,
                    onEnabledChange = { IslandPrefs.setTorchPill(it) },
                )
                SourceRow(
                    title = "VPN",
                    subtitle = "When a tunnel comes up",
                    enabled = showVpn,
                    onEnabledChange = { IslandPrefs.setVpnPill(it) },
                )
                SourceRow(
                    title = "Headphones",
                    subtitle = "Buds or cable going in and out",
                    enabled = showHeadset,
                    onEnabledChange = { IslandPrefs.setHeadsetPill(it) },
                )
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionLabel("FIT")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "The pill snaps to your camera hole by itself. Use these sliders if you want to nudge it.",
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                )
                Spacer(Modifier.height(10.dp))
                SourceRow(
                    title = "Snap to camera cutout",
                    subtitle = if (autoAnchor) "Cutout detected on this phone" else "Using the sliders below",
                    enabled = autoAnchor,
                    onEnabledChange = { IslandPrefs.setAutoAnchor(it) },
                )
                Spacer(Modifier.height(6.dp))
                LiquidSlider(
                    value = ((geometry.widthScale - 0.8f) / 0.5f).coerceIn(0f, 1f),
                    onValueChange = {
                        IslandPrefs.setGeometry(geometry.copy(widthScale = 0.8f + it * 0.5f))
                    },
                    label = "Width",
                    accent = Glass.Cyan,
                )
                Spacer(Modifier.height(10.dp))
                LiquidSlider(
                    value = ((geometry.offsetY + 24f) / 56f).coerceIn(0f, 1f),
                    onValueChange = {
                        IslandPrefs.setGeometry(geometry.copy(offsetY = (-24 + (it * 56).toInt())))
                    },
                    label = "Vertical offset",
                    accent = Glass.Violet,
                )
                Spacer(Modifier.height(14.dp))
                GlassDivider()
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(
                        "Timer 5 min",
                        onClick = { IslandActions.startTimer(context, 5) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                    )
                    GlassButton(
                        "Reset fit",
                        onClick = { IslandPrefs.setGeometry(IslandGeometry()) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionLabel("HOME SCREEN")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "iOS-style launcher with a 4\u00d76 grid, dock, folders, app library and search.",
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(
                        "Open home",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(context, HomeActivity::class.java))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        primary = false,
                    )
                    GlassButton(
                        "Set as default",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        primary = false,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("Icon style", color = Glass.TextDim, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconStyle.entries.forEach { candidate ->
                        GlassChip(
                            text = candidate.name,
                            selected = iconStyle == candidate,
                            onClick = { HomePrefs.setIconStyle(candidate) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionLabel("LOCK SCREEN")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "An iOS-style clock, widgets and notifications painted over your lock screen. The clock slips behind the person in your wallpaper. Swipe up and your normal PIN / fingerprint screen is right there.",
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                SourceRow(
                    title = "Show over lock screen",
                    subtitle = if (lockEnabled) {
                        "Runs with the island service and needs overlay access"
                    } else {
                        "Off \u2014 your normal lock screen is unchanged"
                    },
                    enabled = lockEnabled,
                    onEnabledChange = { LockPrefs.setEnabled(it) },
                )
                SourceRow(
                    title = "Clock behind wallpaper subject",
                    subtitle = when {
                        canReadWallpaper -> "Finds the person in your wallpaper and lifts them in front of the clock"
                        DepthCaptureService.canCapture && depthHelper ->
                            "On: the accessibility helper looks at your lock wallpaper once, and again only when it changes"
                        DepthCaptureService.canCapture ->
                            "Needs the accessibility helper to see your lock wallpaper (Android blocks reading it directly)"
                        WallpaperDepth.canRequest() -> "Needs photo access to read your wallpaper"
                        else -> "Not available on this Android version"
                    },
                    enabled = lockDepth,
                    onEnabledChange = { LockPrefs.setDepth(it) },
                )
                if (lockDepth && !canReadWallpaper && DepthCaptureService.canCapture && !depthHelper) {
                    Spacer(Modifier.height(8.dp))
                    GlassButton(
                        "Turn on accessibility helper",
                        onClick = { DepthCaptureService.openSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "In Accessibility, open Installed apps \u2192 Liquid Glass lock screen depth and switch it on.\n\nIf it says \u201cApp was denied access\u201d or \u201cRestricted setting\u201d (normal for apps installed from an APK): close it, open the phone\u2019s Settings \u2192 Apps \u2192 Liquid Glass, tap \u22EE / More (top right) \u2192 Allow restricted settings, confirm with your PIN or fingerprint, then switch the helper on again. Open App info from Settings \u2192 Apps: on some phones the \u22EE menu is missing when it is opened from another app.",
                        color = Glass.TextDim,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    GlassButton(
                        "Open app info",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        primary = false,
                    )
                }
                if (lockDepth && !canReadWallpaper && DepthCaptureService.canCapture && depthHelper) {
                    Spacer(Modifier.height(8.dp))
                    GlassButton(
                        "Redo depth (after changing wallpaper)",
                        onClick = {
                            WallpaperDepth.clearCapture(context)
                            Toast.makeText(context, "Lock the phone to see the new depth effect", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        primary = false,
                    )
                }
                if (lockDepth && !canReadWallpaper && WallpaperDepth.canRequest()) {
                    Spacer(Modifier.height(8.dp))
                    GlassButton(
                        "Allow wallpaper access",
                        onClick = { wallpaperLauncher.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE) },
                        modifier = Modifier.fillMaxWidth(),
                        primary = false,
                    )
                }
                Spacer(Modifier.height(12.dp))
                GlassButton(
                    "Preview lock screen",
                    onClick = { LockTrigger.show(context, preview = true) },
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                )
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionLabel("PANELS")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Swipe down from the right side of the home screen for the iOS-style Control Centre: Wi-Fi, Bluetooth, mobile data, aeroplane mode, your player, brightness and volume sliders, rotation lock, torch, timer, Focus, silent mode, calculator and camera. Swipe down anywhere else for Notification Centre.",
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }

            Spacer(Modifier.height(12.dp))
            GlassCard {
                SectionLabel("STANDBY")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Plug the phone in while it is locked and the screen becomes a big clock with battery, alarm and now-playing widgets. Pull the cable or tap the screen to leave. It needs overlay access to open over the lock screen, and works while the island is running.",
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                SourceRow(
                    title = "Show while charging",
                    subtitle = if (standby) {
                        "Opens over the lock screen when the cable goes in"
                    } else {
                        "Off \u2014 charging leaves the screen alone"
                    },
                    enabled = standby,
                    onEnabledChange = { StandByPrefs.setEnabled(it) },
                )
                Spacer(Modifier.height(12.dp))
                GlassButton(
                    "Preview StandBy",
                    onClick = { StandByTrigger.show(context, preview = true) },
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = "Android 8+ \u00b7 no root \u00b7 everything stays on device",
                color = Glass.TextDim,
                fontSize = 10.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SourceRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onEnabledChange(!enabled) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Glass.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Glass.TextDim, fontSize = 10.5.sp)
        }
        Spacer(Modifier.width(12.dp))
        GlassSwitch(checked = enabled, onCheckedChange = onEnabledChange)
    }
}

private fun listenerEnabled(context: android.content.Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun hint(content: com.liquidglass.suite.dynamicbar.IslandContent): String = when (content) {
    com.liquidglass.suite.dynamicbar.IslandContent.Idle ->
        "Nothing live right now \u2014 this is the resting pill that sits on your camera."

    is com.liquidglass.suite.dynamicbar.IslandContent.Music ->
        "Playing from your media session. Tap to open the player card."

    is com.liquidglass.suite.dynamicbar.IslandContent.Call ->
        "A call is ringing or active."

    is com.liquidglass.suite.dynamicbar.IslandContent.Charging ->
        "Charger plugged in."

    is com.liquidglass.suite.dynamicbar.IslandContent.Timer ->
        "Timer running. Tap for the countdown."

    is com.liquidglass.suite.dynamicbar.IslandContent.Notice ->
        "A notification just arrived."

    is com.liquidglass.suite.dynamicbar.IslandContent.Status ->
        "A quick status pill. Tap it for the card and its button."
}
