package com.liquidglass.suite.lockscreen

import android.app.Notification
import android.content.Context
import android.provider.Settings
import com.liquidglass.suite.dynamicbar.sources.ActiveNotice

/**
 * Applies the user's lock-screen notification settings and each notification's
 * visibility before anything is painted over the keyguard, the way SystemUI
 * does. Without this, message contents would be readable without unlocking.
 */
object LockPrivacy {

    data class Policy(
        /** Settings → Notifications → "Notifications on lock screen". */
        val showNotifications: Boolean,
        /** "Show sensitive content" on the lock screen. */
        val showPrivate: Boolean,
    )

    /**
     * Reads the system settings. If a setting cannot be read (some builds
     * restrict them), fall back to the safe choice: show notifications but hide
     * their private content.
     */
    fun policy(context: Context): Policy {
        val resolver = context.contentResolver
        val show = runCatching {
            Settings.Secure.getInt(resolver, "lock_screen_show_notifications", 1) != 0
        }.getOrDefault(true)
        val allowPrivate = runCatching {
            Settings.Secure.getInt(resolver, "lock_screen_allow_private_notifications", 1) != 0
        }.getOrDefault(false)
        return Policy(showNotifications = show, showPrivate = allowPrivate)
    }

    /** The version of [notice] that may be shown while locked, or null to hide it. */
    fun forLockScreen(notice: ActiveNotice, policy: Policy, always: Boolean = false): ActiveNotice? {
        if (!policy.showNotifications && !always) return null
        return when {
            // "Always show": secret ones still appear, but only as "Contents hidden".
            notice.visibility <= Notification.VISIBILITY_SECRET -> if (always) redact(notice) else null
            notice.visibility >= Notification.VISIBILITY_PUBLIC -> notice
            policy.showPrivate -> notice
            else -> redact(notice)
        }
    }

    fun filter(notices: List<ActiveNotice>, policy: Policy, always: Boolean = false): List<ActiveNotice> =
        notices.mapNotNull { forLockScreen(it, policy, always) }

    private fun redact(notice: ActiveNotice): ActiveNotice {
        val title = notice.publicTitle
        return if (title != null) {
            notice.copy(title = title, body = notice.publicBody.orEmpty())
        } else {
            notice.copy(title = "Notification", body = "Contents hidden")
        }
    }
}
