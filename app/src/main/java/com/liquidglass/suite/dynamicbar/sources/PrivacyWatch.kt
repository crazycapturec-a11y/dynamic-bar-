package com.liquidglass.suite.dynamicbar.sources

import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.Looper
import com.liquidglass.suite.dynamicbar.IslandController
import com.liquidglass.suite.dynamicbar.QuickSettings

/**
 * iOS privacy indicators: a green dot on the island while any app uses the
 * camera, orange while one records with the microphone. Uses only public
 * callbacks (no permission needed): the camera becoming unavailable, and
 * Android's list of active recordings.
 *
 * Both are debounced: a camera that opens and closes again in a flash (face
 * unlock retrying, a viewfinder starting, a barcode scan) used to light the dot
 * for one frame and hide the island again, which looked like a blink. Now a use
 * has to last [SHOW_AFTER_MS] before the dot appears, and it clears only after
 * [CLEAR_AFTER_MS] of quiet.
 */
object PrivacyWatch {
    private val handler = Handler(Looper.getMainLooper())
    private val busyCameras = mutableSetOf<String>()
    private var cameraCallback: CameraManager.AvailabilityCallback? = null
    private var micCallback: AudioManager.AudioRecordingCallback? = null
    private var started = false
    private const val HOTWORD_SOURCE = 1999

    private const val SHOW_AFTER_MS = 1_000L
    private const val CLEAR_AFTER_MS = 2_000L

    private var cameraLit = false
    private var micLit = false

    private val cameraOn = Runnable {
        cameraLit = true
        IslandController.setCameraInUse(true)
    }
    private val cameraOff = Runnable {
        cameraLit = false
        IslandController.setCameraInUse(false)
    }
    private val micOn = Runnable {
        micLit = true
        IslandController.setMicInUse(true)
    }
    private val micOff = Runnable {
        micLit = false
        IslandController.setMicInUse(false)
    }

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext

        val cameras = app.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (cameras != null) {
            val callback = object : CameraManager.AvailabilityCallback() {
                override fun onCameraUnavailable(cameraId: String) {
                    busyCameras += cameraId
                    publishCamera()
                }

                override fun onCameraAvailable(cameraId: String) {
                    busyCameras -= cameraId
                    publishCamera()
                }
            }
            runCatching { cameras.registerAvailabilityCallback(callback, handler) }.onSuccess { cameraCallback = callback }
        }

        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null) {
            val callback = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
                    setMic(recording(configs))
                }
            }
            runCatching { audio.registerAudioRecordingCallback(callback, handler) }.onSuccess { micCallback = callback }
            setMic(recording(runCatching { audio.activeRecordingConfigurations }.getOrNull()))
        }
    }

    fun stop(context: Context) {
        if (!started) return
        started = false
        val app = context.applicationContext
        cameraCallback?.let { cb ->
            runCatching { (app.getSystemService(Context.CAMERA_SERVICE) as? CameraManager)?.unregisterAvailabilityCallback(cb) }
        }
        micCallback?.let { cb ->
            runCatching { (app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.unregisterAudioRecordingCallback(cb) }
        }
        cameraCallback = null
        micCallback = null
        busyCameras.clear()
        handler.removeCallbacks(cameraOn)
        handler.removeCallbacks(cameraOff)
        handler.removeCallbacks(micOn)
        handler.removeCallbacks(micOff)
        cameraLit = false
        micLit = false
        IslandController.setCameraInUse(false)
        IslandController.setMicInUse(false)
    }

    private fun publishCamera() {
        // The torch also takes the camera: that is not "camera in use".
        setCamera(busyCameras.isNotEmpty() && !QuickSettings.isTorchOn)
    }

    /** Camera busy: show the dot only once a real use has settled, clear it a beat after it ends. */
    private fun setCamera(busy: Boolean) {
        handler.removeCallbacks(cameraOn)
        handler.removeCallbacks(cameraOff)
        when {
            busy && !cameraLit -> handler.postDelayed(cameraOn, SHOW_AFTER_MS)
            !busy && cameraLit -> handler.postDelayed(cameraOff, CLEAR_AFTER_MS)
        }
    }

    /** Same for the microphone. */
    private fun setMic(busy: Boolean) {
        handler.removeCallbacks(micOn)
        handler.removeCallbacks(micOff)
        when {
            busy && !micLit -> handler.postDelayed(micOn, SHOW_AFTER_MS)
            !busy && micLit -> handler.postDelayed(micOff, CLEAR_AFTER_MS)
        }
    }

    private fun recording(configs: List<AudioRecordingConfiguration>?): Boolean {
        if (configs.isNullOrEmpty()) return false
        // Android 10+ reports other apps' recordings; silenced ones (another app
        // took the mic) still count, as on iOS.
        // "Hey Google / Hi Bixby" hotword listening is not a recording (Android's
        // own indicator ignores it too). getClientAudioSource() only exists from
        // Android 10: below that every recording counts, because the old call
        // threw and the runCatching default made a hotword look like a recording.
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return true
        return configs.any { runCatching { it.clientAudioSource }.getOrDefault(0) != HOTWORD_SOURCE }
    }
}
