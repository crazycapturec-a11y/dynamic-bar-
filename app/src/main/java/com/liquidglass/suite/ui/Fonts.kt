package com.liquidglass.suite.ui

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

/**
 * Text style for numbers that change in place (timers, percentages): fixed-width
 * digits, in whichever face the iOS font switch selects.
 */
val TabularDigits: TextStyle
    @Composable get() {
        val iosFont by GlassPrefs.iosFont.collectAsState()
        return TextStyle(
            fontFamily = if (iosFont) AppFont else FontFamily.Default,
            fontFeatureSettings = "tnum",
        )
    }

/**
 * iOS tracking. SF Pro is set tighter than Android's default, and Inter runs a
 * little wider than SF, so every size gets a small negative letter-spacing that
 * grows with the text. This is the difference between "an Android app dressed
 * like iOS" and type that lands the same way: it is applied to the default
 * style, so every Text that does not set its own tracking inherits it.
 */
internal fun TextStyle.iosTracking(): TextStyle {
    val pt = fontSize.value
    if (!pt.isFinite() || pt <= 0f) return this
    val tracking = when {
        pt >= 40f -> -0.6f
        pt >= 28f -> -0.4f
        pt >= 22f -> -0.3f
        pt >= 17f -> -0.2f
        pt >= 13f -> -0.15f
        else -> -0.05f
    }
    return copy(letterSpacing = tracking.sp)
}

private fun TextStyle.inApp(useAppFont: Boolean) =
    copy(fontFamily = if (useAppFont) AppFont else FontFamily.Default).iosTracking()

/**
 * Material 3 type scale with every style switched to [AppFont] and iOS tracking.
 * [useAppFont] false keeps the phone's own font (Settings → Blur & Liquid Glass
 * → iOS font) while keeping the tracking.
 */
fun appTypography(useAppFont: Boolean = true): Typography {
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.inApp(useAppFont),
        displayMedium = d.displayMedium.inApp(useAppFont),
        displaySmall = d.displaySmall.inApp(useAppFont),
        headlineLarge = d.headlineLarge.inApp(useAppFont),
        headlineMedium = d.headlineMedium.inApp(useAppFont),
        headlineSmall = d.headlineSmall.inApp(useAppFont),
        titleLarge = d.titleLarge.inApp(useAppFont),
        titleMedium = d.titleMedium.inApp(useAppFont),
        titleSmall = d.titleSmall.inApp(useAppFont),
        bodyLarge = d.bodyLarge.inApp(useAppFont),
        bodyMedium = d.bodyMedium.inApp(useAppFont),
        bodySmall = d.bodySmall.inApp(useAppFont),
        labelLarge = d.labelLarge.inApp(useAppFont),
        labelMedium = d.labelMedium.inApp(useAppFont),
        labelSmall = d.labelSmall.inApp(useAppFont),
    )
}
