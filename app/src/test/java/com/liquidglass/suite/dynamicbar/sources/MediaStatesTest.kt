package com.liquidglass.suite.dynamicbar.sources

import android.media.session.PlaybackState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStatesTest {
    @Test
    fun bufferingAndSkippingStillCountAsPlaying() {
        assertTrue(MediaStates.isPlaying(PlaybackState.STATE_PLAYING))
        assertTrue(MediaStates.isPlaying(PlaybackState.STATE_BUFFERING))
        assertTrue(MediaStates.isPlaying(PlaybackState.STATE_SKIPPING_TO_NEXT))
    }

    @Test
    fun pausedStoppedAndUnknownAreNot() {
        assertFalse(MediaStates.isPlaying(PlaybackState.STATE_PAUSED))
        assertFalse(MediaStates.isPlaying(PlaybackState.STATE_STOPPED))
        assertFalse(MediaStates.isPlaying(null))
    }
}
