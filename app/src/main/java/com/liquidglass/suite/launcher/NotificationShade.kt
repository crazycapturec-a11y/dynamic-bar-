package com.liquidglass.suite.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.res.painterResource
import com.liquidglass.suite.R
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
import com.liquidglass.suite.ui.WindowBlur
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The iOS notification centre: swipe down from the left side of the home screen.
 * The real posted notifications appear in glass cards under the date and clock,
 * and swiping up puts them away.
 */
@Composable
fun NotificationCentre(onDismiss: () -> Unit) {
    val all by NoticeStore.items.collectAsState()
    val ios by NotifyPrefs.iosNotifications.collectAsState()
    val groupByApp by NotifyPrefs.groupByApp.collectAsState()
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
    val shown = remember(all) { all.filter { it.verdict.inCenter && it.verdict != Verdict.Summary && !it.isMedia } }
    val notices = shown
    val context = LocalContext.current
    val blurs = remember { WindowBlur.supported(context) } || FrostedBackdrop.image != null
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
    val clock = remember(now, clockPattern) {
        SimpleDateFormat(clockPattern, Locale.getDefault()).format(now)
    }
    val date = remember(now) {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (blurs) 0.30f else 0.62f))
            .pointerInput(Unit) {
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
                onClick = onDismiss,
            )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
        ) {
            // The real status bar stays visible above the panel.
            Spacer(Modifier.statusBarsPadding())

            // iOS notification centre is the lock screen: the date sits above
            // the big thin clock, and clearing everything is an × in a circle.
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = date,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                if (notices.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .clickable { NotificationRelay.clearAll() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_cc_close),
                            contentDescription = "Clear all notifications",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
            Text(
                text = clock,
                color = Color.White,
                fontSize = 76.sp,
                lineHeight = 78.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-3).sp,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(8.dp))

            if (notices.isEmpty()) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(30.dp))
                        Text(
                            text = "No New Notifications",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                // Same cards as the lock screen: the Cards colours, Hide text,
                // grouping and Filter & Summary all apply here too. iOS splits
                // yesterday's notifications under an "Older Notifications" heading.
                val dayAgo = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                val recent = shown.filter { it.postedAt >= dayAgo }
                val older = shown.filter { it.postedAt < dayAgo }
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    NoticeStacks(
                        notices = recent,
                        style = cardStyle,
                        group = ios && groupByApp,
                        messengersFirst = ios && messengersFirst,
                        limit = Int.MAX_VALUE,
                    ) { notice ->
                        runCatching { notice.contentIntent?.send() }.onFailure {
                            AppRepository.launchPackage(context, notice.packageName)
                        }
                        onDismiss()
                    }
                    if (older.isNotEmpty()) {
                        Text(
                            "Older Notifications",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 6.dp),
                        )
                        NoticeStacks(
                            notices = older,
                            style = cardStyle,
                            group = ios && groupByApp,
                            messengersFirst = ios && messengersFirst,
                            limit = Int.MAX_VALUE,
                        ) { notice ->
                            runCatching { notice.contentIntent?.send() }.onFailure {
                                AppRepository.launchPackage(context, notice.packageName)
                            }
                            onDismiss()
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}
