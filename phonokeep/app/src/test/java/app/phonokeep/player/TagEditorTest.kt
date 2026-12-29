package app.phonokeep.player

import app.phonokeep.player.library.AudioTagFormat
import app.phonokeep.player.library.CoverChange
import app.phonokeep.player.library.TagEditor
import app.phonokeep.player.library.TagFields
import app.phonokeep.player.lyrics.TagLyrics
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

class TagEditorTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 9, 9, 9)
    private val mp3Audio = byteArrayOf(
        0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66,
    )
    private val flacAudio = byteArrayOf(0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte())
    private val m4aPayload = ByteArray(24) { (it + 1).toByte() }

    // --- Byte builders for the test files ---------------------------------------------

    private fun be32(value: Int) = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(), ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(), (value and 0xFF).toByte(),
    )

    private fun le32(value: Int) = byteArrayOf(
        (value and 0xFF).toByte(), ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(), ((value shr 24) and 0xFF).toByte(),
    )

    private fun syncSafe(value: Int) = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(), ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(), (value and 0x7F).toByte(),
    )

    private fun readBe32(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or
            ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int? {
        if (needle.isEmpty()) return 0
        for (i in 0..haystack.size - needle.size) {
            var match = true
            for (k in needle.indices) {
                if (haystack[i + k] != needle[k]) {
                    match = false
                    break
                }
            }
            if (match) return i
        }
        return null
    }

    private fun containsText(b: ByteArray, text: String): Boolean =
        indexOfBytes(b, text.toByteArray(Charsets.ISO_8859_1)) != null

    private fun endsWith(b: ByteArray, tail: ByteArray): Boolean =
        b.size >= tail.size && b.copyOfRange(b.size - tail.size, b.size).contentEquals(tail)

    // --- ID3 helpers -------------------------------------------------------------------

    private fun id3Frame(id: String, data: ByteArray, version: Int = 3): ByteArray =
        id.toByteArray(Charsets.ISO_8859_1) +
            (if (version == 4) syncSafe(data.size) else be32(data.size)) +
            byteArrayOf(0, 0) + data

    private fun textFrame(id: String, text: String, version: Int = 3): ByteArray {
        val encoding = if (version == 4) 3 else 1
        val charset = if (encoding == 1) Charsets.UTF_16 else Charsets.UTF_8
        return id3Frame(id, byteArrayOf(encoding.toByte()) + text.toByteArray(charset), version)
    }

    private fun usltFrame(text: String, version: Int = 3): ByteArray {
        val encoding = if (version == 4) 3 else 1
        val charset = if (encoding == 1) Charsets.UTF_16 else Charsets.UTF_8
        val terminator = if (encoding == 1) byteArrayOf(0, 0) else byteArrayOf(0)
        val data = byteArrayOf(encoding.toByte(), 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte()) +
            terminator + text.toByteArray(charset)
        return id3Frame("USLT", data, version)
    }

    private fun txxxFrame(desc: String, value: String, version: Int = 3): ByteArray {
        val data = byteArrayOf(0) + desc.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) +
            value.toByteArray(Charsets.ISO_8859_1)
        return id3Frame("TXXX", data, version)
    }

    private fun apicFrame(image: ByteArray, mime: String = "image/jpeg", version: Int = 3): ByteArray {
        val data = byteArrayOf(0) + mime.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0, 3, 0) + image
        return id3Frame("APIC", data, version)
    }

    private fun id3Tag(version: Int, frames: ByteArray, padding: Int = 0): ByteArray {
        val body = frames + ByteArray(padding)
        return "ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(version.toByte(), 0, 0) +
            syncSafe(body.size) + body
    }

    private fun taggedMp3(): ByteArray = id3Tag(
        3,
        textFrame("TIT2", "Old Title") +
            textFrame("TPE1", "Old Artist") +
            textFrame("TALB", "Old Album") +
            id3Frame("TBPM", byteArrayOf(0) + "120".toByteArray(Charsets.ISO_8859_1)) +
            txxxFrame("REPLAYGAIN_TRACK_GAIN", "-5.0 dB") +
            usltFrame("[00:01.00]old line") +
            apicFrame(jpeg),
        padding = 32,
    ) + mp3Audio

    // --- FLAC helpers --------------------------------------------------------------------

    private fun flacBlock(type: Int, data: ByteArray, last: Boolean): ByteArray = byteArrayOf(
        ((if (last) 0x80 else 0) or (type and 0x7F)).toByte(),
        ((data.size shr 16) and 0xFF).toByte(),
        ((data.size shr 8) and 0xFF).toByte(),
        (data.size and 0xFF).toByte(),
    ) + data

    private fun vorbisComment(vendor: String, comments: List<String>): ByteArray {
        val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
        var out = le32(vendorBytes.size) + vendorBytes + le32(comments.size)
        for (comment in comments) {
            val bytes = comment.toByteArray(Charsets.UTF_8)
            out += le32(bytes.size) + bytes
        }
        return out
    }

    // --- MP4 helpers ------------------------------------------------------------------------

    private fun box(type: String, content: ByteArray): ByteArray =
        be32(8 + content.size) + type.toByteArray(Charsets.ISO_8859_1) + content

    private fun dataAtom(dataType: Int, payload: ByteArray): ByteArray =
        box("data", be32(dataType) + be32(0) + payload)

    private fun ilstText(name: String, value: String): ByteArray =
        box(name, dataAtom(1, value.toByteArray(Charsets.UTF_8)))

    private fun hdlrBox(): ByteArray =
        box("hdlr", ByteArray(8) + "mdir".toByteArray(Charsets.ISO_8859_1) + "appl".toByteArray(Charsets.ISO_8859_1) + ByteArray(9))

    private fun ftypBox(): ByteArray =
        box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + be32(0) + "M4A mp42isom".toByteArray(Charsets.ISO_8859_1))

    private fun moovWith(ilstItems: ByteArray): ByteArray {
        val meta = box("meta", ByteArray(4) + hdlrBox() + box("ilst", ilstItems))
        return box("moov", box("udta", meta))
    }

    private fun taggedM4a(): ByteArray {
        val items = ilstText("\u00A9nam", "Old Title") +
            ilstText("\u00A9ART", "Old Artist") +
            ilstText("\u00A9alb", "Old Album") +
            ilstText("\u00A9lyr", "old lyrics") +
            box("covr", dataAtom(13, jpeg)) +
            ilstText("\u00A9day", "2024")
        return ftypBox() + box("mdat", m4aPayload) + moovWith(items)
    }

    // --- MP3 ---------------------------------------------------------------------------------

    @Test
    fun mp3_readsId3v23TagsLyricsAndCover() {
        val file = taggedMp3()
        assertEquals(AudioTagFormat.Mp3, TagEditor.formatOf(file))
        val fields = TagEditor.read(file)!!
        assertEquals("Old Title", fields.title)
        assertEquals("Old Artist", fields.artist)
        assertEquals("Old Album", fields.album)
        assertEquals("[00:01.00]old line", fields.lyrics)
        assertTrue(fields.hasCover)
        assertEquals("[00:01.00]old line", TagLyrics.extract(file))
    }

    @Test
    fun mp3_editRewritesTextTags_keepsOtherFramesAndAudio() {
        val file = taggedMp3()
        val edited = TagEditor.edit(
            file,
            "New Title",
            "New Artist",
            "New Album",
            "[00:02.00]new line",
            CoverChange.Keep,
        )!!
        assertTrue(TagEditor.verify(edited, "New Title", "New Artist", "New Album", "[00:02.00]new line", true))
        val fields = TagEditor.read(edited)!!
        assertEquals("New Title", fields.title)
        assertEquals("New Artist", fields.artist)
        assertEquals("New Album", fields.album)
        assertEquals("[00:02.00]new line", fields.lyrics)
        assertTrue(fields.hasCover)
        assertEquals("[00:02.00]new line", TagLyrics.extract(edited))
        assertTrue(endsWith(edited, mp3Audio))
        assertTrue(containsText(edited, "TBPM"))
        assertTrue(containsText(edited, "REPLAYGAIN_TRACK_GAIN"))
        assertTrue(containsText(edited, "APIC"))
        assertFalse(containsText(edited, "old line"))
        assertEquals(3, edited[3].toInt())
    }

    @Test
    fun mp3_editReplacesAndRemovesTheCover() {
        val file = taggedMp3()
        val replaced = TagEditor.edit(file, "T", "A", "B", "", CoverChange.Replace(png, "image/png", 500, 500))!!
        assertTrue(TagEditor.verify(replaced, "T", "A", "B", "", true))
        val fields = TagEditor.read(replaced)!!
        assertTrue(fields.hasCover)
        assertEquals("", fields.lyrics)
        assertTrue(indexOfBytes(replaced, png) != null)
        assertTrue(indexOfBytes(replaced, jpeg) == null)
        assertTrue(containsText(replaced, "image/png"))

        val removed = TagEditor.edit(replaced, "T", "A", "B", "", CoverChange.Remove)!!
        assertTrue(TagEditor.verify(removed, "T", "A", "B", "", false))
        assertFalse(TagEditor.read(removed)!!.hasCover)
        assertFalse(containsText(removed, "APIC"))
        assertTrue(indexOfBytes(removed, png) == null)
    }

    @Test
    fun mp3_editOnBareFile_writesId3v23Tag() {
        val bare = mp3Audio.copyOf()
        assertEquals(AudioTagFormat.Mp3, TagEditor.formatOf(bare))
        val before = TagEditor.read(bare)!!
        assertEquals("", before.title)
        assertFalse(before.hasCover)

        val edited = TagEditor.edit(bare, "Fresh", "Artist", "", "", CoverChange.Keep)!!
        assertEquals("ID3", String(edited, 0, 3, Charsets.ISO_8859_1))
        assertEquals(3, edited[3].toInt())
        assertTrue(TagEditor.verify(edited, "Fresh", "Artist", "", "", false))
        assertTrue(endsWith(edited, bare))
    }

    @Test
    fun mp3_editKeepsId3v24AndUsesSyncSafeSizes() {
        val file = id3Tag(
            4,
            textFrame("TIT2", "Title", version = 4) + usltFrame("line", version = 4),
            padding = 8,
        ) + mp3Audio
        assertEquals("line", TagEditor.read(file)!!.lyrics)
        val edited = TagEditor.edit(file, "N\u00E4me", "Artist", "Album", "[00:01.00]lyrics", CoverChange.Keep)!!
        assertEquals(4, edited[3].toInt())
        assertTrue(TagEditor.verify(edited, "N\u00E4me", "Artist", "Album", "[00:01.00]lyrics", false))
        assertEquals("[00:01.00]lyrics", TagLyrics.extract(edited))
        assertTrue(endsWith(edited, mp3Audio))
    }

    @Test
    fun mp3_emptyValuesRemoveTheTags() {
        val file = taggedMp3()
        val cleared = TagEditor.edit(file, "", "", "", "", CoverChange.Remove)!!
        assertTrue(TagEditor.verify(cleared, "", "", "", "", false))
        val fields = TagEditor.read(cleared)!!
        assertEquals("", fields.title)
        assertEquals("", fields.artist)
        assertEquals("", fields.album)
        assertEquals("", fields.lyrics)
        assertFalse(fields.hasCover)
        assertNull(TagLyrics.extract(cleared))
        assertTrue(containsText(cleared, "TBPM"))
        assertTrue(endsWith(cleared, mp3Audio))
    }

    @Test
    fun mp3_readsTxxxLyrics_andEditRemovesThem() {
        val file = id3Tag(
            3,
            textFrame("TIT2", "Song") + txxxFrame("LYRICS", "from txxx"),
            padding = 4,
        ) + mp3Audio
        assertEquals("from txxx", TagEditor.read(file)!!.lyrics)
        val edited = TagEditor.edit(file, "Song", "", "", "", CoverChange.Keep)!!
        assertFalse(containsText(edited, "LYRICS"))
        assertFalse(containsText(edited, "from txxx"))
    }

    @Test
    fun mp3_id3v22Tag_isReplacedByANewV23Tag() {
        val old = "ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(2, 0, 0) + syncSafe(20) + ByteArray(20) + mp3Audio
        assertEquals(AudioTagFormat.Mp3, TagEditor.formatOf(old))
        assertEquals("", TagEditor.read(old)!!.title)
        val edited = TagEditor.edit(old, "New", "", "", "", CoverChange.Keep)!!
        assertEquals(3, edited[3].toInt())
        assertTrue(TagEditor.verify(edited, "New", "", "", "", false))
        assertTrue(endsWith(edited, mp3Audio))
    }

    // --- FLAC ----------------------------------------------------------------------------------

    @Test
    fun flac_readsAndEditsComments_keepingVendorOtherCommentsAndAudio() {
        val streamInfo = ByteArray(34) { it.toByte() }
        val comments = vorbisComment(
            "test vendor",
            listOf("TITLE=Old", "ARTIST=Old", "ALBUM=Old", "BPM=120", "REPLAYGAIN_TRACK_GAIN=-5 dB", "LYRICS=old"),
        )
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) +
            flacBlock(0, streamInfo, last = false) +
            flacBlock(4, comments, last = true) +
            flacAudio
        assertEquals(AudioTagFormat.Flac, TagEditor.formatOf(file))
        val before = TagEditor.read(file)!!
        assertEquals("Old", before.title)
        assertEquals("old", before.lyrics)
        assertFalse(before.hasCover)

        val edited = TagEditor.edit(
            file,
            "New Title",
            "New Artist",
            "New Album",
            "[00:01.00]new lyrics",
            CoverChange.Replace(jpeg, "image/jpeg", 640, 480),
        )!!
        assertTrue(TagEditor.verify(edited, "New Title", "New Artist", "New Album", "[00:01.00]new lyrics", true))
        assertTrue(containsText(edited, "test vendor"))
        assertTrue(containsText(edited, "BPM=120"))
        assertTrue(containsText(edited, "REPLAYGAIN_TRACK_GAIN=-5 dB"))
        assertTrue(containsText(edited, "TITLE=New Title"))
        assertTrue(containsText(edited, "LYRICS=[00:01.00]new lyrics"))
        assertFalse(containsText(edited, "TITLE=Old"))
        assertTrue(containsText(edited, "image/jpeg"))
        assertEquals("[00:01.00]new lyrics", TagLyrics.extract(edited))
        assertTrue(endsWith(edited, flacAudio))

        val stripped = TagEditor.edit(edited, "New Title", "New Artist", "New Album", "", CoverChange.Remove)!!
        assertTrue(TagEditor.verify(stripped, "New Title", "New Artist", "New Album", "", false))
        assertFalse(containsText(stripped, "LYRICS"))
        assertNull(TagLyrics.extract(stripped))
        assertTrue(containsText(stripped, "BPM=120"))
        assertTrue(endsWith(stripped, flacAudio))
    }

    @Test
    fun flac_withoutCommentsOrPicture_getsNewBlocks() {
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) +
            flacBlock(0, ByteArray(34), last = true) +
            flacAudio
        val fields = TagEditor.read(file)!!
        assertEquals("", fields.title)
        assertFalse(fields.hasCover)
        val edited = TagEditor.edit(file, "Fresh", "Artist", "Album", "line one\nline two", CoverChange.Replace(png, "image/png", 32, 32))!!
        assertTrue(TagEditor.verify(edited, "Fresh", "Artist", "Album", "line one\nline two", true))
        assertEquals("line one\nline two", TagLyrics.extract(edited))
        assertTrue(containsText(edited, "TITLE=Fresh"))
        assertTrue(endsWith(edited, flacAudio))
    }

    @Test
    fun flac_readsUnsyncedLyrics_andEditDropsThem() {
        val comments = vorbisComment("v", listOf("TITLE=T", "UNSYNCEDLYRICS=unsynced words"))
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) +
            flacBlock(0, ByteArray(34), last = false) +
            flacBlock(4, comments, last = true) +
            flacAudio
        assertEquals("unsynced words", TagEditor.read(file)!!.lyrics)
        val edited = TagEditor.edit(file, "T", "", "", "", CoverChange.Keep)!!
        assertFalse(containsText(edited, "UNSYNCEDLYRICS"))
        assertNull(TagLyrics.extract(edited))
    }

    // --- MP4 / M4A ---------------------------------------------------------------------------------

    @Test
    fun m4a_readsAndEditsIlst_keepingOtherAtomsAndAudio() {
        val file = taggedM4a()
        assertEquals(AudioTagFormat.Mp4, TagEditor.formatOf(file))
        val before = TagEditor.read(file)!!
        assertEquals("Old Title", before.title)
        assertEquals("Old Artist", before.artist)
        assertEquals("Old Album", before.album)
        assertEquals("old lyrics", before.lyrics)
        assertTrue(before.hasCover)
        assertEquals("old lyrics", TagLyrics.extract(file))

        val edited = TagEditor.edit(
            file,
            "New Title",
            "New Artist",
            "New Album",
            "[00:01.00]new mp4 lyrics",
            CoverChange.Replace(png, "image/png", 100, 200),
        )!!
        assertTrue(TagEditor.verify(edited, "New Title", "New Artist", "New Album", "[00:01.00]new mp4 lyrics", true))
        assertEquals("New Title", TagEditor.read(edited)!!.title)
        assertEquals("[00:01.00]new mp4 lyrics", TagLyrics.extract(edited))
        assertTrue(containsText(edited, "2024"))
        assertFalse(containsText(edited, "Old Title"))
        assertFalse(containsText(edited, "old lyrics"))
        assertTrue(indexOfBytes(edited, m4aPayload) != null)
        assertTrue(indexOfBytes(edited, png) != null)
        assertTrue(indexOfBytes(edited, "mdat".toByteArray()) != null)
        assertTrue(indexOfBytes(edited, "ftyp".toByteArray()) == 4)

        val stripped = TagEditor.edit(edited, "New Title", "New Artist", "New Album", "", CoverChange.Remove)!!
        val fields = TagEditor.read(stripped)!!
        assertEquals("New Title", fields.title)
        assertEquals("", fields.lyrics)
        assertFalse(fields.hasCover)
        assertFalse(containsText(stripped, "covr"))
        assertFalse(containsText(stripped, "\u00A9lyr"))
        assertNull(TagLyrics.extract(stripped))
        assertTrue(containsText(stripped, "2024"))
    }

    @Test
    fun m4a_withoutMetaBoxes_createsThem() {
        val file = ftypBox() + box("mdat", m4aPayload) + box("moov", box("mvhd", ByteArray(100)))
        assertFalse(TagEditor.read(file)!!.hasCover)
        val edited = TagEditor.edit(file, "Fresh", "Artist", "Album", "line", CoverChange.Replace(jpeg, "image/jpeg", 10, 20))!!
        assertTrue(TagEditor.verify(edited, "Fresh", "Artist", "Album", "line", true))
        assertTrue(containsText(edited, "mvhd"))
        assertTrue(containsText(edited, "hdlr"))
        assertTrue(containsText(edited, "mdir"))
        assertTrue(containsText(edited, "ilst"))
        assertTrue(indexOfBytes(edited, m4aPayload) != null)
    }

    @Test
    fun m4a_moovBeforeAudio_movesChunkOffsetsWithTheTag() {
        val ftyp = ftypBox()
        val mdat = box("mdat", m4aPayload)

        fun build(offset: Int): ByteArray {
            val stco = box("stco", be32(0) + be32(1) + be32(offset))
            val trak = box("trak", box("mdia", box("minf", box("stbl", stco))))
            val meta = box("meta", ByteArray(4) + hdlrBox() + box("ilst", ilstText("\u00A9nam", "Old Title")))
            return ftyp + box("moov", trak + box("udta", meta)) + mdat
        }

        val draft = build(0)
        val draftMdat = indexOfBytes(draft, "mdat".toByteArray())!!
        val oldOffset = draftMdat + 4 // "mdat" is at box start + 4, so the payload starts 8 bytes in
        val before = build(oldOffset)
        assertEquals("Old Title", TagEditor.read(before)!!.title)

        val longer = "A Much Longer Title That Makes The Tag Grow"
        val edited = TagEditor.edit(before, longer, "Artist", "Album", "", CoverChange.Keep)!!
        assertTrue(TagEditor.verify(edited, longer, "Artist", "Album", "", false))
        val newMdat = indexOfBytes(edited, "mdat".toByteArray())!!
        val newOffset = newMdat + 4
        assertTrue("the tag should grow the moov box", newOffset > oldOffset)
        val stcoAt = indexOfBytes(edited, "stco".toByteArray())!!
        assertEquals(newOffset, readBe32(edited, stcoAt + 12))
        assertTrue(indexOfBytes(edited, m4aPayload) != null)
    }

    @Test
    fun m4a_removingEverythingLeavesAnEmptyIlst() {
        val file = taggedM4a()
        val cleared = TagEditor.edit(file, "", "", "", "", CoverChange.Remove)!!
        val fields = TagEditor.read(cleared)!!
        assertEquals("", fields.title)
        assertEquals("", fields.artist)
        assertEquals("", fields.album)
        assertEquals("", fields.lyrics)
        assertFalse(fields.hasCover)
        assertTrue(containsText(cleared, "2024"))
        assertTrue(indexOfBytes(cleared, m4aPayload) != null)
    }

    // --- Other formats and checks -----------------------------------------------------------------

    @Test
    fun unsupportedFormat_returnsNull() {
        val ogg = "OggS".toByteArray(Charsets.ISO_8859_1) + ByteArray(64)
        assertNull(TagEditor.formatOf(ogg))
        assertNull(TagEditor.read(ogg))
        assertNull(TagEditor.edit(ogg, "T", "A", "B", "", CoverChange.Keep))
        assertFalse(TagEditor.verify(ogg, "T", "A", "B", "", false))
        assertNull(TagEditor.formatOf(ByteArray(0)))
        // ADTS AAC starts with FF F1/F9; it has reserved MPEG layer bits and is not an MP3.
        assertNull(TagEditor.formatOf(byteArrayOf(0xFF.toByte(), 0xF1.toByte(), 0x50, 0x80.toByte(), 0x02, 0x1F, 0xFC.toByte())))
        assertNull(TagEditor.formatOf(byteArrayOf(0xFF.toByte(), 0xF9.toByte(), 0x50, 0x80.toByte(), 0x02, 0x1F, 0xFC.toByte())))
        // A bare MPEG Layer III frame (FF FB) is still an MP3.
        assertEquals(AudioTagFormat.Mp3, TagEditor.formatOf(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64)))
    }

    // --- Streaming read / edit ---------------------------------------------------------------

    private fun editStreamBytes(
        file: ByteArray,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        assertTrue(TagEditor.editStream(ByteArrayInputStream(file), out, title, artist, album, lyrics, cover))
        return out.toByteArray()
    }

    private fun readStreamFields(file: ByteArray): TagFields? =
        TagEditor.readStream(ByteArrayInputStream(file))

    @Test
    fun streamReadAndEdit_matchByteApi_forMp3FlacAndM4a() {
        val mp3 = taggedMp3()
        assertEquals(TagEditor.read(mp3), readStreamFields(mp3))
        val mp3Bytes = editStreamBytes(mp3, "New", "Artist", "Album", "line", CoverChange.Replace(png, "image/png", 10, 20))
        assertArrayEquals(
            TagEditor.edit(mp3, "New", "Artist", "Album", "line", CoverChange.Replace(png, "image/png", 10, 20)),
            mp3Bytes,
        )
        assertTrue(TagEditor.verify(mp3Bytes, "New", "Artist", "Album", "line", true))

        val comments = vorbisComment("vendor", listOf("TITLE=Old", "ARTIST=Old", "ALBUM=Old", "BPM=120", "LYRICS=old"))
        val flac = "fLaC".toByteArray(Charsets.ISO_8859_1) +
            flacBlock(0, ByteArray(34), last = false) +
            flacBlock(6, jpeg, last = false) +
            flacBlock(4, comments, last = true) + flacAudio
        assertEquals(TagEditor.read(flac), readStreamFields(flac))
        val flacBytes = editStreamBytes(flac, "New", "Artist", "Album", "line", CoverChange.Keep)
        assertArrayEquals(TagEditor.edit(flac, "New", "Artist", "Album", "line", CoverChange.Keep), flacBytes)
        assertTrue(TagEditor.verify(flacBytes, "New", "Artist", "Album", "line", true))
        assertTrue(containsText(flacBytes, "BPM=120"))

        val m4a = taggedM4a()
        assertEquals(TagEditor.read(m4a), readStreamFields(m4a))
        val m4aBytes = editStreamBytes(m4a, "New", "Artist", "Album", "line", CoverChange.Replace(png, "image/png", 10, 20))
        assertArrayEquals(
            TagEditor.edit(m4a, "New", "Artist", "Album", "line", CoverChange.Replace(png, "image/png", 10, 20)),
            m4aBytes,
        )
        assertTrue(TagEditor.verify(m4aBytes, "New", "Artist", "Album", "line", true))
    }

    @Test
    fun streamEdit_moovBeforeAudio_patchesChunkOffsetsLikeByteApi() {
        val ftyp = ftypBox()
        val mdat = box("mdat", m4aPayload)

        fun build(offset: Int): ByteArray {
            val stco = box("stco", be32(0) + be32(1) + be32(offset))
            val trak = box("trak", box("mdia", box("minf", box("stbl", stco))))
            val meta = box("meta", ByteArray(4) + hdlrBox() + box("ilst", ilstText("\u00A9nam", "Old Title")))
            return ftyp + box("moov", trak + box("udta", meta)) + mdat
        }

        val draft = build(0)
        val oldOffset = indexOfBytes(draft, "mdat".toByteArray())!! + 4
        val before = build(oldOffset)
        val longer = "A Much Longer Title That Makes The Tag Grow"
        val streamed = editStreamBytes(before, longer, "Artist", "Album", "", CoverChange.Keep)
        assertArrayEquals(TagEditor.edit(before, longer, "Artist", "Album", "", CoverChange.Keep), streamed)
        val newOffset = indexOfBytes(streamed, "mdat".toByteArray())!! + 4
        assertTrue(newOffset > oldOffset)
        val stcoAt = indexOfBytes(streamed, "stco".toByteArray())!!
        assertEquals(newOffset, readBe32(streamed, stcoAt + 12))
        assertTrue(TagEditor.verify(streamed, longer, "Artist", "Album", "", false))
    }

    private class GeneratedInputStream(
        private val prefix: ByteArray,
        private val generatedSize: Int,
    ) : InputStream() {
        private val total = prefix.size + generatedSize
        private var pos = 0
        var maxRequested = 0

        private fun byteAt(index: Int): Byte {
            if (index < prefix.size) return prefix[index]
            val g = index - prefix.size
            if (g >= generatedSize - 4) {
                return byteArrayOf(0x11, 0x22, 0x33, 0x44)[g - (generatedSize - 4)]
            }
            return ((g * 31 + 7) % 251).toByte()
        }

        override fun read(): Int {
            if (pos >= total) return -1
            return byteAt(pos++).toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len > maxRequested) maxRequested = len
            if (len > 64 * 1024) throw AssertionError("read requested $len bytes at once")
            if (pos >= total) return -1
            val n = minOf(len, total - pos)
            for (i in 0 until n) b[off + i] = byteAt(pos + i)
            pos += n
            return n
        }

        override fun skip(n: Long): Long {
            val step = minOf(n, (total - pos).toLong()).coerceAtLeast(0L)
            pos += step.toInt()
            return step
        }
    }

    private class CountingInputStream(private val inner: InputStream) : InputStream() {
        var count = 0L

        override fun read(): Int {
            val value = inner.read()
            if (value >= 0) count++
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = inner.read(b, off, len)
            if (n > 0) count += n
            return n
        }

        override fun skip(n: Long): Long {
            val skipped = inner.skip(n)
            count += skipped
            return skipped
        }
    }

    @Test
    fun streamEdit_copiesLargeMp3AudioInChunks_andStreamReadStopsAtTheTag() {
        val tag = id3Tag(3, textFrame("TIT2", "Old") + textFrame("TPE1", "Old") + textFrame("TALB", "Old"))
        val audioSize = 4 * 1024 * 1024
        val source = GeneratedInputStream(tag, audioSize)
        val out = ByteArrayOutputStream()
        assertTrue(TagEditor.editStream(source, out, "New", "Artist", "Album", "", CoverChange.Keep))
        val edited = out.toByteArray()
        assertTrue(edited.size > audioSize)
        assertTrue(TagEditor.verify(edited, "New", "Artist", "Album", "", false))
        assertArrayEquals(byteArrayOf(0x11, 0x22, 0x33, 0x44), edited.copyOfRange(edited.size - 4, edited.size))
        assertTrue("editStream requested ${source.maxRequested} bytes at once", source.maxRequested <= 64 * 1024)

        val counting = CountingInputStream(ByteArrayInputStream(edited))
        val fields = TagEditor.readStream(counting)
        assertTrue(TagEditor.verifyFields(fields, "New", "Artist", "Album", "", false))
        assertTrue("readStream read ${counting.count} of ${edited.size} bytes", counting.count < 4096)
    }

    @Test
    fun streamEdit_copiesLargeMp4AudioInChunks_andStreamReadStopsAtMoov() {
        val ftyp = ftypBox()
        val moov = moovWith(ilstText("\u00A9nam", "Old Title"))
        val audioSize = 4 * 1024 * 1024
        val mdatHeader = be32(8 + audioSize) + "mdat".toByteArray(Charsets.ISO_8859_1)
        val source = GeneratedInputStream(ftyp + moov + mdatHeader, audioSize)
        val out = ByteArrayOutputStream()
        assertTrue(TagEditor.editStream(source, out, "New", "Artist", "Album", "", CoverChange.Keep))
        val edited = out.toByteArray()
        assertTrue(edited.size > audioSize)
        assertTrue(TagEditor.verify(edited, "New", "Artist", "Album", "", false))
        assertArrayEquals(byteArrayOf(0x11, 0x22, 0x33, 0x44), edited.copyOfRange(edited.size - 4, edited.size))
        assertTrue("editStream requested ${source.maxRequested} bytes at once", source.maxRequested <= 64 * 1024)

        val counting = CountingInputStream(ByteArrayInputStream(edited))
        val fields = TagEditor.readStream(counting)
        assertTrue(TagEditor.verifyFields(fields, "New", "Artist", "Album", "", false))
        assertTrue("readStream read ${counting.count} of ${edited.size} bytes", counting.count < 4096)
    }

    @Test
    fun streamReadAndEdit_handleSizeZeroMoovAnd64BitBoxes() {
        val ftyp = ftypBox()
        val payload = m4aPayload
        val mdat64 = byteArrayOf(0, 0, 0, 1) + "mdat".toByteArray(Charsets.ISO_8859_1) +
            be32(0) + be32(16 + payload.size) + payload
        val moovWithSize = moovWith(ilstText("\u00A9nam", "Old Title"))
        val moovContent = moovWithSize.copyOfRange(8, moovWithSize.size)
        val zeroMoov = byteArrayOf(0, 0, 0, 0) + "moov".toByteArray(Charsets.ISO_8859_1) + moovContent
        val zeroFile = ftyp + box("mdat", payload) + zeroMoov
        assertEquals("Old Title", TagEditor.read(zeroFile)!!.title)
        assertEquals(TagEditor.read(zeroFile), readStreamFields(zeroFile))
        val zeroEdited = editStreamBytes(zeroFile, "New Title", "Artist", "Album", "", CoverChange.Keep)
        assertTrue(TagEditor.verify(zeroEdited, "New Title", "Artist", "Album", "", false))
        assertTrue(containsText(zeroEdited, "mdat"))
        assertTrue(indexOfBytes(zeroEdited, payload) != null)

        val sixtyFourFile = ftyp + mdat64 + moovWith(ilstText("\u00A9nam", "Old Title"))
        assertEquals(TagEditor.read(sixtyFourFile), readStreamFields(sixtyFourFile))
        val sixtyFourEdited = editStreamBytes(sixtyFourFile, "New", "Artist", "Album", "", CoverChange.Keep)
        assertTrue(TagEditor.verify(sixtyFourEdited, "New", "Artist", "Album", "", false))
        assertTrue(indexOfBytes(sixtyFourEdited, mdat64) != null)
    }

    @Test
    fun streamReadAndEdit_handleBareV22AndV24ExtendedHeaderMp3() {
        val bare = mp3Audio
        assertEquals(TagFields(), TagEditor.read(bare))
        assertEquals(TagFields(), readStreamFields(bare))
        val bareEdited = TagEditor.edit(bare, "New", "Artist", "Album", "", CoverChange.Keep)!!
        assertTrue(TagEditor.verify(bareEdited, "New", "Artist", "Album", "", false))
        assertTrue(endsWith(bareEdited, mp3Audio))

        val v22 = id3Tag(2, byteArrayOf(1, 2, 3, 4)) + mp3Audio
        assertEquals(TagFields(), readStreamFields(v22))
        val v22Edited = TagEditor.edit(v22, "Title", "Artist", "Album", "line", CoverChange.Keep)!!
        assertTrue(TagEditor.verify(v22Edited, "Title", "Artist", "Album", "line", false))
        assertEquals(3, v22Edited[3].toInt())
        assertTrue(endsWith(v22Edited, mp3Audio))

        val extendedBody = syncSafe(6) + byteArrayOf(0, 0) +
            textFrame("TIT2", "Old Title", version = 4) +
            textFrame("TPE1", "Old Artist", version = 4) +
            textFrame("TALB", "Old Album", version = 4)
        val v24 = "ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(4, 0, 0x40) +
            syncSafe(extendedBody.size) + extendedBody + mp3Audio
        assertEquals("Old Title", TagEditor.read(v24)!!.title)
        assertEquals(TagEditor.read(v24), readStreamFields(v24))
        val v24Edited = TagEditor.edit(v24, "New", "Artist", "Album", "", CoverChange.Keep)!!
        assertTrue(TagEditor.verify(v24Edited, "New", "Artist", "Album", "", false))
        assertEquals(4, v24Edited[3].toInt())
        assertTrue(endsWith(v24Edited, mp3Audio))
    }

    @Test
    fun streamReadAndEdit_handleLargeFlacPictureAndMp4WithoutMeta() {
        val comments = vorbisComment("v", listOf("TITLE=Old", "ARTIST=A", "ALBUM=B"))
        val bigPicture = ByteArray(1_000_000) { (it % 251).toByte() }
        val flac = "fLaC".toByteArray(Charsets.ISO_8859_1) +
            flacBlock(0, ByteArray(34), last = false) +
            flacBlock(6, bigPicture, last = false) +
            flacBlock(4, comments, last = true) + flacAudio
        val fields = readStreamFields(flac)!!
        assertEquals("Old", fields.title)
        assertTrue(fields.hasCover)
        assertEquals(TagEditor.read(flac), fields)
        val kept = editStreamBytes(flac, "New", "A", "B", "", CoverChange.Keep)
        assertTrue(TagEditor.verify(kept, "New", "A", "B", "", true))
        assertTrue(endsWith(kept, flacAudio))
        val removed = editStreamBytes(kept, "New", "A", "B", "", CoverChange.Remove)
        assertTrue(TagEditor.verify(removed, "New", "A", "B", "", false))
        assertTrue("the picture block should be gone", removed.size < flac.size - 500_000)

        val m4aNoMeta = ftypBox() + box("mdat", m4aPayload) + box("moov", box("mvhd", ByteArray(32)))
        assertFalse(readStreamFields(m4aNoMeta)!!.hasCover)
        val created = editStreamBytes(m4aNoMeta, "Fresh", "Artist", "Album", "line", CoverChange.Replace(png, "image/png", 10, 20))
        assertTrue(TagEditor.verify(created, "Fresh", "Artist", "Album", "line", true))
        assertTrue(indexOfBytes(created, m4aPayload) != null)
        assertTrue(containsText(created, "hdlr"))
        assertTrue(containsText(created, "mvhd"))
    }

    @Test
    fun streamReadAndEdit_unsupportedOrEmptyInputReturnNullOrFalse() {
        val ogg = "OggS".toByteArray(Charsets.ISO_8859_1) + ByteArray(64)
        assertNull(TagEditor.readStream(ByteArrayInputStream(ogg)))
        assertFalse(TagEditor.editStream(ByteArrayInputStream(ogg), ByteArrayOutputStream(), "T", "A", "B", "", CoverChange.Keep))
        assertNull(TagEditor.readStream(ByteArrayInputStream(ByteArray(0))))
        assertFalse(TagEditor.editStream(ByteArrayInputStream(ByteArray(0)), ByteArrayOutputStream(), "T", "A", "B", "", CoverChange.Keep))
    }

    @Test
    fun verify_detectsWrongValuesAndWrongCoverState() {
        val edited = TagEditor.edit(taggedMp3(), "Title", "Artist", "Album", "Lyrics", CoverChange.Keep)!!
        assertTrue(TagEditor.verify(edited, "Title", "Artist", "Album", "Lyrics", true))
        assertTrue(TagEditor.verify(edited, "  Title  ", "Artist", "Album", "Lyrics", true))
        assertFalse(TagEditor.verify(edited, "Other", "Artist", "Album", "Lyrics", true))
        assertFalse(TagEditor.verify(edited, "Title", "Other", "Album", "Lyrics", true))
        assertFalse(TagEditor.verify(edited, "Title", "Artist", "Other", "Lyrics", true))
        assertFalse(TagEditor.verify(edited, "Title", "Artist", "Album", "Other", true))
        assertFalse(TagEditor.verify(edited, "Title", "Artist", "Album", "Lyrics", false))
    }
}
