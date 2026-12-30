package app.phonokeep.player

import app.phonokeep.player.library.TagFileSource
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class TagBpmStreamTest {
    private fun be32(value: Int) = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte(),
    )

    private fun le32(value: Int) = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte(),
    )

    private fun syncSafe(value: Int) = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    private fun id3Frame(id: String, data: ByteArray, version: Int = 3): ByteArray =
        id.toByteArray(Charsets.ISO_8859_1) +
            (if (version == 4) syncSafe(data.size) else be32(data.size)) +
            byteArrayOf(0, 0) + data

    private fun id3TextFrame(id: String, text: String, version: Int = 3): ByteArray =
        id3Frame(id, byteArrayOf(3) + text.toByteArray(Charsets.UTF_8), version)

    private fun id3Tag(version: Int, frames: ByteArray, flags: Int = 0): ByteArray =
        "ID3".toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf(version.toByte(), 0, flags.toByte()) +
            syncSafe(frames.size) + frames

    private fun box(type: String, content: ByteArray): ByteArray =
        be32(8 + content.size) + type.toByteArray(Charsets.ISO_8859_1) + content

    private fun dataAtom(dataType: Int, payload: ByteArray): ByteArray =
        box("data", be32(dataType) + be32(0) + payload)

    private fun flacBlock(type: Int, data: ByteArray, last: Boolean): ByteArray = byteArrayOf(
        ((if (last) 0x80 else 0) or (type and 0x7F)).toByte(),
        ((data.size shr 16) and 0xFF).toByte(),
        ((data.size shr 8) and 0xFF).toByte(),
        (data.size and 0xFF).toByte(),
    ) + data

    private fun bpm(file: ByteArray): Double =
        TagFileSource.readFromStream(ByteArrayInputStream(file)).bpm

    @Test
    fun id3TbpmAfterCoverLargerThanTwoMegabytesIsFound() {
        val cover = ByteArray(2_500_000)
        val frames = id3Frame("APIC", byteArrayOf(0) + "image/jpeg".toByteArray() + byteArrayOf(0, 3, 0) + cover) +
            id3TextFrame("TIT2", "Song") +
            id3TextFrame("TBPM", "128")
        val tag = id3Tag(3, frames)
        val file = tag + ByteArray(64 * 1024) { 0x55 }
        assertEquals(128.0, bpm(file), 0.0001)
    }

    @Test
    fun id3v24TbpmAndExtendedHeaderAreReadFromStream() {
        val extended = syncSafe(6) + byteArrayOf(0, 0)
        val frames = extended + id3TextFrame("TIT2", "Song", version = 4) +
            id3TextFrame("TBPM", "120.5", version = 4)
        val file = id3Tag(4, frames, flags = 0x40)
        assertEquals(120.5, bpm(file), 0.0001)
    }

    @Test
    fun flacBpmAfterCommentLargerThanTwoMegabytesIsFound() {
        val vendor = "test".toByteArray(Charsets.UTF_8)
        val bigComment = "LYRICS=" + "x".repeat(2_200_000)
        val comments = listOf(bigComment, "TITLE=Song", "BPM=128")
        val out = java.io.ByteArrayOutputStream()
        out.write(le32(vendor.size))
        out.write(vendor)
        out.write(le32(comments.size))
        for (comment in comments) {
            val bytes = comment.toByteArray(Charsets.UTF_8)
            out.write(le32(bytes.size))
            out.write(bytes)
        }
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) +
            flacBlock(0, ByteArray(34), last = false) +
            flacBlock(4, out.toByteArray(), last = true) +
            ByteArray(1024)
        assertEquals(128.0, bpm(file), 0.0001)
    }

    @Test
    fun mp4TmpoAfterCoverInMoovLargerThanEightMegabytesIsFound() {
        val cover = ByteArray(8_100_000)
        val covr = box("covr", dataAtom(13, cover))
        val tmpo = box("tmpo", dataAtom(0, byteArrayOf(0, 132.toByte())))
        val ilst = box("ilst", covr + tmpo)
        val meta = box("meta", ByteArray(4) + box("hdlr", ByteArray(24)) + ilst)
        val moov = box("moov", box("udta", meta))
        val ftyp = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + be32(0) + "M4A mp42".toByteArray(Charsets.ISO_8859_1))
        val file = ftyp + moov + box("mdat", ByteArray(2048))
        assertEquals(132.0, bpm(file), 0.0001)
    }

    @Test
    fun mp4TmpoWithFreeBoxBeforeMoovAnd64BitBoxSizeIsFound() {
        val tmpo = box("tmpo", dataAtom(0, byteArrayOf(0, 128.toByte())))
        val meta = box("meta", ByteArray(4) + box("ilst", tmpo))
        val moovContent = box("udta", meta)
        val moov = byteArrayOf(0, 0, 0, 1) + "moov".toByteArray(Charsets.ISO_8859_1) +
            be32(0) + be32(16 + moovContent.size) + moovContent
        val ftyp = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + be32(0) + "M4A ".toByteArray(Charsets.ISO_8859_1))
        val free = box("free", ByteArray(1024))
        assertEquals(128.0, bpm(ftyp + free + moov), 0.0001)
    }

    @Test
    fun mp4TmpoInsideSizeZeroIlstAndMoovIsFound() {
        val tmpo = box("tmpo", dataAtom(0, byteArrayOf(0, 120)))
        val ilstZero = byteArrayOf(0, 0, 0, 0) + "ilst".toByteArray(Charsets.ISO_8859_1) + tmpo
        val meta = box("meta", ByteArray(4) + ilstZero)
        val moovContent = box("udta", meta)
        val moovZero = byteArrayOf(0, 0, 0, 0) + "moov".toByteArray(Charsets.ISO_8859_1) + moovContent
        val ftyp = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + be32(0) + "M4A ".toByteArray(Charsets.ISO_8859_1))
        assertEquals(120.0, bpm(ftyp + box("mdat", ByteArray(64)) + moovZero), 0.0001)
    }

    @Test
    fun streamsWithoutUsableTempoReturnZero() {
        assertEquals(0.0, bpm(ByteArray(0)), 0.0)
        assertEquals(0.0, bpm("not audio".toByteArray()), 0.0)
        assertEquals(0.0, bpm(id3Tag(3, id3TextFrame("TIT2", "Song"))), 0.0)
        assertEquals(0.0, bpm(id3Tag(3, id3TextFrame("TBPM", "fast"))), 0.0)
        val noTmpo = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1)) +
            box("moov", box("udta", box("meta", ByteArray(4) + box("ilst", ByteArray(0)))))
        assertEquals(0.0, bpm(noTmpo), 0.0)
        assertEquals(0.0, bpm("fLaC".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0x84.toByte(), 0, 0, 2, 0, 0)), 0.0)
    }
}
