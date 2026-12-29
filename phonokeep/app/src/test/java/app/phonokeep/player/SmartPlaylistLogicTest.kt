package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.playlist.SmartPlaylist
import app.phonokeep.player.playlist.SmartRules
import app.phonokeep.player.playlist.SmartSort
import app.phonokeep.player.playlist.decodeSmartPlaylists
import app.phonokeep.player.playlist.deleteSmartPlaylist
import app.phonokeep.player.playlist.encodeSmartPlaylists
import app.phonokeep.player.playlist.matchesSmartRules
import app.phonokeep.player.playlist.newSmartPlaylist
import app.phonokeep.player.playlist.renameSmartPlaylist
import app.phonokeep.player.playlist.sanitizeSmartRules
import app.phonokeep.player.playlist.smartPlaylistTracks
import app.phonokeep.player.playlist.smartRuleSummary
import app.phonokeep.player.playlist.updateSmartRules
import app.phonokeep.player.ui.uiCountPatterns
import app.phonokeep.player.ui.uiPhrasePatterns
import app.phonokeep.player.ui.uiTextIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartPlaylistLogicTest {
    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        genre: String = "",
        durationMs: Long = 180_000L,
        dateAddedSec: Long = 1_000_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = dateAddedSec,
        genre = genre,
    )

    private val now = 2_000_000_000L

    private val tracks = listOf(
        track(1, "Blue Moon", artist = "The Wolves", album = "Night Sky", genre = "Rock", durationMs = 200_000L, dateAddedSec = now - 86_400L),
        track(2, "Sunrise", artist = "The Wolves", album = "Night Sky", genre = "Rock", durationMs = 240_000L, dateAddedSec = now - 10 * 86_400L),
        track(3, "Moon River", artist = "Jazz Trio", album = "Blue Note", genre = "Jazz", durationMs = 420_000L, dateAddedSec = now - 60 * 86_400L),
        track(4, "Quiet Storm", artist = "Adele", album = "25", genre = "", durationMs = 100_000L, dateAddedSec = now - 400 * 86_400L),
        track(5, "Old Moon", artist = "The Wolves", album = "Night Sky", genre = "Rock", durationMs = 240_000L, dateAddedSec = 0L),
    )

    // --- Sanitising ---------------------------------------------------------------

    @Test
    fun sanitizeSmartRules_trimsText_clampsNumbers_andOrderstheDurationRange() {
        val dirty = SmartRules(
            artist = "  Wolves ",
            genre = " Rock",
            album = "Sky ",
            title = " Moon",
            minDurationSec = 300,
            maxDurationSec = 60,
            addedWithinDays = -3,
            limit = -1,
        )
        val clean = sanitizeSmartRules(dirty)
        assertEquals("Wolves", clean.artist)
        assertEquals("Rock", clean.genre)
        assertEquals("Sky", clean.album)
        assertEquals("Moon", clean.title)
        assertEquals(300, clean.minDurationSec)
        assertEquals(300, clean.maxDurationSec)
        assertEquals(0, clean.addedWithinDays)
        assertEquals(0, clean.limit)
        assertEquals(SmartRules(), sanitizeSmartRules(SmartRules(minDurationSec = 0, maxDurationSec = 0)))
        assertTrue(SmartRules().isEmpty)
        assertTrue(SmartRules(limit = 10, sort = SmartSort.Recent).isEmpty)
        assertFalse(SmartRules(genre = "Rock").isEmpty)
        assertFalse(SmartRules(likedOnly = true).isEmpty)
    }

    // --- Matching -----------------------------------------------------------------

    @Test
    fun noRules_matchEverySong() {
        val liked = emptySet<Long>()
        assertTrue(tracks.all { matchesSmartRules(it, SmartRules(), liked, now) })
    }

    @Test
    fun textRules_matchInsideTags_ignoringCase() {
        val liked = emptySet<Long>()
        val wolves = SmartRules(artist = "wolves")
        assertEquals(listOf(1L, 2L, 5L), tracks.filter { matchesSmartRules(it, wolves, liked, now) }.map { it.id })

        val rock = SmartRules(genre = "ROC")
        assertEquals(listOf(1L, 2L, 5L), tracks.filter { matchesSmartRules(it, rock, liked, now) }.map { it.id })

        val sky = SmartRules(album = "night sky")
        assertEquals(listOf(1L, 2L, 5L), tracks.filter { matchesSmartRules(it, sky, liked, now) }.map { it.id })

        val moon = SmartRules(title = "moon")
        assertEquals(listOf(1L, 3L, 5L), tracks.filter { matchesSmartRules(it, moon, liked, now) }.map { it.id })

        val none = SmartRules(artist = "Wolves", genre = "Jazz")
        assertTrue(tracks.none { matchesSmartRules(it, none, liked, now) })
    }

    @Test
    fun likedOnly_keepsLikedSongs() {
        val rules = SmartRules(likedOnly = true)
        assertEquals(listOf(2L, 5L), tracks.filter { matchesSmartRules(it, rules, setOf(2L, 5L), now) }.map { it.id })
        assertTrue(tracks.none { matchesSmartRules(it, rules, emptySet(), now) })
    }

    @Test
    fun durationRules_boundSongLengthInSeconds() {
        val liked = emptySet<Long>()
        val shortOnly = SmartRules(maxDurationSec = 200)
        assertEquals(listOf(1L, 4L), tracks.filter { matchesSmartRules(it, shortOnly, liked, now) }.map { it.id })
        val longOnly = SmartRules(minDurationSec = 240)
        assertEquals(listOf(2L, 3L, 5L), tracks.filter { matchesSmartRules(it, longOnly, liked, now) }.map { it.id })
        val between = SmartRules(minDurationSec = 150, maxDurationSec = 300)
        assertEquals(listOf(1L, 2L, 5L), tracks.filter { matchesSmartRules(it, between, liked, now) }.map { it.id })
        // Exactly on the boundary counts.
        assertTrue(matchesSmartRules(track(9, "Edge", durationMs = 120_000L), SmartRules(minDurationSec = 120, maxDurationSec = 120), liked, now))
    }

    @Test
    fun addedWithinDays_usesTheSongDate_andSkipsSongsWithoutOne() {
        val liked = emptySet<Long>()
        val lastWeek = SmartRules(addedWithinDays = 7)
        assertEquals(listOf(1L), tracks.filter { matchesSmartRules(it, lastWeek, liked, now) }.map { it.id })
        val lastTwoMonths = SmartRules(addedWithinDays = 60)
        assertEquals(listOf(1L, 2L, 3L), tracks.filter { matchesSmartRules(it, lastTwoMonths, liked, now) }.map { it.id })
        assertFalse(matchesSmartRules(track(9, "No date", dateAddedSec = 0L), SmartRules(addedWithinDays = 1), liked, now))
    }

    // --- Picking, sorting and limiting ----------------------------------------------

    @Test
    fun smartPlaylistTracks_sortsByTitleByDefault() {
        val picked = smartPlaylistTracks(tracks, SmartRules(), emptySet(), now)
        assertEquals(listOf("Blue Moon", "Moon River", "Old Moon", "Quiet Storm", "Sunrise"), picked.map { it.title })
    }

    @Test
    fun smartPlaylistTracks_sortsByArtistRecentAndLongest() {
        val liked = emptySet<Long>()
        assertEquals(
            listOf("Quiet Storm", "Moon River", "Blue Moon", "Old Moon", "Sunrise"),
            smartPlaylistTracks(tracks, SmartRules(sort = SmartSort.Artist), liked, now).map { it.title },
        )
        assertEquals(
            listOf("Blue Moon", "Sunrise", "Moon River", "Quiet Storm", "Old Moon"),
            smartPlaylistTracks(tracks, SmartRules(sort = SmartSort.Recent), liked, now).map { it.title },
        )
        assertEquals(
            listOf("Moon River", "Old Moon", "Sunrise", "Blue Moon", "Quiet Storm"),
            smartPlaylistTracks(tracks, SmartRules(sort = SmartSort.Longest), liked, now).map { it.title },
        )
    }

    @Test
    fun smartPlaylistTracks_appliesRulesThenLimit() {
        val rules = SmartRules(genre = "Rock", maxDurationSec = 230, limit = 5, sort = SmartSort.Title)
        val picked = smartPlaylistTracks(tracks, rules, emptySet(), now)
        assertEquals(listOf("Blue Moon"), picked.map { it.title })

        val topTwo = SmartRules(limit = 2, sort = SmartSort.Recent)
        assertEquals(listOf("Blue Moon", "Sunrise"), smartPlaylistTracks(tracks, topTwo, emptySet(), now).map { it.title })
        // A maximum below the minimum is raised to the minimum: only the 200 s song fits.
        val roundToOne = SmartRules(maxDurationSec = 10, minDurationSec = 200)
        assertEquals(listOf("Blue Moon"), smartPlaylistTracks(tracks, roundToOne, emptySet(), now).map { it.title })
        assertTrue(smartPlaylistTracks(tracks, SmartRules(artist = "Nobody"), emptySet(), now).isEmpty())
    }

    // --- Summary -------------------------------------------------------------------

    @Test
    fun smartRuleSummary_describesTheRules() {
        assertEquals("All songs", smartRuleSummary(SmartRules()))
        assertEquals(
            "Genre: Rock · Liked songs · 3–6 min · Added in the last 30 days · Up to 25 songs · by Artist",
            smartRuleSummary(
                SmartRules(
                    genre = "Rock",
                    likedOnly = true,
                    minDurationSec = 180,
                    maxDurationSec = 360,
                    addedWithinDays = 30,
                    limit = 25,
                    sort = SmartSort.Artist,
                ),
            ),
        )
        assertEquals(
            "Artist: Wolves · Album: Night Sky · Title has \"Moon\" · 90.5 min or longer · by Longest",
            smartRuleSummary(
                SmartRules(
                    artist = "Wolves",
                    album = "Night Sky",
                    title = "Moon",
                    minDurationSec = 5_430,
                    sort = SmartSort.Longest,
                ),
            ),
        )
        assertEquals("5 min or shorter", smartRuleSummary(SmartRules(maxDurationSec = 300)))
        assertEquals("Added in the last day · by Recently added", smartRuleSummary(SmartRules(addedWithinDays = 1, sort = SmartSort.Recent)))
    }

    @Test
    fun everyRuleSummaryPartHasATranslationTemplate() {
        val samples = listOf(
            SmartRules(),
            SmartRules(
                artist = "Wolves",
                genre = "Rock",
                album = "Night Sky",
                title = "Moon",
                likedOnly = true,
                minDurationSec = 180,
                maxDurationSec = 360,
                addedWithinDays = 30,
                limit = 25,
                sort = SmartSort.Artist,
            ),
            SmartRules(minDurationSec = 5_430, sort = SmartSort.Longest),
            SmartRules(maxDurationSec = 300),
            SmartRules(addedWithinDays = 1, sort = SmartSort.Recent),
            SmartRules(minDurationSec = 60, sort = SmartSort.Recent),
            SmartRules(limit = 10, sort = SmartSort.Longest),
        )
        assertEquals(20, uiPhrasePatterns.size)
        samples.forEach { rules ->
            smartRuleSummary(rules).split(" \u00b7 ").forEach { part ->
                val known = part in uiTextIds ||
                    uiCountPatterns.any { (pattern, _) -> pattern.matches(part) } ||
                    uiPhrasePatterns.any { (pattern, _) -> pattern.matches(part) }
                assertTrue("\"$part\" has no translation template", known)
            }
        }
    }

    // --- Saved smart playlists --------------------------------------------------------

    private val sample = SmartPlaylist(
        id = "s1",
        name = "Rock Mix & More 最愛",
        rules = SmartRules(
            artist = "Wolves",
            genre = "Rock",
            album = "Night Sky",
            title = "Moon",
            likedOnly = true,
            minDurationSec = 180,
            maxDurationSec = 360,
            addedWithinDays = 30,
            limit = 25,
            sort = SmartSort.Artist,
        ),
        createdAt = 11L,
        updatedAt = 22L,
    )

    @Test
    fun newAndEdit_renameUpdateAndDelete() {
        val created = newSmartPlaylist("s1", "  Road  Mix ", SmartRules(genre = " Rock "), nowMs = 7L)
        assertEquals("Road Mix", created.name)
        assertEquals("Rock", created.rules.genre)
        assertEquals(7L, created.createdAt)
        val list = listOf(created, newSmartPlaylist("s2", "Other", SmartRules()))
        val renamed = renameSmartPlaylist(list, "s1", "Renamed", nowMs = 8L)
        assertEquals("Renamed", renamed[0].name)
        assertEquals(8L, renamed[0].updatedAt)
        val updated = updateSmartRules(renamed, "s1", SmartRules(limit = 5, sort = SmartSort.Recent), nowMs = 9L)
        assertEquals(SmartRules(limit = 5, sort = SmartSort.Recent), updated[0].rules)
        assertEquals(9L, updated[0].updatedAt)
        assertSame(updated, updateSmartRules(updated, "s1", SmartRules(limit = 5, sort = SmartSort.Recent), nowMs = 10L))
        assertSame(updated, renameSmartPlaylist(updated, "missing", "X"))
        assertEquals(listOf("s2"), deleteSmartPlaylist(updated, "s1").map { it.id })
        assertEquals(updated, deleteSmartPlaylist(updated, "missing"))
    }

    @Test
    fun encodeAndDecodeSmartPlaylists_roundTripEveryRule() {
        val list = listOf(
            sample,
            SmartPlaylist(id = "s2", name = "All", rules = SmartRules(), createdAt = 1L, updatedAt = 2L),
        )
        val text = encodeSmartPlaylists(list)
        assertEquals(list, decodeSmartPlaylists(text))
    }

    @Test
    fun encodeAndDecodeSmartPlaylists_handleEmptyTextAndBrokenLines() {
        assertEquals("", encodeSmartPlaylists(emptyList()))
        assertEquals(emptyList<SmartPlaylist>(), decodeSmartPlaylists(null))
        assertEquals(emptyList<SmartPlaylist>(), decodeSmartPlaylists("  "))
        assertEquals(emptyList<SmartPlaylist>(), decodeSmartPlaylists("S\nid=s1\nname="))

        val text = """
            S
            id=s1
            name=From%20File
            artist=-
            genre=Rock
            liked=1
            min=oops
            max=-5
            days=14
            limit=0
            sort=Unknown
            created=3
            updated=4
            extra=ignored
            S
            id=s2
        """.trimIndent()
        val decoded = decodeSmartPlaylists(text)
        assertEquals(1, decoded.size)
        val smart = decoded.single()
        assertEquals("s1", smart.id)
        assertEquals("From File", smart.name)
        val rules = smart.rules
        assertEquals("", rules.artist)
        assertEquals("Rock", rules.genre)
        assertEquals("", rules.album)
        assertEquals("", rules.title)
        assertTrue(rules.likedOnly)
        assertEquals(0, rules.minDurationSec)
        assertEquals(0, rules.maxDurationSec)
        assertEquals(14, rules.addedWithinDays)
        assertEquals(0, rules.limit)
        assertEquals(SmartSort.Title, rules.sort)
        assertEquals(3L, smart.createdAt)
        assertEquals(4L, smart.updatedAt)
    }
}
