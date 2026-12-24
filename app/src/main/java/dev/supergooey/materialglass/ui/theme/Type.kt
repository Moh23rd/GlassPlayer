package dev.supergooey.materialglass.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/**
 * Material 3's type scale.
 *
 * Material Glass set this scale in Google Sans Flex and IBM Plex Mono, bundled
 * as font files. Glass Player keeps the stock M3 scale in the platform's
 * variable system font instead, so the APK stays small and the repo has no
 * binary font assets. The design rule from docs/appearance.md still holds:
 * one variable family across the scale, with headings getting emphasis from
 * weight rather than size.
 */
val Typography: Typography = Typography()

/**
 * The app's type scale. With [systemFont] on (the default), every style uses
 * the phone's own system font, exactly as before. With it off, the app uses
 * its own bundled-free look: the platform sans family with slightly tighter
 * tracking and heavier headings, so the choice is visible without adding a
 * font file to the APK.
 */
fun appTypography(systemFont: Boolean): Typography {
    if (systemFont) return Typography
    val base = Typography
    fun TextStyle.appStyle() = copy(
        fontFamily = FontFamily.SansSerif,
        letterSpacing = letterSpacing * 0.96f,
    )
    fun TextStyle.heading() = appStyle().copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    return Typography(
        displayLarge = base.displayLarge.heading(),
        displayMedium = base.displayMedium.heading(),
        displaySmall = base.displaySmall.heading(),
        headlineLarge = base.headlineLarge.heading(),
        headlineMedium = base.headlineMedium.heading(),
        headlineSmall = base.headlineSmall.heading(),
        titleLarge = base.titleLarge.heading(),
        titleMedium = base.titleMedium.appStyle(),
        titleSmall = base.titleSmall.appStyle(),
        bodyLarge = base.bodyLarge.appStyle(),
        bodyMedium = base.bodyMedium.appStyle(),
        bodySmall = base.bodySmall.appStyle(),
        labelLarge = base.labelLarge.appStyle(),
        labelMedium = base.labelMedium.appStyle(),
        labelSmall = base.labelSmall.appStyle(),
    )
}
