package com.liquidglass.suite.dynamicbar.sources

import android.media.session.MediaController
import android.media.session.PlaybackState

/** Transport controls for whatever player owns the active media session. */
object MediaActions {

    @Volatile
    var controller: MediaController? = null

    fun toggle() {
        val session = controller ?: return
        if (session.playbackState?.state == PlaybackState.STATE_PLAYING) {
            session.transportControls.pause()
        } else {
            session.transportControls.play()
        }
    }

    fun next() {
        controller?.transportControls?.skipToNext()
    }

    fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    /**
     * Starts the last player again: its session if it is still around, else a
     * media Play key, which Android hands to the app that played last.
     */
    fun resume(context: android.content.Context) {
        val session = controller
        if (session != null) {
            session.transportControls.play()
            return
        }
        val audio = context.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return
        val now = android.os.SystemClock.uptimeMillis()
        listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP).forEach { action ->
            runCatching {
                audio.dispatchMediaKeyEvent(
                    android.view.KeyEvent(now, now, action, android.view.KeyEvent.KEYCODE_MEDIA_PLAY, 0)
                )
            }
        }
    }

    /** Jump to a position picked by dragging the progress bar. */
    fun seekTo(positionMs: Long) {
        controller?.transportControls?.seekTo(positionMs.coerceAtLeast(0L))
    }
}
