package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.ArtistParsing
import dev.moh23rd.glassplayer.library.DEFAULT_ARTIST_PARSING
import dev.moh23rd.glassplayer.library.SearchKind
import dev.moh23rd.glassplayer.library.UNKNOWN_ARTIST
import dev.moh23rd.glassplayer.library.albumGroupingKey
import dev.moh23rd.glassplayer.library.artistNamesFor
import dev.moh23rd.glassplayer.library.featuredArtists
import dev.moh23rd.glassplayer.library.groupAlbums
import dev.moh23rd.glassplayer.library.groupArtists
import dev.moh23rd.glassplayer.library.searchLibrary
import dev.moh23rd.glassplayer.library.splitArtists
import dev.moh23rd.glassplayer.library.titleWithoutFeatured
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistParsingTest {
    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        trackNumber: Int = 0,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        dateAddedSec = 1_000L,
        trackNumber = trackNumber,
    )

    // --- Separators --------------------------------------------------------------

    @Test
    fun splitArtists_splitsOnEverySeparator() {
        assertEquals(listOf("A", "B"), splitArtists("A & B"))
        assertEquals(listOf("A", "B", "C"), splitArtists("A, B; C"))
        assertEquals(listOf("A", "B"), splitArtists("A feat. B"))
        assertEquals(listOf("A", "B"), splitArtists("A ft. B"))
        assertEquals(listOf("A", "B"), splitArtists("A featuring B"))
        assertEquals(listOf("A", "B"), splitArtists("A with B"))
        assertEquals(listOf("A", "B"), splitArtists("A vs. B"))
        assertEquals(listOf("A", "B"), splitArtists("A vs B"))
        assertEquals(listOf("A", "B"), splitArtists("A x B"))
        assertEquals(listOf("A", "B"), splitArtists("A FEAT. B"))
        assertEquals(listOf("A", "B"), splitArtists("  A  ;  B  "))
    }

    @Test
    fun splitArtists_leavesSlashAndPlainNamesAlone() {
        assertEquals(listOf("AC/DC"), splitArtists("AC/DC"))
        assertEquals(listOf("T-Pain"), splitArtists("T-Pain"))
        assertEquals(listOf("Boxer"), splitArtists("Boxer"))
        assertEquals(listOf("Xylophone"), splitArtists("Xylophone"))
        assertEquals(listOf("Within Temptation"), splitArtists("Within Temptation"))
        assertEquals(emptyList<String>(), splitArtists("   "))
    }

    @Test
    fun splitArtists_removesCaseInsensitiveRepeats() {
        assertEquals(listOf("A", "B"), splitArtists("A & B & a"))
    }

    // --- Featured artists in titles ------------------------------------------------

    @Test
    fun featuredArtists_readsBracketsAndTails() {
        assertEquals(listOf("B"), featuredArtists("Song (feat. B)"))
        assertEquals(listOf("B"), featuredArtists("Song [ft. B]"))
        assertEquals(listOf("B", "C"), featuredArtists("Song (feat. B & C)"))
        assertEquals(listOf("B"), featuredArtists("Song [featuring B]"))
        assertEquals(listOf("B", "C"), featuredArtists("Song feat. B, C"))
        assertEquals(listOf("B"), featuredArtists("Song (with B)"))
        assertEquals(listOf("B"), featuredArtists("Song (FEAT. B)"))
        assertTrue(featuredArtists("Plain Song").isEmpty())
        assertTrue(featuredArtists("Song (Live)").isEmpty())
    }

    @Test
    fun titleWithoutFeatured_removesOnlyTheFeaturedParts() {
        assertEquals("Song", titleWithoutFeatured("Song (feat. B)"))
        assertEquals("Song", titleWithoutFeatured("Song [ft. B & C]"))
        assertEquals("Song", titleWithoutFeatured("Song feat. B, C"))
        assertEquals("Song (Live)", titleWithoutFeatured("Song (Live) (feat. B)"))
        assertEquals("Plain Song", titleWithoutFeatured("Plain Song"))
        assertEquals("Song", titleWithoutFeatured("Song - feat. B"))
    }

    // --- Names per track and grouping ------------------------------------------------

    @Test
    fun artistNamesFor_followsTheSwitches() {
        val t = track(1, "Song (feat. C)", artist = "A & B")
        assertEquals(listOf("A & B"), artistNamesFor(t, DEFAULT_ARTIST_PARSING))
        assertEquals(
            listOf("A", "B"),
            artistNamesFor(t, ArtistParsing(splitSeparators = true)),
        )
        assertEquals(
            listOf("A & B", "C"),
            artistNamesFor(t, ArtistParsing(featuredFromTitle = true)),
        )
        assertEquals(
            listOf("A", "B", "C"),
            artistNamesFor(t, ArtistParsing(splitSeparators = true, featuredFromTitle = true)),
        )
    }

    @Test
    fun artistNamesFor_keepsUnknownArtistWithoutTitles() {
        val t = track(1, "Plain", artist = " ")
        assertEquals(listOf(UNKNOWN_ARTIST), artistNamesFor(t, ArtistParsing(splitSeparators = true)))
        val feat = track(2, "Song (feat. Guest)", artist = "")
        assertEquals(listOf(UNKNOWN_ARTIST, "Guest"), artistNamesFor(feat, ArtistParsing(featuredFromTitle = true)))
    }

    @Test
    fun groupArtists_defaultReading_isUnchanged() {
        val tracks = listOf(
            track(1, "One", artist = "A & B", album = "First"),
            track(2, "Two", artist = "a & b", album = "Second"),
        )
        val artists = groupArtists(tracks)
        assertEquals(1, artists.size)
        assertEquals("A & B", artists.single().name)
        assertEquals(2, artists.single().tracks.size)
        assertEquals(2, artists.single().albumCount)
    }

    @Test
    fun groupArtists_splitSeparators_putsTheSongUnderEachArtist() {
        val tracks = listOf(
            track(1, "One", artist = "A & B", album = "First"),
            track(2, "Two", artist = "B, C", album = "Second"),
            track(3, "Three", artist = "A", album = "First"),
        )
        val artists = groupArtists(tracks, ArtistParsing(splitSeparators = true))
        assertEquals(listOf("A", "B", "C"), artists.map { it.name })
        val a = artists.first { it.name == "A" }
        val b = artists.first { it.name == "B" }
        val c = artists.first { it.name == "C" }
        assertEquals(listOf(1L, 3L), a.tracks.map { it.id })
        assertEquals(1, a.albumCount)
        assertEquals(listOf(1L, 2L), b.tracks.map { it.id })
        assertEquals(2, b.albumCount)
        assertEquals(listOf(2L), c.tracks.map { it.id })
    }

    @Test
    fun groupArtists_featuredFromTitle_addsTheFeaturedArtist() {
        val tracks = listOf(
            track(1, "Song (feat. Guest)", artist = "Host", album = "Main"),
            track(2, "Solo", artist = "Guest", album = "Own"),
            track(3, "Another ft. Guest & Other", artist = "Host", album = "Main"),
        )
        val artists = groupArtists(
            tracks,
            ArtistParsing(splitSeparators = true, featuredFromTitle = true),
        )
        assertEquals(listOf("Guest", "Host", "Other"), artists.map { it.name })
        val guest = artists.first { it.name == "Guest" }
        assertEquals(setOf(1L, 2L, 3L), guest.tracks.map { it.id }.toSet())
        assertEquals(2, guest.albumCount)
        val host = artists.first { it.name == "Host" }
        assertEquals(setOf(1L, 3L), host.tracks.map { it.id }.toSet())
        val other = artists.first { it.name == "Other" }
        assertEquals(listOf(3L), other.tracks.map { it.id })
    }

    @Test
    fun groupAlbums_albumArtistGrouping_keepsSameNamedAlbumsApart() {
        val tracks = listOf(
            track(1, "A1", artist = "Alpha", album = "Greatest Hits", trackNumber = 1),
            track(2, "A2", artist = "Alpha", album = "Greatest Hits", trackNumber = 2),
            track(3, "B1", artist = "Beta", album = "Greatest Hits", trackNumber = 1),
            track(4, "C1", artist = "Gamma", album = "Other"),
        )
        val plain = groupAlbums(tracks)
        assertEquals(listOf("Greatest Hits", "Other"), plain.map { it.title })
        assertEquals(3, plain.first().tracks.size)

        val parsing = ArtistParsing(albumArtistGrouping = true)
        val grouped = groupAlbums(tracks, parsing)
        assertEquals(listOf("Greatest Hits", "Greatest Hits", "Other"), grouped.map { it.title })
        assertEquals(listOf("Alpha", "Beta"), grouped.take(2).map { it.artist })
        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), grouped.take(2).map { g -> g.tracks.map { it.id } })
        assertNotEquals(grouped[0].key, grouped[1].key)
        assertNotEquals(albumGroupingKey(tracks[0]), albumGroupingKey(tracks[2], parsing))
        assertEquals("other", albumGroupingKey(tracks[3], parsing).substringBefore('\u0001'))
    }

    @Test
    fun groupAlbums_albumArtistGrouping_usesTheFirstParsedArtist() {
        val parsing = ArtistParsing(splitSeparators = true, albumArtistGrouping = true)
        val tracks = listOf(
            track(1, "One", artist = "Beta & Alpha", album = "Split"),
            track(2, "Two", artist = "Alpha, Beta", album = "Split"),
        )
        val albums = groupAlbums(tracks, parsing)
        assertEquals(2, albums.size)
        assertEquals(listOf("Alpha, Beta", "Beta & Alpha"), albums.map { it.artist })
        assertEquals(listOf(listOf(2L), listOf(1L)), albums.map { album -> album.tracks.map { it.id } })
    }

    @Test
    fun searchLibrary_usesTheArtistParsing() {
        val tracks = listOf(
            track(1, "One", artist = "A & B", album = "Shared"),
            track(2, "Two (feat. Guest)", artist = "Host", album = "Shared"),
        )
        val plain = searchLibrary(tracks, "Guest", kinds = setOf(SearchKind.Songs, SearchKind.Artists))
        assertTrue(plain.artists.isEmpty())
        assertEquals(listOf(2L), plain.songs.map { it.id })

        val parsing = ArtistParsing(splitSeparators = true, featuredFromTitle = true)
        val parsed = searchLibrary(tracks, "Guest", kinds = setOf(SearchKind.Songs, SearchKind.Artists), parsing = parsing)
        assertEquals(listOf("Guest"), parsed.artists.map { it.name })
        assertEquals(listOf(2L), parsed.songs.map { it.id })

        val split = searchLibrary(tracks, "B", kinds = setOf(SearchKind.Artists), parsing = parsing)
        assertEquals(listOf("B"), split.artists.map { it.name })
    }

    @Test
    fun searchLibrary_albumArtistGrouping_findsBothAlbums() {
        val tracks = listOf(
            track(1, "A1", artist = "Alpha", album = "Hits"),
            track(2, "B1", artist = "Beta", album = "Hits"),
        )
        val parsing = ArtistParsing(albumArtistGrouping = true)
        val hits = searchLibrary(tracks, "Hits", kinds = setOf(SearchKind.Albums), parsing = parsing)
        assertEquals(2, hits.albums.size)
        assertEquals(listOf("Alpha", "Beta"), hits.albums.map { it.artist })
    }
}
