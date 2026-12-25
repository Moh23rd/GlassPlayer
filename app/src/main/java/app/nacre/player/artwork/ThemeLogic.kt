package app.nacre.player.artwork

import com.materialkolor.PaletteStyle

/** How the Now Playing screen paints its background. */
enum class NowPlayingBackground(val label: String) {
    BlurredCover("Blurred cover"),
    CoverColours("Cover colours"),
    ThemeGradient("Theme gradient"),
}

/**
 * The Now Playing look: the background style, the global theme switch and the
 * blur switches. [blurEnabled] is the master switch: when it is off, the
 * player and the navigation bar show no blur at all.
 */
data class NowPlayingSettings(
    val background: NowPlayingBackground = NowPlayingBackground.BlurredCover,
    val globalTheme: Boolean = false,
    val blurEnabled: Boolean = true,
    val blurOnOpen: Boolean = true,
    val blurBehindNavigation: Boolean = true,
)

/** Encodes [NowPlayingSettings] as one saved string. */
fun encodeNowPlayingSettings(settings: NowPlayingSettings): String = listOf(
    settings.background.name,
    if (settings.globalTheme) "1" else "0",
    if (settings.blurEnabled) "1" else "0",
    if (settings.blurOnOpen) "1" else "0",
    if (settings.blurBehindNavigation) "1" else "0",
).joinToString("|")

/** Reads [NowPlayingSettings] written by [encodeNowPlayingSettings]. Bad or missing values keep the defaults. */
fun decodeNowPlayingSettings(text: String?): NowPlayingSettings {
    val defaults = NowPlayingSettings()
    if (text.isNullOrBlank()) return defaults
    val parts = text.split('|')
    fun flag(index: Int, fallback: Boolean): Boolean = when (parts.getOrNull(index)) {
        "1" -> true
        "0" -> false
        else -> fallback
    }
    return NowPlayingSettings(
        background = NowPlayingBackground.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: defaults.background,
        globalTheme = flag(1, defaults.globalTheme),
        blurEnabled = flag(2, defaults.blurEnabled),
        blurOnOpen = flag(3, defaults.blurOnOpen),
        blurBehindNavigation = flag(4, defaults.blurBehindNavigation),
    )
}

/** One ready-made theme: a seed colour and a palette style. */
data class ThemePreset(
    val id: String,
    val label: String,
    val seedArgb: Long,
    val style: PaletteStyle,
)

/** The theme presets offered in Settings → Appearance → Theme. */
val THEME_PRESETS: List<ThemePreset> = listOf(
    ThemePreset("default", "Nacre", 0xFF2F6B58, PaletteStyle.TonalSpot),
    ThemePreset("ocean", "Ocean", 0xFF0E7490, PaletteStyle.Vibrant),
    ThemePreset("forest", "Forest", 0xFF2E7D32, PaletteStyle.TonalSpot),
    ThemePreset("sunset", "Sunset", 0xFFE0623A, PaletteStyle.Expressive),
    ThemePreset("berry", "Berry", 0xFFAD2E6B, PaletteStyle.Vibrant),
    ThemePreset("mono", "Mono", 0xFF4A4A55, PaletteStyle.Monochrome),
)

/**
 * The launcher icons the listener can pick: the Pearl mark and five
 * alternates drawn in the same one-ink geometric language. [aliasSuffix]
 * names the enabled launcher alias in the manifest.
 */
enum class AppIcon(val label: String, val aliasSuffix: String) {
    Default("Pearl", "IconDefault"),
    Wave("Waveform", "IconWave"),
    Disc("Disc", "IconDisc"),
    Glass("Dew", "IconGlass"),
    Spark("Spark", "IconSpark"),
    Moon("Moon", "IconMoon"),
}

/** The full class name of the manifest alias for [icon]. */
fun appIconAlias(icon: AppIcon): String = "app.nacre.player.${icon.aliasSuffix}"
