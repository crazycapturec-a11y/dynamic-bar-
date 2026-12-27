package com.liquidglass.suite.dynamicbar

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.liquidglass.suite.dynamicbar.sources.AudioRoute
import com.liquidglass.suite.dynamicbar.sources.BatteryRules
import com.liquidglass.suite.dynamicbar.sources.NoticeAction
import com.liquidglass.suite.dynamicbar.sources.NotificationRelay
import com.liquidglass.suite.lockscreen.NoticeActions
import com.liquidglass.suite.ui.AppFont
import com.liquidglass.suite.ui.AccessibleIconButton
import com.liquidglass.suite.ui.AccessibleTextButton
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.ui.TabularDigits
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.liquidglass.suite.ui.motionBlur
import com.liquidglass.suite.ui.renderEffectSupported

// iPhone 15/16/17 Pro: the resting island is 126 x 37 pt on a 393 pt screen.
private val RestingWidth = IslandSizing.RESTING_WIDTH_DP.dp
private val RestingHeight = IslandSizing.RESTING_HEIGHT_DP.dp
private val WideHeight = 44.dp
private val CameraGap = 34.dp
private val BubbleGap = 7.dp

/** iOS island springs: (2 pi / 0.5 s)^2 opening, (2 pi / 0.4 s)^2 closing. */
private const val IOS_OPEN_STIFFNESS = 158f
private const val IOS_CLOSE_STIFFNESS = 247f
private val PrivacyDotRoom = 14.dp
private val PrivacyDotSize = 6.dp
internal val PrivacyCamera = Color(0xFF30D158)
internal val PrivacyMic = Color(0xFFFF9F0A)

/** Room around the island inside the overlay window for the shadow, shake and spring overshoot. */
private val EdgeRoom = 10.dp
private val PureBlack = Color(0xFF000000)
private val MutedWhite = Color(0xFFB9BEC9)

private val Green = Color(0xFF30D158)
private val Red = Color(0xFFFF453A)

/**
 * How the island is presenting right now, from smallest to largest. The order
 * matters: moving up the list "opens", moving down "closes".
 */
private enum class Presentation { Resting, Lock, Compact, WideAlert, FaceId, Auth, CardAlert, Expanded }

/** Snapshot of what the body draws, so a leaving body keeps drawing its own content. */
private data class BodyState(
    val presentation: Presentation,
    val content: IslandContent,
    val badge: LockBadge,
    val width: Dp,
    val height: Dp,
    /** The Face ID square's state while [presentation] is [Presentation.Auth]. */
    val auth: AuthState? = null,
)

/** Identifies one notification layout so an old measurement cannot resize a new card. */
private data class NoticeMeasureKey(
    val content: IslandContent.Notice,
    val presentation: Presentation,
    val replyOpen: Boolean,
    val width: Dp,
    val actions: List<NoticeAction>,
)

/** Same key = same body, updated in place; a new key = blur / scale transition. */
private fun bodyKey(state: BodyState): String = state.presentation.name + "|" + when (state.presentation) {
    Presentation.Resting, Presentation.Lock, Presentation.FaceId, Presentation.Auth -> ""
    else -> activityKey(state.content)
}

/** Activities whose long press opens an app; a tap always opens the card. */
private fun opensApp(content: IslandContent): Boolean = when (content) {
    is IslandContent.Music, is IslandContent.Call, is IslandContent.Notice, is IslandContent.Live -> true
    else -> false
}

/** A concise TalkBack description for the whole island, including its current activity. */
private fun islandDescription(content: IslandContent): String = when (content) {
    IslandContent.Idle -> "Dynamic Island. Tap to open quick actions."
    is IslandContent.Music -> "Music. ${content.title}${content.artist.takeIf { it.isNotBlank() }?.let { " by $it" }.orEmpty()}"
    is IslandContent.Call -> "Call. ${content.name}. Tap to open call controls."
    is IslandContent.Charging -> "Battery ${content.percent} percent${if (content.fast) ", fast charging" else ""}."
    is IslandContent.Timer -> "Timer. ${formatTime(content.endsAt - SystemClock.elapsedRealtime())} remaining."
    is IslandContent.Stopwatch -> "Stopwatch. ${if (content.running) "Running" else "Paused"}."
    is IslandContent.Notice -> listOfNotNull(
        content.app + " notification",
        content.title.takeIf { it.isNotBlank() },
        content.body.takeIf { it.isNotBlank() },
    ).joinToString(". ")
    is IslandContent.Status -> "${content.title}. ${content.detail}"
    is IslandContent.Live -> "${content.app}. ${content.title}. ${content.detail}"
}

private fun activityKey(content: IslandContent): String = when (content) {
    IslandContent.Idle -> "idle"
    is IslandContent.Music -> "music"
    is IslandContent.Call -> "call"
    is IslandContent.Charging -> "charging"
    is IslandContent.Timer -> "timer"
    is IslandContent.Stopwatch -> "stopwatch"
    is IslandContent.Notice -> "notice:" + (content.key ?: content.title)
    is IslandContent.Status -> if (content.kind == StatusKind.Volume || content.kind == StatusKind.Brightness) {
        "status:${content.kind.name}"
    } else {
        "status:${content.kind.name}:${content.title}"
    }
    is IslandContent.Live -> "live:" + content.key
}

/** [activityKey] without the per-notification part: music stays music, a notice stays a notice. */
private fun kindKey(content: IslandContent): String = when (content) {
    IslandContent.Idle -> "idle"
    is IslandContent.Music -> "music"
    is IslandContent.Call -> "call"
    is IslandContent.Charging -> "charging"
    is IslandContent.Timer -> "timer"
    is IslandContent.Stopwatch -> "stopwatch"
    is IslandContent.Notice -> "notice"
    is IslandContent.Status -> "status:${content.kind.name}"
    is IslandContent.Live -> "live:${content.kind.name}"
}

/**
 * [want] has to last [quietMs] before the island believes it, so a one-frame
 * flicker cannot hide it. Coming back is immediate: the island never lags a
 * real live activity.
 */
@Composable
private fun rememberSteadyHidden(want: Boolean, quietMs: Long = SteadyHidden.QUIET_MS): Boolean {
    var hidden by remember { mutableStateOf(want) }
    LaunchedEffect(want) {
        if (want) {
            kotlinx.coroutines.delay(quietMs)
            hidden = true
        } else {
            hidden = false
        }
    }
    return hidden
}

/**
 * The island. At rest it is a pure black capsule over the camera. Live
 * activities split into a leading and a trailing part either side of the
 * camera; system events pop it open on their own for a moment; a tap or a pull
 * down springs it open into a card; a second activity splits off as a bubble.
 *
 * Every change is a spring on width and height with content that blurs and
 * scales in and out, modelled on the iOS Dynamic Island.
 */
@OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class)
@Composable
fun DynamicIsland(
    content: IslandContent,
    modifier: Modifier = Modifier,
    widthScale: Float = 1f,
    onAction: (IslandAction) -> Unit = {},
    onSeek: (Long) -> Unit = {},
    /** Changing this folds the island back to its resting pill (e.g. a tap outside it). */
    collapseKey: Int = 0,
    /** Lock / open-lock icon beside the camera while the island is idle on the lock screen. */
    lockBadge: LockBadge = LockBadge.None,
    /** A second live activity, shown in a bubble that splits off the island. */
    secondary: IslandContent? = null,
    /** iOS 27: a third live activity, in a bubble that splits off to the left. */
    tertiary: IslandContent? = null,
    /** An app is asking for fingerprint / face: the iPhone Face ID square. */
    auth: AuthState? = null,
    /** Siri-style rainbow glow (an assistant or AI app is on screen). */
    aiGlow: Boolean = false,
    /** Rainbow ring that runs round the island to the beat while music plays. */
    beatRing: Boolean = false,
    /** iOS privacy indicator: green while the camera is in use, orange for the microphone. */
    privacyDot: Color? = null,
    /** Nothing running: the island shrinks into the camera and disappears until something starts. */
    hideWhenIdle: Boolean = false,
    /** Auto-hide in Camera / chosen apps. */
    forceHide: Boolean = false,
    /** Told when the island has hidden itself (true) or come back (false), to let touches through. */
    onHiddenChange: (Boolean) -> Unit = {},
    /** Settings previews: show the open card without a tap. */
    forceExpanded: Boolean = false,
    /**
     * The overlay window's width in px, so the service can size the window
     * to fit. A WRAP_CONTENT window is capped by Android at its "dialog
     * width" (about 320 dp), which cut the open card off on both sides.
     */
    onWindowWidth: (Int) -> Unit = {},
    /** Width and height (px) of the island's touch area, from the settled frame. */
    onTouchArea: (Int, Int) -> Unit = { _, _ -> },
) {
    // The island's own haptic vocabulary (see IslandHaptics), on a real View so
    // it can use the platform constants Compose does not expose.
    val hapticView = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val idleDrawerOn by IslandPrefs.idleDrawer.collectAsState()
    val expandable = content != IslandContent.Idle || (idleDrawerOn && !forceHide)
    // Settings → Launcher → Motion / Dynamic Island → Notifications.
    val blurOn by IslandPrefs.motionBlur.collectAsState()
    val outline by IslandPrefs.noticeOutline.collectAsState()
    // The unlock (Face ID) moment plays over anything the island shows, even music.
    val badge = when {
        lockBadge == LockBadge.Unlocked || lockBadge == LockBadge.Scanning -> lockBadge
        content == IslandContent.Idle -> lockBadge
        else -> LockBadge.None
    }

    val expandedState = remember { mutableStateOf(false) }
    var expanded by expandedState
    var noticeReplyOpen by remember { mutableStateOf(false) }
    LaunchedEffect(content::class) { expanded = false }
    LaunchedEffect(collapseKey) { expanded = false }
    LaunchedEffect(forceHide) { if (forceHide) expanded = false }
    LaunchedEffect(expanded, content) {
        if (!expanded || content !is IslandContent.Notice) {
            noticeReplyOpen = false
        }
    }
    DisposableEffect(expanded, content is IslandContent.Notice) {
        val hold = expanded && content is IslandContent.Notice
        IslandController.setNoticeHold(hold)
        onDispose {
            IslandController.setNoticeHold(false)
            IslandController.setFocus(false)
        }
    }
    // A ringing call opens the island by itself, like iOS, and folds it back
    // into the small call pill once it is answered (or stops ringing), so the
    // island never stays stuck open on a card that no longer applies.
    val ringing = content is IslandContent.Call && content.incoming
    var wasRinging by remember { mutableStateOf(false) }
    LaunchedEffect(ringing) {
        if (ringing) expanded = true else if (wasRinging) expanded = false
        wasRinging = ringing
    }

    // System events pop the island open for a moment (see IslandAlerts.kt).
    // Settings → Dynamic Island → Notification time (system pills follow it too).
    val noticeTime by IslandPrefs.noticeTime.collectAsState()
    val alert = alertFor(content, NoticeTime.millis(noticeTime), NoticeTime.systemMillis(noticeTime))
    var shownAlert by remember { mutableStateOf<String?>(null) }
    var lastAlertKey by remember { mutableStateOf<String?>(null) }
    // Charging alerts already played this plug-in: the card coming back after a
    // notification (or a flaky reading while unplugging) stays a quiet pill.
    val playedCharging = remember { mutableSetOf<String>() }
    LaunchedEffect(alert?.key, alert?.pulse) {
        val current = alert
        if (current == null) {
            lastAlertKey = null
            shownAlert = null
            return@LaunchedEffect
        }
        val isNewKey = current.key != lastAlertKey
        lastAlertKey = current.key
        if (isNewKey && current.key.startsWith("charging")) {
            // "charging:<since>" plays once per plug-in, and not at all if the
            // session already opened as "Charged" (a full phone being unplugged
            // reports "not charging" for a moment before the cable reads out).
            val since = current.key.substringAfterLast(':')
            val repeat = current.key in playedCharging ||
                (!current.key.startsWith("charging:full") && "charging:full:$since" in playedCharging)
            playedCharging.add(current.key)
            if (playedCharging.size > 16) playedCharging.remove(playedCharging.first())
            if (repeat) {
                shownAlert = null
                return@LaunchedEffect
            }
        } else if (!isNewKey && shownAlert == null) {
            return@LaunchedEffect
        }
        shownAlert = current.key
        if (isNewKey) IslandHaptics.alert(hapticView)
        delay(current.durationMs)
        shownAlert = null
    }
    val activeAlert = alert?.takeIf { it.key == shownAlert }

    // Unlock as the iPhone Face ID square (Settings), or the small camera ring.
    val unlockStyle by IslandPrefs.unlockStyle.collectAsState()
    val islandContext = LocalContext.current
    val unlockKind = remember { BiometricKind.detect(islandContext) }
    val authView: AuthState? = when {
        auth != null -> auth
        unlockStyle != UnlockStyle.SQUARE -> null
        badge == LockBadge.Scanning -> AuthState(unlockKind, done = false)
        badge == LockBadge.Unlocked -> AuthState(unlockKind, done = true)
        else -> null
    }

    val presentation = when {
        authView != null && !ringing -> Presentation.Auth
        (badge == LockBadge.Unlocked || badge == LockBadge.Scanning) && !ringing -> Presentation.FaceId
        (expanded || forceExpanded) && expandable -> Presentation.Expanded
        activeAlert?.style == AlertStyle.Card -> Presentation.CardAlert
        activeAlert?.style == AlertStyle.Wide -> Presentation.WideAlert
        badge != LockBadge.None -> Presentation.Lock
        content == IslandContent.Idle -> Presentation.Resting
        else -> Presentation.Compact
    }

    // iOS: going from one live activity to another, the island first pinches
    // back to the plain pill for a beat, then opens out with the new one.
    // The pinch is for a change of activity (music → a call), never for the same
    // activity being re-posted: an app that keeps updating its notification must
    // not make the island pinch and open again every second.
    val activity = kindKey(content)
    // For the Helper report: what the island showed, and when.
    LaunchedEffect(presentation, activity) { IslandMotionLog.note("shows ${presentation.name} $activity") }
    var pinch by remember { mutableStateOf(false) }
    var lastActivity by remember { mutableStateOf(activity) }
    LaunchedEffect(activity) {
        val previous = lastActivity
        lastActivity = activity
        if (previous != activity && previous != "idle" && activity != "idle") {
            pinch = true
            delay(PINCH_MS)
            pinch = false
        }
    }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val screenWidth = screenWidthDp.dp
    val maxWidth = (screenWidth - 14.dp).coerceAtLeast(200.dp)
    // iOS: the open island is a card about 11 pt in from each edge of the
    // screen (Settings → Position & Camera → Open island size). It is sized
    // from the screen alone: the resting island's width setting must not
    // stretch it into the status bar icons.
    val openSize by IslandPrefs.openSize.collectAsState()
    val openWidth = IslandSizing.openWidth(screenWidthDp, openSize).dp
    val opensWide = presentation == Presentation.Expanded || presentation == Presentation.CardAlert
    val baseWidth = when (presentation) {
        Presentation.Expanded, Presentation.CardAlert -> openWidth
        Presentation.WideAlert -> 310.dp
        Presentation.FaceId -> FaceIdWidth
        Presentation.Auth -> AuthSize
        Presentation.Lock -> RestingWidth + if (badge == LockBadge.Unlocked) 46.dp else 24.dp
        Presentation.Resting -> RestingWidth
        Presentation.Compact -> if (pinch) RestingWidth else compactWidth(content)
    }
    // iOS 27 Siri: the resting island swells into a wider lens while it listens.
    val siriSwell = aiGlow && (presentation == Presentation.Resting || presentation == Presentation.Compact)
    // Privacy dot: the idle island grows a little to hold it; with an activity it sits beside it.
    val dotInside = privacyDot != null &&
        (presentation == Presentation.Resting || presentation == Presentation.Lock)
    val dotOutside = privacyDot != null && presentation == Presentation.Compact && secondary == null
    // Idle with nothing to show (or auto-hidden in Camera / chosen apps):
    // shrink into the camera hole and fade away; coming back is immediate.
    val wantHidden = forceHide || (
        hideWhenIdle && !aiGlow && privacyDot == null && secondary == null && tertiary == null &&
            (presentation == Presentation.Resting || (presentation == Presentation.Lock && badge == LockBadge.Locked))
        )
    // Nothing to show for a moment is not the same as nothing to show: without
    // this the pill fades out and back in again whenever a notification, a status
    // pill or the privacy dot flickers for a frame, which reads as blinking.
    // The quiet time has to outlast a *music* session blip too: some phones drop
    // the media session for a second or two while it is still playing, and at
    // 650 ms the island hid and reappeared with the pill over and over (a SM-A075F
    // report showed that cycle every 1.7 s, with 39 window changes a minute).
    val idleHidden = rememberSteadyHidden(wantHidden, quietMs = if (forceHide) 120L else SteadyHidden.QUIET_MS)
    // The privacy dot sits inside the pill's right end; it no longer widens the
    // island, so a microphone or camera that keeps switching on and off cannot
    // make the idle pill grow and shrink.
    val wantedWidth = if (idleHidden) {
        HiddenSize
    } else {
        ((baseWidth + if (siriSwell) AiExtraWidth else 0.dp) * (if (opensWide) 1f else widthScale))
            .coerceAtMost(if (opensWide) openWidth else maxWidth)
    }
    val shownLevel by frameAnimate(
        if (idleHidden) 0f else 1f,
        if (idleHidden) FrameSpec.Tween(200, delayMs = 140) else FrameSpec.Tween(110),
    )
    LaunchedEffect(idleHidden) {
        // Let touches through only once it has gone; take them back at once.
        if (idleHidden) delay(380)
        IslandController.recordVisibility(idleHidden)
        onHiddenChange(idleHidden)
    }
    // Notification outline: Glow in the app's colour, or a glass rim.
    val notice = content as? IslandContent.Notice
    val noticeShown = notice != null && !idleHidden && (
        presentation == Presentation.Compact || presentation == Presentation.CardAlert ||
            presentation == Presentation.Expanded
        )
    val outlineLevel by frameAnimate(
        if (noticeShown) 1f else 0f,
        FrameSpec.Tween(islandMs(if (noticeShown) 420 else 220)),
    )
    val noticeIcon = notice?.icon
    val noticeColor = remember(noticeIcon) { noticeAccent(noticeIcon) }
    val heldNoticeColor = remember { mutableStateOf(NoticeFallbackColor) }
    SideEffect { if (notice != null) heldNoticeColor.value = noticeColor }
    val glassOutline = outline == NoticeOutline.GLASS
    val heldDot = remember { mutableStateOf(PrivacyCamera) }
    SideEffect { if (privacyDot != null) heldDot.value = privacyDot }
    // Keeps its colour while fading out.
    val lastDot = privacyDot ?: heldDot.value
    val dotInAlpha by frameAnimate(if (dotInside) 1f else 0f, FrameSpec.Tween(260))
    val dotOutAlpha by frameAnimate(if (dotOutside) 1f else 0f, FrameSpec.Tween(260))
    val noticeActions = remember(notice?.key) {
        NotificationRelay.actionsFor(notice?.key).take(2)
    }
    // Text wrapping and font scaling are known only after Compose lays the card
    // out. Keep the estimate as the first frame, then use the measured height
    // whenever it is larger so no notification text or action is clipped.
    val noticeMeasureKey = (content as? IslandContent.Notice)?.let { noticeContent ->
        if (presentation == Presentation.Expanded || presentation == Presentation.CardAlert) {
            NoticeMeasureKey(noticeContent, presentation, noticeReplyOpen, openWidth, noticeActions)
        } else {
            null
        }
    }
    var measuredNoticeHeight by remember { mutableStateOf<Pair<NoticeMeasureKey, Dp>?>(null) }
    val currentNoticeHeight = noticeMeasureKey?.let { key ->
        measuredNoticeHeight?.takeIf { it.first == key }?.second
    }
    fun fittedNoticeHeight(estimated: Dp): Dp =
        if (content is IslandContent.Notice) maxOf(estimated, currentNoticeHeight ?: 0.dp) else estimated
    val wantedHeight = if (idleHidden) HiddenSize else when (presentation) {
        Presentation.Expanded -> fittedNoticeHeight(
            expandedHeight(content, noticeActions.isNotEmpty(), noticeReplyOpen, openWidth),
        )
        Presentation.CardAlert -> fittedNoticeHeight(alertCardHeight(content, openWidth))
        Presentation.WideAlert -> WideHeight
        Presentation.FaceId -> RestingHeight
        Presentation.Auth -> AuthSize
        else -> RestingHeight + if (siriSwell) AiExtraHeight else 0.dp
    }
    // Anti-dance: if the small island keeps flipping between sizes by itself,
    // it holds the bigger one until the flipping stops (see IslandCalm).
    val calm = remember { IslandCalm() }
    var calmTick by remember { mutableIntStateOf(0) }
    val userDriven = presentation == Presentation.Expanded || presentation == Presentation.CardAlert ||
        presentation == Presentation.WideAlert || presentation == Presentation.FaceId ||
        presentation == Presentation.Auth || forceExpanded
    val wasHolding = calm.holding
    // calmTick is read here so the release timer below recomposes this.
    val calmNow = SystemClock.uptimeMillis() + calmTick * 0L
    val calmSize = calm.update(calmNow, wantedWidth.value, wantedHeight.value, userDriven)
    val holdingNow = calm.holding
    val targetWidth = calmSize.first.dp
    val targetHeight = calmSize.second.dp
    LaunchedEffect(holdingNow, wantedWidth, wantedHeight) {
        if (holdingNow) {
            if (!wasHolding) {
                IslandMotionLog.note(
                    "calm: island kept flipping by itself (${calm.describe()}); held still. " +
                        "shows ${presentation.name} $activity, dot=${privacyDot != null}, siri=$aiGlow, hidden=$idleHidden",
                )
            }
            // Let go once it has been quiet long enough.
            delay((calm.releaseAt - SystemClock.uptimeMillis()).coerceAtLeast(0L) + 50L)
            calmTick++
        }
    }
    // For the Helper report: the things that change the small island's size.
    LaunchedEffect(privacyDot != null) { IslandMotionLog.note("privacy dot ${if (privacyDot != null) "on" else "off"}") }
    LaunchedEffect(aiGlow) { IslandMotionLog.note("siri glow ${if (aiGlow) "on" else "off"}") }
    LaunchedEffect(idleHidden) { IslandMotionLog.note(if (idleHidden) "hidden (idle)" else "visible") }
    // Settings → Launcher → Motion. Read here, in this composable's
    // own scope: a read inside a helper only recomposes the helper, so the
    // island would keep the style and speed it started with.
    val motionStyle by IslandPrefs.motionStyle.collectAsState()
    val motionSpeed by IslandPrefs.motionSpeed.collectAsState()

    fun islandSpring(damping: Float, stiffness: Float): FrameSpec.Spring =
        islandSpringSpec(motionStyle, motionSpeed, damping, stiffness)

    val glowSpring = islandSpring(0.8f, 120f)
    val glow by frameAnimate(
        if (aiGlow) 1f else 0f,
        if (aiGlow) glowSpring else FrameSpec.Tween(360),
    )
    // State, not a Float: the frame clock is read inside the draw lambda, so the
    // rainbow keeps drifting even when the island does not recompose.
    val glowPhase: State<Float>? = if (glow > 0.001f) rememberGlowPhase() else null
    // The swirling orb lives in the plain (resting) island; over a live
    // activity only the rainbow rim shows, so the activity stays readable.
    val orbLevel by frameAnimate(
        if (aiGlow && presentation == Presentation.Resting) 1f else 0f,
        FrameSpec.Tween(if (aiGlow) 420 else 240),
    )

    // Music playing: a rainbow sweeps round the island and pulses to the beat.
    val music = content as? IslandContent.Music
    val beatOn = beatRing && music?.playing == true && !aiGlow &&
        (presentation == Presentation.Compact || presentation == Presentation.Expanded)
    val ringLevel by frameAnimate(
        if (beatOn) 1f else 0f,
        FrameSpec.Tween(if (beatOn) 520 else 360),
    )
    val beatClock = rememberFrameMillis(active = ringLevel > 0.001f)
    val bpm = remember(music?.title) { BeatPulse.bpmFor(music?.title.orEmpty()) }

    // Opening: soft and bouncy, width slightly ahead of height so it stretches
    // like liquid. Closing: firmer, with only a hint of overshoot.
    val opening = presentation >= Presentation.WideAlert && presentation != Presentation.FaceId
    // iOS-like response (~0.45 s) with a small, soft overshoot; height trails
    // width a touch. This spring runs on the raw frame clock (FrameAnimatable),
    // so Android's animator duration scale cannot turn it into a jump.
    val widthAnim = rememberFrameAnimatable(targetWidth.value)
    val heightAnim = rememberFrameAnimatable(targetHeight.value)
    // iOS 27 numbers: opening is a 0.5 s response spring with a soft bounce
    // (stiffness = (2 pi / response)^2), height a hair behind width so it
    // stretches like liquid; closing is quicker (0.4 s) and barely bounces.
    val widthSpec = islandSpring(
        damping = if (opening) 0.76f else 0.90f,
        stiffness = if (opening) IOS_OPEN_STIFFNESS else IOS_CLOSE_STIFFNESS,
    )
    val heightSpec = islandSpring(
        damping = if (opening) 0.80f else 0.92f,
        stiffness = if (opening) IOS_OPEN_STIFFNESS * 0.9f else IOS_CLOSE_STIFFNESS * 0.95f,
    )
    LaunchedEffect(targetWidth, targetHeight, widthSpec, heightSpec) {
        launch { widthAnim.springTo(targetWidth.value, widthSpec.damping, widthSpec.stiffness) }
        launch { heightAnim.springTo(targetHeight.value, heightSpec.damping, heightSpec.stiffness) }
    }
    val width = widthAnim.value.dp
    val height = heightAnim.value.dp

    // The overlay window wraps this composable, and resizing a window on every
    // frame is what made the island stutter. So the frame jumps straight to the
    // size the island is heading for (with room for the spring's overshoot) and
    // only tightens once the island has settled: two window resizes per change
    // instead of one per frame.
    var frameWidth by remember { mutableStateOf(targetWidth) }
    var frameHeight by remember { mutableStateOf(targetHeight) }
    LaunchedEffect(targetWidth, targetHeight) {
        frameWidth = maxOf(frameWidth, targetWidth + FrameSlackWidth)
        frameHeight = maxOf(frameHeight, targetHeight + FrameSlackHeight)
        snapshotFlow {
            abs(widthAnim.value - targetWidth.value) < 0.6f &&
                abs(heightAnim.value - targetHeight.value) < 0.6f
        }.first { it }
        frameWidth = targetWidth + FrameSettleWidth
        frameHeight = targetHeight + 4.dp
    }

    // Touch: the island swells under your finger and stretches when pulled.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val swell by frameAnimate(
        if (pressed && expandable) 1f else 0f,
        islandSpring(0.55f, 700f),
    )
    // Gesture offsets use the same raw frame clock as the island springs. In
    // particular, Simple UI must not turn a drag into a jump to its end value.
    val pull = rememberFrameAnimatable(0f)
    val stretch = rubberBand(with(density) { pull.value.toDp() }, 26.dp)

    // iOS 27 Liquid Glass: the open card turns see-through (Settings →
    // Position & Camera → Open island look). The resting pill stays black over the camera.
    val islandLook by IslandPrefs.islandLook.collectAsState()
    val glassTint by IslandPrefs.glassTint.collectAsState()
    val glassOn = islandLook == IslandLook.GLASS && !idleHidden &&
        (presentation == Presentation.Expanded || presentation == Presentation.CardAlert)
    val glassLevel by frameAnimate(
        if (glassOn) 1f else 0f,
        FrameSpec.Tween(if (glassOn) 380 else 200),
    )
    val fillAlpha = 1f - (1f - IslandLook.glassAlpha(glassTint)) * glassLevel
    // Glow look: black like the iPhone with a soft light in the App style colours.
    val appStyle by IslandPrefs.appStyle.collectAsState()
    val glowPair = remember(appStyle) { IslandLook.glowColors(appStyle).let { Color(it.first) to Color(it.second) } }
    val glowCardOn = islandLook == IslandLook.GLOW && !idleHidden &&
        (presentation == Presentation.Expanded || presentation == Presentation.CardAlert)
    val cardGlowLevel by frameAnimate(
        if (glowCardOn) 1f else 0f,
        FrameSpec.Tween(if (glowCardOn) 460 else 200),
    )
    val glowClock = rememberFrameMillis(active = cardGlowLevel > 0.001f)

    // Swipe the island sideways to bring the next activity in (iPhone).
    val swipe = rememberFrameAnimatable(0f)
    val gestureSettle = remember { mutableStateOf<Job?>(null) }
    val canSwitch = (secondary != null || tertiary != null) &&
        (presentation == Presentation.Compact || presentation == Presentation.Expanded)
    val canSwitchNow by rememberUpdatedState(canSwitch)
    // Gesture callbacks outlive a recomposition (timers and notifications update
    // often), so read the current content and action rather than a stale capture.
    val contentNow by rememberUpdatedState(content)
    val actionNow by rememberUpdatedState(onAction)
    // Pull down: "Search or Ask" (iOS 27) or Control Centre (Settings → Dynamic Island).
    val pullAction by IslandPrefs.pullAction.collectAsState()
    val pullNow by rememberUpdatedState(pullAction)

    val boxWidth = width + (if (opening) 5.dp else 10.dp) * swell + maxOf(stretch, 0.dp) * 0.3f
    val boxHeight = (height + 3.dp * swell + stretch).coerceAtLeast(HiddenSize)
    val corner = minOf(boxHeight / 2, 44.dp)
    val shape = RoundedCornerShape(corner)

    // Shake for alarms and low battery.
    val shake = remember { Animatable(0f) }
    LaunchedEffect(activeAlert?.key) {
        if (activeAlert?.shake == true) {
            IslandMotionLog.note("shake ${activeAlert.key}")
            delay(180)
            shakeOnce(shake, with(density) { 9.dp.toPx() })
        }
    }

    // Second activity: a bubble that splits off to the right with a gooey neck.
    var bubbleContent by remember { mutableStateOf<IslandContent?>(null) }
    LaunchedEffect(secondary) { if (secondary != null) bubbleContent = secondary }
    val showBubble = secondary != null && presentation == Presentation.Compact
    val split by frameAnimate(
        if (showBubble) 1f else 0f,
        if (showBubble) {
            islandSpring(0.58f, 150f)
        } else {
            islandSpring(0.9f, 320f)
        },
    )
    val bubble = bubbleContent
    val bubbleOn = split > 0.001f && bubble != null

    // iOS 27: a third activity splits off to the left the same way.
    var leftContent by remember { mutableStateOf<IslandContent?>(null) }
    LaunchedEffect(tertiary) { if (tertiary != null) leftContent = tertiary }
    val showLeft = tertiary != null && presentation == Presentation.Compact
    val splitLeft by frameAnimate(
        if (showLeft) 1f else 0f,
        if (showLeft) {
            islandSpring(0.58f, 150f)
        } else {
            islandSpring(0.9f, 320f)
        },
    )
    val leftBubble = leftContent
    val leftOn = splitLeft > 0.001f && leftBubble != null
    val reserve = when {
        bubbleOn || showBubble || leftOn || showLeft -> BubbleGap + RestingHeight
        dotOutside || dotOutAlpha > 0.01f -> PrivacyDotRoom + 6.dp
        else -> 0.dp
    }

    // Window width: the settled frame (two changes per animation, not one a
    // frame), the bubbles' room on both sides and the shadow room.
    val windowWidthPx = with(density) { (frameWidth + reserve * 2 + EdgeRoom * 2).roundToPx() }
    LaunchedEffect(windowWidthPx) { onWindowWidth(windowWidthPx) }
    val touchHeightPx = with(density) { (frameHeight + EdgeRoom).roundToPx() }
    LaunchedEffect(windowWidthPx, touchHeightPx) { onTouchArea(windowWidthPx, touchHeightPx) }

    fun setExpanded(value: Boolean) {
        if (value == expandedState.value) return
        expandedState.value = value
        if (value) IslandHaptics.expand(hapticView) else IslandHaptics.collapse(hapticView)
    }

    fun cancelGestureSettle() {
        gestureSettle.value?.cancel()
        gestureSettle.value = null
    }

    /** Spring both axes home together; a new drag cancels this instead of fighting it. */
    fun settleGesture() {
        cancelGestureSettle()
        val spec = islandSpring(0.72f, 420f)
        gestureSettle.value = scope.launch {
            launch { pull.springTo(0f, spec.damping, spec.stiffness, rest = 0.5f, restVelocity = 20f) }
            launch { swipe.springTo(0f, spec.damping, spec.stiffness, rest = 0.5f, restVelocity = 20f) }
        }
    }

    DisposableEffect(Unit) {
        onDispose { gestureSettle.value?.cancel() }
    }

    Box(
        modifier
            .padding(start = EdgeRoom, end = EdgeRoom, bottom = EdgeRoom)
            .graphicsLayer { alpha = shownLevel }
            .offset { IntOffset(shake.value.roundToInt(), 0) }
            .width(maxOf(frameWidth, boxWidth) + reserve * 2)
            .height(maxOf(frameHeight, boxHeight)),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (bubbleOn && bubble != null) {
            val hidden = boxWidth / 2 - RestingHeight / 2
            val out = boxWidth / 2 + BubbleGap + RestingHeight / 2
            val offsetX = lerp(hidden, out, split)
            Canvas(Modifier.matchParentSize()) {
                val cx = size.width / 2f
                val r = RestingHeight.toPx() / 2f
                drawGooeyBubble(
                    islandRight = cx + boxWidth.toPx() / 2f,
                    centerX = cx + offsetX.toPx(),
                    centerY = r,
                    radius = r,
                    restingHalf = r,
                    neckReach = 10.dp.toPx(),
                )
            }
            Box(
                Modifier
                    .offset(x = offsetX)
                    .size(RestingHeight)
                    // Tap the bubble: that activity takes the island.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        IslandHaptics.split(hapticView)
                        onAction(IslandAction.FocusRight)
                    }
                    .graphicsLayer {
                        alpha = ((split - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        val s = 0.55f + 0.45f * split
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) { BubbleContent(bubble) }
        }

        if (leftOn && leftBubble != null) {
            val hidden = boxWidth / 2 - RestingHeight / 2
            val out = boxWidth / 2 + BubbleGap + RestingHeight / 2
            val offsetX = lerp(hidden, out, splitLeft)
            Canvas(Modifier.matchParentSize()) {
                val cx = size.width / 2f
                val r = RestingHeight.toPx() / 2f
                // The right-hand bubble, mirrored about the island's centre.
                scale(scaleX = -1f, scaleY = 1f, pivot = Offset(cx, r)) {
                    drawGooeyBubble(
                        islandRight = cx + boxWidth.toPx() / 2f,
                        centerX = cx + offsetX.toPx(),
                        centerY = r,
                        radius = r,
                        restingHalf = r,
                        neckReach = 10.dp.toPx(),
                    )
                }
            }
            Box(
                Modifier
                    .offset(x = -offsetX)
                    .size(RestingHeight)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        IslandHaptics.split(hapticView)
                        onAction(IslandAction.FocusLeft)
                    }
                    .graphicsLayer {
                        alpha = ((splitLeft - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        val s = 0.55f + 0.45f * splitLeft
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) { BubbleContent(leftBubble) }
        }

        if (dotOutAlpha > 0.01f) {
            Box(
                Modifier
                    .offset(x = boxWidth / 2 + PrivacyDotRoom / 2 + 2.dp, y = boxHeight / 2 - PrivacyDotSize / 2)
                    .size(PrivacyDotSize)
                    .graphicsLayer { alpha = dotOutAlpha }
                    .background(lastDot, CircleShape),
            )
        }

        val cornerPx = with(density) { corner.toPx() }
        Box(
            Modifier
                // Below resting height (shrinking into the camera) it stays centred on the camera.
                .offset(y = ((RestingHeight - boxHeight) / 2).coerceAtLeast(0.dp))
                // Follow the finger directly, then add resistance instead of
                // showing only 30% of the drag and snapping back abruptly.
                .graphicsLayer {
                    translationX = IslandGestureMath.rubberBand(swipe.value, 32.dp.toPx())
                }
                .width(boxWidth)
                .height(boxHeight)
                .beatHalo({ ringLevel }, beatClock, { bpm }, { cornerPx })
                .noticeHalo({ if (glassOutline) 0f else outlineLevel }, { heldNoticeColor.value }, { cornerPx })
                .cardHalo({ cardGlowLevel }, { glowPair }, { cornerPx }, glowClock)
                .shadow(
                    // No shadow under glass: it would show through as a smudge.
                    elevation = (if (opening) 22.dp else 8.dp) * (1f - glassLevel),
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.55f),
                    spotColor = Color.Black.copy(alpha = 0.65f),
                )
                .clip(shape)
                .drawBehind {
                    drawRect(PureBlack.copy(alpha = fillAlpha))
                    if (glassLevel > 0.01f) {
                        // Light catching the top of the glass, a little at the bottom edge.
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.13f * glassLevel),
                                0.35f to Color.White.copy(alpha = 0.03f * glassLevel),
                                1f to Color.White.copy(alpha = 0.07f * glassLevel),
                            )
                        )
                    }
                }
                .border(
                    width = 0.7.dp + 0.4.dp * glassLevel,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.11f + 0.37f * glassLevel),
                            Color.White.copy(alpha = 0.02f + 0.12f * glassLevel),
                        )
                    ),
                    shape = shape,
                )
                // One tap opens the island into its card (controls, Answer /
                // Decline, ...) and a second tap folds it; a long press opens
                // the app behind the activity (Music, the call, the chat, the
                // trip). Closing a notification's card is done with it, so it goes.
                .semantics {
                    contentDescription = islandDescription(content)
                    role = Role.Button
                }
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClickLabel = if (expanded) "Close island" else "Open island",
                    onClick = {
                        when {
                            !expandable -> Unit
                            expanded -> {
                                setExpanded(false)
                                if (content is IslandContent.Notice) onAction(IslandAction.DismissNotice)
                            }
                            else -> setExpanded(true)
                        }
                    },
                    // Double-tap: the island steps aside, the screenshot is taken, it comes back (disabled in Play builds).
                    onDoubleClick = if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
                        null
                    } else {
                        {
                            setExpanded(false)
                            onAction(IslandAction.Screenshot)
                        }
                    },
                    // Timer, charging and status pills are the phone itself, not
                    // an app: a long press does nothing on them.
                    onLongClick = {
                        when {
                            !expandable -> {
                                IslandHaptics.longPress(hapticView)
                                onAction(IslandAction.OpenSettings)
                            }
                            opensApp(content) -> {
                                IslandHaptics.longPress(hapticView)
                                setExpanded(false)
                                onAction(IslandAction.OpenSource)
                            }
                            else -> Unit
                        }
                    },
                )
                // One drag recognizer owns the gesture. Separate horizontal and
                // vertical detectors compete for the same pointer, which made
                // the island feel as if it was not following the finger.
                .pointerInput(Unit) {
                    val tracker = VelocityTracker()
                    var axis: IslandDragAxis? = null
                    var totalX = 0f
                    var totalY = 0f
                    var startX = swipe.value
                    var startY = pull.value

                    fun beginDrag() {
                        cancelGestureSettle()
                        tracker.resetTracking()
                        axis = null
                        totalX = 0f
                        totalY = 0f
                        startX = swipe.value
                        startY = pull.value
                        // Stop the previous spring without jumping its value.
                        swipe.snapTo(startX)
                        pull.snapTo(startY)
                    }

                    detectDragGestures(
                        onDragStart = { beginDrag() },
                        onDragEnd = {
                            val velocity = tracker.calculateVelocity()
                            when (axis) {
                                IslandDragAxis.Horizontal -> {
                                    val distance = swipe.value
                                    if (IslandGestureMath.shouldSwitch(
                                            distancePx = distance,
                                            velocityPxPerSecond = velocity.x,
                                            canSwitch = canSwitchNow,
                                            distanceThresholdPx = 40.dp.toPx(),
                                            flingDistancePx = 12.dp.toPx(),
                                            flingVelocityPxPerSecond = 1_000f,
                                        )
                                    ) {
                                        IslandHaptics.select(hapticView)
                                        // A short fast fling follows its velocity;
                                        // a long drag follows the finger direction.
                                        val direction = if (abs(distance) > 1f) distance else velocity.x
                                        actionNow(
                                            if (direction < 0f) IslandAction.SwitchNext
                                            else IslandAction.SwitchPrevious
                                        )
                                    }
                                }
                                IslandDragAxis.Vertical -> {
                                    when (IslandGestureMath.verticalGesture(
                                        distancePx = pull.value,
                                        velocityPxPerSecond = velocity.y,
                                        downDistancePx = 34.dp.toPx(),
                                        upDistancePx = 22.dp.toPx(),
                                        flingDistancePx = 10.dp.toPx(),
                                        flingVelocityPxPerSecond = 1_000f,
                                    )) {
                                        IslandVerticalGesture.PullDown -> {
                                            setExpanded(false)
                                            IslandHaptics.select(hapticView)
                                            // On a notice card, pulling down opens
                                            // the app it is from.
                                            if (contentNow is IslandContent.Notice) {
                                                actionNow(IslandAction.OpenSource)
                                            } else {
                                                actionNow(
                                                    if (pullNow == PullAction.SEARCH) IslandAction.OpenSearch
                                                    else IslandAction.OpenControlCenter
                                                )
                                            }
                                        }
                                        IslandVerticalGesture.PushUp -> {
                                            setExpanded(false)
                                            // Swiping a notice up closes the card and
                                            // clears that notification like the shade.
                                            if (contentNow is IslandContent.Notice) {
                                                IslandHaptics.select(hapticView)
                                                actionNow(IslandAction.DismissNoticeEverywhere)
                                            }
                                        }
                                        IslandVerticalGesture.None -> Unit
                                    }
                                }
                                null -> Unit
                            }
                            settleGesture()
                        },
                        onDragCancel = { settleGesture() },
                    ) { change, amount ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        totalX += amount.x
                        totalY += amount.y
                        if (axis == null) {
                            axis = IslandGestureMath.axis(totalX, totalY, 8.dp.toPx())
                        }
                        when (axis) {
                            IslandDragAxis.Horizontal -> {
                                change.consume()
                                swipe.snapTo(startX + totalX)
                            }
                            IslandDragAxis.Vertical -> {
                                change.consume()
                                pull.snapTo(startY + totalY)
                            }
                            null -> Unit
                        }
                    }
                }
                .drawWithContent {
                    if (glowPhase != null) drawSiriGlow(glowPhase.value, glow, orbLevel, corner.toPx())
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.04f),
                            0.3f to Color.Transparent,
                        )
                    )
                    if (dotInAlpha > 0.01f) {
                        drawCircle(
                            color = lastDot.copy(alpha = dotInAlpha),
                            radius = PrivacyDotSize.toPx() / 2f,
                            center = Offset(size.width - RestingHeight.toPx() / 2f, size.height / 2f),
                        )
                    }
                }
                .beatRim({ ringLevel }, beatClock, { bpm }, { cornerPx })
                .noticeRim({ outlineLevel }, { glassOutline }, { heldNoticeColor.value }, { cornerPx })
                .cardRim({ cardGlowLevel }, { glowPair }, { cornerPx }, glowClock),
            contentAlignment = Alignment.Center,
        ) {
            IslandBodies(
                target = BodyState(presentation, content, badge, targetWidth, targetHeight, authView),
                blurOn = blurOn,
                onNoticeHeightChange = { height ->
                    noticeMeasureKey?.let { key -> measuredNoticeHeight = key to height }
                },
                modifier = Modifier.fillMaxSize(),
            ) { state, emerge ->
                Body(
                    state = state,
                    emerge = emerge,
                    onAction = onAction,
                    onSeek = onSeek,
                    onCloseDrawer = { setExpanded(false) },
                    onNoticeReplyChange = { open ->
                        noticeReplyOpen = open
                        IslandController.setFocus(open)
                    },
                )
            }
        }
    }
}

/**
 * The island's body swap on the raw frame clock (see [FrameAnimatable]). The
 * body that was on screen fades and scales away underneath while the new one
 * waits for the shape to open, then rises in, settles from slightly small and
 * sharpens out of the motion blur. Cards unfold from the camera at the top and
 * fold back up into it. None of it depends on Android's animator duration
 * scale, so it plays even when that setting is 0.
 */
@Composable
private fun IslandBodies(
    target: BodyState,
    blurOn: Boolean,
    onNoticeHeightChange: (Dp) -> Unit = {},
    modifier: Modifier = Modifier,
    body: @Composable (BodyState, emerge: Float) -> Unit,
) {
    var shown by remember { mutableStateOf(target) }
    var leaving by remember { mutableStateOf<BodyState?>(null) }
    // 1 while opening, 0 while closing: sets the direction of the transition.
    var grows by remember { mutableStateOf(true) }
    // Bumped on every swap, so the arriving body starts its own animation.
    var generation by remember { mutableIntStateOf(0) }
    val targetKey = bodyKey(target)
    // Same body with new content (a ticking timer, a new song): update in place.
    val current = if (bodyKey(shown) == targetKey) target else shown
    LaunchedEffect(targetKey) {
        if (bodyKey(shown) == targetKey) return@LaunchedEffect
        grows = target.presentation >= shown.presentation
        leaving = shown
        shown = target
        generation++
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        leaving?.let { old ->
            key(old) {
                IslandBodyLayer(
                    state = old,
                    entering = false,
                    grows = grows,
                    blurOn = blurOn,
                    onGone = { leaving = null },
                    onNoticeHeightChange = onNoticeHeightChange,
                    body = body,
                )
            }
        }
        key(generation) {
            IslandBodyLayer(
                state = current,
                entering = true,
                grows = grows,
                blurOn = blurOn,
                onNoticeHeightChange = onNoticeHeightChange,
                body = body,
            )
        }
    }
}

/** One body in a swap: its own alpha, scale, blur and emerge, all on the frame clock. */
@Composable
private fun IslandBodyLayer(
    state: BodyState,
    entering: Boolean,
    grows: Boolean,
    blurOn: Boolean,
    onGone: () -> Unit = {},
    onNoticeHeightChange: (Dp) -> Unit = {},
    body: @Composable (BodyState, emerge: Float) -> Unit,
) {
    val density = LocalDensity.current
    val measureNotice = entering && state.content is IslandContent.Notice &&
        (state.presentation == Presentation.Expanded || state.presentation == Presentation.CardAlert)
    val alpha = remember { FrameAnimatable(if (entering) 0f else 1f) }
    val scale = remember {
        FrameAnimatable(if (!entering) 1f else if (grows) 0.86f else 1.08f)
    }
    val blur = remember { FrameAnimatable(if (entering && blurOn) 10f else 0f) }
    val emerge = remember { FrameAnimatable(if (entering) 0f else 1f) }
    // Read here so a style or speed change reaches the next swap.
    val motionStyle by IslandPrefs.motionStyle.collectAsState()
    val motionSpeed by IslandPrefs.motionSpeed.collectAsState()
    val emergeSpec = remember(motionStyle, motionSpeed) {
        islandSpringSpec(motionStyle, motionSpeed, 0.68f, 300f)
    }
    LaunchedEffect(Unit) {
        if (entering) {
            delay(islandMs(if (grows) 110 else 40).toLong())
            launch { scale.tweenTo(1f, islandMs(if (grows) 240 else 180)) }
            launch { alpha.tweenTo(1f, islandMs(if (grows) 240 else 180)) }
            launch { blur.tweenTo(0f, islandMs(230)) }
            emerge.springTo(1f, emergeSpec.damping, emergeSpec.stiffness, rest = 0.002f, restVelocity = 0.02f)
        } else {
            // iOS: the old content blurs away at once while it scales back.
            launch { scale.tweenTo(if (grows) 1.06f else 0.84f, islandMs(180)) }
            launch { blur.tweenTo(if (blurOn) 10f else 0f, islandMs(180)) }
            launch { emerge.springTo(0f, emergeSpec.damping, emergeSpec.stiffness, rest = 0.002f, restVelocity = 0.02f) }
            alpha.tweenTo(0f, islandMs(if (grows) 100 else 140))
            onGone()
        }
    }
    val radius = if (blurOn && renderEffectSupported) blur.value.coerceAtLeast(0f) else 0f
    val bodySize = if (measureNotice) {
        Modifier
            .layout { measurable, _ ->
                // Measure at the real card width with unlimited height. The
                // parent can then grow to this value instead of cutting off
                // wrapped text or the accessible action row.
                val widthPx = state.width.toPx().roundToInt()
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = widthPx,
                        maxWidth = widthPx,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity,
                    ),
                )
                val heightPx = placeable.height.coerceAtLeast(1)
                layout(widthPx, heightPx) { placeable.place(0, 0) }
            }
            .onGloballyPositioned { coordinates ->
                onNoticeHeightChange(with(density) { coordinates.size.height.toDp() })
            }
    } else {
        Modifier.requiredSize(state.width, state.height)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            bodySize
                .graphicsLayer {
                    this.alpha = alpha.value.coerceIn(0f, 1f)
                    scaleX = scale.value
                    scaleY = scale.value
                    // Cards unfold from the camera at the top.
                    transformOrigin = TransformOrigin(0.5f, 0.12f)
                }
                .then(
                    if (radius > 0.01f) Modifier.blur(radius.dp, BlurredEdgeTreatment.Unbounded) else Modifier
                ),
        ) {
            body(state, emerge.value)
        }
    }
}

/** iOS 27 Siri: the island swells into a bigger pill while it listens. */
private val AiExtraWidth = 84.dp
private val AiExtraHeight = 6.dp

/** 0..1 loop for the Siri glow's colour drift (a ~3.2 s cycle). */
@Composable
private fun rememberGlowPhase(): State<Float> {
    val clock = rememberFrameMillis(active = true)
    // derivedStateOf, so the clock read happens where the value is read (draw),
    // not in this composable's scope.
    return remember(clock) { derivedStateOf { BeatPulse.loop(clock.value, 3_200) } }
}

/**
 * iOS 27 Siri inside the island: a swirling orb (coloured light turning
 * inside a glass sphere) on the left and a matching voice wave on the right,
 * with a thin rainbow rim round the island. Over a live activity only the rim
 * shows ([orb] = 0).
 */
private fun DrawScope.drawSiriGlow(phase: Float, strength: Float, orb: Float, corner: Float) {
    val turn = phase * 2f * PI.toFloat()
    val rimShift = phase * size.width * 2f
    val rainbow = Brush.linearGradient(
        colors = SiriColors,
        start = Offset(-rimShift, 0f),
        end = Offset(size.width * 2f - rimShift, 0f),
        tileMode = TileMode.Mirror,
    )
    drawRoundRect(
        rainbow,
        topLeft = Offset(0.8f, 0.8f),
        size = Size(size.width - 1.6f, size.height - 1.6f),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = 1.4f),
        alpha = 0.75f * strength,
    )
    val level = (orb * strength).coerceIn(0f, 1f)
    if (level <= 0.01f) return

    // The orb, breathing slightly as it listens.
    val radius = size.height * 0.34f * (1f + 0.05f * sin(turn * 2f))
    val center = Offset(size.height * 0.5f + 6.dp.toPx(), size.height / 2f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF7A5CFF).copy(alpha = 0.45f * level), Color.Transparent),
            center = center,
            radius = radius * 2f,
        ),
        radius = radius * 2f,
        center = center,
    )
    val sphere = Path().apply { addOval(Rect(center, radius)) }
    clipPath(sphere) {
        drawCircle(Color(0xFF090A22), radius, center, alpha = level)
        OrbColors.forEachIndexed { i, colour ->
            val direction = if (i % 2 == 0) 1f else -1f
            val angle = direction * turn * (1f + i * 0.3f) + i * (PI.toFloat() / 2f)
            val spot = center + Offset(cos(angle), sin(angle)) * (radius * 0.48f)
            drawCircle(
                Brush.radialGradient(listOf(colour.copy(alpha = 0.95f * level), colour.copy(alpha = 0f)), spot, radius),
                radius = radius,
                center = spot,
            )
        }
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.8f * level), Color.Transparent),
                center = center - Offset(0f, radius * 0.1f),
                radius = radius * 0.6f,
            ),
            radius = radius * 0.6f,
            center = center - Offset(0f, radius * 0.1f),
        )
    }
    // Glass edge: brighter on top, like light on a lens.
    drawCircle(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.55f * level), Color.White.copy(alpha = 0.08f * level)),
            startY = center.y - radius,
            endY = center.y + radius,
        ),
        radius = radius,
        center = center,
        style = Stroke(1.dp.toPx()),
    )

    // Voice wave on the right, in the same colours.
    val barWidth = 3.dp.toPx()
    val gap = 3.dp.toPx()
    val bars = 5
    val right = size.width - size.height * 0.5f - 2.dp.toPx()
    val maxH = size.height * 0.46f
    for (i in 0 until bars) {
        val h = maxH * (0.28f + 0.72f * BarWave.height(phase, i))
        val x = right - (bars - i) * (barWidth + gap)
        drawRoundRect(
            color = SiriColors[i % SiriColors.size],
            topLeft = Offset(x, (size.height - h) / 2f),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            alpha = level,
        )
    }
}

private val OrbColors = listOf(Color(0xFF2E7BFF), Color(0xFFFF3DA8), Color(0xFF3DE2FF), Color(0xFF9B4DFF))

private val SiriColors = listOf(
    Color(0xFF2E7BFF), Color(0xFF9B4DFF), Color(0xFFFF3DA8), Color(0xFFFF8A3D), Color(0xFF3DE2FF), Color(0xFF2E7BFF),
)

/** Buds connected: last song, artist, and a big Play button, like the iPhone suggestion. */
@Composable
private fun PlaySuggestion(content: IslandContent.Status, onAction: (IslandAction) -> Unit) {
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CardSide - 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopIn { Artwork(content.artwork, 52.dp, 12.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = content.detail,
                color = MutedWhite,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = content.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        RoundButton(GlyphKind.Play, 44.dp, Color.White.copy(alpha = 0.16f)) {
            onAction(IslandAction.PlaySuggested)
        }
    }
}

/** Extra room the window keeps while the island springs open (covers the overshoot). */
private val FrameSlackWidth = 28.dp
private val FrameSlackHeight = 22.dp

/** Room kept round the settled island for the press swell and a pull (window never clips them). */
private val FrameSettleWidth = 22.dp

/** iOS-style rubber band: follows the finger at first, then resists. */
private fun rubberBand(distance: Dp, limit: Dp): Dp {
    val x = abs(distance.value) / limit.value
    val eased = limit * (x / (1f + x))
    return if (distance.value < 0f) -eased * 0.5f else eased
}

/* ------------------------------------------------------------------ */
/* Sizing                                                              */
/* ------------------------------------------------------------------ */

/**
 * iPhone compact island: the 126 pt pill stays over the camera and a leading
 * and a trailing view grow out of each side of it (see [IslandSizing.compactSide]).
 */
private fun compactWidth(content: IslandContent): Dp =
    RestingWidth + IslandSizing.compactSide(compactKind(content)).dp * 2

private fun compactKind(content: IslandContent): String = when (content) {
    IslandContent.Idle -> "idle"
    is IslandContent.Music -> "music"
    is IslandContent.Call -> "call"
    is IslandContent.Charging -> "charging"
    is IslandContent.Timer -> "timer"
    is IslandContent.Stopwatch -> "stopwatch"
    is IslandContent.Notice -> "notice"
    is IslandContent.Status -> "status"
    is IslandContent.Live -> "live"
}

/**
 * Open island heights, from the iPhone: a compact card with the camera inside
 * at the top centre. Music is the tall one (song, scrub bar, controls); the
 * rest are a single row.
 */
private fun expandedHeight(
    content: IslandContent,
    noticeHasActions: Boolean = false,
    noticeReplyOpen: Boolean = false,
    cardWidth: Dp = 360.dp,
): Dp = when (content) {
    IslandContent.Idle -> 108.dp
    is IslandContent.Music -> 194.dp
    // Ringing: one row with Decline / Answer. Live call: a second row of Mute, Speaker, Hold, End.
    is IslandContent.Call -> if (content.incoming) 92.dp else 146.dp
    is IslandContent.Charging -> 92.dp
    is IslandContent.Timer -> 96.dp
    is IslandContent.Stopwatch -> if (content.laps.isNotEmpty()) 118.dp else 96.dp
    is IslandContent.Notice -> NoticeLayout.expandedHeightDp(
        title = content.title,
        body = content.body,
        groupedLines = content.lines,
        hasActions = noticeHasActions,
        replyOpen = noticeReplyOpen,
        behind = content.behind,
        charsPerLine = NoticeLayout.charsPerLine(cardWidth.value),
    ).dp
    is IslandContent.Status -> when {
        content.action == StatusAction.PlayMusic -> 92.dp
        // The tall torch card with its brightness bar (phones that can dim the torch).
        content.kind == StatusKind.Torch && QuickSettings.torchMaxLevel > 1 -> 138.dp
        else -> 88.dp
    }
    is IslandContent.Live -> liveExpandedHeight(content)
}

/** Inside padding of every open card: clear of the round corners, like iOS. */
private val CardSide = 22.dp

private fun alertCardHeight(content: IslandContent, cardWidth: Dp = 360.dp): Dp = when (content) {
    is IslandContent.Notice -> NoticeLayout.alertHeightDp(
        title = content.title,
        body = content.body,
        groupedLines = content.lines,
        behind = content.behind,
        charsPerLine = NoticeLayout.charsPerLine(cardWidth.value),
    ).dp
    is IslandContent.Status -> if (content.action == StatusAction.PlayMusic) 84.dp else expandedHeight(content)
    else -> expandedHeight(content)
}

/* ------------------------------------------------------------------ */
/* Bodies                                                              */
/* ------------------------------------------------------------------ */

@Composable
private fun Body(
    state: BodyState,
    emerge: Float,
    onAction: (IslandAction) -> Unit,
    onSeek: (Long) -> Unit,
    onCloseDrawer: () -> Unit = {},
    onNoticeReplyChange: (Boolean) -> Unit = {},
) {
    when (state.presentation) {
        Presentation.Resting -> Unit
        Presentation.Lock -> LockPill(state.badge, emerge)
        Presentation.FaceId -> FaceIdBody(state.badge == LockBadge.Scanning, emerge)
        Presentation.Auth -> state.auth?.let { AuthBody(it, emerge) }
        Presentation.Compact -> CompactBody(state.content, emerge)
        Presentation.WideAlert -> WideAlertBody(state.content, emerge)
        Presentation.CardAlert -> {
            val c = state.content
            if (c is IslandContent.Notice) {
                ExpandedNotice(c, onAction, showActions = false, onReplyOpenChange = onNoticeReplyChange)
            } else {
                Expanded(c, onAction, onSeek, onCloseDrawer, onNoticeReplyChange)
            }
        }
        Presentation.Expanded -> Expanded(state.content, onAction, onSeek, onCloseDrawer, onNoticeReplyChange)
    }
}

/**
 * Leading and trailing halves either side of the camera. They slide out of the
 * camera as the body appears and back into it as it leaves.
 */
@Composable
private fun Split(
    emerge: Float,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val travel = with(LocalDensity.current) { 18.dp.toPx() }
    Row(
        Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .graphicsLayer {
                    translationX = (1f - emerge) * travel
                    alpha = emerge.coerceIn(0f, 1f)
                    motionBlur(1f - emerge, 6.dp)
                },
            contentAlignment = Alignment.CenterStart,
        ) { leading() }
        Spacer(Modifier.width(CameraGap))
        Box(
            Modifier
                .weight(1f)
                .graphicsLayer {
                    translationX = -(1f - emerge) * travel
                    alpha = emerge.coerceIn(0f, 1f)
                    motionBlur(1f - emerge, 6.dp)
                },
            contentAlignment = Alignment.CenterEnd,
        ) { trailing() }
    }
}

/** Resting pill on the lock screen: a padlock left of the camera that springs open on unlock. */
@Composable
private fun LockPill(badge: LockBadge, emerge: Float) {
    val travel = with(LocalDensity.current) { 16.dp.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.graphicsLayer {
                translationX = (1f - emerge) * travel
                alpha = emerge.coerceIn(0f, 1f)
                motionBlur(1f - emerge, 6.dp)
            }
        ) {
            PopIn { SpringLock(open = badge == LockBadge.Unlocked, color = Color.White, size = 17.dp) }
        }
    }
}

/** Size the idle island shrinks to before it fades: about the camera hole. */
private val HiddenSize = 22.dp

/** How long the pinch between two activities holds the plain pill. */
private const val PINCH_MS = 170L

/** The iPhone Face ID square: about the size of an app icon, under the camera. */
private val AuthSize = 124.dp
private val AuthGlyphSize = 58.dp

/**
 * The Face ID square: the face (or fingerprint) glyph scans while Android's
 * box is up, then rolls into a ring and a white tick with a light buzz.
 * The glyph sits below the camera hole, like iPhone's sits below the sensors.
 */
@Composable
private fun AuthBody(state: AuthState, emerge: Float) {
    val context = LocalContext.current
    LaunchedEffect(state.done) {
        if (state.done) {
            delay(AUTH_TICK_DELAY_MS)
            IosHaptics.success(context)
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .padding(top = 30.dp, bottom = 8.dp)
            .graphicsLayer {
                alpha = emerge.coerceIn(0f, 1f)
                val s = 0.7f + 0.3f * emerge
                scaleX = s
                scaleY = s
                motionBlur(1f - emerge, 6.dp)
            },
        contentAlignment = Alignment.Center,
    ) {
        // Scanning → processing → unlocked, all in Face ID green.
        if (state.done) {
            key("done") { AuthDone(AuthGlyphSize, color = FaceIdGreen) }
        } else if (state.kind == AuthKind.Face) {
            FaceIdScanning(AuthGlyphSize, color = FaceIdGreen)
        } else {
            FingerprintScanning(AuthGlyphSize, color = FaceIdGreen)
        }
    }
}

/** Face ID: the island stays a small pill (a ring round the camera, padlock on the left). */
private val FaceIdWidth = 124.dp
private val CameraRingSize = 30.dp

/**
 * Unlock: a small ring wraps the camera (scan → closes → green) while the
 * padlock on the left springs open, with an iPhone-like haptic on success.
 */
@Composable
private fun FaceIdBody(scanning: Boolean, emerge: Float) {
    val context = LocalContext.current
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(scanning) {
        if (scanning) return@LaunchedEffect
        delay((FaceIdPhases.TOTAL_MS * 0.66f).toLong())
        opened = true
        IosHaptics.success(context)
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = emerge.coerceIn(0f, 1f)
                motionBlur(1f - emerge, 6.dp)
            },
        contentAlignment = Alignment.Center,
    ) {
        CameraRing(
            size = CameraRingSize,
            scanning = scanning,
            modifier = Modifier.graphicsLayer {
                val s = 0.6f + 0.4f * emerge
                scaleX = s
                scaleY = s
            },
        )
        Box(Modifier.align(Alignment.CenterStart).padding(start = 13.dp)) {
            SpringLock(open = opened, color = if (opened) Color(0xFF34C759) else Color.White, size = 16.dp)
        }
    }
}

@Composable
private fun SmallLabel(text: String, color: Color = Color.White) {
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TabularDigits,
    )
}

@Composable
private fun AlertLabel(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TabularDigits,
    )
}

@Composable
private fun CompactBody(content: IslandContent, emerge: Float) {
    when (content) {
        IslandContent.Idle -> Unit

        is IslandContent.Music -> Split(
            emerge,
            leading = { key(content.title) { PopIn { Artwork(content.artwork, 24.dp, 7.dp) } } },
            trailing = { Waveform(content.accent, 5, 16.dp, content.playing) },
        )

        is IslandContent.Call -> Split(
            emerge,
            leading = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(GlyphKind.Answer, if (content.onHold) IosOrange else IosGreen, 14.dp)
                    Spacer(Modifier.width(5.dp))
                    SmallLabel(
                        when {
                            content.incoming -> "Call"
                            content.onHold -> "On Hold"
                            else -> formatTime(rememberCallElapsed(content))
                        },
                        if (content.onHold) IosOrange else IosGreen,
                    )
                }
            },
            // The waveform follows your voice; muted shows the red slashed mic.
            trailing = {
                if (content.muted && !content.incoming) {
                    PopIn(from = 0.5f) { EventGlyph(EventIcon.MicOff, IosRed, 16.dp) }
                } else {
                    Waveform(IosGreen, 4, 14.dp, !content.incoming && !content.onHold)
                }
            },
        )

        is IslandContent.Charging -> {
            val colour = if (content.paused) IosOrange else chargeColor(content.percent, content.full)
            Split(
                emerge,
                leading = {
                    when {
                        content.paused -> Glyph(GlyphKind.Pause, colour, 14.dp)
                        content.wireless && !content.full -> EventGlyph(EventIcon.Wireless, colour, 16.dp)
                        else -> Bolt(colour, 14.dp, content.fast && !content.full)
                    }
                },
                trailing = { SmallLabel(if (content.full) "Full" else "${content.percent}%", if (content.full || content.paused) colour else Color.White) },
            )
        }

        is IslandContent.Timer -> {
            val remaining by rememberRemaining(content)
            Split(
                emerge,
                leading = { TimerRing(remaining.toFloat() / content.totalMs.coerceAtLeast(1L), IosOrange, 17.dp) },
                trailing = { SmallLabel(formatTime(remaining), IosOrange) },
            )
        }

        is IslandContent.Stopwatch -> {
            val elapsed by rememberStopwatchElapsed(content)
            Split(
                emerge,
                leading = { Glyph(GlyphKind.Clock, IosOrange, 16.dp) },
                trailing = {
                    SmallLabel(
                        StopwatchMath.formatCompact(elapsed),
                        if (content.running) IosOrange else MutedWhite,
                    )
                },
            )
        }

        // iOS shows only the app's icon in the compact island for a
        // notification; the words wait for the expanded card.
        is IslandContent.Notice -> Split(
            emerge,
            leading = { PopIn { Artwork(content.icon, 22.dp, 11.dp, description = content.app) } },
            trailing = {},
        )

        is IslandContent.Status -> Split(
            emerge,
            leading = { StatusIcon(content.kind, content.detail, content.accent, 15.dp) },
            trailing = { SmallLabel(content.title) },
        )

        is IslandContent.Live -> Split(
            emerge,
            leading = { PopIn { LiveLeading(content, 22.dp) } },
            trailing = { LiveTrailing(content) },
        )
    }
}

/** The wider pill system events pop open into: icon left of the camera, label right. */
@Composable
private fun WideAlertBody(content: IslandContent, emerge: Float) {
    when (content) {
        is IslandContent.Status -> when (content.kind) {
            StatusKind.Ringer -> {
                val mode = bellMode(content.title)
                val tint = if (mode == BellMode.Silent) IosRed else Color.White
                Split(
                    emerge,
                    leading = { RingingBell(tint, mode, 21.dp) },
                    trailing = {
                        AlertLabel(
                            when (mode) {
                                BellMode.Silent -> "Silent"
                                BellMode.Vibrate -> "Vibrate"
                                BellMode.Ring -> "Ring"
                            },
                            tint,
                        )
                    },
                )
            }

            StatusKind.LowBattery -> {
                val percent = leadingPercent(content.detail) ?: 15
                Split(
                    emerge,
                    leading = { AlertLabel("Low Battery", Color.White) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AlertLabel("$percent%", IosRed)
                            Spacer(Modifier.width(6.dp))
                            FillingBattery(percent, IosRed, 13.dp, bolt = false)
                        }
                    },
                )
            }

            // A code from a message, already copied: key and code left, "Copied" right.
            StatusKind.Code -> Split(
                emerge,
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PopIn { Glyph(GlyphKind.Key, IosGreen, 18.dp) }
                        Spacer(Modifier.width(6.dp))
                        AlertLabel(content.title, Color.White)
                    }
                },
                trailing = { AlertLabel("Copied", IosGreen) },
            )

            // Charger pulled out: a short pill with the charge left, never the charging animation.
            StatusKind.Unplugged -> {
                val percent = leadingPercent(content.detail)
                Split(
                    emerge,
                    leading = { AlertLabel("Unplugged", Color.White) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (percent != null) {
                                val colour = if (percent <= 20) IosRed else Color.White
                                AlertLabel("$percent%", colour)
                                Spacer(Modifier.width(6.dp))
                                FillingBattery(percent, colour, 13.dp, bolt = false)
                            } else {
                                Glyph(GlyphKind.Battery, Color.White, 18.dp)
                            }
                        }
                    },
                )
            }

            // Buds with their charge, like AirPods: name on the left, ring on the right.
            StatusKind.Headset -> {
                val percent = leadingPercent(content.detail)
                if (percent == null) {
                    Split(
                        emerge,
                        leading = { PopIn { Glyph(GlyphKind.Headset, content.accent, 20.dp) } },
                        trailing = { AlertLabel(content.title, Color.White) },
                    )
                } else {
                    val colour = if (percent <= 20) IosRed else IosGreen
                    Split(
                        emerge,
                        leading = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PopIn { Glyph(GlyphKind.Headset, Color.White, 18.dp) }
                                Spacer(Modifier.width(6.dp))
                                AlertLabel(content.detail.substringAfter("\u00b7 ", content.title), Color.White)
                            }
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AlertLabel("$percent%", colour)
                                Spacer(Modifier.width(6.dp))
                                TimerRing(percent / 100f, colour, 16.dp)
                            }
                        },
                    )
                }
            }

            // Volume / Brightness HUD: smooth animated bar on the right of the camera.
            StatusKind.Volume, StatusKind.Brightness -> {
                val target = (content.level ?: 0f).coerceIn(0f, 1f)
                val level by animateFloatAsState(target, tween(110), label = "hudLevel")
                val tint = content.accent
                Split(
                    emerge,
                    leading = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusIcon(content.kind, content.detail, tint, 18.dp)
                            Spacer(Modifier.width(6.dp))
                            AlertLabel(
                                if (content.kind == StatusKind.Brightness) "Bright" else content.title,
                                Color.White,
                            )
                        }
                    },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .width(58.dp)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(level)
                                        .clip(CircleShape)
                                        .background(tint),
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            SmallLabel(content.detail, tint)
                        }
                    },
                )
            }

            // A watch or accessory: its symbol and name left, Connected right.
            StatusKind.Bluetooth -> Split(
                emerge,
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PopIn { StatusIcon(content.kind, content.detail, content.accent, 18.dp) }
                        Spacer(Modifier.width(6.dp))
                        AlertLabel(content.detail.substringAfter("\u00b7 "), Color.White)
                    }
                },
                trailing = { AlertLabel(content.title, content.accent) },
            )

            else -> Split(
                emerge,
                leading = { PopIn { StatusIcon(content.kind, content.detail, content.accent, 20.dp) } },
                trailing = { AlertLabel(content.title, Color.White) },
            )
        }

        is IslandContent.Charging -> {
            val colour = if (content.paused) IosOrange else chargeColor(content.percent, content.full)
            Split(
                emerge,
                leading = {
                    AlertLabel(
                        when {
                            content.full -> "Charged"
                            content.paused -> "On Hold"
                            content.wireless -> "Wireless"
                            else -> "Charging"
                        },
                        Color.White,
                    )
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlertLabel("${content.percent}%", colour)
                        Spacer(Modifier.width(6.dp))
                        FillingBattery(content.percent, colour, 13.dp, bolt = !content.full && !content.paused)
                    }
                },
            )
        }

        // Recording starts as the wider pill: the red dot left, the time right.
        is IslandContent.Live -> if (content.kind == LiveKind.Recording) {
            Split(
                emerge,
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulsingDot(content.accent, 16.dp)
                        Spacer(Modifier.width(6.dp))
                        AlertLabel("Recording", Color.White)
                    }
                },
                trailing = { AlertLabel(liveShortText(content), content.accent) },
            )
        } else {
            CompactBody(content, emerge)
        }

        else -> CompactBody(content, emerge)
    }
}

/** What sits in the split-off bubble. */
@Composable
private fun BubbleContent(content: IslandContent) {
    when (content) {
        IslandContent.Idle -> Unit
        is IslandContent.Music ->
            if (content.artwork != null) {
                Artwork(content.artwork, 24.dp, 12.dp)
            } else {
                Waveform(content.accent, 3, 13.dp, content.playing)
            }
        is IslandContent.Call -> Glyph(GlyphKind.Answer, if (content.onHold) IosOrange else IosGreen, 15.dp)
        is IslandContent.Timer -> {
            val remaining by rememberRemaining(content)
            TimerRing(remaining.toFloat() / content.totalMs.coerceAtLeast(1L), IosOrange, 20.dp)
        }
        is IslandContent.Stopwatch -> Glyph(GlyphKind.Clock, if (content.running) IosOrange else MutedWhite, 16.dp)
        is IslandContent.Status -> StatusIcon(content.kind, content.detail, content.accent, 15.dp)
        is IslandContent.Charging -> if (content.paused) {
            Glyph(GlyphKind.Pause, IosOrange, 13.dp)
        } else {
            Bolt(chargeColor(content.percent, content.full), 14.dp, false)
        }
        is IslandContent.Notice -> Artwork(content.icon, 22.dp, 11.dp, description = content.app)
        is IslandContent.Live -> LiveBubble(content)
    }
}

/* ------------------------------------------------------------------ */
/* Expanded card                                                       */
/* ------------------------------------------------------------------ */

@Composable
private fun Expanded(
    content: IslandContent,
    onAction: (IslandAction) -> Unit,
    onSeek: (Long) -> Unit,
    onCloseDrawer: () -> Unit = {},
    onNoticeReplyChange: (Boolean) -> Unit = {},
) {
    when (content) {
        IslandContent.Idle -> ExpandedIdleDrawer(onAction, onCloseDrawer)

        is IslandContent.Music -> ExpandedMusic(content, onAction, onSeek)
        is IslandContent.Call -> ExpandedCall(content, onAction)
        is IslandContent.Charging -> ExpandedCharging(content)
        is IslandContent.Timer -> ExpandedTimer(content, onAction)
        is IslandContent.Stopwatch -> ExpandedStopwatch(content, onAction)
        is IslandContent.Notice -> ExpandedNotice(content, onAction, showActions = true, onReplyOpenChange = onNoticeReplyChange)
        is IslandContent.Status -> ExpandedStatus(content, onAction)
        is IslandContent.Live -> ExpandedLive(content, onAction)
    }
}

/** Quick utility drawer when the resting island is tapped. */
@Composable
private fun ExpandedIdleDrawer(onAction: (IslandAction) -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CardSide - 2.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DrawerTile("Stopwatch", IosOrange.copy(alpha = 0.24f), IosOrange, GlyphKind.Clock) {
            onClose()
            onAction(IslandAction.StartStopwatch)
        }
        DrawerTextTile("5m Timer", Color(0xFF0A84FF).copy(alpha = 0.24f), Color(0xFF0A84FF), "5m") {
            onClose()
            onAction(IslandAction.StartQuickTimer5m)
        }
        DrawerTile("Torch", Color(0xFFFFD60A).copy(alpha = 0.22f), Color(0xFFFFD60A), GlyphKind.Torch) {
            onClose()
            onAction(IslandAction.ToggleTorch)
        }
        if (!com.liquidglass.suite.BuildConfig.PLAY_STORE) {
            DrawerTextTile("Shot", Color.White.copy(alpha = 0.16f), Color.White, "\u25A3") {
                onClose()
                onAction(IslandAction.Screenshot)
            }
        }
    }
}

@Composable
private fun DrawerTile(
    label: String,
    bg: Color,
    fg: Color,
    glyph: GlyphKind,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(glyph, 46.dp, bg, iconColor = fg, onClick = onClick)
        Spacer(Modifier.height(5.dp))
        Text(label, color = MutedWhite, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun DrawerTextTile(
    label: String,
    bg: Color,
    fg: Color,
    badge: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(badge, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = TabularDigits)
        }
        Spacer(Modifier.height(5.dp))
        Text(label, color = MutedWhite, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * The iPhone Now Playing card in the island: small rounded artwork, song and
 * artist top left, the waveform in the artwork's colour top right, a scrub bar
 * with elapsed and remaining time, then rewind / play-pause / fast-forward in
 * the middle and AirPlay on the right.
 */
@Composable
private fun ExpandedMusic(
    content: IslandContent.Music,
    onAction: (IslandAction) -> Unit,
    onSeek: (Long) -> Unit,
) {
    val position = rememberLivePosition(content)
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = CardSide, end = CardSide, top = 20.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            key(content.title) { PopIn(from = 0.7f) { Artwork(content.artwork, 52.dp, 12.dp) } }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = content.title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = content.artist,
                    color = MutedWhite,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Where the sound plays: Phone, or the buds / speaker (tap AirPlay to change).
                val output by AudioRoute.output.collectAsState()
                val battery by AudioRoute.battery.collectAsState()
                val outputText = if (battery != null) "$output \u00b7 $battery%" else output
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(GlyphKind.AirPlay, content.accent, 11.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = outputText,
                        color = content.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Waveform(content.accent, 6, 22.dp, content.playing)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatTime(position),
                color = MutedWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                style = TabularDigits,
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) { ScrubBar(position, content.durationMs, Color.White, onSeek) }
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (content.durationMs > 0) "-" + formatTime((content.durationMs - position).coerceAtLeast(0L)) else "--:--",
                color = MutedWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                style = TabularDigits,
            )
        }

        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Controls land one after another, left to right.
                PopIn(delayMs = 110L, from = 0.6f) {
                    PlainButton(GlyphKind.Prev, 30.dp) { onAction(IslandAction.Previous) }
                }
                Spacer(Modifier.width(26.dp))
                PopIn(delayMs = 150L, from = 0.6f) {
                    PlainButton(if (content.playing) GlyphKind.Pause else GlyphKind.Play, 34.dp) {
                        onAction(IslandAction.PlayPause)
                    }
                }
                Spacer(Modifier.width(26.dp))
                PopIn(delayMs = 190L, from = 0.6f) {
                    PlainButton(GlyphKind.Next, 30.dp) { onAction(IslandAction.Next) }
                }
            }
            // ☆ on the left (the player's own Like / Favourite), AirPlay on the right.
            Box(Modifier.align(Alignment.CenterStart)) {
                PopIn(delayMs = 90L, from = 0.6f) {
                    PlainButton(
                        if (content.liked) GlyphKind.StarFilled else GlyphKind.Star,
                        22.dp,
                        tint = if (content.liked) content.accent else Color.White.copy(alpha = 0.86f),
                    ) { onAction(IslandAction.ToggleLike) }
                }
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                PopIn(delayMs = 230L, from = 0.6f) {
                    PlainButton(GlyphKind.AirPlay, 22.dp, tint = Color.White.copy(alpha = 0.86f)) {
                        onAction(IslandAction.Cast)
                    }
                }
            }
        }
    }
}

/** A bare white glyph with a generous touch area, like the iOS media controls. */
@Composable
private fun PlainButton(kind: GlyphKind, size: Dp, tint: Color = Color.White, onClick: () -> Unit) {
    AccessibleIconButton(
        label = glyphAccessibilityLabel(kind),
        visualSize = size + 14.dp,
        onClick = onClick,
    ) {
        Glyph(kind, tint, size)
    }
}

/**
 * iOS call card: one row with the caller's photo, a small grey line ("mobile"
 * while ringing, the call time once answered) above the name, and the round
 * red / green buttons on the right.
 */
@Composable
private fun ExpandedCall(content: IslandContent.Call, onAction: (IslandAction) -> Unit) {
    if (content.incoming) {
        CallHeader(content, onAction, Modifier.fillMaxSize().padding(horizontal = CardSide - 4.dp, vertical = 14.dp))
        return
    }
    // iPhone in-call card: who and how long on top, then Mute, Speaker, Hold and the red End.
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = CardSide - 4.dp, end = CardSide - 4.dp, top = 16.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        CallHeader(content, onAction, Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PopIn(delayMs = 100L, from = 0.5f) {
                CallControl(
                    label = if (content.muted) "Unmute" else "Mute",
                    on = content.muted,
                    onClick = { onAction(IslandAction.CallMute) },
                ) { tint -> EventGlyph(if (content.muted) EventIcon.MicOff else EventIcon.Mic, tint, 20.dp) }
            }
            PopIn(delayMs = 140L, from = 0.5f) {
                CallControl(
                    label = "Speaker",
                    on = content.speaker,
                    onClick = { onAction(IslandAction.CallSpeaker) },
                ) { tint -> EventGlyph(EventIcon.Speaker, tint, 20.dp) }
            }
            PopIn(delayMs = 180L, from = 0.5f) {
                CallControl(
                    label = if (content.onHold) "Resume" else "Hold",
                    on = content.onHold,
                    onClick = { onAction(IslandAction.CallHold) },
                ) { tint -> Glyph(GlyphKind.Pause, tint, 18.dp) }
            }
            PopIn(delayMs = 220L, from = 0.5f) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RoundButton(GlyphKind.Decline, 44.dp, Red, iconColor = Color.White) {
                        onAction(IslandAction.Decline)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text("End", color = MutedWhite, fontSize = 10.sp)
                }
            }
        }
    }
}

/** Photo, the small grey line (\"mobile\" or the call time) and the name; Decline / Answer while ringing. */
@Composable
private fun CallHeader(content: IslandContent.Call, onAction: (IslandAction) -> Unit, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val photo = content.photo
        if (photo != null) {
            PopIn(from = 0.6f) { Artwork(photo, 48.dp, 24.dp) }
        } else {
            PopIn(from = 0.6f) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFA5A9B4), Color(0xFF6E727C)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = content.name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = when {
                    content.incoming -> "mobile"
                    content.onHold -> "On Hold"
                    else -> formatTime(rememberCallElapsed(content))
                },
                color = when {
                    content.incoming -> MutedWhite
                    content.onHold -> IosOrange
                    else -> Green
                },
                fontSize = 13.sp,
                style = TabularDigits,
            )
            Text(
                text = content.name,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        if (content.incoming) {
            PopIn(delayMs = 120L, from = 0.5f) {
                RoundButton(GlyphKind.Decline, 48.dp, Red, iconColor = Color.White) {
                    onAction(IslandAction.Decline)
                }
            }
            Spacer(Modifier.width(12.dp))
            PopIn(delayMs = 170L, from = 0.5f) {
                RoundButton(GlyphKind.Answer, 48.dp, Green, iconColor = Color.White) {
                    // Answer tries the phone app's own button, then Android, then its call screen.
                    onAction(IslandAction.Answer)
                }
            }
        } else if (content.muted) {
            EventGlyph(EventIcon.MicOff, IosRed, 20.dp)
        } else {
            Waveform(Green, 5, 18.dp, !content.onHold)
        }
    }
}

/** A round grey call button that turns white when on, with its name underneath. */
@Composable
private fun CallControl(label: String, on: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by frameAnimate(if (pressed) 0.88f else 1f, FrameSpec.Spring(0.55f, 700f))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(if (on) Color.White else Color.White.copy(alpha = 0.18f))
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { icon(if (on) Color.Black else Color.White) }
        Spacer(Modifier.height(3.dp))
        Text(label, color = MutedWhite, fontSize = 10.sp, maxLines = 1)
    }
}

/** iPhone-style charging row: the filling battery and what it is doing on the left, the big percentage on the right. */
@Composable
private fun ExpandedCharging(content: IslandContent.Charging) {
    val colour = if (content.paused) IosOrange else chargeColor(content.percent, content.full)
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CardSide, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopIn(delayMs = 80L) { FillingBattery(content.percent, colour, 26.dp, bolt = !content.full && !content.paused) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = when {
                    content.full -> "Charged"
                    content.paused -> "Charging On Hold"
                    content.wireless -> "Wireless Charging"
                    content.fast -> "Fast Charging"
                    else -> "Charging"
                },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = BatteryRules.chargeSubtitle(
                    full = content.full,
                    paused = content.paused,
                    wireless = content.wireless,
                    watts = content.watts,
                    etaText = content.etaText,
                ),
                color = MutedWhite,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "${content.percent}%",
            color = colour,
            fontSize = 34.sp,
            fontWeight = FontWeight.Light,
            style = TabularDigits,
            maxLines = 1,
        )
    }
}

/**
 * iPhone timer card: the orange pause (or play) button and the grey X on the
 * left, a small orange "Timer" over the big orange countdown on the right.
 */
@Composable
private fun ExpandedTimer(content: IslandContent.Timer, onAction: (IslandAction) -> Unit) {
    val remaining by rememberRemaining(content)
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CardSide - 2.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopIn(delayMs = 90L, from = 0.5f) {
            RoundButton(
                if (content.paused) GlyphKind.Play else GlyphKind.Pause,
                50.dp,
                IosOrange.copy(alpha = 0.26f),
                iconColor = IosOrange,
            ) { onAction(IslandAction.PauseTimer) }
        }
        Spacer(Modifier.width(12.dp))
        PopIn(delayMs = 130L, from = 0.5f) {
            RoundButton(GlyphKind.Close, 50.dp, Color.White.copy(alpha = 0.2f), iconColor = Color.White) {
                onAction(IslandAction.CancelTimer)
            }
        }
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (content.paused) "Paused" else "Timer",
                color = IosOrange,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = formatTime(remaining),
                color = IosOrange.copy(alpha = if (content.paused) 0.7f else 1f),
                fontSize = 40.sp,
                fontWeight = FontWeight.Light,
                style = TabularDigits,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ExpandedStopwatch(content: IslandContent.Stopwatch, onAction: (IslandAction) -> Unit) {
    val elapsed by rememberStopwatchElapsed(content)
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CardSide - 2.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PopIn(delayMs = 90L, from = 0.5f) {
                RoundButton(
                    if (content.running) GlyphKind.Pause else GlyphKind.Play,
                    50.dp,
                    IosOrange.copy(alpha = 0.26f),
                    iconColor = IosOrange,
                ) { onAction(IslandAction.ToggleStopwatch) }
            }
            Spacer(Modifier.width(12.dp))
            PopIn(delayMs = 130L, from = 0.5f) {
                if (content.running) {
                    Box(
                        Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onAction(IslandAction.LapStopwatch) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Lap", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    RoundButton(GlyphKind.Close, 50.dp, Color.White.copy(alpha = 0.2f), iconColor = Color.White) {
                        onAction(IslandAction.ResetStopwatch)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (content.running) "Stopwatch" else "Paused",
                    color = IosOrange,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = StopwatchMath.formatExpanded(elapsed),
                    color = IosOrange.copy(alpha = if (content.running) 1f else 0.7f),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Light,
                    style = TabularDigits,
                    maxLines = 1,
                )
            }
        }
        val latestLap = content.laps.firstOrNull()
        if (latestLap != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Lap ${content.laps.size} \u00b7 ${StopwatchMath.formatExpanded(latestLap)}",
                color = MutedWhite,
                fontSize = 12.sp,
                style = TabularDigits,
                maxLines = 1,
            )
        }
    }
}

/** iPhone notification card: app icon, app name and "now", the sender in bold, message, and quick actions / inline reply. */
@Composable
private fun ExpandedNotice(
    content: IslandContent.Notice,
    onAction: (IslandAction) -> Unit,
    showActions: Boolean = true,
    onReplyOpenChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val actions = remember(content.key, showActions) {
        if (showActions) NotificationRelay.actionsFor(content.key).take(2) else emptyList()
    }
    var replying by remember(content.key) { mutableStateOf<NoticeAction?>(null) }
    var draft by remember(content.key) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(replying) {
        onReplyOpenChange(replying != null)
        if (replying != null) {
            delay(80L)
            runCatching { focusRequester.requestFocus() }
        }
    }
    DisposableEffect(content.key) {
        onDispose { onReplyOpenChange(false) }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .padding(start = CardSide - 4.dp, end = CardSide - 6.dp, top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PopIn(delayMs = 60L, from = 0.5f) { Artwork(content.icon, 44.dp, 11.dp, description = content.app) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                StaggerIn(0) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (content.count > 1) "${content.app} \u00b7 ${content.count} messages" else content.app,
                            color = MutedWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(text = "now", color = MutedWhite, fontSize = 12.sp)
                    }
                }
                if (content.lines.size >= 2) {
                    // One app posted several: one line per message, newest first.
                    StaggerIn(1) {
                        Column {
                            content.lines.take(NoticeLayout.MAX_GROUP_LINES).forEachIndexed { index, line ->
                                if (index > 0) Spacer(Modifier.height(2.dp))
                                Text(
                                    text = line,
                                    color = Color.White.copy(alpha = if (index == 0) 0.9f else 0.7f),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    maxLines = NoticeLayout.MAX_GROUP_LINE_LINES,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (content.behind > 0) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "+${content.behind} more",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                } else {
                    StaggerIn(1) {
                        Text(
                            text = content.title,
                            color = Color.White,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = NoticeLayout.MAX_TITLE_LINES,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (content.body.isNotEmpty()) {
                        StaggerIn(2) {
                            Text(
                                text = content.body,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                maxLines = NoticeLayout.MAX_BODY_LINES,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            PopIn(delayMs = 240L, from = 0.6f) { Pill("Open") { onAction(IslandAction.OpenSource) } }
        }

        val reply = replying
        if (reply != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontFamily = AppFont),
                    cursorBrush = SolidColor(Color(0xFF0A84FF)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        val trimmed = draft.trim()
                        if (trimmed.isNotEmpty() && NoticeActions.perform(context, reply, trimmed)) {
                            replying = null
                            onReplyOpenChange(false)
                            Toast.makeText(context, "Sent", Toast.LENGTH_SHORT).show()
                            onAction(IslandAction.DismissNotice)
                        }
                    }),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    decorationBox = { inner ->
                        if (draft.isEmpty()) Text(reply.title, color = MutedWhite, fontSize = 14.sp)
                        inner()
                    },
                )
                AccessibleIconButton(
                    label = "Cancel reply",
                    visualSize = 28.dp,
                    background = Color.White.copy(alpha = 0.12f),
                    onClick = {
                        replying = null
                        onReplyOpenChange(false)
                    },
                ) { Text("\u2715", color = MutedWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.width(4.dp))
                AccessibleIconButton(
                    label = "Send reply",
                    visualSize = 28.dp,
                    enabled = draft.isNotBlank(),
                    background = if (draft.isBlank()) Color.White.copy(alpha = 0.15f) else Color(0xFF0A84FF),
                    onClick = {
                        val trimmed = draft.trim()
                        if (NoticeActions.perform(context, reply, trimmed)) {
                            replying = null
                            onReplyOpenChange(false)
                            Toast.makeText(context, "Sent", Toast.LENGTH_SHORT).show()
                            onAction(IslandAction.DismissNotice)
                        }
                    },
                ) { Text("\u2191", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
        } else if (actions.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { noticeAction ->
                    AccessibleTextButton(
                        label = noticeAction.title,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (noticeAction.isReply) {
                                replying = noticeAction
                            } else if (NoticeActions.perform(context, noticeAction, null)) {
                                onAction(IslandAction.DismissNotice)
                            }
                        },
                    ) {
                        Text(
                            noticeAction.title,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * iPhone system card (Silent Mode, torch, low battery, buds, codes …): the
 * symbol in a tinted circle on the left, what happened beside it, and the
 * button on the right.
 */
@Composable
private fun ExpandedStatus(content: IslandContent.Status, onAction: (IslandAction) -> Unit) {
    if (content.action == StatusAction.PlayMusic) {
        PlaySuggestion(content, onAction)
        return
    }
    if (content.kind == StatusKind.Torch && QuickSettings.torchMaxLevel > 1) {
        TorchCard(content, onAction)
        return
    }
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CardSide - 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PopIn(delayMs = 60L, from = 0.5f) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(content.accent.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                when (content.kind) {
                    StatusKind.Ringer -> RingingBell(content.accent, bellMode(content.title), 24.dp)
                    // Tap-to-pay: the tick draws itself in, like Apple Pay's "Done".
                    StatusKind.Payment -> DrawnTick(content.accent, 24.dp)
                    else -> StatusIcon(content.kind, content.detail, content.accent, 22.dp)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = content.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (content.detail.isNotBlank()) {
                Text(
                    text = content.detail,
                    color = MutedWhite,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (content.level != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(content.level.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(content.accent),
                    )
                }
            }
        }
        val action = content.action
        if (action != null) {
            Spacer(Modifier.width(10.dp))
            PopIn(delayMs = 200L, from = 0.6f) {
                Pill(
                    when (action) {
                        StatusAction.TurnOffTorch -> "Turn off"
                        StatusAction.CopyCode -> "Copy"
                        else -> "Dismiss"
                    }
                ) {
                    onAction(
                        when (action) {
                            StatusAction.TurnOffTorch -> IslandAction.ToggleTorch
                            StatusAction.CopyCode -> IslandAction.CopyCode
                            else -> IslandAction.DismissStatus
                        }
                    )
                }
            }
        }
    }
}

/** A tick that draws itself in. */
@Composable
private fun DrawnTick(color: Color, size: Dp) {
    val progress by frameAnimate(1f, FrameSpec.Tween(420, delayMs = 160))
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val a = Offset(w * 0.2f, h * 0.52f)
        val b = Offset(w * 0.42f, h * 0.74f)
        val c = Offset(w * 0.82f, h * 0.28f)
        val stroke = w * 0.13f
        val first = (progress / 0.4f).coerceIn(0f, 1f)
        val second = ((progress - 0.4f) / 0.6f).coerceIn(0f, 1f)
        drawLine(color, a, Offset(a.x + (b.x - a.x) * first, a.y + (b.y - a.y) * first), stroke, StrokeCap.Round)
        if (second > 0f) {
            drawLine(color, b, Offset(b.x + (c.x - b.x) * second, b.y + (c.y - b.y) * second), stroke, StrokeCap.Round)
        }
    }
}

/**
 * iPhone flashlight card: the big torch symbol, On, and a brightness bar you
 * drag (phones that can dim the torch), with Turn off.
 */
@Composable
private fun TorchCard(content: IslandContent.Status, onAction: (IslandAction) -> Unit) {
    val context = LocalContext.current
    val max = QuickSettings.torchMaxLevel.coerceAtLeast(1)
    var level by remember { mutableFloatStateOf(QuickSettings.torchLevel.toFloat() / max) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = CardSide - 4.dp, end = CardSide - 4.dp, top = 16.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PopIn(delayMs = 60L, from = 0.5f) {
                Box(
                    Modifier.size(44.dp).background(content.accent.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Glyph(GlyphKind.Torch, content.accent, 22.dp) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Flashlight", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("On \u00b7 ${(level * 100).roundToInt()}%", color = MutedWhite, fontSize = 13.sp, style = TabularDigits)
            }
            PopIn(delayMs = 200L, from = 0.6f) { Pill("Turn off") { onAction(IslandAction.ToggleTorch) } }
        }
        // Drag (or tap) along the bar to set the brightness.
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .pointerInput(max) {
                    fun set(x: Float) {
                        val f = (x / size.width).coerceIn(1f / max, 1f)
                        level = f
                        QuickSettings.setTorchLevel(context, (f * max).roundToInt())
                    }
                    detectTapGestures { set(it.x) }
                }
                .pointerInput(max) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width).coerceIn(1f / max, 1f)
                        level = f
                        QuickSettings.setTorchLevel(context, (f * max).roundToInt())
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(maxWidth * level)
                    .background(
                        Brush.horizontalGradient(listOf(content.accent.copy(alpha = 0.55f), content.accent)),
                        RoundedCornerShape(15.dp),
                    ),
            )
            Box(Modifier.fillMaxSize().padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
                Glyph(GlyphKind.Torch, Color.Black.copy(alpha = 0.7f), 16.dp)
            }
        }
    }
}

private fun statusGlyph(kind: StatusKind): GlyphKind = when (kind) {
    StatusKind.LowBattery -> GlyphKind.Battery
    StatusKind.Torch -> GlyphKind.Torch
    StatusKind.Ringer -> GlyphKind.Bell
    StatusKind.Headset -> GlyphKind.Headset
    StatusKind.Vpn -> GlyphKind.Shield
    StatusKind.TimerDone -> GlyphKind.Clock
    StatusKind.Code -> GlyphKind.Key
    StatusKind.Focus -> GlyphKind.Moon
    StatusKind.Unplugged -> GlyphKind.Battery
    StatusKind.Bluetooth, StatusKind.Hotspot, StatusKind.Payment, StatusKind.FindMy,
    StatusKind.Volume, StatusKind.Brightness,
    -> GlyphKind.Shield
}

@Composable
private fun rememberStopwatchElapsed(stopwatch: IslandContent.Stopwatch): State<Long> {
    val state = remember(stopwatch) {
        mutableLongStateOf(stopwatch.elapsedAt(SystemClock.elapsedRealtime()))
    }
    val screenOn by ScreenState.on.collectAsState()
    LaunchedEffect(stopwatch, screenOn) {
        state.longValue = stopwatch.elapsedAt(SystemClock.elapsedRealtime())
        if (!stopwatch.running || !screenOn) return@LaunchedEffect
        while (true) {
            delay(80L)
            state.longValue = stopwatch.elapsedAt(SystemClock.elapsedRealtime())
        }
    }
    return state
}

/* ------------------------------------------------------------------ */
/* Live values                                                         */
/* ------------------------------------------------------------------ */

@Composable
private fun rememberRemaining(timer: IslandContent.Timer): State<Long> {
    val endsAt = timer.endsAt
    val paused = timer.pausedLeftMs
    val remaining = remember(endsAt, paused) {
        mutableLongStateOf(if (paused >= 0L) paused else IslandMath.remaining(endsAt, SystemClock.elapsedRealtime()))
    }
    LaunchedEffect(endsAt, paused) {
        if (paused >= 0L) return@LaunchedEffect
        while (remaining.longValue > 0L) {
            delay(250L)
            remaining.longValue = IslandMath.remaining(endsAt, SystemClock.elapsedRealtime())
        }
    }
    return remaining
}

/** Extrapolates the player's last reported position, so the bar moves smoothly between reports. */
@Composable
private fun rememberLivePosition(content: IslandContent.Music): Long {
    fun now() = IslandMath.livePosition(
        positionMs = content.positionMs,
        updatedAt = content.positionUpdatedAt,
        speed = content.speed,
        playing = content.playing,
        durationMs = content.durationMs,
        now = SystemClock.elapsedRealtime(),
    )
    var position by remember(content) { mutableLongStateOf(now()) }
    // Only ticks while the screen is on (no wake-ups in the pocket).
    val screenOn by ScreenState.on.collectAsState()
    LaunchedEffect(content, screenOn) {
        position = now()
        if (!content.playing || !screenOn) return@LaunchedEffect
        while (true) {
            delay(250L)
            position = now()
        }
    }
    return position
}

/** Call duration that keeps counting, instead of a value frozen at the last recomposition. */
@Composable
private fun rememberCallElapsed(content: IslandContent.Call): Long {
    var elapsed by remember(content.startedAt) {
        mutableLongStateOf(IslandMath.elapsedSince(content.startedAt, SystemClock.elapsedRealtime()))
    }
    val screenOn by ScreenState.on.collectAsState()
    LaunchedEffect(content.startedAt, screenOn) {
        elapsed = IslandMath.elapsedSince(content.startedAt, SystemClock.elapsedRealtime())
        if (content.startedAt <= 0L || !screenOn) return@LaunchedEffect
        while (true) {
            delay(500L)
            elapsed = IslandMath.elapsedSince(content.startedAt, SystemClock.elapsedRealtime())
        }
    }
    return elapsed
}

private fun formatTime(ms: Long): String = IslandMath.formatTime(ms)
