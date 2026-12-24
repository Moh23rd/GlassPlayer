package dev.moh23rd.glassplayer.widget

import dev.moh23rd.glassplayer.artwork.ArtPalette
import dev.moh23rd.glassplayer.artwork.DEFAULT_ART_PALETTE
import dev.moh23rd.glassplayer.artwork.blendArgb
import dev.moh23rd.glassplayer.artwork.decodeArtPalette
import dev.moh23rd.glassplayer.artwork.encodeArtPalette
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.lyrics.Lyrics
import dev.moh23rd.glassplayer.player.RepeatMode

/**
 * Pure Segment 16 logic: the five widget kinds, widget settings, the saved
 * widget snapshot, widget colours from the cover palette, the live lyrics
 * lines and the pill size choice. No Android types, so all of it runs in JVM
 * unit tests.
 *
 * Everything stays offline: widgets read the local playback snapshot, local
 * cover art and local lyrics. No network code is used.
 */

/** The five home-screen widgets that can be pinned. */
enum class WidgetKind(val label: String, val sizeLabel: String, val description: String) {
    Bar("Bar", "4 × 1", "Cover art, song, progress line and play/pause with next."),
    Controls("Controls", "4 × 2", "Full controls with shuffle and repeat."),
    Grid("Grid", "2 × 2", "A square card with cover art and playback controls."),
    Pill("Pill", "2 × 1 or 4 × 1", "A slim pill that grows wider on the home screen."),
    Lyrics("Live lyrics", "4 × 2", "The current and next synced lyric line."),
}

/** Widget choices from Settings → Appearance → Widgets. */
data class WidgetSettings(
    /** All widgets take their colours from the current song's cover palette. */
    val followCoverPalette: Boolean = true,
    /** The live lyrics widget shows the next synced line under the current one. */
    val showNextLyric: Boolean = true,
)

/** Fixes widget settings so they are safe to use and save. */
fun sanitizeWidgetSettings(settings: WidgetSettings): WidgetSettings = settings

/** Saves widget settings as one line of text: `palette=1;next=1`. */
fun encodeWidgetSettings(settings: WidgetSettings): String {
    val clean = sanitizeWidgetSettings(settings)
    return "palette=${widgetFlag(clean.followCoverPalette)};next=${widgetFlag(clean.showNextLyric)}"
}

/** Reads widget settings; missing or bad parts keep the defaults. */
fun decodeWidgetSettings(text: String?): WidgetSettings {
    val defaults = WidgetSettings()
    if (text.isNullOrBlank()) return defaults
    val values = HashMap<String, String>()
    for (part in text.split(';')) {
        val at = part.indexOf('=')
        if (at > 0) values[part.substring(0, at).trim()] = part.substring(at + 1).trim()
    }
    fun flag(key: String, fallback: Boolean): Boolean = when (values[key]?.lowercase()) {
        "1", "true" -> true
        "0", "false" -> false
        else -> fallback
    }
    return sanitizeWidgetSettings(
        WidgetSettings(
            followCoverPalette = flag("palette", defaults.followCoverPalette),
            showNextLyric = flag("next", defaults.showNextLyric),
        ),
    )
}

/**
 * What every widget draws: the current song, its cover palette, the playing
 * state, the queue modes and the two live lyric lines. Saved as text in the
 * widget preferences, so widgets still show the last song after the app or
 * playback service has stopped.
 */
data class WidgetSnapshot(
    val trackId: Long = -1L,
    val uri: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val folder: String = "",
    val fileModifiedSec: Long = 0L,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val shuffled: Boolean = false,
    val palette: ArtPalette? = null,
    val lyricCurrent: String = "",
    val lyricNext: String = "",
    val lyricPlaceholder: String = "",
) {
    /** True when there is a song to show. */
    val hasTrack: Boolean get() = trackId >= 0L && uri.isNotBlank()

    /** How far the song has played, from 0 to 1. */
    val progress: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

/** Builds a [Track] from the snapshot for local cover-art reads, or null when empty. */
fun WidgetSnapshot.toTrack(): Track? {
    if (!hasTrack) return null
    return Track(
        id = trackId,
        uri = uri,
        title = title.ifBlank { "Unknown title" },
        artist = artist.ifBlank { "Unknown artist" },
        album = album,
        durationMs = durationMs.coerceAtLeast(0L),
        dateAddedSec = 0L,
        fileModifiedSec = fileModifiedSec.coerceAtLeast(0L),
        folder = folder,
    )
}

/** Saves [snapshot] as one `key=value` line per field. */
fun encodeWidgetSnapshot(snapshot: WidgetSnapshot): String = listOf(
    "id=${snapshot.trackId}",
    "uri=${escapeWidgetText(snapshot.uri)}",
    "title=${escapeWidgetText(snapshot.title)}",
    "artist=${escapeWidgetText(snapshot.artist)}",
    "album=${escapeWidgetText(snapshot.album)}",
    "folder=${escapeWidgetText(snapshot.folder)}",
    "modified=${snapshot.fileModifiedSec.coerceAtLeast(0L)}",
    "playing=${widgetFlag(snapshot.isPlaying)}",
    "position=${snapshot.positionMs.coerceAtLeast(0L)}",
    "duration=${snapshot.durationMs.coerceAtLeast(0L)}",
    "repeat=${snapshot.repeatMode.name}",
    "shuffled=${widgetFlag(snapshot.shuffled)}",
    "palette=${snapshot.palette?.let { encodeArtPalette(it) }.orEmpty()}",
    "lyric=${escapeWidgetText(snapshot.lyricCurrent)}",
    "next=${escapeWidgetText(snapshot.lyricNext)}",
    "placeholder=${escapeWidgetText(snapshot.lyricPlaceholder)}",
).joinToString("\n")

/** Reads the snapshot written by [encodeWidgetSnapshot]. Missing or bad parts keep the defaults. */
fun decodeWidgetSnapshot(text: String?): WidgetSnapshot {
    val defaults = WidgetSnapshot()
    if (text.isNullOrBlank()) return defaults
    val values = HashMap<String, String>()
    for (line in text.lineSequence()) {
        val at = line.indexOf('=')
        if (at <= 0) continue
        values[line.substring(0, at).trim()] = unescapeWidgetText(line.substring(at + 1))
    }
    fun bool(key: String, fallback: Boolean): Boolean = when (values[key]?.lowercase()) {
        "1", "true" -> true
        "0", "false" -> false
        else -> fallback
    }
    fun long(key: String, fallback: Long): Long = values[key]?.trim()?.toLongOrNull() ?: fallback
    val repeat = RepeatMode.entries.firstOrNull { it.name == values["repeat"] } ?: defaults.repeatMode
    return WidgetSnapshot(
        trackId = long("id", defaults.trackId),
        uri = values["uri"].orEmpty(),
        title = values["title"].orEmpty(),
        artist = values["artist"].orEmpty(),
        album = values["album"].orEmpty(),
        folder = values["folder"].orEmpty(),
        fileModifiedSec = long("modified", 0L).coerceAtLeast(0L),
        isPlaying = bool("playing", defaults.isPlaying),
        positionMs = long("position", 0L).coerceAtLeast(0L),
        durationMs = long("duration", 0L).coerceAtLeast(0L),
        repeatMode = repeat,
        shuffled = bool("shuffled", defaults.shuffled),
        palette = decodeArtPalette(values["palette"]),
        lyricCurrent = values["lyric"].orEmpty(),
        lyricNext = values["next"].orEmpty(),
        lyricPlaceholder = values["placeholder"].orEmpty(),
    )
}

/** The colours every widget uses, built from the cover palette (or the app blue when off). */
data class WidgetColors(
    val background: Int,
    val surface: Int,
    val accent: Int,
    val onBackground: Int,
    val onBackgroundMuted: Int,
    val onAccent: Int,
    val track: Int,
)

private const val WIDGET_BLACK = 0xFF000000.toInt()
private const val WIDGET_WHITE = 0xFFFFFFFF.toInt()

/**
 * Builds dark widget colours from [palette]. With [followCoverPalette] off, or
 * when the song has no palette, the app's default blue palette is used. The
 * background, control surface and accent all move with the cover colours.
 */
fun widgetColors(palette: ArtPalette?, followCoverPalette: Boolean): WidgetColors {
    val base = if (followCoverPalette && palette != null) palette else DEFAULT_ART_PALETTE
    val background = blendArgb(base.dominant, WIDGET_BLACK, 0.66f)
    val surface = blendArgb(base.muted, WIDGET_BLACK, 0.50f)
    val accent = blendArgb(base.vibrant, WIDGET_WHITE, 0.28f)
    return WidgetColors(
        background = background,
        surface = surface,
        accent = accent,
        onBackground = WIDGET_WHITE,
        onBackgroundMuted = blendArgb(WIDGET_WHITE, background, 0.35f),
        onAccent = blendArgb(WIDGET_BLACK, accent, 0.12f),
        track = blendArgb(WIDGET_WHITE, background, 0.72f),
    )
}

/** What the live lyrics widget shows: the current line, the next line or a short note. */
data class WidgetLyricLines(
    val current: String = "",
    val next: String = "",
    val placeholder: String = "",
)

/**
 * The live lyric lines for [lyrics] at [positionMs]. Only synced lyrics have
 * live lines: the current sung line and the next main line. Plain lyrics get a
 * short note ("Lyrics are not synced"), and a song without lyrics gets
 * "No lyrics for this song". Before the first line starts, the current line is
 * a music note and the first line is the next one. Background vocals are
 * skipped when main lines exist.
 */
fun lyricWidgetLines(lyrics: Lyrics?, positionMs: Long, showNext: Boolean = true): WidgetLyricLines {
    if (lyrics == null || lyrics.lines.isEmpty()) {
        return WidgetLyricLines(placeholder = "No lyrics for this song")
    }
    if (!lyrics.synced) {
        return WidgetLyricLines(placeholder = "Lyrics are not synced")
    }
    val timed = lyrics.lines.withIndex().filter { (_, line) -> line.timeMs != null && line.text.isNotBlank() }
    if (timed.isEmpty()) {
        return WidgetLyricLines(placeholder = "Lyrics are not synced")
    }
    val main = timed.filter { (_, line) -> !line.background }
    val shown = if (main.isNotEmpty()) main else timed
    val position = positionMs.coerceAtLeast(0L)
    val activeAt = shown.indexOfLast { (_, line) -> (line.timeMs ?: Long.MAX_VALUE) <= position }
    if (activeAt < 0) {
        val first = shown.first().value.text.trim()
        return WidgetLyricLines(current = "♪", next = if (showNext) first else "")
    }
    val current = shown[activeAt].value.text.trim()
    val next = if (showNext) shown.getOrNull(activeAt + 1)?.value?.text?.trim().orEmpty() else ""
    return WidgetLyricLines(current = current, next = next)
}

/** The 2x1 pill is compact; a wider pill (about 4x1) also shows previous and next. */
fun widgetPillCompact(widthDp: Float): Boolean = widthDp < 220f

private fun widgetFlag(value: Boolean): String = if (value) "1" else "0"

private fun escapeWidgetText(text: String): String = buildString(text.length) {
    for (ch in text) {
        when (ch) {
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            else -> append(ch)
        }
    }
}

private fun unescapeWidgetText(text: String): String {
    if ('\\' !in text) return text
    val out = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val ch = text[index]
        if (ch == '\\' && index + 1 < text.length) {
            when (text[index + 1]) {
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                '\\' -> out.append('\\')
                else -> out.append(text[index + 1])
            }
            index += 2
        } else {
            out.append(ch)
            index++
        }
    }
    return out.toString()
}
