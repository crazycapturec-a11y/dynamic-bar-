package com.liquidglass.suite.launcher

import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.text.format.DateFormat
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.dynamicbar.sources.NoticeStore
import com.liquidglass.suite.dynamicbar.sources.NotificationRelay
import com.liquidglass.suite.lockscreen.CardStyle
import com.liquidglass.suite.lockscreen.LockClock
import com.liquidglass.suite.lockscreen.LockPlayer
import com.liquidglass.suite.lockscreen.NoticeStacks
import com.liquidglass.suite.lockscreen.rememberCardColor
import com.liquidglass.suite.lockscreen.rememberClockLook
import com.liquidglass.suite.lockscreen.swipeToClear
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.notify.Verdict
import com.liquidglass.suite.ui.FrostedBackdrop
import com.liquidglass.suite.ui.LocalBackdrop
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.AccessibleTextButton
import com.liquidglass.suite.ui.a11yLabel
import com.liquidglass.suite.ui.glass
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * iOS 26 / 27 Notification Centre, pulled down from the top-left of the home screen.
 *
 * Like iPhone it is the Lock Screen sliding down over everything: your
 * wallpaper (sharp, not frosted), the date and the big Liquid Glass clock (or
 * the iOS 27 compact clock), and the notifications resting at the bottom on
 * clear Liquid Glass cards, one stack per app. Tap a stack to fan it out,
 * swipe a card sideways to clear it, swipe the player away (iOS 27), and
 * swipe up to put it all back. How clear or tinted the glass is follows the
 * Liquid Glass slider in Settings → Lock Screen → Notifications.
 */
@Composable
fun NotificationCentre(onDismiss: () -> Unit, wallpaper: android.graphics.Bitmap? = null) {
    val all by NoticeStore.items.collectAsState()
    val messengersFirst by NotifyPrefs.messengersFirst.collectAsState()
    val hideText by NotifyPrefs.hideText.collectAsState()
    val tint by NotifyPrefs.centreGlass.collectAsState()
    val compactClock by NotifyPrefs.centreCompactClock.collectAsState()
    val music by IslandController.nowPlaying.collectAsState()
    val cardFill = rememberCardColor()
    val cardBrightness by NotifyPrefs.cardBrightness.collectAsState()
    val cardSaturation by NotifyPrefs.cardSaturation.collectAsState()
    val displayAs by NotifyPrefs.displayAs.collectAsState()
    val cardText = com.liquidglass.suite.lockscreen.cardTextColor(cardBrightness, cardSaturation)
    // Light cards (the iOS 16+ grey frosted default) keep enough frost for their
    // dark text to read; dark cards follow the iOS 27 slider: Transparent shows
    // the wallpaper bending through clear glass, More Tinted fills the card.
    val lightCards = cardText != Color.White
    val cardStyle = CardStyle(
        fill = if (lightCards) {
            cardFill.copy(alpha = (cardFill.alpha * (0.75f + 0.35f * tint)).coerceIn(0.5f, 0.92f))
        } else {
            cardFill.copy(alpha = (cardFill.alpha * (0.10f + 0.80f * tint)).coerceIn(0.05f, 0.9f))
        },
        text = cardText,
        glass = true,
        hideText = hideText,
        // iOS 26: clear Liquid Glass cards over the blurred wallpaper (frosted when light).
        clearGlass = !lightCards,
    )
    // Filter & Summary: hidden and held-back notifications stay out; the
    // player has its own card, so media notifications do not repeat.
    val shown = remember(all) {
        all.filter { it.verdict.inCenter && it.verdict != Verdict.Summary && !it.isMedia }
            .sortedByDescending { it.postedAt }
    }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = Date()
                delay(1_000L)
            }
        }
    }
    val clockPattern = remember { if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm" }
    val clock = remember(now, clockPattern) { SimpleDateFormat(clockPattern, Locale.getDefault()).format(now) }
    val date = remember(now) { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(now) }

    // iOS 27: the player can be swiped away here without stopping the music.
    var hiddenTrack by remember { mutableStateOf<String?>(null) }
    val player = music?.takeIf { it.title.isNotBlank() && "${it.title}|${it.artist}" != hiddenTrack }

    val open: (ActiveNotice) -> Unit = { notice ->
        // Through AppLaunch: it passes on our right to open apps, which the
        // panel over other apps needs (Android 14+).
        if (!com.liquidglass.suite.dynamicbar.AppLaunch.send(context, notice.contentIntent)) {
            AppRepository.launchPackage(context, notice.packageName)
        }
        onDismiss()
    }

    // iOS 16 Haptic Touch: hold a card for the big preview (full text, Reply, Mute).
    var previewing by remember { mutableStateOf<ActiveNotice?>(null) }
    // A pull down at the top of the list folds the open Stack back.
    var collapseTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    // iOS: a swipe up anywhere puts it away, also over the notification
    // list (the part of the swipe the list doesn't use closes it).
    val dismissNow by androidx.compose.runtime.rememberUpdatedState(onDismiss)
    val closeOnSwipeUp = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var pulled = 0f
            var pulledDown = 0f

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y < 0f) {
                    pulled -= available.y
                    if (pulled > 160f) {
                        pulled = 0f
                        dismissNow()
                    }
                } else if (consumed.y != 0f || available.y > 0f) {
                    pulled = 0f
                }
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y > 0f) {
                    pulledDown += available.y
                    if (pulledDown > 180f) {
                        pulledDown = 0f
                        collapseTick++
                    }
                } else if (consumed.y != 0f) {
                    pulledDown = 0f
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override suspend fun onPostFling(
                consumed: androidx.compose.ui.unit.Velocity,
                available: androidx.compose.ui.unit.Velocity,
            ): androidx.compose.ui.unit.Velocity {
                pulled = 0f
                pulledDown = 0f
                if (available.y < -1500f) dismissNow()
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .nestedScroll(closeOnSwipeUp)
            .pointerInput(Unit) {
                // Swipe up anywhere to put it away.
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { _, delta -> pulled -= delta },
                    onDragEnd = { if (pulled > 120f) dismissNow() },
                )
            }
            // iOS: a tap on empty space (not on a notification) closes it.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissNow() },
            )
    ) {
        Wallpaper(wallpaper)

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The real status bar stays visible above.
            Spacer(Modifier.statusBarsPadding())

            if (compactClock) {
                CompactClock(date, clock)
            } else {
                BigClock(date, clock)
            }

            // Notifications rest at the bottom, like the iOS 16+ stack; scroll up for more.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val room = maxHeight
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = room),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                ) {
                    if (player != null) {
                        Box(Modifier.swipeToClear(true) { hiddenTrack = "${player.title}|${player.artist}" }) {
                            LockPlayer(
                                music = player,
                                style = cardStyle,
                                showArt = true,
                                onOutput = { QuickSettings.openCast(context) },
                            )
                        }
                    }
                    if (shown.isEmpty()) {
                        if (player == null) {
                            Text(
                                text = "No Older Notifications",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(bottom = 18.dp),
                            )
                        }
                    } else {
                        // iOS: the newest stacks sit right above the torch and
                        // camera; anything older than a day goes under "Earlier".
                        val dayAgo = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                        val recent = shown.filter { it.postedAt >= dayAgo }
                        val older = shown.filter { it.postedAt < dayAgo }
                        CentreHeading()
                        if (older.isNotEmpty()) {
                            SectionLabel("Earlier")
                            NoticeStacks(
                                notices = older,
                                style = cardStyle,
                                group = true,
                                messengersFirst = messengersFirst,
                                limit = Int.MAX_VALUE,
                                onPreview = { previewing = it },
                                collapseTick = collapseTick,
                                onOpen = open,
                            )
                            if (recent.isNotEmpty()) SectionLabel("Today")
                        }
                        if (recent.isNotEmpty()) {
                            NoticeStacks(
                                notices = recent,
                                style = cardStyle,
                                group = true,
                                messengersFirst = messengersFirst,
                                limit = Int.MAX_VALUE,
                                display = displayAs,
                                onPreview = { previewing = it },
                                collapseTick = collapseTick,
                                onOpen = open,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            // Torch and camera in the bottom corners, with the home bar between.
            BottomBar(context)
        }

        val shownPreview = previewing
        if (shownPreview != null) {
            com.liquidglass.suite.lockscreen.NoticePreviewOverlay(
                notice = shownPreview,
                style = cardStyle,
                onOpen = {
                    previewing = null
                    open(shownPreview)
                },
                onDismiss = { previewing = null },
            )
        }
    }
}

/**
 * iOS Notification Centre background: your lock screen wallpaper, blurred.
 * Falls back to the home wallpaper. The same soft picture is what the glass
 * cards bend, so they sit in it naturally. Null while it loads.
 */
@Composable
fun rememberCentreWallpaper(): android.graphics.Bitmap? {
    val context = LocalContext.current
    val home = rememberHomeGlassPicture()
    val depthVersion by com.liquidglass.suite.lockscreen.WallpaperDepth.version.collectAsState()
    var lock by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(depthVersion) {
        lock = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.liquidglass.suite.lockscreen.WallpaperDepth.lockWallpaper(context) }.getOrNull()
        }
    }
    val source = lock ?: home
    var soft by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(source) {
        soft = source?.let {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching { com.liquidglass.suite.ui.BackdropImages.soften(it) }.getOrNull()
            }
        }
    }
    return soft
}

@Composable
private fun Wallpaper(picture: android.graphics.Bitmap?) {
    val image = remember(picture) { picture?.asImageBitmap() } ?: FrostedBackdrop.image
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // iOS darkens it a little so white text always reads.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        0.5f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Black.copy(alpha = 0.34f),
                    )
                )
        )
    } else {
        Box(Modifier.fillMaxSize().background(Color(0xFF101014)))
    }
}

/** iOS 26: the date over the big Liquid Glass clock, in your lock screen's font and material. */
@Composable
private fun BigClock(date: String, clock: String) {
    val look = rememberClockLook()
    val screen = LocalConfiguration.current.screenHeightDp.dp
    Text(
        text = date,
        color = Color.White.copy(alpha = 0.92f),
        fontSize = 19.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 14.dp),
    )
    Spacer(Modifier.height(4.dp))
    LockClock(
        time = clock,
        look = look,
        modifier = Modifier
            .fillMaxWidth(0.82f)
            .height(screen * 0.19f),
    )
    Spacer(Modifier.height(14.dp))
}

/** iOS 27 compact clock: a small time in the top row beside the date. */
@Composable
private fun CompactClock(date: String, clock: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 18.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = date.substringBefore(' '),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = date.substringAfter(' '),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Text(
            text = clock,
            color = Color.White.copy(alpha = 0.96f),
            fontSize = 50.sp,
            lineHeight = 52.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1).sp,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.8f),
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 8.dp, top = 6.dp),
    )
}

/**
 * "Notification Centre" with the iOS 26 glass clear button: tap × and it
 * stretches into "Clear", tap again to clear everything.
 */
@Composable
private fun CentreHeading() {
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(confirm) {
        if (confirm) {
            delay(3_000L)
            confirm = false
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Notification Centre",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        AnimatedContent(
            targetState = confirm,
            transitionSpec = {
                (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.8f))
            },
            label = "clearAll",
        ) { asking ->
            if (asking) {
                AccessibleTextButton(
                    label = "Confirm clear all notifications",
                    background = Color.White.copy(alpha = 0.16f),
                    onClick = {
                        confirm = false
                        NotificationRelay.clearAll()
                    },
                ) {
                    Text("Clear", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                AccessibleIconButton(
                    label = "Clear all notifications",
                    visualSize = 34.dp,
                    background = Color.White.copy(alpha = 0.12f),
                    onClick = { confirm = true },
                ) {
                    Icon(
                        painterResource(R.drawable.ic_cc_close),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBar(context: Context) {
    var torchOn by remember { mutableStateOf(QuickSettings.read(context).torch) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 30.dp, end = 30.dp, top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassButton(
            R.drawable.ic_cc_torch,
            "Torch",
            active = torchOn,
            stateDescription = if (torchOn) "On" else "Off",
        ) {
            if (!QuickSettings.hasTorch(context)) {
                Toast.makeText(context, "Flashlight is not available", Toast.LENGTH_SHORT).show()
            } else {
                torchOn = QuickSettings.toggleTorch(context)
            }
        }
        // The home bar: a swipe up closes it.
        Box(
            Modifier
                .width(134.dp)
                .height(5.dp)
                .background(Color.White.copy(alpha = 0.85f), CircleShape)
        )
        GlassButton(R.drawable.ic_cc_camera, "Camera") {
            runCatching {
                context.startActivity(
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}

/** iOS 26 lock-screen button: a clear glass lens that swells under the finger. */
@Composable
private fun GlassButton(
    @DrawableRes icon: Int,
    label: String,
    active: Boolean = false,
    stateDescription: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 1.15f else 1f, spring(0.55f, 500f), label = "glassButton")
    val base = Modifier
        .size(50.dp)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    val styled = if (active) {
        base.background(Color.White, CircleShape)
    } else {
        base.glass(circle = true, tint = Color.Black.copy(alpha = 0.10f), clear = true)
    }
    Box(
        styled
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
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
            modifier = Modifier.size(22.dp),
        )
    }
}
