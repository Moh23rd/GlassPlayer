package app.phonokeep.player.library

import app.phonokeep.player.playback.parseBpmTag
import java.util.Locale

/**
 * Reads the tempo (beats per minute) from audio file tags by reading the raw
 * bytes, so it runs on the JVM and can be unit tested.
 *
 * Supported: the ID3v2.3 / v2.4 `TBPM` frame (MP3), the Vorbis comment `BPM`
 * field (FLAC) and the `tmpo` atom in MP4 / M4A. A file with no tempo tag, or
 * with a value outside the accepted BPM range, gives 0.0 (unknown tempo).
 */
object TagBpm {
    private val mp4Marker = "tmpo".toByteArray(Charsets.ISO_8859_1)
    private val dataMarker = "data".toByteArray(Charsets.ISO_8859_1)

    /** The tempo from [bytes], or 0.0 when there is none. Pass the start (or the moov atom) of the file. */
    fun extract(bytes: ByteArray): Double = id3(bytes) ?: flac(bytes) ?: mp4(bytes) ?: 0.0

    /** Only the MP4 / M4A `tmpo` atom, for checking a moov atom or the end of a file. */
    fun extractMp4(bytes: ByteArray): Double = mp4(bytes) ?: 0.0

    /** The tempo from a Vorbis comment block (FLAC metadata block type 4), or 0.0. */
    fun extractVorbisComment(bytes: ByteArray): Double = vorbisComment(bytes, 0, bytes.size) ?: 0.0

    /** The tempo from one ID3 text frame's data (starts with the encoding byte), or 0.0. */
    fun parseId3TextFrame(data: ByteArray): Double {
        if (data.isEmpty()) return 0.0
        val encoding = data[0].toInt() and 0xFF
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val text = String(data, 1, data.size - 1, charset).trim('\uFEFF', '\u0000')
        return parseBpmTag(text)
    }

    /** The tempo from one Vorbis comment such as `BPM=120`, or 0.0 for other comments. */
    fun parseVorbisCommentText(comment: String): Double {
        val eq = comment.indexOf('=')
        if (eq <= 0) return 0.0
        if (comment.substring(0, eq).trim().uppercase(Locale.ROOT) != "BPM") return 0.0
        return parseBpmTag(comment.substring(eq + 1))
    }

    // --- ID3v2 -----------------------------------------------------------------

    private fun id3(b: ByteArray): Double? {
        if (b.size < 10) return null
        if (b[0] != 'I'.code.toByte() || b[1] != 'D'.code.toByte() || b[2] != '3'.code.toByte()) return null
        val version = b[3].toInt() and 0xFF
        if (version != 3 && version != 4) return null
        val flags = b[5].toInt() and 0xFF
        val tagSize = syncSafe(b, 6)
        if (tagSize <= 0) return null
        val end = (10 + tagSize).coerceAtMost(b.size)
        var pos = 10
        if (flags and 0x40 != 0) {
            if (pos + 4 > end) return null
            pos += if (version == 4) syncSafe(b, pos) else 4 + be32(b, pos)
        }
        while (pos + 10 <= end) {
            val id = String(b, pos, 4, Charsets.ISO_8859_1)
            if (id[0] == '\u0000') break
            val size = if (version == 4) syncSafe(b, pos + 4) else be32(b, pos + 4)
            val dataStart = pos + 10
            val dataEnd = dataStart + size
            if (size <= 0 || dataEnd > end) break
            if (id == "TBPM") {
                val bpm = parseId3TextFrame(b.copyOfRange(dataStart, dataEnd))
                return if (bpm > 0.0) bpm else null
            }
            pos = dataEnd
        }
        return null
    }

    // --- FLAC / Vorbis comments -------------------------------------------------

    private fun flac(b: ByteArray): Double? {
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
            if (type == 4) return vorbisComment(b, start, end)
            if (last) break
            pos = end
        }
        return null
    }

    private fun vorbisComment(b: ByteArray, start: Int, end: Int): Double? {
        var pos = start
        if (pos + 4 > end) return null
        val vendorLength = le32(b, pos)
        if (vendorLength < 0 || pos + 4L + vendorLength > end) return null
        pos += 4 + vendorLength
        if (pos + 4 > end) return null
        val count = le32(b, pos)
        pos += 4
        repeat(count) {
            if (pos + 4 > end) return null
            val length = le32(b, pos)
            pos += 4
            if (length < 0 || pos + length > end) return null
            val comment = String(b, pos, length, Charsets.UTF_8)
            pos += length
            val bpm = parseVorbisCommentText(comment)
            if (bpm > 0.0) return bpm
        }
        return null
    }

    // --- MP4 / M4A ----------------------------------------------------------------

    private fun mp4(b: ByteArray): Double? {
        val at = indexOf(b, mp4Marker, 4, b.size)
        if (at < 4) return null
        val atomStart = at - 4
        val atomSize = be32(b, atomStart)
        // A real tmpo atom holds at least its header and a data atom.
        if (atomSize < 24) return null
        val atomEnd = atomStart + atomSize
        if (atomEnd > b.size) return null
        val dataAt = indexOf(b, dataMarker, at + 4, atomEnd)
        if (dataAt < 0) return null
        // "data" is followed by a 4-byte type and a 4-byte locale, then a 16-bit tempo.
        val valueStart = dataAt + 12
        if (valueStart + 2 > atomEnd) return null
        val value = ((b[valueStart].toInt() and 0xFF) shl 8) or (b[valueStart + 1].toInt() and 0xFF)
        if (value <= 0) return null
        val bpm = parseBpmTag(value.toString())
        return if (bpm > 0.0) bpm else null
    }

    // --- Byte helpers -----------------------------------------------------------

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
