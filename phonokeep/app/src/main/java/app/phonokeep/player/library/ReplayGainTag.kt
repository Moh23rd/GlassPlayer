package app.phonokeep.player.library

import app.phonokeep.player.playback.parseReplayGainDb
import app.phonokeep.player.playback.parseReplayGainPeak

/** ReplayGain values from a file's tags. A value that is missing is null. */
data class ReplayGainTags(
    val trackGainDb: Double? = null,
    val albumGainDb: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null,
) {
    /** True when the file carried no ReplayGain tag at all. */
    val isEmpty: Boolean
        get() = trackGainDb == null && albumGainDb == null && trackPeak == null && albumPeak == null
}

/**
 * Reads ReplayGain tags from raw audio file bytes, so it runs on the JVM and
 * can be unit tested. Supported:
 * - ID3v2.3 / v2.4 `TXXX` frames with the descriptions REPLAYGAIN_TRACK_GAIN,
 *   REPLAYGAIN_ALBUM_GAIN, REPLAYGAIN_TRACK_PEAK and REPLAYGAIN_ALBUM_PEAK (MP3);
 * - Vorbis comments REPLAYGAIN_* (FLAC);
 * - MP4 / M4A freeform `----` atoms named `replaygain_*` (iTunes style).
 *
 * Names are matched without regard to case. Bad values are skipped, so a
 * useless tag still leaves the song without loudness data.
 */
object ReplayGainTag {
    /** The four ReplayGain fields the player knows. */
    enum class Field { TRACK_GAIN, ALBUM_GAIN, TRACK_PEAK, ALBUM_PEAK }

    private val freeformMarker = "----".toByteArray(Charsets.ISO_8859_1)

    /** Maps a tag name such as "REPLAYGAIN_TRACK_GAIN" to its field, or null for other tags. */
    fun fieldOf(name: String): Field? = when (name.trim().uppercase()) {
        "REPLAYGAIN_TRACK_GAIN" -> Field.TRACK_GAIN
        "REPLAYGAIN_ALBUM_GAIN" -> Field.ALBUM_GAIN
        "REPLAYGAIN_TRACK_PEAK" -> Field.TRACK_PEAK
        "REPLAYGAIN_ALBUM_PEAK" -> Field.ALBUM_PEAK
        else -> null
    }

    /** Converts tag name -> text pairs into [ReplayGainTags]. The first good value of each field wins. */
    fun fromPairs(pairs: Map<String, String>): ReplayGainTags {
        var trackGain: Double? = null
        var albumGain: Double? = null
        var trackPeak: Double? = null
        var albumPeak: Double? = null
        for ((name, raw) in pairs) {
            when (fieldOf(name)) {
                Field.TRACK_GAIN -> if (trackGain == null) trackGain = parseReplayGainDb(raw)
                Field.ALBUM_GAIN -> if (albumGain == null) albumGain = parseReplayGainDb(raw)
                Field.TRACK_PEAK -> if (trackPeak == null) trackPeak = parseReplayGainPeak(raw)
                Field.ALBUM_PEAK -> if (albumPeak == null) albumPeak = parseReplayGainPeak(raw)
                null -> Unit
            }
        }
        return ReplayGainTags(trackGain, albumGain, trackPeak, albumPeak)
    }

    /** All ReplayGain tags found in [bytes]: the start of an ID3 file, a FLAC tag area or an MP4 moov atom. */
    fun extract(bytes: ByteArray): ReplayGainTags = merge(
        merge(extractId3(bytes), fromPairs(vorbisPairs(bytes, 0, bytes.size))),
        fromPairs(mp4Pairs(bytes)),
    )

    /** Only the ID3v2 `TXXX` tags, for checking a tag area or a built tag. */
    fun extractId3(bytes: ByteArray): ReplayGainTags = fromPairs(id3Pairs(bytes))

    /** Only the MP4 / M4A freeform tags, for checking a moov atom or the end of a file. */
    fun extractMp4(bytes: ByteArray): ReplayGainTags = fromPairs(mp4Pairs(bytes))

    /** Only a Vorbis comment block (FLAC metadata block type 4). */
    fun extractVorbisComment(bytes: ByteArray): ReplayGainTags = fromPairs(vorbisPairs(bytes, 0, bytes.size))

    private fun merge(a: ReplayGainTags, b: ReplayGainTags): ReplayGainTags = ReplayGainTags(
        trackGainDb = a.trackGainDb ?: b.trackGainDb,
        albumGainDb = a.albumGainDb ?: b.albumGainDb,
        trackPeak = a.trackPeak ?: b.trackPeak,
        albumPeak = a.albumPeak ?: b.albumPeak,
    )

    // --- ID3v2 ------------------------------------------------------------------

    private fun id3Pairs(b: ByteArray): Map<String, String> {
        val pairs = LinkedHashMap<String, String>()
        if (b.size < 10) return pairs
        if (b[0] != 'I'.code.toByte() || b[1] != 'D'.code.toByte() || b[2] != '3'.code.toByte()) return pairs
        val version = b[3].toInt() and 0xFF
        if (version != 3 && version != 4) return pairs
        val flags = b[5].toInt() and 0xFF
        val tagSize = syncSafe(b, 6)
        if (tagSize <= 0) return pairs
        val end = (10 + tagSize).coerceAtMost(b.size)
        var pos = 10
        if (flags and 0x40 != 0) {
            if (pos + 4 > end) return pairs
            pos += if (version == 4) syncSafe(b, pos) else 4 + be32(b, pos)
        }
        while (pos + 10 <= end) {
            val id = String(b, pos, 4, Charsets.ISO_8859_1)
            if (id[0] == '\u0000') break
            val size = if (version == 4) syncSafe(b, pos + 4) else be32(b, pos + 4)
            val dataStart = pos + 10
            val dataEnd = dataStart + size
            if (size <= 0 || dataEnd > end) break
            if (id == "TXXX") {
                val text = decodeId3Text(b, dataStart, dataEnd)
                val parts = text.split('\u0000').map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size >= 2) {
                    val name = parts[0].uppercase()
                    if (fieldOf(name) != null && name !in pairs) pairs[name] = parts[1]
                }
            }
            pos = dataEnd
        }
        return pairs
    }

    private fun decodeId3Text(b: ByteArray, start: Int, end: Int): String {
        if (end <= start) return ""
        val encoding = b[start].toInt() and 0xFF
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(b, start + 1, end - start - 1, charset).trim('\uFEFF')
    }

    // --- FLAC / Vorbis comments ---------------------------------------------------

    private fun flacVorbisRange(b: ByteArray): IntRange? {
        if (b.size < 8 || !matches(b, 0, "fLaC")) return null
        var pos = 4
        while (pos + 4 <= b.size) {
            val header = b[pos].toInt() and 0xFF
            val last = header and 0x80 != 0
            val type = header and 0x7F
            val length = ((b[pos + 1].toInt() and 0xFF) shl 16) or
                ((b[pos + 2].toInt() and 0xFF) shl 8) or
                (b[pos + 3].toInt() and 0xFF)
            val start = pos + 4
            val end = (start + length).coerceAtMost(b.size)
            if (type == 4) return start until end
            if (last) break
            pos = end
        }
        return null
    }

    private fun vorbisPairs(b: ByteArray, rangeStart: Int, rangeEnd: Int): Map<String, String> {
        val pairs = LinkedHashMap<String, String>()
        val range = if (rangeStart == 0 && rangeEnd == b.size) flacVorbisRange(b) else null
        val startLimit: Int
        val endLimit: Int
        if (range != null) {
            startLimit = range.first
            endLimit = range.last + 1
        } else if (b.size >= 8 && matches(b, 0, "fLaC") && rangeStart == 0 && rangeEnd == b.size) {
            return pairs
        } else {
            startLimit = rangeStart
            endLimit = rangeEnd
        }
        var pos = startLimit
        if (pos + 4 > endLimit) return pairs
        val vendorLength = le32(b, pos)
        if (vendorLength < 0 || pos + 4L + vendorLength > endLimit) return pairs
        pos += 4 + vendorLength
        if (pos + 4 > endLimit) return pairs
        val count = le32(b, pos)
        pos += 4
        repeat(count) {
            if (pos + 4 > endLimit) return pairs
            val length = le32(b, pos)
            pos += 4
            if (length < 0 || pos + length > endLimit) return pairs
            val comment = String(b, pos, length, Charsets.UTF_8)
            pos += length
            val eq = comment.indexOf('=')
            if (eq > 0) {
                val name = comment.substring(0, eq).trim().uppercase()
                if (fieldOf(name) != null && name !in pairs) pairs[name] = comment.substring(eq + 1).trim()
            }
        }
        return pairs
    }

    // --- MP4 / M4A freeform atoms ---------------------------------------------------

    private fun mp4Pairs(b: ByteArray): Map<String, String> {
        val pairs = LinkedHashMap<String, String>()
        var search = 4
        while (search < b.size) {
            val at = indexOf(b, freeformMarker, search, b.size)
            if (at < 0) break
            search = at + 4
            val atomStart = at - 4
            val atomSize = be32(b, atomStart)
            if (atomSize < 24) continue
            val atomEnd = atomStart + atomSize
            if (atomEnd > b.size) continue
            val name = readTextAtom(b, "name", at + 4, atomEnd, skipAfterType = 4) ?: continue
            val key = name.trim().uppercase()
            if (fieldOf(key) == null || key in pairs) continue
            val value = readTextAtom(b, "data", at + 4, atomEnd, skipAfterType = 8) ?: continue
            pairs[key] = value.trim()
        }
        return pairs
    }

    /**
     * Reads the text of a small atom whose type marker is at [typeAt].
     * [skipAfterType] is 4 for `mean` / `name` atoms (version and flags) and
     * 8 for `data` atoms (type indicator and locale).
     */
    private fun readTextAtom(b: ByteArray, type: String, from: Int, to: Int, skipAfterType: Int): String? {
        val marker = type.toByteArray(Charsets.ISO_8859_1)
        val at = indexOf(b, marker, from, to)
        if (at < 4) return null
        val atomStart = at - 4
        val size = be32(b, atomStart)
        val header = 8 + skipAfterType
        if (size < header) return null
        val contentStart = at + 4 + skipAfterType
        val contentEnd = atomStart + size
        if (contentEnd > b.size || contentEnd <= contentStart) return null
        return String(b, contentStart, contentEnd - contentStart, Charsets.UTF_8)
    }

    // --- Byte helpers ------------------------------------------------------------

    private fun syncSafe(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0x7F) shl 21) or
            ((b[at + 1].toInt() and 0x7F) shl 14) or
            ((b[at + 2].toInt() and 0x7F) shl 7) or
            (b[at + 3].toInt() and 0x7F)

    private fun be32(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or
            ((b[at + 1].toInt() and 0xFF) shl 16) or
            ((b[at + 2].toInt() and 0xFF) shl 8) or
            (b[at + 3].toInt() and 0xFF)

    private fun le32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or
            ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or
            ((b[at + 3].toInt() and 0xFF) shl 24)

    private fun matches(b: ByteArray, at: Int, text: String): Boolean {
        if (at + text.length > b.size) return false
        return text.indices.all { b[at + it] == text[it].code.toByte() }
    }

    private fun indexOf(b: ByteArray, needle: ByteArray, from: Int, to: Int): Int {
        if (needle.isEmpty()) return -1
        val last = to - needle.size
        var i = from.coerceAtLeast(0)
        while (i <= last) {
            var match = true
            for (k in needle.indices) {
                if (b[i + k] != needle[k]) {
                    match = false
                    break
                }
            }
            if (match) return i
            i++
        }
        return -1
    }
}
