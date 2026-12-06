package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.liquidglass.suite.lockscreen.DepthCaptureService

/**
 * A screenshot without the island in it: the island steps aside, Android
 * takes its normal screenshot (saved to Gallery, with the phone's own
 * preview), then the island comes back.
 *
 * Android gives apps no warning before a power + volume-down screenshot, so
 * this only covers our own buttons (island double-tap, Control Centre). The
 * "Hide in screenshots" setting covers every other screenshot.
 */
object IslandScreenshot {

    private val handler = Handler(Looper.getMainLooper())

    /** Time for the island to vanish (and Control Centre to close) before the shot. */
    private const val HIDE_MS = 250L

    /** The capture itself is quick; the island returns once it is done. */
    private const val SHOW_MS = 1200L

    @Volatile
    private var busy = false

    /** False (with a hint) when the accessibility helper is off or Android is too old. */
    fun take(context: Context, delayMs: Long = HIDE_MS): Boolean {
        val app = context.applicationContext
        if (!DepthCaptureService.isRunning || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
            Toast.makeText(app, "Turn on the Liquid Glass helper in Accessibility to take screenshots", Toast.LENGTH_LONG).show()
            return false
        }
        if (busy) return true
        busy = true
        IslandController.setCaptureHidden(true)
        handler.postDelayed({
            val ok = DepthCaptureService.systemScreenshot()
            handler.postDelayed({
                IslandController.setCaptureHidden(false)
                busy = false
            }, if (ok) SHOW_MS else 0L)
            if (!ok) Toast.makeText(app, "This phone did not allow the screenshot", Toast.LENGTH_SHORT).show()
        }, delayMs)
        return true
    }
}
