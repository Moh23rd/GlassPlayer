package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.backup.BackupCategory
import dev.moh23rd.glassplayer.backup.BackupDocument
import dev.moh23rd.glassplayer.backup.BackupError
import dev.moh23rd.glassplayer.backup.BackupException
import dev.moh23rd.glassplayer.backup.BackupPreferences
import dev.moh23rd.glassplayer.backup.BackupWarning
import dev.moh23rd.glassplayer.backup.BackupWarningCode
import dev.moh23rd.glassplayer.backup.EncryptedPayload
import dev.moh23rd.glassplayer.backup.FavouriteRef
import dev.moh23rd.glassplayer.backup.JsonParseException
import dev.moh23rd.glassplayer.backup.JsonValue
import dev.moh23rd.glassplayer.backup.MAX_RESTORE_HISTORY
import dev.moh23rd.glassplayer.backup.PreferenceBuckets
import dev.moh23rd.glassplayer.backup.RestoreCounts
import dev.moh23rd.glassplayer.backup.RestoreHistoryEntry
import dev.moh23rd.glassplayer.backup.addRestoreHistory
import dev.moh23rd.glassplayer.backup.analyzeBackupText
import dev.moh23rd.glassplayer.backup.backupCategoryOf
import dev.moh23rd.glassplayer.backup.backupErrorMessage
import dev.moh23rd.glassplayer.backup.backupFileName
import dev.moh23rd.glassplayer.backup.backupWarningText
import dev.moh23rd.glassplayer.backup.buildBackupDocument
import dev.moh23rd.glassplayer.backup.decodeRestoreHistory
import dev.moh23rd.glassplayer.backup.decryptBackupPayload
import dev.moh23rd.glassplayer.backup.encodeBackupText
import dev.moh23rd.glassplayer.backup.encodeProtectedBackupText
import dev.moh23rd.glassplayer.backup.encodeRestoreHistory
import dev.moh23rd.glassplayer.backup.encryptBackupPayload
import dev.moh23rd.glassplayer.backup.favouriteRefs
import dev.moh23rd.glassplayer.backup.formatJson
import dev.moh23rd.glassplayer.backup.groupedWarnings
import dev.moh23rd.glassplayer.backup.matchLikedSongs
import dev.moh23rd.glassplayer.backup.parseJson
import dev.moh23rd.glassplayer.backup.preferenceBuckets
import dev.moh23rd.glassplayer.backup.restoreCountsSummary
import dev.moh23rd.glassplayer.backup.sanitizeEncryptedPayload
import dev.moh23rd.glassplayer.bookmarks.Bookmark
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.playback.CrossfadeCurve
import dev.moh23rd.glassplayer.playback.CrossfadeRule
import dev.moh23rd.glassplayer.playback.EqualizerSettings
import dev.moh23rd.glassplayer.playlist.Playlist
import dev.moh23rd.glassplayer.playlist.SmartPlaylist
import dev.moh23rd.glassplayer.playlist.SmartRules
import dev.moh23rd.glassplayer.playlist.SmartSort
import dev.moh23rd.glassplayer.playlist.encodePlaylists
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.stats.ListeningStats
import dev.moh23rd.glassplayer.stats.recordListen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException
import java.time.ZoneOffset

/** Segment 18: plain and passphrase-protected backups, validation, grouped warnings, matching likes and restore history. */
class Segment18Test {

    // --- JSON reader and writer -----------------------------------------------------

    @Test
    fun jsonRoundTripHandlesEscapesNumbersAndNesting() {
        val value = objectOf(
            "text" to JsonValue.Str("Line 1\n\"quoted\" \\ slash \t café 日本語 \u0001"),
            "int" to JsonValue.Num("42"),
            "negative" to JsonValue.Num("-7"),
            "decimal" to JsonValue.Num("1.25"),
            "exponent" to JsonValue.Num("6.02e23"),
            "long" to JsonValue.Num("9000000000"),
            "yes" to JsonValue.Bool(true),
            "no" to JsonValue.Bool(false),
            "nothing" to JsonValue.Null,
            "list" to JsonValue.Arr(listOf(JsonValue.Num("1"), JsonValue.Str("two"), JsonValue.Bool(false))),
            "nested" to objectOf("emptyObject" to JsonValue.Obj(), "emptyList" to JsonValue.Arr(emptyList())),
        )
        val text = formatJson(value)
        val parsed = parseJson(text)
        assertEquals(value, parsed)
        val obj = parsed as JsonValue.Obj
        assertEquals("Line 1\n\"quoted\" \\ slash \t café 日本語 \u0001", (obj.values["text"] as JsonValue.Str).value)
        assertEquals(42, (obj.values["int"] as JsonValue.Num).toIntOrNull())
        assertEquals(9_000_000_000L, (obj.values["long"] as JsonValue.Num).toLongOrNull())
        assertEquals(1.25f, (obj.values["decimal"] as JsonValue.Num).toFloatOrNull()!!, 0f)
        assertEquals(9000000000L, (obj.values["long"] as JsonValue.Num).toLongOrNull())
        assertNull((obj.values["decimal"] as JsonValue.Num).toLongOrNull())
        assertNull((obj.values["exponent"] as JsonValue.Num).toIntOrNull())
    }

    @Test
    fun jsonParserAcceptsByteOrderMarkAndWhitespace() {
        val parsed = parseJson("\uFEFF \n\t { \"a\" : [ 1, 2, true, null ] } \r\n")
        assertEquals(JsonValue.Arr(listOf(JsonValue.Num("1"), JsonValue.Num("2"), JsonValue.Bool(true), JsonValue.Null)), (parsed as JsonValue.Obj).values["a"])
    }

    @Test
    fun jsonParserRejectsMalformedText() {
        val bad = listOf(
            "",
            "{",
            "{\"a\":1,}",
            "{\"a\" 1}",
            "[1 2]",
            "\"bad\\q\"",
            "true false",
            "{\"a\":1,\"a\":2}",
            "[01]",
            "[1.]",
            "[+1]",
            "{'a':1}",
        )
        bad.forEach { text ->
            expectError<JsonParseException>("should reject $text") { parseJson(text) }
        }
    }

    // --- Backup document round trip and validation ----------------------------------

    @Test
    fun plainBackupRoundTripPreservesEveryGroup() {
        val document = sampleDocument()
        val analysis = analyzeBackupText(encodeBackupText(document), null, sampleLibrary())
        assertFalse(analysis.encrypted)
        assertEquals(document, analysis.document)
        assertEquals(setOf(1L), analysis.matchedLikedIds)
        assertEquals(RestoreCounts(preferences = 10, playlists = 2, favourites = 1, bookmarks = 1, lyrics = 2, transitions = 1, stats = 2), analysis.counts)
        assertEquals(listOf(BackupWarning(BackupWarningCode.LikedUnmatched, 1)), analysis.warnings)
        assertEquals(1, analysis.warningCount)
    }

    @Test
    fun emptyBackupRoundTripHasNoWarningsAndZeroCounts() {
        val text = encodeBackupText(BackupDocument())
        assertTrue(text.contains("\"format\": \"glass-player-backup\""))
        val analysis = analyzeBackupText(text, null, sampleLibrary())
        assertEquals(BackupDocument(), analysis.document)
        assertTrue(analysis.warnings.isEmpty())
        assertEquals(0, analysis.warningCount)
        assertEquals(RestoreCounts(), analysis.counts)
        assertTrue(analysis.matchedLikedIds.isEmpty())
        assertFalse(analysis.encrypted)
    }

    @Test
    fun plainBackupIgnoresAnyPassphrase() {
        val document = sampleDocument()
        val analysis = analyzeBackupText(encodeBackupText(document), "not used", sampleLibrary())
        assertFalse(analysis.encrypted)
        assertEquals(document, analysis.document)
    }

    @Test
    fun protectedBackupRoundTripNeedsAndUsesThePassphrase() {
        val document = sampleDocument()
        val text = encodeProtectedBackupText(document, "open sesame", iterations = 10_000)
        assertTrue(text.contains("\"format\": \"glass-player-backup-protected\""))
        assertFalse(text.contains("Blue Hour"))
        val analysis = analyzeBackupText(text, "open sesame", sampleLibrary())
        assertTrue(analysis.encrypted)
        assertEquals(document, analysis.document)
        assertEquals(setOf(1L), analysis.matchedLikedIds)
        assertEquals(analysis.counts, analyzeBackupText(encodeBackupText(document), null, sampleLibrary()).counts)
    }

    @Test
    fun protectedBackupNeedsAPassphraseWhenNoneIsGiven() {
        val text = encodeProtectedBackupText(sampleDocument(), "secret", iterations = 10_000)
        expectBackupError(BackupError.PassphraseRequired) { analyzeBackupText(text, null, sampleLibrary()) }
        expectBackupError(BackupError.PassphraseRequired) { analyzeBackupText(text, "", sampleLibrary()) }
    }

    @Test
    fun protectedBackupRejectsWrongPassphraseAndDamagedData() {
        val text = encodeProtectedBackupText(sampleDocument(), "secret", iterations = 10_000)
        expectBackupError(BackupError.WrongPassphraseOrDamaged) { analyzeBackupText(text, "wrong", sampleLibrary()) }

        val tamperedData = mutateRoot(text) { root ->
            val current = (root.values["data"] as JsonValue.Str).value
            val flipped = if (current.first() == 'A') "B" + current.drop(1) else "A" + current.drop(1)
            root.values["data"] = JsonValue.Str(flipped)
        }
        expectBackupError(BackupError.WrongPassphraseOrDamaged) { analyzeBackupText(tamperedData, "secret", sampleLibrary()) }

        val tamperedVersion = mutateRoot(text) { root ->
            val current = (root.values["iv"] as JsonValue.Str).value
            val flipped = if (current.first() == 'A') "B" + current.drop(1) else "A" + current.drop(1)
            root.values["iv"] = JsonValue.Str(flipped)
        }
        expectBackupError(BackupError.WrongPassphraseOrDamaged) { analyzeBackupText(tamperedVersion, "secret", sampleLibrary()) }
    }

    @Test
    fun protectedBackupUsesAFreshSaltAndIvEveryTime() {
        val document = sampleDocument()
        val first = encodeProtectedBackupText(document, "secret", iterations = 10_000)
        val second = encodeProtectedBackupText(document, "secret", iterations = 10_000)
        assertNotEquals(first, second)
        val firstRoot = parseJson(first) as JsonValue.Obj
        val secondRoot = parseJson(second) as JsonValue.Obj
        assertNotEquals(firstRoot.values["salt"], secondRoot.values["salt"])
        assertNotEquals(firstRoot.values["iv"], secondRoot.values["iv"])
        assertNotEquals(firstRoot.values["data"], secondRoot.values["data"])
        assertEquals(document, analyzeBackupText(first, "secret", sampleLibrary()).document)
        assertEquals(document, analyzeBackupText(second, "secret", sampleLibrary()).document)
    }

    @Test
    fun protectedBackupRejectsBadEnvelopes() {
        val text = encodeProtectedBackupText(sampleDocument(), "secret", iterations = 10_000)
        val badIterations = mutateRoot(text) { root -> root.values["iterations"] = JsonValue.Num("5") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(badIterations, "secret", sampleLibrary()) }
        val badCipher = mutateRoot(text) { root -> root.values["cipher"] = JsonValue.Str("NONE") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(badCipher, "secret", sampleLibrary()) }
        val badSalt = mutateRoot(text) { root -> root.values["salt"] = JsonValue.Str("not base64!") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(badSalt, "secret", sampleLibrary()) }
        val shortSalt = mutateRoot(text) { root -> root.values["salt"] = JsonValue.Str("AAAA") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(shortSalt, "secret", sampleLibrary()) }
        val missingData = mutateRoot(text) { root -> root.values.remove("data") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(missingData, "secret", sampleLibrary()) }
        val wrongOuterVersion = mutateRoot(text) { root -> root.values["version"] = JsonValue.Num("2") }
        expectBackupError(BackupError.UnsupportedVersion) { analyzeBackupText(wrongOuterVersion, "secret", sampleLibrary()) }
    }

    @Test
    fun cryptoPayloadValidationAndRoundTrip() {
        val payload = encryptBackupPayload("hello backup", "pass phrase", iterations = 10_000)
        assertEquals(10_000, payload.iterations)
        assertNotNull(sanitizeEncryptedPayload(payload))
        assertEquals("hello backup", decryptBackupPayload(payload, "pass phrase"))
        assertNull(sanitizeEncryptedPayload(payload.copy(iterations = 1)))
        assertNull(sanitizeEncryptedPayload(payload.copy(saltBase64 = "AAAA")))
        assertNull(sanitizeEncryptedPayload(payload.copy(dataBase64 = "AAAA")))
        assertNull(sanitizeEncryptedPayload(payload.copy(ivBase64 = "***")))
        expectError<GeneralSecurityException>("wrong passphrase") {
            decryptBackupPayload(payload, "other phrase")
        }
        expectError<IllegalArgumentException>("bad payload") {
            decryptBackupPayload(payload.copy(iterations = 1), "pass phrase")
        }
    }

    @Test
    fun invalidBackupFilesAreRejected() {
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText("not json at all", null, emptyList()) }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText("[]", null, emptyList()) }
        expectBackupError(BackupError.NotBackup) { analyzeBackupText("{\"format\":\"some-other-app\"}", null, emptyList()) }
        expectBackupError(BackupError.NotBackup) { analyzeBackupText("{\"hello\":1}", null, emptyList()) }

        val plain = encodeBackupText(sampleDocument())
        val version2 = mutateRoot(plain) { root -> root.values["version"] = JsonValue.Num("2") }
        expectBackupError(BackupError.UnsupportedVersion) { analyzeBackupText(version2, null, emptyList()) }
        val version0 = mutateRoot(plain) { root -> root.values["version"] = JsonValue.Num("0") }
        expectBackupError(BackupError.UnsupportedVersion) { analyzeBackupText(version0, null, emptyList()) }
        val noVersion = mutateRoot(plain) { root -> root.values.remove("version") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(noVersion, null, emptyList()) }

        listOf("preferences", "playlists", "favourites", "bookmarks", "lyrics", "transitions", "stats").forEach { key ->
            val missing = mutateRoot(plain) { root -> root.values.remove(key) }
            expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(missing, null, emptyList()) }
        }
        val wrongBookmarks = mutateRoot(plain) { root -> root.values["bookmarks"] = JsonValue.Num("3") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(wrongBookmarks, null, emptyList()) }
        val wrongFavourites = mutateRoot(plain) { root -> root.values["favourites"] = JsonValue.Str("none") }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(wrongFavourites, null, emptyList()) }
        val noSettings = mutateRoot(plain) { root ->
            val preferences = root.values["preferences"] as JsonValue.Obj
            preferences.values.remove("settings")
        }
        expectBackupError(BackupError.InvalidFormat) { analyzeBackupText(noSettings, null, emptyList()) }
    }

    // --- Likes matching -------------------------------------------------------------

    @Test
    fun likesMatchTitleArtistAndAlbum() {
        val library = sampleLibrary()
        val match = matchLikedSongs(
            listOf(
                FavouriteRef(99L, "Blue Hour", "Nova", "Night Drive"),
                FavouriteRef(98L, "  blue   hour ", "NOVA", "night drive"),
                FavouriteRef(97L, "Blue Hour", "Nova", "Another Album"),
                FavouriteRef(93L, "Blue Hour", "Nova", "Other Album"),
                FavouriteRef(96L, "Blue Hour", "Someone Else", "Night Drive"),
                FavouriteRef(95L, "Blue Hour", "Nova", "Missing Album"),
                FavouriteRef(94L, "Not Here", "Nova", "Night Drive"),
            ),
            library,
        )
        assertEquals(setOf(1L, 4L), match.matchedIds)
        assertEquals(3, match.matchedEntries)
        assertEquals(4, match.unmatchedEntries)
        assertEquals(0, match.missingDetailsEntries)
    }

    @Test
    fun likesMatchEveryDuplicateSongAndBlankAlbums() {
        val library = listOf(
            track(10L, "Same Song", "Same Artist", ""),
            track(11L, "same song", "same artist", " "),
            track(12L, "Same Song", "Same Artist", "Different"),
        )
        val match = matchLikedSongs(listOf(FavouriteRef(1L, "Same Song", "Same Artist", "")), library)
        assertEquals(setOf(10L, 11L), match.matchedIds)
        assertEquals(1, match.matchedEntries)
        assertEquals(0, match.unmatchedEntries)
    }

    @Test
    fun likesWithoutTitleOrArtistAreReportedAsMissingDetails() {
        val match = matchLikedSongs(
            listOf(
                FavouriteRef(1L, "", "Nova", "Night Drive"),
                FavouriteRef(2L, "Blue Hour", " ", "Night Drive"),
                FavouriteRef(3L, "Blue Hour", "Nova", "Night Drive"),
            ),
            sampleLibrary(),
        )
        assertEquals(setOf(1L), match.matchedIds)
        assertEquals(1, match.matchedEntries)
        assertEquals(2, match.missingDetailsEntries)
        assertEquals(0, match.unmatchedEntries)
    }

    @Test
    fun favouriteRefsStoreSongDetailsAndKeepUnknownSongs() {
        val refs = favouriteRefs(setOf(1L, 2L, 99L), sampleLibrary())
        assertEquals(
            listOf(
                FavouriteRef(1L, "Blue Hour", "Nova", "Night Drive"),
                FavouriteRef(2L, "Red Sky", "Nova", "Night Drive"),
                FavouriteRef(99L, "", "", ""),
            ),
            refs,
        )
    }

    @Test
    fun buildBackupDocumentUsesLikedSongDetails() {
        val document = buildBackupDocument(
            nowSec = 1_766_580_000L,
            appVersion = "1.1",
            preferences = BackupPreferences(language = "de"),
            playlists = sampleDocument().playlists,
            smartPlaylists = sampleDocument().smartPlaylists,
            likedIds = setOf(1L, 99L),
            library = sampleLibrary(),
            bookmarks = sampleDocument().bookmarks,
            lyrics = sampleDocument().lyrics,
            transitions = sampleDocument().transitions,
            stats = sampleDocument().stats,
        )
        assertEquals(
            listOf(
                FavouriteRef(1L, "Blue Hour", "Nova", "Night Drive"),
                FavouriteRef(99L, "", "", ""),
            ),
            document.favourites,
        )
        assertEquals("1.1", document.appVersion)
        assertEquals(1_766_580_000L, document.createdAtSec)
        assertEquals("de", document.preferences.language)
    }

    // --- Validation warnings ---------------------------------------------------------

    @Test
    fun analysisGroupsMissingSongsForEveryDataGroup() {
        val base = sampleDocument()
        val document = base.copy(
            playlists = listOf(base.playlists.first().copy(trackIds = listOf(1L, 900L, 901L))),
            favourites = listOf(FavouriteRef(1L, "Blue Hour", "Nova", "Night Drive"), FavouriteRef(2L, "Gone", "Nobody", "None")),
            bookmarks = listOf(
                Bookmark(1L, 1L, 10_000L, "Here", 1L),
                Bookmark(2L, 800L, 20_000L, "Gone", 2L),
                Bookmark(3L, 800L, 30_000L, "Gone again", 3L),
            ),
            lyrics = mapOf(1L to "Here", 700L to "Gone"),
            transitions = listOf(
                CrossfadeRule(1L, 2L, "Blue Hour", "Red Sky", 4_000),
                CrossfadeRule(1L, 600L, "Blue Hour", "Gone", 2_000),
            ),
            stats = recordListen(ListeningStats(), 500L, 1000L, 120_000L, 200_000L, auto = true),
        )
        val analysis = analyzeBackupText(encodeBackupText(document), null, sampleLibrary())
        assertEquals(2, count(analysis.warnings, BackupWarningCode.PlaylistMissingTracks))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.LikedUnmatched))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.BookmarkMissingTracks))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.LyricsMissingTracks))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.TransitionMissingTracks))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.StatsMissingTracks))
        assertEquals(setOf(1L), analysis.matchedLikedIds)
        assertEquals(1, analysis.counts.favourites)
    }

    @Test
    fun decodeReportsSkippedRecordsAndInvalidEntries() {
        val base = sampleDocument()
        val mutated = mutatePlain(base) { root ->
            val preferences = root.values["preferences"] as JsonValue.Obj
            val settings = preferences.values["settings"] as JsonValue.Obj
            val ints = settings.values["ints"] as JsonValue.Obj
            ints.values["bad_int"] = JsonValue.Str("oops")
            preferences.values["ux"] = JsonValue.Num("12")

            val playlists = root.values["playlists"] as JsonValue.Obj
            playlists.values["regular"] = JsonValue.Str(encodePlaylists(base.playlists) + "\nP\nname=Broken")

            val favourites = root.values["favourites"] as JsonValue.Arr
            root.values["favourites"] = JsonValue.Arr(
                favourites.values + listOf(
                    JsonValue.Str("bad entry"),
                    objectOf("title" to JsonValue.Str("Only a title")),
                ),
            )
            root.values["bookmarks"] = JsonValue.Str(root.textValue("bookmarks") + "\nBAD|1|2")
            root.values["lyrics"] = JsonValue.Str(root.textValue("lyrics") + "\nnot-a-record")
            root.values["transitions"] = JsonValue.Str(root.textValue("transitions") + "\nbad|line")
            root.values["stats"] = JsonValue.Str(root.textValue("stats") + "\nE|bad|1|2|X")
        }
        val analysis = analyzeBackupText(mutated, null, sampleLibrary())
        assertEquals(2, count(analysis.warnings, BackupWarningCode.PreferencesSkipped))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.PlaylistInvalidEntries))
        assertEquals(2, count(analysis.warnings, BackupWarningCode.LikedInvalidEntries))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.BookmarkInvalidEntries))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.LyricsInvalidEntries))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.TransitionInvalidEntries))
        assertEquals(1, count(analysis.warnings, BackupWarningCode.StatsInvalidEntries))
        // The good entries still decode and the bad ones are skipped.
        assertEquals(base.bookmarks, analysis.document.bookmarks)
        assertEquals(base.lyrics, analysis.document.lyrics)
        assertEquals(base.transitions, analysis.document.transitions)
        assertEquals(base.stats, analysis.document.stats)
        assertEquals(base.playlists, analysis.document.playlists)
        assertEquals(2, analysis.document.favourites.size)
        assertEquals(3000, analysis.document.preferences.settings.ints["crossfade_ms"])
        assertNull(analysis.document.preferences.settings.ints["bad_int"])
        assertEquals("", analysis.document.preferences.ux)
    }

    @Test
    fun duplicatePlaylistsAreSkippedAndReported() {
        val base = sampleDocument()
        val withDuplicate = encodePlaylists(base.playlists + base.playlists.first().copy(name = "Copy"))
        val text = mutatePlain(base) { root ->
            val playlists = root.values["playlists"] as JsonValue.Obj
            playlists.values["regular"] = JsonValue.Str(withDuplicate)
        }
        val analysis = analyzeBackupText(text, null, sampleLibrary())
        assertEquals(1, analysis.document.playlists.size)
        assertEquals(base.playlists.first().name, analysis.document.playlists.first().name)
        assertEquals(1, count(analysis.warnings, BackupWarningCode.PlaylistDuplicates))
        assertEquals(0, count(analysis.warnings, BackupWarningCode.PlaylistInvalidEntries))
    }

    @Test
    fun invalidPreferenceBucketsAreReportedTogether() {
        val mutated = mutatePlain(sampleDocument()) { root ->
            val preferences = root.values["preferences"] as JsonValue.Obj
            val settings = preferences.values["settings"] as JsonValue.Obj
            (settings.values["strings"] as JsonValue.Obj).values["bad_string"] = JsonValue.Num("1")
            (settings.values["ints"] as JsonValue.Obj).values["bad_int"] = JsonValue.Num("1.5")
            (settings.values["longs"] as JsonValue.Obj).values["bad_long"] = JsonValue.Str("big")
            (settings.values["floats"] as JsonValue.Obj).values["bad_float"] = JsonValue.Bool(true)
            (settings.values["booleans"] as JsonValue.Obj).values["bad_bool"] = JsonValue.Str("yes")
            preferences.values["widgets"] = JsonValue.Num("12")
        }
        val analysis = analyzeBackupText(mutated, null, sampleLibrary())
        // Five wrong values inside the buckets plus one wrong extra section.
        assertEquals(6, count(analysis.warnings, BackupWarningCode.PreferencesSkipped))
        assertEquals(3_000, analysis.document.preferences.settings.ints["crossfade_ms"])
        assertNull(analysis.document.preferences.settings.ints["bad_int"])
        assertTrue(analysis.document.preferences.settings.strings.containsKey("theme_mode"))
        assertFalse(analysis.document.preferences.settings.strings.containsKey("bad_string"))
    }

    @Test
    fun groupedWarningsMergeCountsDropZeroAndOrderByCategory() {
        val warnings = listOf(
            BackupWarning(BackupWarningCode.StatsMissingTracks, 2),
            BackupWarning(BackupWarningCode.LikedUnmatched, 1),
            BackupWarning(BackupWarningCode.PreferencesSkipped, 0),
            BackupWarning(BackupWarningCode.LikedUnmatched, 2),
            BackupWarning(BackupWarningCode.LikedMissingDetails, 1),
            BackupWarning(BackupWarningCode.PreferencesSkipped, 3),
            BackupWarning(BackupWarningCode.PlaylistMissingTracks, 1),
            BackupWarning(BackupWarningCode.BookmarkMissingTracks, 1),
        )
        val groups = groupedWarnings(warnings)
        assertEquals(
            listOf(
                BackupCategory.Preferences,
                BackupCategory.Playlists,
                BackupCategory.Favourites,
                BackupCategory.Bookmarks,
                BackupCategory.Stats,
            ),
            groups.map { it.category },
        )
        assertEquals(listOf(BackupWarning(BackupWarningCode.PreferencesSkipped, 3)), groups[0].warnings)
        assertEquals(listOf(BackupWarning(BackupWarningCode.PlaylistMissingTracks, 1)), groups[1].warnings)
        assertEquals(
            listOf(
                BackupWarning(BackupWarningCode.LikedMissingDetails, 1),
                BackupWarning(BackupWarningCode.LikedUnmatched, 3),
            ),
            groups[2].warnings,
        )
        assertEquals(listOf(BackupWarning(BackupWarningCode.BookmarkMissingTracks, 1)), groups[3].warnings)
        assertEquals(listOf(BackupWarning(BackupWarningCode.StatsMissingTracks, 2)), groups[4].warnings)
        assertTrue(groupedWarnings(listOf(BackupWarning(BackupWarningCode.PlaylistMissingTracks, 0))).isEmpty())
        assertTrue(groupedWarnings(emptyList()).isEmpty())
    }

    @Test
    fun everyWarningHasACategoryAndText() {
        BackupWarningCode.entries.forEach { code ->
            assertNotNull(backupCategoryOf(code))
            assertTrue(backupWarningText(code, 4).contains("4"))
            assertTrue(backupWarningText(code, 4).isNotBlank())
        }
        assertEquals(BackupCategory.Favourites, backupCategoryOf(BackupWarningCode.LikedUnmatched))
        assertEquals(BackupCategory.Transitions, backupCategoryOf(BackupWarningCode.TransitionMissingTracks))
        assertEquals("Playlist songs not in your library: 3", backupWarningText(BackupWarningCode.PlaylistMissingTracks, 3))
    }

    @Test
    fun everyBackupErrorHasAMessage() {
        BackupError.entries.forEach { error ->
            assertTrue(backupErrorMessage(error).isNotBlank())
        }
    }

    // --- Preferences, names and history ----------------------------------------------

    @Test
    fun preferenceBucketsKeepTypesAndLeaveOutExcludedUnsupportedValues() {
        val all = mapOf<String, Any?>(
            "name" to "Glass",
            "note" to "",
            "count" to 3,
            "big" to 9_000_000_000L,
            "speed" to 1.25f,
            "on" to true,
            "off" to false,
            "liked_tracks" to "1,2",
            "last_queue" to "queue",
            "not_finite" to Float.NaN,
            "unsupported" to setOf("a", "b"),
        )
        val buckets = preferenceBuckets(all, setOf("liked_tracks", "last_queue"))
        assertEquals(mapOf("name" to "Glass", "note" to ""), buckets.strings)
        assertEquals(mapOf("count" to 3), buckets.ints)
        assertEquals(mapOf("big" to 9_000_000_000L), buckets.longs)
        assertEquals(mapOf("speed" to 1.25f), buckets.floats)
        assertEquals(mapOf("on" to true, "off" to false), buckets.booleans)
        assertEquals(7, buckets.size)
        assertFalse(buckets.strings.containsKey("liked_tracks"))
        assertFalse(buckets.strings.containsKey("last_queue"))
        assertFalse(buckets.strings.containsKey("unsupported"))
        assertEquals(
            PreferenceBuckets(
                strings = mapOf("note" to "Line\n\"quoted\" \\ café 日本語"),
                ints = mapOf("count" to 3),
                floats = mapOf("speed" to 1.25f),
                booleans = mapOf("on" to true),
            ),
            bucketsOf(
                PreferenceBuckets(
                    strings = mapOf("note" to "Line\n\"quoted\" \\ café 日本語"),
                    ints = mapOf("count" to 3),
                    floats = mapOf("speed" to 1.25f),
                    booleans = mapOf("on" to true),
                ),
            ),
        )
    }

    @Test
    fun backupPreferencesCountSettingsAndNonEmptyExtraSections() {
        assertEquals(0, BackupPreferences().restoredValueCount)
        val prefs = BackupPreferences(
            settings = PreferenceBuckets(strings = mapOf("a" to "1"), booleans = mapOf("b" to true)),
            ux = "ux",
            experimental = "",
            widgets = "widgets",
            language = "",
        )
        assertEquals(4, prefs.restoredValueCount)
    }

    @Test
    fun backupExcludedKeysCoverCachesSessionStateDataAndLikes() {
        val excluded = AppSettings.backupExcludedKeys
        listOf(
            "last_queue", "art_palette_cache", "analysed_loudness", "liked_tracks",
            "shuffle_enabled", "shuffle_original_order",
            "playlists", "smart_playlists", "listening_stats", "bookmarks", "imported_lyrics", "crossfade_rules",
        ).forEach { key -> assertTrue("missing excluded key $key", key in excluded) }
        assertEquals(12, excluded.size)
        assertEquals("glass_player_settings", AppSettings.PREFS_NAME)
    }

    @Test
    fun backupFileNameUsesTheTimestamp() {
        assertEquals("glass-player-backup-19700101-000000.json", backupFileName(0L, ZoneOffset.UTC))
        assertEquals("glass-player-backup-20261224-153000.json", backupFileName(1_798_126_200_000L, ZoneOffset.UTC))
        assertTrue(backupFileName(0L).matches(Regex("glass-player-backup-\\d{8}-\\d{6}\\.json")))
    }

    @Test
    fun restoreHistoryKeepsNewestFirstWithinTheLimit() {
        val entries = (1..MAX_RESTORE_HISTORY + 5).map { index ->
            RestoreHistoryEntry(
                atSec = 1_000L + index,
                source = "backup-$index.json",
                encrypted = index % 2 == 0,
                counts = RestoreCounts(preferences = index),
                warningCount = index % 3,
            )
        }.fold(emptyList<RestoreHistoryEntry>()) { list, entry -> addRestoreHistory(list, entry) }
        assertEquals(MAX_RESTORE_HISTORY, entries.size)
        assertEquals(1_000L + MAX_RESTORE_HISTORY + 5, entries.first().atSec)
        assertEquals(1_000L + 6, entries.last().atSec)
        assertTrue(entries.zipWithNext().all { (a, b) -> a.atSec > b.atSec })
    }

    @Test
    fun restoreHistoryRoundTripsAndSkipsBrokenEntries() {
        val entries = listOf(
            RestoreHistoryEntry(
                atSec = 1_766_580_000L,
                source = "glass player backup.json",
                encrypted = true,
                counts = RestoreCounts(preferences = 10, playlists = 2, favourites = 3, bookmarks = 1, lyrics = 2, transitions = 4, stats = 5),
                warningCount = 3,
            ),
            RestoreHistoryEntry(
                atSec = 1_766_590_000L,
                source = "plain.json",
                encrypted = false,
                counts = RestoreCounts(preferences = 1),
                warningCount = 0,
            ),
        )
        val text = encodeRestoreHistory(entries)
        assertEquals(entries, decodeRestoreHistory(text))
        assertTrue(decodeRestoreHistory(null).isEmpty())
        assertTrue(decodeRestoreHistory("").isEmpty())
        assertTrue(decodeRestoreHistory("not json").isEmpty())
        assertTrue(decodeRestoreHistory("{}").isEmpty())
        assertTrue(decodeRestoreHistory("[1, \"x\", {\"atSec\": 5}]").isEmpty())

        val mixed = formatJson(
            JsonValue.Arr(
                listOf(
                    JsonValue.Str("bad"),
                    objectOf("atSec" to JsonValue.Num("10"), "source" to JsonValue.Str("ok.json")),
                    objectOf("atSec" to JsonValue.Num("-5"), "source" to JsonValue.Str("bad-time.json")),
                    objectOf(
                        "atSec" to JsonValue.Num("20"),
                        "source" to JsonValue.Str("with-counts.json"),
                        "encrypted" to JsonValue.Bool(true),
                        "warningCount" to JsonValue.Num("2"),
                        "counts" to objectOf(
                            "preferences" to JsonValue.Num("7"),
                            "favourites" to JsonValue.Num("4"),
                            "stats" to JsonValue.Str("bad"),
                        ),
                    ),
                ),
            ),
        )
        val decoded = decodeRestoreHistory(mixed)
        assertEquals(2, decoded.size)
        assertEquals("ok.json", decoded[0].source)
        assertFalse(decoded[0].encrypted)
        assertEquals(RestoreCounts(), decoded[0].counts)
        assertEquals("with-counts.json", decoded[1].source)
        assertTrue(decoded[1].encrypted)
        assertEquals(2, decoded[1].warningCount)
        assertEquals(RestoreCounts(preferences = 7, favourites = 4), decoded[1].counts)
    }

    @Test
    fun restoreCountsSummaryListsEveryGroup() {
        val summary = restoreCountsSummary(
            RestoreCounts(preferences = 10, playlists = 2, favourites = 3, bookmarks = 1, lyrics = 2, transitions = 4, stats = 5),
        )
        assertEquals(
            "Preferences 10 · Playlists 2 · Likes 3 · Bookmarks 1 · Lyrics 2 · Transitions 4 · Stats 5",
            summary,
        )
        assertTrue(restoreCountsSummary(RestoreCounts()).contains("Stats 0"))
    }

    // --- Helpers ---------------------------------------------------------------------

    private fun count(warnings: List<BackupWarning>, code: BackupWarningCode): Int =
        warnings.filter { it.code == code }.sumOf { it.count }

    private fun track(id: Long, title: String, artist: String, album: String): Track = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        dateAddedSec = 1_000L,
    )

    private fun sampleLibrary(): List<Track> = listOf(
        track(1L, "Blue Hour", "Nova", "Night Drive"),
        track(2L, "Red Sky", "Nova", "Night Drive"),
        track(3L, "Green", "Echo", "Field"),
        track(4L, "Blue Hour", "Nova", "Other Album"),
    )

    private fun sampleDocument(): BackupDocument = BackupDocument(
        createdAtSec = 1_766_580_000L,
        appVersion = "1.1",
        preferences = BackupPreferences(
            settings = PreferenceBuckets(
                strings = mapOf("theme_mode" to "Dark", "note" to "Line 1\n\"quoted\" \\ slash"),
                ints = mapOf("crossfade_ms" to 3_000),
                longs = mapOf("big" to 9_000_000_000L),
                floats = mapOf("playback_speed" to 1.25f),
                booleans = mapOf("amoled_black" to true),
            ),
            ux = "ux_settings_text",
            experimental = "waveform=1;recorder=0",
            widgets = "widget_settings_text",
            language = "de",
        ),
        playlists = listOf(
            Playlist(
                id = "p-1",
                name = "Road & Night",
                trackIds = listOf(1L, 2L),
                coverColor = 0xFF64B5F6.toInt(),
                eq = EqualizerSettings(enabled = true, preset = -1, bandLevelsMb = listOf<Short>(100, -50)),
                m3uUri = "content://m3u/1",
                createdAt = 10L,
                updatedAt = 20L,
            ),
        ),
        smartPlaylists = listOf(
            SmartPlaylist(
                id = "s-1",
                name = "Liked Rock",
                rules = SmartRules(
                    artist = "Nova",
                    likedOnly = true,
                    minDurationSec = 60,
                    maxDurationSec = 300,
                    limit = 10,
                    sort = SmartSort.Recent,
                ),
                createdAt = 30L,
                updatedAt = 40L,
            ),
        ),
        favourites = listOf(
            FavouriteRef(99L, "Blue Hour", "Nova", "Night Drive"),
            FavouriteRef(100L, "Missing Song", "Nobody", "None"),
        ),
        bookmarks = listOf(Bookmark(id = 1L, trackId = 1L, positionMs = 30_000L, label = "Chorus", createdAtSec = 500L)),
        lyrics = mapOf(1L to "[00:01.00]Hello\n[00:02.00]World", 2L to "Plain lyrics"),
        transitions = listOf(
            CrossfadeRule(
                fromId = 1L,
                toId = 2L,
                fromTitle = "Blue Hour",
                toTitle = "Red Sky",
                durationMs = 4_000,
                curve = CrossfadeCurve.Smooth,
            ),
        ),
        stats = recordListen(
            recordListen(ListeningStats(), 1L, 1_000L, 120_000L, 200_000L, auto = true),
            2L,
            1_100L,
            5_000L,
            200_000L,
            auto = false,
        ),
    )

    private fun objectOf(vararg pairs: Pair<String, JsonValue>): JsonValue.Obj {
        val values = LinkedHashMap<String, JsonValue>()
        pairs.forEach { (key, value) -> values[key] = value }
        return JsonValue.Obj(values)
    }

    private fun JsonValue.Obj.textValue(key: String): String = (values[key] as JsonValue.Str).value

    private fun mutateRoot(text: String, change: (JsonValue.Obj) -> Unit): String {
        val root = parseJson(text) as JsonValue.Obj
        change(root)
        return formatJson(root)
    }

    private fun mutatePlain(document: BackupDocument, change: (JsonValue.Obj) -> Unit): String =
        mutateRoot(encodeBackupText(document), change)

    /** Encodes and decodes preferences through a small backup to prove the buckets round-trip. */
    private fun bucketsOf(buckets: PreferenceBuckets): PreferenceBuckets {
        val document = BackupDocument(preferences = BackupPreferences(settings = buckets))
        return analyzeBackupText(encodeBackupText(document), null, emptyList()).document.preferences.settings
    }

    private fun expectBackupError(expected: BackupError, block: () -> Unit) {
        val error = expectError<BackupException>("expected BackupException($expected)") { block() }
        assertEquals(expected, error.error)
    }

    private inline fun <reified T : Throwable> expectError(message: String, block: () -> Unit): T {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return e
            throw AssertionError("$message, got ${e.javaClass.simpleName}: ${e.message}", e)
        }
        throw AssertionError("$message, but nothing was thrown")
    }
}
