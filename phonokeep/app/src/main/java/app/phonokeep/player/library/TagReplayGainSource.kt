package app.phonokeep.player.library

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads the ReplayGain tags from an audio file's content URI for
 * [MediaStoreSource]. Only the tag blocks are read: the ID3v2 tag at the
 * start of an MP3, the Vorbis comment block of a FLAC file, or the `moov`
 * atom of an MP4 / M4A. The audio data itself is only skipped over.
 *
 * The parsing lives in [ReplayGainTag] and is unit tested on the JVM.
 */
object TagReplayGainSource {
    private const val MAX_TAG_BYTES = 2_000_000
    private const val MAX_MOOV_BYTES = 8_000_000L

    /**
     * The ReplayGain tags from the file, or empty tags when it has none.
     * Returns null when the file could not be opened, so a caller can tell a
     * failed read from a file without ReplayGain tags. Blocking; call off the
     * main thread.
     */
    fun read(context: Context, uri: Uri): ReplayGainTags? {
        val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() ?: return null
        return runCatching { input.use { readStream(it) } }.getOrDefault(ReplayGainTags())
    }

    private fun readStream(input: InputStream): ReplayGainTags {
        val magic = readExactly(input, 4)
        if (magic.size < 4) return ReplayGainTags()
        return when {
            matches(magic, "ID3") -> readId3(input, magic)
            matches(magic, "fLaC") -> readFlac(input)
            else -> readMp4(input, magic)
        }
    }

    /** [magic] holds the first 3 bytes of the 10-byte ID3v2 header. */
    private fun readId3(input: InputStream, magic: ByteArray): ReplayGainTags {
        val rest = readExactly(input, 7)
        if (rest.size < 7) return ReplayGainTags()
        val header = magic + rest
        val version = header[3].toInt() and 0xFF
        if (version != 3 && version != 4) return ReplayGainTags()
        val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
            ((header[7].toInt() and 0x7F) shl 14) or
            ((header[8].toInt() and 0x7F) shl 7) or
            (header[9].toInt() and 0x7F)
        if (tagSize <= 0) return ReplayGainTags()
        val body = readExactly(input, minOf(tagSize, MAX_TAG_BYTES).toLong())
        if (body.isEmpty()) return ReplayGainTags()
        return ReplayGainTag.extract(header + body)
    }

    /** Walks the FLAC metadata blocks and stops at the Vorbis comment block (type 4). */
    private fun readFlac(input: InputStream): ReplayGainTags {
        while (true) {
            val header = readExactly(input, 4)
            if (header.size < 4) return ReplayGainTags()
            val last = header[0].toInt() and 0x80 != 0
            val type = header[0].toInt() and 0x7F
            val length = ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            if (type == 4) {
                if (length > MAX_TAG_BYTES) return ReplayGainTags()
                val block = readExactly(input, length.toLong())
                return ReplayGainTag.extractVorbisComment(block)
            }
            if (last) return ReplayGainTags()
            if (!skipFully(input, length.toLong())) return ReplayGainTags()
        }
    }

    /** Walks the MP4 atoms until it finds `moov`, then looks for the freeform tags inside it. */
    private fun readMp4(input: InputStream, firstSizeBytes: ByteArray): ReplayGainTags {
        var sizeBytes = firstSizeBytes
        while (true) {
            val typeBytes = readExactly(input, 4)
            if (typeBytes.size < 4) return ReplayGainTags()
            val type = String(typeBytes, Charsets.ISO_8859_1)
            var size = bigEndian32(sizeBytes)
            var headerSize = 8L
            if (size == 1L) {
                val extended = readExactly(input, 8)
                if (extended.size < 8) return ReplayGainTags()
                size = (bigEndian32(extended, 0) shl 32) or bigEndian32(extended, 4)
                headerSize = 16L
            }
            val bodySize = if (size == 0L) Long.MAX_VALUE else size - headerSize
            if (bodySize < 0L) return ReplayGainTags()
            if (type == "moov") {
                if (bodySize > MAX_MOOV_BYTES) return ReplayGainTags()
                val body = readExactly(input, bodySize)
                return ReplayGainTag.extractMp4(typeBytes + body)
            }
            if (bodySize == Long.MAX_VALUE) return ReplayGainTags()
            if (!skipFully(input, bodySize)) return ReplayGainTags()
            sizeBytes = readExactly(input, 4)
            if (sizeBytes.size < 4) return ReplayGainTags()
        }
    }

    private fun matches(bytes: ByteArray, text: String): Boolean =
        bytes.size >= text.length && text.indices.all { bytes[it] == text[it].code.toByte() }

    private fun bigEndian32(bytes: ByteArray, at: Int = 0): Long =
        ((bytes[at].toLong() and 0xFF) shl 24) or
            ((bytes[at + 1].toLong() and 0xFF) shl 16) or
            ((bytes[at + 2].toLong() and 0xFF) shl 8) or
            (bytes[at + 3].toLong() and 0xFF)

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
