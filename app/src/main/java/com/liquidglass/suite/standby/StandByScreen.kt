package com.liquidglass.suite.standby

import android.app.AlarmManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.ui.StatusSnapshot
import com.liquidglass.suite.ui.liquidGlass
import com.liquidglass.suite.ui.rememberStatusSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * iOS StandBy: while the phone charges on a stand the screen becomes a large
 * clock with a column of widgets. Tap anywhere to go back.
 */
@Composable
fun StandByScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val snapshot = rememberStatusSnapshot()
    val music = IslandController.content.collectAsState().value as? IslandContent.Music

    val dateText = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A0C12), Color(0xFF000000))))
            .pointerInput(Unit) { detectTapGestures { onClose() } }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x332C6CFF), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.24f),
                    radius = size.minDimension * 0.8f,
                ),
                radius = size.minDimension * 0.8f,
                center = Offset(size.width * 0.22f, size.height * 0.24f),
            )
        }

        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 30.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1.15f)) {
                Text(
                    text = dateText.uppercase(Locale.getDefault()),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.height(8.dp))

                BoxWithConstraints {
                    val clockSize = (maxWidth.value * 0.30f).coerceIn(52f, 116f).sp
                    Text(
                        text = snapshot.time,
                        color = Color.White,
                        fontSize = clockSize,
                        lineHeight = clockSize,
                        fontWeight = FontWeight.Thin,
                        letterSpacing = (-3).sp,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF34C759)))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (snapshot.charging) "Charging \u00B7 ${snapshot.batteryPercent}%"
                        else "On battery \u00B7 ${snapshot.batteryPercent}%",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(Modifier.width(22.dp))

            Column(
                Modifier.weight(0.85f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BatteryWidget(snapshot)
                AlarmWidget(context)
                if (music != null) MediaWidget(music)
            }
        }

        Text(
            text = "Tap to exit",
            color = Color.White.copy(alpha = 0.32f),
            fontSize = 9.5.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
        )
    }
}

@Composable
private fun WidgetCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(24.dp), fill = 0.10f, border = 0.30f, elevation = 4.dp)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        content = content,
    )
}

@Composable
private fun BatteryWidget(snapshot: StatusSnapshot) {
    WidgetCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(30.dp)) {
                val stroke = Stroke(width = size.minDimension * 0.12f, cap = StrokeCap.Round)
                drawArc(
                    color = Color.White.copy(alpha = 0.22f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke,
                )
                drawArc(
                    color = if (snapshot.charging) Color(0xFF34C759) else Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * (snapshot.batteryPercent.coerceIn(0, 100) / 100f),
                    useCenter = false,
                    style = stroke,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "${snapshot.batteryPercent}%",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (snapshot.charging) "Charging" else "Battery",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun AlarmWidget(context: Context) {
    val next = remember {
        runCatching {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).nextAlarmClock
        }.getOrNull()
    }
    val label = remember(next) {
        next?.let {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it.triggerTime))
        } ?: "--:--"
    }
    WidgetCard {
        Text(
            text = label,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = if (next != null) "Alarm" else "No alarm",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun MediaWidget(music: IslandContent.Music) {
    WidgetCard {
        Text(
            text = music.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = music.artist.ifBlank { "Now playing" },
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { index ->
                Box(
                    Modifier
                        .padding(end = 4.dp)
                        .size(width = 16.dp, height = (8 + (index % 2) * 7).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.55f))
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (music.playing) "Playing" else "Paused",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 10.sp,
            )
        }
    }
}
