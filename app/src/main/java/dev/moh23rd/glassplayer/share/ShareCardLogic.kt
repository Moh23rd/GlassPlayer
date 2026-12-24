package dev.moh23rd.glassplayer.share

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.lyrics.Lyrics
import dev.moh23rd.glassplayer.stats.ListeningStats
import dev.moh23rd.glassplayer.stats.formatListeningMinutes
import dev.moh23rd.glassplayer.stats.periodStats
import dev.moh23rd.glassplayer.stats.playsLabel
import dev.moh23rd.glassplayer.stats.skipsLabel
import dev.moh23rd.glassplayer.stats.songsLabel
import java.util.Locale

/**
 * The share card rules (Segment 12): three kinds of card, six styles and
 * three sizes. Plain Kotlin, so the text and layout choices are unit tested
 * on the JVM; [ShareCardRenderer] draws the PNG on Android and
 * `ShareCardSheet` shows the plain Material preview and the actions.
 */

/** The three kinds of share card. */
enum class ShareCardKind(val label: String, val slug: String) {
    Song("Song card", "song"),
    Lyrics("Lyrics image", "lyrics"),
    Receipt("Listening receipt", "receipt"),
}

/**
 * The six card styles. Each has a top and bottom background colour, a text
 * colour and an accent colour, as ARGB values, so the preview and the PNG
 * use the same palette.
 */
enum class ShareCardStyle(
    val label: String,
    val topColor: Long,
    val bottomColor: Long,
    val textColor: Long,
    val accentColor: Long,
) {
    Classic("Classic", 0xFF101418, 0xFF22303C, 0xFFFFFFFF, 0xFF8CCBFF),
    Gradient("Gradient", 0xFF4A2ECC, 0xFFD14B8F, 0xFFFFFFFF, 0xFFFFE08A),
    Sunset("Sunset", 0xFFFF8A59, 0xFFD6336C, 0xFFFFFFFF, 0xFFFFF1B8),
    Vinyl("Vinyl", 0xFF141210, 0xFF2A241E, 0xFFF5EBDC, 0xFFE0B15A),
    Paper("Paper", 0xFFF7F1E3, 0xFFE9DFC8, 0xFF2A241C, 0xFFB3532A),
    Neon("Neon", 0xFF06202B, 0xFF0B3B44, 0xFFEAFCFF, 0xFF57F2D2),
}

/** The three card sizes, in pixels. */
enum class ShareCardSize(val label: String, val width: Int, val height: Int) {
    Story("Story", 1080, 1920),
    Portrait("Portrait", 1080, 1350),
    Square("Square", 1080, 1080),
}

/** The most lyric lines on a lyrics image. */
const val MAX_LYRICS_CARD_LINES = 6

/** A lyric line longer than this is cut and ends with an ellipsis. */
const val MAX_LYRIC_LINE_CHARS = 64

/** One label and value row of a listening receipt card. */
data class ShareReceiptRow(val label: String, val value: String)

/** Everything a share card shows, whatever its kind, style and size. */
data class ShareCardContent(
    val kind: ShareCardKind,
    val style: ShareCardStyle,
    val size: ShareCardSize,
    val eyebrow: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationLabel: String = "",
    val lyricLines: List<String> = emptyList(),
    val receiptRows: List<ShareReceiptRow> = emptyList(),
    val dateLabel: String = "",
    val footer: String = "Glass Player",
)

/** True when the card has what it needs to be drawn and saved. */
val ShareCardContent.isDrawable: Boolean
    get() = title.isNotBlank() && when (kind) {
        ShareCardKind.Lyrics -> lyricLines.isNotEmpty()
        else -> true
    }

/** A song card: the art, title, artist, album and duration. */
fun songShareCard(
    track: Track,
    style: ShareCardStyle,
    size: ShareCardSize,
    dateLabel: String = "",
): ShareCardContent = ShareCardContent(
    kind = ShareCardKind.Song,
    style = style,
    size = size,
    eyebrow = "Now playing",
    title = track.title.trim().ifEmpty { "Untitled" },
    artist = track.artist.trim().ifEmpty { "Unknown artist" },
    album = track.album.trim(),
    durationLabel = formatTime(track.durationMs),
    dateLabel = dateLabel,
)

/**
 * A lyrics image: up to [MAX_LYRICS_CARD_LINES] lines of the song's lyrics.
 * With timed lyrics and [activeLineIndex] set, six lines around the active
 * line are taken, so the card shows the part of the song that is playing.
 * Without timed lines (or without an active line) the first six non-blank
 * lines are taken. Lines longer than [MAX_LYRIC_LINE_CHARS] are cut.
 */
fun lyricsShareCard(
    track: Track,
    lyrics: Lyrics?,
    style: ShareCardStyle,
    size: ShareCardSize,
    activeLineIndex: Int? = null,
    dateLabel: String = "",
): ShareCardContent {
    val lines = lyricsCardLines(lyrics, activeLineIndex)
    return ShareCardContent(
        kind = ShareCardKind.Lyrics,
        style = style,
        size = size,
        eyebrow = "Lyrics",
        title = track.title.trim().ifEmpty { "Untitled" },
        artist = track.artist.trim().ifEmpty { "Unknown artist" },
        lyricLines = lines,
        dateLabel = dateLabel,
    )
}

/** The lyric lines a lyrics card shows, at most [MAX_LYRICS_CARD_LINES]. */
fun lyricsCardLines(lyrics: Lyrics?, activeLineIndex: Int? = null): List<String> {
    if (lyrics == null) return emptyList()
    val nonBlank = lyrics.lines
        .mapIndexed { index, line -> index to line.text.trim() }
        .filter { it.second.isNotEmpty() }
    if (nonBlank.isEmpty()) return emptyList()
    val start = if (lyrics.synced && activeLineIndex != null && lyrics.lines.indices.contains(activeLineIndex)) {
        // The non-blank line at or before the active line.
        val position = nonBlank.indexOfLast { it.first <= activeLineIndex }.coerceAtLeast(0)
        (position - 2).coerceIn(0, (nonBlank.size - MAX_LYRICS_CARD_LINES).coerceAtLeast(0))
    } else {
        0
    }
    return nonBlank.drop(start).take(MAX_LYRICS_CARD_LINES).map { cutLyricLine(it.second) }
}

private fun cutLyricLine(line: String): String =
    if (line.length <= MAX_LYRIC_LINE_CHARS) line else line.take(MAX_LYRIC_LINE_CHARS - 1).trimEnd() + "…"

/**
 * A listening receipt: the period label as the title and the period's
 * minutes, plays, songs, finishes, skips and top song, artist and genre as
 * rows. Built from [stats] and [tracks] for the seconds [fromSec, toSec).
 */
fun receiptShareCard(
    stats: ListeningStats,
    tracks: List<Track>,
    periodLabel: String,
    fromSec: Long,
    toSec: Long,
    style: ShareCardStyle,
    size: ShareCardSize,
    dateLabel: String = "",
): ShareCardContent {
    val summary = periodStats(stats, tracks, fromSec, toSec, limit = 1)
    val rows = ArrayList<ShareReceiptRow>()
    rows += ShareReceiptRow("Minutes listened", formatListeningMinutes(summary.minutes))
    rows += ShareReceiptRow("Plays", playsLabel(summary.plays))
    rows += ShareReceiptRow("Songs heard", songsLabel(summary.uniqueSongs))
    rows += ShareReceiptRow("Finished", summary.completions.toString())
    rows += ShareReceiptRow("Skipped", skipsLabel(summary.skips))
    rows += ShareReceiptRow("Top song", summary.topSongs.firstOrNull()?.track?.title ?: "—")
    rows += ShareReceiptRow("Top artist", summary.topArtists.firstOrNull()?.name ?: "—")
    summary.topGenres.firstOrNull()?.let { rows += ShareReceiptRow("Top genre", it.name) }
    val topArtist = summary.topArtists.firstOrNull()?.name
    return ShareCardContent(
        kind = ShareCardKind.Receipt,
        style = style,
        size = size,
        eyebrow = "Listening receipt",
        title = periodLabel,
        artist = if (topArtist != null) "Top artist: $topArtist" else "No plays in this period yet",
        receiptRows = rows,
        dateLabel = dateLabel,
    )
}

/**
 * The PNG file name of a card, for example "glassplayer-song-title-20261224-101500.png".
 * [stamp] is the date and time part of the file name. The title is cut to 32 letters, digits
 * and dashes; a title without any usable characters becomes "card".
 */
fun shareCardFileName(content: ShareCardContent, stamp: String): String {
    val slug = content.title.lowercase(Locale.ROOT)
        .map { if (it.isLetterOrDigit()) it else '-' }
        .joinToString("")
        .split('-')
        .filter { it.isNotEmpty() }
        .joinToString("-")
        .take(32)
        .trim('-')
        .ifEmpty { "card" }
    val cleanStamp = stamp.filter { it.isLetterOrDigit() || it == '-' }.ifEmpty { "card" }
    return "glassplayer-${content.kind.slug}-$slug-$cleanStamp.png"
}

/** The plain text sent with a shared card. */
fun shareCardText(content: ShareCardContent): String = buildString {
    append(content.title)
    if (content.artist.isNotBlank()) append(" · ").append(content.artist)
    append(" — ").append(content.footer)
}
