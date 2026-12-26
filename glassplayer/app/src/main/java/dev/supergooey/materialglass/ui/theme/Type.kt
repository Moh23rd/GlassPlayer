package dev.supergooey.materialglass.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val BaseTypography: Typography = Typography()

/**
 * Nacre's type scale: one platform family across the whole app. Hierarchy
 * comes from weight, tracking and line height instead of extra type sizes.
 * Sizes stay in sp, so Android's font scale changes every style together.
 */
fun appTypography(systemFont: Boolean): Typography {
    val family = if (systemFont) FontFamily.Default else FontFamily.SansSerif
    val tracking = if (systemFont) 1f else 0.94f
    fun style(base: TextStyle, weight: FontWeight, size: Float, line: Float, spacing: Float): TextStyle =
        base.copy(
            fontFamily = family,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = (spacing * tracking).sp,
        )

    return Typography(
        displayLarge = style(BaseTypography.displayLarge, FontWeight.SemiBold, 54f, 60f, -1.2f),
        displayMedium = style(BaseTypography.displayMedium, FontWeight.SemiBold, 42f, 48f, -0.9f),
        displaySmall = style(BaseTypography.displaySmall, FontWeight.SemiBold, 34f, 40f, -0.6f),
        headlineLarge = style(BaseTypography.headlineLarge, FontWeight.SemiBold, 30f, 36f, -0.4f),
        headlineMedium = style(BaseTypography.headlineMedium, FontWeight.SemiBold, 27f, 33f, -0.3f),
        headlineSmall = style(BaseTypography.headlineSmall, FontWeight.SemiBold, 23f, 29f, -0.2f),
        titleLarge = style(BaseTypography.titleLarge, FontWeight.SemiBold, 21f, 27f, -0.15f),
        titleMedium = style(BaseTypography.titleMedium, FontWeight.Medium, 16f, 22f, 0f),
        titleSmall = style(BaseTypography.titleSmall, FontWeight.Medium, 14f, 20f, 0.05f),
        bodyLarge = style(BaseTypography.bodyLarge, FontWeight.Normal, 16f, 24f, 0.05f),
        bodyMedium = style(BaseTypography.bodyMedium, FontWeight.Normal, 14f, 20f, 0.1f),
        bodySmall = style(BaseTypography.bodySmall, FontWeight.Normal, 12f, 17f, 0.15f),
        labelLarge = style(BaseTypography.labelLarge, FontWeight.Medium, 14f, 20f, 0.1f),
        labelMedium = style(BaseTypography.labelMedium, FontWeight.Medium, 12f, 16f, 0.35f),
        labelSmall = style(BaseTypography.labelSmall, FontWeight.Medium, 11f, 16f, 0.8f),
    )
}

/** The default app scale, kept for the MaterialGlass theme default. */
val Typography: Typography = appTypography(systemFont = true)
