package com.liquidglass.suite.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.BuildConfig
import com.liquidglass.suite.R
import com.liquidglass.suite.update.AppUpdater
import com.liquidglass.suite.update.UpdateState

/**
 * The banner at the top of Settings, like the Mac app's Update button: shows
 * while a new version downloads and once it is ready to install.
 */
@Composable
fun UpdateBanner() {
    if (BuildConfig.PLAY_STORE) return
    val context = LocalContext.current
    val state by AppUpdater.state.collectAsState()
    val show = state is UpdateState.Downloading || state is UpdateState.Ready ||
        (state is UpdateState.Failed && (state as UpdateState.Failed).release != null)

    AnimatedVisibility(
        visible = show,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier
                .padding(bottom = 14.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF1F4E8C), Color(0xFF173A69))))
                .border(0.8.dp, Color.White.copy(alpha = 0.18f), shape)
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(SetUi.Blue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_set_update), null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val current = state
                    val version = when (current) {
                        is UpdateState.Downloading -> current.release.version
                        is UpdateState.Ready -> current.release.version
                        is UpdateState.Failed -> current.release?.version
                        else -> null
                    }
                    Text(
                        text = "Lidox ${version.orEmpty()}",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when (current) {
                            is UpdateState.Downloading -> "Downloading\u2026 ${(current.progress * 100).toInt()}%"
                            is UpdateState.Ready -> "Update ready \u2014 you have ${BuildConfig.VERSION_NAME}"
                            is UpdateState.Failed -> current.message
                            else -> ""
                        },
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 13.5.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                when (state) {
                    is UpdateState.Ready -> BannerButton("Install") { AppUpdater.install(context) }
                    is UpdateState.Failed -> BannerButton("Retry") { AppUpdater.check(context, manual = true) }
                    else -> Unit
                }
            }
            val current = state
            if (current is UpdateState.Downloading) {
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(current.progress.coerceIn(0.02f, 1f)).height(5.dp)
                            .clip(CircleShape).background(Color.White),
                    )
                }
            }
            val notes = when (current) {
                is UpdateState.Ready -> current.release.notes
                is UpdateState.Downloading -> current.release.notes
                else -> ""
            }
            if (notes.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = notes.lines().joinToString("\n") { "\u2022 $it" },
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun BannerButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, color = Color(0xFF0A4FA8), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The "Software Update" row under General: shows the state and checks on tap. */
@Composable
fun SoftwareUpdateRow() {
    if (BuildConfig.PLAY_STORE) return
    val context = LocalContext.current
    val state by AppUpdater.state.collectAsState()
    val current = state
    SetRow(
        title = "Software Update",
        icon = R.drawable.ic_set_update,
        tint = SetUi.Blue,
        subtitle = when (current) {
            UpdateState.Checking -> "Checking for updates\u2026"
            UpdateState.UpToDate -> "Lidox ${BuildConfig.VERSION_NAME} is up to date"
            is UpdateState.Downloading -> "Downloading ${current.release.version}\u2026"
            is UpdateState.Ready -> "Version ${current.release.version} is ready to install"
            is UpdateState.Failed -> current.message
            UpdateState.Idle -> "Checks every time you open the app"
        },
        action = when (current) {
            is UpdateState.Ready -> "Install"
            UpdateState.Checking, is UpdateState.Downloading -> null
            else -> "Check"
        },
        onClick = {
            when (current) {
                is UpdateState.Ready -> AppUpdater.install(context)
                UpdateState.Checking, is UpdateState.Downloading -> Unit
                else -> AppUpdater.check(context, manual = true)
            }
        },
    )
}
