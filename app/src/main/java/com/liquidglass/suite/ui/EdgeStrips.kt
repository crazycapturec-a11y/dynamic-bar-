package com.liquidglass.suite.ui

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.liquidglass.suite.dynamicbar.CutoutAnchor
import com.liquidglass.suite.dynamicbar.CutoutMath
import com.liquidglass.suite.dynamicbar.EdgeStripLayout
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.dynamicbar.IslandService
import com.liquidglass.suite.dynamicbar.IslandSizing
import com.liquidglass.suite.lockscreen.DepthCaptureService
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
 * The two invisible strips over the top edge: right half = our Control Centre,
 * left half = our Notification Centre, in every app.
 *
 * They belong to the accessibility helper itself (not the island), so they are
 * there whenever the helper runs. Only an accessibility window sits above the
 * status bar, so only it can take the swipe before Samsung's panel does.
 * They are added once when the helper connects, before the island re-attaches,
 * so the island stays on top of them; afterwards only their flags change.
 */
object EdgeStrips {

    private class Strip(val view: View, val layout: WindowManager.LayoutParams, val kind: PanelKind)

    private var strips: List<Strip> = emptyList()
    private var manager: WindowManager? = null
    private var host: Context? = null
    private var scope: CoroutineScope? = null
    private var receiver: BroadcastReceiver? = null
    private var lastRetry = 0L

    /** Which strip was last touched and when (for the Samsung-panel catch). */
    @Volatile
    var lastKind: PanelKind = PanelKind.Notifications
        private set

    @Volatile
    var lastTouchAt = 0L
        private set

    val attached: Boolean get() = strips.isNotEmpty()

    /** How many of the two top-edge strips are really on screen (for the helper report). */
    val stripsCount: Int get() = strips.size

    private val _rebuilt = MutableStateFlow(0)

    /** Increments whenever [refresh] has to re-add a missing strip, so overlays stay above them. */
    val rebuilt: StateFlow<Int> = _rebuilt.asStateFlow()

    fun attach(service: Context) {
        if (strips.isNotEmpty()) return
        host = service
        val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        manager = wm
        val (startWidth, endWidth) = stripWidths(service)
        strips = listOfNotNull(
            add(service, wm, Gravity.TOP or Gravity.END, PanelKind.Control, endWidth),
            add(service, wm, Gravity.TOP or Gravity.START, PanelKind.Notifications, startWidth),
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val screen = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = refresh()
        }
        runCatching {
            ContextCompat.registerReceiver(service, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiver = screen
        }

        val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = main
        main.launch {
            combine(ControlCenterPrefs.handle, ControlCenterPrefs.showStrips) { _, _ -> Unit }
                .collect { refresh() }
        }
        refresh()
    }

    fun detach() {
        scope?.cancel()
        scope = null
        receiver?.let { r -> runCatching { host?.unregisterReceiver(r) } }
        receiver = null
        strips.forEach { strip -> runCatching { manager?.removeViewImmediate(strip.view) } }
        strips = emptyList()
        manager = null
        host = null
    }

    /** Size (rotation), touchability (lock screen, the switch) and the test colours. */
    fun refresh() {
        val context = host ?: return
        val wm = manager ?: return
        val (startWidth, endWidth) = stripWidths(context)
        // Android sometimes refuses a window for a moment while the helper is
        // still connecting: the strip that failed is put back on the next refresh,
        // so half of the top edge never stays dead.
        if (strips.size < 2) {
            val now = SystemClock.uptimeMillis()
            if (now - lastRetry > 1_500L) {
                lastRetry = now
                val added = listOf(PanelKind.Control, PanelKind.Notifications)
                    .filter { kind -> strips.none { it.kind == kind } }
                    .mapNotNull { kind ->
                        add(
                            context, wm,
                            if (kind == PanelKind.Control) Gravity.TOP or Gravity.END else Gravity.TOP or Gravity.START,
                            kind,
                            if (kind == PanelKind.Control) endWidth else startWidth,
                        )
                    }
                if (added.isNotEmpty()) {
                    strips = strips + added
                    HelperLog.note(context, "Strips: put back ${added.size} (now ${strips.size})")
                    _rebuilt.value += 1
                }
            }
        }
        // Game Mode (pause): no strips over a game.
        val wanted = ControlCenterPrefs.handle.value && !locked(context) &&
            !com.liquidglass.suite.dynamicbar.GameMode.paused
        val paint = ControlCenterPrefs.showStrips.value
        val height = statusBarHeight(context) + dp(context, EXTRA_DP)
        for (strip in strips) {
            val layout = strip.layout
            layout.width = if (strip.kind == PanelKind.Control) endWidth else startWidth
            layout.height = height
            layout.flags = if (wanted) {
                layout.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                layout.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            strip.view.setBackgroundColor(
                when {
                    !paint -> 0
                    !wanted -> 0x55888888
                    strip.kind == PanelKind.Control -> 0x66FF3B30
                    else -> 0x660A84FF
                },
            )
            runCatching { wm.updateViewLayout(strip.view, layout) }
        }
    }

    private fun stripWidths(context: Context): Pair<Int, Int> {
        IslandPrefs.init(context)
        val screenWidth = CutoutAnchor.screenSize(context).first
            .takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val geometry = IslandPrefs.geometry.value
        val density = context.resources.displayMetrics.density
        val scale = IslandPrefs.widthScaleFor(
            geometry,
            IslandPrefs.autoSize.value,
            context.resources.configuration.screenWidthDp,
        )
        val restingWidthPx = IslandSizing.RESTING_WIDTH_DP * scale * density
        val cutout = CutoutAnchor.find(context).cutout
        val offsetX = CutoutMath.anchorOffsetX(
            screenWidth = screenWidth,
            cutoutCenterX = cutout?.centerX()?.toFloat(),
            autoAnchor = IslandPrefs.autoAnchor.value,
            offsetXPx = geometry.offsetX * density,
            restingWidthPx = restingWidthPx,
            marginPx = dp(context, 6).toFloat(),
        )
        val widths = EdgeStripLayout.widths(
            screenWidth = screenWidth,
            islandRunning = IslandService.running.value,
            landscape = landscape,
            anchorCenterX = screenWidth / 2 + offsetX,
            islandRestingWidthPx = restingWidthPx.toInt(),
            gapSlackPx = dp(context, ISLAND_GAP_SLACK_DP),
            minStripPx = dp(context, MIN_STRIP_DP),
        )
        val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        return if (rtl) widths.rightWidth to widths.leftWidth else widths.leftWidth to widths.rightWidth
    }

    private fun locked(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return keyguard?.isKeyguardLocked == true || power?.isInteractive == false
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun add(
        service: Context,
        wm: WindowManager,
        gravity: Int,
        kind: PanelKind,
        initialWidth: Int,
    ): Strip? {
        // A short pull is enough: the sooner ours takes over, the less chance Samsung's has.
        // Small, so the panel is under the finger from the first pixel of travel.
        val threshold = dp(service, 3).toFloat()
        val openFully = { PanelOverlay.show(service, kind) }
        val view = View(service)
        var downY = 0f
        var started = false
        var tracker: VelocityTracker? = null
        fun velocity(): Float = tracker?.let {
            it.computeCurrentVelocity(1000)
            it.yVelocity
        } ?: 0f
        fun done() {
            tracker?.recycle()
            tracker = null
        }
        view.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    started = false
                    lastKind = kind
                    lastTouchAt = SystemClock.uptimeMillis()
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().also { it.addMovement(event) }
                    // If Samsung's panel opens from this swipe anyway, the helper closes it and opens ours.
                    DepthCaptureService.armCornerCatch(openFully)
                    // Start the frosted snapshot as the finger lands, so the blur is ready
                    // (Notification Centre uses it too when the wallpaper can't be read).
                    FrostedBackdrop.prepare(service)
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(event)
                    val pulled = event.rawY - downY
                    if (!started && pulled > threshold) {
                        DepthCaptureService.disarmCornerCatch()
                        if (locked(service)) return@setOnTouchListener true
                        touched.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        started = PanelOverlay.begin(kind)
                        if (!started) openFully()
                    }
                    // The full distance, not the distance past the start: the panel is
                    // already under the finger when it appears.
                    if (started) PanelOverlay.drag(pulled)
                }
                MotionEvent.ACTION_UP -> {
                    tracker?.addMovement(event)
                    if (started) {
                        PanelOverlay.release(event.rawY - downY, velocity())
                    } else {
                        DepthCaptureService.disarmCornerCatch()
                    }
                    done()
                }
                MotionEvent.ACTION_CANCEL -> {
                    // The system took the touch: Samsung's panel grabbed the swipe. Close it, show ours.
                    DepthCaptureService.disarmCornerCatch()
                    if (started) {
                        PanelOverlay.release(Float.MAX_VALUE / 4f, 0f)
                    } else if (!locked(service)) {
                        DepthCaptureService.dismissShade()
                        openFully()
                    }
                    done()
                }
            }
            true
        }
        val layout = WindowManager.LayoutParams(
            initialWidth.coerceAtLeast(1),
            statusBarHeight(service) + dp(service, EXTRA_DP),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            title = if (kind == PanelKind.Control) "Lidox Control Centre strip" else "Lidox Notification strip"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        return if (runCatching { wm.addView(view, layout) }.isSuccess) Strip(view, layout, kind) else null
    }

    private fun statusBarHeight(context: Context): Int {
        @SuppressLint("DiscouragedApi", "InternalInsetResource")
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else dp(context, 24)
    }

    private fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    /** A little below the status bar too, so a swipe that starts just under the clock still lands. */
    private const val EXTRA_DP = 10

    /** Clear margin around the resting island so the top-edge strips never eat island taps. */
    private const val ISLAND_GAP_SLACK_DP = 14

    /** Narrowest each corner strip may shrink to on small screens. */
    private const val MIN_STRIP_DP = 56
}
