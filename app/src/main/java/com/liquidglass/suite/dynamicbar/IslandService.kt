package com.liquidglass.suite.dynamicbar

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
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
import com.liquidglass.suite.launcher.HomeSignals
import com.liquidglass.suite.lockscreen.DepthCaptureService
import com.liquidglass.suite.lockscreen.LockTrigger
import com.liquidglass.suite.standby.StandByTrigger
import com.liquidglass.suite.ui.FrostedBackdrop
import com.liquidglass.suite.ui.PanelKind
import com.liquidglass.suite.ui.PanelOverlay
import com.liquidglass.suite.ui.ControlCenterPrefs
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
    private var handleView: android.view.View? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var leftHandleView: android.view.View? = null
    private var leftHandleParams: WindowManager.LayoutParams? = null
    private var params: WindowManager.LayoutParams? = null
    private var scope: CoroutineScope? = null
    private var anchor: IslandAnchor? = null
    private var bannerView: ComposeView? = null
    private var bannerParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        IslandPrefs.init(this)
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        runningFlag.value = true

        BatteryWatcher.start(this)
        QuickSettings.watchTorch(this)
        attachOverlay()

        LockTrigger.start(this)
        // Manifest receivers never get POWER_CONNECTED on Android 8+, so the
        // StandBy trigger lives here, registered at runtime.
        StandByTrigger.register(this)

        val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = coroutineScope
        coroutineScope.launch {
            combine(IslandPrefs.geometry, IslandPrefs.autoAnchor, IslandPrefs.autoSize) { geometry, _, _ -> geometry }
                .collect { applyGeometry(it) }
        }

        // The accessibility helper connecting (or going away) moves the island
        // between an app overlay and an accessibility overlay. Only the latter
        // sits above the status bar, where the island has to be touchable.
        coroutineScope.launch {
            DepthCaptureService.connected.drop(1).collect {
                detachOverlay()
                attachOverlay()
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

        // The Control Centre corner switch adds or removes the handle live.
        coroutineScope.launch {
            ControlCenterPrefs.handle.drop(1).collect {
                detachOverlay()
                attachOverlay()
            }
        }

        coroutineScope.launch {
            combine(IslandController.lockBadge, HomeSignals.visible) { _, _ -> Unit }
                .collect { updateHandles() }
        }

        // Inline Reply on a banner needs the keyboard, so its window takes focus
        // only while the reply field is open.
        coroutineScope.launch {
            BannerQueue.wantsFocus.collect { focus -> setBannerFocusable(focus) }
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
                )
            ) { v ->
                val pills = v[0]
                // Re-run on any change (the list itself), on when anything is wanted.
                v.toList() to ((pills && (v[1] || v[2] || v[3] || v[4] || v[6])) || v[5] || v[7])
            }.collect { (_, on) ->
                StatusPills.stop(this@IslandService)
                if (on) StatusPills.start(this@IslandService)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation moves the camera hole; re-read it and re-anchor the pill.
        anchor = CutoutAnchor.find(this)
        applyGeometry(IslandPrefs.geometry.value)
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
        detachOverlay()
        runningFlag.value = false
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

        // Find the real camera hole instead of assuming a status bar height.
        val cutout = CutoutAnchor.find(this)
        anchor = cutout

        val owner = OverlayOwner().also { it.attach() }
        overlayOwner = owner

        // Swipe down from the top-right corner: our Control Centre, like iOS.
        // Added before the island so the island stays on top of it.
        if (windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) attachHandle(manager)

        val compose = ComposeView(this).apply {
            // Our own recomposer that always animates at normal speed: Samsung's
            // power saving (and "Remove animations") set Android's animation scale
            // to 0, which froze the waveform and skipped the Face ID animation.
            setParentCompositionContext(islandRecomposer())
            setContent {
                IslandOverlay(
                    onHidden = { hidden -> setIslandTouchable(!hidden) },
                    onWindowWidth = { px -> setIslandWidth(px) },
                )
            }
        }
        // A tap anywhere outside the island folds it back to the resting pill.
        val view = OverlayRoot(this) { IslandController.requestCollapse() }.apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                compose,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL or Gravity.TOP,
                ),
            )
        }

        // The window is only as wide as the island itself: a full-width window
        // would swallow taps meant for the app underneath on both sides of it.
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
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

        val added = runCatching { manager.addView(view, layout) }.isSuccess
        if (!added) {
            owner.detach()
            overlayOwner = null
            stopSelf()
            return
        }

        composeView = view
        params = layout
        attachBanner(manager, windowType, owner)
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
     * An invisible strip over the right part of the status bar. Only an
     * accessibility overlay sits above the status bar, so only then can a pull
     * down there open our Control Centre instead of Samsung's panel. The left
     * part of the status bar still opens Android's notifications.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun attachHandle(manager: WindowManager) {
        if (!ControlCenterPrefs.handle.value) return
        // Right half of the top edge: Control Centre, in every app.
        addHandle(manager, Gravity.TOP or Gravity.END, HANDLE_WIDTH, PanelKind.Control)?.let { (view, layout) ->
            handleView = view
            handleParams = layout
        }
        // Left half: our iOS 27 Notification Centre, in every app (TikTok too).
        addHandle(manager, Gravity.TOP or Gravity.START, LEFT_HANDLE_WIDTH, PanelKind.Notifications)?.let { (view, layout) ->
            leftHandleView = view
            leftHandleParams = layout
        }
        updateHandles()
    }

    private fun keyguardLocked(): Boolean =
        (getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager)?.isKeyguardLocked == true

    /**
     * A strip over the top edge (and a little below the status bar) that
     * catches a swipe down before Samsung's own panel does. The panel then
     * follows the finger (see [PanelOverlay]).
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun addHandle(
        manager: WindowManager,
        gravity: Int,
        widthFraction: Float,
        kind: PanelKind,
    ): Pair<android.view.View, WindowManager.LayoutParams>? {
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        // A short pull is enough to start: the sooner ours takes over, the
        // less chance Samsung's own panel has.
        val threshold = dp(8).toFloat()
        val openFully = { PanelOverlay.show(this@IslandService, kind) }
        val view = android.view.View(this).apply {
            var downY = 0f
            var started = false
            var tracker: android.view.VelocityTracker? = null
            fun velocity(): Float = tracker?.let {
                it.computeCurrentVelocity(1000)
                it.yVelocity
            } ?: 0f
            fun done() {
                tracker?.recycle()
                tracker = null
            }
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downY = event.rawY
                        started = false
                        tracker?.recycle()
                        tracker = android.view.VelocityTracker.obtain().also { it.addMovement(event) }
                        // If Samsung's panel opens from this swipe anyway, the helper
                        // closes it and opens ours instead (see DepthCaptureService).
                        DepthCaptureService.armCornerCatch(openFully)
                        // Control Centre: start the frosted snapshot as the finger
                        // lands, so the blur is ready when the panel comes down.
                        if (kind == PanelKind.Control) FrostedBackdrop.prepare(this@IslandService)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        tracker?.addMovement(event)
                        val pulled = event.rawY - downY
                        if (!started && pulled > threshold) {
                            DepthCaptureService.disarmCornerCatch()
                            if (keyguardLocked()) return@setOnTouchListener true
                            performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            started = PanelOverlay.begin(kind)
                            // No accessibility helper: open the old way.
                            if (!started) openFully()
                        }
                        if (started) PanelOverlay.drag(pulled - threshold)
                    }
                    MotionEvent.ACTION_UP -> {
                        tracker?.addMovement(event)
                        if (started) {
                            PanelOverlay.release(event.rawY - downY - threshold, velocity())
                        } else {
                            // A plain tap: Samsung's panel did not take it.
                            DepthCaptureService.disarmCornerCatch()
                        }
                        done()
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        // The system took the touch: that is Samsung's panel
                        // grabbing the swipe. Close it and show ours.
                        DepthCaptureService.disarmCornerCatch()
                        if (started) {
                            PanelOverlay.release(Float.MAX_VALUE / 4f, 0f)
                        } else if (!keyguardLocked()) {
                            DepthCaptureService.dismissShade()
                            openFully()
                        }
                        done()
                    }
                }
                true
            }
        }
        val layout = WindowManager.LayoutParams(
            (screenWidth * widthFraction).toInt(),
            // A little below the status bar too, so a swipe that starts just
            // under the clock / battery icons still lands on ours.
            statusBarHeight() + dp(HANDLE_EXTRA_DP),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        return if (runCatching { manager.addView(view, layout) }.isSuccess) view to layout else null
    }

    /** Both strips: whenever unlocked. */
    private fun updateHandles() {
        val unlocked = handleWanted(IslandController.lockBadge.value)
        setTouchable(handleView, handleParams, unlocked)
        setTouchable(leftHandleView, leftHandleParams, unlocked)
    }

    private fun handleWanted(badge: LockBadge): Boolean =
        badge != LockBadge.Locked && badge != LockBadge.Scanning

    /**
     * Sizes the island window to what the island needs. It used to wrap its
     * content, but Android caps a wrap-content window at its dialog width
     * (about 320 dp), so the open card was cut off at both sides.
     */
    private fun setIslandWidth(widthPx: Int) {
        val view = composeView ?: return
        val layout = params ?: return
        val (screenWidth, _) = CutoutAnchor.screenSize(this)
        val width = widthPx.coerceIn(dp(40), screenWidth)
        if (layout.width == width) return
        layout.width = width
        runCatching { windowManager?.updateViewLayout(view, layout) }
    }

    /** While the idle island is hidden, taps go straight to the app underneath. */
    private fun setIslandTouchable(touchable: Boolean) {
        val view = composeView ?: return
        val layout = params ?: return
        val flags = if (touchable) {
            layout.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            layout.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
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

    /** On the lock screen (and the left strip outside our home) touches go through to Samsung's own panel. */
    private fun setTouchable(view: android.view.View?, layout: WindowManager.LayoutParams?, touchable: Boolean) {
        view ?: return
        layout ?: return
        val flags = if (touchable) {
            layout.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            layout.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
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
            rebuildSoon(created)
        }
        val job = CoroutineScope(context + heal).launch { created.runRecomposeAndApplyChanges() }
        job.invokeOnCompletion { cause ->
            if (cause != null && cause !is CancellationException) rebuildSoon(created)
        }
        recomposerJob = job
        recomposer = created
        return created
    }

    private var rebuilds = 0
    private var rebuildWindowStart = 0L

    /** Re-creates the overlay after its recomposer failed (at most a few times a minute). */
    private fun rebuildSoon(failed: Recomposer) {
        Handler(Looper.getMainLooper()).post {
            if (recomposer !== failed) return@post
            val now = SystemClock.elapsedRealtime()
            if (now - rebuildWindowStart > 60_000L) {
                rebuildWindowStart = now
                rebuilds = 0
            }
            if (++rebuilds > 5) return@post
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

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24).toInt()
    }

    private fun detachOverlay() {
        handleView?.let { view -> runCatching { windowManager?.removeView(view) } }
        handleView = null
        handleParams = null
        leftHandleView?.let { view -> runCatching { windowManager?.removeView(view) } }
        leftHandleView = null
        leftHandleParams = null
        bannerView?.let { view -> runCatching { windowManager?.removeView(view) } }
        bannerView = null
        bannerParams = null
        BannerQueue.setAttached(false)
        composeView?.let { view -> runCatching { windowManager?.removeView(view) } }
        composeView = null
        overlayOwner?.detach()
        overlayOwner = null
        recomposer?.cancel()
        recomposer = null
        recomposerJob?.cancel()
        recomposerJob = null
        params = null
        windowManager = null
    }

    private fun applyGeometry(geometry: IslandGeometry) {
        val layout = params ?: return
        val manager = windowManager ?: return
        val current = anchor ?: CutoutAnchor.find(this).also { anchor = it }
        val x = anchorOffsetX(current, geometry)
        val y = restingY(geometry, current)
        if (layout.x == x && layout.y == y) return
        layout.x = x
        layout.y = y
        runCatching { manager.updateViewLayout(composeView, layout) }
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
        val half = screenWidth / 2f
        val scale = IslandPrefs.widthScaleFor(geometry, IslandPrefs.autoSize.value, resources.configuration.screenWidthDp)
        val restingWidth = 104f * scale * resources.displayMetrics.density
        val limit = (half - restingWidth / 2f - dp(6)).coerceAtLeast(0f)
        val cutout = anchor.cutout
        val camera = if (IslandPrefs.autoAnchor.value && cutout != null) cutout.centerX() - half else 0f
        return (camera + dp(geometry.offsetX)).coerceIn(-limit, limit).toInt()
    }

    /**
     * Centre the 38dp pill on the camera hole (or in the status band when there
     * is none), then apply the user's up/down fine-tuning.
     */
    private fun restingY(geometry: IslandGeometry, anchor: IslandAnchor): Int {
        val islandHeight = dp(38)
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

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_glass)
            .setContentTitle("Island is on")
            .setContentText("Live activities on your status bar")
            .setContentIntent(pending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "island"
        private const val NOTIFICATION_ID = 1001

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
private fun IslandOverlay(onHidden: (Boolean) -> Unit = {}, onWindowWidth: (Int) -> Unit = {}) {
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
                onHiddenChange = onHidden,
                onWindowWidth = onWindowWidth,
            )
        }
    }
}

private const val HANDLE_WIDTH = 0.50f
private const val HANDLE_EXTRA_DP = 10
private const val LEFT_HANDLE_WIDTH = 0.50f

/** Root of the overlay window; reports taps that land outside it (FLAG_WATCH_OUTSIDE_TOUCH). */
private class OverlayRoot(
    context: Context,
    private val onOutsideTouch: () -> Unit,
) : FrameLayout(context) {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch()
            return false
        }
        return super.dispatchTouchEvent(event)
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
