package com.liquidglass.suite.dynamicbar

/**
 * Pure layout calculations for the island notification card.
 *
 * The card used to choose one of a few fixed heights. That clipped long text
 * and the taller accessible action buttons. These estimates are deliberately
 * conservative: the composable uses the same maximum line counts, so a long
 * notification gets a taller card instead of being cut off.
 */
internal object NoticeLayout {
    const val MAX_GROUP_LINES = 3
    const val MAX_TITLE_LINES = 2
    const val MAX_BODY_LINES = 3
    const val MAX_GROUP_LINE_LINES = 2

    /** Estimate wrapped lines without depending on Android or Compose. */
    fun estimatedLines(text: String, maxLines: Int, charsPerLine: Int = 34): Int {
        if (text.isBlank() || maxLines <= 0) return 0
        val width = charsPerLine.coerceAtLeast(1)
        return text.split('\n').sumOf { line ->
            val length = line.trim().length
            if (length == 0) 1 else (length + width - 1) / width
        }.coerceIn(1, maxLines)
    }

    /** Approximate characters that fit beside the artwork and Open button. */
    fun charsPerLine(cardWidthDp: Float): Int =
        ((cardWidthDp - 154f) / 8f).toInt().coerceIn(12, 48)

    private fun textHeight(
        title: String,
        body: String,
        groupedLines: List<String>,
        behind: Int,
        charsPerLine: Int,
    ): Int {
        val grouped = groupedLines.size >= 2
        val textLines = if (grouped) {
            groupedLines.take(MAX_GROUP_LINES).sumOf { estimatedLines(it, MAX_GROUP_LINE_LINES, charsPerLine) }
        } else {
            estimatedLines(title, MAX_TITLE_LINES, charsPerLine) + estimatedLines(body, MAX_BODY_LINES, charsPerLine)
        }
        val lineHeight = if (grouped) 18 else 20
        val groupedSpacing = if (grouped) (groupedLines.take(MAX_GROUP_LINES).size - 1).coerceAtLeast(0) * 2 else 0
        val header = 16 + textLines * lineHeight + groupedSpacing + if (behind > 0) 16 else 0
        return header.coerceAtLeast(48)
    }

    /** Height of the fully expanded card, in dp. */
    fun expandedHeightDp(
        title: String,
        body: String,
        groupedLines: List<String>,
        hasActions: Boolean,
        replyOpen: Boolean,
        behind: Int,
        charsPerLine: Int = 24,
    ): Int {
        val controls = when {
            replyOpen -> 56
            hasActions -> 48
            else -> 0
        }
        val spacing = if (controls > 0) 8 else 0
        // 22dp vertical padding; 48dp is the minimum header/open-button height.
        return (22 + textHeight(title, body, groupedLines, behind, charsPerLine) + spacing + controls)
            .coerceIn(112, 320)
    }

    /** Height of the automatic CardAlert preview (quick actions are hidden). */
    fun alertHeightDp(
        title: String,
        body: String,
        groupedLines: List<String>,
        behind: Int,
        charsPerLine: Int = 24,
    ): Int = (22 + textHeight(title, body, groupedLines, behind, charsPerLine)).coerceIn(104, 240)
}
