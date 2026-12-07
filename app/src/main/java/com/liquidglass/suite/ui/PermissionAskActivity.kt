package com.liquidglass.suite.ui

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle

/**
 * Invisible screen that shows Android's permission pop-up for one permission,
 * then closes. Control Centre lives in a window that can't ask by itself, so it
 * starts this instead (see [ConnectivityLists]).
 *
 * Declared in AndroidManifest.xml, hence its own file: manifest components are
 * easier to audit when each one is easy to find.
 */
class PermissionAskActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val permission = intent.getStringExtra(EXTRA_PERMISSION)
        if (savedInstanceState != null || permission == null || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            finish()
            return
        }
        window.decorView.postDelayed({ if (!isFinishing) finish() }, 30_000L)
        requestPermissions(arrayOf(permission), REQUEST)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        finish()
    }

    companion object {
        const val EXTRA_PERMISSION = "permission"
        private const val REQUEST = 41
    }
}
