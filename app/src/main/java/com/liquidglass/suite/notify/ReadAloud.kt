package com.liquidglass.suite.notify

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Announce Notifications (iOS): while headphones or buds are connected, new
 * notifications are read out — app, sender and message. Never on the speaker.
 */
object ReadAloud {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = ArrayDeque<String>()

    fun announce(context: Context, app: String, title: String, body: String) {
        if (!SmartPrefs.readAloud.value) return
        if (!headphonesOn(context)) return
        val text = buildString {
            append(app)
            if (title.isNotBlank() && title != app) append(". ").append(title)
            if (body.isNotBlank()) append(": ").append(body.take(MAX_CHARS))
        }
        val engine = tts
        if (engine != null && ready) {
            speak(engine, text)
            return
        }
        pending.addLast(text)
        if (engine == null) {
            val app2 = context.applicationContext
            tts = TextToSpeech(app2) { status ->
                ready = status == TextToSpeech.SUCCESS
                val created = tts ?: return@TextToSpeech
                if (!ready) return@TextToSpeech
                runCatching { created.language = Locale.getDefault() }
                created.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                while (pending.isNotEmpty()) speak(created, pending.removeFirst())
            }
        }
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        ready = false
        pending.clear()
    }

    private fun speak(engine: TextToSpeech, text: String) {
        engine.speak(text, TextToSpeech.QUEUE_ADD, null, "notice-${text.hashCode()}")
    }

    private fun headphonesOn(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val outputs = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull() ?: return false
        return outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }

    private const val MAX_CHARS = 220
}
