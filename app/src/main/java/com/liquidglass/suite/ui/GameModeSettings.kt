package com.liquidglass.suite.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.GameMode
import com.liquidglass.suite.lockscreen.Clutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings → Game Mode: the helpers get out of the way while a game is in
 * front and come back 5 seconds after it. Real off / on needs the one-time PC
 * permission and Usage access; without them it pauses instead.
 */
@Composable
internal fun GameModePage() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val enabled by GameMode.enabled.collectAsState()
    val toasts by GameMode.toasts.collectAsState()
    val added by GameMode.added.collectAsState()
    val removed by GameMode.removed.collectAsState()
    val state by GameMode.state.collectAsState()

    // Re-read the two permissions every time the user comes back from Android's settings.
    var resumes by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumes++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val usage = remember(resumes) { GameMode.hasUsageAccess(context) }
    val secure = remember(resumes) { HelperRepair.possible(context) }

    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(added, removed) {
        apps = withContext(Dispatchers.Default) { GameMode.launchableApps(context) }
    }

    ToggleRow(
        "Game Mode",
        enabled,
        { GameMode.setEnabled(context, it) },
        subtitle = if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
            "Top-edge gestures pause automatically while a game is open, and resume 5 seconds after you leave it."
        } else {
            "Lidox helpers turn off while a game is in front, and back on 5 seconds after you leave it. The island keeps working."
        },
        icon = R.drawable.ic_cc_bolt,
        tint = SetUi.Red,
    )
    RowGap()
    SetRow(
        "Right now",
        value = when (state) {
            GameMode.State.Off -> "Helpers off"
            GameMode.State.Paused -> if (com.liquidglass.suite.BuildConfig.PLAY_STORE) "Paused in game" else "Helpers paused"
            GameMode.State.Idle -> if (!enabled) "Off" else "Waiting for a game"
        },
    )

    if (!com.liquidglass.suite.BuildConfig.PLAY_STORE) {
        SectionHeader("How it turns off")
        SetRow(
            if (usage && secure) "Real OFF / ON" else "Pause only",
            subtitle = if (usage && secure) {
                "The helpers are really switched off in Android's list, so games can't see them, and switched back on after."
            } else {
                "Without the two permissions below, the helpers stay on in Android's settings but do nothing in games. A game that checks for Accessibility apps may still see them."
            },
            icon = R.drawable.ic_set_shield,
            tint = if (usage && secure) SetUi.Green else SetUi.Orange,
        )
        RowGap()
        SetRow(
            "Usage access",
            subtitle = "Lets Lidox see which app is in front, also while the helpers are off.",
            value = if (usage) "Allowed" else null,
            action = if (usage) null else "Allow",
            onClick = { GameMode.openUsageAccess(context) },
        )
        RowGap()
        SetRow(
            "PC permission (one time)",
            subtitle = if (secure) {
                "Given. Lidox can switch its helpers back on by itself."
            } else {
                "Android only lets an app switch its helper back on with a permission given once from a computer. Tap to copy the command, then see Guide \u2192 Game Mode."
            },
            value = if (secure) "Given" else null,
            action = if (secure) null else "Copy",
            onClick = if (secure) {
                null
            } else {
                {
                    clipboard.setText(AnnotatedString(Clutter.adbCommand(context)))
                    Toast.makeText(context, "Command copied", Toast.LENGTH_SHORT).show()
                }
            },
        )
        if (!secure) {
            Footnote(
                "Steps: Developer options \u2192 USB debugging on \u2192 connect to a PC \u2192 run: " + Clutter.adbCommand(context)
            )
        }
        RowGap()
    } else {
        Spacer(Modifier.height(12.dp))
    }
    ToggleRow("Show a message", toasts, { GameMode.setToasts(context, it) }, subtitle = "\u201cHelper off\u201d and \u201cback on\u201d")

    SectionHeader("Games")
    val gameApps = apps.filter { GameMode.isGame(context, it.first) }
    if (apps.isEmpty()) {
        Footnote("Looking for games\u2026")
    } else if (gameApps.isEmpty()) {
        Footnote("No games found. Add one from the list below.")
    }
    gameApps.forEachIndexed { index, (pkg, label) ->
        if (index > 0) RowGap()
        ToggleRow(
            label,
            true,
            { GameMode.setGame(context, pkg, it) },
            subtitle = if (pkg in added) "Added by you" else "Found automatically (Play Store: Game)",
        )
    }
    Footnote("Turn one off if it isn't a game. Every app marked as a game on the Play Store is found automatically.")

    SectionHeader("Add a game")
    val others = apps.filterNot { GameMode.isGame(context, it.first) }
    val shown = if (showAll) others else others.take(8)
    shown.forEachIndexed { index, (pkg, label) ->
        if (index > 0) RowGap()
        ToggleRow(label, false, { GameMode.setGame(context, pkg, it) })
    }
    if (others.size > 8) {
        RowGap()
        SetRow(if (showAll) "Show fewer" else "Show all ${others.size} apps", onClick = { showAll = !showAll })
    }
    Spacer(Modifier.height(12.dp))
}
