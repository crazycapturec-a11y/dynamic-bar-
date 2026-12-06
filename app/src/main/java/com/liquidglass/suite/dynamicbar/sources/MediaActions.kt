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

    /** Presses the player's own Like / Favourite button. Returns false when it has none. */
    fun like(action: String?): Boolean {
        val session = controller ?: return false
        if (action.isNullOrBlank()) return false
        return runCatching { session.transportControls.sendCustomAction(action, null) }.isSuccess
    }

    /** Jump to a position picked by dragging the progress bar. */
    fun seekTo(positionMs: Long) {
        controller?.transportControls?.seekTo(positionMs.coerceAtLeast(0L))
    }
}

/**
 * Finds the player's Like / Favourite button among its media custom actions.
 * Pure, for tests: [actions] are (action id, label) pairs. Returns the action
 * id and whether the song is already liked (the label then reads "Unlike",
 * "Remove from Liked Songs", "Liked" …).
 */
object MediaLike {
    private val likeTokens = setOf(
        "like", "liked", "unlike", "heart", "favorite", "favourite", "favorited", "favourited",
        "unfavorite", "unfavourite", "love", "loved", "unlove", "save", "saved", "unsave",
    )
    private val likedTokens = setOf("unlike", "remove", "unfavorite", "unfavourite", "unlove", "unsave", "undo")
    private val likedFirst = setOf("liked", "loved", "saved", "favorited", "favourited")

    private fun tokens(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }

    fun pick(actions: List<Pair<String, String>>): Pair<String, Boolean>? {
        for ((id, label) in actions) {
            val words = tokens("$id $label")
            if ("dislike" in words || "down" in words) continue
            val thumbsUp = ("thumb" in words || "thumbs" in words) && "up" in words
            if (!thumbsUp && words.none { it in likeTokens }) continue
            val labelWords = tokens(label)
            val liked = words.any { it in likedTokens } || labelWords.firstOrNull() in likedFirst
            return id to liked
        }
        return null
    }
}
