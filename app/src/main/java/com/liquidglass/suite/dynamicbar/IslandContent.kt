package com.liquidglass.suite.dynamicbar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Everything the island can show. Each source publishes its own slot and the
 * controller picks the most important one, the way iOS orders live activities.
 */
sealed interface IslandContent {

    data object Idle : IslandContent

    data class Music(
        val title: String,
        val artist: String,
        val artwork: ImageBitmap? = null,
        val playing: Boolean = true,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val accent: Color = Color(0xFF6EE7C7),
        val packageName: String? = null,
    ) : IslandContent

    data class Call(
        val name: String,
        val incoming: Boolean,
        val startedAtMs: Long = 0L,
        val canAnswer: Boolean = false,
    ) : IslandContent

    data class Charging(val percent: Int, val fast: Boolean) : IslandContent

    data class Timer(val endsAtMs: Long, val totalMs: Long) : IslandContent

    data class Notice(
        val app: String,
        val title: String,
        val body: String,
        val icon: ImageBitmap? = null,
        val packageName: String? = null,
    ) : IslandContent
}

object IslandController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val media = MutableStateFlow<IslandContent.Music?>(null)
    private val call = MutableStateFlow<IslandContent.Call?>(null)
    private val charging = MutableStateFlow<IslandContent.Charging?>(null)
    private val timer = MutableStateFlow<IslandContent.Timer?>(null)
    private val notice = MutableStateFlow<IslandContent.Notice?>(null)

    val content: StateFlow<IslandContent> =
        combine(media, call, charging, timer, notice) { m, c, ch, t, n ->
            when {
                c != null -> c
                m != null && m.playing -> m
                ch != null -> ch
                t != null -> t
                n != null -> n
                m != null -> m
                else -> IslandContent.Idle
            }
        }.stateIn(scope, SharingStarted.Eagerly, IslandContent.Idle)

    fun setMedia(value: IslandContent.Music?) {
        media.value = value
    }

    fun setCall(value: IslandContent.Call?) {
        call.value = value
    }

    fun showCharging(percent: Int, fast: Boolean) {
        charging.value = IslandContent.Charging(percent, fast)
    }

    fun clearCharging() {
        charging.value = null
    }

    fun showNotice(value: IslandContent.Notice) {
        notice.value = value
    }

    fun clearNotice() {
        notice.value = null
    }

    fun startTimer(minutes: Int) {
        val total = minutes * 60_000L
        timer.value = IslandContent.Timer(System.currentTimeMillis() + total, total)
    }

    fun cancelTimer() {
        timer.value = null
    }
}
