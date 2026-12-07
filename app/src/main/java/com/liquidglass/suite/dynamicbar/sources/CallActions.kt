package com.liquidglass.suite.dynamicbar.sources

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.core.content.ContextCompat
import com.liquidglass.suite.dynamicbar.AnswerCallActivity
import com.liquidglass.suite.dynamicbar.AppLaunch

/** Answer / decline, with a dialer fallback when the permission or API is missing. */
object CallActions {

    private val main = Handler(Looper.getMainLooper())

    /** Set while an answer attempt is being checked, so repeated taps do not stack up. */
    private var answering = false

    /**
     * Answers the ringing call, checking after each try that it really worked
     * (some phones accept a request and then quietly do nothing):
     *
     * 1. the phone app's own Answer button from its call notification (what
     *    Samsung's call screen itself uses),
     * 2. Android's answer, when the island may manage calls,
     * 3. the one-time "Allow … to manage phone calls?" popup (it answers as
     *    soon as you allow it), or the phone's incoming-call screen so you
     *    can answer there — never a dead button.
     *
     * WhatsApp, Telegram and other app calls: that app's own Answer button.
     */
    fun answer(context: Context) {
        val app = context.applicationContext
        val call = CallNotices.current
        if (call != null && !call.telephony && !PhoneWatcher.isPhoneRinging) {
            if (!CallNotices.send(call.answer)) openCallApp(app, call.packageName)
            return
        }
        if (answering) return
        val steps = mutableListOf<() -> Boolean>()
        call?.answer?.let { button -> steps.add { CallNotices.send(button) } }
        if (hasAnswerPermission(app)) steps.add { acceptByTelecom(app) }
        tryNext(app, steps)
    }

    /** Runs the next answer step; if the phone still rings a moment later, the one after. */
    private fun tryNext(app: Context, steps: MutableList<() -> Boolean>) {
        while (steps.isNotEmpty()) {
            val step = steps.removeAt(0)
            if (!step()) continue
            answering = true
            main.postDelayed({
                answering = false
                if (PhoneWatcher.isRinging) tryNext(app, steps)
            }, CHECK_MS)
            return
        }
        // Nothing worked (or nothing could be tried): ask for the permission,
        // which answers at once, or show the phone's own incoming-call screen.
        if (hasAnswerPermission(app)) openCallScreen(app) else AnswerCallActivity.start(app)
    }

    /** TelecomManager.acceptRingingCall: needs ANSWER_PHONE_CALLS. */
    @SuppressLint("MissingPermission") // Checked on the first line.
    fun acceptByTelecom(context: Context): Boolean {
        if (!hasAnswerPermission(context)) return false
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
        @Suppress("DEPRECATION")
        return runCatching { telecom.acceptRingingCall(VideoProfile.STATE_AUDIO_ONLY) }.isSuccess ||
            runCatching { telecom.acceptRingingCall() }.isSuccess
    }

    private fun openCallApp(context: Context, packageName: String) {
        if (!AppLaunch.app(context, packageName)) openCallScreen(context)
    }

    private const val CHECK_MS = 1_200L

    /** The phone app's call screen (incoming or in a call); the dialer only as a last resort. */
    @SuppressLint("MissingPermission")
    fun openCallScreen(context: Context) {
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val shown = telecom != null && PhoneWatcher.hasPermission(context) &&
            runCatching { telecom.showInCallScreen(false) }.isSuccess
        if (!shown) openDialer(context)
    }

    /**
     * Hangs up or rejects the call. TelecomManager.endCall only exists on
     * Android 9+ and needs ANSWER_PHONE_CALLS; when it is unavailable or the
     * system refuses, the call card stays up (the phone is still ringing) and
     * the dialer opens instead of pretending the call ended.
     */
    @SuppressLint("MissingPermission")
    fun decline(context: Context) {
        val call = CallNotices.current
        val phoneCall = call == null || call.telephony || PhoneWatcher.isPhoneRinging || PhoneWatcher.isOffHook
        if (phoneCall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            hasAnswerPermission(context) && endCallApi28(context)
        ) return
        val button = if (call?.incoming == true) call.decline ?: call.hangUp else call?.hangUp ?: call?.decline
        if (CallNotices.send(button)) return
        openCallScreen(context)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun endCallApi28(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            ?: return false
        return runCatching { telecom.endCall() }.getOrDefault(false)
    }

    /** Is the call on the loudspeaker? */
    fun speakerOn(audio: AudioManager): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audio.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        } else {
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn
        }
    }.getOrDefault(false)

    /**
     * Mute in the island: the call notification's own Mute button when it has
     * one, otherwise the phone's microphone mute. If the phone ignores it, the
     * call screen opens so it can be done there.
     */
    fun toggleMute(context: Context) {
        val app = context.applicationContext
        val call = CallNotices.current
        if (CallNotices.send(call?.mute)) {
            refreshSoon()
            return
        }
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio == null) {
            openCallScreen(app)
            return
        }
        val before = runCatching { audio.isMicrophoneMute }.getOrDefault(false)
        runCatching { audio.isMicrophoneMute = !before }
        main.postDelayed({
            val now = runCatching { audio.isMicrophoneMute }.getOrDefault(before)
            if (now == before) openCallScreen(app)
            PhoneWatcher.republish()
        }, VERIFY_MS)
    }

    /** Speaker in the island: the notification's button, else the phone's loudspeaker route. */
    fun toggleSpeaker(context: Context) {
        val app = context.applicationContext
        val call = CallNotices.current
        if (CallNotices.send(call?.speaker)) {
            refreshSoon()
            return
        }
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio == null) {
            openCallScreen(app)
            return
        }
        val before = speakerOn(audio)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (before) {
                    audio.clearCommunicationDevice()
                } else {
                    audio.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                        ?.let { audio.setCommunicationDevice(it) }
                }
            } else {
                @Suppress("DEPRECATION")
                audio.isSpeakerphoneOn = !before
            }
        }
        main.postDelayed({
            if (speakerOn(audio) == before) openCallScreen(app)
            PhoneWatcher.republish()
        }, VERIFY_MS)
    }

    /** Hold: only the phone app can do it; its own button when there is one, else its call screen. */
    fun toggleHold(context: Context) {
        val call = CallNotices.current
        if (CallNotices.send(call?.hold)) {
            refreshSoon()
            return
        }
        openCallScreen(context.applicationContext)
    }

    private fun refreshSoon() {
        main.postDelayed({ PhoneWatcher.republish() }, VERIFY_MS)
    }

    private const val VERIFY_MS = 450L

    fun openDialer(context: Context) {
        AppLaunch.start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
    }

    private fun hasAnswerPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
}
