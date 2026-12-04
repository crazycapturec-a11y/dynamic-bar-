package com.liquidglass.suite.dynamicbar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.liquidglass.suite.dynamicbar.sources.PhoneWatcher
import com.liquidglass.suite.ui.LiquidGlassTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Hosts the island in a system overlay window. The window starts at the very
 * top of the display and lays itself out in the cutout band, so the resting
 * pill sits exactly where the camera hole is instead of floating below it.
 */
class IslandService : Service() {

    private var windowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var overlayOwner: OverlayOwner? = null
    private var params: WindowManager.LayoutParams? = null
    private var scope: CoroutineScope? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        IslandPrefs.init(this)
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        runningFlag.value = true

        BatteryWatcher.start(this)
        PhoneWatcher.start(this)
        attachOverlay()

        val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = coroutineScope
        coroutineScope.launch {
            IslandPrefs.geometry.collect { applyOffset(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope?.cancel()
        scope = null
        BatteryWatcher.stop(this)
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

        val owner = OverlayOwner().also { it.attach() }
        overlayOwner = owner

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { IslandOverlay() }
        }

        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }

            y = restingY(IslandPrefs.geometry.value.offsetY)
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

    private fun applyOffset(geometry: IslandGeometry) {
        val layout = params ?: return
        val manager = windowManager ?: return
        val y = restingY(geometry.offsetY)
        if (layout.y == y) return
        layout.y = y
        runCatching { manager.updateViewLayout(composeView, layout) }
    }

    /** Centre the 38dp pill inside the status / cutout band. */
    private fun restingY(offset: Int): Int {
        val islandHeight = dp(38)
        val centred = (statusBarHeightPx() - islandHeight) / 2
        return (centred + offset).coerceAtLeast(0)
    }

    private fun statusBarHeightPx(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(28)
    }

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

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, IslandService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, IslandService::class.java))
        }
    }
}

@Composable
private fun IslandOverlay() {
    val context = LocalContext.current
    val content by IslandController.content.collectAsState()
    val geometry by IslandPrefs.geometry.collectAsState()

    LiquidGlassTheme {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            DynamicIsland(
                content = content,
                widthScale = geometry.widthScale,
                onAction = { action -> IslandActions.handle(context, action) },
            )
        }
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
