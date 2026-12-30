package app.phonokeep.player.library

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.Locale

/** The tempo and ReplayGain values read from one audio file's tags. */
data class FileTagValues(
    val bpm: Double = 0.0,
    val replayGain: ReplayGainTags = ReplayGainTags(),
)

/**
 * Reads the tempo and ReplayGain tags of an audio file in one pass, with one
 * open of the file, for [MediaStoreSource].
 *
 * Only the tag blocks are read: the ID3v2 frames of an MP3, the Vorbis
 * comment block of a FLAC file, and the `moov` boxes of an MP4 / M4A file.
 * Large frames such as cover pictures are skipped, not buffered, so a tag
 * after large artwork is still found with bounded memory. The parsing of tag
 * values lives in [TagBpm] and [ReplayGainTag] and is unit tested on the JVM.
 */
object TagFileSource {
    private const val MAX_TEXT_FRAME_BYTES = 16_384
    private const val MAX_TMPO_ATOM_BYTES = 64 * 1024
    private const val MAX_FREEFORM_ATOM_BYTES = 256 * 1024
    private const val MAX_TAG_BYTES = 2_000_000

    /**
     * The tempo and ReplayGain tags from [uri], or null when the file could
     * not be opened. The file is opened once. Blocking; call off the main thread.
     */
    fun read(context: Context, uri: Uri): FileTagValues? =
        readOnce { context.contentResolver.openInputStream(uri) }

    /**
     * Opens the file once with [open] and reads its tags. Returns null when
     * [open] gives null or throws, so a failed open is not mistaken for a file
     * without tags.
     */
    internal fun readOnce(open: () -> InputStream?): FileTagValues? {
        val input = runCatching { open() }.getOrNull() ?: return null
        return runCatching { input.use { readFromStream(it) } }.getOrDefault(FileTagValues())
    }

    /** Reads the tags from an open file stream. Parsing errors give empty values. */
    fun readFromStream(input: InputStream): FileTagValues = try {
        val stream = PushbackInputStream(input, 16)
        val magic = readExactly(stream, 4)
        if (magic.size < 4) {
            FileTagValues()
        } else {
            when {
                matches(magic, "ID3") -> readId3(stream, magic)
                matches(magic, "fLaC") -> readFlac(stream)
                else -> readMp4(stream, magic)
            }
        }
    } catch (_: Exception) {
        FileTagValues()
    }

    // --- ID3v2 ------------------------------------------------------------------

    /** [magic] holds the first 4 header bytes: `ID3` and the version byte. */
    private fun readId3(input: InputStream, magic: ByteArray): FileTagValues {
        val rest = readExactly(input, 6)
        if (rest.size < 6) return FileTagValues()
        val version = magic[3].toInt() and 0xFF
        if (version != 3 && version != 4) return FileTagValues()
        val flags = rest[1].toInt() and 0xFF
        val tagSize = syncSafe(rest, 2).toLong() and 0xFFFFFFFFL
        if (tagSize <= 0L) return FileTagValues()
        var remaining = tagSize
        if (flags and 0x40 != 0) {
            val ext = readExactly(input, 4)
            if (ext.size < 4) return FileTagValues()
            val total = if (version == 4) {
                syncSafe(ext, 0).toLong() and 0xFFFFFFFFL
            } else {
                4L + (be32(ext, 0).toLong() and 0xFFFFFFFFL)
            }
            val extra = total - 4L
            if (extra < 0L || extra > remaining - 4L) return FileTagValues()
            if (!skipFully(input, extra)) return FileTagValues()
            remaining -= total
        }
        val txxxFrames = ByteArrayOutputStream()
        var collectedBytes = 0L
        var bpm = 0.0
        var sawTbpm = false
        while (remaining >= 10L) {
            val header = readExactly(input, 10)
            if (header.size < 10) break
            if (header[0].toInt() == 0) break
            val id = String(header, 0, 4, Charsets.ISO_8859_1)
            val size = (if (version == 4) syncSafe(header, 4) else be32(header, 4)).toLong() and 0xFFFFFFFFL
            remaining -= 10L
            if (size <= 0L || size > remaining) break
            if (id == "TBPM" && !sawTbpm) {
                sawTbpm = true
                if (size <= MAX_TEXT_FRAME_BYTES) {
                    val data = readExactly(input, size)
                    if (data.size.toLong() != size) break
                    val parsed = TagBpm.parseId3TextFrame(data)
                    if (parsed > 0.0) bpm = parsed
                } else if (!skipFully(input, size)) {
                    break
                }
            } else if (id == "TXXX" && collectedBytes + 10L + size <= MAX_TAG_BYTES) {
                val data = readExactly(input, size)
                if (data.size.toLong() != size) break
                txxxFrames.write(header)
                txxxFrames.write(data)
                collectedBytes += 10L + size
            } else {
                // Cover pictures and every other frame are skipped, not buffered.
                if (!skipFully(input, size)) break
            }
            remaining -= size
        }
        val rg = if (collectedBytes > 0L) {
            val frames = txxxFrames.toByteArray()
            val tag = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), magic[3], 0, 0) +
                syncSafeBytes(frames.size) + frames
            ReplayGainTag.extractId3(tag)
        } else {
            ReplayGainTags()
        }
        return FileTagValues(bpm = bpm, replayGain = rg)
    }

    // --- FLAC -------------------------------------------------------------------

    /** Reads FLAC metadata blocks and stops at the Vorbis comment block (type 4). */
    private fun readFlac(input: InputStream): FileTagValues {
        while (true) {
            val header = readExactly(input, 4)
            if (header.size < 4) return FileTagValues()
            val last = header[0].toInt() and 0x80 != 0
            val type = header[0].toInt() and 0x7F
            val length = ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            if (type == 4) return readVorbisComments(input, length.toLong())
            if (!skipFully(input, length.toLong())) return FileTagValues()
            if (last) return FileTagValues()
        }
    }

    /** Walks a Vorbis comment block once for both the BPM and ReplayGain comments. */
    private fun readVorbisComments(input: InputStream, length: Long): FileTagValues {
        var left = length
        if (left < 4L) return FileTagValues()
        val vendorLength = readLe32(input) ?: return FileTagValues()
        left -= 4L
        if (vendorLength < 0 || vendorLength.toLong() > left) return FileTagValues()
        if (!skipFully(input, vendorLength.toLong())) return FileTagValues()
        left -= vendorLength.toLong()

        if (left < 4L) return FileTagValues()
        val count = readLe32(input) ?: return FileTagValues()
        left -= 4L
        if (count < 0) return FileTagValues()
        var bpm = 0.0
        val pairs = LinkedHashMap<String, String>()
        repeat(count) {
            if (left < 4L) return flacValues(bpm, pairs)
            val commentLength = readLe32(input) ?: return flacValues(bpm, pairs)
            left -= 4L
            if (commentLength < 0 || commentLength.toLong() > left) return flacValues(bpm, pairs)
            if (commentLength in 1..MAX_TEXT_FRAME_BYTES) {
                val data = readExactly(input, commentLength.toLong())
                if (data.size != commentLength) return flacValues(bpm, pairs)
                val comment = String(data, Charsets.UTF_8)
                if (bpm <= 0.0) {
                    val parsed = TagBpm.parseVorbisCommentText(comment)
                    if (parsed > 0.0) bpm = parsed
                }
                val eq = comment.indexOf('=')
                if (eq > 0) {
                    val name = comment.substring(0, eq).trim().uppercase(Locale.ROOT)
                    if (ReplayGainTag.fieldOf(name) != null && name !in pairs) {
                        pairs[name] = comment.substring(eq + 1).trim()
                    }
                }
            } else if (!skipFully(input, commentLength.toLong())) {
                return flacValues(bpm, pairs)
            }
            left -= commentLength.toLong()
        }
        return flacValues(bpm, pairs)
    }

    private fun flacValues(bpm: Double, pairs: Map<String, String>): FileTagValues =
        FileTagValues(bpm = bpm, replayGain = ReplayGainTag.fromPairs(pairs))

    // --- MP4 / M4A ----------------------------------------------------------------

    private class Mp4Scan {
        var bpm: Double = 0.0
        val freeformBoxes = ByteArrayOutputStream()
        var freeformBytes: Long = 0L
    }

    /** Walks top-level boxes until `moov`, then walks its boxes for `tmpo` and `----` items. */
    private fun readMp4(input: PushbackInputStream, firstSizeBytes: ByteArray): FileTagValues {
        var sizeBytes = firstSizeBytes
        while (true) {
            val typeBytes = readExactly(input, 4)
            if (typeBytes.size < 4) return FileTagValues()
            val type = String(typeBytes, Charsets.ISO_8859_1)
            var size = bigEndian32(sizeBytes)
            var headerSize = 8L
            if (size == 1L) {
                val extended = readExactly(input, 8)
                if (extended.size < 8) return FileTagValues()
                size = ((bigEndian32(extended, 0) and 0xFFFFFFFFL) shl 32) or
                    (bigEndian32(extended, 4) and 0xFFFFFFFFL)
                headerSize = 16L
            } else if (size == 0L) {
                size = Long.MAX_VALUE
            }
            if (size != Long.MAX_VALUE && size < headerSize) return FileTagValues()
            val bodySize = if (size == Long.MAX_VALUE) Long.MAX_VALUE else size - headerSize
            if (type == "moov") {
                val scan = Mp4Scan()
                scanMp4Boxes(input, bodySize, 0, scan)
                val rg = if (scan.freeformBytes > 0L) {
                    ReplayGainTag.extractMp4(scan.freeformBoxes.toByteArray())
                } else {
                    ReplayGainTags()
                }
                return FileTagValues(bpm = if (scan.bpm > 0.0) scan.bpm else 0.0, replayGain = rg)
            }
            if (bodySize == Long.MAX_VALUE || !skipFully(input, bodySize)) return FileTagValues()
            sizeBytes = readExactly(input, 4)
            if (sizeBytes.size < 4) return FileTagValues()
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
     * Walks boxes inside `moov`. Reads `tmpo` atoms for the tempo and keeps
     * whole `----` freeform atoms (bounded) for the ReplayGain tags. Returns
     * false when the stream is malformed.
     */
    private fun scanMp4Boxes(input: PushbackInputStream, length: Long, depth: Int, scan: Mp4Scan): Boolean {
        if (depth > 6) return false
        var left = length
        while (left == Long.MAX_VALUE || left >= 8L) {
            val header = readBoxHeader(input) ?: return left == Long.MAX_VALUE
            val headerSize = header.headerSize.toLong()
            if (left != Long.MAX_VALUE) {
                if (headerSize > left) return false
                left -= headerSize
            }
            val body = if (header.size == Long.MAX_VALUE) {
                if (left != Long.MAX_VALUE) left else Long.MAX_VALUE
            } else {
                val value = header.size - headerSize
                if (left != Long.MAX_VALUE && value > left) return false
                value
            }
            when {
                header.type == "tmpo" -> {
                    if (body != Long.MAX_VALUE && body <= MAX_TMPO_ATOM_BYTES) {
                        val content = readExactly(input, body)
                        if (content.size.toLong() != body) return false
                        if (scan.bpm <= 0.0) {
                            val atom = be32Bytes(8 + content.size) + "tmpo".toByteArray(Charsets.ISO_8859_1) + content
                            val bpm = TagBpm.extractMp4(atom)
                            if (bpm > 0.0) scan.bpm = bpm
                        }
                    } else if (body == Long.MAX_VALUE || !skipFully(input, body)) {
                        return false
                    }
                    if (left != Long.MAX_VALUE) left -= body
                }
                header.type == "----" -> {
                    if (body != Long.MAX_VALUE &&
                        body <= MAX_FREEFORM_ATOM_BYTES &&
                        scan.freeformBytes + 8L + body <= MAX_TAG_BYTES
                    ) {
                        val content = readExactly(input, body)
                        if (content.size.toLong() != body) return false
                        scan.freeformBoxes.write(be32Bytes(8 + content.size))
                        scan.freeformBoxes.write("----".toByteArray(Charsets.ISO_8859_1))
                        scan.freeformBoxes.write(content)
                        scan.freeformBytes += 8L + body
                    } else if (body == Long.MAX_VALUE || !skipFully(input, body)) {
                        return false
                    }
                    if (left != Long.MAX_VALUE) left -= body
                }
                header.type in MP4_SCAN_CONTAINERS -> {
                    var childLength = if (body == Long.MAX_VALUE) {
                        if (left != Long.MAX_VALUE) left else Long.MAX_VALUE
                    } else {
                        body
                    }
                    // A `meta` box usually starts with 4 version and flag bytes,
                    // but some QuickTime files start with a child box directly.
                    if (header.type == "meta") {
                        if (childLength != Long.MAX_VALUE && childLength < 4L) return false
                        val head = readExactly(input, 8)
                        if (head.size < 4) return false
                        if (isQuickTimeMeta(head)) {
                            input.unread(head)
                        } else {
                            if (head.size > 4) input.unread(head, 4, head.size - 4)
                            if (childLength != Long.MAX_VALUE) childLength -= 4L
                            if (left != Long.MAX_VALUE) left -= 4L
                        }
                    }
                    if (!scanMp4Boxes(input, childLength, depth + 1, scan)) return false
                    if (childLength != Long.MAX_VALUE && left != Long.MAX_VALUE) left -= childLength
                }
                else -> {
                    if (body == Long.MAX_VALUE || !skipFully(input, body)) return false
                    if (left != Long.MAX_VALUE) left -= body
                }
            }
        }
        return left == Long.MAX_VALUE || left == 0L
    }

    // --- Byte helpers -------------------------------------------------------------

    private val MP4_SCAN_CONTAINERS = setOf("udta", "meta", "ilst")

    /**
     * True when the bytes after a `meta` box header start a child box, as in
     * some QuickTime files, instead of the 4 version and flag bytes of an ISO
     * full box. A child box starts with a size and a printable type.
     */
    private fun isQuickTimeMeta(head: ByteArray): Boolean {
        if (head.size < 8) return false
        val size = bigEndian32(head)
        if (size != 0L && size != 1L && size < 8L) return false
        for (index in 4..7) {
            val c = head[index].toInt() and 0xFF
            if (c < 0x20 || c == 0x7F) return false
        }
        return true
    }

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

    private fun syncSafeBytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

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
