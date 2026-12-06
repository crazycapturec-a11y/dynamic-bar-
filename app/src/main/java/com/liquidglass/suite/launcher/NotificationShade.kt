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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.QuickSettings
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice
import com.liquidglass.suite.dynamicbar.sources.NoticeStore
import com.liquidglass.suite.dynamicbar.sources.NotificationRelay
import com.liquidglass.suite.lockscreen.CardStyle
import com.liquidglass.suite.lockscreen.NoticeStacks
import com.liquidglass.suite.lockscreen.cardTextColor
import com.liquidglass.suite.lockscreen.rememberCardColor
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.notify.Verdict
import com.liquidglass.suite.ui.FrostedBackdrop
import com.liquidglass.suite.ui.LocalBackdrop
import com.liquidglass.suite.ui.liquidGlass
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * iOS 17 / 18 Notification Centre, pulled down from the left of the home screen.
 *
 * It is the lock screen over the blurred wallpaper: the date and a big clock
 * at the top, then the notifications, grouped into one stack per app (tap a
 * stack to fan it out, swipe a card or a stack sideways to clear it), the
 * torch and camera buttons in the bottom corners, and a swipe up to put it
 * away.
 */
@Composable
fun NotificationCentre(onDismiss: () -> Unit) {
    val all by NoticeStore.items.collectAsState()
    val messengersFirst by NotifyPrefs.messengersFirst.collectAsState()
    val hideText by NotifyPrefs.hideText.collectAsState()
    val cardBrightness by NotifyPrefs.cardBrightness.collectAsState()
    val cardSaturation by NotifyPrefs.cardSaturation.collectAsState()
    val cardFill = rememberCardColor()
    val cardStyle = CardStyle(
        fill = cardFill,
        text = cardTextColor(cardBrightness, cardSaturation),
        glass = true,
        hideText = hideText,
    )
    // Filter & Summary: hidden and held-back notifications stay out; the player
    // is in Control Centre, so media notifications do not repeat here.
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

    val open: (ActiveNotice) -> Unit = { notice ->
        runCatching { notice.contentIntent?.send() }.onFailure {
            AppRepository.launchPackage(context, notice.packageName)
        }
        onDismiss()
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // Swipe up anywhere to put it away.
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { _, delta -> pulled -= delta },
                    onDragEnd = { if (pulled > 120f) onDismiss() },
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
    ) {
        BlurredWallpaper()

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The real status bar stays visible above.
            Spacer(Modifier.statusBarsPadding())

            // iOS: the date sits above the big clock, both centred.
            Text(
                text = date,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 18.dp),
            )
            Text(
                text = clock,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 96.sp,
                lineHeight = 100.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-2).sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))

            if (shown.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Text(
                        text = "No Older Notifications",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 26.dp),
                    )
                }
            } else {
                // iOS: the newest sit right under the clock; the rest go under a
                // "Notification Centre" heading with its clear (×) button.
                val dayAgo = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                val recent = shown.filter { it.postedAt >= dayAgo }
                val older = shown.filter { it.postedAt < dayAgo }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    CentreHeading("Notification Centre")
                    if (recent.isNotEmpty()) {
                        NoticeStacks(
                            notices = recent,
                            style = cardStyle,
                            group = true,
                            messengersFirst = messengersFirst,
                            limit = Int.MAX_VALUE,
                            onOpen = open,
                        )
                    }
                    if (older.isNotEmpty()) {
                        Text(
                            "Earlier",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 8.dp),
                        )
                        NoticeStacks(
                            notices = older,
                            style = cardStyle,
                            group = true,
                            messengersFirst = messengersFirst,
                            limit = Int.MAX_VALUE,
                            onOpen = open,
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Torch and camera in the bottom corners, with the home bar between.
            BottomBar(context)
        }
    }
}

/** The home wallpaper, blurred and dimmed a little, like iOS behind its Notification Centre. */
@Composable
private fun BlurredWallpaper() {
    val picture = LocalBackdrop.current?.images?.frostedImage ?: FrostedBackdrop.image
    if (picture != null) {
        Image(
            bitmap = picture,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.5f to Color.Black.copy(alpha = 0.18f),
                        1f to Color.Black.copy(alpha = 0.32f),
                    )
                )
        )
    } else {
        Box(Modifier.fillMaxSize().background(Color(0xFF1C1C1E).copy(alpha = 0.92f)))
    }
}

/**
 * "Notification Centre" with the iOS clear button: tap × and it widens into
 * "Clear", tap again to clear everything.
 */
@Composable
private fun CentreHeading(title: String) {
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(confirm) {
        if (confirm) {
            delay(3_000L)
            confirm = false
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        AnimatedContent(
            targetState = confirm,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "clearAll",
        ) { asking ->
            if (asking) {
                Text(
                    "Clear",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .clickable {
                            confirm = false
                            NotificationRelay.clearAll()
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            } else {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .clickable { confirm = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_cc_close),
                        contentDescription = "Clear all notifications",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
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
            .padding(horizontal = 30.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CornerButton(R.drawable.ic_cc_torch, "Torch", active = torchOn) {
            if (!QuickSettings.hasTorch(context)) {
                Toast.makeText(context, "Flashlight is not available", Toast.LENGTH_SHORT).show()
            } else {
                torchOn = QuickSettings.toggleTorch(context)
            }
        }
        // The home bar: a hint that a swipe up closes it.
        Box(
            Modifier
                .width(134.dp)
                .height(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.85f))
        )
        CornerButton(R.drawable.ic_cc_camera, "Camera") {
            runCatching {
                context.startActivity(
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}

@Composable
private fun CornerButton(@DrawableRes icon: Int, label: String, active: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 1.12f else 1f, spring(0.55f, 500f), label = "corner")
    val base = Modifier
        .size(50.dp)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    val styled = if (active) {
        base.clip(CircleShape).background(Color.White)
    } else {
        base.liquidGlass(CircleShape, fill = 0.10f, border = 0.50f, elevation = 8.dp)
            .background(Color.Black.copy(alpha = 0.25f), CircleShape)
    }
    Box(
        styled
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = if (active) Color(0xFF1C1C1E) else Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}
