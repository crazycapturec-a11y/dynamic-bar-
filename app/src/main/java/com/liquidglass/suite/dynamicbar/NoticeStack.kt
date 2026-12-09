package com.liquidglass.suite.dynamicbar

/**
 * The last few notifications that popped up in the island, newest first.
 *
 * One card is shown at a time: the newest notice, plus a count and up to three
 * messages when the same app posted more than one (WhatsApp · 3 messages).
 * Swiping the card up shows the next one instead of losing the rest.
 *
 * Pure: no Android, unit tested.
 */
class NoticeStack(private val max: Int = MAX) {

    private val items = ArrayDeque<IslandContent.Notice>()

    /** How many notices are waiting, including the one on screen. */
    val size: Int get() = items.size

    /** Newest notice on top; a re-posted notification replaces its old copy. */
    fun push(notice: IslandContent.Notice): IslandContent.Notice {
        val key = notice.key
        if (key != null) items.removeAll { it.key == key }
        items.addFirst(notice)
        while (items.size > max) items.removeLast()
        return card() ?: notice
    }

    /** Swipe up: the top card goes and the next one takes its place. */
    fun dismissTop(): IslandContent.Notice? {
        if (items.isNotEmpty()) items.removeFirst()
        return card()
    }

    /** The notification was dismissed elsewhere (or by a swipe): drop just that one. */
    fun dismiss(key: String?): IslandContent.Notice? {
        if (key == null) return card()
        items.removeAll { it.key == key }
        return card()
    }

    fun clear() {
        items.clear()
    }

    /**
     * The card to show: the newest notice, with the count of its app's notices,
     * their message lines, and how many other apps are waiting behind it.
     */
    fun card(): IslandContent.Notice? {
        val newest = items.firstOrNull() ?: return null
        val sameApp = items.filter { it.packageName == newest.packageName }
        val others = items.size - sameApp.size
        return newest.copy(
            count = sameApp.size,
            lines = if (sameApp.size > 1) {
                // "Sender: message" reads better than the message alone, and a
                // notice without a body still shows its title.
                sameApp.take(MAX_LINES).map { n ->
                    when {
                        n.title.isNotBlank() && n.body.isNotBlank() -> "${n.title}: ${n.body}"
                        else -> n.title.ifBlank { n.body }
                    }
                }
            } else {
                emptyList()
            },
            behind = others,
        )
    }

    companion object {
        const val MAX = 5
        const val MAX_LINES = 3
    }
}
