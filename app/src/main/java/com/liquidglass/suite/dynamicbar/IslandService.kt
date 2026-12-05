package com.liquidglass.suite.dynamicbar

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
import com.liquidglass.suite.lockscreen.LockTrigger
import com.liquidglass.suite.standby.StandByTrigger
import com.liquidglass.suite.ui.LiquidGlassTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    private var params: WindowManager.LayoutParams? = null
    private var scope: CoroutineScope? = null
    private var anchor: IslandAnchor? = null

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
            combine(IslandPrefs.geometry, IslandPrefs.autoAnchor) { geometry, _ -> geometry }
                .collect { applyGeometry(it) }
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
                IslandPrefs.pills,
                IslandPrefs.ringerPill,
                IslandPrefs.torchPill,
                IslandPrefs.vpnPill,
                IslandPrefs.headsetPill,
            ) { pills, ringer, torch, vpn, headset ->
                pills && (ringer || torch || vpn || headset)
            }.collect { on ->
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
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = manager

        // Find the real camera hole instead of assuming a status bar height.
        val cutout = CutoutAnchor.find(this)
        anchor = cutout

        val owner = OverlayOwner().also { it.attach() }
        overlayOwner = owner

        val compose = ComposeView(this).apply {
            setContent { IslandOverlay() }
        }
        // A tap anywhere outside the island folds it back to the resting pill.
        val view = OverlayRoot(this) { IslandController.requestCollapse() }.apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(compose, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }

        // The window is only as wide as the island itself: a full-width window
        // would swallow taps meant for the app underneath on both sides of it.
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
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
    }

    private fun detachOverlay() {
        composeView?.let { view -> runCatching { windowManager?.removeView(view) } }
        composeView = null
        overlayOwner?.detach()
        overlayOwner = null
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
        val restingWidth = 104f * geometry.widthScale * resources.displayMetrics.density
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
private fun IslandOverlay() {
    val context = LocalContext.current
    val content by IslandController.content.collectAsState()
    val geometry by IslandPrefs.geometry.collectAsState()
    val collapse by IslandController.collapseRequests.collectAsState()
    val lockBadge by IslandController.lockBadge.collectAsState()
    val secondary by IslandController.secondary.collectAsState()
    val aiActive by IslandController.aiActive.collectAsState()
    val aiGlowOn by IslandPrefs.aiGlow.collectAsState()

    LiquidGlassTheme {
        Box(contentAlignment = Alignment.TopCenter) {
            DynamicIsland(
                content = content,
                widthScale = geometry.widthScale,
                collapseKey = collapse,
                lockBadge = lockBadge,
                secondary = secondary,
                aiGlow = aiActive && aiGlowOn,
                onAction = { action -> IslandActions.handle(context, action) },
                onSeek = { position -> MediaActions.seekTo(position) },
            )
        }
    }
}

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
