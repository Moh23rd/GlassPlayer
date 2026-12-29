package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.mixes.KEEP_PLAYING_TRIGGER
import app.phonokeep.player.mixes.MixExclusions
import app.phonokeep.player.mixes.RADIO_BATCH_SIZE
import app.phonokeep.player.mixes.RADIO_RECENT_WINDOW
import app.phonokeep.player.mixes.RADIO_START_SIZE
import app.phonokeep.player.mixes.RadioSeed
import app.phonokeep.player.mixes.WhyKind
import app.phonokeep.player.mixes.availableForMixes
import app.phonokeep.player.mixes.dailyMix
import app.phonokeep.player.mixes.decodeMixExclusions
import app.phonokeep.player.mixes.encodeMixExclusions
import app.phonokeep.player.mixes.isExcluded
import app.phonokeep.player.mixes.keepPlayingAdditions
import app.phonokeep.player.mixes.mixAlbumKey
import app.phonokeep.player.mixes.mixRotationStart
import app.phonokeep.player.mixes.mixScore
import app.phonokeep.player.mixes.nextRadioBatch
import app.phonokeep.player.mixes.radioQueue
import app.phonokeep.player.mixes.radioRankedPool
import app.phonokeep.player.mixes.similarTracks
import app.phonokeep.player.mixes.similarityScore
import app.phonokeep.player.mixes.whyThisSong
import app.phonokeep.player.mixes.yourMix
import java.time.ZonedDateTime
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.TrackStat
import app.phonokeep.player.stats.recordListen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class MixLogicTest {
    private fun track(
        id: Long,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        genre: String = "",
        durationMs: Long = 180_000,
        dateAddedSec: Long = 1_000,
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

    private fun ListeningStats.complete(id: Long, atSec: Long, durationMs: Long = 180_000) =
        recordListen(this, id, atSec, durationMs, durationMs, auto = true)

    private fun ListeningStats.partial(id: Long, atSec: Long, heardMs: Long = 60_000, durationMs: Long = 180_000) =
        recordListen(this, id, atSec, heardMs, durationMs, auto = false)

    private fun ListeningStats.skip(id: Long, atSec: Long, heardMs: Long = 5_000, durationMs: Long = 180_000) =
        recordListen(this, id, atSec, heardMs, durationMs, auto = false)

    private val day = LocalDate.of(2026, 12, 24)

    private fun sampleTracks() = listOf(
        track(1, "Alpha", artist = "A", album = "Alb1", genre = "Rock"),
        track(2, "Bravo", artist = "B", album = "Alb2", genre = "Jazz"),
        track(3, "Charlie", artist = "C", album = "Alb3", genre = "Rock"),
        track(4, "Delta", artist = "D", album = "Alb4", genre = "Pop"),
        track(5, "Echo", artist = "E", album = "Alb5", genre = "Rock"),
        track(6, "Foxtrot", artist = "F", album = "Alb5", genre = "Jazz"),
    )

    // --- Scores and exclusions ----------------------------------------------------

    @Test
    fun mixScore_rewardsLikesPlaysCompletionsAndRecency() {
        val now = 5_000_000L
        assertEquals(0, mixScore(null, liked = false, nowSec = now))
        assertEquals(5, mixScore(null, liked = true, nowSec = now))
        val stat = TrackStat(trackId = 1, plays = 2, completions = 1, skips = 1, lastPlayedAtSec = now - 100)
        // 6 + 2 - 1 + 3 recent = 10
        assertEquals(10, mixScore(stat, liked = false, nowSec = now))
        assertEquals(15, mixScore(stat, liked = true, nowSec = now))
        val old = stat.copy(lastPlayedAtSec = 100)
        assertEquals(7, mixScore(old, liked = false, nowSec = now))
        val skippedOnly = TrackStat(trackId = 2, skips = 2)
        assertEquals(-2, mixScore(skippedOnly, liked = false, nowSec = now))
        assertEquals(3, mixScore(skippedOnly, liked = true, nowSec = now))
    }

    @Test
    fun exclusions_encodeDecodeRoundTrip() {
        val exclusions = MixExclusions(
            trackIds = setOf(5L, 2L),
            albums = setOf("Kind of Blue", "abbey road ", ""),
        )
        val text = encodeMixExclusions(exclusions)
        assertEquals("T|2\nT|5\nA|abbey+road\nA|kind+of+blue", text)
        val decoded = decodeMixExclusions(text)
        assertEquals(setOf(2L, 5L), decoded.trackIds)
        assertEquals(setOf("abbey road", "kind of blue"), decoded.albums)
        assertEquals(decoded, decodeMixExclusions(encodeMixExclusions(decoded)))
        assertEquals("", encodeMixExclusions(MixExclusions()))
        assertTrue(MixExclusions().isEmpty)
        assertFalse(exclusions.isEmpty)
    }

    @Test
    fun exclusions_decodeSkipsBadLinesAndDefaults() {
        assertTrue(decodeMixExclusions(null).isEmpty)
        assertTrue(decodeMixExclusions("").isEmpty)
        assertTrue(decodeMixExclusions("garbage\nT|abc\nA|\nQ|1|2").isEmpty)
        val decoded = decodeMixExclusions("T|7\nT|8\nA|My%20Album \nT|x\nA|%ZZ\n")
        assertEquals(setOf(7L, 8L), decoded.trackIds)
        assertEquals(setOf("my album"), decoded.albums)
    }

    @Test
    fun isExcluded_matchesSongIdAndAlbumIgnoringCase() {
        val exclusions = MixExclusions(trackIds = setOf(1L), albums = setOf("abbey road"))
        assertTrue(isExcluded(track(1), exclusions))
        assertTrue(isExcluded(track(2, album = "  Abbey Road "), exclusions))
        assertFalse(isExcluded(track(3, album = "Abbey Road 2"), exclusions))
        assertFalse(isExcluded(track(4, album = ""), MixExclusions(albums = setOf(""))))
        assertFalse(isExcluded(track(5, album = ""), exclusions))
        assertEquals("kind of blue", mixAlbumKey("  Kind Of Blue "))
        assertEquals("", mixAlbumKey("   "))
    }

    @Test
    fun availableForMixes_dropsExcludedAndDuplicates() {
        val tracks = listOf(
            track(1, album = "Alb1"),
            track(1, album = "Alb1"),
            track(2, album = "Alb2"),
            track(3, album = "Alb3"),
            track(4, album = "Alb4"),
        )
        val available = availableForMixes(
            tracks,
            MixExclusions(trackIds = setOf(2L), albums = setOf("alb3")),
        )
        assertEquals(listOf(1L, 4L), available.map { it.id })
    }

    // --- Daily Mix and Your Mix ---------------------------------------------------

    @Test
    fun dailyMix_putsLikesAndHistoryFirstAndLeavesExcludedOut() {
        val tracks = (1L..12L).map { track(it, artist = "Artist $it", album = "Album $it") }
        val now = 10_000_000L
        var stats = ListeningStats()
        stats = stats.complete(1, now - 200)
        stats = stats.complete(1, now - 100)
        val exclusions = MixExclusions(trackIds = setOf(4L), albums = setOf("album 5"))
        val mix = dailyMix(tracks, stats, likedIds = setOf(2L), exclusions = exclusions, day = day, nowSec = now, limit = 40)
        // 12 songs, one song excluded by id and one by its album.
        assertEquals(10, mix.size)
        assertTrue(mix.none { it.id == 4L || it.id == 5L })
        assertTrue(mix.any { it.id == 1L })
        assertTrue(mix.any { it.id == 2L })

        // With a short limit the liked song and the top play stay in.
        val short = dailyMix(tracks, stats, likedIds = setOf(2L), exclusions = exclusions, day = day, nowSec = now, limit = 3)
        assertEquals(3, short.size)
        assertTrue(short.any { it.id == 1L })
        assertTrue(short.any { it.id == 2L })
        assertTrue(short.none { it.id == 4L || it.id == 5L })
    }

    @Test
    fun dailyMix_sameDayIsStableAndNextDayIsFresh() {
        val tracks = (1L..12L).map { track(it, artist = "Artist $it", album = "Album $it") }
        val now = 10_000_000L
        var stats = ListeningStats()
        stats = stats.complete(1, now - 100)
        val first = dailyMix(tracks, stats, setOf(2L), day = day, nowSec = now)
        val again = dailyMix(tracks, stats, setOf(2L), day = day, nowSec = now)
        assertEquals(first.map { it.id }, again.map { it.id })
        val nextDay = dailyMix(tracks, stats, setOf(2L), day = day.plusDays(1), nowSec = now)
        assertEquals(first.size, nextDay.size)
        assertNotEquals(first.map { it.id }, nextDay.map { it.id })
        // The first song (top play) stays in the mix whatever the day.
        assertTrue(nextDay.any { it.id == 1L })
    }

    @Test
    fun dailyMix_handlesEmptyLibraryAllExcludedAndLimits() {
        val tracks = sampleTracks()
        assertTrue(dailyMix(emptyList(), ListeningStats(), emptySet(), day = day).isEmpty())
        assertTrue(dailyMix(tracks, ListeningStats(), emptySet(), day = day, limit = 0).isEmpty())
        val all = MixExclusions(trackIds = tracks.map { it.id }.toSet())
        assertTrue(dailyMix(tracks, ListeningStats(), emptySet(), exclusions = all, day = day).isEmpty())
        assertTrue(dailyMix(tracks, ListeningStats(), emptySet(), exclusions = MixExclusions(albums = setOf("alb5")), day = day).none { it.id == 5L || it.id == 6L })
        assertEquals(2, dailyMix(tracks, ListeningStats(), emptySet(), day = day, limit = 2).size)
    }

    @Test
    fun dailyMix_spreadsArtistsWhenPossible() {
        val tracks = listOf(
            track(1, "A1", artist = "Same", dateAddedSec = 9_000),
            track(2, "A2", artist = "Same", dateAddedSec = 8_000),
            track(3, "A3", artist = "Same", dateAddedSec = 7_000),
            track(4, "B1", artist = "Other", dateAddedSec = 6_000),
        )
        val mix = dailyMix(tracks, ListeningStats(), emptySet(), day = day, nowSec = 1_000_000)
        assertEquals(4, mix.size)
        for (i in 1 until mix.size) {
            assertFalse(mix[i].artist == mix[i - 1].artist && mix.drop(i).any { it.artist != mix[i - 1].artist })
        }
    }

    @Test
    fun yourMix_usesSameExclusionsAndStaysStable() {
        val tracks = (1L..40L).map { track(it, artist = "Artist $it", album = "Album $it") }
        val now = 10_000_000L
        var stats = ListeningStats()
        stats = stats.complete(3, now - 100)
        val exclusions = MixExclusions(trackIds = setOf(1L), albums = setOf("album 2"))
        val first = yourMix(tracks, stats, setOf(4L), exclusions, now)
        assertEquals(36, first.size)
        assertTrue(first.none { it.id == 1L || it.id == 2L })
        assertTrue(first.any { it.id == 3L })
        assertTrue(first.any { it.id == 4L })
        val again = yourMix(tracks, stats, setOf(4L), exclusions, now)
        assertEquals(first.map { it.id }, again.map { it.id })
        assertEquals(5, yourMix(tracks, stats, emptySet(), exclusions, now, limit = 5).size)
        assertTrue(yourMix(emptyList(), stats, emptySet(), nowSec = now).isEmpty())
        assertTrue(yourMix(tracks, stats, emptySet(), exclusions, now, limit = 0).isEmpty())
    }

    // --- Similar songs and Keep playing -------------------------------------------

    @Test
    fun similarityScore_ranksSameArtistGenreAndAlbum() {
        val stat = TrackStat(trackId = 5, plays = 2)
        assertEquals(3, similarityScore(track(2, artist = "a"), "a", "rock", "alb", null, false))
        assertEquals(2, similarityScore(track(2, genre = "Rock"), "a", "rock", "alb", null, false))
        assertEquals(2, similarityScore(track(2, album = " ALB "), "a", "rock", "alb", null, false))
        assertEquals(0, similarityScore(track(2, artist = "", genre = "", album = ""), "", "", "", null, false))
        assertEquals(3, similarityScore(track(5), "", "", "", stat, liked = true))
        // Same artist (3) + same genre (2) + same album (2) + 2 plays + liked (1) = 10.
        assertEquals(10, similarityScore(track(2, artist = "a", genre = "rock", album = "alb"), "a", "rock", "alb", stat, liked = true))
    }

    @Test
    fun similarTracks_ordersByFitAndLeavesSeedAndExcludedOut() {
        val seed = track(1, "Seed", artist = "A", album = "Alb1", genre = "Rock")
        val candidates = listOf(
            seed,
            track(2, "A2", artist = "A"),
            track(3, "B3", genre = "Rock"),
            track(4, "C4", album = "Alb1"),
            track(5, "A5"),
            track(6, "D6"),
            track(7, "A7", artist = "A"),
        )
        var stats = ListeningStats()
        stats = stats.complete(5, 1_000)
        val result = similarTracks(seed, candidates, stats, likedIds = setOf(5L), exclusions = MixExclusions(trackIds = setOf(7L)), limit = 10)
        // A2 (3) and A5 (liked + 2 plays = 3) tie, so title order decides; then B3 and C4 (2), then D6 (0).
        assertEquals(listOf(2L, 5L, 3L, 4L, 6L), result.map { it.id })
        assertEquals(listOf(2L, 5L), similarTracks(seed, candidates, stats, likedIds = setOf(5L), exclusions = MixExclusions(trackIds = setOf(7L)), limit = 2).map { it.id })
        assertTrue(similarTracks(seed, candidates, stats, limit = 0).isEmpty())
    }

    @Test
    fun keepPlaying_waitsUntilTheQueueIsNearItsEnd() {
        val library = (1L..6L).map { track(it, artist = "Artist $it") }
        val five = (101L..105L).map { track(it, artist = "A") }
        // 4 and 3 songs left after the current one: nothing to add yet.
        assertTrue(keepPlayingAdditions(five, 0, library, ListeningStats()).isEmpty())
        assertTrue(keepPlayingAdditions(five, 1, library, ListeningStats()).isEmpty())
        // 2 songs left is the trigger line.
        assertEquals(KEEP_PLAYING_TRIGGER, 2)
        assertTrue(keepPlayingAdditions(five, 2, library, ListeningStats()).isNotEmpty())
        assertTrue(keepPlayingAdditions(five, 4, library, ListeningStats()).isNotEmpty())
        assertTrue(keepPlayingAdditions(emptyList(), 0, library, ListeningStats()).isEmpty())
        assertTrue(keepPlayingAdditions(five, 5, library, ListeningStats()).isEmpty())
        assertTrue(keepPlayingAdditions(five, -1, library, ListeningStats()).isEmpty())
        assertTrue(keepPlayingAdditions(five, 2, library, ListeningStats(), limit = 0).isEmpty())
        assertTrue(keepPlayingAdditions(five, 2, emptyList(), ListeningStats()).isEmpty())
    }

    @Test
    fun keepPlaying_picksSimilarSongsNotAlreadyQueuedAndSpreadByArtist() {
        val current = track(100, "Current", artist = "Seed", genre = "Rock", album = "SeedAlb")
        val library = listOf(
            track(1, "C1", artist = "Seed"),
            track(2, "C2", artist = "Other", genre = "Rock"),
            track(3, "C3", artist = "Third"),
            track(4, "C4", artist = "Seed"),
            track(5, "C5", artist = "Excluded", album = "Nope"),
            current,
        )
        val additions = keepPlayingAdditions(
            queue = listOf(current),
            currentIndex = 0,
            library = library,
            stats = ListeningStats(),
            exclusions = MixExclusions(albums = setOf("nope")),
        )
        // C1 and C4 fit the artist (3), C2 fits the genre (2), C3 fits nothing (0).
        // Spread by artist puts C2 between the two Seed songs.
        assertEquals(listOf(1L, 2L, 4L, 3L), additions.map { it.id })
        assertTrue(additions.none { it.id == 100L || it.id == 5L })
        // The batch is the best songs first, then spread by artist.
        assertEquals(listOf(1L, 4L), keepPlayingAdditions(listOf(current), 0, library, ListeningStats(), exclusions = MixExclusions(albums = setOf("nope")), limit = 2).map { it.id })
        // When the library is already in the queue there is nothing to add.
        val fullQueue = library
        assertTrue(keepPlayingAdditions(fullQueue, fullQueue.lastIndex, library, ListeningStats()).isEmpty())
    }

    @Test
    fun keepPlaying_usesTheLastThreeSongsAsSeeds() {
        val queue = listOf(
            track(1, artist = "One", genre = "Rock"),
            track(2, artist = "Two", genre = "Jazz"),
            track(3, artist = "Three", genre = "Pop"),
        )
        val library = listOf(
            track(10, "HitsOne", artist = "One"),
            track(11, "HitsTwo", artist = "Two"),
            track(12, "HitsThree", artist = "Three"),
            track(13, "Nothing", artist = "Other"),
        )
        val additions = keepPlayingAdditions(queue, 2, library, ListeningStats())
        assertEquals(4, additions.size)
        assertTrue(additions.any { it.id == 10L })
        assertTrue(additions.any { it.id == 11L })
        assertTrue(additions.any { it.id == 12L })
        assertEquals(13L, additions.last().id)
    }

    // --- Radio -------------------------------------------------------------------

    @Test
    fun radioSeed_labels() {
        assertEquals("Radio from Alpha", RadioSeed.Song(track(1, "Alpha")).label)
        assertEquals("Radio from this song", RadioSeed.Song(track(1, "  ")).label)
        assertEquals("Star radio", RadioSeed.Artist(" Star ").label)
        assertEquals("Artist radio", RadioSeed.Artist(" ").label)
        assertEquals("Rock radio", RadioSeed.Genre("Rock").label)
        assertEquals("Genre radio", RadioSeed.Genre("").label)
    }

    @Test
    fun radioQueue_songRadioStartsWithTheSeedAndIgnoresMixExclusions() {
        val seed = track(1, "Seed", artist = "A", album = "Alb1", genre = "Rock")
        val tracks = listOf(seed) + (2L..10L).map { track(it, artist = "Artist $it", album = "Album $it", genre = if (it % 2 == 0L) "Rock" else "Pop") }
        // Radio ignores the Daily Mix / Your Mix exclusions: excluded songs still play on radio.
        val queue = radioQueue(RadioSeed.Song(seed), tracks, ListeningStats(), random = Random(1))
        assertEquals(seed.id, queue.first().id)
        assertEquals(tracks.size, queue.size)
        assertTrue(queue.any { it.id == 2L })
        assertTrue(queue.any { it.id == 3L })
        assertEquals(queue.size, queue.map { it.id }.distinct().size)

        val small = radioQueue(RadioSeed.Song(seed), tracks, ListeningStats(), random = Random(1), limit = 5)
        assertEquals(5, small.size)
        assertEquals(seed.id, small.first().id)
        assertEquals(seed.id, radioQueue(RadioSeed.Song(seed), tracks, ListeningStats(), random = Random(1), limit = 1).single().id)
        assertTrue(radioQueue(RadioSeed.Song(seed), tracks, ListeningStats(), limit = 0).isEmpty())
    }

    @Test
    fun radioQueue_artistAndGenreRadiosStartWithTheirOwnSongs() {
        val tracks = listOf(
            track(1, "Star 1", artist = "Star", genre = "Rock"),
            track(2, "Star 2", artist = "Star", genre = "Rock"),
            track(3, "Star 3", artist = "Star", genre = "Jazz"),
            track(4, "Other Rock", artist = "Other", genre = "Rock"),
            track(5, "Other Pop", artist = "Third", genre = "Pop"),
            track(6, "Other Pop 2", artist = "Fourth", genre = "Pop"),
        )
        val artistQueue = radioQueue(RadioSeed.Artist("Star"), tracks, ListeningStats(), random = Random(2), limit = 3)
        assertEquals(3, artistQueue.size)
        assertTrue(artistQueue.all { it.artist == "Star" })
        val genreQueue = radioQueue(RadioSeed.Genre("Rock"), tracks, ListeningStats(), random = Random(2), limit = 3)
        assertEquals(3, genreQueue.size)
        assertTrue(genreQueue.all { it.genre == "Rock" })
        assertFalse(genreQueue.any { it.id == 5L || it.id == 6L })
        // When the own songs are fewer than the limit, the rest follow after them.
        val artistMore = radioQueue(RadioSeed.Artist("Star"), tracks, ListeningStats(), random = Random(2), limit = 5)
        assertEquals(listOf(1L, 2L, 3L).toSet(), artistMore.take(3).map { it.id }.toSet())
        assertTrue(artistMore.drop(3).none { it.artist == "Star" })
        val genreMore = radioQueue(RadioSeed.Genre("Rock"), tracks, ListeningStats(), random = Random(2), limit = 5)
        assertEquals(listOf(1L, 2L, 4L).toSet(), genreMore.take(3).map { it.id }.toSet())
        assertTrue(genreMore.drop(3).none { it.genre == "Rock" })
        val all = radioQueue(RadioSeed.Artist("Star"), tracks, ListeningStats(), random = Random(2))
        assertEquals(tracks.size, all.size)
    }

    @Test
    fun radioRankedPool_artistRadioPutsTheArtistFirstThenLikesAndPlays() {
        val tracks = listOf(
            track(1, "A", artist = "Star"),
            track(2, "B", artist = "Star"),
            track(3, "C", artist = "Other"),
            track(4, "D", artist = "Third"),
        )
        var stats = ListeningStats()
        stats = stats.complete(4, 1_000)
        stats = stats.complete(4, 1_100)
        val ranked = radioRankedPool(RadioSeed.Artist("Star"), tracks, stats, likedIds = setOf(3L))
        // Star songs score 5, Third is liked+plays 2 = 2, Other is liked = 1.
        assertEquals(listOf("A", "B", "D", "C"), ranked.map { it.title })
    }

    @Test
    fun nextRadioBatch_avoidsRecentSongsAndFillsUpFromOlderOnes() {
        val seed = track(1, "Seed", artist = "A")
        val big = listOf(seed) + (2L..30L).map { track(it, artist = "Artist $it") }
        val queue = radioQueue(RadioSeed.Song(seed), big, ListeningStats(), random = Random(5), limit = 5)
        val recentIds = queue.map { it.id }
        val batch = nextRadioBatch(RadioSeed.Song(seed), recentIds, big, ListeningStats(), random = Random(6))
        assertEquals(RADIO_BATCH_SIZE, RADIO_BATCH_SIZE)
        // 29 pool songs, 4 of them in the recent queue: enough fresh songs for a full batch.
        assertEquals(RADIO_BATCH_SIZE, batch.size)
        assertTrue(batch.none { it.id in recentIds })
        assertTrue(batch.none { it.id == seed.id })
        assertEquals(batch.size, batch.map { it.id }.distinct().size)

        // Songs still waiting in the queue are never added a second time.
        val upcoming = (20L..30L).toList()
        val withUpcoming = nextRadioBatch(
            RadioSeed.Song(seed),
            recentIds,
            big,
            ListeningStats(),
            random = Random(6),
            upcomingIds = upcoming,
        )
        assertEquals(RADIO_BATCH_SIZE, withUpcoming.size)
        assertTrue(withUpcoming.none { it.id in upcoming || it.id == recentIds.last() })
        assertEquals(withUpcoming.size, withUpcoming.map { it.id }.distinct().size)

        // A small library runs short: with every pool song recently played, the batch fills up with
        // older songs, but never the very last song played and never twice in one batch.
        val small = listOf(seed) + (2L..10L).map { track(it, artist = "Artist $it") }
        val allRecent = small.map { it.id }
        val filler = nextRadioBatch(RadioSeed.Song(seed), allRecent, small, ListeningStats(), random = Random(7))
        assertEquals(small.size - 1, filler.size)
        assertTrue(filler.none { it.id == allRecent.last() })
        assertEquals(filler.size, filler.map { it.id }.distinct().size)
        // The seed song can come back in the filler; the very last song played never does.
        repeat(5) { attempt ->
            val one = nextRadioBatch(RadioSeed.Song(seed), allRecent, small, ListeningStats(), random = Random(10 + attempt), limit = 1)
            assertEquals(1, one.size)
            assertTrue(one.single().id != allRecent.last())
        }

        assertTrue(nextRadioBatch(RadioSeed.Song(seed), recentIds, big, ListeningStats(), limit = 0).isEmpty())
        assertTrue(nextRadioBatch(RadioSeed.Song(seed), recentIds, emptyList(), ListeningStats()).isEmpty())
    }

    @Test
    fun nextRadioBatch_endlessWithATwoSongLibrary() {
        val seed = track(1, "Seed", artist = "A")
        val other = track(2, "Other", artist = "B")
        val tracks = listOf(seed, other)
        val queue = radioQueue(RadioSeed.Song(seed), tracks, ListeningStats(), random = Random(3))
        assertEquals(listOf(1L, 2L), queue.map { it.id })
        // Each batch brings back the song that was not played last.
        val recent = ArrayDeque(queue.map { it.id })
        val first = nextRadioBatch(RadioSeed.Song(seed), recent.toList(), tracks, ListeningStats(), random = Random(4))
        assertEquals(listOf(1L), first.map { it.id })
        recent += 1L
        val second = nextRadioBatch(RadioSeed.Song(seed), recent.toList(), tracks, ListeningStats(), random = Random(4))
        assertEquals(listOf(2L), second.map { it.id })
        recent += 2L
        val third = nextRadioBatch(RadioSeed.Song(seed), recent.toList(), tracks, ListeningStats(), random = Random(4))
        assertEquals(listOf(1L), third.map { it.id })
        // The library with a single song has nothing to add.
        assertTrue(nextRadioBatch(RadioSeed.Song(seed), listOf(1L), listOf(seed), ListeningStats()).isEmpty())
        assertEquals(RADIO_RECENT_WINDOW, 24)
    }

    // --- Why this song? -----------------------------------------------------------

    @Test
    fun whyThisSong_freshSongFromBigLibraryGetsAPlainAnswer() {
        val tracks = (1L..60L).map { track(it, title = "Song ${it.toString().padStart(2, '0')}", artist = "Artist $it") }
        val fresh = tracks.last()
        // 60 songs do not all fit in the 40-song Daily Mix, so this one is left out of it.
        val reasons = whyThisSong(fresh, tracks, ListeningStats(), nowSec = 1_000_000)
        assertEquals(WhyKind.Library, reasons.last().kind)
        assertEquals("A song from your library", reasons.last().text)
        assertTrue(reasons.none { it.kind == WhyKind.Liked || it.kind == WhyKind.Plays })
    }

    @Test
    fun whyThisSong_reportsLikesPlaysRecencyMixAndRadio() {
        val tracks = sampleTracks()
        val now = 10_000_000L
        var stats = ListeningStats()
        stats = stats.complete(1, now - 50)
        stats = stats.complete(1, now - 40)
        val reasons = whyThisSong(
            track = tracks[0],
            tracks = tracks,
            stats = stats,
            likedIds = setOf(1L),
            nowSec = now,
            radioLabel = "Rock radio",
        )
        assertEquals(WhyKind.Radio, reasons.first().kind)
        assertEquals("Playing on Rock radio", reasons.first().text)
        assertTrue(reasons.any { it.kind == WhyKind.Liked && it.text == "You liked this song" })
        assertTrue(reasons.any { it.kind == WhyKind.Mix && it.text == "In your Daily Mix for today" })
        assertTrue(reasons.any { it.kind == WhyKind.Plays && it.text == "2 plays · finished 2 times" })
        assertTrue(reasons.any { it.kind == WhyKind.History && it.text == "You played it in the last 14 days" })
        assertTrue(reasons.none { it.kind == WhyKind.Library })
        // Only one mix reason at a time.
        assertEquals(1, reasons.count { it.kind == WhyKind.Mix })
        // limit keeps the first reasons.
        assertEquals(listOf(reasons.first()), whyThisSong(tracks[0], tracks, stats, setOf(1L), nowSec = now, radioLabel = "Rock radio", limit = 1))
        assertTrue(whyThisSong(tracks[0], tracks, stats, nowSec = now, limit = 0).isEmpty())
    }

    @Test
    fun whyThisSong_explainsSameArtistGenreAlbumAndOldPlays() {
        val tracks = listOf(
            track(1, "Played", artist = "Same", album = "Shared", genre = "Rock"),
            track(2, "Other", artist = "Same", album = "Elsewhere", genre = "Jazz"),
            track(3, "SameGenre", artist = "Third", album = "ThirdAlb", genre = "Rock"),
            track(4, "SameAlbum", artist = "Fourth", album = "Shared", genre = "Pop"),
        )
        val now = 10_000_000L
        var stats = ListeningStats()
        stats = stats.complete(1, now - 30L * 24 * 3600)
        val other = whyThisSong(tracks[1], tracks, stats, nowSec = now)
        assertTrue(other.any { it.kind == WhyKind.Artist && it.text == "Same artist as Played" })
        assertTrue(other.none { it.kind == WhyKind.History })
        val genre = whyThisSong(tracks[2], tracks, stats, nowSec = now)
        assertTrue(genre.any { it.kind == WhyKind.Genre && it.text == "Same genre as Played: Rock" })
        val album = whyThisSong(tracks[3], tracks, stats, nowSec = now)
        assertTrue(album.any { it.kind == WhyKind.Album && it.text == "From Shared, which you played" })
    }

    @Test
    fun whyThisSong_marksExcludedSongsAndKeepsTheLibraryAnswer() {
        val tracks = sampleTracks()
        val reasons = whyThisSong(
            track = tracks[0],
            tracks = tracks,
            stats = ListeningStats(),
            exclusions = MixExclusions(albums = setOf("alb1")),
            nowSec = 1_000_000,
        )
        assertTrue(reasons.any { it.kind == WhyKind.Mix && it.text == "Excluded from Daily Mix and Your Mix" })
        assertTrue(reasons.any { it.kind == WhyKind.Library && it.text == "A song from your library" })
        assertTrue(reasons.none { it.kind == WhyKind.Liked || it.kind == WhyKind.Plays || it.kind == WhyKind.Mix && it.text.startsWith("In your") })
    }

    @Test
    fun mixRotationTurnsOverOnceADayAtFiveLocalTime() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        fun at(text: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(text), zone).toInstant().toEpochMilli()
        // Before 05:00 the rotation that started yesterday at 05:00 is still in force.
        assertEquals(at("2026-12-27T05:00"), mixRotationStart(at("2026-12-28T04:59"), zone))
        // At 05:00 sharp the new rotation starts, and it lasts the whole day.
        assertEquals(at("2026-12-28T05:00"), mixRotationStart(at("2026-12-28T05:00"), zone))
        assertEquals(at("2026-12-28T05:00"), mixRotationStart(at("2026-12-28T23:59"), zone))
        // Two moments on the same day are in the same rotation, so a mix does not change between them.
        assertEquals(mixRotationStart(at("2026-12-28T09:00"), zone), mixRotationStart(at("2026-12-28T22:00"), zone))
        assertEquals(86_400_000L, at("2026-12-28T05:00") - at("2026-12-27T05:00"))
    }
}
