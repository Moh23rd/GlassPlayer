package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.playlist.ImportQuery
import dev.moh23rd.glassplayer.playlist.MatchStatus
import dev.moh23rd.glassplayer.playlist.encodeM3u
import dev.moh23rd.glassplayer.playlist.fileNameStem
import dev.moh23rd.glassplayer.playlist.importSummary
import dev.moh23rd.glassplayer.playlist.m3uPlaylistName
import dev.moh23rd.glassplayer.playlist.matchImport
import dev.moh23rd.glassplayer.playlist.parseArtistTitleList
import dev.moh23rd.glassplayer.playlist.parseCsv
import dev.moh23rd.glassplayer.playlist.parseExportifyCsv
import dev.moh23rd.glassplayer.playlist.parseM3u
import dev.moh23rd.glassplayer.playlist.resolveImport
import dev.moh23rd.glassplayer.playlist.splitArtistTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistImportTest {
    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        folder: String = "",
        durationMs: Long = 180_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = 1_000L,
        folder = folder,
    )

    private val library = listOf(
        track(1, "Blue Moon", artist = "The Wolves", folder = "Music/Night"),
        track(2, "Sunrise", artist = "The Wolves", folder = "Music/Night"),
        track(3, "Moon River", artist = "Jazz Trio", folder = "Music/Jazz"),
        track(4, "Blue Moon", artist = "Adele", folder = "Music/Adele"),
        track(5, "Quiet Storm", artist = "Adele", folder = "Music/Adele"),
    )

    // --- Text helpers -------------------------------------------------------------

    @Test
    fun splitArtistTitle_handlesDashesTabsAndPlainTitles() {
        assertEquals("The Wolves" to "Blue Moon", splitArtistTitle("The Wolves - Blue Moon"))
        assertEquals("Björk" to "Jóga", splitArtistTitle("  Björk – Jóga "))
        assertEquals("Jazz Trio" to "Moon River", splitArtistTitle("Jazz Trio — Moon River"))
        assertEquals("Adele" to "Hello", splitArtistTitle("Adele\tHello"))
        assertEquals("Artist" to "Song - Live", splitArtistTitle("Artist - Song - Live"))
        assertEquals("" to "Just a title", splitArtistTitle("Just a title"))
        assertEquals("" to "", splitArtistTitle("   "))
    }

    @Test
    fun fileNameStem_stripsFoldersExtensionsAndTrackNumbers() {
        assertEquals("Sunrise", fileNameStem("Music/Alpha/01 - Sunrise.mp3"))
        assertEquals("Blue Moon", fileNameStem("Music/Alpha/02. Blue Moon.flac"))
        assertEquals("Jóga", fileNameStem("Music/Björk/03%20-%20J%C3%B3ga.m4a"))
        assertEquals("Rock & Roll", fileNameStem("C:\\Music\\Rock+Roll\\Rock & Roll.mp3"))
        assertEquals("No Extension", fileNameStem("/storage/emulated/0/Music/No Extension"))
        assertEquals("100% Love", fileNameStem("Music/100% Love.mp3"))
        assertEquals("song", fileNameStem("song.mp3?x=1"))
        assertEquals("", fileNameStem(""))
    }

    // --- M3U ------------------------------------------------------------------------

    @Test
    fun m3uPlaylistName_readsThePlaylistLineOnly() {
        assertEquals("Road Trip", m3uPlaylistName("#EXTM3U\n#PLAYLIST:Road Trip\n#EXTINF:1,A - B\nx.mp3\n"))
        assertEquals("Road Trip", m3uPlaylistName("\uFEFF#EXTM3U\r\n#PLAYLIST:Road Trip\r\nx.mp3"))
        assertNull(m3uPlaylistName("#EXTM3U\n#EXTINF:1,A - B\nx.mp3\n"))
        assertNull(m3uPlaylistName("#PLAYLIST:   \n"))
        assertNull(m3uPlaylistName(null))
        assertNull(m3uPlaylistName("x.mp3\n#PLAYLIST:Late\n"))
    }

    @Test
    fun parseM3u_readsExtinfLocationsAndPlainFileNames() {
        val text = "\uFEFF#EXTM3U\r\n" +
            "#PLAYLIST:My Mix\r\n" +
            "#EXTINF:201,The Wolves - Blue Moon\r\n" +
            "/storage/emulated/0/Music/Night/01 - Blue Moon.mp3\r\n" +
            "#EXTINF:245,Sunrise\r\n" +
            "Music\\Night\\02 - Sunrise.flac\r\n" +
            "# a comment\r\n" +
            "Music/Jazz/03. Moon River.ogg\r\n" +
            "\r\n" +
            "#EXTINF:-5,Jazz Trio - Broken Length\r\n" +
            "content://media/external/audio/media/9\r\n"
        val queries = parseM3u(text)
        assertEquals(4, queries.size)
        assertEquals(ImportQuery("The Wolves", "Blue Moon", "/storage/emulated/0/Music/Night/01 - Blue Moon.mp3", 201), queries[0])
        assertEquals(ImportQuery("", "Sunrise", "Music\\Night\\02 - Sunrise.flac", 245), queries[1])
        assertEquals(ImportQuery("", "Moon River", "Music/Jazz/03. Moon River.ogg", 0), queries[2])
        assertEquals(ImportQuery("Jazz Trio", "Broken Length", "content://media/external/audio/media/9", 0), queries[3])
    }

    @Test
    fun parseM3u_ignoresEmptyAndUsesFileNameWhenExtinfIsBlank() {
        assertTrue(parseM3u("").isEmpty())
        assertTrue(parseM3u("#EXTM3U\n#PLAYLIST:Empty\n").isEmpty())
        val queries = parseM3u("#EXTINF:90,\nMusic/01 - No Tags.mp3\n")
        assertEquals(ImportQuery("", "No Tags", "Music/01 - No Tags.mp3", 90), queries.single())
    }

    @Test
    fun encodeM3u_writesHeaderNameExtinfAndLocations() {
        val tracks = listOf(
            track(1, "Blue Moon", artist = "The Wolves", durationMs = 200_600L),
            track(2, "Solo", artist = ""),
        )
        val text = encodeM3u("Road Trip", tracks)
        val lines = text.trimEnd('\n').lines()
        assertEquals("#EXTM3U", lines[0])
        assertEquals("#PLAYLIST:Road Trip", lines[1])
        assertEquals("#EXTINF:201,The Wolves - Blue Moon", lines[2])
        assertEquals("content://media/external/audio/media/1", lines[3])
        assertEquals("#EXTINF:180,Solo", lines[4])
        assertEquals("content://media/external/audio/media/2", lines[5])
        assertEquals(6, lines.size)

        val custom = encodeM3u("Custom", tracks) { "Music/${it.title}.mp3" }
        assertTrue(custom.contains("#EXTINF:201,The Wolves - Blue Moon\nMusic/Blue Moon.mp3\n"))
        val noName = encodeM3u("  ", emptyList())
        assertEquals("#EXTM3U\n", noName)
    }

    @Test
    fun encodeThenParseM3u_roundTripsSongs() {
        val tracks = library.take(3)
        val text = encodeM3u("Night & Day – Mix", tracks)
        assertEquals("Night & Day – Mix", m3uPlaylistName(text))
        val queries = parseM3u(text)
        assertEquals(3, queries.size)
        assertEquals(listOf("Blue Moon", "Sunrise", "Moon River"), queries.map { it.title })
        assertEquals(listOf("The Wolves", "The Wolves", "Jazz Trio"), queries.map { it.artist })
        assertEquals(tracks.map { it.uri }, queries.map { it.location })
        assertEquals(listOf(180, 180, 180), queries.map { it.durationSec })

        val matches = matchImport(queries, library)
        assertTrue(matches.all { it.status == MatchStatus.Matched })
        assertEquals(listOf(1L, 2L, 3L), resolveImport(matches).map { it.id })
    }

    // --- CSV ---------------------------------------------------------------------------

    @Test
    fun parseCsv_handlesQuotesCommasNewlinesAndLineEnds() {
        val text = "\uFEFFName,Artist,Note\r\n" +
            "\"Blue Moon\",\"The Wolves\",\"slow, soft\"\r\n" +
            "\"Say \"\"Hello\"\"\",Adele,\"line one\nline two\"\r\n" +
            "\r\n" +
            "Plain,No Quotes,\r\n" +
            ",Empty Title,ok"
        val rows = parseCsv(text)
        assertEquals(5, rows.size)
        assertEquals(listOf("Name", "Artist", "Note"), rows[0])
        assertEquals(listOf("Blue Moon", "The Wolves", "slow, soft"), rows[1])
        assertEquals(listOf("Say \"Hello\"", "Adele", "line one\nline two"), rows[2])
        assertEquals(listOf("Plain", "No Quotes", ""), rows[3])
        assertEquals(listOf("", "Empty Title", "ok"), rows[4])
        assertTrue(parseCsv("").isEmpty())
        assertTrue(parseCsv("  \n\n ").isEmpty())
        assertEquals(listOf(listOf("a", "b")), parseCsv("a,b\n"))
    }

    @Test
    fun parseExportifyCsv_readsTheColumnsByName() {
        val csv = "Track URI,Track Name,Artist Name(s),Album Name,Release Date,Duration (ms),Popularity,Added At\n" +
            "spotify:track:1,Blue Moon,\"The Wolves, Guest\",Night Sky,2020-01-01,200600,50,2024-01-01T00:00:00Z\n" +
            "spotify:track:2,Sunrise,The Wolves,Night Sky,2020-01-01,not-a-number,50,2024-01-02T00:00:00Z\n" +
            "spotify:track:3,,Nobody,Unknown,2020-01-01,1000,0,2024-01-03T00:00:00Z\n" +
            "spotify:track:4,Moon River,Jazz Trio,Blue Note,2020-01-01,420000,50,2024-01-04T00:00:00Z\n"
        val result = parseExportifyCsv(csv)
        assertNull(result.error)
        assertEquals(3, result.queries.size)
        assertEquals(ImportQuery("The Wolves", "Blue Moon", durationSec = 200), result.queries[0])
        assertEquals(ImportQuery("The Wolves", "Sunrise", durationSec = 0), result.queries[1])
        assertEquals(ImportQuery("Jazz Trio", "Moon River", durationSec = 420), result.queries[2])
    }

    @Test
    fun parseExportifyCsv_acceptsAnyColumnOrder_andReportsProblems() {
        val shuffled = "Artist Name(s),Duration (ms),Track Name\nAdele,180000,Quiet Storm\n"
        val ok = parseExportifyCsv(shuffled)
        assertNull(ok.error)
        assertEquals(ImportQuery("Adele", "Quiet Storm", durationSec = 180), ok.queries.single())

        val noArtist = parseExportifyCsv("Track Name\nBlue Moon\n")
        assertNull(noArtist.error)
        assertEquals(ImportQuery("", "Blue Moon"), noArtist.queries.single())

        val wrong = parseExportifyCsv("Title,Artist\nBlue Moon,The Wolves\n")
        assertEquals("This CSV has no \"Track Name\" column. Export the playlist from Exportify and try again.", wrong.error)
        assertTrue(wrong.queries.isEmpty())

        assertEquals("The CSV file is empty.", parseExportifyCsv("").error)
        assertEquals("The CSV file is empty.", parseExportifyCsv("\n \n").error)
        assertEquals("The CSV file has no songs in it.", parseExportifyCsv("Track Name,Artist Name(s)\n,\n").error)
    }

    // --- Pasted list ---------------------------------------------------------------------

    @Test
    fun parseArtistTitleList_readsLinesAndSkipsComments() {
        val text = "# My list\n\nThe Wolves - Blue Moon\nJazz Trio – Moon River\n\t\nAdele — Hello\nJust a title\n  \n# comment\n"
        val queries = parseArtistTitleList(text)
        assertEquals(4, queries.size)
        assertEquals(ImportQuery("The Wolves", "Blue Moon"), queries[0])
        assertEquals(ImportQuery("Jazz Trio", "Moon River"), queries[1])
        assertEquals(ImportQuery("Adele", "Hello"), queries[2])
        assertEquals(ImportQuery("", "Just a title"), queries[3])
        assertTrue(parseArtistTitleList("\n# only comments\n").isEmpty())
    }

    // --- Matching ------------------------------------------------------------------------

    @Test
    fun matchImport_prefersTheExactUri() {
        val queries = listOf(
            ImportQuery(artist = "", title = "Something Else", location = "content://media/external/audio/media/5"),
        )
        val match = matchImport(queries, library).single()
        assertEquals(MatchStatus.Matched, match.status)
        assertEquals(5L, match.track?.id)
    }

    @Test
    fun matchImport_matchesByTitleAndArtist_ignoringCaseAndPartialArtist() {
        val queries = listOf(
            ImportQuery("the wolves", "BLUE moon"),
            ImportQuery("The Wolves", "Sunrise"),
            ImportQuery("", "Quiet Storm"),
        )
        val matches = matchImport(queries, library)
        assertEquals(MatchStatus.Matched, matches[0].status)
        assertEquals(1L, matches[0].track?.id)
        assertEquals(2L, matches[1].track?.id)
        assertEquals(5L, matches[2].track?.id)
        assertEquals(emptyList<Track>(), matches[1].candidates)
    }

    @Test
    fun matchImport_marksSameTitleDifferentArtistAsAmbiguous() {
        // "Blue Moon" exists by The Wolves and by Adele, so the Wolves title alone is ambiguous.
        val matches = matchImport(listOf(ImportQuery("", "Blue Moon")), library)
        val match = matches.single()
        assertEquals(MatchStatus.Ambiguous, match.status)
        assertNull(match.track)
        assertEquals(listOf(1L, 4L), match.candidates.map { it.id })

        // A known artist narrows it to one song.
        val known = matchImport(listOf(ImportQuery("Adele", "Blue Moon")), library).single()
        assertEquals(MatchStatus.Matched, known.status)
        assertEquals(4L, known.track?.id)

        // An artist that matches no song with that title is ambiguous too: the listener picks.
        val otherArtist = matchImport(listOf(ImportQuery("Nobody", "Quiet Storm")), library).single()
        assertEquals(MatchStatus.Ambiguous, otherArtist.status)
        assertEquals(listOf(5L), otherArtist.candidates.map { it.id })
    }

    @Test
    fun matchImport_usesTheFolderToBreakTies() {
        val artists = listOf(
            track(10, "Home", artist = "A", folder = "Music/A"),
            track(11, "Home", artist = "A", folder = "Music/Live"),
        )
        val match = matchImport(
            listOf(ImportQuery(artist = "", title = "Home", location = "/storage/emulated/0/Music/Live/05 - Home.mp3")),
            artists,
        ).single()
        assertEquals(MatchStatus.Matched, match.status)
        assertEquals(11L, match.track?.id)

        val noHint = matchImport(
            listOf(ImportQuery(artist = "", title = "Home", location = "/storage/emulated/0/Music/Other/05 - Home.mp3")),
            artists,
        ).single()
        assertEquals(MatchStatus.Ambiguous, noHint.status)
        assertEquals(listOf(10L, 11L), noHint.candidates.map { it.id })
    }

    @Test
    fun matchImport_marksUnknownSongsAndBlankTitlesAsMissing() {
        val matches = matchImport(
            listOf(
                ImportQuery("Adele", "Not In Library"),
                ImportQuery("", ""),
                ImportQuery("", "", location = "Music/Unknown File.mp3"),
                ImportQuery("", "", location = "Music/Unique Name.mp3"),
            ),
            library + track(20, "Unique Name"),
        )
        assertEquals(MatchStatus.Missing, matches[0].status)
        assertEquals(MatchStatus.Missing, matches[1].status)
        assertEquals(MatchStatus.Missing, matches[2].status)
        assertEquals(MatchStatus.Matched, matches[3].status)
        assertEquals(20L, matches[3].track?.id)
        assertTrue(matchImport(emptyList(), library).isEmpty())
    }

    @Test
    fun resolveImport_usesClearMatchesAndChosenCandidates_inOrder() {
        val queries = listOf(
            ImportQuery("The Wolves", "Blue Moon"),
            ImportQuery("", "Blue Moon"),
            ImportQuery("Adele", "Missing Song"),
            ImportQuery("", "Quiet Storm"),
            ImportQuery("Adele", "Blue Moon"),
        )
        val matches = matchImport(queries, library)
        assertEquals(listOf(MatchStatus.Matched, MatchStatus.Ambiguous, MatchStatus.Missing, MatchStatus.Matched, MatchStatus.Matched), matches.map { it.status })

        // Without a choice the ambiguous row is skipped.
        assertEquals(listOf(1L, 5L, 4L), resolveImport(matches).map { it.id })
        // Choosing a candidate adds it where the import list has it.
        assertEquals(listOf(1L, 4L, 5L, 4L), resolveImport(matches, mapOf(1 to 4L)).map { it.id })
        // A choice that is not one of the candidates is ignored.
        assertEquals(listOf(1L, 5L, 4L), resolveImport(matches, mapOf(1 to 999L)).map { it.id })
        // A choice on a non-ambiguous row does nothing extra.
        assertEquals(listOf(1L, 5L, 4L), resolveImport(matches, mapOf(0 to 4L, 2 to 1L)).map { it.id })
        assertTrue(resolveImport(emptyList()).isEmpty())
    }

    @Test
    fun importSummary_countsEachStatus() {
        val matches = matchImport(
            listOf(
                ImportQuery("The Wolves", "Blue Moon"),
                ImportQuery("", "Blue Moon"),
                ImportQuery("Adele", "Missing"),
                ImportQuery("Adele", "Quiet Storm"),
            ),
            library,
        )
        assertEquals("ImportSummary(matched=2, ambiguous=1, missing=1)", importSummary(matches).toString())
        assertEquals("ImportSummary(matched=0, ambiguous=0, missing=0)", importSummary(emptyList()).toString())
    }
}
