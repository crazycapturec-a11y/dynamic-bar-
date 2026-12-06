package com.liquidglass.suite.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything the status bar needs, read from the system rather than faked. */
data class StatusSnapshot(
    val time: String,
    val batteryPercent: Int,
    val charging: Boolean,
    val wifi: Boolean,
    val cellLevel: Int,
    val hasSim: Boolean,
)

private fun readStatus(context: Context): StatusSnapshot {
    val battery = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val percent = if (level >= 0 && scale > 0) level * 100 / scale else 0
    val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

    val wifi = runCatching {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)

    val telephony = runCatching {
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    }.getOrNull()
    val hasSim = runCatching {
        telephony?.simState == TelephonyManager.SIM_STATE_READY
    }.getOrDefault(false)
    val cell = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) telephony?.signalStrength?.level ?: -1 else -1
    }.getOrDefault(-1)

    val pattern = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm"
    val time = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())

    return StatusSnapshot(
        time = time,
        batteryPercent = percent,
        charging = charging || plugged != 0,
        wifi = wifi,
        cellLevel = cell,
        hasSim = hasSim,
    )
}

/**
 * Snapshot that only ticks while the screen it belongs to is actually in front
 * of the user. Once the activity stops (another app opened, phone locked) the
 * ticker and the battery receiver are torn down, so the launcher is idle in the
 * background instead of burning a wakeup every second.
 */
@Composable
fun rememberStatusSnapshot(): StatusSnapshot {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var snapshot by remember { mutableStateOf(readStatus(context)) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    snapshot = readStatus(context)
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            }
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }
            try {
                while (true) {
                    snapshot = readStatus(context)
                    delay(5_000L)
                }
            } finally {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    return snapshot
}

/**
 * An iOS-style status bar: the time on the left, signal / Wi-Fi / battery on the
 * right, drawn by us because a third-party app cannot repaint the system bar.
 */
@Composable
fun IosStatusBar(
    modifier: Modifier = Modifier,
    snapshot: StatusSnapshot = rememberStatusSnapshot(),
    tint: Color = Color.White,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 22.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = snapshot.time,
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
            style = TextStyle(shadow = barShadow, fontFamily = AppFont),
        )

        Spacer(Modifier.weight(1f))

        // iOS puts the signal bars first, then Wi-Fi, then the battery.
        if (snapshot.hasSim && snapshot.cellLevel >= 0) {
            CellGlyph(snapshot.cellLevel, tint)
            Spacer(Modifier.width(7.dp))
        }
        if (snapshot.wifi) {
            WifiGlyph(tint)
            Spacer(Modifier.width(7.dp))
        }
        BatteryGlyph(snapshot.batteryPercent, snapshot.charging, tint)
    }
}

private val barShadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 2f)

@Composable
private fun WifiGlyph(tint: Color) {
    Canvas(Modifier.size(16.dp, 12.dp)) {
        val stroke = Stroke(width = size.height * 0.16f, cap = StrokeCap.Round)
        val w = size.width
        val h = size.height
        drawArc(
            color = tint,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.02f, h * 0.02f),
            size = Size(w * 0.96f, h * 1.35f),
            style = stroke,
        )
        drawArc(
            color = tint,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.26f, h * 0.30f),
            size = Size(w * 0.48f, h * 0.78f),
            style = stroke,
        )
        drawCircle(tint, radius = h * 0.11f, center = Offset(w / 2f, h * 0.94f))
    }
}

@Composable
private fun CellGlyph(level: Int, tint: Color) {
    Canvas(Modifier.size(17.dp, 11.dp)) {
        val gap = size.width * 0.10f
        val barWidth = (size.width - gap * 3f) / 4f
        for (index in 0 until 4) {
            val factor = 0.34f + index * 0.22f
            val barHeight = size.height * factor
            val active = index < level.coerceIn(0, 4)
            drawRoundRect(
                color = tint.copy(alpha = if (active) 1f else 0.35f),
                topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth * 0.28f, barWidth * 0.28f),
            )
        }
    }
}

@Composable
private fun BatteryGlyph(percent: Int, charging: Boolean, tint: Color) {
    // iOS 16+: the charge percentage is drawn inside the battery itself.
    Box(Modifier.size(26.dp, 13.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
        val bodyWidth = size.width * 0.88f
        val radius = size.height * 0.30f
        val stroke = Stroke(width = size.height * 0.10f)
        drawRoundRect(
            color = tint.copy(alpha = 0.55f),
            topLeft = Offset(0f, 0f),
            size = Size(bodyWidth, size.height),
            cornerRadius = CornerRadius(radius, radius),
            style = stroke,
        )
        val inset = size.height * 0.22f
        val fillWidth = (bodyWidth - inset * 2f) * (percent.coerceIn(0, 100) / 100f)
        if (fillWidth > 0f) {
            drawRoundRect(
                color = if (charging) Color(0xFF34C759) else tint,
                topLeft = Offset(inset, inset),
                size = Size(fillWidth, size.height - inset * 2f),
                cornerRadius = CornerRadius(radius * 0.5f, radius * 0.5f),
            )
        }
        drawRoundRect(
            color = tint.copy(alpha = 0.55f),
            topLeft = Offset(bodyWidth + size.width * 0.03f, size.height * 0.33f),
            size = Size(size.width * 0.09f, size.height * 0.34f),
            cornerRadius = CornerRadius(radius * 0.4f, radius * 0.4f),
        )
        if (charging) {
            val cx = bodyWidth / 2f
            drawLine(
                color = Color.Black.copy(alpha = 0.65f),
                start = Offset(cx + size.width * 0.03f, size.height * 0.18f),
                end = Offset(cx - size.width * 0.04f, size.height * 0.52f),
                strokeWidth = size.height * 0.14f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.Black.copy(alpha = 0.65f),
                start = Offset(cx - size.width * 0.04f, size.height * 0.52f),
                end = Offset(cx + size.width * 0.01f, size.height * 0.52f),
                strokeWidth = size.height * 0.14f,
                cap = StrokeCap.Round,
            )
        }
        }
        // The bolt takes the number's place while charging, as on iOS.
        if (!charging) {
            Text(
                text = "${percent.coerceIn(0, 100)}",
                color = if (percent > 20) Color(0xFF0A0A0A) else Color.White,
                fontSize = if (percent >= 100) 7.sp else 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                style = TextStyle(fontFamily = AppFont),
                maxLines = 1,
                modifier = Modifier.offset(x = (-1).dp),
            )
        }
    }
}
