package app.phonokeep.player.lyrics

/**
 * Finds lyrics embedded in audio file tags by reading the raw bytes, so it
 * runs on the JVM and can be unit tested.
 *
 * Supported: ID3v2.3 / v2.4 USLT and TXXX:LYRICS frames (MP3), Vorbis comment
 * LYRICS / UNSYNCEDLYRICS in FLAC, and the `©lyr` atom in MP4 / M4A.
 */
object TagLyrics {
    private val lyricKeys = setOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS")
    private val mp4Marker = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
    private val dataMarker = "data".toByteArray(Charsets.ISO_8859_1)

    /** Lyrics from [bytes], or null when there are none. Pass the start of the file. */
    fun extract(bytes: ByteArray): String? = id3(bytes) ?: flac(bytes) ?: mp4(bytes)

    /** Only the MP4 / M4A `©lyr` atom, for checking the end of a file whose metadata sits there. */
    fun extractMp4(bytes: ByteArray): String? = mp4(bytes)

    // --- ID3v2 -----------------------------------------------------------------

    private fun id3(b: ByteArray): String? {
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
            val text = when (id) {
                "USLT" -> {
                    val encoding = b[dataStart].toInt() and 0xFF
                    val wide = encoding == 1 || encoding == 2
                    val textStart = skipTerminated(b, dataStart + 4, dataEnd, wide)
                    decode(b, textStart, dataEnd, encoding)
                }
                "TXXX" -> {
                    val encoding = b[dataStart].toInt() and 0xFF
                    val wide = encoding == 1 || encoding == 2
                    val descEnd = skipTerminated(b, dataStart + 1, dataEnd, wide)
                    val key = decode(b, dataStart + 1, descEnd - if (wide) 2 else 1, encoding).trim().uppercase()
                    if (key in lyricKeys) decode(b, descEnd, dataEnd, encoding) else null
                }
                else -> null
            }
            if (!text.isNullOrBlank()) return text.trim()
            pos = dataEnd
        }
        return null
    }

    /** Moves past a zero-terminated string. [wide] is true for UTF-16, where the terminator is two bytes. */
    private fun skipTerminated(b: ByteArray, start: Int, end: Int, wide: Boolean): Int {
        var i = start
        while (i < end) {
            if (wide) {
                if (i + 1 < end && b[i].toInt() == 0 && b[i + 1].toInt() == 0) return i + 2
                i += 2
            } else {
                if (b[i].toInt() == 0) return i + 1
                i++
            }
        }
        return end
    }

    private fun decode(b: ByteArray, start: Int, end: Int, encoding: Int): String {
        if (start >= end) return ""
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(b, start, end - start, charset).trim('\uFEFF', '\u0000')
    }

    // --- FLAC / Vorbis comments -------------------------------------------------

    private fun flac(b: ByteArray): String? {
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

    private fun vorbisComment(b: ByteArray, start: Int, end: Int): String? {
        var pos = start
        if (pos + 4 > end) return null
        val vendorLength = le32(b, pos)
        // Checked as Long so a corrupt value cannot overflow past the bounds check.
        if (vendorLength < 0 || 4L + vendorLength > (end - pos).toLong()) return null
        pos += 4 + vendorLength
        if (pos + 4 > end) return null
        val count = le32(b, pos)
        if (count < 0) return null
        pos += 4
        repeat(count) {
            if (pos + 4 > end) return null
            val length = le32(b, pos)
            pos += 4
            if (length < 0 || length > end - pos) return null
            val comment = String(b, pos, length, Charsets.UTF_8)
            pos += length
            val eq = comment.indexOf('=')
            if (eq > 0 && comment.substring(0, eq).uppercase() in lyricKeys) {
                val value = comment.substring(eq + 1)
                if (value.isNotBlank()) return value
            }
        }
        return null
    }

    // --- MP4 / M4A ----------------------------------------------------------------

    private fun mp4(b: ByteArray): String? {
        val at = indexOf(b, mp4Marker, 0, b.size)
        if (at < 4) return null
        val atomStart = at - 4
        val atomSize = be32(b, atomStart)
        val atomEnd = if (atomSize > 8) (atomStart + atomSize).coerceAtMost(b.size) else b.size
        val dataAt = indexOf(b, dataMarker, at + 4, atomEnd)
        if (dataAt < 0) return null
        // "data" is followed by a 4-byte type and a 4-byte locale, then the text.
        val textStart = dataAt + 12
        if (textStart >= atomEnd) return null
        val text = String(b, textStart, atomEnd - textStart, Charsets.UTF_8).trim('\u0000')
        return text.takeIf { it.isNotBlank() }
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
