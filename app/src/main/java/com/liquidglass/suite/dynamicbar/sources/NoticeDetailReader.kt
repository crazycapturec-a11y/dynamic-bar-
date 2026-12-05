package com.liquidglass.suite.dynamicbar.sources

import android.app.Notification
import android.graphics.Bitmap
import android.os.Build
import android.os.Parcelable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** Reads what the long-press preview shows: full text, picture and buttons. */
internal object NoticeDetailReader {

    data class Detail(val text: String?, val picture: ImageBitmap?, val actions: List<NoticeAction>)

    fun read(notification: Notification): Detail {
        val extras = notification.extras
        val big = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val lines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString("\n") { it.toString() }
            ?.takeIf { it.isNotBlank() }
        val messages = runCatching { messagesText(notification) }.getOrNull()
        val text = (messages ?: big?.takeIf { it.isNotEmpty() } ?: lines)

        val picture = runCatching {
            @Suppress("DEPRECATION")
            val bitmap = extras?.getParcelable<Parcelable>(Notification.EXTRA_PICTURE) as? Bitmap
            bitmap?.let { scaled(it) }?.asImageBitmap()
        }.getOrNull()

        val actions = notification.actions.orEmpty().mapNotNull { action ->
            val title = action.title?.toString()?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            NoticeAction(title, action.actionIntent, action.remoteInputs.orEmpty().toList())
        }.take(3)
        return Detail(text, picture, actions)
    }

    /** MessagingStyle: the last few messages as "Name: text" lines. */
    private fun messagesText(notification: Notification): String? {
        val extras = notification.extras ?: return null
        @Suppress("DEPRECATION")
        val raw = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        val lines = raw.mapNotNull { item ->
            val bundle = item as? android.os.Bundle ?: return@mapNotNull null
            val text = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return@mapNotNull null
            val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                (bundle.getParcelable<Parcelable>("sender_person") as? android.app.Person)?.name?.toString()
            } else {
                null
            } ?: bundle.getCharSequence("sender")?.toString()
            if (sender.isNullOrBlank()) text else "$sender: $text"
        }.takeLast(6)
        return lines.joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun scaled(source: Bitmap): Bitmap {
        val maxEdge = 900
        val longest = maxOf(source.width, source.height)
        if (longest <= maxEdge) return source
        val ratio = maxEdge.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }
}
