package com.liquidglass.suite.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liquidglass.suite.dynamicbar.BarState
import com.liquidglass.suite.dynamicbar.DynamicBarController
import com.liquidglass.suite.dynamicbar.DynamicBarService
import com.liquidglass.suite.dynamicbar.DynamicIsland

@Composable
fun LiquidGlassApp() {
    val context = LocalContext.current
    val barState by DynamicBarController.state.collectAsState()
    val running by DynamicBarService.running.collectAsState()

    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        canOverlay = Settings.canDrawOverlays(context)
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canOverlay = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun askOverlayPermission() {
        runCatching {
            overlayPermissionLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
            )
        }
    }

    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Glass.Background)
    ) {
        LiquidBackground(Modifier.fillMaxSize())

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            BrandRow()
            Spacer(Modifier.height(26.dp))

            Text(
                text = "Dynamic\nIsland",
                color = Glass.Text,
                fontSize = 40.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.4).sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "A live dynamic bar that floats over every app, wrapped in real liquid glass.",
                color = Glass.TextDim,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )

            Spacer(Modifier.height(24.dp))
            PreviewCard(barState)

            Spacer(Modifier.height(14.dp))
            StateCard(barState)

            Spacer(Modifier.height(14.dp))
            OverlayCard(
                canOverlay = canOverlay,
                running = running,
                onStart = {
                    askNotificationPermission()
                    DynamicBarService.start(context)
                },
                onStop = { DynamicBarService.stop(context) },
                onGrant = { askOverlayPermission() },
            )

            Spacer(Modifier.height(14.dp))
            GlassLabCard()

            Spacer(Modifier.height(26.dp))
            Text(
                text = "Jetpack Compose · Android 8.0+ · no root",
                color = Glass.TextDim,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun BrandRow() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(Glass.Mint)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "LIQUID GLASS SUITE",
            color = Color80,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.8.sp,
        )
        Spacer(Modifier.weight(1f))
        Text("v1.0", color = Glass.TextDim, fontSize = 11.sp)
    }
}

private val Color80 = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f)

@Composable
private fun PreviewCard(state: BarState) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("DYNAMIC BAR")
            Spacer(Modifier.weight(1f))
            Text("tap to expand", color = Glass.TextDim, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DynamicIsland(state = state)
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = stateHint(state),
            color = Glass.TextDim,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StateCard(state: BarState) {
    val index = when (state) {
        BarState.Idle -> 0
        is BarState.Music -> 1
        is BarState.Timer -> 2
        is BarState.Call -> 3
        is BarState.Charging -> 4
    }
    val labels = listOf("Idle", "Music", "Timer", "Call", "Charge")

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("LIVE STATE")
            Spacer(Modifier.weight(1f))
            Text("shared with the overlay", color = Glass.TextDim, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            labels.forEachIndexed { i, label ->
                GlassChip(
                    text = label,
                    selected = i == index,
                    onClick = {
                        when (i) {
                            0 -> DynamicBarController.idle()
                            1 -> DynamicBarController.demoMusic()
                            2 -> DynamicBarController.demoTimer()
                            3 -> DynamicBarController.demoCall()
                            else -> DynamicBarController.demoCharging()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun OverlayCard(
    canOverlay: Boolean,
    running: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onGrant: () -> Unit,
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Show over other apps",
                    color = Glass.Text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (canOverlay) {
                        if (running) "Running. Tap the pill anywhere to expand it." else "Permission granted — launch it below."
                    } else {
                        "Grant “display over other apps” so the bar can float system-wide."
                    },
                    color = Glass.TextDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }
            Spacer(Modifier.width(14.dp))
            GlassSwitch(
                checked = running && canOverlay,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        if (canOverlay) onStart() else onGrant()
                    } else {
                        onStop()
                    }
                },
            )
        }

        Spacer(Modifier.height(16.dp))

        when {
            !canOverlay -> GlassButton("Grant overlay permission", onClick = onGrant, modifier = Modifier.fillMaxWidth())
            running -> GlassButton("Stop dynamic bar", onClick = onStop, modifier = Modifier.fillMaxWidth(), primary = false)
            else -> GlassButton("Launch dynamic bar", onClick = onStart, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun GlassLabCard() {
    var blur by remember { mutableFloatStateOf(0.62f) }
    var refraction by remember { mutableFloatStateOf(0.38f) }

    GlassCard {
        SectionLabel("LIQUID GLASS")
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Layered translucency, a refracting rim and a specular top highlight — drawn in Compose, so it looks the same on every phone.",
            color = Glass.TextDim,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(16.dp))
        LiquidSlider(
            value = blur,
            onValueChange = { blur = it },
            label = "Backdrop blur",
            accent = Glass.Cyan,
        )
        Spacer(Modifier.height(10.dp))
        LiquidSlider(
            value = refraction,
            onValueChange = { refraction = it },
            label = "Edge refraction",
            accent = Glass.Violet,
        )
        Spacer(Modifier.height(16.dp))
        GlassDivider()
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassPill("Specular")
            GlassPill("Rim light")
            GlassPill("Refraction")
        }
    }
}

private fun stateHint(state: BarState): String = when (state) {
    BarState.Idle -> "The idle pill. Tap it to watch it spring open."
    is BarState.Music -> "Now playing: live waveform, progress and transport controls."
    is BarState.Timer -> "Countdown ring with live minutes and seconds inside the pill."
    is BarState.Call -> "Incoming call with a pulsing indicator and accept / decline."
    is BarState.Charging -> "Charging state with the live battery percentage."
}
