package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager

/**
 * Where the island belongs on this particular phone: the centre of the camera
 * hole and the band it lives in, in screen pixels.
 *
 * The old build used a fixed "status bar height" guess, which is why the pill
 * ended up floating in the middle on phones with a tall cutout band. Every
 * Android phone exposes its real cutout through [WindowManager] insets, so we
 * ask for it instead of guessing.
 */
data class IslandAnchor(
    /** Horizontal centre of the camera hole (or screen centre when there is none). */
    val centerX: Int,
    /** Vertical centre of the camera hole (or the middle of the status band). */
    val centerY: Int,
    /** The cutout rectangle, when the phone reports one. */
    val cutout: Rect?,
)

object CutoutAnchor {

    fun find(context: Context): IslandAnchor {
        val (width, _) = screenSize(context)
        val cutout = cutoutRect(context)
        if (cutout != null && cutout.width() > 0 && cutout.height() > 0) {
            return IslandAnchor(cutout.centerX(), cutout.centerY(), cutout)
        }
        return IslandAnchor(width / 2, statusBarHeight(context) / 2, null)
    }

    fun screenSize(context: Context): Pair<Int, Int> {
        val manager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching { manager.currentWindowMetrics.bounds }.getOrNull()
            if (bounds != null && bounds.width() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val point = Point()
        @Suppress("DEPRECATION")
        manager.defaultDisplay.getRealSize(point)
        return point.x to point.y
    }

    fun statusBarHeight(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        val px = if (id > 0) context.resources.getDimensionPixelSize(id) else 0
        return if (px > 0) px else (28 * context.resources.displayMetrics.density).toInt()
    }

    /** The camera hole on the left or right edge while the phone is sideways, else null. */
    fun sideCutout(context: Context): Rect? {
        val rects = cutoutRects(context) ?: return null
        val (width, _) = screenSize(context)
        val index = CutoutMath.pickSideIndex(
            rects.map { CutoutMath.Box(it.left, it.top, it.right, it.bottom) },
            width,
        ) ?: return null
        return rects[index]
    }

    private fun cutoutRects(context: Context): List<Rect>? {
        val manager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.currentWindowMetrics.windowInsets.displayCutout?.boundingRects
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                manager.defaultDisplay.cutout?.boundingRects
            } else {
                null
            }
        }.getOrNull()
    }

    private fun cutoutRect(context: Context): Rect? {
        val rects = cutoutRects(context) ?: return null
        val index = CutoutMath.pickCameraIndex(
            rects.map { CutoutMath.Box(it.left, it.top, it.right, it.bottom) }
        ) ?: return null
        return rects[index]
    }
}

/** Pure geometry behind [CutoutAnchor], free of Android types so it is unit tested. */
internal object CutoutMath {

    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /**
     * Index of the camera cutout among the reported rectangles. Only rects that
     * touch the top band count (side or bottom cutouts in landscape do not), and
     * of those the narrowest wins: a notch reports a rect per side, and the
     * camera hole itself is the narrowest one.
     */
    fun pickCameraIndex(boxes: List<Box>): Int? =
        boxes.withIndex()
            .filter { (_, b) -> b.width > 0 && b.height > 0 && b.top <= b.height * 2 }
            .minByOrNull { (_, b) -> b.width }
            ?.index

    /**
     * Index of the camera cutout on the left or right edge (the phone turned
     * sideways): a rect that touches either side, the shortest one winning.
     */
    fun pickSideIndex(boxes: List<Box>, screenWidth: Int): Int? =
        boxes.withIndex()
            .filter { (_, b) ->
                b.width > 0 && b.height > 0 &&
                    (b.left <= b.width * 2 || b.right >= screenWidth - b.width * 2)
            }
            .minByOrNull { (_, b) -> b.height }
            ?.index

    /** Where the upright pill goes: its left and top edge, kept on the screen. */
    fun sidePill(camera: Box, pillWidth: Int, pillHeight: Int, screenWidth: Int, screenHeight: Int): Pair<Int, Int> {
        val centerX = (camera.left + camera.right) / 2
        val centerY = (camera.top + camera.bottom) / 2
        val left = (centerX - pillWidth / 2).coerceIn(0, (screenWidth - pillWidth).coerceAtLeast(0))
        val top = (centerY - pillHeight / 2).coerceIn(0, (screenHeight - pillHeight).coerceAtLeast(0))
        return left to top
    }

    /** Horizontal shift of the centered overlay window so the resting pill sits on the camera hole. */
    fun anchorOffsetX(
        screenWidth: Int,
        cutoutCenterX: Float?,
        autoAnchor: Boolean,
        offsetXPx: Float,
        restingWidthPx: Float,
        marginPx: Float,
    ): Int {
        val half = screenWidth / 2f
        val limit = (half - restingWidthPx / 2f - marginPx).coerceAtLeast(0f)
        val camera = if (autoAnchor && cutoutCenterX != null) cutoutCenterX - half else 0f
        return (camera + offsetXPx).coerceIn(-limit, limit).toInt()
    }
}
