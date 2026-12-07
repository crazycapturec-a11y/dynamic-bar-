package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.suite.dynamicbar.sources.CallActions
import com.liquidglass.suite.dynamicbar.sources.CallNotices
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Green call bar styles (Settings → Dynamic Island → Calls). */
object CallBarStyle {
    const val OFF = 0
    /** iPhone X–13: a green pill round the clock at the top-left. */
    const val PILL = 1
    /** Older iPhones: green across the top, "Tap to return to call". */
    const val BAR = 2

    val labels = listOf("Off", "Green pill", "Full bar")
}

/** The app in front, from the accessibility helper's window events. */
object ForegroundApp {
    private val _pkg = MutableStateFlow<String?>(null)
    val pkg: StateFlow<String?> = _pkg.asStateFlow()

    fun set(packageName: String) {
        if (_pkg.value != packageName) _pkg.value = packageName
    }

    private val callApps = setOf(
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.server.telecom",
    )

    /** True while the phone's own call screen (or the calling app) is in front. */
    fun isCallScreen(packageName: String? = _pkg.value): Boolean {
        val p = packageName ?: return false
        return "incallui" in p || p in callApps || p == CallNotices.current?.packageName
    }
}

/** "2:05", "1:02:05": iPhone call time. */
internal fun callClock(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * iPhone's green call indicator while you are in a call but not on the call
 * screen. Tap it to go back to the call. Its window is added before the
 * island's, so the island always sits on top of it.
 */
internal class CallBar(private val context: Context) {

    private var manager: WindowManager? = null
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null

    private var visible by mutableStateOf(false)
    private var style by mutableStateOf(CallBarStyle.PILL)

    fun attach(manager: WindowManager, windowType: Int, makeView: (@Composable () -> Unit) -> View) {
        this.manager = manager
        val v = makeView { Content() }
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            statusBarHeight(),
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                isFitInsetsIgnoringVisibility = true
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (IslandPrefs.hideInScreenshots.value) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        }
        if (runCatching { manager.addView(v, layout) }.isSuccess) {
            view = v
            params = layout
            refresh()
        }
    }

    fun detach() {
        view?.let { v -> runCatching { manager?.removeView(v) } }
        view = null
        params = null
        manager = null
        visible = false
    }

    /** Shows or hides the bar for the current call, style and front app. */
    fun refresh() {
        val call = IslandController.callNow.value
        val chosen = IslandPrefs.callBar.value
        val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val show = call != null && !call.incoming && chosen != CallBarStyle.OFF && portrait && !ForegroundApp.isCallScreen()
        style = if (chosen == CallBarStyle.OFF) CallBarStyle.PILL else chosen
        visible = show
        val v = view ?: return
        val layout = params ?: return
        val width = if (show && style == CallBarStyle.BAR) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT
        var flags = layout.flags
        flags = if (show) {
            flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        val height = statusBarHeight()
        if (layout.width != width || layout.flags != flags || layout.height != height) {
            layout.width = width
            layout.flags = flags
            layout.height = height
            runCatching { manager?.updateViewLayout(v, layout) }
        }
    }

    private fun statusBarHeight(): Int {
        val res = context.resources
        val id = res.getIdentifier("status_bar_height", "dimen", "android")
        val px = if (id > 0) res.getDimensionPixelSize(id) else 0
        return if (px > 0) px else (24 * res.displayMetrics.density).toInt()
    }

    @Composable
    private fun Content() {
        val call by IslandController.callNow.collectAsState()
        var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
        LaunchedEffect(visible) {
            while (visible) {
                now = SystemClock.elapsedRealtime()
                delay(500L)
            }
        }
        val started = call?.startedAt ?: 0L
        val time = if (started > 0L) callClock(now - started) else ""
        val tap = remember { MutableInteractionSource() }
        val barHeight = with(LocalDensity.current) { statusBarHeight().toDp() }
        val green = Color(0xFF34C759)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(spring(dampingRatio = 0.7f, stiffness = 500f), initialScale = 0.6f),
            exit = fadeOut() + scaleOut(targetScale = 0.6f),
        ) {
            if (style == CallBarStyle.BAR) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .background(green)
                        .clickable(interactionSource = tap, indication = null) { CallActions.openCallScreen(context) }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PhoneGlyph(Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tap to return to call", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    Text(time, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            } else {
                Box(Modifier.height(barHeight).padding(start = 12.dp), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier
                            .height((barHeight - 6.dp).coerceAtLeast(18.dp))
                            .clip(CircleShape)
                            .background(green)
                            .clickable(interactionSource = tap, indication = null) { CallActions.openCallScreen(context) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhoneGlyph(Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            time.ifEmpty { "Call" },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** A small white phone handset. */
@Composable
private fun PhoneGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.05f)
            lineTo(w * 0.40f, h * 0.30f)
            lineTo(w * 0.30f, h * 0.42f)
            cubicTo(w * 0.40f, h * 0.60f, w * 0.48f, h * 0.68f, w * 0.60f, h * 0.72f)
            lineTo(w * 0.72f, h * 0.60f)
            lineTo(w * 0.96f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.96f)
            cubicTo(w * 0.40f, h * 0.98f, w * 0.02f, h * 0.60f, w * 0.04f, h * 0.18f)
            close()
        }
        drawPath(path, Color.White, style = Fill)
    }
}
