package dev.moh23rd.glassplayer.library

import java.util.Locale

/** The text fields of a song that the metadata editor can clean up. */
enum class MetadataField(val label: String) {
    Title("Title"),
    Artist("Artist"),
    Album("Album"),
}

/** One cleanup the metadata editor offers for a tag: [suggested] is the cleaned value. */
data class MetadataSuggestion(
    val field: MetadataField,
    val label: String,
    val suggested: String,
    val reason: String,
)

/** The largest cover image the metadata editor accepts, in bytes (10 MB). */
const val MAX_COVER_BYTES: Int = 10 * 1024 * 1024

/** Trims [text] and replaces every run of spaces, tabs or newlines with one space. */
fun collapseSpaces(text: String): String = text.trim().replace(Regex("\\s+"), " ")

/** True when [text] has letters and none of them is a lowercase letter. */
fun isAllCaps(text: String): Boolean {
    val letters = text.filter { it.isLetter() }
    return letters.isNotEmpty() && letters.none { it.isLowerCase() } && letters.any { it.isUpperCase() }
}

/** Title case for an all-capitals value: "HELLO WORLD" becomes "Hello World". */
fun titleCase(text: String): String = collapseSpaces(text).split(' ').joinToString(" ") { word ->
    if (word.isEmpty()) {
        word
    } else {
        word.substring(0, 1).uppercase(Locale.ROOT) + word.substring(1).lowercase(Locale.ROOT)
    }
}

/**
 * The cleanup suggestions for the title, artist and album values: extra
 * spaces (leading, trailing, doubled) and all-capitals text turned into
 * title case. A value that is already clean gives no suggestion.
 */
fun metadataSuggestions(title: String, artist: String, album: String): List<MetadataSuggestion> {
    val result = mutableListOf<MetadataSuggestion>()
    fun check(field: MetadataField, value: String) {
        if (value.isEmpty()) return
        val spaced = collapseSpaces(value)
        val caps = isAllCaps(spaced)
        val suggested = if (caps) titleCase(spaced) else spaced
        if (suggested == value) return
        val reasons = buildList {
            if (spaced != value) add("extra spaces")
            if (caps) add("all capitals")
        }
        val reason = reasons.joinToString(" and ").replaceFirstChar { it.uppercase(Locale.ROOT) }
        result += MetadataSuggestion(field = field, label = field.label, suggested = suggested, reason = reason)
    }
    check(MetadataField.Title, title)
    check(MetadataField.Artist, artist)
    check(MetadataField.Album, album)
    return result
}

/** The image type of [bytes] from its first bytes, or null when it is not a supported image. */
fun sniffImageMime(bytes: ByteArray): String? {
    if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
    ) {
        return "image/jpeg"
    }
    if (bytes.size >= 4 &&
        bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
        bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
    ) {
        return "image/png"
    }
    if (bytes.size >= 12 && asciiAt(bytes, 0, 4) == "RIFF" && asciiAt(bytes, 8, 4) == "WEBP") {
        return "image/webp"
    }
    if (bytes.size >= 4 && asciiAt(bytes, 0, 4) == "GIF8") {
        return "image/gif"
    }
    if (bytes.size >= 2 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) {
        return "image/bmp"
    }
    return null
}

private fun asciiAt(bytes: ByteArray, at: Int, length: Int): String {
    if (at < 0 || at + length > bytes.size) return ""
    return String(bytes, at, length, Charsets.ISO_8859_1)
}

/** The file extension for a cover image of [mime] type. */
fun coverExtensionFor(mime: String): String = when (mime.lowercase(Locale.ROOT)) {
    "image/png" -> "png"
    "image/webp" -> "webp"
    "image/gif" -> "gif"
    "image/bmp" -> "bmp"
    else -> "jpg"
}

/** A safe file name for an exported cover: "Artist - Title.jpg" (unknown values left out). */
fun coverFileName(title: String, artist: String, mime: String): String {
    fun clean(value: String): String = value.trim()
        .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .trim('.', ' ')
        .take(60)

    val artistPart = clean(artist).takeUnless { it.isEmpty() || it.equals("Unknown artist", ignoreCase = true) }
    val titlePart = clean(title).takeUnless { it.isEmpty() || it.equals("Unknown title", ignoreCase = true) }
    val base = listOfNotNull(artistPart, titlePart).joinToString(" - ").ifEmpty { "Cover" }
    return "$base.${coverExtensionFor(mime)}"
}
