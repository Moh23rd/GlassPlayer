package app.phonokeep.player.library

import app.phonokeep.player.Brand
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.util.Locale

/** How the cover picture of a song should change when its tags are edited. */
sealed interface CoverChange {
    /** Leave the cover picture as it is. */
    data object Keep : CoverChange

    /** Remove the cover picture. */
    data object Remove : CoverChange

    /** Replace the cover picture with [bytes] (JPEG, PNG or another image type). */
    data class Replace(
        val bytes: ByteArray,
        val mime: String,
        val width: Int,
        val height: Int,
        val depthBits: Int = 24,
    ) : CoverChange
}

/** The tag values read from an audio file. Text values are trimmed; missing values are empty. */
data class TagFields(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val lyrics: String = "",
    val hasCover: Boolean = false,
)

/** The audio file formats whose tags the metadata editor can read and write. */
enum class AudioTagFormat { Mp3, Flac, Mp4 }

/**
 * Reads and edits the tags of an audio file. The byte-array API lets the tag
 * logic run on the JVM and be unit tested. [readStream] and [editStream] use
 * the same tag logic on streams: only the tag or metadata container is held
 * in memory, and the audio payload is skipped or copied in chunks.
 *
 * Supported: MP3 with an ID3v2.3 or v2.4 tag (a bare MP3 without a tag gets a
 * new ID3v2.3 tag), FLAC with Vorbis comments and PICTURE blocks, and MP4 /
 * M4A with `moov/udta/meta/ilst` items. Editing replaces only the title,
 * artist, album, lyrics and (when changed) the cover; every other tag is
 * kept. [edit] returns null for a format it cannot write.
 */
object TagEditor {
    private val LYRIC_KEYS = setOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS")
    private val VORBIS_REPLACED = setOf("TITLE", "ARTIST", "ALBUM", "LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS")
    private const val ID3_PADDING = 256
    private const val MAX_TEXT_FRAME_BYTES = 1_048_576L

    private const val ATOM_NAM = "\u00A9nam"
    private const val ATOM_ART = "\u00A9ART"
    private const val ATOM_ALB = "\u00A9alb"
    private const val ATOM_LYR = "\u00A9lyr"
    private const val ATOM_COVR = "covr"
    private const val ATTR_DATA = "data"
    private const val ATTR_META = "meta"
    private const val ATTR_ILST = "ilst"
    private val MP4_CONTAINERS = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "udta")

    /** The tag format of [bytes], or null when the file is not an MP3, FLAC or MP4 / M4A file. */
    fun formatOf(bytes: ByteArray): AudioTagFormat? {
        if (bytes.size >= 10 && ascii(bytes, 0, 3) == "ID3") {
            val version = bytes[3].toInt() and 0xFF
            if (version in 2..4) return AudioTagFormat.Mp3
        }
        if (bytes.size >= 4 && ascii(bytes, 0, 4) == "fLaC") return AudioTagFormat.Flac
        if (isMp4(bytes)) return AudioTagFormat.Mp4
        if (bytes.size >= 2 && isMpegAudioHeader(bytes[0], bytes[1])) {
            return AudioTagFormat.Mp3
        }
        return null
    }

    /** True for an MPEG audio sync header; layer bits 00 are reserved (ADTS AAC uses FF F1/F9). */
    private fun isMpegAudioHeader(first: Byte, second: Byte): Boolean {
        val b0 = first.toInt() and 0xFF
        val b1 = second.toInt() and 0xFF
        val layer = (b1 shr 1) and 0x03
        val version = (b1 shr 3) and 0x03
        return b0 == 0xFF && (b1 and 0xE0) == 0xE0 && layer != 0 && version != 1
    }

    /** The tags of [bytes], or null when the format is not supported. A bare MP3 gives empty fields. */
    fun read(bytes: ByteArray): TagFields? = readStream(ByteArrayInputStream(bytes))

    /**
     * Returns a copy of [bytes] with the title, artist, album, lyrics and
     * cover changed as asked. Empty text values remove that tag; [cover]
     * decides what happens to the picture. Every other tag and the audio data
     * are kept. Returns null when the format is not supported.
     */
    fun edit(
        bytes: ByteArray,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange = CoverChange.Keep,
    ): ByteArray? {
        val out = ByteArrayOutputStream()
        return if (editStream(ByteArrayInputStream(bytes), out, title, artist, album, lyrics, cover)) {
            out.toByteArray()
        } else {
            null
        }
    }

    /** Reads [bytes] back and checks that the four text tags and the cover match what was asked. */
    fun verify(
        bytes: ByteArray,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        expectCover: Boolean,
    ): Boolean = verifyFields(read(bytes), title, artist, album, lyrics, expectCover)

    /** Checks fields that were already read, for example with [readStream]. */
    fun verifyFields(
        fields: TagFields?,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        expectCover: Boolean,
    ): Boolean {
        if (fields == null) return false
        return fields.title == title.trim() &&
            fields.artist == artist.trim() &&
            fields.album == album.trim() &&
            fields.lyrics == lyrics.trim() &&
            fields.hasCover == expectCover
    }

    /**
     * The tags from an open file [input], or null when the format is not
     * supported. Only the tag, comment blocks or `moov` atom is read; the
     * audio payload is skipped. Does not close [input].
     */
    fun readStream(input: InputStream): TagFields? {
        return try {
            val stream = PushbackInputStream(input, 64)
            val head = readExactly(stream, 12)
            if (head.isEmpty()) return null
            stream.unread(head)
            when (formatOf(head)) {
                AudioTagFormat.Mp3 -> readMp3Stream(stream)
                AudioTagFormat.Flac -> readFlacStream(stream)
                AudioTagFormat.Mp4 -> readMp4Stream(stream)
                null -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Writes a copy of the file in [input] to [output] with the tags changed
     * as asked, like [edit] but without loading the audio payload into memory.
     * Returns false when the format is not supported or the stream is bad.
     * Does not close either stream.
     */
    fun editStream(
        input: InputStream,
        output: OutputStream,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange = CoverChange.Keep,
    ): Boolean {
        val t = title.trim()
        val ar = artist.trim()
        val al = album.trim()
        val ly = lyrics.trim()
        return try {
            val stream = PushbackInputStream(input, 64)
            val head = readExactly(stream, 12)
            if (head.isEmpty()) return false
            stream.unread(head)
            when (formatOf(head)) {
                AudioTagFormat.Mp3 -> editMp3Stream(stream, output, t, ar, al, ly, cover)
                AudioTagFormat.Flac -> editFlacStream(stream, output, t, ar, al, ly, cover)
                AudioTagFormat.Mp4 -> editMp4Stream(stream, output, t, ar, al, ly, cover)
                null -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    // --- MP3 / ID3v2 ------------------------------------------------------------

    private class Id3Frame(val id: String, val flags: Int, val data: ByteArray)

    private class Id3Tag(val version: Int, val frames: List<Id3Frame>, val audioOffset: Int)

    private fun parseId3(b: ByteArray): Id3Tag? {
        if (b.size < 10 || ascii(b, 0, 3) != "ID3") return null
        val version = b[3].toInt() and 0xFF
        if (version !in 2..4) return null
        val tagSize = syncSafe(b, 6)
        if (tagSize <= 0 || 10 + tagSize > b.size) return null
        val end = 10 + tagSize
        // An old ID3v2.2 tag is not read; it is simply replaced by a new tag.
        if (version != 3 && version != 4) return Id3Tag(3, emptyList(), end)
        val flags = b[5].toInt() and 0xFF
        var pos = 10
        if (flags and 0x40 != 0) {
            if (pos + 4 > end) return Id3Tag(version, emptyList(), end)
            pos += if (version == 4) syncSafe(b, pos) else 4 + be32(b, pos)
        }
        val frames = mutableListOf<Id3Frame>()
        while (pos + 10 <= end) {
            if (b[pos].toInt() == 0) break
            val id = ascii(b, pos, 4)
            if (!id.all { it.isUpperCase() || it.isDigit() }) break
            val size = if (version == 4) syncSafe(b, pos + 4) else be32(b, pos + 4)
            val frameFlags = ((b[pos + 8].toInt() and 0xFF) shl 8) or (b[pos + 9].toInt() and 0xFF)
            val dataStart = pos + 10
            if (size <= 0 || dataStart + size > end) break
            frames += Id3Frame(id, frameFlags, b.copyOfRange(dataStart, dataStart + size))
            pos = dataStart + size
        }
        return Id3Tag(version, frames, end)
    }

    private fun decodeText(b: ByteArray, start: Int, end: Int, encoding: Int): String {
        if (start >= end) return ""
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(b, start, end - start, charset).trim('\uFEFF', '\u0000')
    }

    private fun id3Text(frame: Id3Frame): String {
        if (frame.data.isEmpty()) return ""
        return decodeText(frame.data, 1, frame.data.size, frame.data[0].toInt() and 0xFF).trim('\u0000')
    }

    private fun id3Lyrics(frame: Id3Frame): String {
        val d = frame.data
        if (d.size < 5) return ""
        val encoding = d[0].toInt() and 0xFF
        val wide = encoding == 1 || encoding == 2
        val textStart = skipTerminated(d, 4, d.size, wide)
        return decodeText(d, textStart, d.size, encoding).trim('\u0000')
    }

    private fun id3Txxx(frame: Id3Frame): Pair<String, String> {
        val d = frame.data
        if (d.isEmpty()) return "" to ""
        val encoding = d[0].toInt() and 0xFF
        val wide = encoding == 1 || encoding == 2
        val descEnd = skipTerminated(d, 1, d.size, wide)
        val stop = if (descEnd > 1) descEnd - if (wide) 2 else 1 else descEnd
        val desc = decodeText(d, 1, stop.coerceAtLeast(1), encoding).trim('\u0000')
        val value = decodeText(d, descEnd, d.size, encoding).trim('\u0000')
        return desc to value
    }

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

    /** Builds the complete ID3v2 tag (header, frames and padding), without audio. */
    private fun buildId3Tag(
        old: Id3Tag?,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        val version = if (old?.version == 4) 4 else 3
        val frames = mutableListOf<Id3Frame>()
        for (frame in old?.frames.orEmpty()) {
            when (frame.id) {
                "TIT2", "TPE1", "TALB", "USLT" -> {}
                "TXXX" -> if (id3Txxx(frame).first.trim().uppercase(Locale.ROOT) !in LYRIC_KEYS) frames += frame
                "APIC" -> if (cover == CoverChange.Keep) frames += frame
                else -> frames += frame
            }
        }
        val encoding = if (version == 4) 3 else 1
        if (title.isNotEmpty()) frames += Id3Frame("TIT2", 0, textFrameData(encoding, title))
        if (artist.isNotEmpty()) frames += Id3Frame("TPE1", 0, textFrameData(encoding, artist))
        if (album.isNotEmpty()) frames += Id3Frame("TALB", 0, textFrameData(encoding, album))
        if (lyrics.isNotEmpty()) frames += Id3Frame("USLT", 0, usltFrameData(encoding, lyrics))
        if (cover is CoverChange.Replace) frames += Id3Frame("APIC", 0, apicFrameData(cover))

        val body = ByteArrayOutputStream()
        for (frame in frames) {
            body.write(frame.id.toByteArray(Charsets.ISO_8859_1))
            if (version == 4) body.write(syncSafeBytes(frame.data.size)) else body.write(be32Bytes(frame.data.size))
            body.write((frame.flags shr 8) and 0xFF)
            body.write(frame.flags and 0xFF)
            body.write(frame.data)
        }
        repeat(ID3_PADDING) { body.write(0) }
        val bodyBytes = body.toByteArray()

        val out = ByteArrayOutputStream()
        out.write(asciiBytes("ID3"))
        out.write(version)
        out.write(0)
        out.write(0)
        out.write(syncSafeBytes(bodyBytes.size))
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun readMp3Stream(input: PushbackInputStream): TagFields {
        val head = readExactly(input, 10)
        if (head.size < 10 || ascii(head, 0, 3) != "ID3") return TagFields()
        val version = head[3].toInt() and 0xFF
        if (version !in 2..4) return TagFields()
        val tagSize = syncSafe(head, 6)
        if (tagSize <= 0) return TagFields()
        var remaining = tagSize.toLong()
        val flags = head[5].toInt() and 0xFF
        if (version in 3..4 && flags and 0x40 != 0) {
            val ext = readExactly(input, 4)
            if (ext.size < 4) return TagFields()
            val total = if (version == 4) {
                syncSafe(ext, 0).toLong() and 0xFFFFFFFFL
            } else {
                4L + (be32(ext, 0).toLong() and 0xFFFFFFFFL)
            }
            val extra = total - 4L
            if (extra < 0L || extra > remaining - 4L) return TagFields()
            if (!skipFully(input, extra)) return TagFields()
            remaining -= total
        }
        // An old ID3v2.2 tag is not read; editing replaces it.
        if (version == 2) {
            skipFully(input, remaining)
            return TagFields()
        }
        var title = ""
        var artist = ""
        var album = ""
        var lyrics = ""
        var cover = false
        while (remaining >= 10L) {
            val header = readExactly(input, 10)
            if (header.size < 10) break
            if (header[0].toInt() == 0) break
            val id = ascii(header, 0, 4)
            if (!id.all { it.isUpperCase() || it.isDigit() }) break
            val size = (if (version == 4) syncSafe(header, 4) else be32(header, 4)).toLong() and 0xFFFFFFFFL
            remaining -= 10L
            if (size <= 0L || size > remaining) break
            if (id == "APIC") {
                // Do not load cover pictures just to see that they exist.
                cover = true
                if (!skipFully(input, size)) break
            } else if (id == "TIT2" || id == "TPE1" || id == "TALB" || id == "USLT" || id == "TXXX") {
                if (size > MAX_TEXT_FRAME_BYTES) {
                    // An oversized text frame is skipped instead of loaded into memory.
                    if (!skipFully(input, size)) break
                    remaining -= size
                    continue
                }
                val data = readExactly(input, size)
                if (data.size.toLong() != size) break
                val frame = Id3Frame(id, 0, data)
                when (id) {
                    "TIT2" -> title = id3Text(frame)
                    "TPE1" -> artist = id3Text(frame)
                    "TALB" -> album = id3Text(frame)
                    "USLT" -> if (lyrics.isBlank()) lyrics = id3Lyrics(frame)
                    "TXXX" -> {
                        val (key, value) = id3Txxx(frame)
                        if (key.trim().uppercase(Locale.ROOT) in LYRIC_KEYS && lyrics.isBlank()) lyrics = value
                    }
                }
            } else if (!skipFully(input, size)) {
                break
            }
            remaining -= size
        }
        return TagFields(title.trim(), artist.trim(), album.trim(), lyrics.trim(), cover)
    }

    private fun editMp3Stream(
        input: PushbackInputStream,
        output: OutputStream,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): Boolean {
        val head = readExactly(input, 10)
        var old: Id3Tag? = null
        val hasId3 = head.size == 10 && ascii(head, 0, 3) == "ID3" && ((head[3].toInt() and 0xFF) in 2..4)
        if (hasId3) {
            val tagSize = syncSafe(head, 6)
            if (tagSize > 0) {
                val body = readExactly(input, tagSize.toLong())
                if (body.size != tagSize) return false
                old = parseId3(head + body) ?: return false
            } else {
                // Same as the byte API: an unusable ID3 header stays with the audio.
                input.unread(head)
            }
        } else {
            input.unread(head)
        }
        output.write(buildId3Tag(old, title, artist, album, lyrics, cover))
        return copyStream(input, output)
    }

    private fun textFrameData(encoding: Int, text: String): ByteArray {
        val bytes = text.toByteArray(if (encoding == 1) Charsets.UTF_16 else Charsets.UTF_8)
        return ByteArray(1 + bytes.size).also {
            it[0] = encoding.toByte()
            System.arraycopy(bytes, 0, it, 1, bytes.size)
        }
    }

    private fun usltFrameData(encoding: Int, text: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(encoding)
        out.write('e'.code)
        out.write('n'.code)
        out.write('g'.code)
        // Empty content descriptor: just its terminator.
        if (encoding == 1) {
            out.write(0)
            out.write(0)
        } else {
            out.write(0)
        }
        out.write(text.toByteArray(if (encoding == 1) Charsets.UTF_16 else Charsets.UTF_8))
        return out.toByteArray()
    }

    private fun apicFrameData(cover: CoverChange.Replace): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0) // ISO-8859-1
        out.write(cover.mime.ifBlank { "image/jpeg" }.toByteArray(Charsets.ISO_8859_1))
        out.write(0) // end of MIME type
        out.write(3) // front cover
        out.write(0) // empty description
        out.write(cover.bytes)
        return out.toByteArray()
    }

    // --- FLAC / Vorbis comments ---------------------------------------------------

    private class FlacBlock(val type: Int, val data: ByteArray)

    private fun parseVorbisComments(data: ByteArray): Pair<String, List<String>>? {
        var pos = 0
        if (pos + 4 > data.size) return null
        val vendorLength = le32(data, pos)
        pos += 4
        if (vendorLength < 0 || pos + vendorLength > data.size) return null
        val vendor = String(data, pos, vendorLength, Charsets.UTF_8)
        pos += vendorLength
        if (pos + 4 > data.size) return null
        val count = le32(data, pos)
        pos += 4
        val comments = mutableListOf<String>()
        repeat(count) {
            if (pos + 4 > data.size) return null
            val length = le32(data, pos)
            pos += 4
            if (length < 0 || pos + length > data.size) return null
            comments += String(data, pos, length, Charsets.UTF_8)
            pos += length
        }
        return vendor to comments
    }

    private fun buildVorbisComments(vendor: String, comments: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
        out.write(le32Bytes(vendorBytes.size))
        out.write(vendorBytes)
        out.write(le32Bytes(comments.size))
        for (comment in comments) {
            val bytes = comment.toByteArray(Charsets.UTF_8)
            out.write(le32Bytes(bytes.size))
            out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun flacPicture(cover: CoverChange.Replace): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(be32Bytes(3)) // front cover
        val mime = cover.mime.ifBlank { "image/jpeg" }.toByteArray(Charsets.ISO_8859_1)
        out.write(be32Bytes(mime.size))
        out.write(mime)
        out.write(be32Bytes(0)) // empty description
        out.write(be32Bytes(cover.width))
        out.write(be32Bytes(cover.height))
        out.write(be32Bytes(cover.depthBits))
        out.write(be32Bytes(0)) // colours used
        out.write(be32Bytes(cover.bytes.size))
        out.write(cover.bytes)
        return out.toByteArray()
    }

    /** Builds the FLAC marker and metadata blocks, without the audio frames. */
    private fun buildFlacMetadata(
        sourceBlocks: List<FlacBlock>,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        var vendor = Brand.NAME
        val comments = mutableListOf<String>()
        val blocks = mutableListOf<FlacBlock>()
        for (block in sourceBlocks) {
            when (block.type) {
                4 -> {
                    val old = parseVorbisComments(block.data)
                    if (old != null) {
                        vendor = old.first
                        for (comment in old.second) {
                            val key = comment.substringBefore('=').trim().uppercase(Locale.ROOT)
                            if (key !in VORBIS_REPLACED) comments += comment
                        }
                    }
                }
                6 -> if (cover == CoverChange.Keep) blocks += block
                else -> blocks += block
            }
        }
        if (title.isNotEmpty()) comments += "TITLE=$title"
        if (artist.isNotEmpty()) comments += "ARTIST=$artist"
        if (album.isNotEmpty()) comments += "ALBUM=$album"
        if (lyrics.isNotEmpty()) comments += "LYRICS=$lyrics"
        blocks += FlacBlock(4, buildVorbisComments(vendor, comments))
        if (cover is CoverChange.Replace) blocks += FlacBlock(6, flacPicture(cover))

        val out = ByteArrayOutputStream()
        out.write(asciiBytes("fLaC"))
        for ((index, block) in blocks.withIndex()) {
            val last = index == blocks.lastIndex
            out.write((if (last) 0x80 else 0) or (block.type and 0x7F))
            out.write((block.data.size shr 16) and 0xFF)
            out.write((block.data.size shr 8) and 0xFF)
            out.write(block.data.size and 0xFF)
            out.write(block.data)
        }
        return out.toByteArray()
    }

    private fun readFlacStream(input: PushbackInputStream): TagFields? {
        val magic = readExactly(input, 4)
        if (magic.size < 4 || ascii(magic, 0, 4) != "fLaC") return null
        var title = ""
        var artist = ""
        var album = ""
        var lyrics = ""
        var cover = false
        while (true) {
            val header = readExactly(input, 4)
            if (header.size < 4) return null
            val last = header[0].toInt() and 0x80 != 0
            val type = header[0].toInt() and 0x7F
            val length = (((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)).toLong()
            if (type == 4) {
                val data = readExactly(input, length)
                if (data.size.toLong() != length) return null
                val comments = parseVorbisComments(data)?.second
                if (comments != null) {
                    for (comment in comments) {
                        val eq = comment.indexOf('=')
                        if (eq <= 0) continue
                        val key = comment.substring(0, eq).trim().uppercase(Locale.ROOT)
                        val value = comment.substring(eq + 1)
                        when (key) {
                            "TITLE" -> if (title.isEmpty()) title = value
                            "ARTIST" -> if (artist.isEmpty()) artist = value
                            "ALBUM" -> if (album.isEmpty()) album = value
                            "LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS" -> if (lyrics.isBlank()) lyrics = value
                        }
                    }
                }
            } else if (type == 6) {
                // Skip the picture block; only its presence matters here.
                cover = true
                if (!skipFully(input, length)) return null
            } else if (!skipFully(input, length)) {
                return null
            }
            if (last) break
        }
        return TagFields(title.trim(), artist.trim(), album.trim(), lyrics.trim(), cover)
    }

    private fun editFlacStream(
        input: PushbackInputStream,
        output: OutputStream,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): Boolean {
        val magic = readExactly(input, 4)
        if (magic.size < 4 || ascii(magic, 0, 4) != "fLaC") return false
        val blocks = mutableListOf<FlacBlock>()
        while (true) {
            val header = readExactly(input, 4)
            if (header.size < 4) return false
            val last = header[0].toInt() and 0x80 != 0
            val type = header[0].toInt() and 0x7F
            val length = ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            val data = readExactly(input, length.toLong())
            if (data.size != length) return false
            blocks += FlacBlock(type, data)
            if (last) break
        }
        output.write(buildFlacMetadata(blocks, title, artist, album, lyrics, cover))
        return copyStream(input, output)
    }

    // --- MP4 / M4A ----------------------------------------------------------------

    private class Mp4Box(val type: String, val start: Int, val contentStart: Int, val end: Int)

    private fun isMp4(b: ByteArray): Boolean =
        b.size >= 12 && ascii(b, 4, 4) == "ftyp"

    private fun mp4Boxes(b: ByteArray, start: Int, end: Int): List<Mp4Box> {
        val boxes = mutableListOf<Mp4Box>()
        var pos = start
        while (pos + 8 <= end) {
            var size = be32(b, pos).toLong() and 0xFFFFFFFFL
            val type = ascii(b, pos + 4, 4)
            var header = 8
            if (size == 1L) {
                if (pos + 16 > end) break
                size = ((be32(b, pos + 8).toLong() and 0xFFFFFFFFL) shl 32) or
                    (be32(b, pos + 12).toLong() and 0xFFFFFFFFL)
                header = 16
            } else if (size == 0L) {
                size = (end - pos).toLong()
            }
            if (size < header || pos + size > end) break
            boxes += Mp4Box(type, pos, pos + header, (pos + size).toInt())
            pos += size.toInt()
        }
        return boxes
    }

    /** The first child byte of a `meta` box: after its 4 version and flag bytes when it has them. */
    private fun metaChildStart(b: ByteArray, meta: Mp4Box): Int {
        val start = meta.contentStart
        if (start + 12 <= meta.end && be32(b, start) == 0) {
            val size = be32(b, start + 4)
            val type = ascii(b, start + 8, 4)
            if (size >= 8 && type.all { it.isLetterOrDigit() || it == ' ' }) return start + 4
        }
        return start
    }

    private fun findIlst(b: ByteArray, moov: Mp4Box): Mp4Box? {
        val udta = mp4Boxes(b, moov.contentStart, moov.end).firstOrNull { it.type == "udta" } ?: return null
        val meta = mp4Boxes(b, udta.contentStart, udta.end).firstOrNull { it.type == ATTR_META } ?: return null
        return mp4Boxes(b, metaChildStart(b, meta), meta.end).firstOrNull { it.type == ATTR_ILST }
    }

    private fun readMoovFields(b: ByteArray, moov: Mp4Box): TagFields {
        val ilst = findIlst(b, moov) ?: return TagFields()
        var title = ""
        var artist = ""
        var album = ""
        var lyrics = ""
        var cover = false
        for (item in mp4Boxes(b, ilst.contentStart, ilst.end)) {
            if (item.type !in setOf(ATOM_NAM, ATOM_ART, ATOM_ALB, ATOM_LYR, ATOM_COVR)) continue
            val data = mp4Boxes(b, item.contentStart, item.end).firstOrNull { it.type == ATTR_DATA } ?: continue
            val payloadStart = data.contentStart + 8
            if (payloadStart > data.end) continue
            val payload = b.copyOfRange(payloadStart, data.end)
            when (item.type) {
                ATOM_NAM -> title = String(payload, Charsets.UTF_8).trim('\u0000')
                ATOM_ART -> artist = String(payload, Charsets.UTF_8).trim('\u0000')
                ATOM_ALB -> album = String(payload, Charsets.UTF_8).trim('\u0000')
                ATOM_LYR -> lyrics = String(payload, Charsets.UTF_8).trim('\u0000')
                ATOM_COVR -> if (payload.isNotEmpty()) cover = true
            }
        }
        return TagFields(title.trim(), artist.trim(), album.trim(), lyrics.trim(), cover)
    }

    private class StreamBox(val type: String, val rawHeader: ByteArray, val bodySize: Long)

    /** Opens one MP4 box header. Returns null at a clean end of stream. */
    private fun readStreamBox(input: InputStream): StreamBox? {
        val first = input.read()
        if (first < 0) return null
        val tail = readExactly(input, 7)
        if (tail.size < 7) throw IOException("Short MP4 box header")
        val head = ByteArray(8)
        head[0] = first.toByte()
        System.arraycopy(tail, 0, head, 1, 7)
        val type = ascii(head, 4, 4)
        var size = be32(head, 0).toLong() and 0xFFFFFFFFL
        var header = head
        if (size == 1L) {
            val extended = readExactly(input, 8)
            if (extended.size < 8) throw IOException("Short MP4 box size")
            size = ((be32(extended, 0).toLong() and 0xFFFFFFFFL) shl 32) or
                (be32(extended, 4).toLong() and 0xFFFFFFFFL)
            header = head + extended
        } else if (size == 0L) {
            size = Long.MAX_VALUE
        }
        if (size != Long.MAX_VALUE && size < header.size.toLong()) throw IOException("Bad MP4 box size")
        val body = if (size == Long.MAX_VALUE) Long.MAX_VALUE else size - header.size.toLong()
        return StreamBox(type, header, body)
    }

    private fun readMp4Stream(input: PushbackInputStream): TagFields? {
        var first = true
        while (true) {
            val box = readStreamBox(input) ?: return if (first) null else TagFields()
            if (first) {
                if (box.type != "ftyp") return null
                first = false
            }
            if (box.type == "moov") {
                val extendsToEnd = box.bodySize == Long.MAX_VALUE
                if (!extendsToEnd && box.bodySize > Int.MAX_VALUE) return TagFields()
                val content = if (extendsToEnd) readToEnd(input) else readExactly(input, box.bodySize)
                if (!extendsToEnd && content.size.toLong() != box.bodySize) return TagFields()
                val moovBytes = box.rawHeader + content
                val moovBox = mp4Boxes(moovBytes, 0, moovBytes.size).firstOrNull { it.type == "moov" }
                    ?: return TagFields()
                return readMoovFields(moovBytes, moovBox)
            }
            if (box.bodySize == Long.MAX_VALUE || !skipFully(input, box.bodySize)) return TagFields()
        }
    }

    private fun editMp4Stream(
        input: PushbackInputStream,
        output: OutputStream,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): Boolean {
        var first = true
        var moovSeen = false
        while (true) {
            val box = readStreamBox(input) ?: return moovSeen
            if (first) {
                if (box.type != "ftyp") return false
                first = false
            }
            if (box.type == "moov") {
                val extendsToEnd = box.bodySize == Long.MAX_VALUE
                if (!extendsToEnd && box.bodySize > Int.MAX_VALUE) return false
                val content = if (extendsToEnd) readToEnd(input) else readExactly(input, box.bodySize)
                if (!extendsToEnd && content.size.toLong() != box.bodySize) return false
                val moovBytes = box.rawHeader + content
                val moovBox = mp4Boxes(moovBytes, 0, moovBytes.size).firstOrNull { it.type == "moov" }
                    ?: return false
                val newContent = rebuildMoov(moovBytes, moovBox, title, artist, album, lyrics, cover)
                val newSize = 8L + newContent.size.toLong()
                if (newSize > 0xFFFFFFFFL) return false
                val delta = newSize - moovBytes.size.toLong()
                // Peek at the next box: only boxes after moov move when its size
                // changes. Leave the header in the stream for the next pass.
                val next = if (extendsToEnd) null else readStreamBox(input)
                val hasFollowing = next != null
                if (next != null) input.unread(next.rawHeader)
                if (delta != 0L && hasFollowing) {
                    if (delta !in Int.MIN_VALUE..Int.MAX_VALUE) return false
                    patchChunkOffsets(newContent, delta.toInt())
                }
                output.write(be32Bytes(newSize.toInt()))
                output.write(asciiBytes("moov"))
                output.write(newContent)
                moovSeen = true
                continue
            }
            output.write(box.rawHeader)
            if (box.bodySize == Long.MAX_VALUE) {
                if (!copyStream(input, output)) return false
                return moovSeen
            }
            if (!copyExactly(input, output, box.bodySize)) return false
        }
    }

    private fun rebuildMoov(
        b: ByteArray,
        moov: Mp4Box,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        var seenUdta = false
        for (child in mp4Boxes(b, moov.contentStart, moov.end)) {
            if (child.type == "udta") {
                seenUdta = true
                out.write(rebuildUdta(b, child, title, artist, album, lyrics, cover))
            } else {
                out.write(b, child.start, child.end - child.start)
            }
        }
        if (!seenUdta) out.write(boxBytes("udta", buildMeta(title, artist, album, lyrics, cover)))
        return out.toByteArray()
    }

    private fun rebuildUdta(
        b: ByteArray,
        udta: Mp4Box,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        var seenMeta = false
        for (child in mp4Boxes(b, udta.contentStart, udta.end)) {
            if (child.type == ATTR_META) {
                seenMeta = true
                out.write(rebuildMeta(b, child, title, artist, album, lyrics, cover))
            } else {
                out.write(b, child.start, child.end - child.start)
            }
        }
        if (!seenMeta) out.write(buildMeta(title, artist, album, lyrics, cover))
        return boxBytes("udta", out.toByteArray())
    }

    private fun rebuildMeta(
        b: ByteArray,
        meta: Mp4Box,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        val childStart = metaChildStart(b, meta)
        val out = ByteArrayOutputStream()
        if (childStart > meta.contentStart) repeat(4) { out.write(0) }
        var seenIlst = false
        for (child in mp4Boxes(b, childStart, meta.end)) {
            if (child.type == ATTR_ILST) {
                seenIlst = true
                out.write(rebuildIlst(b, child, title, artist, album, lyrics, cover))
            } else {
                out.write(b, child.start, child.end - child.start)
            }
        }
        if (!seenIlst) out.write(rebuildIlst(b, null, title, artist, album, lyrics, cover))
        return boxBytes(ATTR_META, out.toByteArray())
    }

    private fun buildMeta(
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        repeat(4) { out.write(0) } // version and flags
        out.write(hdlrBox())
        out.write(rebuildIlst(ByteArray(0), null, title, artist, album, lyrics, cover))
        return boxBytes(ATTR_META, out.toByteArray())
    }

    private fun hdlrBox(): ByteArray {
        val out = ByteArrayOutputStream()
        repeat(8) { out.write(0) } // version, flags and pre-defined
        out.write(asciiBytes("mdir")) // handler type
        out.write(asciiBytes("appl")) // reserved[0]
        repeat(8) { out.write(0) } // reserved[1] and reserved[2]
        out.write(0) // empty name
        return boxBytes("hdlr", out.toByteArray())
    }

    private fun rebuildIlst(
        b: ByteArray,
        ilst: Mp4Box?,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        if (ilst != null) {
            for (item in mp4Boxes(b, ilst.contentStart, ilst.end)) {
                when (item.type) {
                    ATOM_NAM, ATOM_ART, ATOM_ALB, ATOM_LYR -> {}
                    ATOM_COVR -> if (cover == CoverChange.Keep) out.write(b, item.start, item.end - item.start)
                    else -> out.write(b, item.start, item.end - item.start)
                }
            }
        }
        if (title.isNotEmpty()) out.write(dataItem(ATOM_NAM, 1, title.toByteArray(Charsets.UTF_8)))
        if (artist.isNotEmpty()) out.write(dataItem(ATOM_ART, 1, artist.toByteArray(Charsets.UTF_8)))
        if (album.isNotEmpty()) out.write(dataItem(ATOM_ALB, 1, album.toByteArray(Charsets.UTF_8)))
        if (lyrics.isNotEmpty()) out.write(dataItem(ATOM_LYR, 1, lyrics.toByteArray(Charsets.UTF_8)))
        if (cover is CoverChange.Replace) {
            val type = when (cover.mime.lowercase(Locale.ROOT)) {
                "image/jpeg" -> 13
                "image/png" -> 14
                "image/bmp" -> 27
                else -> 0
            }
            out.write(dataItem(ATOM_COVR, type, cover.bytes))
        }
        return boxBytes(ATTR_ILST, out.toByteArray())
    }

    private fun dataItem(type: String, dataType: Int, payload: ByteArray): ByteArray {
        val data = ByteArrayOutputStream()
        data.write(be32Bytes(dataType))
        data.write(be32Bytes(0)) // locale
        data.write(payload)
        return boxBytes(type, boxBytes(ATTR_DATA, data.toByteArray()))
    }

    private fun boxBytes(type: String, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(be32Bytes(8 + content.size))
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(content)
        return out.toByteArray()
    }

    /** Moves every chunk offset in `stco` / `co64` boxes inside [content] by [delta] bytes. */
    private fun patchChunkOffsets(content: ByteArray, delta: Int) {
        patchBoxes(content, 0, content.size, delta)
    }

    private fun patchBoxes(data: ByteArray, start: Int, end: Int, delta: Int) {
        for (box in mp4Boxes(data, start, end)) {
            when {
                box.type == "stco" -> {
                    if (box.contentStart + 8 > box.end) continue
                    val count = be32(data, box.contentStart + 4)
                    var pos = box.contentStart + 8
                    for (i in 0 until count) {
                        if (pos + 4 > box.end) break
                        putBe32(data, pos, be32(data, pos) + delta)
                        pos += 4
                    }
                }
                box.type == "co64" -> {
                    if (box.contentStart + 8 > box.end) continue
                    val count = be32(data, box.contentStart + 4)
                    var pos = box.contentStart + 8
                    for (i in 0 until count) {
                        if (pos + 8 > box.end) break
                        val value = ((be32(data, pos).toLong() and 0xFFFFFFFFL) shl 32) or
                            (be32(data, pos + 4).toLong() and 0xFFFFFFFFL)
                        val moved = value + delta
                        putBe32(data, pos, (moved shr 32).toInt())
                        putBe32(data, pos + 4, moved.toInt())
                        pos += 8
                    }
                }
                box.type in MP4_CONTAINERS -> patchBoxes(data, box.contentStart, box.end, delta)
            }
        }
    }

    // --- Stream helpers -------------------------------------------------------------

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

    private fun readToEnd(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (n > 0) out.write(buffer, 0, n)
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

    private fun copyStream(input: InputStream, output: OutputStream): Boolean {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return true
            if (n > 0) output.write(buffer, 0, n)
        }
    }

    private fun copyExactly(input: InputStream, output: OutputStream, count: Long): Boolean {
        val buffer = ByteArray(64 * 1024)
        var left = count
        while (left > 0L) {
            val want = minOf(buffer.size.toLong(), left).toInt()
            val n = input.read(buffer, 0, want)
            if (n < 0) return false
            if (n > 0) {
                output.write(buffer, 0, n)
                left -= n
            }
        }
        return true
    }

    // --- Byte helpers ---------------------------------------------------------------

    private fun ascii(b: ByteArray, at: Int, length: Int): String {
        if (at < 0 || at + length > b.size) return ""
        return String(b, at, length, Charsets.ISO_8859_1)
    }

    private fun asciiBytes(text: String): ByteArray = text.toByteArray(Charsets.ISO_8859_1)

    private fun syncSafe(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0x7F) shl 21) or
            ((b[at + 1].toInt() and 0x7F) shl 14) or
            ((b[at + 2].toInt() and 0x7F) shl 7) or
            (b[at + 3].toInt() and 0x7F)

    private fun syncSafeBytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    private fun be32(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or
            ((b[at + 1].toInt() and 0xFF) shl 16) or
            ((b[at + 2].toInt() and 0xFF) shl 8) or
            (b[at + 3].toInt() and 0xFF)

    private fun putBe32(b: ByteArray, at: Int, value: Int) {
        b[at] = ((value shr 24) and 0xFF).toByte()
        b[at + 1] = ((value shr 16) and 0xFF).toByte()
        b[at + 2] = ((value shr 8) and 0xFF).toByte()
        b[at + 3] = (value and 0xFF).toByte()
    }

    private fun be32Bytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte(),
    )

    private fun le32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or
            ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or
            ((b[at + 3].toInt() and 0xFF) shl 24)

    private fun le32Bytes(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte(),
    )
}
