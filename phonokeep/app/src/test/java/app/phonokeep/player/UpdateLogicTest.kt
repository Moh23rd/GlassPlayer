package app.phonokeep.player

import app.phonokeep.player.update.CHECK_INTERVAL_MS
import app.phonokeep.player.update.FOREGROUND_CHECK_INTERVAL_MS
import app.phonokeep.player.update.REMIND_INTERVAL_MS
import app.phonokeep.player.update.remindAt
import app.phonokeep.player.update.JsonReader
import app.phonokeep.player.update.ReleaseAsset
import app.phonokeep.player.update.UpdateApk
import app.phonokeep.player.update.UpdateCheck
import app.phonokeep.player.update.UpdateManifest
import app.phonokeep.player.update.UpdatePhase
import app.phonokeep.player.update.cleanNotes
import app.phonokeep.player.update.decideUpdate
import app.phonokeep.player.update.downloadFraction
import app.phonokeep.player.update.isAllowedDownloadUrl
import app.phonokeep.player.update.notesForLanguage
import app.phonokeep.player.update.parseManifest
import app.phonokeep.player.update.parseRelease
import app.phonokeep.player.update.percentLabel
import app.phonokeep.player.update.sameSha256
import app.phonokeep.player.update.sha256Hex
import app.phonokeep.player.update.shouldCheckOnForeground
import app.phonokeep.player.update.shouldCheckOnLaunch
import app.phonokeep.player.update.shouldPromptUpdate
import app.phonokeep.player.update.updateRowDetail
import app.phonokeep.player.update.whatsNewAfterUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Unit tests of the in-app updater's pure logic: JSON reading, version decisions, notes and launch rules. */
class UpdateLogicTest {

    private val shaA = "a".repeat(64)
    private val shaB = "b".repeat(64)

    private fun apk(
        abi: String = "arm64-v8a",
        name: String = "Phonokeep-1.4-$abi.apk",
        sha: String = shaA,
        size: Long = 6_500_000L,
    ) = UpdateApk(abi, name, size, sha)

    private fun manifest(
        versionCode: Int = 5,
        versionName: String = "1.4",
        apks: List<UpdateApk> = listOf(apk()),
        notes: List<String> = listOf("Faster start", "New widget"),
    ) = UpdateManifest(versionCode, versionName, "2026-12-29", apks, notes)

    // --- JSON reader -----------------------------------------------------------------

    @Test
    fun jsonReaderReadsObjectsArraysAndStrings() {
        val text = """{"name":"Phonokeep \"1.3\"","count":4,"big":6500000,"ratio":1.5,"ok":true,"none":null,"list":[1,"two",{"deep":-3}],"esc":"line\nnext\u0041\/\\"}"""
        val root = JsonReader(text).parse() as Map<*, *>
        assertEquals("Phonokeep \"1.3\"", root["name"])
        assertEquals(4L, root["count"])
        assertEquals(6_500_000L, root["big"])
        assertEquals(1.5, root["ratio"])
        assertEquals(true, root["ok"])
        assertNull(root["none"])
        val list = root["list"] as List<*>
        assertEquals(3, list.size)
        assertEquals(1L, list[0])
        assertEquals(-3L, (list[2] as Map<*, *>)["deep"])
        assertEquals("line\nnextA/\\", root["esc"])
    }

    @Test
    fun jsonReaderRejectsMalformedText() {
        listOf("", "{", "{\"a\":}", "[1,]", "{\"a\" 1}", "tru", "{\"a\":1} extra", "\"open", "{\"a\":\"\\q\"}").forEach { bad ->
            var failed = false
            try {
                JsonReader(bad).parse()
            } catch (e: IllegalArgumentException) {
                failed = true
            }
            assertTrue("Should reject: $bad", failed)
        }
    }

    @Test
    fun jsonReaderRejectsDeepNesting() {
        val deep = "[".repeat(60) + "]".repeat(60)
        var failed = false
        try {
            JsonReader(deep).parse()
        } catch (e: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    // --- Release and manifest parsing -------------------------------------------------

    @Test
    fun parseReleaseReadsTagAndAssets() {
        val json = """
            {
              "tag_name": "v1.4",
              "name": "Phonokeep 1.4",
              "body": "Notes",
              "published_at": "2026-12-29T10:00:00Z",
              "assets": [
                {"name": "update.json", "browser_download_url": "https://github.com/Moh23rd/Phonokeep/releases/download/v1.4/update.json", "size": 512},
                {"name": "phonokeep-1.4.apk", "browser_download_url": "https://github.com/Moh23rd/Phonokeep/releases/download/v1.4/phonokeep-1.4.apk", "size": 6500000}
              ]
            }
        """.trimIndent()
        val release = parseRelease(json)
        assertNotNull(release)
        assertEquals("v1.4", release!!.tag)
        assertEquals("Phonokeep 1.4", release.name)
        assertEquals(2, release.assets.size)
        assertEquals("phonokeep-1.4.apk", release.assets[1].name)
        assertEquals(6_500_000L, release.assets[1].size)
        assertTrue(release.assets[1].url.endsWith("phonokeep-1.4.apk"))
    }

    @Test
    fun parseReleaseReturnsNullForNonReleaseText() {
        assertNull(parseRelease("[]"))
        assertNull(parseRelease("not json"))
        assertNull(parseRelease(""))
        // An error body without assets is still shaped like an object but has no usable data.
        val error = parseRelease("{\"message\":\"Not Found\"}")
        assertNotNull(error)
        assertTrue(error!!.assets.isEmpty())
    }

    @Test
    fun parseManifestReadsAllFields() {
        val json = """{"versionCode":4,"versionName":"1.3","date":"2026-12-28","apks":[{"abi":"arm64-v8a","apk":"Phonokeep-1.3-compat-android13-arm64-v8a.apk","size":6250000,"sha256":"$shaA"},{"abi":"armeabi-v7a","apk":"Phonokeep-1.3-compat-android13-armeabi-v7a.apk","size":6200000,"sha256":"$shaB"}],"notes":["First","- Second",""," Third  "]}"""
        val m = parseManifest(json)
        assertNotNull(m)
        assertEquals(4, m!!.versionCode)
        assertEquals("1.3", m.versionName)
        assertEquals("2026-12-28", m.date)
        assertEquals(2, m.apks.size)
        assertEquals(UpdateApk("arm64-v8a", "Phonokeep-1.3-compat-android13-arm64-v8a.apk", 6_250_000L, shaA), m.apks[0])
        assertEquals(UpdateApk("armeabi-v7a", "Phonokeep-1.3-compat-android13-armeabi-v7a.apk", 6_200_000L, shaB), m.apks[1])
        assertEquals(listOf("First", "Second", "Third"), m.notes)
    }

    @Test
    fun parseManifestAcceptsUpperAndPrefixedDigest() {
        val json = """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"sha256:${shaA.uppercase()}"}],"notes":[]}"""
        val m = parseManifest(json)
        assertNotNull(m)
        assertEquals(shaA, m!!.apks.single().sha256)
        assertTrue(m.notes.isEmpty())
    }

    @Test
    fun parseManifestRejectsInvalidFields() {
        val bad = listOf(
            """{"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"$shaA"}]}""",          // no version code
            """{"versionCode":0,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"$shaA"}]}""", // zero code
            """{"versionCode":4,"apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"$shaA"}]}""",             // no version name
            """{"versionCode":4,"versionName":"1.3"}""",                                                               // no apks
            """{"versionCode":4,"versionName":"1.3","apks":[]}""",                                                     // empty apks
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"","apk":"a.apk","size":1,"sha256":"$shaA"}]}""",   // no abi
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"../evil.apk","size":1,"sha256":"$shaA"}]}""", // path escape
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"sub/a.apk","size":1,"sha256":"$shaA"}]}""",   // path
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"abcd"}]}""",        // short digest
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"${"z".repeat(64)}"}]}""", // not hex
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1}]}""",           // no digest
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":-5,"sha256":"$shaA"}]}""", // negative size
            """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"$shaA"},{"abi":"armeabi-v7a"}]}""", // bad second entry
            """[]""",
            """{""",
        )
        bad.forEach { assertNull("Should reject: $it", parseManifest(it)) }
    }

    @Test
    fun notesAreCleanedAndCapped() {
        val raw = listOf("  - First  point ", "• Second point", "* Third", "– Fourth", "", "   ", "- first POINT", "Line\nwith\ttabs", "x") +
            (1..20).map { "Extra $it" }
        val notes = cleanNotes(raw)
        assertEquals(12, notes.size)
        assertEquals("First point", notes[0])
        assertEquals("Second point", notes[1])
        assertEquals("Third", notes[2])
        assertEquals("Fourth", notes[3])
        // A repeated line (ignoring case) is kept once only.
        assertEquals(1, notes.count { it.equals("First point", ignoreCase = true) })
        assertEquals("Line with tabs", notes[4])
        assertEquals(listOf("A", "B"), cleanNotes(listOf("A", "B"), max = 2))
        assertTrue(cleanNotes(listOf("", " - ", "•")).isEmpty())
    }

    // --- Update decision ---------------------------------------------------------------

    @Test
    fun parseManifestReadsLocalizedNotes() {
        val json = """{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"$shaA"}],"notes":["First","Second"],"localizedNotes":{"de":["- Erste"," Zweite  "],"fr":["Première",""],"xx":["", "  "],"bad":"text"}}"""
        val m = parseManifest(json)
        assertNotNull(m)
        assertEquals(listOf("Erste", "Zweite"), m!!.localizedNotes["de"])
        assertEquals(listOf("Première"), m.localizedNotes["fr"])
        assertFalse(m.localizedNotes.containsKey("xx"))
        assertFalse(m.localizedNotes.containsKey("bad"))
        assertEquals(listOf("First", "Second"), m.notes)
        // An older update.json without translations still parses and has none.
        val plain = parseManifest("""{"versionCode":4,"versionName":"1.3","apks":[{"abi":"arm64-v8a","apk":"a.apk","size":1,"sha256":"$shaA"}],"notes":["Only"]}""")
        assertNotNull(plain)
        assertTrue(plain!!.localizedNotes.isEmpty())
    }

    @Test
    fun notesFollowTheAppLanguage() {
        val m = manifest(notes = listOf("English")).copy(
            localizedNotes = mapOf(
                "de" to listOf("Deutsch"),
                "fr" to listOf("Français"),
                "in" to listOf("Indonesia"),
                "pt-BR" to listOf("Português"),
                "zh-CN" to listOf("中文"),
            ),
        )
        assertEquals(listOf("Deutsch"), notesForLanguage(m, "de"))
        assertEquals(listOf("Deutsch"), notesForLanguage(m, "de-DE"))
        assertEquals(listOf("Deutsch"), notesForLanguage(m, "DE_at"))
        assertEquals(listOf("Français"), notesForLanguage(m, "fr-CA"))
        // The same language in another region takes the translated list the release ships.
        assertEquals(listOf("Português"), notesForLanguage(m, "pt-PT"))
        assertEquals(listOf("Indonesia"), notesForLanguage(m, "id-ID"))
        assertEquals(listOf("中文"), notesForLanguage(m, "zh-TW"))
        // Languages the release has no list for keep the English notes.
        assertEquals(listOf("English"), notesForLanguage(m, "nl"))
        assertEquals(listOf("English"), notesForLanguage(m, ""))
        assertEquals(listOf("English"), notesForLanguage(m, null))
        assertEquals(listOf("English"), notesForLanguage(m.copy(localizedNotes = emptyMap()), "de"))
    }

    @Test
    fun decideUpdatePicksNotesForTheLanguage() {
        val assets = listOf(
            ReleaseAsset("update.json", "https://github.com/x/update.json", 100),
            ReleaseAsset("Phonokeep-1.4-arm64-v8a.apk", "https://github.com/x/Phonokeep-1.4-arm64-v8a.apk", 6_500_000),
        )
        val m = manifest().copy(localizedNotes = mapOf("de" to listOf("Schneller Start")))
        val german = decideUpdate(4, m, assets, listOf("arm64-v8a"), "de-DE") as UpdateCheck.Available
        assertEquals(listOf("Schneller Start"), german.notes)
        assertEquals(m.notes, german.manifest.notes)
        val english = decideUpdate(4, m, assets, listOf("arm64-v8a"), "en") as UpdateCheck.Available
        assertEquals(m.notes, english.notes)
        val plain = decideUpdate(4, m, assets, listOf("arm64-v8a")) as UpdateCheck.Available
        assertEquals(m.notes, plain.notes)
    }

    @Test
    fun decideUpdateOffersOnlyANewerVersionWithItsApk() {
        val assets = listOf(
            ReleaseAsset("update.json", "https://github.com/x/update.json", 100),
            ReleaseAsset("Phonokeep-1.4-arm64-v8a.apk", "https://github.com/x/Phonokeep-1.4-arm64-v8a.apk", 6_500_000),
            ReleaseAsset("Phonokeep-1.4-armeabi-v7a.apk", "https://github.com/x/Phonokeep-1.4-armeabi-v7a.apk", 6_400_000),
        )
        val m = manifest(versionCode = 5, apks = listOf(apk("arm64-v8a"), apk("armeabi-v7a", size = 6_400_000L)))
        val newer = decideUpdate(installedVersionCode = 4, manifest = m, assets = assets, deviceAbis = listOf("arm64-v8a", "armeabi-v7a"))
        assertTrue(newer is UpdateCheck.Available)
        newer as UpdateCheck.Available
        assertEquals("https://github.com/x/Phonokeep-1.4-arm64-v8a.apk", newer.apkUrl)
        assertEquals("arm64-v8a", newer.apk.abi)
        assertEquals(listOf("Faster start", "New widget"), newer.notes)
        assertEquals(5, newer.manifest.versionCode)

        // A 32-bit phone gets the armeabi-v7a APK; the first ABI of the phone the release has wins.
        val armv7 = decideUpdate(4, m, assets, listOf("armeabi-v7a")) as UpdateCheck.Available
        assertEquals("https://github.com/x/Phonokeep-1.4-armeabi-v7a.apk", armv7.apkUrl)
        assertEquals("armeabi-v7a", armv7.apk.abi)
        val both = decideUpdate(4, m, assets, listOf("x86_64", "armeabi-v7a", "arm64-v8a")) as UpdateCheck.Available
        assertEquals("armeabi-v7a", both.apk.abi)

        // Same version code or older is never offered, even with a higher version name.
        assertEquals(UpdateCheck.UpToDate, decideUpdate(5, m, assets, listOf("arm64-v8a")))
        assertEquals(UpdateCheck.UpToDate, decideUpdate(6, m, assets, listOf("arm64-v8a")))
        assertEquals(UpdateCheck.UpToDate, decideUpdate(99, manifest(versionCode = 5, versionName = "9.0"), assets, listOf("arm64-v8a")))
    }

    @Test
    fun decideUpdateFailsWhenThePhoneHasNoMatchingApkOrTheAssetIsMissing() {
        val assets = listOf(
            ReleaseAsset("update.json", "https://github.com/x/update.json", 100),
            ReleaseAsset("Phonokeep-1.4-arm64-v8a.apk", "https://github.com/x/Phonokeep-1.4-arm64-v8a.apk", 6_500_000),
        )
        val m = manifest(apks = listOf(apk("arm64-v8a")))
        // A phone with no CPU type the release was built for gets a clear failure, not another APK.
        val noAbi = decideUpdate(4, m, assets, listOf("x86_64"))
        assertTrue(noAbi is UpdateCheck.Failed)
        assertTrue((noAbi as UpdateCheck.Failed).reason.isNotBlank())
        assertTrue(decideUpdate(4, m, assets, emptyList()) is UpdateCheck.Failed)
        // The asset named in update.json must be attached to the release.
        val missing = decideUpdate(4, m, listOf(ReleaseAsset("update.json", "https://github.com/x/update.json", 100)), listOf("arm64-v8a"))
        assertTrue(missing is UpdateCheck.Failed)
        // A differently named asset does not count either.
        val wrongName = listOf(
            ReleaseAsset("update.json", "https://github.com/x/update.json", 100),
            ReleaseAsset("Phonokeep-1.4-copy.apk", "https://github.com/x/copy.apk", 1),
        )
        assertTrue(decideUpdate(4, m, wrongName, listOf("arm64-v8a")) is UpdateCheck.Failed)
    }

    @Test
    fun releaseAndManifestFeedDecideTogether() {
        val manifestJson = """{"versionCode":5,"versionName":"1.4","date":"2026-12-29","apks":[{"abi":"arm64-v8a","apk":"Phonokeep-1.4-arm64-v8a.apk","size":10,"sha256":"$shaA"}],"notes":["- A new thing","Another thing"]}"""
        val releaseJson = """
            {"tag_name":"v1.4","assets":[
              {"name":"update.json","browser_download_url":"https://github.com/x/update.json","size":10},
              {"name":"Phonokeep-1.4-arm64-v8a.apk","browser_download_url":"https://github.com/x/Phonokeep-1.4-arm64-v8a.apk","size":10}
            ]}
        """.trimIndent()
        val release = parseRelease(releaseJson)!!
        val m = parseManifest(manifestJson)!!
        val decision = decideUpdate(4, m, release.assets, listOf("arm64-v8a")) as UpdateCheck.Available
        assertEquals("https://github.com/x/Phonokeep-1.4-arm64-v8a.apk", decision.apkUrl)
        assertEquals(listOf("A new thing", "Another thing"), decision.notes)
        assertEquals(UpdateCheck.UpToDate, decideUpdate(5, m, release.assets, listOf("arm64-v8a")))
    }

    @Test
    fun downloadUrlsMustBeHttpsOrTheLocalTestFeed() {
        val github = "https://api.github.com/repos/Moh23rd/Phonokeep"
        assertTrue(isAllowedDownloadUrl("https://github.com/Moh23rd/Phonokeep/releases/download/v1.4/phonokeep-1.4.apk", github))
        assertFalse(isAllowedDownloadUrl("http://github.com/Moh23rd/Phonokeep/releases/download/v1.4/phonokeep-1.4.apk", github))
        assertTrue(isAllowedDownloadUrl("https://api.github.com/repos/Moh23rd/Phonokeep/releases/assets/42", github))
        assertFalse(isAllowedDownloadUrl("https://evil.example/phonokeep-1.4.apk", github))
        assertFalse(isAllowedDownloadUrl("https://github.com/Other/Phonokeep/releases/download/v1.4/phonokeep-1.4.apk", github))
        assertFalse(isAllowedDownloadUrl("https://github.com/Moh23rd/Phonokeep-evil/releases/download/v1.4/phonokeep-1.4.apk", github))
        assertFalse(isAllowedDownloadUrl("https://api.github.com/repos/Other/Phonokeep/releases/assets/42", github))
        assertFalse(isAllowedDownloadUrl("file:///sdcard/evil.apk", github))
        assertFalse(isAllowedDownloadUrl("http://10.0.2.2:8765/update.json", github))
        val local = "http://10.0.2.2:8765"
        assertTrue(isAllowedDownloadUrl("http://10.0.2.2:8765/releases/phonokeep-1.4.apk", local))
        assertTrue(isAllowedDownloadUrl("http://10.0.2.2:8765/update.json", "$local/"))
        assertFalse(isAllowedDownloadUrl("http://10.0.2.2:9999/phonokeep-1.4.apk", local))
    }

    // --- Checksums and progress --------------------------------------------------------

    @Test
    fun sha256MatchesTheKnownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc".toByteArray()))
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256Hex(ByteArray(0)))
    }

    @Test
    fun sameSha256IgnoresCaseAndPrefix() {
        assertTrue(sameSha256(shaA, shaA.uppercase()))
        assertTrue(sameSha256("sha256:$shaA", shaA))
        assertFalse(sameSha256(shaA, shaB))
        assertFalse(sameSha256("", ""))
        assertFalse(sameSha256(shaA, ""))
    }

    @Test
    fun downloadFractionAndPercentLabels() {
        assertEquals(0f, downloadFraction(0, 100))
        assertEquals(0.5f, downloadFraction(50, 100))
        assertEquals(1f, downloadFraction(120, 100))
        assertEquals(0f, downloadFraction(50, 0))
        assertEquals(0f, downloadFraction(50, -1))
        assertEquals("0%", percentLabel(0f))
        assertEquals("42%", percentLabel(0.424f))
        assertEquals("100%", percentLabel(1.2f))
        assertEquals("0%", percentLabel(-0.2f))
    }

    // --- Launch decisions ----------------------------------------------------------------

    @Test
    fun launchCheckRunsOnEveryOpenWithASmallGap() {
        val gap = CHECK_INTERVAL_MS
        assertEquals(60_000L, gap)
        assertTrue(shouldCheckOnLaunch(nowMs = 1_000_000L, lastCheckMs = 0L))
        assertTrue(shouldCheckOnLaunch(nowMs = 10 * gap, lastCheckMs = 10 * gap - gap))
        assertFalse(shouldCheckOnLaunch(nowMs = 10 * gap, lastCheckMs = 10 * gap - gap + 1))
        assertFalse(shouldCheckOnLaunch(nowMs = 10 * gap, lastCheckMs = 10 * gap))
        // A clock that moved backwards asks again rather than waiting.
        assertTrue(shouldCheckOnLaunch(nowMs = 1_000L, lastCheckMs = 10 * gap))
    }

    @Test
    fun promptSkipsDismissedVersions() {
        assertTrue(shouldPromptUpdate(installedVersionCode = 4, availableVersionCode = 5, dismissedVersionCode = 0))
        assertFalse(shouldPromptUpdate(4, 5, 5))
        assertTrue(shouldPromptUpdate(4, 6, 5))
        assertFalse(shouldPromptUpdate(4, 4, 0))
        assertFalse(shouldPromptUpdate(4, 3, 0))
    }

    @Test
    fun remindLaterHidesThePromptForTwentyFourHours() {
        val day = REMIND_INTERVAL_MS
        assertEquals(24L * 60L * 60L * 1000L, day)
        val start = 1_000L
        val until = remindAt(start)
        assertEquals(start + day, until)
        // The same version stays quiet until the reminder time.
        assertFalse(shouldPromptUpdate(4, 5, 0, snoozedVersionCode = 5, snoozeUntilMs = until, nowMs = start))
        assertFalse(shouldPromptUpdate(4, 5, 0, 5, until, until - 1))
        // At the reminder time the prompt comes back.
        assertTrue(shouldPromptUpdate(4, 5, 0, 5, until, until))
        // A release newer than the one set aside shows at once.
        assertTrue(shouldPromptUpdate(4, 6, 0, 5, until, start))
        // The reminder does nothing once that version is installed or set aside with "Not now".
        assertFalse(shouldPromptUpdate(5, 5, 0, 5, until, until))
        assertFalse(shouldPromptUpdate(4, 5, 5, 5, until, until))
    }

    @Test
    fun whatsNewShowsOnlyAfterAVersionBump() {
        // First run: nothing to announce, the stored version is set quietly.
        assertFalse(whatsNewAfterUpdate(lastSeenVersionCode = 0, installedVersionCode = 4))
        assertFalse(whatsNewAfterUpdate(lastSeenVersionCode = 4, installedVersionCode = 4))
        assertTrue(whatsNewAfterUpdate(lastSeenVersionCode = 3, installedVersionCode = 4))
        assertTrue(whatsNewAfterUpdate(lastSeenVersionCode = 1, installedVersionCode = 4))
        // A downgrade never shows "What's new".
        assertFalse(whatsNewAfterUpdate(lastSeenVersionCode = 5, installedVersionCode = 4))
    }

    // --- Row texts -----------------------------------------------------------------------

    @Test
    fun settingsRowDetailDescribesEveryPhase() {
        assertEquals("Version 1.3", updateRowDetail("1.3", UpdatePhase.Idle))
        assertEquals("Checking…", updateRowDetail("1.3", UpdatePhase.Checking))
        assertEquals("Up to date", updateRowDetail("1.3", UpdatePhase.UpToDate))
        assertEquals("1.4 available", updateRowDetail("1.3", UpdatePhase.Available("1.4", 5, "2026-12-29", emptyList())))
        assertEquals("Downloading… 42%", updateRowDetail("1.3", UpdatePhase.Downloading("1.4", 0.424f)))
        assertEquals("Installing…", updateRowDetail("1.3", UpdatePhase.Installing("1.4")))
        assertEquals("1.4 available", updateRowDetail("1.3", UpdatePhase.NeedsPermission("1.4")))
        assertEquals("1.4 available", updateRowDetail("1.3", UpdatePhase.Failed("1.4", "No connection")))
        assertEquals("Version 1.3", updateRowDetail("1.3", UpdatePhase.Failed("", "No connection")))
        assertEquals("Update finished", updateRowDetail("1.3", UpdatePhase.Installed("1.4")))
    }

    // --- Automatic checks on return to the front -----------------------------------------

    @Test
    fun foregroundCheckRunsWhenAutoIsOnAndTheLastAttemptIsADayOld() {
        val day = FOREGROUND_CHECK_INTERVAL_MS
        assertEquals(24L * 60L * 60L * 1000L, day)
        val start = 10 * day
        assertTrue(shouldCheckOnForeground(nowMs = start + day, lastAttemptMs = start, autoCheck = true))
        assertFalse(shouldCheckOnForeground(nowMs = start + day - 1, lastAttemptMs = start, autoCheck = true))
        assertFalse(shouldCheckOnForeground(nowMs = start + day, lastAttemptMs = start, autoCheck = false))
        // Nothing tried yet: an open asks, not a return to the front.
        assertFalse(shouldCheckOnForeground(nowMs = start + day, lastAttemptMs = 0L, autoCheck = true))
        assertFalse(shouldCheckOnForeground(nowMs = start + day, lastAttemptMs = 0L, autoCheck = false))
        // A clock that moved backwards asks again rather than waiting a day.
        assertTrue(shouldCheckOnForeground(nowMs = 1_000L, lastAttemptMs = start, autoCheck = true))
        assertFalse(shouldCheckOnForeground(nowMs = 1_000L, lastAttemptMs = start, autoCheck = false))
    }

    @Test
    fun automaticCheckSwitchAndForegroundCheckAreWiredIntoTheApp() {
        val settings = sourceFile("settings/AppSettings.kt").readText()
        listOf(
            "private const val KEY_AUTO_UPDATE_CHECK = \"auto_update_check\"",
            "var autoUpdateCheckState by mutableStateOf(true)",
            "fun autoUpdateCheck(context: Context): Boolean",
            "fun setAutoUpdateCheck(context: Context, enabled: Boolean)",
        ).forEach { line -> assertTrue("AppSettings.kt should contain $line", settings.contains(line)) }

        val manager = sourceFile("update/UpdateManager.kt").readText()
        listOf(
            "private const val KEY_LAST_ATTEMPT = \"last_attempt_ms\"",
            "if (!AppSettings.autoUpdateCheck(app)) return",
            "val lastAttempt = p.getLong(KEY_LAST_ATTEMPT, 0L).takeIf { it > 0L } ?: p.getLong(KEY_LAST_CHECK, 0L)",
            "shouldCheckOnForeground(System.currentTimeMillis(), lastAttempt, AppSettings.autoUpdateCheck(app))",
            "if (onboardingDone) UpdateManager.checkOnForeground(context) {",
        ).forEach { line ->
            val where = if (line.startsWith("if (onboardingDone)")) "ui/CodaApp.kt" else "update/UpdateManager.kt"
            assertTrue("$where should contain $line", sourceFile(where).readText().contains(line))
        }
        // Both a quiet check and a manual check save the attempt time.
        assertEquals(2, Regex("putLong\\(KEY_LAST_ATTEMPT, finishedAt\\)").findAll(manager).count())

        val screen = sourceFile("ui/SettingsScreen.kt").readText()
        assertTrue(screen.contains("val autoUpdateCheck = AppSettings.autoUpdateCheckState"))
        assertTrue(screen.contains("label = \"Check for updates automatically\""))
        assertTrue(screen.contains("AppSettings.setAutoUpdateCheck(context, value)"))
        val map = sourceFile("ui/UiTextMap.kt").readText()
        assertTrue(map.contains("\"Check for updates automatically\" to R.string.ui_0478,"))
    }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }
}
