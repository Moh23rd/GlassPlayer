package dev.moh23rd.glassplayer.library

import dev.moh23rd.glassplayer.data.Track
import java.util.Locale

/**
 * How the Library reads artist names. All switches start off, which keeps
 * the plain behaviour: one artist per song from its artist tag, and albums
 * grouped by album name.
 *
 * [splitSeparators] splits an artist tag on `;`, `,`, `&`, `feat.`, `ft.`,
 * `featuring`, `with`, `vs.` and `x` (a slash is left alone, so "AC/DC" stays
 * one name). [featuredFromTitle] reads featured artists from the song title
 * ("Song (feat. Name)", "Song [ft. Name]", "Song feat. Name") and adds them
 * to the song's artists; the title itself is not changed in the library.
 * [albumArtistGrouping] keeps albums with the same name by different main
 * artists apart (two "Greatest Hits" albums no longer merge).
 */
data class ArtistParsing(
    val splitSeparators: Boolean = false,
    val featuredFromTitle: Boolean = false,
    val albumArtistGrouping: Boolean = false,
) {
    /** True when none of the parsing switches is on. */
    val isActive: Boolean get() = splitSeparators || featuredFromTitle || albumArtistGrouping
}

/** The plain artist reading: every switch off. */
val DEFAULT_ARTIST_PARSING = ArtistParsing()

// Separators between artist names. A slash is not one of them, so "AC/DC" stays whole.
private val ARTIST_SEPARATOR = Regex(
    "\\s*(?:;|,|&|\\s+(?:featuring|feat\\.?|ft\\.?|vs\\.?|with|x)\\s+)\\s*",
    RegexOption.IGNORE_CASE,
)

private val FEATURED_BRACKET = Regex(
    "\\s*[\\(\\[]\\s*(?:featuring|feat\\.?|ft\\.?|with)\\s+([^\\)\\]]+)[\\)\\]]",
    RegexOption.IGNORE_CASE,
)

private val FEATURED_TAIL = Regex(
    "\\s+(?:featuring|feat\\.?|ft\\.?)\\s+(.+)$",
    RegexOption.IGNORE_CASE,
)

/** Splits an artist tag on the supported separators and removes blanks and repeats. */
fun splitArtists(raw: String): List<String> {
    val text = raw.trim()
    if (text.isEmpty()) return emptyList()
    return text.split(ARTIST_SEPARATOR)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
}

/** The song title with its featured-artist parts removed ("Song (feat. B)" becomes "Song"). */
fun titleWithoutFeatured(title: String): String {
    var text = FEATURED_BRACKET.replace(title) { " " }
    FEATURED_TAIL.find(text)?.let { match -> text = text.substring(0, match.range.first) }
    return text.trim().trimEnd('-', '–', '—', ':', ',').trim()
}

/** The featured artists named in [title]: "(feat. Name)", "[ft. Name]", "feat. Name", "with Name". */
fun featuredArtists(title: String): List<String> {
    val found = mutableListOf<String>()
    FEATURED_BRACKET.findAll(title).forEach { match -> found += splitArtists(match.groupValues[1]) }
    val stripped = FEATURED_BRACKET.replace(title) { " " }
    FEATURED_TAIL.find(stripped)?.let { match -> found += splitArtists(match.groupValues[1]) }
    return found
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
}

/**
 * The artist names [track] belongs to under [parsing]: its artist tag (split
 * on separators when [ArtistParsing.splitSeparators] is on) plus the featured
 * artists from its title when [ArtistParsing.featuredFromTitle] is on.
 */
fun artistNamesFor(track: Track, parsing: ArtistParsing = DEFAULT_ARTIST_PARSING): List<String> {
    val raw = artistName(track)
    val names = mutableListOf<String>()
    if (parsing.splitSeparators) {
        names += splitArtists(raw).ifEmpty { listOf(raw) }
    } else {
        names += raw
    }
    if (parsing.featuredFromTitle) {
        names += featuredArtists(track.title)
    }
    return names
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
}

private const val ALBUM_ARTIST_SEPARATOR = "\u0001"

/**
 * The grouping key of an album for [track]: its album name ignoring case,
 * plus the main artist when [ArtistParsing.albumArtistGrouping] is on.
 */
fun albumGroupingKey(track: Track, parsing: ArtistParsing = DEFAULT_ARTIST_PARSING): String {
    val name = albumKey(track)
    if (!parsing.albumArtistGrouping) return name
    val primary = artistNamesFor(track, parsing).firstOrNull().orEmpty().lowercase(Locale.ROOT)
    return "$name$ALBUM_ARTIST_SEPARATOR$primary"
}
