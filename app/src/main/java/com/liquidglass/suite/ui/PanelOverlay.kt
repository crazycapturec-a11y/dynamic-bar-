package com.liquidglass.suite.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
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
import com.liquidglass.suite.launcher.NotificationCentre
import com.liquidglass.suite.launcher.NotificationCentreActivity
import com.liquidglass.suite.lockscreen.DepthCaptureService
import android.util.Log
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Which iOS panel the pull-down shows. */
enum class PanelKind { Control, Notifications }

/** How far a pull has to go (pure, for tests). */
object PanelRules {

    /** Let go past a third of the way and it opens, like iOS. */
    const val OPEN_AT = 0.33f

    /** A quick flick (px per second) opens or closes whatever the distance. */
    const val FLING = 1100f

    /** Control Centre is fully out after about a third of the screen; Notification Centre after 60%. */
    fun range(kind: PanelKind, screenHeight: Int): Float =
        screenHeight * if (kind == PanelKind.Control) 0.32f else 0.60f

    fun progress(dragPx: Float, range: Float): Float {
        if (range <= 0f) return 0f
        val f = dragPx / range
        return when {
            f < 0f -> 0f
            // Past the end it only gives a little, so it never jumps.
            f > 1f -> 1f + (f - 1f) * 0.12f
            else -> f
        }
    }

    fun opens(progress: Float, velocity: Float): Boolean = when {
        velocity > FLING -> true
        velocity < -FLING -> false
        else -> progress > OPEN_AT
    }
}

/**
 * Control Centre and Notification Centre as a layer floating over every app
 * (TikTok, YouTube, games …), drawn through the accessibility helper like the
 * island. There is no screen to open, so Samsung cannot block it, and it sits
 * above Samsung's own panel.
 *
 * Pulled from the top edge it follows the finger like iOS: the panel slides
 * and grows with the pull while the screen behind blurs and darkens; let go
 * past a third and it opens, else it slides back.
 */
object PanelOverlay {

    internal enum class Mode { Idle, Dragging, Open, Closing }

    internal var kind by mutableStateOf(PanelKind.Control)
        private set
    internal var mode by mutableStateOf(Mode.Idle)
        private set
    internal var progressTarget by mutableFloatStateOf(0f)
        private set

    private var root: PanelRoot? = null
    private var manager: WindowManager? = null
    private var owner: PanelOwner? = null
    private var screenOff: BroadcastReceiver? = null
    private var hostContext: Context? = null
    private var openedAt = 0L
    private val main = Handler(Looper.getMainLooper())

    val isShowing: Boolean get() = root != null

    /**
     * Lets touches fall through the panel for a moment, so the switches
     * helper can tap a switch in the phone's quick panel underneath.
     */
    fun passTouches(on: Boolean) {
        val view = root ?: return
        val wm = manager ?: return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        val flag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        params.flags = if (on) params.flags or flag else params.flags and flag.inv()
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** The layer needs the accessibility helper (it is what can draw over everything). */
    fun available(): Boolean = DepthCaptureService.overlayContext() != null

    /**
     * Opens a panel all the way (island pull, a button, or a swipe Samsung's
     * panel grabbed). Without the helper, falls back to the old screens.
     */
    fun show(context: Context, kind: PanelKind) {
        FrostedBackdrop.prepare(context)
        if (!attach(kind)) {
            when (kind) {
                PanelKind.Control -> ControlCenterActivity.open(context)
                PanelKind.Notifications -> NotificationCentreActivity.open(context)
            }
            return
        }
        settle(open = true)
    }

    /** A finger started pulling down at the top edge. False when the layer is unavailable. */
    fun begin(kind: PanelKind): Boolean {
        if (!attach(kind)) return false
        progressTarget = 0f
        mode = Mode.Dragging
        return true
    }

    /** The finger moved; [dragPx] is how far below where the pull began. */
    fun drag(dragPx: Float) {
        if (mode != Mode.Dragging) return
        progressTarget = PanelRules.progress(dragPx, range())
    }

    /** The finger lifted (or the system took the touch): open or slide back. */
    fun release(dragPx: Float, velocityY: Float) {
        if (mode != Mode.Dragging) return
        settle(PanelRules.opens(PanelRules.progress(dragPx, range()), velocityY))
    }

    fun close() {
        if (root == null || mode == Mode.Closing) return
        mode = Mode.Closing
    }

    /** Another app came to the front (an app opened, Home pressed): put the panel away. */
    fun onAppChanged(packageName: String, ownPackage: String) {
        if (root == null || mode != Mode.Open) return
        if (packageName == ownPackage || packageName == SYSTEM_UI) return
        if (SystemClock.uptimeMillis() - openedAt < 700L) return
        close()
    }

    private fun settle(open: Boolean) {
        if (open) {
            openedAt = SystemClock.uptimeMillis()
            mode = Mode.Open
            // If Samsung's panel opened from this swipe as well, close it so
            // only ours is left (again a moment later, in case it was still sliding).
            dismissSystemShade()
        } else {
            mode = Mode.Closing
        }
    }

    private fun dismissSystemShade() {
        // Never while a Control Centre switch is pressed in Samsung's panel.
        if (!SystemToggles.pressing) DepthCaptureService.dismissShade()
        main.postDelayed({ if (mode == Mode.Open && !SystemToggles.pressing) DepthCaptureService.dismissShade() }, 280L)
        main.postDelayed({ if (mode == Mode.Open && !SystemToggles.pressing) DepthCaptureService.dismissShade() }, 650L)
    }

    private fun range(): Float {
        val height = hostContext?.resources?.displayMetrics?.heightPixels ?: 2000
        return PanelRules.range(kind, height)
    }

    /** Called by the layer once the closing slide has finished. */
    internal fun finished() {
        if (mode != Mode.Closing) return
        // After this frame, not from inside the layer's own composition.
        main.post { if (mode == Mode.Closing) detach() }
    }

    private fun attach(kind: PanelKind): Boolean {
        val host = DepthCaptureService.overlayContext() ?: return false
        if (root != null) {
            this.kind = kind
            return true
        }
        this.kind = kind
        hostContext = host
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val panelContext = PanelContext(host)
        val panelOwner = PanelOwner(panelContext).also { it.start() }
        // Its own animation clock at normal speed: Samsung's power saving sets
        // Android's animation scale to 0, which would make the pull jump.
        val dispatcher = AndroidUiDispatcher.CurrentThread + NormalMotion
        val panelRecomposer = Recomposer(dispatcher)
        val guard = CoroutineExceptionHandler { _, error ->
            Log.w("PanelOverlay", "Panel stopped", error)
            main.post { detach() }
        }
        recomposerJob = CoroutineScope(dispatcher + guard).launch { panelRecomposer.runRecomposeAndApplyChanges() }
        recomposer = panelRecomposer
        val compose = ComposeView(panelContext).apply {
            setParentCompositionContext(panelRecomposer)
            setContent {
                CompositionLocalProvider(
                    LocalOnBackPressedDispatcherOwner provides panelOwner,
                    LocalActivityResultRegistryOwner provides panelOwner,
                ) {
                    PanelLayer()
                }
            }
        }
        val view = PanelRoot(panelContext, panelOwner).apply {
            setViewTreeLifecycleOwner(panelOwner)
            setViewTreeViewModelStoreOwner(panelOwner)
            setViewTreeSavedStateRegistryOwner(panelOwner)
            setViewTreeOnBackPressedDispatcherOwner(panelOwner)
            addView(compose, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Focusable, so the Back button reaches it.
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (!runCatching { wm.addView(view, layout) }.isSuccess) {
            panelOwner.stop()
            stopRecomposer()
            return false
        }
        root = view
        manager = wm
        owner = panelOwner
        mode = Mode.Idle
        progressTarget = 0f
        // Screen off: put it away.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = detach()
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                host,
                receiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenOff = receiver
        }
        return true
    }

    private fun detach() {
        val view = root ?: return
        root = null
        runCatching { manager?.removeViewImmediate(view) }
        owner?.stop()
        owner = null
        stopRecomposer()
        screenOff?.let { receiver -> runCatching { hostContext?.unregisterReceiver(receiver) } }
        screenOff = null
        manager = null
        mode = Mode.Idle
        progressTarget = 0f
        FrostedBackdrop.clear()
    }

    private var recomposer: Recomposer? = null
    private var recomposerJob: Job? = null

    private fun stopRecomposer() {
        recomposer?.cancel()
        recomposerJob?.cancel()
        recomposer = null
        recomposerJob = null
    }

    private const val SYSTEM_UI = "com.android.systemui"
}

/** The panel's content: the frosted screen behind, then Control Centre or Notification Centre. */
@Composable
private fun PanelLayer() {
    LiquidGlassTheme {
        val progress = remember { Animatable(0f) }
        val mode = PanelOverlay.mode
        val kind = PanelOverlay.kind

        LaunchedEffect(mode) {
            when (mode) {
                PanelOverlay.Mode.Dragging ->
                    snapshotFlow { PanelOverlay.progressTarget }.collect { progress.snapTo(it) }
                PanelOverlay.Mode.Open ->
                    progress.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 380f))
                PanelOverlay.Mode.Closing -> {
                    progress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 520f))
                    PanelOverlay.finished()
                }
                PanelOverlay.Mode.Idle -> Unit
            }
        }

        val light = FrostedBackdrop.lightImage
        val strong = FrostedBackdrop.image
        // The panel shows at once and follows the finger; the picture appears when
        // the screenshot is ready, so nothing is held back.
        val ready by animateFloatAsState(if (light != null || strong != null) 1f else 0f, tween(180), label = "frost")
        Box(Modifier.fillMaxSize()) {
            // Behind: the screen blurs and darkens as the pull grows. The light
            // blur sits under the strong one and the strong one comes in with the
            // pull, so the blur deepens with the finger instead of fading in at
            // one strength.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) },
            ) {
                val p = progress.value.coerceIn(0f, 1f)
                if (light != null) {
                    Image(
                        bitmap = light,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = ready },
                    )
                }
                if (strong != null) {
                    // Light at the start of the pull, full strength when open.
                    val deep = ((p - 0.08f) / 0.92f).coerceIn(0f, 1f)
                    Image(
                        bitmap = strong,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = ready * deep },
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.06f + 0.34f * p)),
                )
            }

            when (kind) {
                PanelKind.Control -> Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val f = progress.value
                            val shown = f.coerceIn(0f, 1f)
                            // iOS: Control Centre comes down from the top-right
                            // corner, growing and sharpening with the finger.
                            val scale = 0.86f + 0.14f * f
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.85f, 0f)
                            translationY = -size.height * 0.10f * (1f - f)
                            alpha = (shown * 1.5f).coerceIn(0f, 1f)
                            motionBlur(1f - shown, 16.dp)
                        },
                ) {
                    ControlCenter(onDismiss = { PanelOverlay.close() })
                }

                PanelKind.Notifications -> {
                    val glassStyle = rememberGlassStyle()
                    val picture = com.liquidglass.suite.launcher.rememberCentreWallpaper()
                    val images = rememberBackdropImages(picture, glassStyle.blur)
                    val area = remember { BackdropArea() }
                    val backdrop = remember(images) { images?.let { Backdrop(it, area) } }
                    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassStyle provides glassStyle) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .backdropArea(area)
                                .graphicsLayer {
                                    // iOS: the sheet slides down with the finger.
                                    val f = progress.value
                                    translationY = -size.height * (1f - f)
                                    alpha = (f.coerceIn(0f, 1f) * 2f).coerceIn(0f, 1f)
                                },
                        ) {
                            NotificationCentre(onDismiss = { PanelOverlay.close() }, wallpaper = picture)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The panel's context: anything it opens (an app, a settings screen) gets a
 * new task, as a service window has no activity, and the panel goes away.
 */
private class PanelContext(base: Context) : ContextWrapper(base) {
    override fun startActivity(intent: Intent) {
        super.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        PanelOverlay.close()
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        super.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options)
        PanelOverlay.close()
    }
}

/** Back button: the panel's own back steps first (player, edit mode), then close. */
private class PanelRoot(context: Context, private val owner: PanelOwner) : FrameLayout(context) {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) owner.onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

/** Lifecycle, saved state, Back and "start for result" for a window that is not an activity. */
private class PanelOwner(private val context: Context) :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner,
    OnBackPressedDispatcherOwner,
    ActivityResultRegistryOwner {

    private val registry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedState = SavedStateRegistryController.create(this)
    private val main = Handler(Looper.getMainLooper())

    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val onBackPressedDispatcher = OnBackPressedDispatcher { PanelOverlay.close() }

    /** Settings screens open normally; permission prompts need a real screen, so they report "no". */
    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            runCatching {
                val intent = contract.createIntent(context, input)
                if (intent.action != PERMISSIONS_ACTION) context.startActivity(intent)
            }
            main.post { dispatchResult(requestCode, Activity.RESULT_CANCELED, null) }
        }
    }

    fun start() {
        savedState.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun stop() {
        val state = registry.currentState
        if (state == Lifecycle.State.INITIALIZED || state == Lifecycle.State.DESTROYED) return
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }

    private companion object {
        const val PERMISSIONS_ACTION = "androidx.activity.result.contract.action.REQUEST_PERMISSIONS"
    }
}
