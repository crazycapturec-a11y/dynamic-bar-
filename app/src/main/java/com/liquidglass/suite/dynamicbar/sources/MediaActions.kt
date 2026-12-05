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

    /** Jump to a position picked by dragging the progress bar. */
    fun seekTo(positionMs: Long) {
        controller?.transportControls?.seekTo(positionMs.coerceAtLeast(0L))
    }
}
