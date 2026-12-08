package com.liquidglass.suite.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.AppHideWatch
import com.liquidglass.suite.dynamicbar.GameMode
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.lockscreen.DepthCaptureService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings -> Dynamic Island -> Hide in apps: lets the island automatically
 * tuck away while the camera is active or inside chosen fullscreen apps
 * (YouTube, Netflix, games, camera, etc.).
 */
@Composable
internal fun HideInAppsPage() {
    val context = LocalContext.current
    val hideInCamera by IslandPrefs.hideInCamera.collectAsState()
    val hiddenApps by IslandPrefs.hiddenApps.collectAsState()
    val hiddenNow by AppHideWatch.hidden.collectAsState()
    val helperOn = remember(hiddenNow) { DepthCaptureService.isEnabled(context) }

    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.Default) { GameMode.launchableApps(context) }
    }

    ToggleRow(
        "Hide while camera is open",
        hideInCamera,
        { IslandPrefs.setHideInCamera(it) },
        subtitle = "Automatically hides the island whenever the phone camera is active (except when only the flashlight is on).",
        icon = R.drawable.ic_cc_camera,
        tint = SetUi.Indigo,
    )
    RowGap()
    SetRow(
        "Right now",
        value = if (hiddenNow) "Hidden" else "Visible",
    )

    if (!helperOn) {
        SectionHeader("Foreground detection")
        SetRow(
            "Turn on the accessibility helper",
            subtitle = "Helps detect fullscreen video and chosen apps immediately when you switch into them.",
            action = "Turn on",
            onClick = { DepthCaptureService.openSettings(context) },
        )
    }

    val chosen = apps.filter { it.first in hiddenApps }
    SectionHeader("Hidden apps")
    if (chosen.isEmpty()) {
        Footnote("No apps chosen yet. Pick video players, readers or games below so the island hides while you use them.")
    } else {
        chosen.forEachIndexed { index, (pkg, label) ->
            if (index > 0) RowGap()
            ToggleRow(label, true, { IslandPrefs.setHiddenApp(pkg, it) })
        }
    }

    SectionHeader("Add an app")
    val others = apps.filterNot { it.first in hiddenApps }
    val shown = if (showAll) others else others.take(10)
    shown.forEachIndexed { index, (pkg, label) ->
        if (index > 0) RowGap()
        ToggleRow(label, false, { IslandPrefs.setHiddenApp(pkg, it) })
    }
    if (others.size > 10) {
        RowGap()
        SetRow(if (showAll) "Show fewer" else "Show all ${others.size} apps", onClick = { showAll = !showAll })
    }
    Spacer(Modifier.height(12.dp))
}
