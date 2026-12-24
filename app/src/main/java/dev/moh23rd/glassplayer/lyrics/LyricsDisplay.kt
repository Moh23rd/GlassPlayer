package dev.moh23rd.glassplayer.lyrics

/** The font size of the lyrics. [scale] multiplies the line's text size. */
enum class LyricsFontSize(val label: String, val scale: Float) {
    Small("Small", 0.86f),
    Medium("Medium", 1f),
    Large("Large", 1.18f),
    ExtraLarge("Extra large", 1.38f),
}

/** How the active lyric line stands out. */
enum class LyricsHighlightStyle(val label: String, val description: String) {
    Bold("Bold", "The active line is bright and bold."),
    Glow("Glow", "The active line glows."),
    Accent("Accent", "The active line takes a light tint of the theme colour."),
}

/** The default time the lyrics controls stay before they hide in immersive mode, in seconds. */
const val DEFAULT_LYRICS_AUTO_HIDE_SEC = 5

/** The auto-hide delay choices, in seconds. Zero means the controls never hide on their own. */
val LYRICS_AUTO_HIDE_OPTIONS_SEC = listOf(0, 3, 5, 10)

/** The label of an auto-hide delay: "Never", "3 s", "5 s" or "10 s". */
fun lyricsAutoHideLabel(sec: Int): String = if (sec <= 0) "Never" else "$sec s"

/**
 * How lyrics look on the Lyrics screen (Settings → Appearance → Lyrics):
 * font size, the active line highlight style, word-by-word highlight and
 * glow, duet layout, background vocals, animated blur, the auto-hide delay
 * and immersive mode.
 */
data class LyricsDisplaySettings(
    val fontSize: LyricsFontSize = LyricsFontSize.Medium,
    val highlightStyle: LyricsHighlightStyle = LyricsHighlightStyle.Bold,
    val wordHighlight: Boolean = true,
    val wordGlow: Boolean = true,
    val duetLayout: Boolean = true,
    val backgroundVocals: Boolean = true,
    val animatedBlur: Boolean = true,
    val autoHideDelaySec: Int = DEFAULT_LYRICS_AUTO_HIDE_SEC,
    val immersiveMode: Boolean = false,
)

/** Keeps the auto-hide delay between 0 and 60 seconds. */
fun sanitizeLyricsDisplaySettings(settings: LyricsDisplaySettings): LyricsDisplaySettings =
    settings.copy(autoHideDelaySec = settings.autoHideDelaySec.coerceIn(0, 60))

/** Saves the lyrics display choices as one line of text: `size=Large;style=Glow;...`. */
fun encodeLyricsDisplaySettings(settings: LyricsDisplaySettings): String {
    val clean = sanitizeLyricsDisplaySettings(settings)
    return listOf(
        "size=${clean.fontSize.name}",
        "style=${clean.highlightStyle.name}",
        "word=${flag(clean.wordHighlight)}",
        "glow=${flag(clean.wordGlow)}",
        "duet=${flag(clean.duetLayout)}",
        "bg=${flag(clean.backgroundVocals)}",
        "blur=${flag(clean.animatedBlur)}",
        "hide=${clean.autoHideDelaySec}",
        "immersive=${flag(clean.immersiveMode)}",
    ).joinToString(";")
}

/** Reads saved lyrics display choices. Missing or bad parts keep the defaults. */
fun decodeLyricsDisplaySettings(text: String?): LyricsDisplaySettings {
    val defaults = LyricsDisplaySettings()
    if (text.isNullOrBlank()) return defaults
    val values = HashMap<String, String>()
    for (part in text.split(';')) {
        val eq = part.indexOf('=')
        if (eq <= 0) continue
        values[part.substring(0, eq).trim()] = part.substring(eq + 1).trim()
    }
    fun bool(key: String, fallback: Boolean): Boolean = when (values[key]?.lowercase()) {
        "1", "true" -> true
        "0", "false" -> false
        else -> fallback
    }
    return sanitizeLyricsDisplaySettings(
        LyricsDisplaySettings(
            fontSize = LyricsFontSize.entries.firstOrNull { it.name == values["size"] } ?: defaults.fontSize,
            highlightStyle = LyricsHighlightStyle.entries.firstOrNull { it.name == values["style"] }
                ?: defaults.highlightStyle,
            wordHighlight = bool("word", defaults.wordHighlight),
            wordGlow = bool("glow", defaults.wordGlow),
            duetLayout = bool("duet", defaults.duetLayout),
            backgroundVocals = bool("bg", defaults.backgroundVocals),
            animatedBlur = bool("blur", defaults.animatedBlur),
            autoHideDelaySec = values["hide"]?.toIntOrNull()?.coerceIn(0, 60) ?: defaults.autoHideDelaySec,
            immersiveMode = bool("immersive", defaults.immersiveMode),
        ),
    )
}

private fun flag(value: Boolean): String = if (value) "1" else "0"
