package com.liquidglass.suite.lockscreen

import android.app.Activity
import androidx.lifecycle.repeatOnLifecycle
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.liquidglass.suite.MainActivity
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.notify.ShowPreviews
import com.liquidglass.suite.ui.BlurArea
import com.liquidglass.suite.ui.GlassArea
import com.liquidglass.suite.dynamicbar.sources.NoticeStore
import com.liquidglass.suite.launcher.AppRepository
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.ui.AppFont
import com.liquidglass.suite.ui.Backdrop
import com.liquidglass.suite.ui.BackdropArea
import com.liquidglass.suite.ui.GlassPrefs
import com.liquidglass.suite.ui.a11yLabel
import com.liquidglass.suite.ui.LocalBackdrop
import com.liquidglass.suite.ui.LocalGlassStyle
import com.liquidglass.suite.ui.StatusSnapshot
import com.liquidglass.suite.ui.backdropArea
import com.liquidglass.suite.ui.liquidGlass
import com.liquidglass.suite.ui.rememberBackdropImages
import com.liquidglass.suite.ui.rememberGlassStyle
import com.liquidglass.suite.ui.rememberStatusSnapshot
import com.liquidglass.suite.weather.WeatherCodes
import com.liquidglass.suite.weather.WeatherSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val AUTO_DISMISS_MS = 45_000L

/** Time for the window to show the bare wallpaper before the depth screenshot. */
private const val CAPTURE_SETTLE_MS = 700L

private val TextShadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 10f)

/** Passing a TextStyle replaces the theme style, so it must carry the app font itself. */
private val ShadowedText = TextStyle(fontFamily = AppFont, shadow = TextShadow)

@Composable
fun LockScreenHost(preview: Boolean = false, onClose: () -> Unit) {
    val context = LocalContext.current
    val depth by LockPrefs.depth.collectAsState()
    val notices by NoticeStore.items.collectAsState()
    var layers by remember { mutableStateOf<WallpaperDepth.Layers?>(null) }
    var capturing by remember { mutableStateOf(false) }
    // Honour "Notifications on lock screen" / "Sensitive content" and each
    // notification's visibility before anything is drawn over the keyguard.
    val policy = remember { LockPrivacy.policy(context) }
    // Filter & Summary: only notifications allowed on the lock screen; Live Activities
    // (rides, navigation, timers) stay unless the user hid that app entirely.
    val alwaysOnLock by NotifyPrefs.alwaysOnLock.collectAsState()
    val unlocked by LockActivity.unlocked.collectAsState()
    val showPreviews by NotifyPrefs.showPreviews.collectAsState()
    val stayAfterUnlock by NotifyPrefs.stayAfterUnlock.collectAsState()
    val lockSafe = remember(notices, policy, alwaysOnLock, showPreviews, unlocked) {
        // Unlocked (Face ID / fingerprint): the real contents, like iOS.
        val visible = if (unlocked) notices else LockPrivacy.filter(notices, policy, alwaysOnLock)
        ShowPreviews.apply(
            visible.filter { it.verdict.onLockScreen || (it.isLiveActivity && it.verdict.inCenter) },
            showPreviews,
            unlocked,
        )
    }

    // Unlocked while we are up: let the island's Face ID tick play and the
    // previews open, then step aside (unless the user wants to stay, like iPhone).
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(unlocked, stayAfterUnlock) {
        if (!unlocked || stayAfterUnlock) return@LaunchedEffect
        delay(UNLOCK_LINGER_MS)
        leaving = true
        delay(LEAVE_ANIM_MS)
        onClose()
    }
    // Long-press preview of one notification.
    var previewing by remember { mutableStateOf<ActiveNotice?>(null) }
    // Cards Android's lock screen setting kept back, so the lock screen can say so
    // instead of looking empty.
    val heldBack = remember(notices, lockSafe, unlocked) {
        if (unlocked) 0 else notices.count { it.verdict.onLockScreen && !it.isMedia } - lockSafe.count { !it.isMedia }
    }.coerceAtLeast(0)

    val depthVersion by WallpaperDepth.version.collectAsState()
    val helperConnected by DepthCaptureService.connected.collectAsState()
    val glassVersion by GlassPrefs.wallpaperVersion.collectAsState()
    LaunchedEffect(depth, depthVersion, helperConnected, glassVersion, preview) {
        layers = null
        // 1. Android 8.1–12 with photo access: read the wallpaper directly.
        val direct = withContext(Dispatchers.IO) { WallpaperDepth.load(context, depth) }
        if (direct != null || !depth) {
            layers = direct
            return@LaunchedEffect
        }
        WallpaperDepth.ensureModelInstalled(context)

        // 2. A cut-out saved from an earlier lock screen capture or Lock Gallery / Depth picker.
        val cached = withContext(Dispatchers.IO) { WallpaperDepth.cachedCapture(context) }
        if (cached != null) {
            if (preview && cached.foreground == null && GlassPrefs.hasWallpaper(context)) {
                val glass = withContext(Dispatchers.IO) { GlassPrefs.loadWallpaper(context) }
                if (glass != null) {
                    layers = withContext(Dispatchers.Default) {
                        WallpaperDepth.previewLayers(context, glass, "glass_$glassVersion")
                    }
                    return@LaunchedEffect
                }
            }
            layers = cached
            return@LaunchedEffect
        }

        // 3. Preview mode: never run screen capture (which captures Settings/Home
        //    while unlocked and would poison KEY_NO_SUBJECT). Fall back to Lock Gallery
        //    or Wallpaper for glass so Preview shows depth safely.
        if (preview) {
            val galleryFile = withContext(Dispatchers.IO) { LockWallpapers.currentFile(context) }
            if (galleryFile != null) {
                val fromGallery = withContext(Dispatchers.Default) { WallpaperDepth.fromFile(context, galleryFile) }
                if (fromGallery != null) {
                    layers = fromGallery
                    return@LaunchedEffect
                }
            }
            val glass = withContext(Dispatchers.IO) { GlassPrefs.loadWallpaper(context) }
            if (glass != null) {
                layers = withContext(Dispatchers.Default) {
                    WallpaperDepth.previewLayers(context, glass, "glass_$glassVersion")
                }
            }
            return@LaunchedEffect
        }

        // 4. Real lock screen capture (accessibility service, Android 11+ direct build).
        if (!DepthCaptureService.isRunning || !DepthCaptureService.canCapture || !isKeyguardLocked(context)) {
            return@LaunchedEffect
        }
        val activity = context.findActivity()
        val bars = activity?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        capturing = true
        bars?.hide(WindowInsetsCompat.Type.statusBars())
        delay(CAPTURE_SETTLE_MS)
        // Keep the island out of the picture, or it gets cut into the wallpaper.
        IslandController.setCaptureHidden(true)
        delay(ISLAND_HIDE_MS)
        val shot = try {
            DepthCaptureService.captureScreen()
        } finally {
            IslandController.setCaptureHidden(false)
        }
        bars?.show(WindowInsetsCompat.Type.statusBars())
        capturing = false
        // Discard if the user unlocked mid-capture so a non-lock frame is never cached.
        if (shot != null && isKeyguardLocked(context)) {
            layers = withContext(Dispatchers.Default) { WallpaperDepth.fromCapture(context, shot) }
        }
    }

    // Long-press the clock: the iOS Customise panel (Font & Colour).
    var customising by remember { mutableStateOf(false) }
    // Long-press anywhere else: the lock screen gallery (switch wallpapers).
    var gallery by remember { mutableStateOf(false) }

    // Never trap the user: if nobody touches it, step back to the real lock screen.
    // Not while the clock is being customised or a lock screen is being picked.
    LaunchedEffect(customising, gallery) {
        if (customising || gallery) return@LaunchedEffect
        delay(AUTO_DISMISS_MS)
        onClose()
    }

    BackHandler(enabled = customising) { customising = false }
    BackHandler(enabled = gallery) { gallery = false }

    if (capturing) {
        // Draw nothing: the system paints the bare lock wallpaper for the screenshot.
        Box(Modifier.fillMaxSize())
        return
    }

    val slide by animateFloatAsState(
        targetValue = if (leaving) 1f else 0f,
        animationSpec = tween(LEAVE_ANIM_MS.toInt()),
        label = "lockLeave",
    )
    val previewBlur by animateDpAsState(if (previewing != null) 22.dp else 0.dp, label = "previewBlur")
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = -size.height * slide
                alpha = 1f - slide * 0.4f
            }
    ) {
    LockScreen(
        layers = layers,
        preview = preview,
        notices = lockSafe,
        heldBack = heldBack,
        unlocked = unlocked,
        onPreview = { previewing = it },
        modifier = Modifier.blur(previewBlur),
        onClose = onClose,
        customising = customising,
        onCustomise = { open ->
            customising = open
            // Customising unlocked the phone; once done, step aside to the home screen.
            if (!open && LockActivity.keepOnUnlock) {
                LockActivity.keepOnUnlock = false
                if (!isKeyguardLocked(context)) onClose()
            }
        },
        gallery = gallery,
        onGallery = { open ->
            gallery = open
            if (!open && !customising && LockActivity.keepOnUnlock) {
                LockActivity.keepOnUnlock = false
                if (!isKeyguardLocked(context)) onClose()
            }
        },
    )
        val shown = previewing
        if (shown != null) {
            val previewStyle = rememberLockCardStyle()
            NoticePreviewOverlay(
                notice = shown,
                style = previewStyle,
                onOpen = { previewing = null; openNotice(context, shown, onClose) },
                onDismiss = { previewing = null },
                // Replying or pressing a button needs the phone unlocked, as on iOS.
                runAction = { action, text ->
                    requestUnlocked(context) {
                        NoticeActions.perform(context, action, text)
                        onClose()
                    }
                    true
                },
            )
        }
    }
}

private const val UNLOCK_LINGER_MS = 1_350L
private const val ISLAND_HIDE_MS = 120L
private const val LEAVE_ANIM_MS = 320L

@Composable
private fun LockScreen(
    layers: WallpaperDepth.Layers?,
    notices: List<ActiveNotice>,
    onClose: () -> Unit,
    customising: Boolean,
    onCustomise: (Boolean) -> Unit,
    preview: Boolean = false,
    heldBack: Int = 0,
    unlocked: Boolean = false,
    onPreview: (ActiveNotice) -> Unit = {},
    modifier: Modifier = Modifier,
    gallery: Boolean = false,
    onGallery: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val snapshot = rememberStatusSnapshot()
    var drag by remember { mutableFloatStateOf(0f) }
    val pull by animateFloatAsState(
        targetValue = drag,
        animationSpec = spring(stiffness = 900f),
        label = "lockPull",
    )
    val threshold = with(density) { 110.dp.toPx() }
    var torchOn by remember { mutableStateOf(QuickSettings.read(context).torch) }
    // Where the clock ends, so the widgets can sit right under it (on top of the person).
    var clockBottom by remember { mutableStateOf(0.dp) }
    // iOS: switching the screen on, the clock wakes up with the display — it
    // rises out of the wallpaper and settles, instead of being there already.
    val wake = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        wake.animateTo(
            1f,
            androidx.compose.animation.core.tween(
                durationMillis = 620,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
            ),
        )
    }

    // Clock & Widgets.
    val customClock by LockStyle.customClock.collectAsState()
    val clockSize by LockStyle.size.collectAsState()
    val weatherInDate by LockStyle.weatherInDate.collectAsState()
    val look = rememberClockLook()
    val widgets = rememberLockWidgets()
    val offsets = rememberWidgetOffsets()
    val widgetData = rememberWidgetData(
        widgets = if (customClock) widgets else emptyList(),
        weatherInDate = customClock && weatherInDate,
    )

    // Notifications and cards.
    val ios by NotifyPrefs.iosNotifications.collectAsState()
    val groupByApp by NotifyPrefs.groupByApp.collectAsState()
    val messengersFirst by NotifyPrefs.messengersFirst.collectAsState()
    val hideText by NotifyPrefs.hideText.collectAsState()
    val lockPlayer by NotifyPrefs.lockPlayer.collectAsState()
    val liveActivities by NotifyPrefs.liveActivities.collectAsState()
    val raise by NotifyPrefs.raiseDp.collectAsState()
    val displayAs by NotifyPrefs.displayAs.collectAsState()
    val cardBrightness by NotifyPrefs.cardBrightness.collectAsState()
    val cardSaturation by NotifyPrefs.cardSaturation.collectAsState()
    val cardFill = rememberCardColor()
    val lockGlass by GlassPrefs.lockGlass.collectAsState()
    val cardStyle = CardStyle(
        fill = cardFill,
        text = cardTextColor(cardBrightness, cardSaturation),
        glass = lockGlass,
        hideText = hideText,
    )
    val music by IslandController.nowPlaying.collectAsState()
    val player = music.takeIf { lockPlayer }
    val playerArt by NotifyPrefs.lockPlayerArt.collectAsState()
    // iOS big-art player: large artwork in the middle, widgets make room for it.
    val bigArt = player != null && playerArt && !customising

    val live = if (liveActivities) notices.filter { it.isLiveActivity }.take(2) else emptyList()
    val stacked = notices.filter { it !in live && !(player != null && it.isMedia) }

    // Liquid Glass picks up the picture behind it: the chosen "Wallpaper for glass",
    // else the wallpaper the lock screen already loaded or captured.
    val glassStyle = rememberGlassStyle()
    val wallpaper = rememberGlassWallpaper()
    val loaded = remember(layers) { layers?.background?.asAndroidBitmap() }
    val depthVersion by WallpaperDepth.version.collectAsState()
    var capturedPlain by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(layers, depthVersion) {
        capturedPlain = if (wallpaper == null && loaded == null) {
            withContext(Dispatchers.IO) { WallpaperDepth.lockWallpaper(context) }
        } else {
            null
        }
    }
    val images = rememberBackdropImages(wallpaper ?: loaded ?: capturedPlain, glassStyle.blur)
    val area = remember { BackdropArea() }
    val backdrop = remember(images) { images?.let { Backdrop(it, area) } }

    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassStyle provides glassStyle) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .backdropArea(area)
            .pointerInput(customising, gallery) {
                if (customising || gallery) return@pointerInput
                detectTapGestures(onLongPress = { requestUnlocked(context) { onGallery(true) } })
            }
            .pointerInput(customising, gallery) {
                if (customising || gallery) return@pointerInput
                detectVerticalDragGestures(
                    onVerticalDrag = { _, delta ->
                        drag = (drag + delta).coerceAtMost(0f)
                    },
                    onDragEnd = {
                        if (drag < -threshold) {
                            // No big Face ID here: the small ring plays in the island
                            // once the phone is really unlocked (LockTrigger).
                            onClose()
                        } else {
                            drag = 0f
                        }
                    },
                    onDragCancel = { drag = 0f },
                )
            },
    ) {
        val screenHeight = maxHeight
        // Size slider: 0 = small, 1 = as tall as iOS allows. Less room when notifications wait.
        val roomy = notices.isEmpty() && player == null
        val clockHeight = screenHeight * (0.20f + 0.24f * clockSize) *
            (if (bigArt) 0.62f else if (roomy) 1f else 0.85f)
        val artSize = minOf(maxWidth * 0.70f, screenHeight * 0.30f)
        val clockWidth = 0.40f + 0.44f * clockSize

        // Wallpaper read from storage (older Android), or captured plain lock wallpaper
        // when previewing a lock-only wallpaper over an unlocked screen. Otherwise the
        // window is transparent and the system draws the real wallpaper behind it.
        val background = layers?.background
        val plainPreview = capturedPlain
        if (background != null) {
            Image(
                bitmap = background,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (preview && layers?.foreground != null && plainPreview != null) {
            Image(
                bitmap = remember(plainPreview) { plainPreview.asImageBitmap() },
                contentDescription = null,
                contentScale = if (layers.screenAligned) ContentScale.FillBounds else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Soft shade at the bottom so notifications stay readable on bright photos.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.6f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.40f),
                    )
                )
        )

        // Lock glyph, date and the big clock. The person cut out of the
        // wallpaper is painted after this, so the clock sits behind them.
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val w = wake.value
                    translationY = pull * 0.45f + (1f - w) * 22.dp.toPx()
                    alpha = 0.15f + 0.85f * w
                    val s = 0.93f + 0.07f * w
                    scaleX = s
                    scaleY = s
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }
                .statusBarsPadding()
                .padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            UnlockGlyph(unlocked)
            if (customClock) {
                Spacer(Modifier.height(14.dp))
                DateLine(
                    weather = if (weatherInDate) widgetData.weather else null,
                    fahrenheit = widgetData.fahrenheit,
                )
                Spacer(Modifier.height(8.dp))
                LockClock(
                    time = snapshot.time,
                    look = look,
                    modifier = Modifier
                        .fillMaxWidth(clockWidth)
                        .height(clockHeight)
                        // Customising: the clock gets the iOS selection outline.
                        .border(
                            2.dp,
                            if (customising) Color.White.copy(alpha = 0.85f) else Color.Transparent,
                            RoundedCornerShape(22.dp),
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(onLongPress = { requestUnlocked(context) { onCustomise(true) } })
                        }
                        .onGloballyPositioned { coordinates ->
                            val bottom = coordinates.positionInRoot().y - pull * 0.45f + coordinates.size.height
                            clockBottom = with(density) { bottom.toDp() }
                        },
                )
            }
        }

        val person = layers?.foreground
        if (person != null && customClock) {
            Image(
                bitmap = person,
                contentDescription = null,
                // A screenshot matches the screen pixel for pixel; a wallpaper
                // file is cropped the same way as the background above.
                contentScale = if (layers?.screenAligned == true) ContentScale.FillBounds else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Widgets just under the clock, over the person, like the iOS lock screen.
        if (customClock && clockBottom > 0.dp && widgets.isNotEmpty() && !bigArt) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationY = pull * 0.45f }
                    .padding(top = clockBottom + 18.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                GlassArea(BlurArea.LockWidgets) { WidgetRow(widgets = widgets, data = widgetData, offsets = offsets) }
            }
        }

        if (customising) {
            ClockCustomiseSheet(
                onClose = { onCustomise(false) },
                onMore = {
                    runCatching {
                        context.startActivity(
                            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    onCustomise(false)
                    onClose()
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = pull * 0.45f }
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            live.forEach { notice ->
                LiveActivityCard(notice, cardStyle) { openNotice(context, notice, onClose) }
                Spacer(Modifier.height(8.dp))
            }
            if (player != null && bigArt) {
                LockArtwork(player, artSize) { NotifyPrefs.setLockPlayerArt(false) }
                Spacer(Modifier.height(22.dp))
            }
            if (player != null) {
                GlassArea(BlurArea.LockWidgets) {
                    LockPlayer(
                        music = player,
                        style = cardStyle,
                        showArt = !bigArt,
                        onArt = { NotifyPrefs.setLockPlayerArt(true) },
                        onOutput = { QuickSettings.openCast(context) },
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            if (stacked.isNotEmpty() && bigArt) {
                // Big art fills the middle: the newest card still shows, the rest
                // wait behind a count, as on iOS.
                GlassArea(BlurArea.LockCards) {
                    NoticeStacks(
                        notices = stacked,
                        style = cardStyle,
                        group = ios && groupByApp,
                        messengersFirst = ios && messengersFirst,
                        limit = 1,
                        onPreview = onPreview,
                        display = if (ios) displayAs else com.liquidglass.suite.notify.DisplayAs.LIST,
                        // iOS 16: the open list scrolls here; pull down to fold it.
                        scrollMax = screenHeight * 0.30f,
                    ) { notice -> openNotice(context, notice, onClose) }
                }
            }
            if (stacked.isNotEmpty() && !bigArt) {
                GlassArea(BlurArea.LockCards) {
                    NoticeStacks(
                        notices = stacked,
                        style = cardStyle,
                        group = ios && groupByApp,
                        messengersFirst = ios && messengersFirst,
                        onPreview = onPreview,
                        display = if (ios) displayAs else com.liquidglass.suite.notify.DisplayAs.LIST,
                        // iOS 16: the open list scrolls here; pull down to fold it.
                        scrollMax = screenHeight * 0.50f,
                    ) { notice -> openNotice(context, notice, onClose) }
                }
            }
            if (heldBack > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = (if (heldBack == 1) "1 notification" else "$heldBack notifications") +
                        " hidden by Android\u2019s lock screen setting",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable(role = Role.Button, onClickLabel = "Open hidden notifications") {
                            requestUnlocked(context) {
                                runCatching {
                                    context.startActivity(
                                        Intent(context, MainActivity::class.java)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                                onClose()
                            }
                        }
                        .a11yLabel("Open hidden notifications")
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
            // "Raise notifications": keeps them clear of an in-screen fingerprint sensor.
            Spacer(Modifier.height(14.dp + raise.dp))
            if (snapshot.charging) {
                ChargingLine(snapshot)
                Spacer(Modifier.height(16.dp))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockCircleButton(
                    R.drawable.ic_cc_torch,
                    "Torch",
                    active = torchOn,
                    stateDescription = if (torchOn) "On" else "Off",
                ) {
                    torchOn = toggleTorch(context)
                }
                LockCircleButton(R.drawable.ic_cc_camera, "Camera") { openCamera(context) }
            }
        }

        // Long-press the lock screen: the iOS gallery of lock screens.
        if (gallery) {
            LockGallery(
                onCustomise = {
                    onGallery(false)
                    onCustomise(true)
                },
                onClose = { onGallery(false) },
            )
        }
    }
    }
}

/* ------------------------------------------------------------------ */
/* Date                                                                */
/* ------------------------------------------------------------------ */

/** "Saturday, 5 December", with the weather after it when "Weather next to date" is on. */
@Composable
private fun DateLine(weather: WeatherSnapshot?, fahrenheit: Boolean) {
    val text = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.95f),
            // iOS lock-screen date: ~17 pt semibold above the clock.
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            style = ShadowedText,
        )
        if (weather != null) {
            Spacer(Modifier.width(10.dp))
            WeatherGlyph(weather.sky, weather.isDay, 16.dp)
            Spacer(Modifier.width(4.dp))
            Text(
                text = WeatherCodes.degrees(weather.temperatureC, fahrenheit),
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                style = ShadowedText,
            )
        }
    }
}

/** "⚡ 44%" and "45 m until full" under the notifications while charging. */
@Composable
private fun ChargingLine(snapshot: StatusSnapshot) {
    val context = LocalContext.current
    var remainingMs by remember { mutableLongStateOf(-1L) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(snapshot.batteryPercent, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                remainingMs = chargeTimeRemaining(context)
                delay(60_000L)
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_cc_bolt),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "${snapshot.batteryPercent}%",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                style = ShadowedText,
            )
        }
        Text(
            text = chargeLabel(remainingMs, snapshot.batteryPercent),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            style = ShadowedText,
        )
    }
}

private fun chargeTimeRemaining(context: Context): Long {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return -1L
    val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return -1L
    return runCatching { battery.computeChargeTimeRemaining() }.getOrDefault(-1L)
}

private fun chargeLabel(remainingMs: Long, percent: Int): String {
    if (percent >= 100) return "Charged"
    if (remainingMs <= 0L) return "Charging"
    val minutes = (remainingMs / 60_000L).coerceAtLeast(1L)
    val hours = minutes / 60
    return if (hours > 0) "$hours h ${minutes % 60} m until full" else "$minutes m until full"
}

/* ------------------------------------------------------------------ */
/* Buttons and actions                                                 */
/* ------------------------------------------------------------------ */

@Composable
private fun LockCircleButton(
    @DrawableRes icon: Int,
    label: String,
    active: Boolean = false,
    size: Dp = 52.dp,
    stateDescription: String? = null,
    onClick: () -> Unit,
) {
    val base = Modifier.size(size)
    val styled = if (active) {
        base.clip(CircleShape).background(Color.White)
    } else {
        base.liquidGlass(CircleShape, fill = 0.10f, border = 0.50f, elevation = 8.dp)
            .background(Color.Black.copy(alpha = 0.25f), CircleShape)
    }
    Box(
        styled
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                role = Role.Button
                if (stateDescription != null) this.stateDescription = stateDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (active) Color(0xFF1C1C1E) else Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Returns the torch state after the tap. */
private fun toggleTorch(context: Context): Boolean {
    if (!QuickSettings.hasTorch(context)) {
        Toast.makeText(context, "Flashlight is not available", Toast.LENGTH_SHORT).show()
        return false
    }
    return QuickSettings.toggleTorch(context)
}

/** Opens the camera that is allowed over the keyguard while locked, the normal one otherwise. */
private fun openCamera(context: Context) {
    val locked = isKeyguardLocked(context)
    val action = if (locked) {
        MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
    } else {
        MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
    }
    val opened = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!opened && locked) {
        runCatching {
            context.startActivity(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/**
 * Opening a notification needs the phone unlocked first, so ask the system to
 * dismiss the keyguard (PIN / fingerprint) and only then fire its action. If
 * the user backs out, the lock screen stays.
 */
private fun openNotice(context: Context, notice: ActiveNotice, onDone: () -> Unit) {
    val open = {
        val sent = runCatching { notice.contentIntent!!.send() }.isSuccess
        if (!sent) AppRepository.launchPackage(context, notice.packageName)
        onDone()
    }
    val activity = context.findActivity()
    val keyguard = context.getSystemService(KeyguardManager::class.java)
    if (activity == null || keyguard == null || !keyguard.isKeyguardLocked) {
        open()
        return
    }
    keyguard.requestDismissKeyguard(
        activity,
        object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = open()
        },
    )
}

/** Runs [action] once the phone is unlocked (asks for PIN / fingerprint if needed), like iOS Customise. */
private fun requestUnlocked(context: Context, action: () -> Unit) {
    val activity = context.findActivity()
    val keyguard = context.getSystemService(KeyguardManager::class.java)
    if (activity == null || keyguard == null || !keyguard.isKeyguardLocked) {
        action()
        return
    }
    LockActivity.keepOnUnlock = true
    keyguard.requestDismissKeyguard(
        activity,
        object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = action()
            override fun onDismissCancelled() {
                LockActivity.keepOnUnlock = false
            }
            override fun onDismissError() {
                LockActivity.keepOnUnlock = false
            }
        },
    )
}

private fun isKeyguardLocked(context: Context): Boolean =
    context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The padlock above the date; its shackle springs open when Face ID / fingerprint unlocks. */
@Composable
private fun UnlockGlyph(unlocked: Boolean) {
    val open by animateFloatAsState(
        targetValue = if (unlocked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 320f),
        label = "padlock",
    )
    val color = Color.White.copy(alpha = 0.92f)
    androidx.compose.foundation.Canvas(Modifier.size(width = 16.dp, height = 21.dp)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.15f
        drawRoundRect(
            color,
            topLeft = Offset(0f, h * 0.46f),
            size = androidx.compose.ui.geometry.Size(w, h * 0.54f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.2f),
        )
        withTransform({
            translate(0f, -h * 0.12f * open)
            rotate(-30f * open, pivot = Offset(w * 0.78f, h * 0.46f))
        }) {
            val r = w * 0.29f
            drawArc(
                color, 180f, 180f, false,
                topLeft = Offset(w * 0.5f - r, h * 0.06f),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
            )
            drawLine(color, Offset(w * 0.5f - r, h * 0.06f + r), Offset(w * 0.5f - r, h * 0.48f), stroke)
            drawLine(color, Offset(w * 0.5f + r, h * 0.06f + r), Offset(w * 0.5f + r, h * 0.48f), stroke)
        }
    }
}
