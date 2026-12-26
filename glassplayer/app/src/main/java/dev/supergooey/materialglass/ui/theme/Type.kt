package dev.supergooey.materialglass.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.nacre.player.R
import java.util.concurrent.ConcurrentHashMap

private val BaseTypography: Typography = Typography()

/** Allo's ROND axis: lower is more squared, higher is rounder. */
private const val ROND_DISPLAY = 34f
private const val ROND_TITLE = 42f
private const val ROND_BODY = 48f
private const val ROND_LABEL = 56f

private val alloFamilies = ConcurrentHashMap<Long, FontFamily>()

/**
 * Allo (https://allo.joshpuckett.me) on one optical size and roundness.
 * The variable font carries four weights: a slightly heavier text weight, a
 * calm medium, a clear semibold and a bold. Each weight pins its own wght
 * value, so Compose never fakes a bold.
 */
private fun allo(opsz: Float, rond: Float): FontFamily {
    val key = (opsz.toLong() shl 32) or rond.toLong()
    return alloFamilies.getOrPut(key) {
        fun face(weight: FontWeight, wght: Int) = Font(
            resId = R.font.allo_variable,
            weight = weight,
            style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(wght),
                FontVariation.Setting("opsz", opsz),
                FontVariation.Setting("ROND", rond),
            ),
        )
        FontFamily(
            face(FontWeight.Normal, 425),
            face(FontWeight.Medium, 540),
            face(FontWeight.SemiBold, 610),
            face(FontWeight.Bold, 700),
        )
    }
}

/** Optical size for a text size, clamped to the font's 9..32 range. */
private fun opszFor(size: Float): Float = when {
    size >= 30f -> 32f
    size >= 22f -> 26f
    size >= 18f -> 20f
    size >= 15f -> 16f
    else -> size.coerceAtLeast(9f)
}

/**
 * Nacre's type scale. Allo is the app's own voice: optical size follows each
 * step, roundness softens from display to label, and hierarchy comes from
 * weight and tracking. With [systemFont] on, the platform font is used
 * instead. Sizes stay in sp, so Android's font scale changes every style
 * together.
 */
fun appTypography(systemFont: Boolean): Typography {
    fun style(base: TextStyle, weight: FontWeight, size: Float, line: Float, spacing: Float, rond: Float): TextStyle {
        val family = if (systemFont) FontFamily.Default else allo(opszFor(size), rond)
        val tracking = if (systemFont) spacing else spacing * 0.94f
        return base.copy(
            fontFamily = family,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = tracking.sp,
        )
    }

    return Typography(
        displayLarge = style(BaseTypography.displayLarge, FontWeight.SemiBold, 54f, 60f, -1.2f, ROND_DISPLAY),
        displayMedium = style(BaseTypography.displayMedium, FontWeight.SemiBold, 42f, 48f, -0.9f, ROND_DISPLAY),
        displaySmall = style(BaseTypography.displaySmall, FontWeight.SemiBold, 34f, 40f, -0.6f, ROND_DISPLAY),
        headlineLarge = style(BaseTypography.headlineLarge, FontWeight.SemiBold, 30f, 36f, -0.4f, ROND_DISPLAY),
        headlineMedium = style(BaseTypography.headlineMedium, FontWeight.SemiBold, 27f, 33f, -0.3f, ROND_DISPLAY),
        headlineSmall = style(BaseTypography.headlineSmall, FontWeight.SemiBold, 23f, 29f, -0.2f, ROND_DISPLAY),
        titleLarge = style(BaseTypography.titleLarge, FontWeight.SemiBold, 21f, 27f, -0.15f, ROND_TITLE),
        titleMedium = style(BaseTypography.titleMedium, FontWeight.Medium, 16f, 22f, 0f, ROND_TITLE),
        titleSmall = style(BaseTypography.titleSmall, FontWeight.Medium, 14f, 20f, 0.05f, ROND_TITLE),
        bodyLarge = style(BaseTypography.bodyLarge, FontWeight.Normal, 16f, 24f, 0.05f, ROND_BODY),
        bodyMedium = style(BaseTypography.bodyMedium, FontWeight.Normal, 14f, 20f, 0.1f, ROND_BODY),
        bodySmall = style(BaseTypography.bodySmall, FontWeight.Normal, 12f, 17f, 0.15f, ROND_BODY),
        labelLarge = style(BaseTypography.labelLarge, FontWeight.Medium, 14f, 20f, 0.1f, ROND_LABEL),
        labelMedium = style(BaseTypography.labelMedium, FontWeight.Medium, 12f, 16f, 0.35f, ROND_LABEL),
        labelSmall = style(BaseTypography.labelSmall, FontWeight.Medium, 11f, 16f, 0.8f, ROND_LABEL),
    )
}

/** The default app scale, kept for the MaterialGlass theme default. */
val Typography: Typography = appTypography(systemFont = false)
