package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.artwork.ArtPalette
import dev.moh23rd.glassplayer.artwork.DEFAULT_ART_PALETTE
import dev.moh23rd.glassplayer.lyrics.LyricLine
import dev.moh23rd.glassplayer.lyrics.Lyrics
import dev.moh23rd.glassplayer.player.RepeatMode
import dev.moh23rd.glassplayer.widget.WidgetKind
import dev.moh23rd.glassplayer.widget.WidgetLyricLines
import dev.moh23rd.glassplayer.widget.WidgetSettings
import dev.moh23rd.glassplayer.widget.WidgetSnapshot
import dev.moh23rd.glassplayer.widget.decodeWidgetSettings
import dev.moh23rd.glassplayer.widget.decodeWidgetSnapshot
import dev.moh23rd.glassplayer.widget.encodeWidgetSettings
import dev.moh23rd.glassplayer.widget.encodeWidgetSnapshot
import dev.moh23rd.glassplayer.widget.lyricWidgetLines
import dev.moh23rd.glassplayer.widget.sanitizeWidgetSettings
import dev.moh23rd.glassplayer.widget.toTrack
import dev.moh23rd.glassplayer.widget.widgetColors
import dev.moh23rd.glassplayer.widget.widgetPillCompact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Segment 16 pure logic: widgets, widget settings, snapshot, colours and live lyric lines. */
class WidgetSegment16Test {

    private val redPalette = ArtPalette(
        dominant = 0xFFB3261E.toInt(),
        vibrant = 0xFFE53935.toInt(),
        muted = 0xFF7A3B36.toInt(),
        light = 0xFFFFDAD6.toInt(),
        dark = 0xFF410002.toInt(),
    )

    private fun line(timeMs: Long?, text: String, background: Boolean = false) =
        LyricLine(timeMs = timeMs, text = text, background = background)

    private fun synced(vararg lines: LyricLine) = Lyrics(lines = lines.toList(), synced = true)

    private fun sampleSnapshot() = WidgetSnapshot(
        trackId = 42L,
        uri = "content://media/external/audio/media/42",
        title = "Night Drive",
        artist = "The Glass",
        album = "Reflections",
        folder = "/Music/Reflections",
        fileModifiedSec = 1_700_000_000L,
        isPlaying = true,
        positionMs = 65_000L,
        durationMs = 200_000L,
        repeatMode = RepeatMode.All,
        shuffled = true,
        palette = redPalette,
        lyricCurrent = "City lights go by",
        lyricNext = "Every window hums",
        lyricPlaceholder = "",
    )

    // --- Widget kinds -------------------------------------------------------------

    @Test
    fun `widget kinds list all five widgets in order`() {
        assertEquals(
            listOf(WidgetKind.Bar, WidgetKind.Controls, WidgetKind.Grid, WidgetKind.Pill, WidgetKind.Lyrics),
            WidgetKind.entries,
        )
    }

    @Test
    fun `every widget kind has a label, a size and a description`() {
        for (kind in WidgetKind.entries) {
            assertTrue(kind.label.isNotBlank())
            assertTrue(kind.sizeLabel.isNotBlank())
            assertTrue(kind.description.isNotBlank())
        }
        assertEquals("4 × 1", WidgetKind.Bar.sizeLabel)
        assertEquals("4 × 2", WidgetKind.Controls.sizeLabel)
        assertEquals("2 × 2", WidgetKind.Grid.sizeLabel)
        assertEquals("2 × 1 or 4 × 1", WidgetKind.Pill.sizeLabel)
        assertEquals("Live lyrics", WidgetKind.Lyrics.label)
    }

    // --- Widget settings ----------------------------------------------------------

    @Test
    fun `widget settings default to cover palette and next lyric on`() {
        val settings = WidgetSettings()
        assertTrue(settings.followCoverPalette)
        assertTrue(settings.showNextLyric)
        assertEquals(settings, sanitizeWidgetSettings(settings))
        assertEquals(settings, decodeWidgetSettings(null))
        assertEquals(settings, decodeWidgetSettings(""))
        assertEquals(settings, decodeWidgetSettings("   "))
    }

    @Test
    fun `widget settings encode and decode every combination`() {
        assertEquals("palette=1;next=1", encodeWidgetSettings(WidgetSettings(true, true)))
        assertEquals("palette=0;next=1", encodeWidgetSettings(WidgetSettings(false, true)))
        assertEquals("palette=1;next=0", encodeWidgetSettings(WidgetSettings(true, false)))
        assertEquals("palette=0;next=0", encodeWidgetSettings(WidgetSettings(false, false)))
        for (palette in listOf(true, false)) {
            for (next in listOf(true, false)) {
                val original = WidgetSettings(palette, next)
                assertEquals(original, decodeWidgetSettings(encodeWidgetSettings(original)))
            }
        }
    }

    @Test
    fun `widget settings decode accepts true and false spellings`() {
        assertEquals(WidgetSettings(false, true), decodeWidgetSettings("palette=false;next=true"))
        assertEquals(WidgetSettings(true, false), decodeWidgetSettings("palette=1;next=0"))
        assertEquals(WidgetSettings(true, true), decodeWidgetSettings(" palette = TRUE ; next = yes "))
    }

    @Test
    fun `widget settings decode keeps the default for missing or bad parts`() {
        assertEquals(WidgetSettings(), decodeWidgetSettings("garbage"))
        assertEquals(WidgetSettings(followCoverPalette = false, showNextLyric = true), decodeWidgetSettings("palette=0"))
        assertEquals(WidgetSettings(followCoverPalette = true, showNextLyric = false), decodeWidgetSettings("next=0"))
        assertEquals(WidgetSettings(followCoverPalette = false, showNextLyric = true), decodeWidgetSettings("palette=0;next=maybe"))
        assertEquals(WidgetSettings(followCoverPalette = true, showNextLyric = false), decodeWidgetSettings("palette=2;next=0"))
    }

    // --- Snapshot -----------------------------------------------------------------

    @Test
    fun `empty snapshot has no track, no cover lookup and zero progress`() {
        val empty = WidgetSnapshot()
        assertFalse(empty.hasTrack)
        assertNull(empty.toTrack())
        assertEquals(0f, empty.progress, 0f)
        assertEquals(WidgetSnapshot(), decodeWidgetSnapshot(null))
        assertEquals(WidgetSnapshot(), decodeWidgetSnapshot(""))
    }

    @Test
    fun `snapshot has track only with an id and a uri`() {
        assertTrue(sampleSnapshot().hasTrack)
        assertFalse(WidgetSnapshot(trackId = 42L, uri = "").hasTrack)
        assertFalse(WidgetSnapshot(trackId = -1L, uri = "content://x").hasTrack)
        assertFalse(WidgetSnapshot(trackId = 42L, uri = "   ").hasTrack)
    }

    @Test
    fun `snapshot encode and decode round trips every field`() {
        val original = sampleSnapshot()
        val restored = decodeWidgetSnapshot(encodeWidgetSnapshot(original))
        assertEquals(original, restored)
    }

    @Test
    fun `snapshot round trips newlines, equals signs, semicolons and backslashes`() {
        val tricky = WidgetSnapshot(
            trackId = 7L,
            uri = "content://media/external/audio/media/7",
            title = "Song = A;B\\C\nSecond line",
            artist = "Artist\r\nName",
            album = "Album\n\nTwo",
            folder = "/Music/A=B",
            isPlaying = false,
            lyricCurrent = "Line=one;with\\slash",
            lyricNext = "Next\nline",
            lyricPlaceholder = "none=here",
        )
        val restored = decodeWidgetSnapshot(encodeWidgetSnapshot(tricky))
        assertEquals(tricky, restored)
        assertEquals("Song = A;B\\C\nSecond line", restored.title)
        assertEquals("Artist\r\nName", restored.artist)
        assertEquals("Line=one;with\\slash", restored.lyricCurrent)
    }

    @Test
    fun `snapshot round trips every repeat mode and shuffle state`() {
        for (repeat in RepeatMode.entries) {
            for (shuffled in listOf(true, false)) {
                val original = sampleSnapshot().copy(repeatMode = repeat, shuffled = shuffled, isPlaying = !shuffled)
                val restored = decodeWidgetSnapshot(encodeWidgetSnapshot(original))
                assertEquals(repeat, restored.repeatMode)
                assertEquals(shuffled, restored.shuffled)
                assertEquals(original.isPlaying, restored.isPlaying)
            }
        }
    }

    @Test
    fun `snapshot round trips the cover palette`() {
        val restored = decodeWidgetSnapshot(encodeWidgetSnapshot(sampleSnapshot()))
        assertEquals(redPalette, restored.palette)
        assertNull(decodeWidgetSnapshot(encodeWidgetSnapshot(sampleSnapshot().copy(palette = null))).palette)
    }

    @Test
    fun `snapshot decode uses safe defaults for missing or bad values`() {
        val restored = decodeWidgetSnapshot(
            "id=bad\nposition=-50\nduration=oops\nmodified=-9\nrepeat=Sometimes\nplaying=maybe\nshuffled=no\npalette=bad",
        )
        assertEquals(-1L, restored.trackId)
        assertEquals(0L, restored.positionMs)
        assertEquals(0L, restored.durationMs)
        assertEquals(0L, restored.fileModifiedSec)
        assertEquals(RepeatMode.Off, restored.repeatMode)
        assertFalse(restored.isPlaying)
        assertFalse(restored.shuffled)
        assertNull(restored.palette)
        assertFalse(restored.hasTrack)
    }

    @Test
    fun `snapshot decode accepts true and false spellings`() {
        val restored = decodeWidgetSnapshot("id=1\nuri=content://x\nplaying=true\nshuffled=false\nrepeat=One")
        assertTrue(restored.isPlaying)
        assertFalse(restored.shuffled)
        assertEquals(RepeatMode.One, restored.repeatMode)
    }

    @Test
    fun `snapshot progress clamps to zero and one`() {
        assertEquals(0.5f, WidgetSnapshot(positionMs = 50_000L, durationMs = 100_000L).progress, 0f)
        assertEquals(0f, WidgetSnapshot(positionMs = 0L, durationMs = 100_000L).progress, 0f)
        assertEquals(1f, WidgetSnapshot(positionMs = 150_000L, durationMs = 100_000L).progress, 0f)
        assertEquals(0f, WidgetSnapshot(positionMs = 50_000L, durationMs = 0L).progress, 0f)
        assertEquals(0f, WidgetSnapshot(positionMs = 50_000L, durationMs = -1L).progress, 0f)
        assertEquals(0.325f, sampleSnapshot().progress, 0.0001f)
    }

    @Test
    fun `snapshot converts to a track for local cover art`() {
        val track = sampleSnapshot().toTrack()
        assertNotNull(track)
        track!!
        assertEquals(42L, track.id)
        assertEquals("content://media/external/audio/media/42", track.uri)
        assertEquals("Night Drive", track.title)
        assertEquals("The Glass", track.artist)
        assertEquals("Reflections", track.album)
        assertEquals("/Music/Reflections", track.folder)
        assertEquals(1_700_000_000L, track.fileModifiedSec)
        assertEquals(200_000L, track.durationMs)
    }

    @Test
    fun `snapshot track fills unknown title and artist and clamps time`() {
        val track = WidgetSnapshot(
            trackId = 9L,
            uri = "content://x",
            title = "  ",
            artist = "",
            durationMs = -10L,
            fileModifiedSec = -5L,
        ).toTrack()
        assertNotNull(track)
        assertEquals("Unknown title", track!!.title)
        assertEquals("Unknown artist", track.artist)
        assertEquals(0L, track.durationMs)
        assertEquals(0L, track.fileModifiedSec)
    }

    @Test
    fun `snapshot equality ignores nothing so unchanged saves can be skipped`() {
        val a = sampleSnapshot()
        val b = sampleSnapshot()
        assertEquals(a, b)
        assertNotEquals(a, a.copy(positionMs = a.positionMs + 1))
        assertNotEquals(a, a.copy(isPlaying = false))
        assertNotEquals(a, a.copy(lyricNext = "Another line"))
    }

    // --- Widget colours -----------------------------------------------------------

    @Test
    fun `widget colours follow the cover palette when enabled`() {
        val cover = widgetColors(redPalette, followCoverPalette = true)
        val fallback = widgetColors(null, followCoverPalette = true)
        val off = widgetColors(redPalette, followCoverPalette = false)
        assertNotEquals(cover.background, fallback.background)
        assertNotEquals(cover.accent, fallback.accent)
        assertNotEquals(cover.background, off.background)
        assertEquals(fallback, off)
        assertEquals(widgetColors(DEFAULT_ART_PALETTE, followCoverPalette = true), fallback)
    }

    @Test
    fun `widget colours have white main text, a readable muted text and a dark on-accent`() {
        for (palette in listOf(null, redPalette, DEFAULT_ART_PALETTE)) {
            for (follow in listOf(true, false)) {
                val colors = widgetColors(palette, follow)
                assertEquals(0xFFFFFFFF.toInt(), colors.onBackground)
                assertNotEquals(colors.onBackground, colors.onBackgroundMuted)
                assertNotEquals(colors.background, colors.surface)
                assertNotEquals(colors.background, colors.accent)
                assertNotEquals(colors.background, colors.track)
                assertNotEquals(colors.onAccent, colors.accent)
                assertTrue("background should be dark", ((colors.background shr 16) and 0xFF) < 128)
                assertTrue("on-accent should be darker than the accent", ((colors.onAccent shr 16) and 0xFF) < 128)
            }
        }
    }

    @Test
    fun `widget colours are deterministic`() {
        assertEquals(widgetColors(redPalette, true), widgetColors(redPalette, true))
        assertEquals(widgetColors(null, false), widgetColors(redPalette, false))
    }

    // --- Live lyric lines ---------------------------------------------------------

    @Test
    fun `no lyrics gives the no lyrics note`() {
        assertEquals(WidgetLyricLines(placeholder = "No lyrics for this song"), lyricWidgetLines(null, 0L))
        assertEquals(
            WidgetLyricLines(placeholder = "No lyrics for this song"),
            lyricWidgetLines(Lyrics(lines = emptyList(), synced = false), 5_000L),
        )
    }

    @Test
    fun `plain lyrics are not synced and get the not synced note`() {
        val plain = Lyrics(lines = listOf(line(null, "First line"), line(null, "Second line")), synced = false)
        assertEquals(
            WidgetLyricLines(placeholder = "Lyrics are not synced"),
            lyricWidgetLines(plain, 1_000L),
        )
        val noTimes = Lyrics(lines = listOf(line(null, "First line")), synced = true)
        assertEquals(
            WidgetLyricLines(placeholder = "Lyrics are not synced"),
            lyricWidgetLines(noTimes, 1_000L),
        )
        val blankTimed = synced(line(0L, "   "))
        assertEquals(
            WidgetLyricLines(placeholder = "Lyrics are not synced"),
            lyricWidgetLines(blankTimed, 1_000L),
        )
    }

    @Test
    fun `before the first lyric line shows a music note and the first line next`() {
        val lyrics = synced(line(5_000L, "First line"), line(10_000L, "Second line"))
        assertEquals(
            WidgetLyricLines(current = "♪", next = "First line"),
            lyricWidgetLines(lyrics, 0L),
        )
        assertEquals(
            WidgetLyricLines(current = "♪", next = "First line"),
            lyricWidgetLines(lyrics, 4_999L),
        )
        assertEquals(
            WidgetLyricLines(current = "♪", next = ""),
            lyricWidgetLines(lyrics, 0L, showNext = false),
        )
    }

    @Test
    fun `at a line time shows that line and the next one`() {
        val lyrics = synced(line(5_000L, "First line"), line(10_000L, "Second line"), line(15_000L, "Third line"))
        assertEquals(
            WidgetLyricLines(current = "First line", next = "Second line"),
            lyricWidgetLines(lyrics, 5_000L),
        )
        assertEquals(
            WidgetLyricLines(current = "First line", next = "Second line"),
            lyricWidgetLines(lyrics, 9_999L),
        )
        assertEquals(
            WidgetLyricLines(current = "Second line", next = "Third line"),
            lyricWidgetLines(lyrics, 12_000L),
        )
    }

    @Test
    fun `on the last line the next line is empty`() {
        val lyrics = synced(line(5_000L, "First line"), line(10_000L, "Last line"))
        assertEquals(
            WidgetLyricLines(current = "Last line", next = ""),
            lyricWidgetLines(lyrics, 10_000L),
        )
        assertEquals(
            WidgetLyricLines(current = "Last line", next = ""),
            lyricWidgetLines(lyrics, 60_000L),
        )
    }

    @Test
    fun `with next line off only the current line shows`() {
        val lyrics = synced(line(5_000L, "First line"), line(10_000L, "Second line"))
        val shown = lyricWidgetLines(lyrics, 6_000L, showNext = false)
        assertEquals("First line", shown.current)
        assertEquals("", shown.next)
        assertEquals("", shown.placeholder)
    }

    @Test
    fun `background vocal lines are skipped when main lines exist`() {
        val lyrics = synced(
            line(0L, "Main one"),
            line(2_000L, "(ooh)", background = true),
            line(4_000L, "Main two"),
        )
        assertEquals(
            WidgetLyricLines(current = "Main one", next = "Main two"),
            lyricWidgetLines(lyrics, 3_000L),
        )
        assertEquals(
            WidgetLyricLines(current = "Main one", next = "Main two"),
            lyricWidgetLines(lyrics, 0L),
        )
    }

    @Test
    fun `background-only lyrics still show their lines`() {
        val lyrics = synced(line(0L, "(ooh)", background = true), line(3_000L, "(aah)", background = true))
        assertEquals(
            WidgetLyricLines(current = "(ooh)", next = "(aah)"),
            lyricWidgetLines(lyrics, 1_000L),
        )
    }

    @Test
    fun `blank timed lines are skipped and negative positions are clamped`() {
        val lyrics = synced(line(0L, "  "), line(2_000L, " Real line "), line(4_000L, "Next line"))
        assertEquals(
            WidgetLyricLines(current = "♪", next = "Real line"),
            lyricWidgetLines(lyrics, -500L),
        )
        assertEquals(
            WidgetLyricLines(current = "Real line", next = "Next line"),
            lyricWidgetLines(lyrics, 3_000L),
        )
    }

    // --- Pill sizes ---------------------------------------------------------------

    @Test
    fun `pill is compact on narrow widgets and wide from 220dp`() {
        assertTrue(widgetPillCompact(120f))
        assertTrue(widgetPillCompact(219.9f))
        assertFalse(widgetPillCompact(220f))
        assertFalse(widgetPillCompact(250f))
        assertFalse(widgetPillCompact(320f))
    }
}
