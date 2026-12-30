package app.phonokeep.player.library

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.PushbackInputStream

/**
 * Reads the tempo tag from an audio file's content URI for [MediaStoreSource].
 *
 * The stream is walked tag by tag: ID3v2 frames are skipped one by one, FLAC
 * metadata blocks and Vorbis comments are read in order, and MP4 boxes are
 * walked down to the `ilst` item without loading the `moov` atom or the audio
 * data whole. Large frames such as cover pictures are skipped, so a TBPM /
 * BPM / tmpo tag after large artwork is still found with bounded memory.
 */
object TagBpmSource {
    private const val MAX_TEXT_FRAME_BYTES = 16_384
    private const val MAX_TMPO_ATOM_BYTES = 64 * 1024
    private const val SCAN_ABORT = -1.0

    /**
     * The tempo in BPM from the file's tags, or 0.0 when it has none. Returns
     * null when the file could not be opened, so a caller can tell a failed
     * read from a file without a tempo tag. Blocking; call off the main thread.
     */
    fun read(context: Context, uri: Uri): Double? {
        val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() ?: return null
        return runCatching { input.use { readFromStream(it) } }.getOrDefault(0.0)
    }

    /** The tempo from an open file stream, or 0.0 when it has no usable tag. */
    fun readFromStream(input: InputStream): Double {
        return try {
            val stream = PushbackInputStream(input, 32)
            val magic = readExactly(stream, 4)
            if (magic.size < 4) return 0.0
            val bpm = when {
                matches(magic, "ID3") -> readId3(stream, magic)
                matches(magic, "fLaC") -> readFlac(stream)
                else -> readMp4(stream, magic)
            }
            if (bpm > 0.0) bpm else 0.0
        } catch (_: Exception) {
            0.0
        }
    }

    // --- ID3v2 ------------------------------------------------------------------

    /** [magic] holds the first 4 header bytes: `ID3` and the version byte. */
    private fun readId3(input: InputStream, magic: ByteArray): Double {
        val rest = readExactly(input, 6)
        if (rest.size < 6) return 0.0
        val version = magic[3].toInt() and 0xFF
        if (version != 3 && version != 4) return 0.0
        val flags = rest[1].toInt() and 0xFF
        val tagSize = syncSafe(rest, 2).toLong() and 0xFFFFFFFFL
        if (tagSize <= 0L) return 0.0
        var remaining = tagSize
        if (flags and 0x40 != 0) {
            val ext = readExactly(input, 4)
            if (ext.size < 4) return 0.0
            val total = if (version == 4) {
                syncSafe(ext, 0).toLong() and 0xFFFFFFFFL
            } else {
                4L + (be32(ext, 0).toLong() and 0xFFFFFFFFL)
            }
            val extra = total - 4L
            if (extra < 0L || extra > remaining - 4L) return 0.0
            if (!skipFully(input, extra)) return 0.0
            remaining -= total
        }
        while (remaining >= 10L) {
            val header = readExactly(input, 10)
            if (header.size < 10) return 0.0
            if (header[0].toInt() == 0) return 0.0
            val id = String(header, 0, 4, Charsets.ISO_8859_1)
            if (!id.all { it.isUpperCase() || it.isDigit() }) return 0.0
            val size = (if (version == 4) syncSafe(header, 4) else be32(header, 4)).toLong() and 0xFFFFFFFFL
            remaining -= 10L
            if (size <= 0L || size > remaining) return 0.0
            if (id == "TBPM") {
                if (size > MAX_TEXT_FRAME_BYTES) return 0.0
                val data = readExactly(input, size)
                if (data.size.toLong() != size) return 0.0
                val bpm = TagBpm.parseId3TextFrame(data)
                return if (bpm > 0.0) bpm else 0.0
            }
            // Cover pictures and every other frame are skipped, not buffered.
            if (!skipFully(input, size)) return 0.0
            remaining -= size
        }
        return 0.0
    }

    // --- FLAC -------------------------------------------------------------------

    /** Reads FLAC metadata blocks and stops at the Vorbis comment block (type 4). */
    private fun readFlac(input: InputStream): Double {
        while (true) {
            val header = readExactly(input, 4)
            if (header.size < 4) return 0.0
            val last = header[0].toInt() and 0x80 != 0
            val type = header[0].toInt() and 0x7F
            val length = ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            if (type == 4) return readVorbisComments(input, length.toLong())
            if (!skipFully(input, length.toLong())) return 0.0
            if (last) return 0.0
        }
    }

    /** Walks a Vorbis comment block, reading only short comments that may hold BPM. */
    private fun readVorbisComments(input: InputStream, length: Long): Double {
        var left = length
        if (left < 4L) return 0.0
        val vendorLength = readLe32(input) ?: return 0.0
        left -= 4L
        if (vendorLength < 0 || vendorLength.toLong() > left) return 0.0
        if (!skipFully(input, vendorLength.toLong())) return 0.0
        left -= vendorLength.toLong()

        if (left < 4L) return 0.0
        val count = readLe32(input) ?: return 0.0
        left -= 4L
        if (count < 0) return 0.0
        repeat(count) {
            if (left < 4L) return 0.0
            val commentLength = readLe32(input) ?: return 0.0
            left -= 4L
            if (commentLength < 0 || commentLength.toLong() > left) return 0.0
            if (commentLength in 1..MAX_TEXT_FRAME_BYTES) {
                val data = readExactly(input, commentLength.toLong())
                if (data.size != commentLength) return 0.0
                val bpm = TagBpm.parseVorbisCommentText(String(data, Charsets.UTF_8))
                if (bpm > 0.0) return bpm
            } else if (!skipFully(input, commentLength.toLong())) {
                return 0.0
            }
            left -= commentLength.toLong()
        }
        return 0.0
    }

    // --- MP4 / M4A ----------------------------------------------------------------

    /** Walks top-level atoms until `moov`, then walks its boxes for the `tmpo` item. */
    private fun readMp4(input: InputStream, firstSizeBytes: ByteArray): Double {
        var sizeBytes = firstSizeBytes
        while (true) {
            val typeBytes = readExactly(input, 4)
            if (typeBytes.size < 4) return 0.0
            val type = String(typeBytes, Charsets.ISO_8859_1)
            var size = bigEndian32(sizeBytes)
            var headerSize = 8L
            if (size == 1L) {
                val extended = readExactly(input, 8)
                if (extended.size < 8) return 0.0
                size = ((bigEndian32(extended, 0) and 0xFFFFFFFFL) shl 32) or
                    (bigEndian32(extended, 4) and 0xFFFFFFFFL)
                headerSize = 16L
            } else if (size == 0L) {
                size = Long.MAX_VALUE
            }
            if (size != Long.MAX_VALUE && size < headerSize) return 0.0
            val bodySize = if (size == Long.MAX_VALUE) Long.MAX_VALUE else size - headerSize
            if (type == "moov") {
                val found = scanBoxes(input, bodySize, 0)
                return if (found > 0.0) found else 0.0
            }
            if (bodySize == Long.MAX_VALUE || !skipFully(input, bodySize)) return 0.0
            sizeBytes = readExactly(input, 4)
            if (sizeBytes.size < 4) return 0.0
        }
    }

    private class StreamBox(val type: String, val size: Long, val headerSize: Int)

    private fun readBoxHeader(input: InputStream): StreamBox? {
        val head = readExactly(input, 8)
        if (head.size < 8) return null
        val type = String(head, 4, 4, Charsets.ISO_8859_1)
        val size = bigEndian32(head)
        var headerSize = 8
        var boxSize = size
        if (size == 1L) {
            val extended = readExactly(input, 8)
            if (extended.size < 8) return null
            boxSize = ((bigEndian32(extended, 0) and 0xFFFFFFFFL) shl 32) or
                (bigEndian32(extended, 4) and 0xFFFFFFFFL)
            headerSize = 16
        } else if (size == 0L) {
            boxSize = Long.MAX_VALUE
        }
        if (boxSize != Long.MAX_VALUE && boxSize < headerSize) return null
        return StreamBox(type, boxSize, headerSize)
    }

    /**
     * Walks boxes inside `moov`. Returns the BPM when found, 0.0 when the walk
     * ended cleanly without one, and [SCAN_ABORT] when the stream is malformed.
     */
    private fun scanBoxes(input: InputStream, length: Long, depth: Int): Double {
        if (depth > 6) return SCAN_ABORT
        var left = length
        while (left == Long.MAX_VALUE || left >= 8L) {
            val header = readBoxHeader(input) ?: return if (left == Long.MAX_VALUE) 0.0 else SCAN_ABORT
            val headerSize = header.headerSize.toLong()
            if (left != Long.MAX_VALUE) {
                if (headerSize > left) return SCAN_ABORT
                left -= headerSize
            }
            val body = if (header.size == Long.MAX_VALUE) {
                if (left != Long.MAX_VALUE) left else Long.MAX_VALUE
            } else {
                val value = header.size - headerSize
                if (left != Long.MAX_VALUE && value > left) return SCAN_ABORT
                value
            }
            if (header.type == "tmpo") {
                if (body == Long.MAX_VALUE || body > MAX_TMPO_ATOM_BYTES) return SCAN_ABORT
                val content = readExactly(input, body)
                if (content.size.toLong() != body) return SCAN_ABORT
                if (left != Long.MAX_VALUE) left -= body
                val atom = be32Bytes(8 + content.size) + "tmpo".toByteArray(Charsets.ISO_8859_1) + content
                val bpm = TagBpm.extractMp4(atom)
                if (bpm > 0.0) return bpm
                continue
            }
            if (header.type in MP4_SCAN_CONTAINERS) {
                var childLength = if (body == Long.MAX_VALUE) {
                    if (left != Long.MAX_VALUE) left else Long.MAX_VALUE
                } else {
                    body
                }
                // A `meta` box starts with its 4 version and flag bytes.
                if (header.type == "meta") {
                    if (childLength != Long.MAX_VALUE && childLength < 4L) return SCAN_ABORT
                    val versionFlags = readExactly(input, 4)
                    if (versionFlags.size < 4) return SCAN_ABORT
                    if (childLength != Long.MAX_VALUE) childLength -= 4L
                    if (left != Long.MAX_VALUE) left -= 4L
                }
                val found = scanBoxes(input, childLength, depth + 1)
                if (found != 0.0) return found
                if (childLength != Long.MAX_VALUE && left != Long.MAX_VALUE) left -= childLength
                continue
            }
            if (body == Long.MAX_VALUE || !skipFully(input, body)) return SCAN_ABORT
            if (left != Long.MAX_VALUE) left -= body
        }
        return if (left == Long.MAX_VALUE || left == 0L) 0.0 else SCAN_ABORT
    }

    // --- Byte helpers -------------------------------------------------------------

    private val MP4_SCAN_CONTAINERS = setOf("udta", "meta", "ilst")

    private fun matches(bytes: ByteArray, text: String): Boolean =
        bytes.size >= text.length && text.indices.all { bytes[it] == text[it].code.toByte() }

    private fun bigEndian32(bytes: ByteArray, at: Int = 0): Long =
        ((bytes[at].toLong() and 0xFF) shl 24) or
            ((bytes[at + 1].toLong() and 0xFF) shl 16) or
            ((bytes[at + 2].toLong() and 0xFF) shl 8) or
            (bytes[at + 3].toLong() and 0xFF)

    private fun be32(bytes: ByteArray, at: Int = 0): Int =
        ((bytes[at].toInt() and 0xFF) shl 24) or
            ((bytes[at + 1].toInt() and 0xFF) shl 16) or
            ((bytes[at + 2].toInt() and 0xFF) shl 8) or
            (bytes[at + 3].toInt() and 0xFF)

    private fun be32Bytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte(),
    )

    private fun syncSafe(bytes: ByteArray, at: Int): Int =
        ((bytes[at].toInt() and 0x7F) shl 21) or
            ((bytes[at + 1].toInt() and 0x7F) shl 14) or
            ((bytes[at + 2].toInt() and 0x7F) shl 7) or
            (bytes[at + 3].toInt() and 0x7F)

    private fun readLe32(input: InputStream): Int? {
        val bytes = readExactly(input, 4)
        if (bytes.size < 4) return null
        return (bytes[0].toInt() and 0xFF) or
            ((bytes[1].toInt() and 0xFF) shl 8) or
            ((bytes[2].toInt() and 0xFF) shl 16) or
            ((bytes[3].toInt() and 0xFF) shl 24)
    }

    private fun readExactly(input: InputStream, count: Long): ByteArray {
        if (count <= 0L) return ByteArray(0)
        val out = ByteArrayOutputStream(minOf(count, 16_384L).toInt())
        val buffer = ByteArray(8_192)
        var left = count
        while (left > 0L) {
            val want = minOf(buffer.size.toLong(), left).toInt()
            val n = input.read(buffer, 0, want)
            if (n < 0) break
            out.write(buffer, 0, n)
            left -= n
        }
        return out.toByteArray()
    }

    private fun skipFully(input: InputStream, count: Long): Boolean {
        var left = count
        val buffer = ByteArray(8_192)
        while (left > 0L) {
            val skipped = input.skip(left)
            if (skipped > 0L) {
                left -= skipped
                continue
            }
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (n < 0) return false
            left -= n
        }
        return true
    }
}
