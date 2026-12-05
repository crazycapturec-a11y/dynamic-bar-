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
 */
object PrivacyWatch {
    private val handler = Handler(Looper.getMainLooper())
    private val busyCameras = mutableSetOf<String>()
    private var cameraCallback: CameraManager.AvailabilityCallback? = null
    private var micCallback: AudioManager.AudioRecordingCallback? = null
    private var started = false
    private const val HOTWORD_SOURCE = 1999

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
                    IslandController.setMicInUse(recording(configs))
                }
            }
            runCatching { audio.registerAudioRecordingCallback(callback, handler) }.onSuccess { micCallback = callback }
            IslandController.setMicInUse(recording(runCatching { audio.activeRecordingConfigurations }.getOrNull()))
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
        IslandController.setCameraInUse(false)
        IslandController.setMicInUse(false)
    }

    private fun publishCamera() {
        // The torch also takes the camera: that is not "camera in use".
        IslandController.setCameraInUse(busyCameras.isNotEmpty() && !QuickSettings.isTorchOn)
    }

    private fun recording(configs: List<AudioRecordingConfiguration>?): Boolean {
        if (configs.isNullOrEmpty()) return false
        // Android 10+ reports other apps' recordings; silenced ones (another app
        // took the mic) still count, as on iOS.
        // "Hey Google / Hi Bixby" hotword listening is not a recording (Android's
        // own indicator ignores it too).
        return configs.any { runCatching { it.clientAudioSource }.getOrDefault(0) != HOTWORD_SOURCE }
    }
}

