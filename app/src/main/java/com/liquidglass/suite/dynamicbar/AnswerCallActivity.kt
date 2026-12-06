package com.liquidglass.suite.dynamicbar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import com.liquidglass.suite.dynamicbar.sources.CallActions
import com.liquidglass.suite.dynamicbar.sources.PhoneWatcher

/**
 * Invisible screen that asks for "Allow Island to make and manage phone
 * calls?" the first time Answer is pressed, then answers the ringing call at
 * once. Android only lets an app answer a call with that permission, and a
 * system popup can only come from an activity, not from the island's window.
 */
class AnswerCallActivity : Activity() {

    /** The permission popup is up; its answer comes back to this screen. */
    private var asking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Brought back after being killed: never sit there as an invisible
        // full-screen window that swallows every touch.
        if (savedInstanceState != null) {
            finish()
            return
        }
        // Safety net: gone after a few seconds whatever happens.
        window.decorView.postDelayed({ if (!isFinishing) finish() }, GIVE_UP_MS)
        if (PhoneWatcher.canAnswer(this)) {
            finishWith(CallActions.acceptByTelecom(this))
        } else {
            asking = true
            requestPermissions(arrayOf(Manifest.permission.ANSWER_PHONE_CALLS), REQUEST)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST) return
        asking = false
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        // The island also wants to show "On call" with the right controls now.
        if (granted) PhoneWatcher.refresh(applicationContext)
        finishWith(granted && CallActions.acceptByTelecom(this))
    }

    override fun onStop() {
        super.onStop()
        // Something else came to the front (the call screen, home): done.
        if (!isFinishing && !asking) finish()
    }

    private fun finishWith(answered: Boolean) {
        if (isFinishing) return
        // Refused (or "Don't ask again"): the phone's own incoming-call screen, never the dial pad.
        if (!answered) CallActions.openCallScreen(this)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val REQUEST = 41
        private const val GIVE_UP_MS = 15_000L

        fun start(context: Context) {
            AppLaunch.start(context, Intent(context, AnswerCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
        }
    }
}
