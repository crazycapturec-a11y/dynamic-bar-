package com.liquidglass.suite.notify

/**
 * Finds a one-time code (OTP / verification code) in a notification, like
 * iOS Security Code AutoFill. Pure, so it is unit tested.
 *
 * A code is 4–8 digits (also written "123 456" or "123-456", or "G-123456")
 * in a message that talks about a code. Prices, phone numbers, dates and
 * percentages are skipped.
 */
object OtpFinder {

    private val keywords = listOf(
        "code", "otp", "one-time", "one time", "verification", "verify", "passcode", "password",
        "pin", "security", "login", "log in", "sign in", "sign-in", "2fa", "auth", "token",
        // Tamil / Sinhala / Hindi
        "குறியீடு", "கடவுச்சொல்", "சரிபார்ப்பு", "කේතය", "सुरक्षा", "कोड", "ओटीपी",
    )

    private val candidate = Regex("""(?<![\d.,₹€£$])(?:[A-Z]-)?(\d{3,4}[ -]\d{3,4}|\d{4,8})(?![\d%])""")
    private val money = Regex("""(?i)(rs\.?|lkr|inr|usd|\$|₹|€|£)\s*$""")

    fun find(title: String?, body: String?): String? {
        val text = listOfNotNull(title, body).joinToString(" \n ")
        if (text.isBlank()) return null
        val lower = text.lowercase()
        val keywordAt = keywords.mapNotNull { k -> lower.indexOf(k).takeIf { it >= 0 } }
        if (keywordAt.isEmpty()) return null

        var best: String? = null
        var bestDistance = Int.MAX_VALUE
        for (match in candidate.findAll(text)) {
            val raw = match.groupValues[1]
            val digits = raw.filter { it.isDigit() }
            if (digits.length !in 4..8) continue
            val before = text.substring(0, match.range.first)
            if (money.containsMatchIn(before.takeLast(5))) continue
            // A year next to a month name is a date, not a code.
            if (digits.length == 4 && digits.startsWith("20") && looksLikeDate(text, match.range)) continue
            // Phone numbers: long digit runs glued to + or many more digits.
            if (before.endsWith("+")) continue
            val distance = keywordAt.minOf { k -> kotlin.math.abs(k - match.range.first) }
            if (distance < bestDistance) {
                bestDistance = distance
                best = digits
            }
        }
        return best
    }

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    private fun looksLikeDate(text: String, range: IntRange): Boolean {
        val around = text.substring((range.first - 12).coerceAtLeast(0), (range.last + 12).coerceAtMost(text.length)).lowercase()
        return months.any { it in around } || Regex("""\d{1,2}[/.-]\d{1,2}[/.-]$""").containsMatchIn(text.substring(0, range.first))
    }
}
