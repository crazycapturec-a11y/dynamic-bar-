package com.liquidglass.suite.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.dynamicbar.DynamicIsland
import com.liquidglass.suite.dynamicbar.IslandContent
import com.liquidglass.suite.dynamicbar.IslandPrefs
import kotlinx.coroutines.delay

private val PhoneWallpaper = Brush.linearGradient(
    listOf(Color(0xFF6FB6E8), Color(0xFF8C7BD8), Color(0xFFE79BB5), Color(0xFFF2C38B)),
)

/** A song for the previews, like the iPhone picture: half way through and playing. */
@Composable
internal fun rememberDemoSong(): IslandContent.Music = remember {
    IslandContent.Music(
        title = "Pepas",
        artist = "Farruko",
        playing = true,
        positionMs = 130_000L,
        durationMs = 285_000L,
        positionUpdatedAt = SystemClock.elapsedRealtime(),
        accent = Color(0xFFF2C94C),
    )
}

/** The width multiplier the real island uses right now (automatic or the Width slider). */
@Composable
internal fun liveWidthScale(): Float {
    val geometry by IslandPrefs.geometry.collectAsState()
    val autoSize by IslandPrefs.autoSize.collectAsState()
    return IslandPrefs.widthScaleFor(geometry, autoSize, LocalConfiguration.current.screenWidthDp)
}

/**
 * The top of this phone's screen, drawn at its real size and shrunk to fit the
 * card: the island in the preview has the same proportions (gap to the
 * screen edges, card size) as the real one.
 */
@Composable
internal fun PhoneTopPreview(
    modifier: Modifier = Modifier,
    screenHeight: Dp = 250.dp,
    island: @Composable () -> Unit,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scale = (maxWidth / screenWidth).coerceIn(0.4f, 1f)
        Box(
            Modifier
                .fillMaxWidth()
                .height(screenHeight * scale)
                .clip(RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier
                    .requiredWidth(screenWidth)
                    .requiredHeight(screenHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .background(PhoneWallpaper),
                contentAlignment = Alignment.TopCenter,
            ) {
                // Status bar either side of the island.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 34.dp, end = 30.dp, top = 17.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("9:41", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .width(25.dp)
                            .height(12.dp)
                            .background(Color.White, RoundedCornerShape(4.dp)),
                    )
                }
                Box(Modifier.padding(top = 9.dp)) { island() }
            }
        }
    }
}

/**
 * Live preview for the island's animation style and speed: a song starts,
 * the island opens into the music card, then folds back and rests. Changing
 * [replay] starts it again.
 */
@Composable
internal fun IslandMotionPreview(replay: Int) {
    val song = rememberDemoSong()
    // 0 resting, 1 song pill, 2 open card, 3 song pill again.
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(replay) {
        step = 0
        delay(500)
        step = 1
        delay(1_100)
        step = 2
        delay(2_400)
        step = 3
        delay(1_100)
        step = 0
    }
    PhoneTopPreview {
        DynamicIsland(
            content = if (step == 0) IslandContent.Idle else song,
            widthScale = liveWidthScale(),
            forceExpanded = step == 2,
        )
    }
}

/** The open music card at its real size on this phone, for the Open island size setting. */
@Composable
internal fun OpenIslandPreview() {
    val song = rememberDemoSong()
    PhoneTopPreview(screenHeight = 230.dp) {
        DynamicIsland(
            content = song,
            widthScale = liveWidthScale(),
            forceExpanded = true,
        )
    }
}
