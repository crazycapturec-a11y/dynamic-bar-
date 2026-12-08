package com.liquidglass.suite.ui

/**
 * Samsung sometimes answers a quick-panel switch press with a confirmation
 * dialog instead of flipping the switch: "Allow ... to turn on Bluetooth?"
 * with "Turn on" / "Turn on again tomorrow". The tile itself does not move,
 * so the switch looks broken unless that dialog's confirm button is pressed.
 *
 * Pure scoring/picking so it can be tested without Android. [score] ranks a
 * button's label; [pick] returns the index of the button to press.
 */
object DialogConfirm {

    /** Higher is better; 0 means "not a confirm button". */
    fun score(label: String): Int {
        val text = label.trim().lowercase()
            .replace('\u2011', '-').replace('\u2010', '-').replace('\u00a0', ' ')
        if (text.isEmpty()) return 0
        if (text.contains("cancel") || text == "no" || text.startsWith("no ") ||
            text.contains("don't") || text.contains("do not")) return 0
        return when {
            text == "turn on" || text == "turn on now" -> 10
            text.contains("turn on") && !text.contains("again") && !text.contains("tomorrow") -> 8
            text.contains("turn on again") || text.contains("tomorrow") -> 2
            text == "ok" || text == "okay" || text == "allow" || text == "yes" ||
                text == "confirm" || text == "done" || text == "turn on" -> 6
            text.contains("allow") || text.contains("confirm") || text.contains("enable") -> 5
            else -> 0
        }
    }

    /** Index of the button to press, or null when none looks like a confirm. */
    fun pick(labels: List<String>): Int? {
        var bestIndex: Int? = null
        var bestScore = 0
        for ((i, label) in labels.withIndex()) {
            val s = score(label)
            if (s > bestScore) {
                bestScore = s
                bestIndex = i
            }
        }
        return if (bestScore > 0) bestIndex else null
    }
}
