package app.nacre.player.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * The type scale (spec 3.1): eleven steps from Large Title (34 sp) to
 * Caption 2 (11 sp), sized on the 17 sp body. Base styles are Regular; the
 * `*Emphasized` styles are the heavier partner each step uses for hierarchy.
 * Sizes and line heights are in sp, so Android's font scale moves them all.
 */
@Immutable
class NacreType internal constructor(
    val largeTitle: TextStyle,
    val largeTitleEmphasized: TextStyle,
    val title1: TextStyle,
    val title1Emphasized: TextStyle,
    val title2: TextStyle,
    val title2Emphasized: TextStyle,
    val title3: TextStyle,
    val title3Emphasized: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val bodyEmphasized: TextStyle,
    val callout: TextStyle,
    val calloutEmphasized: TextStyle,
    val subhead: TextStyle,
    val subheadEmphasized: TextStyle,
    val footnote: TextStyle,
    val footnoteEmphasized: TextStyle,
    val caption1: TextStyle,
    val caption1Emphasized: TextStyle,
    val caption2: TextStyle,
    val caption2Emphasized: TextStyle,
)

/** Languages whose scripts do not take added letter spacing. */
private val WideScriptLanguages = setOf("zh", "ja", "ko", "th", "lo", "km", "my", "bo", "dz")

private fun latinTracking(locale: Locale): Boolean = locale.language !in WideScriptLanguages

/**
 * Builds the type scale for [family] (the app font, or the platform font when
 * the user turns on System font). Tracking follows the phone locale: the
 * spacing in the spec is set to 0 for non-Latin scripts.
 */
fun nacreType(family: FontFamily, locale: Locale = Locale.getDefault()): NacreType {
    val track = latinTracking(locale)

    fun style(
        size: Int,
        line: Int,
        weight: FontWeight,
        tracking: Float,
    ): TextStyle = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = if (track) tracking.sp else 0.sp,
    )

    fun pair(size: Int, line: Int, tracking: Float, emphasize: FontWeight): Pair<TextStyle, TextStyle> =
        style(size, line, FontWeight.Normal, tracking) to style(size, line, emphasize, tracking)

    val largeTitle = pair(34, 41, 0.40f, FontWeight.Bold)
    val title1 = pair(28, 34, 0.38f, FontWeight.Bold)
    val title2 = pair(22, 28, -0.26f, FontWeight.SemiBold)
    val title3 = pair(20, 25, -0.45f, FontWeight.SemiBold)
    val body = pair(17, 22, -0.43f, FontWeight.SemiBold)
    val callout = pair(16, 21, -0.31f, FontWeight.SemiBold)
    val subhead = pair(15, 20, -0.23f, FontWeight.SemiBold)
    val footnote = pair(13, 18, -0.08f, FontWeight.SemiBold)
    val caption1 = pair(12, 16, 0f, FontWeight.SemiBold)
    val caption2 = pair(11, 13, 0.06f, FontWeight.SemiBold)

    return NacreType(
        largeTitle = largeTitle.first,
        largeTitleEmphasized = largeTitle.second,
        title1 = title1.first,
        title1Emphasized = title1.second,
        title2 = title2.first,
        title2Emphasized = title2.second,
        title3 = title3.first,
        title3Emphasized = title3.second,
        headline = style(17, 22, FontWeight.SemiBold, -0.43f),
        body = body.first,
        bodyEmphasized = body.second,
        callout = callout.first,
        calloutEmphasized = callout.second,
        subhead = subhead.first,
        subheadEmphasized = subhead.second,
        footnote = footnote.first,
        footnoteEmphasized = footnote.second,
        caption1 = caption1.first,
        caption1Emphasized = caption1.second,
        caption2 = caption2.first,
        caption2Emphasized = caption2.second,
    )
}

/** Tabular figures for numbers that tick: times, counts, timers, percentages. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
