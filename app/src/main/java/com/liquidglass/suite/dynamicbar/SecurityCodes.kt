package com.liquidglass.suite.dynamicbar

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import com.liquidglass.suite.notify.OtpFinder
import com.liquidglass.suite.notify.SmartPrefs

/**
 * iOS Security Code AutoFill, Android style: a code in a message is copied
 * straight away and a small "Copied" pill shows in the island (or, with
 * auto-copy off, the island opens with the code and a Copy button).
 */
object SecurityCodes {
    private val handler = Handler(Looper.getMainLooper())
    private val clear = Runnable { IslandController.clearStatus(StatusKind.Code) }
    private const val SHOW_MS = 20_000L
    private const val COPIED_SHOW_MS = 3_000L

    /** Returns true when a code was found and shown. */
    fun onNotice(context: Context, app: String, title: String?, body: String?): Boolean {
        if (!SmartPrefs.codePill.value && !SmartPrefs.codeAutoCopy.value) return false
        val code = OtpFinder.find(title, body) ?: return false
        val auto = SmartPrefs.codeAutoCopy.value
        if (auto) copy(context, code, quiet = true)
        if (SmartPrefs.codePill.value) {
            // Copied: a small "Copied" pill for a moment. Not copied: the card with Copy.
            IslandController.showStatus(
                IslandContent.Status(
                    kind = StatusKind.Code,
                    title = code,
                    detail = if (auto) "Copied" else "From $app",
                    accent = Color(0xFF30D158),
                    action = if (auto) StatusAction.Dismiss else StatusAction.CopyCode,
                )
            )
            handler.removeCallbacks(clear)
            handler.postDelayed(clear, if (auto) COPIED_SHOW_MS else SHOW_MS)
            return true
        }
        return false
    }

    fun copy(context: Context, code: String, quiet: Boolean = false) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText("Security code", code)
        // Android 13+: marked sensitive, so the clipboard preview hides it.
        clip.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        runCatching { clipboard.setPrimaryClip(clip) }
        // Android 13+ shows its own "Copied" bubble.
        if (!quiet && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
        }
    }
}
