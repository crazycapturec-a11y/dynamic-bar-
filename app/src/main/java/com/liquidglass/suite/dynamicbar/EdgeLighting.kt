package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.RoundedCorner
import android.view.View
import android.view.WindowManager
import com.liquidglass.suite.lockscreen.DepthCaptureService
import com.liquidglass.suite.notify.EdgeStyle
import com.liquidglass.suite.notify.SmartPrefs

/**
 * Edge lighting: when a notification arrives, a light runs round the edges
 * of the screen and fades. Drawn in a see-through window that never takes
 * touches, removed as soon as the light is gone.
 */
object EdgeLighting {

    private var view: EdgeView? = null
    private var manager: WindowManager? = null

    /** [color] is the app's colour, used by the "App colour" style. */
    fun flash(context: Context, color: Int) {
        if (!SmartPrefs.edgeLighting.value) return
        if (!ScreenState.on.value) return
        val existing = view
        if (existing != null) {
            existing.restart(color)
            return
        }
        val host = DepthCaptureService.overlayContext()
        if (host == null && !Settings.canDrawOverlays(context)) return
        val type = if (host != null) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val wm = (host ?: context.applicationContext).getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val edge = EdgeView(context.applicationContext, cornerRadius(wm, context), SmartPrefs.edgeStyle.value) { remove() }
        edge.restart(color)
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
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
            // Android 12+ only lets touches pass through an app overlay that is
            // at most 80% opaque. Accessibility overlays are trusted.
            if (type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) alpha = 0.8f
        }
        if (runCatching { wm.addView(edge, layout) }.isSuccess) {
            view = edge
            manager = wm
        }
    }

    private fun remove() {
        val v = view ?: return
        runCatching { manager?.removeView(v) }
        view = null
        manager = null
    }

    private fun cornerRadius(wm: WindowManager, context: Context): Float {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = runCatching {
                wm.currentWindowMetrics.windowInsets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius
            }.getOrNull()
            if (radius != null && radius > 0) return radius.toFloat()
        }
        return 40f * context.resources.displayMetrics.density
    }
}

/** Draws the light; animates on its own clock (works with animations off). */
private class EdgeView(
    context: Context,
    private val corner: Float,
    private val style: Int,
    private val onFinished: () -> Unit,
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val matrix = Matrix()
    private var shader: SweepGradient? = null
    private var startedAt = 0L
    private var color = 0xFFFFFFFF.toInt()

    fun restart(appColor: Int) {
        color = appColor
        startedAt = SystemClock.uptimeMillis()
        shader = null
        postInvalidateOnAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        shader = null
    }

    override fun onDraw(canvas: Canvas) {
        val t = SystemClock.uptimeMillis() - startedAt
        if (t > TOTAL_MS) {
            post { onFinished() }
            return
        }
        val fade = when {
            t < FADE_IN_MS -> t / FADE_IN_MS.toFloat()
            t > TOTAL_MS - FADE_OUT_MS -> (TOTAL_MS - t) / FADE_OUT_MS.toFloat()
            else -> 1f
        }.coerceIn(0f, 1f)
        // Two soft breaths while it is lit.
        val breathe = 0.75f + 0.25f * kotlin.math.sin(t / 260.0).toFloat()

        val cx = width / 2f
        val cy = height / 2f
        val sweep = shader ?: SweepGradient(cx, cy, colors(), null).also { shader = it }
        matrix.setRotate(t * 360f / TURN_MS, cx, cy)
        sweep.setLocalMatrix(matrix)
        paint.shader = sweep

        for ((widthDp, alpha) in LAYERS) {
            val stroke = widthDp * density * breathe
            paint.strokeWidth = stroke
            paint.alpha = (255 * alpha * fade).toInt().coerceIn(0, 255)
            val inset = stroke / 2f
            rect.set(inset, inset, width - inset, height - inset)
            val r = (corner - inset).coerceAtLeast(0f)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        postInvalidateOnAnimation()
    }

    private fun colors(): IntArray = when (style) {
        EdgeStyle.APP_COLOUR -> intArrayOf(color, lighten(color), color, lighten(color), color)
        EdgeStyle.WHITE -> intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0xFFFFFFFF.toInt(), 0x66FFFFFF, 0xFFFFFFFF.toInt())
        else -> RAINBOW
    }

    private fun lighten(c: Int): Int {
        val r = (((c shr 16) and 0xFF) + 255) / 2
        val g = (((c shr 8) and 0xFF) + 255) / 2
        val b = ((c and 0xFF) + 255) / 2
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    companion object {
        const val TOTAL_MS = 2_600L
        const val FADE_IN_MS = 220L
        const val FADE_OUT_MS = 700L
        const val TURN_MS = 1_800f
        val LAYERS = listOf(3f to 1f, 8f to 0.45f, 16f to 0.18f)
        val RAINBOW = intArrayOf(
            0xFFFF2D55.toInt(), 0xFFFF9500.toInt(), 0xFFFFE620.toInt(), 0xFF34C759.toInt(),
            0xFF00C7FF.toInt(), 0xFF5E5CE6.toInt(), 0xFFBF5AF2.toInt(), 0xFFFF2D55.toInt(),
        )
    }
}
