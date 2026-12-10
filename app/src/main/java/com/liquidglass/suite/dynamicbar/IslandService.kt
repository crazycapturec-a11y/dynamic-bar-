package com.liquidglass.suite.dynamicbar

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import android.annotation.SuppressLint
import android.util.Log
import android.os.SystemClock
import android.os.Looper
import android.os.Handler
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.liquidglass.suite.MainActivity
import com.liquidglass.suite.R
import com.liquidglass.suite.dynamicbar.sources.BatteryWatcher
import com.liquidglass.suite.dynamicbar.sources.MediaActions
import com.liquidglass.suite.dynamicbar.sources.PhoneWatcher
import com.liquidglass.suite.dynamicbar.sources.StatusPills
import com.liquidglass.suite.launcher.BannerQueue
import com.liquidglass.suite.launcher.OverlayBanners
import com.liquidglass.suite.lockscreen.DepthCaptureService
import com.liquidglass.suite.lockscreen.LockTrigger
import com.liquidglass.suite.standby.StandByTrigger
import com.liquidglass.suite.ui.LiquidGlassTheme
import com.liquidglass.suite.ui.NormalMotion
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Hosts the island in a system overlay window. The window starts at the very
 * top of the display and lays itself out in the cutout band, so the resting
 * pill sits exactly where the camera hole is instead of floating below it.
 */
class IslandService : Service() {

    private var windowManager: WindowManager? = null
    private var composeView: OverlayRoot? = null
    private var overlayOwner: OverlayOwner? = null
    private var recomposer: Recomposer? = null
    private var recomposerJob: Job? = null
    private var params: WindowManager.LayoutParams? = null
    /** The orientation [anchor] was read in. */
    private var anchorOrientation = -1
    private var scope: CoroutineScope? = null
    private var anchor: IslandAnchor? = null
    /** Screen width [anchor] was read at, so a display-size change can re-anchor. */
    private var anchorScreenWidth = 0
    /** Centre of a cutout reading we ignored once; the same value twice is believed. */
    private var pendingAnchorX: Int? = null
    private var bannerView: ComposeView? = null
    private var bannerParams: WindowManager.LayoutParams? = null
    /** The upright island on the side camera while the phone is sideways. */
    private val sidePill by lazy { SidePill(this) }
    private val callBar by lazy { CallBar(this) }
    /** The idle island is hidden (the "hide when idle" setting). */
    private var idleHidden = false

    /**
     * v1.54 "dancing" fix, now used for every overlay type (v1.58). Resizing the
     * island's window made Android draw the old picture at the new window's left
     * edge for a few frames, so the island jumped left and slid back to the
     * camera every time it opened, closed or a notification came. The drawing
     * window is now always as wide as the screen and never changes width, and it
     * lets every touch through; a separate invisible window, just the size of
     * the island, takes the island's touches and hands them to it. Until v1.58
     * this only applied while the depth helper was bound, so every other phone
     * still resized the window on each change and still danced.
     */
    private var fixedWidth = false
    private var attachedWindowType = 0
    private var attachHost: Context? = null
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val retrySteadyRunnable = Runnable { retrySteady() }
    private var touchView: TouchProxy? = null
    /** The Compose view inside [composeView]. */
    private var islandView: ComposeView? = null
    private var touchParams: WindowManager.LayoutParams? = null
    private var touchWidth = 0
    private var touchHeight = 0
    private var islandFocusable = false

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ForegroundServiceType") // Declared with foregroundServiceType="specialUse" in main/AndroidManifest.xml; Lint misses it when a flavor manifest overlay defines <application>.
    override fun onCreate() {
        super.onCreate()
        IslandPrefs.init(this)
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        )
        runningFlag.value = true

        BatteryWatcher.start(this)
        QuickSettings.watchTorch(this)
        attachOverlay()
        // Helpers out of the way while a game is in front, back 5 s after it.
        GameMode.start(this)
        AppHideWatch.start(this)

        LockTrigger.start(this)
        // Manifest receivers never get POWER_CONNECTED on Android 8+, so the
        // StandBy trigger lives here, registered at runtime.
        StandByTrigger.register(this)

        val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = coroutineScope
        coroutineScope.launch {
            combine(IslandPrefs.geometry, IslandPrefs.autoAnchor, IslandPrefs.autoSize) { geometry, _, _ -> geometry }
                .collect {
                    applyGeometry(it)
                    sidePill.refresh()
                    com.liquidglass.suite.ui.EdgeStrips.refresh()
                }
        }

        // The accessibility helper connecting (or going away) moves the island
        // between an app overlay and an accessibility overlay. Only the latter
        // sits above the status bar, where the island has to be touchable.
        coroutineScope.launch {
            DepthCaptureService.connected.collect {
                val host = DepthCaptureService.overlayContext()
                val decision = IslandOverlayRules.decideRebuild(
                    attachedType = attachedWindowType,
                    typeAccessibility = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    typeAppOverlay = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    hasHost = host != null,
                    hostChanged = host != null && attachHost !== host,
                    fixedWidth = fixedWidth,
                    steadyRetries = steadyRetries,
                    maxSteadyRetries = MAX_STEADY_RETRIES,
                )
                if (!decision.rebuild) return@collect
                if (decision.resetRetries) steadyRetries = 0
                if (decision.consumeRetry) steadyRetries++
                IslandMotionLog.note(decision.reason)
                detachOverlay()
                attachOverlay()
            }
        }

        // If EdgeStrips had to re-add a strip later (strips.size < 2 at boot),
        // re-attach the accessibility overlay so the island stays above both strips.
        coroutineScope.launch {
            com.liquidglass.suite.ui.EdgeStrips.rebuilt.drop(1).collect {
                if (attachedWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY &&
                    DepthCaptureService.overlayContext() != null
                ) {
                    IslandMotionLog.note("strips re-added: keeping island above strips")
                    detachOverlay()
                    attachOverlay()
                }
            }
        }

        // The green call bar: shown in a call, away from the call screen.
        coroutineScope.launch {
            combine(IslandController.callNow, ForegroundApp.pkg, IslandPrefs.callBar) { call, front, style ->
                Triple(call?.let { it.incoming to it.startedAt }, ForegroundApp.isCallScreen(front), style)
            }
                .distinctUntilChanged()
                .collect { callBar.refresh() }
        }

        // "Hide when idle" and auto-hide in apps also apply to the sideways pill.
        coroutineScope.launch {
            combine(
                IslandPrefs.hideWhenIdle,
                IslandController.content,
                AppHideWatch.hidden,
            ) { hide, content, appHide -> Triple(hide, content is IslandContent.Idle, appHide) }
                .distinctUntilChanged()
                .collect { sidePill.refresh() }
        }

        // A helper's switch can show ON while Android has stopped it (after an
        // error, or an update). Then the panels and the switches stop working, so
        // say so in our notification and put both helpers back ourselves when
        // Android lets the app write that list (secure settings, granted once over
        // USB). Otherwise the notification keeps saying what to do.
        coroutineScope.launch {
            var shown = false
            var lastRepair = 0L
            var stuckChecks = 0
            while (true) {
                val stopped = com.liquidglass.suite.ui.HelperRepair.stopped(this@IslandService)
                val anyoneStopped = stopped.isNotEmpty()
                if (anyoneStopped != shown) {
                    shown = anyoneStopped
                    runCatching {
                        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                            .notify(NOTIFICATION_ID, buildNotification(helperStopped = anyoneStopped))
                    }
                }
                // Two checks in a row, so a helper that is only mid-connect is left alone.
                stuckChecks = if (anyoneStopped) stuckChecks + 1 else 0
                val now = android.os.SystemClock.uptimeMillis()
                if (stuckChecks >= 2 && com.liquidglass.suite.ui.HelperRepair.possible(this@IslandService) &&
                    now - lastRepair > 60_000L
                ) {
                    lastRepair = now
                    stuckChecks = 0
                    val results = com.liquidglass.suite.ui.HelperRepair.repairStopped(this@IslandService)
                    if (com.liquidglass.suite.ui.HelperRepair.stopped(this@IslandService).isEmpty()) {
                        shown = false
                        runCatching {
                            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                                .notify(NOTIFICATION_ID, buildNotification(helperStopped = false))
                        }
                    }
                    if (results.isNotEmpty()) {
                        com.liquidglass.suite.ui.HelperLog.note(
                            this@IslandService,
                            "Repair by the app: " + results.joinToString { "${it.first.title}=${it.second}" },
                        )
                    }
                }
                kotlinx.coroutines.delay(5_000L)
            }
        }

        // "Hide in screenshots": FLAG_SECURE keeps the island out of every
        // screenshot and screen recording, switched live.
        coroutineScope.launch {
            IslandPrefs.hideInScreenshots.drop(1).collect { hide ->
                setSecure(composeView, params, hide)
                setSecure(bannerView, bannerParams, hide)
            }
        }


        // Inline Reply on a banner needs the keyboard, so its window takes focus
        // only while the reply field is open.
        coroutineScope.launch {
            BannerQueue.wantsFocus.collect { focus -> setBannerFocusable(focus) }
        }

        // Inline Reply inside the Island's expanded notification needs keyboard focus too.
        coroutineScope.launch {
            IslandController.wantsFocus.collect { focus -> setIslandFocusable(focus) }
        }

        // The Calls switch starts and stops the phone watcher live.
        coroutineScope.launch {
            IslandPrefs.calls.collect { on ->
                if (on) PhoneWatcher.start(this@IslandService) else PhoneWatcher.stop()
            }
        }

        // Charging / battery switches apply to the current reading straight away.
        coroutineScope.launch {
            combine(IslandPrefs.charging, IslandPrefs.batteryAlerts) { _, _ -> Unit }
                .collect { BatteryWatcher.reapply() }
        }

        // Start, stop or restart the extra pills whenever their switches change.
        coroutineScope.launch {
            combine(
                listOf(
                    IslandPrefs.pills,
                    IslandPrefs.ringerPill,
                    IslandPrefs.torchPill,
                    IslandPrefs.vpnPill,
                    IslandPrefs.headsetPill,
                    IslandPrefs.playSuggestion,
                    com.liquidglass.suite.notify.SmartPrefs.focusPill,
                    com.liquidglass.suite.notify.SmartPrefs.privacyDots,
                    IslandPrefs.hudPill,
                )
            ) { v ->
                val pills = v[0]
                // Re-run on any change (the list itself), on when anything is wanted.
                v.toList() to ((pills && (v[1] || v[2] || v[3] || v[4] || v[6] || v[8])) || v[5] || v[7])
            }.collect { (_, on) ->
                StatusPills.stop(this@IslandService)
                if (on) StatusPills.start(this@IslandService)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation moves the camera hole; re-read it and re-anchor the pill.
        // Samsung sends many other config changes too (keyboard, edge panel,
        // multi-window, dark mode), and the cutout reading can differ slightly
        // between them for the same hole. Only a rotation or a display-size
        // change may move the island; anything else has to repeat before it is
        // believed. See [AnchorRules].
        val rotated = newConfig.orientation != anchorOrientation
        anchor = chooseAnchor(CutoutAnchor.find(this), rotated)
        anchorOrientation = newConfig.orientation
        applyGeometry(IslandPrefs.geometry.value)
        applyOrientation()
        com.liquidglass.suite.ui.EdgeStrips.refresh()
    }

    /**
     * Decides whether a fresh cutout reading may replace the one in use.
     * A phone's camera hole does not move on its own: a reading that would shift
     * the pill sideways without a rotation is noise, and following it made the
     * island drift left and right on Samsung builds. Ignoring it keeps the pill
     * still; a reading that repeats is still taken, so a real change gets through.
     */
    private fun chooseAnchor(fresh: IslandAnchor, rotated: Boolean): IslandAnchor {
        val known = anchor
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        val verdict = AnchorRules.verdict(
            hasKnown = known != null,
            rotated = rotated,
            screenChanged = anchorScreenWidth != 0 && anchorScreenWidth != screenWidth,
            candidateHasCutout = fresh.cutout != null,
            previousCenterX = known?.centerX ?: fresh.centerX,
            candidateCenterX = fresh.centerX,
            tolerancePx = AnchorRules.tolerancePx(resources.displayMetrics.density),
            repeated = known != null && pendingAnchorX == fresh.centerX,
        )
        anchorScreenWidth = screenWidth
        if (known == null || verdict == AnchorRules.Verdict.Accept) {
            pendingAnchorX = null
            return fresh
        }
        pendingAnchorX = fresh.centerX
        IslandMotionLog.note(
            "cutout reading ignored: x ${known.centerX} -> ${fresh.centerX}, " +
                (if (fresh.cutout == null) "no cutout reported" else "not a rotation"),
        )
        return known
    }

    /**
     * Sideways, the island moves to the camera on the side as an upright pill
     * (see [SidePill]) and the normal island steps aside; upright again, the
     * normal island comes back.
     */
    private fun applyOrientation() {
        sidePill.refresh()
        callBar.refresh()
        val landscape = sidePill.landscape
        composeView?.visibility = if (landscape) android.view.View.INVISIBLE else android.view.View.VISIBLE
        setIslandTouchable(!idleHidden && !landscape)
        if (landscape) IslandController.requestCollapse()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope?.cancel()
        scope = null
        LockTrigger.stop(this)
        StandByTrigger.unregister(this)
        BatteryWatcher.stop(this)
        PhoneWatcher.stop()
        StatusPills.stop(this)
        AppHideWatch.stop(this)
        GameMode.stop()
        detachOverlay()
        runningFlag.value = false
        com.liquidglass.suite.ui.EdgeStrips.refresh()
        super.onDestroy()
    }

    private fun attachOverlay() {
        val host = DepthCaptureService.overlayContext()
        if (host == null && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val windowType = if (host != null) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        val manager = (host ?: this).getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = manager
        attachedWindowType = windowType
        attachHost = host
        IslandMotionLog.windowLayer =
            if (windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) "accessibility" else "app overlay"
        IslandMotionLog.touchable = true

        // Find the real camera hole instead of assuming a status bar height.
        val cutout = CutoutAnchor.find(this)
        anchor = cutout
        anchorOrientation = resources.configuration.orientation
        anchorScreenWidth = CutoutAnchor.screenSize(this).first
        pendingAnchorX = null

        val owner = OverlayOwner().also { it.attach() }
        overlayOwner = owner

        // The top-edge strips (our Control Centre / Notification Centre) now
        // belong to the accessibility helper itself: see EdgeStrips.

        val compose = ComposeView(this).apply {
            // Our own recomposer that always animates at normal speed: Samsung's
            // power saving (and "Remove animations") set Android's animation scale
            // to 0, which froze the waveform and skipped the Face ID animation.
            setParentCompositionContext(islandRecomposer())
            setContent {
                IslandOverlay(
                    onHidden = { hidden ->
                        idleHidden = hidden
                        setIslandTouchable(!hidden && !sidePill.landscape)
                    },
                    onWindowWidth = { px -> if (!fixedWidth) setIslandWidth(px) },
                    onTouchArea = { w, h -> setTouchArea(w, h) },
                )
            }
        }
        // Inside the steady window the island's view is as wide as the window,
        // so nothing is ever re-centred when the island changes size: Compose
        // centres it in the same frame it is drawn. (A wrap-content view was
        // re-centred a frame late, which showed as a small sideways bump on
        // every open and close.) The touch window is only proven to deliver
        // touches on accessibility overlays, so the app-overlay case keeps the
        // wrap-content, directly-touchable window it has always used.
        val steady = windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        val steadyWidth = steady
        // A tap anywhere outside the island folds it back to the resting pill.
        val view = OverlayRoot(
            this,
            onOutsideTouch = { IslandController.requestCollapse() },
            onTouchDown = { if (!fixedWidth) IslandMotionLog.recordTouch("island") },
        ).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                compose,
                FrameLayout.LayoutParams(
                    if (steadyWidth) FrameLayout.LayoutParams.MATCH_PARENT else FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL or Gravity.TOP,
                ),
            )
        }
        islandView = compose

        // The steady window is screen-wide and never resizes sideways: the
        // island is centred inside it and a small invisible window takes the
        // taps. Resizing an overlay window on every content change is what made
        // the island step left and right on One UI - the system paints the old
        // frame at the new window's left edge for a few frames.
        //
        // v1.58 enabled it for app overlays too and left such phones deaf: the
        // touch window is only proven to deliver touches on an accessibility
        // overlay, so an app overlay keeps a directly touchable window. See
        // attachTouch() for the fallback and applyGeometry() for the invariant
        // that keeps an app-overlay window touchable at all times.
        fixedWidth = steady
        val layout = WindowManager.LayoutParams(
            // Sized by hand anyway (see setIslandWidth), so start at the resting
            // bucket: no resize is needed for the first dot or glow either.
            if (fixedWidth) CutoutAnchor.screenSize(this).first else restingBucketWidth(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                (
                    if (fixedWidth) {
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    } else {
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                    }
                    ) or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "Lidox Dynamic Island"
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // Measure from the very top of the screen, not from below the status
            // bar: Android 11+ otherwise pushes overlay windows under the status
            // bar, which left the island hanging below the camera.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                isFitInsetsIgnoringVisibility = true
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }

            x = anchorOffsetX(cutout)
            y = restingY(IslandPrefs.geometry.value, cutout)
            if (IslandPrefs.hideInScreenshots.value) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        }

        // The green call bar goes in first, so the island is always above it.
        callBar.attach(manager, windowType) { content ->
            ComposeView(this).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setParentCompositionContext(islandRecomposer())
                setContent { content() }
            }
        }
        val added = runCatching { manager.addView(view, layout) }.isSuccess
        if (!added) {
            attachedWindowType = 0
            attachHost = null
            fixedWidth = false
            callBar.detach()
            owner.detach()
            overlayOwner = null
            stopSelf()
            return
        }

        composeView = view
        params = layout
        // Every real change of the window's size or place, for the Helper report.
        var lastSize = ""
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val size = "${v.width}x${v.height}"
            if (size != lastSize) {
                lastSize = size
                IslandMotionLog.window("size $size")
            }
        }
        if (fixedWidth) attachTouch(manager, windowType, host)
        IslandMotionLog.steady = fixedWidth
        if (fixedWidth) IslandMotionLog.fallback = ""
        IslandMotionLog.note(
            "island window added: " + if (fixedWidth) "steady screen-wide, taps via touch window" else "app overlay, follows the island, taps direct",
        )
        attachBanner(manager, windowType, owner)
        sidePill.attach(manager, windowType)
        applyOrientation()
        com.liquidglass.suite.ui.EdgeStrips.refresh()
    }

    /** The invisible window over the island that takes its touches (see [fixedWidth]). */
    @SuppressLint("RtlHardcoded")
    private fun attachTouch(manager: WindowManager, windowType: Int, hostContext: Context?) {
        val proxy = TouchProxy(
            hostContext ?: this,
            { composeView },
            onOutsideTouch = { IslandController.requestCollapse() },
            onTouchDown = { IslandMotionLog.recordTouch("touch-proxy") },
        )
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        val initialWidth = (if (touchWidth > 0) touchWidth else dp(140)).coerceIn(1, screenWidth)
        val initialHeight = (if (touchHeight > 0) touchHeight else dp(48)).coerceAtLeast(1)
        val draw = params
        val layout = WindowManager.LayoutParams(
            initialWidth,
            initialHeight,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "Lidox Island touch"
            // Plain screen pixels from the left, whatever the language direction.
            gravity = Gravity.TOP or Gravity.LEFT
            if (draw != null) {
                x = screenWidth / 2 + draw.x - initialWidth / 2
                y = draw.y
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                isFitInsetsIgnoringVisibility = true
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val result = runCatching { manager.addView(proxy, layout) }
        if (result.isSuccess) {
            touchView = proxy
            touchParams = layout
            IslandMotionLog.fallback = ""
            placeTouch()
        } else {
            val err = result.exceptionOrNull()
            val why = err?.let { "${it.javaClass.simpleName}: ${it.message ?: "refused"}" } ?: "refused"
            // No touch window: fall back to the island taking its own touches.
            fixedWidth = false
            IslandMotionLog.steady = false
            IslandMotionLog.fallback = "touch window refused ($why)"
            IslandMotionLog.note("touch window refused ($why): island follows its content again")
            runCatching { com.liquidglass.suite.ui.HelperLog.note(this, "Touch window refused: $why") }
            // Try once more shortly: the second window is sometimes refused while
            // the first is still settling, and being steady is what stops the dance.
            mainHandler.removeCallbacks(retrySteadyRunnable)
            mainHandler.postDelayed(retrySteadyRunnable, 1_200L)
            val fallbackDraw = params ?: return
            fallbackDraw.flags = (fallbackDraw.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()) or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            fallbackDraw.width = WindowManager.LayoutParams.WRAP_CONTENT
            islandView?.let { island ->
                island.layoutParams = (island.layoutParams as FrameLayout.LayoutParams).apply {
                    width = FrameLayout.LayoutParams.WRAP_CONTENT
                }
                island.requestLayout()
            }
            IslandMotionLog.touchable = true
            runCatching { manager.updateViewLayout(composeView, fallbackDraw) }
        }
    }

    /** The island's touch area changed size (it only changes when the island settles). */
    private fun setTouchArea(widthPx: Int, heightPx: Int) {
        touchWidth = widthPx
        touchHeight = heightPx
        placeTouch()
    }

    /**
     * The island must always be able to take a tap. A window is only allowed to
     * be touch-through while a touch window is actually in place to take the
     * taps; anything else is a pill that draws and animates but never answers,
     * which is exactly what v1.58 produced on phones without the depth helper.
     * Called before every geometry and touchability write, so a half-finished
     * fallback cannot leave the island deaf.
     */
    private fun ensureReachable() {
        if (islandFocusable || idleHidden || sidePill.landscape) return
        val draw = params ?: return
        val manager = windowManager ?: return
        if (fixedWidth && touchView != null) return
        val touchThrough = draw.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0
        // Touchable already: it may have a sized window (the resting bucket)
        // rather than a wrap-content one and still take its own taps.
        if (!touchThrough) return
        fixedWidth = false
        if (IslandMotionLog.fallback.isEmpty()) {
            IslandMotionLog.fallback = "no touch window in place"
        }
        draw.flags = (draw.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()) or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        draw.width = WindowManager.LayoutParams.WRAP_CONTENT
        islandView?.let { island ->
            runCatching {
                island.layoutParams = (island.layoutParams as FrameLayout.LayoutParams).apply {
                    width = FrameLayout.LayoutParams.WRAP_CONTENT
                }
                island.requestLayout()
            }
        }
        IslandMotionLog.steady = false
        IslandMotionLog.touchable = true
        IslandMotionLog.note("island made touchable again: no touch window was in place")
        runCatching { manager.updateViewLayout(composeView, draw) }
    }

    /**
     * Puts the touch window exactly over the island: centred where the drawing
     * window is centred (the screen centre plus the camera offset), at its top.
     */
    private fun placeTouch() {
        val view = touchView ?: return
        val layout = touchParams ?: return
        val draw = params ?: return
        val manager = windowManager ?: return
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        // Keep the drawing window as wide as the screen (rotation changes it).
        if (draw.width != screenWidth && fixedWidth) {
            IslandMotionLog.window("screen width ${draw.width} -> $screenWidth")
            draw.width = screenWidth
            runCatching { manager.updateViewLayout(composeView, draw) }
        }
        val width = (if (touchWidth > 0) touchWidth else dp(140)).coerceIn(1, screenWidth)
        // The drawing window's x is the pill's only horizontal control (the
        // window is screen-wide and centred, so a width mismatch cannot shift
        // it). If it ever disagrees with the anchor - some builds move overlay
        // windows themselves - put it back so the island stays centred on the
        // camera and the touch window keeps covering it.
        if (fixedWidth && anchorOrientation == resources.configuration.orientation) {
            val known = anchor ?: CutoutAnchor.find(this).also { anchor = it }
            val expectedX = anchorOffsetX(known)
            if (draw.x != expectedX) {
                IslandMotionLog.window("x ${draw.x} -> $expectedX (re-centred)")
                draw.x = expectedX
                runCatching { manager.updateViewLayout(composeView, draw) }
            }
        }
        val height = (if (touchHeight > 0) touchHeight else dp(48)).coerceAtLeast(1)
        val x = screenWidth / 2 + draw.x - width / 2
        val y = draw.y
        if (layout.width == width && layout.height == height && layout.x == x && layout.y == y) return
        layout.width = width
        layout.height = height
        layout.x = x
        layout.y = y
        runCatching { manager.updateViewLayout(view, layout) }
    }

    /**
     * iOS notification banners over any app: a full-width window just under the
     * status bar. It wraps its content, so with no banner it is 0 px tall and
     * touches go straight through.
     */
    private fun attachBanner(manager: WindowManager, windowType: Int, owner: OverlayOwner) {
        val compose = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setParentCompositionContext(islandRecomposer())
            setContent { LiquidGlassTheme { OverlayBanners() } }
        }
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            y = statusBarHeight() + dp(4).toInt()
            if (IslandPrefs.hideInScreenshots.value) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        }
        if (runCatching { manager.addView(compose, layout) }.isSuccess) {
            bannerView = compose
            bannerParams = layout
            BannerQueue.setAttached(true)
        }
    }

    /**
     * Sizes the island window to what the island needs. It used to wrap its
     * content, but Android caps a wrap-content window at its dialog width
     * (about 320 dp), so the open card was cut off at both sides.
     */
    /** The last width Compose asked for; applied once the island has settled. */
    private var wantedWidth = 0

    /**
     * Window width in the no-helper case.
     *
     * Compose asks for a new width on every frame of the opening and closing
     * spring. Each of those resizes makes the window manager lay the window out
     * at its new width before it repositions it, so the island is drawn half the
     * change to one side and snaps back - dozens of times per animation, which
     * is the "dancing".
     *
     * The window therefore only grows, in coarse steps, so an opening card is
     * never clipped but the system is asked to re-lay out a handful of times
     * instead of sixty. It shrinks once, [ShrinkDelay] after Compose has stopped
     * asking for a narrower size, while nothing is moving.
     */
    private fun setIslandWidth(widthPx: Int) {
        val view = composeView ?: return
        val layout = params ?: return
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        val width = widthPx.coerceIn(dp(40), screenWidth)
        wantedWidth = width
        val bucket = restingBucketWidth()
        when (IslandWindowWidth.decide(layout.width, width, bucket, WidthStep)) {
            IslandWindowWidth.Action.Grow -> {
                view.removeCallbacks(shrinkWindow)
                applyIslandWidth(view, layout, IslandWindowWidth.target(width, bucket, WidthStep))
            }
            IslandWindowWidth.Action.Shrink -> {
                view.removeCallbacks(shrinkWindow)
                view.postDelayed(shrinkWindow, ShrinkDelay)
            }
            IslandWindowWidth.Action.Hold -> view.removeCallbacks(shrinkWindow)
        }
    }

    /**
     * The width the small island always gets: the resting pill plus the room the
     * privacy dot, the Siri glow and a small pill need. The window is never
     * narrower than this, so those ambient changes do not resize it at all —
     * and a resize is what the system paints at the old left edge for a frame,
     * which reads as the island dancing sideways.
     */
    private fun restingBucketWidth(): Int {
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        val scale = IslandPrefs.widthScaleFor(
            IslandPrefs.geometry.value,
            IslandPrefs.autoSize.value,
            resources.configuration.screenWidthDp,
        )
        val resting = IslandSizing.RESTING_WIDTH_DP * scale * resources.displayMetrics.density
        return (resting + dp(RestingExtraDp)).toInt().coerceIn(dp(40), screenWidth)
    }

    /** Shrinks the window back to the resting bucket, after the motion. */
    private val shrinkWindow = Runnable {
        val view = composeView ?: return@Runnable
        val layout = params ?: return@Runnable
        val target = IslandWindowWidth.target(wantedWidth, restingBucketWidth(), WidthStep)
        if (target < layout.width) applyIslandWidth(view, layout, target)
    }

    private fun applyIslandWidth(
        view: android.view.View,
        layout: WindowManager.LayoutParams,
        width: Int,
    ) {
        layout.width = width
        IslandMotionLog.window("width set to $width (no helper)")
        runCatching { windowManager?.updateViewLayout(view, layout) }
    }

    /** How much the window may grow in one step; see [setIslandWidth]. */
    private val WidthStep by lazy { dp(48) }

    /** Room kept around the resting pill for the dot, the glow and a small pill. */
    private val RestingExtraDp = 40

    /** How often a bound helper may rebuild the window to get out of the fallback. */
    private var steadyRetries = 0

    /**
     * Rebuilds the window as the steady one when the helper is bound but the
     * touch window never took. Bounded, so a phone that always refuses it is not
     * rebuilt in a loop (that would be its own kind of dance).
     */
    private fun retrySteady() {
        if (fixedWidth || steadyRetries >= MAX_STEADY_RETRIES) return
        if (DepthCaptureService.overlayContext() == null) return
        steadyRetries++
        IslandMotionLog.note("retrying the steady window (${IslandMotionLog.fallback})")
        detachOverlay()
        attachOverlay()
    }

    /** How long the island must stay narrow before the window shrinks. */
    private val ShrinkDelay = 650L

    /** While the idle island is hidden, taps go straight to the app underneath. */
    private fun setIslandTouchable(touchable: Boolean) {
        if (islandFocusable) return
        if (touchable) ensureReachable()
        val view: android.view.View = (if (fixedWidth) touchView else composeView) ?: return
        val layout = (if (fixedWidth) touchParams else params) ?: return
        val flags = if (touchable) {
            layout.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            layout.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        IslandMotionLog.touchable = touchable
        if (flags == layout.flags) return
        layout.flags = flags
        runCatching { windowManager?.updateViewLayout(view, layout) }
    }

    private fun setSecure(view: android.view.View?, layout: WindowManager.LayoutParams?, secure: Boolean) {
        view ?: return
        layout ?: return
        val flags = if (secure) {
            layout.flags or WindowManager.LayoutParams.FLAG_SECURE
        } else {
            layout.flags and WindowManager.LayoutParams.FLAG_SECURE.inv()
        }
        if (flags == layout.flags) return
        layout.flags = flags
        runCatching { windowManager?.updateViewLayout(view, layout) }
    }

    private fun islandRecomposer(): Recomposer {
        recomposer?.let { return it }
        val context = AndroidUiDispatcher.CurrentThread + NormalMotion
        val created = Recomposer(context)
        // If the island's composition ever dies (an error in an effect or a tap
        // handler), it would sit there frozen and ignore every touch. Rebuild it.
        val heal = CoroutineExceptionHandler { _, error ->
            Log.w("IslandService", "Island stopped; rebuilding it", error)
            noteIslandStop(error)
            rebuildSoon(created)
        }
        val job = CoroutineScope(context + heal).launch { created.runRecomposeAndApplyChanges() }
        job.invokeOnCompletion { cause ->
            if (cause != null && cause !is CancellationException) {
                noteIslandStop(cause)
                rebuildSoon(created)
            }
        }
        recomposerJob = job
        recomposer = created
        return created
    }

    /**
     * Records why the island's composition stopped, in the Helper report, where
     * the user can copy it: the exception class, its message and the first
     * frames. Without this a recovering island leaves no trace anywhere except
     * logcat, which needs a cable.
     */
    private fun noteIslandStop(error: Throwable?) {
        if (error == null) return
        runCatching {
            val frames = error.stackTraceToString()
                .lineSequence()
                .filter { it.isNotBlank() }
                .take(6)
                .joinToString(" · ")
            com.liquidglass.suite.ui.HelperLog.note(
                this,
                "Island stopped (${error.javaClass.simpleName}: ${error.message ?: "no message"}): $frames",
            )
        }
    }

    private var rebuilds = 0
    private var rebuildWindowStart = 0L
    private var gaveUpOnce = false
    private var retryScheduled = false

    /** Re-creates the overlay after its recomposer failed (at most a few times a minute). */
    private fun rebuildSoon(failed: Recomposer) {
        Handler(Looper.getMainLooper()).post {
            if (recomposer !== failed) return@post
            val now = SystemClock.elapsedRealtime()
            if (now - rebuildWindowStart > 60_000L) {
                rebuildWindowStart = now
                rebuilds = 0
            }
            if (++rebuilds > 5) {
                if (!gaveUpOnce) {
                    gaveUpOnce = true
                    runCatching {
                        com.liquidglass.suite.ui.HelperLog.note(
                            this,
                            "Island stopped 5 times within a minute; trying every minute from now on",
                        )
                    }
                }
                // Stopping the hammering is right, but giving up for good is not: an
                // island that died five times in a burst would stay dead until the
                // phone is restarted. Try once more a minute later.
                val handler = Handler(Looper.getMainLooper())
                if (!retryScheduled) {
                    retryScheduled = true
                    handler.postDelayed({
                        retryScheduled = false
                        if (recomposer !== failed) return@postDelayed
                        rebuildWindowStart = 0L
                        rebuilds = 0
                        detachOverlay()
                        attachOverlay()
                    }, 60_000L)
                }
                return@post
            }
            detachOverlay()
            attachOverlay()
        }
    }

    private fun setBannerFocusable(focusable: Boolean) {
        val view = bannerView ?: return
        val layout = bannerParams ?: return
        val manager = windowManager ?: return
        val flags = if (focusable) {
            layout.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            layout.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (flags == layout.flags) return
        layout.flags = flags
        runCatching { manager.updateViewLayout(view, layout) }
    }

    private fun setIslandFocusable(focusable: Boolean) {
        val view = composeView ?: return
        val layout = params ?: return
        val manager = windowManager ?: return
        if (islandFocusable == focusable) return
        islandFocusable = focusable
        var flags = layout.flags
        flags = if (focusable) {
            flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (fixedWidth && touchView != null) {
            flags = if (focusable) {
                flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            touchView?.visibility = if (focusable) android.view.View.GONE else android.view.View.VISIBLE
        }
        layout.flags = flags
        layout.softInputMode = if (focusable) {
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        } else {
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
        runCatching { manager.updateViewLayout(view, layout) }
        if (focusable) {
            view.post { runCatching { view.requestFocus() } }
        } else {
            placeTouch()
        }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24).toInt()
    }

    private fun detachOverlay() {
        IslandMotionLog.note("island window removed")
        mainHandler.removeCallbacks(retrySteadyRunnable)
        sidePill.detach()
        callBar.detach()
        bannerView?.let { view -> runCatching { windowManager?.removeView(view) } }
        bannerView = null
        bannerParams = null
        BannerQueue.setAttached(false)
        touchView?.let { view -> runCatching { windowManager?.removeView(view) } }
        touchView = null
        touchParams = null
        composeView?.let { view -> runCatching { windowManager?.removeView(view) } }
        composeView = null
        islandView = null
        overlayOwner?.detach()
        overlayOwner = null
        recomposer?.cancel()
        recomposer = null
        recomposerJob?.cancel()
        recomposerJob = null
        params = null
        windowManager = null
        attachedWindowType = 0
        attachHost = null
        islandFocusable = false
        fixedWidth = false
        idleHidden = false
        IslandMotionLog.windowLayer = ""
    }

    private fun applyGeometry(geometry: IslandGeometry) {
        ensureReachable()
        val layout = params ?: return
        val manager = windowManager ?: return
        val current = anchor ?: CutoutAnchor.find(this).also { anchor = it }
        val x = anchorOffsetX(current, geometry)
        val y = restingY(geometry, current)
        if (layout.x == x && layout.y == y) {
            placeTouch()
            return
        }
        layout.x = x
        layout.y = y
        IslandMotionLog.window("moved to x=$x y=$y")
        runCatching { manager.updateViewLayout(composeView, layout) }
        placeTouch()
    }

    /**
     * Horizontal shift of the full-width overlay window so the pill lands on
     * the camera hole. Zero when the phone has no cutout or the user turned
     * auto-fit off.
     */
    private fun anchorOffsetX(
        anchor: IslandAnchor,
        geometry: IslandGeometry = IslandPrefs.geometry.value,
    ): Int {
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        val scale = IslandPrefs.widthScaleFor(geometry, IslandPrefs.autoSize.value, resources.configuration.screenWidthDp)
        val restingWidth = IslandSizing.RESTING_WIDTH_DP * scale * resources.displayMetrics.density
        return CutoutMath.anchorOffsetX(
            screenWidth = screenWidth,
            cutoutCenterX = anchor.cutout?.centerX()?.toFloat(),
            autoAnchor = IslandPrefs.autoAnchor.value,
            offsetXPx = dp(geometry.offsetX).toFloat(),
            restingWidthPx = restingWidth,
            marginPx = dp(6).toFloat(),
        )
    }

    /**
     * Centre the 37dp pill on the camera hole (or in the status band when there
     * is none), then apply the user's up/down fine-tuning.
     */
    private fun restingY(geometry: IslandGeometry, anchor: IslandAnchor): Int {
        val islandHeight = dp(IslandSizing.RESTING_HEIGHT_DP.toInt())
        val bandCentre = if (IslandPrefs.autoAnchor.value && anchor.cutout != null) {
            anchor.centerY
        } else {
            statusBarHeightPx() / 2
        }
        return (bandCentre - islandHeight / 2 + dp(geometry.offsetY)).coerceAtLeast(-islandHeight / 2)
    }

    private fun statusBarHeightPx(): Int = CutoutAnchor.statusBarHeight(this)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Island",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps the island running above your apps"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(helperStopped: Boolean = false): Notification {
        val intent = if (helperStopped) {
            if (com.liquidglass.suite.BuildConfig.PLAY_STORE) {
                Intent(this, com.liquidglass.suite.ui.AccessibilityDisclosureActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } else {
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(this, MainActivity::class.java)
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_glass)
            .setContentTitle(if (helperStopped) "Island helper has stopped" else "Island is on")
            .setContentText(
                if (helperStopped) {
                    "Tap, then turn \u201c${getString(R.string.depth_service_label)}\u201d off and on again"
                } else {
                    "Live activities on your status bar"
                },
            )
            .setContentIntent(pending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "island"
        private const val NOTIFICATION_ID = 1001

        /** Bound so a phone that always refuses the touch window is not rebuilt in a loop. */
        private const val MAX_STEADY_RETRIES = 2

        private val runningFlag = MutableStateFlow(false)
        val running: StateFlow<Boolean> = runningFlag.asStateFlow()

        /** Starts the island and remembers that the user wants it on (restored after reboot). */
        fun start(context: Context) {
            IslandPrefs.setEnabled(true)
            ContextCompat.startForegroundService(
                context,
                Intent(context, IslandService::class.java),
            )
        }

        fun stop(context: Context) {
            IslandPrefs.setEnabled(false)
            context.stopService(Intent(context, IslandService::class.java))
        }
    }
}

@Composable
private fun IslandOverlay(
    onHidden: (Boolean) -> Unit = {},
    onWindowWidth: (Int) -> Unit = {},
    onTouchArea: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val content by IslandController.content.collectAsState()
    val geometry by IslandPrefs.geometry.collectAsState()
    val autoSize by IslandPrefs.autoSize.collectAsState()
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val collapse by IslandController.collapseRequests.collectAsState()
    val lockBadge by IslandController.lockBadge.collectAsState()
    val secondary by IslandController.secondary.collectAsState()
    val tertiary by IslandController.tertiary.collectAsState()
    val auth by IslandController.auth.collectAsState()
    val aiActive by IslandController.aiActive.collectAsState()
    val aiGlowOn by IslandPrefs.aiGlow.collectAsState()
    val beatRingOn by IslandPrefs.beatRing.collectAsState()
    val cameraOn by IslandController.cameraInUse.collectAsState()
    val micOn by IslandController.micInUse.collectAsState()
    val hideIdle by IslandPrefs.hideWhenIdle.collectAsState()
    val appHidden by AppHideWatch.hidden.collectAsState()
    // Hidden for a split second while the helper screenshots the bare wallpaper.
    val captureHidden by IslandController.captureHidden.collectAsState()
    if (captureHidden) return

    LiquidGlassTheme {
        Box(contentAlignment = Alignment.TopCenter) {
            DynamicIsland(
                content = content,
                widthScale = IslandPrefs.widthScaleFor(geometry, autoSize, screenWidthDp),
                collapseKey = collapse,
                lockBadge = lockBadge,
                secondary = secondary,
                tertiary = tertiary,
                auth = auth,
                aiGlow = aiActive && aiGlowOn,
                beatRing = beatRingOn,
                privacyDot = when {
                    cameraOn -> PrivacyCamera
                    micOn -> PrivacyMic
                    else -> null
                },
                // A failing action must never take the island down with it.
                onAction = { action ->
                    runCatching { IslandActions.handle(context, action) }
                        .onFailure { Log.w("IslandService", "Island action $action failed", it) }
                },
                onSeek = { position -> MediaActions.seekTo(position) },
                hideWhenIdle = hideIdle,
                forceHide = appHidden,
                onHiddenChange = onHidden,
                onWindowWidth = onWindowWidth,
                onTouchArea = onTouchArea,
            )
        }
    }
}


/** Root of the overlay window; reports taps that land outside it (FLAG_WATCH_OUTSIDE_TOUCH). */
private class OverlayRoot(
    context: Context,
    private val onOutsideTouch: () -> Unit,
    private val onTouchDown: () -> Unit = {},
) : FrameLayout(context) {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch()
            return false
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) onTouchDown()
        return super.dispatchTouchEvent(event)
    }
}

/**
 * Invisible window over the island: hands every touch to the island's own
 * (screen-wide, touch-through) window, shifted into its coordinates, and
 * reports taps outside the island so an open card can fold away.
 */
private class TouchProxy(
    context: Context,
    private val target: () -> android.view.View?,
    private val onOutsideTouch: () -> Unit,
    private val onTouchDown: () -> Unit = {},
) : android.view.View(context) {
    private val mine = IntArray(2)
    private val theirs = IntArray(2)

    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch()
            return false
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) onTouchDown()
        val view = target() ?: return false
        getLocationOnScreen(mine)
        view.getLocationOnScreen(theirs)
        val copy = MotionEvent.obtain(event)
        copy.offsetLocation((mine[0] - theirs[0]).toFloat(), (mine[1] - theirs[1]).toFloat())
        runCatching { view.dispatchTouchEvent(copy) }
        copy.recycle()
        return true
    }
}

/** Minimal lifecycle / view-model / saved-state owner for a Service ComposeView. */
private class OverlayOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val registry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun attach() {
        savedStateController.performRestore(null as Bundle?)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun detach() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}
