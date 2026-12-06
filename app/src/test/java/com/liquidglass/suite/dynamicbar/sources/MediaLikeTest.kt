package com.liquidglass.suite.dynamicbar.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** v1.37: the ☆ on the island player presses the app's own Like / Favourite button. */
class MediaLikeTest {

    @Test
    fun spotifyAddToLikedSongs() {
        assertEquals("ADD_TO" to false, MediaLike.pick(listOf("SHUFFLE" to "Shuffle", "ADD_TO" to "Add to Liked Songs")))
    }

    @Test
    fun alreadyLikedSays() {
        assertEquals("ADD_TO" to true, MediaLike.pick(listOf("ADD_TO" to "Remove from Liked Songs")))
        assertEquals("fav" to true, MediaLike.pick(listOf("fav" to "Unfavorite")))
    }

    @Test
    fun thumbsUpButNotThumbsDown() {
        val actions = listOf("thumbs_down" to "Dislike", "thumbs_up" to "Thumbs up", "radio" to "Start radio")
        assertEquals("thumbs_up" to false, MediaLike.pick(actions))
    }

    @Test
    fun startRadioIsNotAStar() {
        assertNull(MediaLike.pick(listOf("radio" to "Start radio", "repeat" to "Repeat")))
    }

    @Test
    fun noActionsNoLike() {
        assertNull(MediaLike.pick(emptyList()))
    }
}
