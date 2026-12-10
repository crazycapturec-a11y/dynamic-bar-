package com.liquidglass.suite.ui

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.lockscreen.Clutter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The step-by-step guide that shows once, the first time Lidox is opened after
 * it was installed, like a login. Finished or skipped, it never comes back,
 * not even after an update. Uninstall and install again and it shows again:
 * its file is kept out of Android's backup (res/xml/backup_rules.xml), so a
 * reinstall cannot bring back the "done" mark.
 *
 * People who already used Lidox before the guide existed (an update, not a new
 * install) never see it.
 */
object Onboarding {

    private const val FILE = "onboarding"
    private const val KEY_STATE = "state"
    private const val PENDING = "pending"
    private const val DONE = "done"

    private var prefs: SharedPreferences? = null
    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        val state = p.getString(KEY_STATE, null) ?: decideFirstTime(app).also {
            p.edit().putString(KEY_STATE, it).commit()
            HelperLog.note(app, "Setup guide: first open, " + if (it == PENDING) "new install, guide shows" else "update, guide skipped")
        }
        _pending.value = state == PENDING
    }

    /** A brand-new install gets the guide; an update from an older Lidox does not. */
    private fun decideFirstTime(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (isNewInstall(info.firstInstallTime, info.lastUpdateTime)) PENDING else DONE
    }.getOrDefault(PENDING)

    /**
     * New install: Android set the install and update times together. They used
     * to be compared for being exactly equal, but newer Android (14+) keeps the
     * first install time per user and writes it a moment apart from the update
     * time, so a fresh install looked like an update and the guide never showed.
     * An update from an older Lidox has days or weeks between the two.
     */
    internal fun isNewInstall(firstInstall: Long, lastUpdate: Long): Boolean =
        kotlin.math.abs(lastUpdate - firstInstall) <= NEW_INSTALL_WINDOW_MS

    private const val NEW_INSTALL_WINDOW_MS = 10 * 60 * 1000L

    fun finish(context: Context) {
        init(context)
        prefs?.edit()?.putString(KEY_STATE, DONE)?.commit()
        _pending.value = false
    }

    /** Test builds: tap the version line 7 times to see the guide again next time. */
    fun showAgain(context: Context) {
        init(context)
        prefs?.edit()?.putString(KEY_STATE, PENDING)?.commit()
        _pending.value = true
    }
}

/** What is already switched on, re-read whenever the user comes back to Lidox. */
internal data class GuideChecks(
    val overlay: Boolean,
    val listener: Boolean,
    val phone: Boolean,
    val post: Boolean,
    val depthHelper: Boolean,
    val switchHelper: Boolean,
    val usage: Boolean,
    val island: Boolean,
)

internal class GuideActions(
    val overlay: () -> Unit,
    val listener: () -> Unit,
    val phone: () -> Unit,
    val post: () -> Unit,
    val depthHelper: () -> Unit,
    val switchHelper: () -> Unit,
    val appInfo: () -> Unit,
    val usage: () -> Unit,
    val island: () -> Unit,
)

private enum class Demo { Tap, Hold, Swipe, Pull, Edges, Events, Game }

private sealed interface Step {
    val title: String

    data class Welcome(override val title: String = "Welcome to Lidox") : Step

    data class Permission(
        override val title: String,
        val text: String,
        val why: List<String>,
        val emoji: String,
        val done: (GuideChecks) -> Boolean,
        val turnOn: (GuideActions) -> Unit,
        val button: String = "Turn on",
        /** Android 13+ blocks Accessibility for apps from outside the Play Store until this is allowed. */
        val restricted: Boolean = false,
    ) : Step

    data class Tip(override val title: String, val text: String, val demo: Demo, val points: List<String> = emptyList()) : Step

    data class Game(override val title: String = "Game Mode") : Step

    data class Style(override val title: String = "Pick your style") : Step

    data class Done(override val title: String = "You're all set") : Step
}

private val Steps: List<Step> = buildList {
    val play = com.liquidglass.suite.BuildConfig.PLAY_STORE
    add(Step.Welcome())
    add(
        Step.Permission(
            "Show over other apps",
            "Lets the island sit on top of every app, right on your camera.",
            listOf("The island over every app", "Banners under the island"),
            "\uD83C\uDFDD\uFE0F",
            { it.overlay },
            { it.overlay() },
        ),
    )
    add(
        Step.Permission(
            "Notification access",
            "Lets the island show your music, messages, timers, trips and deliveries. Nothing leaves your phone.",
            listOf("Music with artwork", "Messages in the island", "Rides, food and flights"),
            "\uD83D\uDD14",
            { it.listener },
            { it.listener() },
        ),
    )
    add(
        Step.Permission(
            "Phone and calls",
            "Shows who is calling, and makes Answer and Decline work from the island.",
            listOf("Caller name and photo", "Answer / Decline in the island", "Call time and mute"),
            "\uD83D\uDCDE",
            { it.phone },
            { it.phone() },
            button = "Allow",
        ),
    )
    add(
        Step.Permission(
            "Lidox notifications",
            "Lets Lidox keep its small \u201cIsland is on\u201d notification, so Android doesn't stop it.",
            if (play) listOf("The island keeps running") else listOf("The island keeps running", "Update messages"),
            "\u2709\uFE0F",
            { it.post },
            { it.post() },
            button = "Allow",
        ),
    )
    add(
        Step.Permission(
            "The helper",
            if (play) {
                "Optional Accessibility helper: keeps the bar steady and touchable above the status bar, and opens Control Centre from the top edge. Android will show a warning; nothing is read inside your apps, and you will review the disclosure before turning it on."
            } else {
                "In Accessibility, turn on \u201cLidox lock screen depth\u201d. It keeps the island steady and touchable, and opens your Control Centre from the top edge. " +
                    "Android will show a warning. That is normal here: the helper reads nothing inside your apps."
            },
            listOf("The island never jumps", "Touch the island over the status bar", "Control Centre and Notification Centre swipes"),
            "\u2728",
            { it.depthHelper },
            { it.depthHelper() },
            restricted = !play,
        ),
    )
    if (!play) {
        add(
            Step.Permission(
                "Switches helper",
                "Turn on \u201cLidox Control Centre switches\u201d too. It presses Samsung's own Wi-Fi, Bluetooth and Mobile data switches for you. " +
                    "Android shows the same warning: it reads only the phone's quick panel, and only after you tap a switch.",
                listOf("Real Wi-Fi, Bluetooth, data and Flight switches", "They change the moment you tap"),
                "\uD83C\uDF9B\uFE0F",
                { it.switchHelper },
                { it.switchHelper() },
                restricted = true,
            ),
        )
        add(
            Step.Permission(
                "Usage access",
                "Lets Lidox see when a game starts and ends, for Game Mode.",
                listOf("Helper off in games", "Back on 5 seconds after you leave"),
                "\uD83C\uDFAE",
                { it.usage },
                { it.usage() },
                button = "Allow",
            ),
        )
    }
    add(
        Step.Permission(
            if (play) "Turn on the Dynamic Bar" else "Turn on the island",
            if (play) "Everything is ready. Switch the Dynamic Bar on." else "Everything is ready. Switch the Dynamic Island on.",
            listOf("Lives on your camera", "Starts again after a restart"),
            "\uD83D\uDE80",
            { it.island },
            { it.island() },
            button = if (play) "Turn on bar" else "Turn on island",
        ),
    )
    add(Step.Tip("Tap the island", "Tap once to open its card: the player, Answer and Decline, the timer, the trip. Tap again to close.", Demo.Tap))
    add(Step.Tip("Long press", "Hold the island to jump into the app behind it, like Music or the call screen.", Demo.Hold))
    add(
        Step.Tip(
            "Two things at once",
            "Music and a timer? The second one waits in a small bubble. Swipe the island sideways, or tap the bubble, to switch.",
            Demo.Swipe,
        ),
    )
    add(Step.Tip("Pull it down", "Pull the island down for Control Centre. Push an open card up to close it.", Demo.Pull))
    add(
        Step.Tip(
            "Swipe from the top",
            "In any app: the right half of the top edge opens Control Centre, the left half opens Notification Centre.",
            Demo.Edges,
        ),
    )
    add(
        Step.Tip(
            "What the island shows",
            "Lidox picks the right look for each moment by itself.",
            Demo.Events,
            listOf(
                "\u26A1 Charging, wireless, On Hold, 100%",
                "\uD83C\uDFB5 Music with artwork and controls",
                "\uD83D\uDCDE Calls with Mute, Speaker, Hold",
                "\u23F1\uFE0F Timers and stopwatch with Pause and X",
                "\uD83E\uDDED Maps, \uD83D\uDE97 rides, \uD83C\uDF54 food, \u2708\uFE0F flights",
                "\uD83D\uDCE4 File sharing, \uD83D\uDCB3 Wallet, \u231A watch, torch",
            ),
        ),
    )
    add(Step.Game())
    add(Step.Style())
    add(Step.Done())
}

/** The one-time guide. [onFinish] marks it done for good. */
@Composable
internal fun OnboardingFlow(readChecks: () -> GuideChecks, actions: GuideActions, onFinish: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var checks by remember { mutableStateOf(readChecks()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) checks = readChecks() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Helpers switched on in Android's settings show up here within a second.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            checks = readChecks()
        }
    }
    val step = Steps[index]
    val next = { if (index < Steps.lastIndex) index++ else onFinish() }
    BackHandler(enabled = index > 0) { index-- }

    // Permission steps move on by themselves once the switch is on (like a login).
    if (step is Step.Permission) {
        val done = step.done(checks)
        var wasOff by remember(index) { mutableStateOf(!done) }
        LaunchedEffect(index, done) {
            if (!done) wasOff = true
            if (done && wasOff) {
                delay(700)
                next()
            }
        }
    }

    val appStyle by IslandPrefs.appStyle.collectAsState()
    LaunchedEffect(appStyle) { SetUi.style = appStyle }

    Box(Modifier.fillMaxSize().background(SetUi.BgBottom)) {
        GraphiteBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Progress and Skip guide.
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProgressBar((index + 1f) / Steps.size, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text(
                    "${index + 1}/${Steps.size}",
                    color = SetUi.Dim,
                    fontSize = 13.sp,
                    fontFamily = SetUi.Font,
                )
                if (step !is Step.Done) {
                    Text(
                        "Skip guide",
                        color = SetUi.Accent3,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = SetUi.Font,
                        modifier = Modifier
                            .clip(SetUi.PillShape)
                            .clickable(onClick = onFinish)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    val forward = targetState > initialState
                    (
                        slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 300f)) { if (forward) it / 2 else -it / 2 } +
                            scaleIn(spring(dampingRatio = 0.75f, stiffness = 280f), initialScale = 0.92f) + fadeIn(tween(260))
                        ) togetherWith (slideOutHorizontally(tween(260)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(180)))
                },
                label = "guideStep",
                modifier = Modifier.weight(1f),
            ) { shown ->
                StepBody(Steps[shown], checks, actions)
            }
            // Main button and Skip.
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp)) {
                when (step) {
                    is Step.Welcome -> GlowButton("Get started") { next() }
                    is Step.Permission -> {
                        val done = step.done(checks)
                        GlowButton(if (done) "Next" else step.button) { if (done) next() else step.turnOn(actions) }
                    }
                    is Step.Done -> GlowButton("Start using Lidox") { onFinish() }
                    else -> GlowButton("Next") { next() }
                }
                if (step !is Step.Done && step !is Step.Welcome) {
                    Text(
                        "Skip",
                        color = SetUi.Dim,
                        fontSize = 15.sp,
                        fontFamily = SetUi.Font,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .clip(SetUi.PillShape)
                            .clickable { next() }
                            .padding(vertical = 10.dp),
                    )
                } else {
                    Spacer(Modifier.height(44.dp))
                }
            }
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float, modifier: Modifier) {
    val shown by animateFloatAsState(fraction, spring(dampingRatio = 0.8f, stiffness = 200f), label = "progress")
    Box(modifier.height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))) {
        Box(
            Modifier
                .fillMaxWidth(shown)
                .height(6.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(SetUi.Accent, SetUi.Accent2))),
        )
    }
}

@Composable
private fun StepBody(step: Step, checks: GuideChecks, actions: GuideActions) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (step) {
            is Step.Welcome -> WelcomeBody()
            is Step.Permission -> PermissionBody(step, step.done(checks), actions)
            is Step.Tip -> TipBody(step)
            is Step.Game -> GameBody()
            is Step.Style -> StyleBody()
            is Step.Done -> DoneBody()
        }
    }
}

@Composable
private fun Headline(title: String, text: String) {
    Text(
        title,
        color = SetUi.Text,
        fontSize = 30.sp,
        lineHeight = 35.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = SetUi.Font,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(10.dp))
    Text(text, color = SetUi.Dim, fontSize = 16.sp, lineHeight = 22.sp, fontFamily = SetUi.Font, textAlign = TextAlign.Center)
}

@Composable
private fun WelcomeBody() {
    Spacer(Modifier.height(30.dp))
    StatusOrb(on = true, size = 150.dp)
    Spacer(Modifier.height(34.dp))
    Headline(
        "Welcome to Lidox",
        if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
            "Your phone gets a liquid-glass Dynamic Bar, Control Centre, custom lock screen, and home launcher. This short guide sets everything up and shows you how it works."
        } else {
            "Your phone gets the iPhone's Dynamic Island, Control Centre, lock screen and home screen. This short guide sets everything up and shows you how it works."
        },
    )
    Spacer(Modifier.height(22.dp))
    DemoStage(Demo.Events)
}

@Composable
private fun PermissionBody(step: Step.Permission, done: Boolean, actions: GuideActions) {
    Spacer(Modifier.height(26.dp))
    val pop by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "tick")
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(112.dp)
                .shadow(30.dp, CircleShape, ambientColor = SetUi.Accent, spotColor = SetUi.Accent2)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(SetUi.Accent.copy(alpha = 0.45f), SetUi.Accent2.copy(alpha = 0.4f))))
                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(step.emoji, fontSize = 50.sp) }
        if (pop > 0.01f) {
            Box(
                Modifier
                    .offset(x = 40.dp, y = 40.dp)
                    .size(38.dp)
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                    }
                    .clip(CircleShape)
                    .background(SetUi.Green),
                contentAlignment = Alignment.Center,
            ) { Text("\u2713", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        }
    }
    Spacer(Modifier.height(26.dp))
    Headline(step.title, step.text)
    Spacer(Modifier.height(20.dp))
    Column(Modifier.fillMaxWidth().setCard(SetUi.CardShape).padding(16.dp)) {
        step.why.forEach { line ->
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(SetUi.Accent3))
                Spacer(Modifier.width(12.dp))
                Text(line, color = SetUi.Text, fontSize = 15.sp, fontFamily = SetUi.Font)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Text(
        if (done) "On \u2713  Moving on\u2026" else "Tap the button, switch it on, then come back. The guide moves on by itself.",
        color = if (done) SetUi.Green else SetUi.Dim,
        fontSize = 13.5.sp,
        fontFamily = SetUi.Font,
        textAlign = TextAlign.Center,
    )
    if (step.restricted && !done && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .setCard(SetUi.CardShape)
                .clickable { actions.appInfo() }
                .padding(14.dp),
        ) {
            Text("Switch is grey?", color = SetUi.Orange, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = SetUi.Font)
            Spacer(Modifier.height(4.dp))
            Text(
                "Android blocks it for apps not from the Play Store. Tap here \u2192 \u22EE (top right) \u2192 Allow restricted settings, then try again.",
                color = SetUi.Dim,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontFamily = SetUi.Font,
            )
        }
    }
}

@Composable
private fun TipBody(step: Step.Tip) {
    Spacer(Modifier.height(20.dp))
    DemoStage(step.demo)
    Spacer(Modifier.height(26.dp))
    Headline(step.title, step.text)
    if (step.points.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().setCard(SetUi.CardShape).padding(16.dp)) {
            step.points.forEach { Text(it, color = SetUi.Text, fontSize = 15.sp, fontFamily = SetUi.Font, modifier = Modifier.padding(vertical = 5.dp)) }
        }
    }
}

@Composable
private fun GameBody() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Spacer(Modifier.height(20.dp))
    DemoStage(Demo.Game)
    Spacer(Modifier.height(24.dp))
    Headline(
        "Game Mode",
        if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
            "When a game starts, Lidox pauses top-edge gestures so nothing gets in the way while you play. 5 seconds after you leave the game, it resumes automatically."
        } else {
            "When a game starts, the Lidox helpers turn off so games don't complain and nothing slows them down. 5 seconds after you leave the game, they come back by themselves."
        },
    )
    if (!com.liquidglass.suite.BuildConfig.PLAY_STORE) {
        Spacer(Modifier.height(18.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(SetUi.CardShape)
                .background(Brush.linearGradient(listOf(SetUi.Orange.copy(alpha = 0.18f), SetUi.Red.copy(alpha = 0.08f))))
                .border(1.dp, SetUi.Orange.copy(alpha = 0.55f), SetUi.CardShape)
                .padding(16.dp),
        ) {
            Text("\u26A0\uFE0F  One-time PC setup", color = SetUi.Orange, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = SetUi.Font)
            Spacer(Modifier.height(6.dp))
            Text(
                "Android lets an app switch its helper off, but not back on, unless you give it a permission once from a computer. Without it, the helpers only pause in games, and a game that checks for Accessibility apps may still see them.",
                color = SetUi.Text.copy(alpha = 0.9f),
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontFamily = SetUi.Font,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "1. Developer options \u2192 USB debugging on\n2. Connect to a PC with adb\n3. Run this command:",
                color = SetUi.Dim,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                fontFamily = SetUi.Font,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                Clutter.adbCommand(context),
                color = SetUi.Accent3,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable {
                        clipboard.setText(AnnotatedString(Clutter.adbCommand(context)))
                        Toast.makeText(context, "Command copied", Toast.LENGTH_SHORT).show()
                    }
                    .padding(10.dp),
            )
            Text("Tap the command to copy it. You can do this later: Settings \u2192 Game Mode.", color = SetUi.Dim, fontSize = 12.5.sp, fontFamily = SetUi.Font, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun StyleBody() {
    val appStyle by IslandPrefs.appStyle.collectAsState()
    Spacer(Modifier.height(30.dp))
    StatusOrb(on = true, size = 120.dp)
    Spacer(Modifier.height(28.dp))
    Headline("Pick your style", "Changes the whole Lidox app and the glow round the open island. You can change it later on the main page.")
    Spacer(Modifier.height(22.dp))
    SegmentedCard(AppStyle.labels, appStyle.coerceIn(0, AppStyle.labels.size - 1)) { IslandPrefs.setAppStyle(it) }
    Spacer(Modifier.height(10.dp))
    Text(
        when (appStyle) {
            AppStyle.AURORA -> "Aurora: green, pink and teal light."
            AppStyle.HUD -> "HUD: a sci-fi screen with a grid and a terminal font."
            else -> "Neon: deep blue and purple, like the Lidox icon."
        },
        color = SetUi.Dim,
        fontSize = 14.sp,
        fontFamily = SetUi.Font,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun DoneBody() {
    Spacer(Modifier.height(40.dp))
    val pop = remember { androidx.compose.animation.core.Animatable(0.3f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 220f)) }
    Box(
        Modifier
            .size(140.dp)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            .shadow(40.dp, CircleShape, ambientColor = SetUi.Green, spotColor = SetUi.Green)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(SetUi.Green, SetUi.Teal))),
        contentAlignment = Alignment.Center,
    ) { Text("\u2713", color = Color.White, fontSize = 70.sp, fontWeight = FontWeight.Bold) }
    Spacer(Modifier.height(34.dp))
    Headline(
        "You're all set",
        "Enjoy your new island. Anything you skipped can be turned on later in Settings \u2192 Permissions. This guide won't show again.",
    )
}

/* ------------------------------------------------------------------ */
/* Moving pictures                                                     */
/* ------------------------------------------------------------------ */

/** A little phone top with the island acting out [demo]. */
@Composable
private fun DemoStage(demo: Demo) {
    val loop = rememberInfiniteTransition(label = "demo")
    val t by loop.animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(if (demo == Demo.Game) 4_000 else 3_200, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )
    val wave by loop.animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "wave",
    )
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(SetUi.CardShape)
            .background(Brush.verticalGradient(listOf(SetUi.Accent.copy(alpha = 0.18f), Color(0xFF060816))))
            .border(1.dp, SetUi.Rim, SetUi.CardShape),
    ) {
        val stageW = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val top = 16.dp.toPx()
            fun phase(a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
            fun ease(x: Float) = x * x * (3 - 2 * x)
            val pillW = 150.dp.toPx()
            val pillH = 32.dp.toPx()
            var w = pillW
            var h = pillH
            var dx = 0f
            var finger: Offset? = null
            var fingerAlpha = 0f
            when (demo) {
                Demo.Tap -> {
                    val open = ease(phase(0.25f, 0.4f)) - ease(phase(0.75f, 0.9f))
                    w = pillW + (size.width - 40.dp.toPx() - pillW) * open
                    h = pillH + 70.dp.toPx() * open
                    finger = Offset(cx, top + pillH / 2)
                    fingerAlpha = if (t in 0.12f..0.3f) 1f - kotlin.math.abs(t - 0.21f) / 0.09f else 0f
                }
                Demo.Hold -> {
                    val press = ease(phase(0.2f, 0.4f)) - ease(phase(0.55f, 0.65f))
                    w = pillW * (1f + 0.08f * press)
                    h = pillH * (1f + 0.08f * press)
                    finger = Offset(cx, top + pillH / 2)
                    fingerAlpha = if (t in 0.15f..0.62f) 1f else 0f
                    val app = ease(phase(0.6f, 0.75f)) - ease(phase(0.92f, 1f))
                    if (app > 0f) {
                        drawRoundRect(
                            Brush.verticalGradient(listOf(Color(0xFF1B6DFF), Color(0xFF0A2A7A))),
                            topLeft = Offset(cx - size.width * 0.4f * app, size.height / 2 - size.height * 0.45f * app),
                            size = Size(size.width * 0.8f * app, size.height * 0.9f * app),
                            cornerRadius = CornerRadius(24.dp.toPx()),
                            alpha = app,
                        )
                    }
                }
                Demo.Swipe -> {
                    val f = phase(0.15f, 0.42f)
                    dx = -14.dp.toPx() * (ease(phase(0.15f, 0.3f)) - ease(phase(0.3f, 0.5f)))
                    finger = Offset(cx + 40.dp.toPx() - 90.dp.toPx() * f, top + pillH / 2)
                    fingerAlpha = if (t in 0.12f..0.45f) 1f else 0f
                    // The bubble beside the island.
                    drawCircle(Color.Black, pillH / 2, Offset(cx + pillW / 2 + 8.dp.toPx() + pillH / 2, top + pillH / 2))
                    drawCircle(SetUi.Orange, 6.dp.toPx(), Offset(cx + pillW / 2 + 8.dp.toPx() + pillH / 2, top + pillH / 2))
                }
                Demo.Pull -> {
                    val pull = ease(phase(0.12f, 0.4f)) * (1f - ease(phase(0.4f, 0.5f)))
                    h = pillH + 22.dp.toPx() * pull
                    finger = Offset(cx, top + pillH / 2 + 46.dp.toPx() * phase(0.12f, 0.4f))
                    fingerAlpha = if (t in 0.1f..0.45f) 1f else 0f
                    val cc = ease(phase(0.45f, 0.58f)) - ease(phase(0.88f, 1f))
                    if (cc > 0f) {
                        drawRect(Color(0xFF0A0E28), alpha = 0.75f * cc)
                        val tile = 34.dp.toPx()
                        val gap = 8.dp.toPx()
                        val startX = cx - (tile * 4 + gap * 3) / 2
                        for (i in 0 until 8) {
                            val col = i % 4
                            val row = i / 4
                            drawRoundRect(
                                if (i == 0 || i == 2) SetUi.Accent else Color.White.copy(alpha = 0.14f),
                                topLeft = Offset(startX + col * (tile + gap), 60.dp.toPx() + row * (tile + gap)),
                                size = Size(tile, tile),
                                cornerRadius = CornerRadius(10.dp.toPx()),
                                alpha = cc,
                            )
                        }
                    }
                }
                Demo.Edges -> {
                    val right = t < 0.5f
                    val local = if (right) t / 0.5f else (t - 0.5f) / 0.5f
                    val x = if (right) size.width * 0.78f else size.width * 0.22f
                    finger = Offset(x, 6.dp.toPx() + 70.dp.toPx() * ease((local / 0.6f).coerceIn(0f, 1f)))
                    fingerAlpha = if (local < 0.65f) 1f else 0f
                    val shade = ease(((local - 0.45f) / 0.25f).coerceIn(0f, 1f)) * (1f - ease(((local - 0.85f) / 0.15f).coerceIn(0f, 1f)))
                    drawRect(
                        if (right) SetUi.Accent else SetUi.Accent2,
                        topLeft = Offset(if (right) size.width / 2 else 0f, 0f),
                        size = Size(size.width / 2, size.height * shade),
                        alpha = 0.35f * shade,
                    )
                }
                Demo.Events -> {
                    w = pillW + 70.dp.toPx()
                }
                Demo.Game -> {
                    w = pillW
                }
            }
            val left = cx - w / 2 + dx
            drawRoundRect(
                SetUi.Accent,
                topLeft = Offset(left - 2.dp.toPx(), top - 2.dp.toPx()),
                size = Size(w + 4.dp.toPx(), h + 4.dp.toPx()),
                cornerRadius = CornerRadius(minOf(h / 2, 30.dp.toPx()) + 2.dp.toPx()),
                alpha = 0.25f,
            )
            drawRoundRect(
                Color.Black,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(minOf(h / 2, 30.dp.toPx())),
            )
            // A waveform on the right of the island (music).
            if (demo != Demo.Game && h < pillH * 1.5f) {
                for (i in 0 until 4) {
                    val k = ((wave + i * 0.22f) % 1f)
                    val bh = (5.dp.toPx() + 10.dp.toPx() * kotlin.math.sin(k * Math.PI).toFloat())
                    drawRoundRect(
                        SetUi.Green,
                        topLeft = Offset(left + w - 16.dp.toPx() - i * 5.dp.toPx(), top + h / 2 - bh / 2),
                        size = Size(3.dp.toPx(), bh),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
                drawRoundRect(
                    Brush.linearGradient(listOf(SetUi.Accent2, SetUi.Accent)),
                    topLeft = Offset(left + 8.dp.toPx(), top + h / 2 - 9.dp.toPx()),
                    size = Size(18.dp.toPx(), 18.dp.toPx()),
                    cornerRadius = CornerRadius(5.dp.toPx()),
                )
            }
            finger?.let {
                if (fingerAlpha > 0f) {
                    drawCircle(Color.White.copy(alpha = 0.18f * fingerAlpha), 20.dp.toPx(), it)
                    drawCircle(Color.White.copy(alpha = 0.8f * fingerAlpha), 12.dp.toPx(), it)
                }
            }
        }
        if (demo == Demo.Game) {
            val off = t < 0.5f
            Text("\uD83C\uDFAE", fontSize = 46.sp, modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = if (off) 1f else 0.3f })
            Text(
                if (off) "Helper OFF \u00b7 game in front" else "Back ON after 5 s",
                color = if (off) Color(0xFFFF8A80) else Color(0xFF7DFFA0),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = SetUi.Font,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .clip(CircleShape)
                    .background((if (off) SetUi.Red else SetUi.Green).copy(alpha = 0.18f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        if (demo == Demo.Events) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).width(stageW - 30.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                listOf("\u26A1", "\uD83C\uDFB5", "\uD83D\uDCDE", "\u23F1\uFE0F", "\uD83E\uDDED", "\uD83D\uDE97", "\u2708\uFE0F").forEachIndexed { i, e ->
                    val lift = kotlin.math.sin(((t * 7f - i) % 7f / 7f) * Math.PI * 2).toFloat()
                    Text(e, fontSize = 22.sp, modifier = Modifier.offset(y = (-6 * maxOf(lift, 0f)).dp))
                }
            }
        }
    }
}
