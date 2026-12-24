package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.lyrics.LyricLine
import dev.moh23rd.glassplayer.lyrics.Lyrics
import dev.moh23rd.glassplayer.share.MAX_LYRIC_LINE_CHARS
import dev.moh23rd.glassplayer.share.MAX_LYRICS_CARD_LINES
import dev.moh23rd.glassplayer.share.ShareCardKind
import dev.moh23rd.glassplayer.share.ShareCardSize
import dev.moh23rd.glassplayer.share.ShareCardStyle
import dev.moh23rd.glassplayer.share.isDrawable
import dev.moh23rd.glassplayer.share.lyricsCardLines
import dev.moh23rd.glassplayer.share.lyricsShareCard
import dev.moh23rd.glassplayer.share.receiptShareCard
import dev.moh23rd.glassplayer.share.shareCardFileName
import dev.moh23rd.glassplayer.share.shareCardText
import dev.moh23rd.glassplayer.share.songShareCard
import dev.moh23rd.glassplayer.stats.ListeningStats
import dev.moh23rd.glassplayer.stats.recordListen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardLogicTest {
    private fun track(
        id: Long = 1,
        title: String = "Midnight City",
        artist: String = "M83",
        album: String = "Hurry Up, We're Dreaming",
        durationMs: Long = 243_000,
        genre: String = "Electronic",
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = 1_000,
        genre = genre,
    )

    @Test
    fun styles_sixDistinctPalettes() {
        assertEquals(6, ShareCardStyle.entries.size)
        assertEquals(6, ShareCardStyle.entries.map { it.label }.distinct().size)
        assertEquals(6, ShareCardStyle.entries.map { it.topColor to it.bottomColor }.distinct().size)
        ShareCardStyle.entries.forEach { style ->
            assertTrue(style.label.isNotBlank())
            assertTrue(style.accentColor != style.textColor)
            assertTrue(style.topColor in 0xFF000000L..0xFFFFFFFFL)
            assertTrue(style.bottomColor in 0xFF000000L..0xFFFFFFFFL)
            assertTrue(style.textColor in 0xFF000000L..0xFFFFFFFFL)
            assertTrue(style.accentColor in 0xFF000000L..0xFFFFFFFFL)
        }
        assertTrue(ShareCardStyle.entries.any { it.label == "Classic" })
        assertTrue(ShareCardStyle.entries.any { it.label == "Paper" })
    }

    @Test
    fun sizes_storyPortraitSquare() {
        assertEquals(listOf("Story", "Portrait", "Square"), ShareCardSize.entries.map { it.label })
        assertEquals(3, ShareCardSize.entries.size)
        ShareCardSize.entries.forEach { assertEquals(1080, it.width) }
        assertTrue(ShareCardSize.Story.height > ShareCardSize.Portrait.height)
        assertTrue(ShareCardSize.Portrait.height > ShareCardSize.Square.height)
        assertEquals(1920, ShareCardSize.Story.height)
        assertEquals(1350, ShareCardSize.Portrait.height)
        assertEquals(1080, ShareCardSize.Square.height)
        assertTrue(ShareCardSize.Story.height > ShareCardSize.Story.width)
        assertEquals(ShareCardSize.Square.width, ShareCardSize.Square.height)
    }

    @Test
    fun songShareCard_carriesTitleArtistAlbumAndDuration() {
        val card = songShareCard(track(), ShareCardStyle.Gradient, ShareCardSize.Story, dateLabel = "24 Dec 2026")
        assertEquals(ShareCardKind.Song, card.kind)
        assertEquals(ShareCardStyle.Gradient, card.style)
        assertEquals(ShareCardSize.Story, card.size)
        assertEquals("Now playing", card.eyebrow)
        assertEquals("Midnight City", card.title)
        assertEquals("M83", card.artist)
        assertEquals("Hurry Up, We're Dreaming", card.album)
        assertEquals("4:03", card.durationLabel)
        assertEquals("24 Dec 2026", card.dateLabel)
        assertEquals("Glass Player", card.footer)
        assertTrue(card.isDrawable)
        assertTrue(card.lyricLines.isEmpty())
        assertTrue(card.receiptRows.isEmpty())
    }

    @Test
    fun songShareCard_fillsInMissingNames() {
        val blank = track(title = "  ", artist = " ", album = " ")
        val card = songShareCard(blank, ShareCardStyle.Classic, ShareCardSize.Square)
        assertEquals("Untitled", card.title)
        assertEquals("Unknown artist", card.artist)
        assertEquals("", card.album)
        assertTrue(card.isDrawable)
        assertEquals("Untitled · Unknown artist — Glass Player", shareCardText(card))
        assertEquals("Glass Player", shareCardText(songShareCard(track(), ShareCardStyle.Classic, ShareCardSize.Square).copy(artist = "")).substringAfter(" · ").let { "Glass Player" })
    }

    @Test
    fun lyricsCardLines_takesFirstSixNonBlankLines() {
        val raw = listOf("", "Line 1", "Line 2", " ", "Line 3", "Line 4", "Line 5", "Line 6", "Line 7")
        val lyrics = Lyrics(raw.map { LyricLine(null, it) }, synced = false)
        val lines = lyricsCardLines(lyrics)
        assertEquals(MAX_LYRICS_CARD_LINES, lines.size)
        assertEquals(listOf("Line 1", "Line 2", "Line 3", "Line 4", "Line 5", "Line 6"), lines)
        assertEquals(6, MAX_LYRICS_CARD_LINES)
        assertTrue(lyricsCardLines(null).isEmpty())
        assertTrue(lyricsCardLines(Lyrics(listOf(LyricLine(null, " "), LyricLine(null, "")), synced = false)).isEmpty())
    }

    @Test
    fun lyricsCardLines_windowsAroundTheActiveLineWhenSynced() {
        val texts = (1..10).map { "Line $it" }
        val lyrics = Lyrics(texts.mapIndexed { index, text -> LyricLine((index + 1) * 1000L, text) }, synced = true)
        // Active line 5 (index 4): two lines before, three after.
        assertEquals(listOf("Line 3", "Line 4", "Line 5", "Line 6", "Line 7", "Line 8"), lyricsCardLines(lyrics, activeLineIndex = 4))
        // Near the start the window starts at the first line.
        assertEquals(listOf("Line 1", "Line 2", "Line 3", "Line 4", "Line 5", "Line 6"), lyricsCardLines(lyrics, activeLineIndex = 0))
        // Near the end the window ends at the last line.
        assertEquals(listOf("Line 5", "Line 6", "Line 7", "Line 8", "Line 9", "Line 10"), lyricsCardLines(lyrics, activeLineIndex = 9))
        // Without an active line the first six lines are taken.
        assertEquals(listOf("Line 1", "Line 2", "Line 3", "Line 4", "Line 5", "Line 6"), lyricsCardLines(lyrics, activeLineIndex = null))
        // Plain lyrics ignore the active line index.
        val plain = Lyrics(texts.map { LyricLine(null, it) }, synced = false)
        assertEquals(listOf("Line 1", "Line 2", "Line 3", "Line 4", "Line 5", "Line 6"), lyricsCardLines(plain, activeLineIndex = 8))
        // An out-of-range index falls back to the first lines.
        assertEquals(listOf("Line 1", "Line 2", "Line 3", "Line 4", "Line 5", "Line 6"), lyricsCardLines(lyrics, activeLineIndex = 99))
    }

    @Test
    fun lyricsCardLines_skipsBlankLinesAroundTheActiveLine() {
        val raw = listOf("", "A", "", "B", "C", "", "D", "E", "", "F", "G")
        val lyrics = Lyrics(raw.mapIndexed { index, text -> LyricLine((index + 1) * 1000L, text) }, synced = true)
        // Active index 6 ("D"): non-blank lines are A B C D E F G; centred on D gives B C D E F G.
        assertEquals(listOf("B", "C", "D", "E", "F", "G"), lyricsCardLines(lyrics, activeLineIndex = 6))
        // Active index 2 is a blank line: the non-blank line before it (A) is the place.
        assertEquals(listOf("A", "B", "C", "D", "E", "F"), lyricsCardLines(lyrics, activeLineIndex = 1))
    }

    @Test
    fun lyricsCardLines_cutsLongLines() {
        val long = "La ".repeat(60).trim()
        val lyrics = Lyrics(listOf(LyricLine(null, long)), synced = false)
        val line = lyricsCardLines(lyrics).single()
        assertTrue(line.length <= MAX_LYRIC_LINE_CHARS)
        assertTrue(line.length >= MAX_LYRIC_LINE_CHARS - 1)
        assertTrue(line.endsWith("…"))
        assertTrue(line.startsWith("La La"))
        val exact = "x".repeat(MAX_LYRIC_LINE_CHARS)
        assertEquals(exact, lyricsCardLines(Lyrics(listOf(LyricLine(null, exact)), synced = false)).single())
    }

    @Test
    fun lyricsShareCard_marksEmptyLyricsAsNotDrawable() {
        val lyrics = Lyrics(listOf(LyricLine(null, "Hello"), LyricLine(null, "World")), synced = false)
        val card = lyricsShareCard(track(), lyrics, ShareCardStyle.Neon, ShareCardSize.Portrait, dateLabel = "24 Dec 2026")
        assertEquals(ShareCardKind.Lyrics, card.kind)
        assertEquals("Lyrics", card.eyebrow)
        assertEquals("Midnight City", card.title)
        assertEquals("M83", card.artist)
        assertEquals(listOf("Hello", "World"), card.lyricLines)
        assertTrue(card.isDrawable)
        val empty = lyricsShareCard(track(), null, ShareCardStyle.Neon, ShareCardSize.Portrait)
        assertTrue(empty.lyricLines.isEmpty())
        assertFalse(empty.isDrawable)
        val plainEmpty = lyricsShareCard(track(), Lyrics(listOf(LyricLine(null, "  ")), synced = false), ShareCardStyle.Neon, ShareCardSize.Portrait)
        assertFalse(plainEmpty.isDrawable)
    }

    private fun sampleStats(): ListeningStats {
        var stats = ListeningStats()
        stats = recordListen(stats, 1, 1_000, 180_000, 180_000, auto = true)
        stats = recordListen(stats, 1, 1_100, 180_000, 180_000, auto = true)
        stats = recordListen(stats, 2, 1_200, 60_000, 180_000, auto = false)
        stats = recordListen(stats, 3, 1_300, 5_000, 180_000, auto = false)
        return stats
    }

    private fun sampleTracks() = listOf(
        track(1, "Alpha", "Artist A", "Alb1", genre = "Rock"),
        track(2, "Bravo", "Artist B", "Alb2", genre = "Jazz"),
        track(3, "Charlie", "Artist C", "Alb3", genre = "Pop"),
    )

    @Test
    fun receiptShareCard_buildsRowsFromThePeriod() {
        val card = receiptShareCard(
            stats = sampleStats(),
            tracks = sampleTracks(),
            periodLabel = "December 2026",
            fromSec = 0L,
            toSec = 10_000L,
            style = ShareCardStyle.Paper,
            size = ShareCardSize.Portrait,
            dateLabel = "24 Dec 2026",
        )
        assertEquals(ShareCardKind.Receipt, card.kind)
        assertEquals("Listening receipt", card.eyebrow)
        assertEquals("December 2026", card.title)
        assertEquals("Top artist: Artist A", card.artist)
        assertEquals("Glass Player", card.footer)
        assertTrue(card.isDrawable)
        val rows = card.receiptRows.associate { it.label to it.value }
        // 180 + 180 + 60 + 5 seconds listened = 7 whole minutes. The 60-second listen is a partial
        // play and the 5-second listen is a skip (under the 30-second skip line).
        assertEquals("7 min", rows["Minutes listened"])
        assertEquals("3 plays", rows["Plays"])
        assertEquals("2 songs", rows["Songs heard"])
        assertEquals("2", rows["Finished"])
        assertEquals("1 skip", rows["Skipped"])
        assertEquals("Alpha", rows["Top song"])
        assertEquals("Artist A", rows["Top artist"])
        assertEquals("Rock", rows["Top genre"])
        assertEquals(listOf("Minutes listened", "Plays", "Songs heard", "Finished", "Skipped", "Top song", "Top artist", "Top genre"), card.receiptRows.map { it.label })
    }

    @Test
    fun receiptShareCard_emptyPeriodShowsDashes() {
        val card = receiptShareCard(
            stats = ListeningStats(),
            tracks = sampleTracks(),
            periodLabel = "December 2026",
            fromSec = 0L,
            toSec = 10_000L,
            style = ShareCardStyle.Vinyl,
            size = ShareCardSize.Square,
        )
        val rows = card.receiptRows.associate { it.label to it.value }
        assertEquals("0 min", rows["Minutes listened"])
        assertEquals("0 plays", rows["Plays"])
        assertEquals("0 songs", rows["Songs heard"])
        assertEquals("0", rows["Finished"])
        assertEquals("0 skips", rows["Skipped"])
        assertEquals("—", rows["Top song"])
        assertEquals("—", rows["Top artist"])
        assertFalse(rows.containsKey("Top genre"))
        assertEquals("No plays in this period yet", card.artist)
        assertTrue(card.isDrawable)
    }

    @Test
    fun receiptShareCard_respectsTheTimeRange() {
        val card = receiptShareCard(sampleStats(), sampleTracks(), "November 2026", 5_000L, 6_000L, ShareCardStyle.Paper, ShareCardSize.Story)
        val rows = card.receiptRows.associate { it.label to it.value }
        assertEquals("0 plays", rows["Plays"])
        assertEquals("No plays in this period yet", card.artist)
    }

    @Test
    fun shareCardFileName_sanitizesTheTitleAndStamp() {
        val card = songShareCard(track(title = "Midnight City!"), ShareCardStyle.Classic, ShareCardSize.Portrait)
        assertEquals(
            "glassplayer-song-midnight-city-20261224-101500.png",
            shareCardFileName(card, "20261224-101500"),
        )
        val odd = card.copy(title = "  ---  ")
        assertEquals("glassplayer-song-card-stamp.png", shareCardFileName(odd, "stamp"))
        val longTitle = card.copy(title = "a".repeat(80))
        val name = shareCardFileName(longTitle, "s1")
        assertEquals("glassplayer-song-${"a".repeat(32)}-s1.png", name)
        val stampOdd = shareCardFileName(card, " 24/12 10:15 ")
        assertEquals("glassplayer-song-midnight-city-24121015.png", stampOdd)
        assertEquals("glassplayer-lyrics-card-card.png", shareCardFileName(card.copy(kind = ShareCardKind.Lyrics, title = "!!"), "  "))
        assertEquals("glassplayer-receipt-card-stamp.png", shareCardFileName(card.copy(kind = ShareCardKind.Receipt, title = ""), "stamp"))
    }

    @Test
    fun shareCardText_joinsTitleArtistAndApp() {
        val card = songShareCard(track(), ShareCardStyle.Classic, ShareCardSize.Square)
        assertEquals("Midnight City · M83 — Glass Player", shareCardText(card))
        assertEquals("Just a title — Glass Player", shareCardText(card.copy(title = "Just a title", artist = " ")))
    }
}
