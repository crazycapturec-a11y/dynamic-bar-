package com.liquidglass.suite.dynamicbar.sources

import android.media.session.PlaybackState

/**
 * Which playback states count as "playing" for the island waveform. Players
 * other than Spotify often sit in BUFFERING or SKIPPING for a moment (YouTube,
 * browsers, radio apps), which used to freeze the bars.
 */
object MediaStates {
    fun isPlaying(state: Int?): Boolean = when (state) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        PlaybackState.STATE_CONNECTING -> true
        else -> false
    }
}
