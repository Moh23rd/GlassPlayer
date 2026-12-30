package app.phonokeep.player

import app.phonokeep.player.library.FileTagValues
import app.phonokeep.player.library.TagFileSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/** One-pass reading of the tempo and ReplayGain tags from a single file open. */
class TagFileSourceTest {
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

    private fun id3TxxxFrame(description: String, value: String, version: Int = 3): ByteArray =
        id3Frame(
            "TXXX",
            byteArrayOf(3) + description.toByteArray(Charsets.UTF_8) + byteArrayOf(0) +
                value.toByteArray(Charsets.UTF_8),
            version,
        )

    private fun id3Tag(version: Int, frames: ByteArray): ByteArray =
        "ID3".toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf(version.toByte(), 0, 0) + syncSafe(frames.size) + frames

    private fun box(type: String, content: ByteArray): ByteArray =
        be32(8 + content.size) + type.toByteArray(Charsets.ISO_8859_1) + content

    private fun freeform(name: String, value: String): ByteArray {
        val mean = box("mean", ByteArray(4) + "com.apple.iTunes".toByteArray(Charsets.UTF_8))
        val nameAtom = box("name", ByteArray(4) + name.toByteArray(Charsets.UTF_8))
        val data = box("data", ByteArray(8) + value.toByteArray(Charsets.UTF_8))
        return box("----", mean + nameAtom + data)
    }

    private fun flacBlock(type: Int, data: ByteArray, last: Boolean): ByteArray = byteArrayOf(
        ((if (last) 0x80 else 0) or (type and 0x7F)).toByte(),
        ((data.size shr 16) and 0xFF).toByte(),
        ((data.size shr 8) and 0xFF).toByte(),
        (data.size and 0xFF).toByte(),
    ) + data

    private fun vorbisBlock(comments: List<String>): ByteArray {
        val vendor = "test".toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        out.write(le32(vendor.size))
        out.write(vendor)
        out.write(le32(comments.size))
        for (comment in comments) {
            val bytes = comment.toByteArray(Charsets.UTF_8)
            out.write(le32(bytes.size))
            out.write(bytes)
        }
        return out.toByteArray()
    }

    /** Reads [file] with a counted opener and returns the values and the open count. */
    private fun read(file: ByteArray): Pair<FileTagValues, Int> {
        var opens = 0
        var closed = false
        val values = TagFileSource.readOnce {
            opens++
            object : ByteArrayInputStream(file) {
                override fun close() {
                    closed = true
                    super.close()
                }
            }
        }!!
        assertTrue("stream must be closed", closed)
        return values to opens
    }

    @Test
    fun id3TempoAndReplayGainAreReadWithOneOpen() {
        val frames = id3TextFrame("TIT2", "Song") +
            id3TextFrame("TBPM", "128") +
            id3TxxxFrame("REPLAYGAIN_TRACK_GAIN", "-6.50 dB") +
            id3TxxxFrame("REPLAYGAIN_ALBUM_GAIN", "-5.00 dB") +
            id3TxxxFrame("REPLAYGAIN_TRACK_PEAK", "0.950") +
            id3TxxxFrame("REPLAYGAIN_ALBUM_PEAK", "0.980")
        val file = id3Tag(3, frames) + ByteArray(64 * 1024) { 0x55 }

        val (values, opens) = read(file)
        assertEquals(1, opens)
        assertEquals(128.0, values.bpm, 0.0001)
        assertEquals(-6.5, values.replayGain.trackGainDb!!, 0.0001)
        assertEquals(-5.0, values.replayGain.albumGainDb!!, 0.0001)
        assertEquals(0.95, values.replayGain.trackPeak!!, 0.0001)
        assertEquals(0.98, values.replayGain.albumPeak!!, 0.0001)
    }

    @Test
    fun id3v24ReplayGainAndTempoAfterLargeCoverAreFound() {
        val cover = ByteArray(2_500_000)
        val frames = id3Frame("APIC", byteArrayOf(0) + "image/jpeg".toByteArray() + byteArrayOf(0, 3, 0) + cover, version = 4) +
            id3TxxxFrame("REPLAYGAIN_TRACK_GAIN", "-3.25 dB", version = 4) +
            id3TextFrame("TBPM", "126.5", version = 4)
        val file = id3Tag(4, frames)

        val (values, opens) = read(file)
        assertEquals(1, opens)
        assertEquals(126.5, values.bpm, 0.0001)
        assertEquals(-3.25, values.replayGain.trackGainDb!!, 0.0001)
        assertNull(values.replayGain.albumGainDb)
    }

    @Test
    fun flacTempoAndReplayGainAreReadWithOneOpen() {
        val bigComment = "LYRICS=" + "x".repeat(2_200_000)
        val comments = listOf(
            bigComment,
            "TITLE=Song",
            "BPM=95",
            "REPLAYGAIN_TRACK_GAIN=-3.20 dB",
            "REPLAYGAIN_ALBUM_GAIN=-2.00 dB",
            "REPLAYGAIN_TRACK_PEAK=0.900",
        )
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) +
            flacBlock(0, ByteArray(34), last = false) +
            flacBlock(4, vorbisBlock(comments), last = true) +
            ByteArray(1024)

        val (values, opens) = read(file)
        assertEquals(1, opens)
        assertEquals(95.0, values.bpm, 0.0001)
        assertEquals(-3.2, values.replayGain.trackGainDb!!, 0.0001)
        assertEquals(-2.0, values.replayGain.albumGainDb!!, 0.0001)
        assertEquals(0.9, values.replayGain.trackPeak!!, 0.0001)
        assertNull(values.replayGain.albumPeak)
    }

    @Test
    fun mp4FreeformAtomsAndTmpoAreReadWithOneOpen() {
        val children = freeform("REPLAYGAIN_TRACK_GAIN", "-7.25 dB") +
            freeform("replaygain_album_gain", "-6.50 dB") +
            freeform("REPLAYGAIN_TRACK_PEAK", "0.977") +
            freeform("REPLAYGAIN_ALBUM_PEAK", "0.988") +
            box("tmpo", box("data", be32(0) + be32(0) + byteArrayOf(0, 132.toByte())))
        val file = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + ByteArray(8)) +
            box("moov", box("udta", box("meta", ByteArray(4) + box("ilst", children)))) +
            box("mdat", ByteArray(32) { 0x33 })

        val (values, opens) = read(file)
        assertEquals(1, opens)
        assertEquals(132.0, values.bpm, 0.0001)
        assertEquals(-7.25, values.replayGain.trackGainDb!!, 0.0001)
        assertEquals(-6.5, values.replayGain.albumGainDb!!, 0.0001)
        assertEquals(0.977, values.replayGain.trackPeak!!, 0.0001)
        assertEquals(0.988, values.replayGain.albumPeak!!, 0.0001)
    }

    @Test
    fun mp4ReplayGainAndTempoAfterLargeCoverAreFound() {
        val cover = box("covr", box("data", be32(13) + be32(0) + ByteArray(8_100_000)))
        val children = cover +
            freeform("REPLAYGAIN_TRACK_GAIN", "-4.00 dB") +
            box("tmpo", box("data", be32(0) + be32(0) + byteArrayOf(0, 120)))
        val file = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + ByteArray(8)) +
            box("moov", box("udta", box("meta", ByteArray(4) + box("ilst", children)))) +
            box("mdat", ByteArray(32))

        val (values, opens) = read(file)
        assertEquals(1, opens)
        assertEquals(120.0, values.bpm, 0.0001)
        assertEquals(-4.0, values.replayGain.trackGainDb!!, 0.0001)
    }

    @Test
    fun quickTimeMetaWithoutVersionBytesKeepsReplayGainAndTempo() {
        val children = freeform("REPLAYGAIN_TRACK_GAIN", "-1.50 dB") +
            box("tmpo", box("data", be32(0) + be32(0) + byteArrayOf(0, 100)))
        val meta = box("meta", box("hdlr", ByteArray(24)) + box("ilst", children))
        val file = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + ByteArray(8)) +
            box("moov", box("udta", meta))

        val (values, opens) = read(file)
        assertEquals(1, opens)
        assertEquals(100.0, values.bpm, 0.0001)
        assertEquals(-1.5, values.replayGain.trackGainDb!!, 0.0001)
    }

    @Test
    fun id3FrameWithBadNameDoesNotStopReplayGainRead() {
        val frames = id3Frame("junk", ByteArray(8)) +
            id3TxxxFrame("REPLAYGAIN_ALBUM_GAIN", "-2.50 dB") +
            id3TextFrame("TBPM", "124")
        val file = id3Tag(3, frames)

        val (values, opens) = read(file)
        assertEquals(1, opens)
        assertEquals(124.0, values.bpm, 0.0001)
        assertEquals(-2.5, values.replayGain.albumGainDb!!, 0.0001)
    }

    @Test
    fun truncatedAndGarbageStreamsGiveEmptyValues() {
        val truncatedId3 = "ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(3, 0, 0) +
            syncSafe(5000) + byteArrayOf(0, 84, 66, 80)
        val brokenMp4 = box("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1)) + be32(10_000_000) +
            "moov".toByteArray(Charsets.ISO_8859_1) + ByteArray(16)

        for (file in listOf(truncatedId3, brokenMp4, ByteArray(3))) {
            val values = TagFileSource.readOnce { ByteArrayInputStream(file) }
            assertEquals(0.0, values!!.bpm, 0.0)
            assertTrue(values.replayGain.isEmpty)
        }
    }

    @Test
    fun failedOpenGivesNullAndUntaggedFilesGiveEmptyValues() {
        assertNull(TagFileSource.readOnce { null })
        assertNull(TagFileSource.readOnce { throw IOException("no file") })

        val empty = TagFileSource.readFromStream(ByteArrayInputStream(ByteArray(0)))
        assertEquals(0.0, empty.bpm, 0.0)
        assertTrue(empty.replayGain.isEmpty)

        val noTags = TagFileSource.readFromStream(
            ByteArrayInputStream(id3Tag(3, id3TextFrame("TIT2", "Song"))),
        )
        assertEquals(0.0, noTags.bpm, 0.0)
        assertTrue(noTags.replayGain.isEmpty)
    }
}
