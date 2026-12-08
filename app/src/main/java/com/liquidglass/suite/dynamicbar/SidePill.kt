package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager

/**
 * The island while the phone is sideways, like iPhone: an upright black pill
 * sitting on the camera at the left or right edge. It is gone while a video
 * or game fills the screen (the status bar is hidden), and it never takes
 * touches, so it cannot get in the way of the app.
 *
 * A 1 px probe window tells us when the status bar is hidden: Android hands
 * every window the system bars' visibility in its insets.
 */
internal class SidePill(private val context: Context) {

    private var manager: WindowManager? = null
    private var windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    private var pill: View? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var probe: View? = null
    private var barsHidden = false

    /** True while the phone is sideways. */
    val landscape: Boolean
        get() = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    fun attach(manager: WindowManager, windowType: Int) {
        this.manager = manager
        this.windowType = windowType
        addProbe()
        refresh()
    }

    fun detach() {
        val wm = manager
        pill?.let { view -> runCatching { wm?.removeView(view) } }
        probe?.let { view -> runCatching { wm?.removeView(view) } }
        pill = null
        pillParams = null
        probe = null
        manager = null
    }

    /** Re-reads the rotation and the camera, then shows, moves or hides the pill. */
    fun refresh() {
        val wm = manager ?: return
        val camera = if (landscape) CutoutAnchor.sideCutout(context) else null
        // With "hide when idle" on, the pill shows only while something is live
        // (music, a call, a timer…), as it does upright.
        val busy = IslandController.content.value !is IslandContent.Idle
        val show = camera != null && !barsHidden && !AppHideWatch.hidden.value && (busy || !IslandPrefs.hideWhenIdle.value)
        if (!show) {
            pill?.visibility = View.GONE
            return
        }
        val box = CutoutMath.Box(camera!!.left, camera.top, camera.right, camera.bottom)
        val density = context.resources.displayMetrics.density
        val scale = IslandPrefs.widthScaleFor(
            IslandPrefs.geometry.value,
            IslandPrefs.autoSize.value,
            // The portrait width, so the pill is as long as the portrait island.
            context.resources.configuration.screenHeightDp,
        )
        // The portrait resting pill (126 x 37 dp, like iPhone), stood upright, and always
        // big enough to hide the camera.
        val width = maxOf((IslandSizing.RESTING_HEIGHT_DP * density).toInt(), box.width + (10 * density).toInt())
        val height = maxOf((IslandSizing.RESTING_WIDTH_DP * scale * density).toInt(), box.height + (24 * density).toInt())
        val (screenWidth, screenHeight) = CutoutAnchor.screenSize(context)
        val (left, top) = CutoutMath.sidePill(box, width, height, screenWidth, screenHeight)

        val existing = pill
        val layout = pillParams
        if (existing != null && layout != null) {
            existing.visibility = View.VISIBLE
            (existing.background as? GradientDrawable)?.cornerRadius = width / 2f
            if (layout.x != left || layout.y != top || layout.width != width || layout.height != height) {
                layout.x = left
                layout.y = top
                layout.width = width
                layout.height = height
                runCatching { wm.updateViewLayout(existing, layout) }
            }
            return
        }

        val view = View(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = width / 2f
            }
        }
        val params = baseParams(width, height).apply {
            x = left
            y = top
            flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            if (IslandPrefs.hideInScreenshots.value) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        }
        if (runCatching { wm.addView(view, params) }.isSuccess) {
            pill = view
            pillParams = params
        }
    }

    private fun addProbe() {
        val wm = manager ?: return
        if (probe != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val view = View(context)
        view.setOnApplyWindowInsetsListener { v, insets ->
            val hidden = !insets.isVisible(WindowInsets.Type.statusBars())
            if (hidden != barsHidden) {
                barsHidden = hidden
                v.post { refresh() }
            }
            insets
        }
        if (runCatching { wm.addView(view, baseParams(1, 1)) }.isSuccess) probe = view
    }

    private fun baseParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        windowType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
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
    }
}
