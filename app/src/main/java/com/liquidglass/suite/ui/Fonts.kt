package com.liquidglass.suite.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.liquidglass.suite.R

/**
 * The app's own iPhone-style typeface (Inter), bundled so the UI looks the same
 * whatever system font the phone uses (Samsung font styles, for example, swap
 * the default family for handwriting). See licenses/README.md.
 */
val AppFont = FontFamily(
    Font(R.font.inter_light, FontWeight.Thin),
    Font(R.font.inter_light, FontWeight.ExtraLight),
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_bold, FontWeight.ExtraBold),
    Font(R.font.inter_bold, FontWeight.Black),
)

/** Tall, narrow face for the big lock-screen clock. */
val ClockFont = FontFamily(Font(R.font.oswald_medium, FontWeight.Medium))

/** Text style for numbers that change in place (timers, percentages): fixed-width digits. */
val TabularDigits = TextStyle(fontFamily = AppFont, fontFeatureSettings = "tnum")

private fun TextStyle.inApp() = copy(fontFamily = AppFont)

/** Material 3 type scale with every style switched to [AppFont]. */
fun appTypography(): Typography {
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.inApp(),
        displayMedium = d.displayMedium.inApp(),
        displaySmall = d.displaySmall.inApp(),
        headlineLarge = d.headlineLarge.inApp(),
        headlineMedium = d.headlineMedium.inApp(),
        headlineSmall = d.headlineSmall.inApp(),
        titleLarge = d.titleLarge.inApp(),
        titleMedium = d.titleMedium.inApp(),
        titleSmall = d.titleSmall.inApp(),
        bodyLarge = d.bodyLarge.inApp(),
        bodyMedium = d.bodyMedium.inApp(),
        bodySmall = d.bodySmall.inApp(),
        labelLarge = d.labelLarge.inApp(),
        labelMedium = d.labelMedium.inApp(),
        labelSmall = d.labelSmall.inApp(),
    )
}
