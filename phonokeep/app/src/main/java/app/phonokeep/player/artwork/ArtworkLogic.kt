package app.phonokeep.player.artwork

import app.phonokeep.player.data.Track
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale

/** Where a song's cover can come from. Only local files: nothing is downloaded. */
enum class ArtworkSource { Embedded, FolderCover, ArtistImage }

/** One candidate cover: its source and where it lives (a content URI or a SAF document URI). */
data class ArtworkRef(val source: ArtworkSource, val location: String)

/**
 * The artwork choices saved in Settings → Library → Artwork. [artworkFolderUri]
 * is the SAF folder the listener chose for folder cover files and local artist
 * images.
 */
data class ArtworkSettings(
    val embedded: Boolean = true,
    val folderCovers: Boolean = true,
    val artistImages: Boolean = true,
    val lowRamDecoding: Boolean = false,
    val artworkFolderUri: String = "",
)

/** The order folder cover files are preferred in: cover, folder, front, album, artwork. */
val COVER_FILE_NAMES: List<String> = listOf("cover", "folder", "front", "album", "artwork", "albumart", "album_art")

/** The image file types artwork files may have. */
val ARTWORK_EXTENSIONS: List<String> = listOf("jpg", "jpeg", "png", "webp")

/** Encodes [ArtworkSettings] as one saved string. */
fun encodeArtworkSettings(settings: ArtworkSettings): String = listOf(
    if (settings.embedded) "1" else "0",
    if (settings.folderCovers) "1" else "0",
    if (settings.artistImages) "1" else "0",
    if (settings.lowRamDecoding) "1" else "0",
).joinToString("|")

/** Reads [ArtworkSettings] written by [encodeArtworkSettings]. Bad or missing values keep the defaults. */
fun decodeArtworkSettings(text: String?): ArtworkSettings {
    val defaults = ArtworkSettings()
    if (text.isNullOrBlank()) return defaults
    val parts = text.split('|')
    fun flag(index: Int, fallback: Boolean): Boolean = when (parts.getOrNull(index)) {
        "1" -> true
        "0" -> false
        else -> fallback
    }
    return ArtworkSettings(
        embedded = flag(0, defaults.embedded),
        folderCovers = flag(1, defaults.folderCovers),
        artistImages = flag(2, defaults.artistImages),
        lowRamDecoding = flag(3, defaults.lowRamDecoding),
    )
}

/** The file name without its folder and without its last extension. */
fun artworkFileStem(fileName: String): String {
    val name = fileName.substringAfterLast('/').substringAfterLast('\\')
    val dot = name.lastIndexOf('.')
    return if (dot > 0) name.substring(0, dot) else name
}

/** The lowercase extension of [fileName], or "" when it has none. */
fun artworkExtension(fileName: String): String =
    fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)

/** True for .jpg, .jpeg, .png and .webp files. */
fun isImageFileName(fileName: String): Boolean = artworkExtension(fileName) in ARTWORK_EXTENSIONS

/** True when [fileName] is a folder cover name (cover, folder, front, album, artwork...) with an image extension. */
fun isCoverFileName(fileName: String): Boolean =
    isImageFileName(fileName) && coverPriority(fileName) != Int.MAX_VALUE

/** Lower number means a better cover file: cover.jpg beats folder.jpg beats artwork.jpg. */
fun coverPriority(fileName: String): Int {
    val key = normaliseArtworkKey(artworkFileStem(fileName))
    return COVER_FILE_NAMES.indexOfFirst { normaliseArtworkKey(it) == key }
}

/** Picks the best folder cover from [names], or null when none is a cover image. */
fun pickBestCoverFile(names: List<String>): String? =
    names.filter(::isCoverFileName)
        .minWithOrNull(compareBy<String>({ coverPriority(it) }, { it.lowercase(Locale.ROOT) }))

/**
 * The comparison key of an album folder, artist or file name: lowercase
 * letters and digits separated by single spaces, so "Don't Stop!" and
 * "dont stop" match.
 */
// Compiled once: these run for every song when cover art is resolved.
private val APOSTROPHE = Regex("['\u2019]")
private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

fun normaliseArtworkKey(text: String): String =
    text.lowercase(Locale.ROOT)
        .replace(APOSTROPHE, "")
        .replace(NON_WORD, " ")
        .trim()

/** The last folder of a relative path ("Music/Album" gives "album"). */
fun albumFolderKey(folder: String): String {
    val cleaned = folder.replace('\\', '/').trimEnd('/')
    return normaliseArtworkKey(cleaned.substringAfterLast('/'))
}

/** The keys a song's folder cover may use: its folder name, then its album title. */
fun folderCoverKeysFor(track: Track): List<String> {
    val keys = mutableListOf<String>()
    val folder = albumFolderKey(track.folder)
    if (folder.isNotEmpty()) keys += folder
    val album = normaliseArtworkKey(track.album)
    if (album.isNotEmpty()) keys += album
    return keys.distinct()
}

/** The keys a song's local artist image may use. Unknown artists have none. */
fun artistImageKeysFor(track: Track): List<String> {
    val artist = track.artist.trim()
    if (artist.isEmpty() || artist.equals("Unknown artist", ignoreCase = true)) return emptyList()
    val key = normaliseArtworkKey(artist)
    return if (key.isEmpty()) emptyList() else listOf(key)
}

/** The key of an image file that can be a local artist image: its stem, normalised. */
fun artistFileKey(fileName: String): String = normaliseArtworkKey(artworkFileStem(fileName))

/**
 * The folder of local artwork: a map from normalised folder names to folder
 * cover document URIs and from normalised artist names to artist image
 * document URIs. Built by scanning the chosen artwork folder.
 */
data class ArtworkFolderIndex(
    val folderCovers: Map<String, String> = emptyMap(),
    val artistImages: Map<String, String> = emptyMap(),
)

/**
 * The cover candidates for [track], in the order they are tried: embedded
 * cover, then a folder cover file, then a local artist image. Sources that are
 * switched off or not available are left out.
 */
fun artworkCandidates(
    track: Track,
    settings: ArtworkSettings,
    index: ArtworkFolderIndex = ArtworkFolderIndex(),
): List<ArtworkRef> {
    val refs = mutableListOf<ArtworkRef>()
    if (settings.embedded && track.uri.isNotEmpty()) {
        refs += ArtworkRef(ArtworkSource.Embedded, track.uri)
    }
    if (settings.folderCovers) {
        val hit = folderCoverKeysFor(track).firstNotNullOfOrNull { key -> index.folderCovers[key]?.let { key to it } }
        if (hit != null) refs += ArtworkRef(ArtworkSource.FolderCover, hit.second)
    }
    if (settings.artistImages) {
        val hit = artistImageKeysFor(track).firstNotNullOfOrNull { key -> index.artistImages[key]?.let { key to it } }
        if (hit != null) refs += ArtworkRef(ArtworkSource.ArtistImage, hit.second)
    }
    return refs
}

/**
 * The disk-cache key of a song's resolved artwork. It changes when the song
 * file changes, when a source switch changes, or when another artwork folder
 * is chosen.
 */
fun artworkCacheKey(track: Track, settings: ArtworkSettings): String {
    val raw = "${track.uri}|${track.fileModifiedSec}|${settings.embedded}|${settings.folderCovers}|" +
        "${settings.artistImages}|${settings.artworkFolderUri}"
    val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/** A readable name for a chosen artwork folder URI (the part after the volume, for example "Music/Artwork"). */
fun artworkFolderLabel(uriText: String): String {
    if (uriText.isBlank()) return ""
    val decoded = runCatching { URLDecoder.decode(uriText, "UTF-8") }.getOrDefault(uriText)
    val tail = if ("/document/" in decoded) {
        decoded.substringAfterLast("/document/")
    } else {
        decoded.substringAfterLast("tree/")
    }
    return if (tail.contains(':')) tail.substringAfter(':').ifBlank { tail } else tail
}
