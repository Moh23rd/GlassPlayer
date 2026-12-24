package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.info.APP_CHANGELOG
import dev.moh23rd.glassplayer.info.APP_LICENCES
import dev.moh23rd.glassplayer.info.ExperimentalSettings
import dev.moh23rd.glassplayer.info.HIGH_DETAIL_WAVEFORM_BARS
import dev.moh23rd.glassplayer.info.LicenceKind
import dev.moh23rd.glassplayer.info.PerfCounter
import dev.moh23rd.glassplayer.info.PerfMetric
import dev.moh23rd.glassplayer.info.PerformanceRecorder
import dev.moh23rd.glassplayer.info.PerformanceSnapshot
import dev.moh23rd.glassplayer.info.TimingStat
import dev.moh23rd.glassplayer.info.commonAudioFormats
import dev.moh23rd.glassplayer.info.decodeExperimentalSettings
import dev.moh23rd.glassplayer.info.encodeExperimentalSettings
import dev.moh23rd.glassplayer.info.formatBytes
import dev.moh23rd.glassplayer.info.formatSampleRate
import dev.moh23rd.glassplayer.info.releaseFor
import dev.moh23rd.glassplayer.info.sanitizeExperimentalSettings
import dev.moh23rd.glassplayer.info.waveformBarCount
import dev.moh23rd.glassplayer.i18n.AppLanguage
import dev.moh23rd.glassplayer.i18n.PluralQuantity
import dev.moh23rd.glassplayer.i18n.pluralCategories
import dev.moh23rd.glassplayer.i18n.pluralQuantity
import dev.moh23rd.glassplayer.onboarding.OnboardingState
import dev.moh23rd.glassplayer.onboarding.SPLASH_MIN_DURATION_MS
import dev.moh23rd.glassplayer.onboarding.SetupStep
import dev.moh23rd.glassplayer.onboarding.afterSetupDone
import dev.moh23rd.glassplayer.onboarding.afterWhatsNewSeen
import dev.moh23rd.glassplayer.onboarding.canFinishSplash
import dev.moh23rd.glassplayer.onboarding.onboardingStateFor
import dev.moh23rd.glassplayer.onboarding.sanitizeSetupStep
import dev.moh23rd.glassplayer.onboarding.setupProgressText
import dev.moh23rd.glassplayer.onboarding.shouldShowSetup
import dev.moh23rd.glassplayer.onboarding.shouldShowWhatsNew
import dev.moh23rd.glassplayer.onboarding.splashRemainingMs
import dev.moh23rd.glassplayer.onboarding.stepAfter
import dev.moh23rd.glassplayer.ux.WAVEFORM_BAR_COUNT
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Segment 17: onboarding, splash, info panels, experimental settings, recorder and 15 languages. */
class Segment17Test {

    @Before
    fun setUpRecorder() {
        PerformanceRecorder.setEnabled(false)
        PerformanceRecorder.reset()
    }

    @After
    fun tearDownRecorder() {
        PerformanceRecorder.setEnabled(false)
        PerformanceRecorder.reset()
    }

    // --- Language catalog -----------------------------------------------------

    @Test
    fun translatedLanguagesAreTheFifteenExpectedOnes() {
        val tags = AppLanguage.translated.map { it.tag }.toSet()
        assertEquals(
            setOf("ar", "zh-CN", "cs", "fr", "de", "in", "it", "ko", "nb", "pt-BR", "ru", "sk", "es", "tr", "vi"),
            tags,
        )
        assertEquals(15, AppLanguage.translated.size)
        assertEquals(16, AppLanguage.configTags.size)
        assertEquals("en", AppLanguage.configTags.first())
        assertEquals(AppLanguage.configTags.size, AppLanguage.configTags.toSet().size)
    }

    @Test
    fun languageEntriesHaveNativeNamesQualifiersAndRtlOnlyForArabic() {
        val qualifiers = (listOf(AppLanguage.English) + AppLanguage.translated).map { it.resourceQualifier }
        assertEquals(16, qualifiers.size)
        assertEquals(qualifiers.size, qualifiers.toSet().size)
        assertEquals("values", AppLanguage.English.resourceQualifier)
        assertEquals("values-pt-rBR", AppLanguage.Portuguese.resourceQualifier)
        assertEquals("values-zh-rCN", AppLanguage.Chinese.resourceQualifier)
        assertTrue(AppLanguage.Arabic.rtl)
        assertEquals(listOf(AppLanguage.Arabic), AppLanguage.entries.filter { it.rtl })
        AppLanguage.entries.forEach { language ->
            assertTrue(language.nativeName.isNotBlank())
            if (language != AppLanguage.System) assertTrue(language.tag.isNotBlank())
        }
        assertTrue(AppLanguage.translated.all { it != AppLanguage.System && it != AppLanguage.English })
    }

    @Test
    fun fromTagHandlesMissingAndRegionalTags() {
        assertEquals(AppLanguage.System, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.System, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.System, AppLanguage.fromTag("   "))
        assertEquals(AppLanguage.English, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.English, AppLanguage.fromTag("EN"))
        assertEquals(AppLanguage.English, AppLanguage.fromTag("en-US"))
        assertEquals(AppLanguage.Arabic, AppLanguage.fromTag("ar-EG"))
        assertEquals(AppLanguage.Portuguese, AppLanguage.fromTag("pt-BR"))
        assertEquals(AppLanguage.Portuguese, AppLanguage.fromTag("pt_br"))
        assertEquals(AppLanguage.Portuguese, AppLanguage.fromTag("PT-br"))
        assertEquals(AppLanguage.Portuguese, AppLanguage.fromTag("pt"))
        assertEquals(AppLanguage.Chinese, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.Chinese, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.Chinese, AppLanguage.fromTag("zh-Hans-CN"))
        assertEquals(AppLanguage.German, AppLanguage.fromTag("de-DE"))
        assertEquals(AppLanguage.French, AppLanguage.fromTag("fr-CA"))
        assertEquals(AppLanguage.Spanish, AppLanguage.fromTag("es-MX"))
        assertEquals(AppLanguage.Indonesian, AppLanguage.fromTag("id"))
        assertEquals(AppLanguage.Indonesian, AppLanguage.fromTag("in"))
        assertEquals(AppLanguage.Norwegian, AppLanguage.fromTag("no"))
        assertEquals(AppLanguage.Norwegian, AppLanguage.fromTag("nb"))
        assertEquals(AppLanguage.Norwegian, AppLanguage.fromTag("nn"))
        assertEquals(AppLanguage.Turkish, AppLanguage.fromTag("tr-TR"))
        assertEquals(AppLanguage.System, AppLanguage.fromTag("xx"))
        assertEquals(AppLanguage.System, AppLanguage.fromTag("system"))
    }

    // --- Plural rules ---------------------------------------------------------

    @Test
    fun pluralCategoriesMatchCldrForEveryLanguage() {
        val oneOther = listOf(PluralQuantity.One, PluralQuantity.Other)
        listOf(
            AppLanguage.System, AppLanguage.English, AppLanguage.German, AppLanguage.Norwegian, AppLanguage.Turkish,
        ).forEach { assertEquals(oneOther, pluralCategories(it)) }
        assertEquals(
            listOf(
                PluralQuantity.Zero, PluralQuantity.One, PluralQuantity.Two,
                PluralQuantity.Few, PluralQuantity.Many, PluralQuantity.Other,
            ),
            pluralCategories(AppLanguage.Arabic),
        )
        listOf(AppLanguage.Czech, AppLanguage.Slovak, AppLanguage.Russian).forEach {
            assertEquals(
                listOf(PluralQuantity.One, PluralQuantity.Few, PluralQuantity.Many, PluralQuantity.Other),
                pluralCategories(it),
            )
        }
        listOf(AppLanguage.Spanish, AppLanguage.French, AppLanguage.Italian, AppLanguage.Portuguese).forEach {
            assertEquals(
                listOf(PluralQuantity.One, PluralQuantity.Many, PluralQuantity.Other),
                pluralCategories(it),
            )
        }
        listOf(AppLanguage.Indonesian, AppLanguage.Korean, AppLanguage.Vietnamese, AppLanguage.Chinese).forEach {
            assertEquals(listOf(PluralQuantity.Other), pluralCategories(it))
        }
    }

    @Test
    fun pluralQuantityForEnglishGermanNorwegianTurkish() {
        listOf(AppLanguage.English, AppLanguage.German, AppLanguage.Norwegian, AppLanguage.Turkish, AppLanguage.System).forEach { lang ->
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 0))
            assertEquals(PluralQuantity.One, pluralQuantity(lang, 1))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 2))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 100))
            assertEquals(PluralQuantity.One, pluralQuantity(lang, -1))
        }
    }

    @Test
    fun pluralQuantityForArabicUsesAllSixCategories() {
        assertEquals(PluralQuantity.Zero, pluralQuantity(AppLanguage.Arabic, 0))
        assertEquals(PluralQuantity.One, pluralQuantity(AppLanguage.Arabic, 1))
        assertEquals(PluralQuantity.Two, pluralQuantity(AppLanguage.Arabic, 2))
        assertEquals(PluralQuantity.Few, pluralQuantity(AppLanguage.Arabic, 3))
        assertEquals(PluralQuantity.Few, pluralQuantity(AppLanguage.Arabic, 10))
        assertEquals(PluralQuantity.Few, pluralQuantity(AppLanguage.Arabic, 103))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Arabic, 11))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Arabic, 99))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Arabic, 111))
        assertEquals(PluralQuantity.Other, pluralQuantity(AppLanguage.Arabic, 100))
        assertEquals(PluralQuantity.Other, pluralQuantity(AppLanguage.Arabic, 101))
        // CLDR Arabic "two" is exactly n = 2; 202 falls through to other.
        assertEquals(PluralQuantity.Other, pluralQuantity(AppLanguage.Arabic, 202))
        assertEquals(PluralQuantity.Few, pluralQuantity(AppLanguage.Arabic, 203))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Arabic, 211))
    }

    @Test
    fun pluralQuantityForRussianCzechAndSlovak() {
        assertEquals(PluralQuantity.One, pluralQuantity(AppLanguage.Russian, 1))
        assertEquals(PluralQuantity.One, pluralQuantity(AppLanguage.Russian, 21))
        assertEquals(PluralQuantity.One, pluralQuantity(AppLanguage.Russian, 101))
        assertEquals(PluralQuantity.Few, pluralQuantity(AppLanguage.Russian, 2))
        assertEquals(PluralQuantity.Few, pluralQuantity(AppLanguage.Russian, 22))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Russian, 0))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Russian, 5))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Russian, 11))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Russian, 12))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Russian, 14))
        assertEquals(PluralQuantity.Many, pluralQuantity(AppLanguage.Russian, 111))
        listOf(AppLanguage.Czech, AppLanguage.Slovak).forEach { lang ->
            assertEquals(PluralQuantity.One, pluralQuantity(lang, 1))
            assertEquals(PluralQuantity.Few, pluralQuantity(lang, 2))
            assertEquals(PluralQuantity.Few, pluralQuantity(lang, 4))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 0))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 5))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 21))
        }
    }

    @Test
    fun pluralQuantityForRomanceLanguagesAndMillionRule() {
        listOf(AppLanguage.French, AppLanguage.Portuguese).forEach { lang ->
            assertEquals(PluralQuantity.One, pluralQuantity(lang, 0))
            assertEquals(PluralQuantity.One, pluralQuantity(lang, 1))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 2))
            assertEquals(PluralQuantity.Many, pluralQuantity(lang, 1_000_000))
            assertEquals(PluralQuantity.Many, pluralQuantity(lang, 2_000_000))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 1_000_001))
        }
        listOf(AppLanguage.Spanish, AppLanguage.Italian).forEach { lang ->
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 0))
            assertEquals(PluralQuantity.One, pluralQuantity(lang, 1))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 2))
            assertEquals(PluralQuantity.Many, pluralQuantity(lang, 1_000_000))
            assertEquals(PluralQuantity.Many, pluralQuantity(lang, 2_000_000))
            assertEquals(PluralQuantity.Other, pluralQuantity(lang, 1_000_001))
        }
    }

    @Test
    fun pluralQuantityForOtherOnlyLanguages() {
        listOf(AppLanguage.Indonesian, AppLanguage.Korean, AppLanguage.Vietnamese, AppLanguage.Chinese).forEach { lang ->
            listOf(0L, 1L, 2L, 5L, 100L, 1_000_000L).forEach { count ->
                assertEquals(PluralQuantity.Other, pluralQuantity(lang, count))
            }
        }
    }

    // --- Onboarding and splash -------------------------------------------------

    @Test
    fun setupStepsAreOrderedAndClamped() {
        assertEquals(listOf(0, 1, 2, 3, 4), SetupStep.all.map { it.position })
        assertEquals(listOf(
            SetupStep.Welcome, SetupStep.Language, SetupStep.Look, SetupStep.Music, SetupStep.Ready,
        ), SetupStep.all)
        assertEquals(4, SetupStep.lastIndex)
        assertEquals(SetupStep.Welcome, sanitizeSetupStep(-5))
        assertEquals(SetupStep.Look, sanitizeSetupStep(2))
        assertEquals(SetupStep.Ready, sanitizeSetupStep(99))
        assertEquals(SetupStep.Language, stepAfter(SetupStep.Welcome, 1))
        assertEquals(SetupStep.Welcome, stepAfter(SetupStep.Welcome, -1))
        assertEquals(SetupStep.Ready, stepAfter(SetupStep.Ready, 1))
        assertEquals(SetupStep.Music, stepAfter(SetupStep.Language, 2))
        assertEquals(SetupStep.Look, stepAfter(SetupStep.Ready, -2))
    }

    @Test
    fun setupProgressTextAndTotalAreSafe() {
        assertEquals("Step 1 of 5", setupProgressText(SetupStep.Welcome))
        assertEquals("Step 2 of 5", setupProgressText(SetupStep.Language, 5))
        assertEquals("Step 5 of 5", setupProgressText(SetupStep.Ready, 5))
        assertEquals("Step 5 of 1", setupProgressText(SetupStep.Ready, 0))
        assertEquals("Step 3 of 3", setupProgressText(SetupStep.Look, 3))
    }

    @Test
    fun onboardingStateForFreshInstallUpgradeAndExplicitFlags() {
        val fresh = onboardingStateFor(setupDone = null, lastSeenVersionCode = 0, freshInstall = true)
        assertEquals(OnboardingState(setupDone = false, lastSeenVersionCode = 0), fresh)
        assertTrue(shouldShowSetup(fresh))
        assertFalse(shouldShowWhatsNew(fresh, 2))

        val upgrade = onboardingStateFor(setupDone = null, lastSeenVersionCode = 0, freshInstall = false)
        assertEquals(OnboardingState(setupDone = true, lastSeenVersionCode = 0), upgrade)
        assertFalse(shouldShowSetup(upgrade))
        assertTrue(shouldShowWhatsNew(upgrade, 2))

        val explicitOff = onboardingStateFor(setupDone = false, lastSeenVersionCode = 0, freshInstall = false)
        assertFalse(explicitOff.setupDone)
        val explicitOn = onboardingStateFor(setupDone = true, lastSeenVersionCode = 2, freshInstall = true)
        assertTrue(explicitOn.setupDone)
        assertEquals(2, explicitOn.lastSeenVersionCode)
        val negative = onboardingStateFor(setupDone = true, lastSeenVersionCode = -7, freshInstall = false)
        assertEquals(0, negative.lastSeenVersionCode)
    }

    @Test
    fun whatsNewAndSetupTransitions() {
        val fresh = OnboardingState(setupDone = false, lastSeenVersionCode = 0)
        val done = afterSetupDone(fresh, 2)
        assertTrue(done.setupDone)
        assertEquals(2, done.lastSeenVersionCode)
        assertFalse(shouldShowWhatsNew(done, 2))
        assertFalse(shouldShowWhatsNew(done, 1))
        assertTrue(shouldShowWhatsNew(done, 3))

        val upgraded = OnboardingState(setupDone = true, lastSeenVersionCode = 1)
        assertTrue(shouldShowWhatsNew(upgraded, 2))
        assertFalse(shouldShowWhatsNew(upgraded, 1))
        assertFalse(shouldShowWhatsNew(upgraded, 0))

        val seen = afterWhatsNewSeen(upgraded, 2)
        assertTrue(seen.setupDone)
        assertEquals(2, seen.lastSeenVersionCode)
        assertFalse(shouldShowWhatsNew(seen, 2))
        assertEquals(0, afterSetupDone(fresh, -3).lastSeenVersionCode)
        assertEquals(0, afterWhatsNewSeen(upgraded, -3).lastSeenVersionCode)
    }

    @Test
    fun splashTimingWaitsForTheMinimum() {
        assertEquals(650L, SPLASH_MIN_DURATION_MS)
        assertEquals(650L, splashRemainingMs(0))
        assertEquals(450L, splashRemainingMs(200))
        assertEquals(0L, splashRemainingMs(650))
        assertEquals(0L, splashRemainingMs(1200))
        assertEquals(750L, splashRemainingMs(-100))
        assertEquals(60L, splashRemainingMs(40, minMs = 100))
        assertEquals(0L, splashRemainingMs(140, minMs = 100))

        assertFalse(canFinishSplash(playerConnected = false, elapsedMs = 1000))
        assertFalse(canFinishSplash(playerConnected = true, elapsedMs = 100))
        assertTrue(canFinishSplash(playerConnected = true, elapsedMs = 650))
        assertTrue(canFinishSplash(playerConnected = true, elapsedMs = 1000))
        assertTrue(canFinishSplash(playerConnected = true, elapsedMs = 50, minMs = 50))
    }

    // --- Changelog and licences ------------------------------------------------

    @Test
    fun releaseForMatchesExactPrefixedAndBuildVersions() {
        assertEquals("1.1", releaseFor("1.1").version)
        assertEquals("1.1", releaseFor("v1.1").version)
        assertEquals("1.1", releaseFor(" 1.1 ").version)
        assertEquals("1.1", releaseFor("1.1-beta").version)
        assertEquals("1.1", releaseFor("1.1+debug").version)
        assertEquals("1.0", releaseFor("1.0").version)
        assertEquals("1.0", releaseFor("v1.0").version)
        assertEquals("1.0", releaseFor("1.0-alpha").version)
        assertEquals("1.0", releaseFor("1.0+2").version)
        assertEquals("1.1", releaseFor("").version)
        assertEquals("1.1", releaseFor("   ").version)
        assertEquals("1.1", releaseFor("9.9").version)
        assertEquals("1.1", releaseFor("1.0.0").version)
    }

    @Test
    fun changelogHasNewestFirstWithNonEmptyHighlights() {
        assertEquals(listOf("1.1", "1.0"), APP_CHANGELOG.map { it.version })
        assertEquals(listOf("2026-12-24", "2026-12-23"), APP_CHANGELOG.map { it.date })
        assertEquals(5, APP_CHANGELOG[0].highlights.size)
        assertEquals(4, APP_CHANGELOG[1].highlights.size)
        assertTrue(APP_CHANGELOG.all { entry -> entry.highlights.all { it.isNotBlank() } })
    }

    @Test
    fun licencesCoverTheProjectsAndKinds() {
        assertTrue(APP_LICENCES.size >= 7)
        val byName = APP_LICENCES.associateBy { it.name }
        assertEquals(LicenceKind.Mit, byName["Glass Player"]?.licence)
        assertEquals(LicenceKind.Mit, byName["Material Glass"]?.licence)
        assertEquals(LicenceKind.Apache, byName["Material Kolor"]?.licence)
        assertEquals(LicenceKind.Apache, byName["Kotlin"]?.licence)
        val allNames = APP_LICENCES.joinToString(" ") { it.name }
        assertTrue(allNames.contains("AndroidX"))
        assertTrue(allNames.contains("Compose"))
        assertEquals(APP_LICENCES.size, APP_LICENCES.map { it.name }.toSet().size)
        assertTrue(APP_LICENCES.all { it.name.isNotBlank() && it.copyright.isNotBlank() })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Mit })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Apache })
    }

    // --- Device capability formatters -------------------------------------------

    @Test
    fun formatBytesUsesBinaryUnits() {
        assertEquals("—", formatBytes(-1))
        assertEquals("—", formatBytes(Long.MIN_VALUE))
        assertEquals("0 B", formatBytes(0))
        assertEquals("512 B", formatBytes(512))
        assertEquals("1023 B", formatBytes(1023))
        assertEquals("1 KB", formatBytes(1024))
        assertEquals("2 KB", formatBytes(1536))
        assertEquals("1.0 MB", formatBytes(1024L * 1024))
        assertEquals("1.5 MB", formatBytes(1536L * 1024))
        assertEquals("1.0 GB", formatBytes(1024L * 1024 * 1024))
        assertEquals("1.5 GB", formatBytes(1536L * 1024 * 1024))
        assertEquals("1.0 GB", formatBytes(1024L * 1024 * 1024 + 1))
    }

    @Test
    fun formatSampleRateUsesKilohertz() {
        assertEquals("—", formatSampleRate(0))
        assertEquals("—", formatSampleRate(-44100))
        assertEquals("48 kHz", formatSampleRate(48000))
        assertEquals("96 kHz", formatSampleRate(96000))
        assertEquals("44.1 kHz", formatSampleRate(44100))
        assertEquals("32 kHz", formatSampleRate(32000))
    }

    @Test
    fun commonAudioFormatsFollowCanonicalOrder() {
        assertEquals(emptyList<String>(), commonAudioFormats(emptySet()))
        val all = setOf(
            "audio/mpeg", "audio/mp4a-latm", "audio/flac", "audio/opus",
            "audio/vorbis", "audio/raw", "audio/alac",
        )
        assertEquals(listOf("MP3", "AAC", "FLAC", "Opus", "Vorbis", "WAV", "ALAC"), commonAudioFormats(all))
        assertEquals(
            listOf("MP3", "FLAC", "Opus"),
            commonAudioFormats(setOf("audio/opus", "audio/mpeg", "audio/x-flac")),
        )
        assertEquals(listOf("AAC", "WAV"), commonAudioFormats(setOf("audio/aac", "audio/pcm")))
        assertEquals(listOf("Vorbis", "ALAC"), commonAudioFormats(setOf("audio/x-vorbis", "audio/alac")))
        assertEquals(emptyList<String>(), commonAudioFormats(setOf("video/avc", "audio/unknown")))
    }

    // --- Experimental settings ---------------------------------------------------

    @Test
    fun experimentalDefaultsAndBarCount() {
        val defaults = ExperimentalSettings()
        assertFalse(defaults.highDetailWaveform)
        assertFalse(defaults.performanceRecorder)
        assertEquals(48, WAVEFORM_BAR_COUNT)
        assertEquals(96, HIGH_DETAIL_WAVEFORM_BARS)
        assertEquals(WAVEFORM_BAR_COUNT * 2, HIGH_DETAIL_WAVEFORM_BARS)
        assertEquals(48, waveformBarCount(defaults))
        assertEquals(96, waveformBarCount(defaults.copy(highDetailWaveform = true)))
        assertEquals(48, waveformBarCount(defaults.copy(performanceRecorder = true)))
        assertEquals(defaults, sanitizeExperimentalSettings(defaults))
        assertEquals(defaults.copy(highDetailWaveform = true), sanitizeExperimentalSettings(defaults.copy(highDetailWaveform = true)))
    }

    @Test
    fun experimentalEncodeDecodeRoundTrips() {
        assertEquals("waveform=0;recorder=0", encodeExperimentalSettings(ExperimentalSettings()))
        assertEquals(
            "waveform=1;recorder=0",
            encodeExperimentalSettings(ExperimentalSettings(highDetailWaveform = true)),
        )
        assertEquals(
            "waveform=0;recorder=1",
            encodeExperimentalSettings(ExperimentalSettings(performanceRecorder = true)),
        )
        assertEquals(
            "waveform=1;recorder=1",
            encodeExperimentalSettings(ExperimentalSettings(highDetailWaveform = true, performanceRecorder = true)),
        )
        val all = listOf(false, true).flatMap { wave ->
            listOf(false, true).map { rec -> ExperimentalSettings(wave, rec) }
        }
        all.forEach { settings ->
            assertEquals(settings, decodeExperimentalSettings(encodeExperimentalSettings(settings)))
        }
    }

    @Test
    fun experimentalDecodeKeepsDefaultsForBadInput() {
        val defaults = ExperimentalSettings()
        assertEquals(defaults, decodeExperimentalSettings(null))
        assertEquals(defaults, decodeExperimentalSettings(""))
        assertEquals(defaults, decodeExperimentalSettings("   "))
        assertEquals(defaults, decodeExperimentalSettings("not a setting"))
        assertEquals(defaults, decodeExperimentalSettings("waveform=maybe;recorder=2"))
        assertEquals(defaults, decodeExperimentalSettings("waveform=0;recorder=0;unknown=1"))
        assertEquals(ExperimentalSettings(highDetailWaveform = true), decodeExperimentalSettings("waveform=true"))
        assertEquals(ExperimentalSettings(performanceRecorder = true), decodeExperimentalSettings("recorder=TRUE"))
        assertEquals(
            ExperimentalSettings(highDetailWaveform = true, performanceRecorder = true),
            decodeExperimentalSettings(" waveform = 1 ; recorder = true "),
        )
        assertEquals(
            ExperimentalSettings(performanceRecorder = true),
            decodeExperimentalSettings("waveform=0;recorder=1"),
        )
    }

    // --- Performance recorder ----------------------------------------------------

    @Test
    fun recorderDisabledKeepsNoData() {
        PerformanceRecorder.setEnabled(false)
        PerformanceRecorder.reset()
        PerformanceRecorder.record("app_start", 12.0)
        PerformanceRecorder.record(PerfMetric.LibraryLoad, 8.0)
        PerformanceRecorder.increment("library_loads")
        assertTrue(PerformanceRecorder.snapshot().isEmpty)
        assertEquals(2, PerformanceRecorder.formatReport().lines().size)
        assertTrue(PerformanceRecorder.formatReport().contains("No data recorded."))
    }

    @Test
    fun recorderTimingStatistics() {
        PerformanceRecorder.setEnabled(true)
        PerformanceRecorder.reset()
        PerformanceRecorder.record("x", 4.0)
        PerformanceRecorder.record("x", 6.0)
        val stat = PerformanceRecorder.snapshot().timings.getValue("x")
        assertEquals(2, stat.count)
        assertEquals(10.0, stat.totalMs, 0.0001)
        assertEquals(4.0, stat.minMs, 0.0001)
        assertEquals(6.0, stat.maxMs, 0.0001)
        assertEquals(6.0, stat.lastMs, 0.0001)
        assertEquals(5.0, stat.avgMs, 0.0001)
        assertEquals(0.0, TimingStat(0, 0.0, 0.0, 0.0, 0.0).avgMs, 0.0001)
        assertEquals(5.0, TimingStat(2, 10.0, 4.0, 6.0, 6.0).avgMs, 0.0001)
    }

    @Test
    fun recorderIgnoresBadTimingsAndUsesMetricKeys() {
        PerformanceRecorder.setEnabled(true)
        PerformanceRecorder.reset()
        PerformanceRecorder.record("", 3.0)
        PerformanceRecorder.record("   ", 3.0)
        PerformanceRecorder.record("x", -1.0)
        PerformanceRecorder.record("x", Double.NaN)
        PerformanceRecorder.record("x", Double.POSITIVE_INFINITY)
        PerformanceRecorder.record("x", Double.NEGATIVE_INFINITY)
        assertTrue(PerformanceRecorder.snapshot().isEmpty)

        PerformanceRecorder.record("zero", 0.0)
        assertEquals(0.0, PerformanceRecorder.snapshot().timings.getValue("zero").avgMs, 0.0001)
        PerformanceRecorder.record(PerfMetric.AppStart, 12.0)
        PerformanceRecorder.record(PerfMetric.ArtworkLoad, 3.0)
        PerformanceRecorder.record(PerfMetric.PaletteLoad, 2.0)
        PerformanceRecorder.record(PerfMetric.LibraryLoad, 7.0)
        val timings = PerformanceRecorder.snapshot().timings
        assertTrue(timings.containsKey("app_start"))
        assertTrue(timings.containsKey("artwork_load"))
        assertTrue(timings.containsKey("palette_load"))
        assertTrue(timings.containsKey("library_load"))
        assertEquals(12.0, timings.getValue("app_start").lastMs, 0.0001)
    }

    @Test
    fun recorderCountersAndResetAndDisable() {
        PerformanceRecorder.setEnabled(true)
        PerformanceRecorder.reset()
        PerformanceRecorder.increment(PerfCounter.ArtworkLoaded)
        PerformanceRecorder.increment(PerfCounter.ArtworkLoaded, 4)
        PerformanceRecorder.increment(PerfCounter.ArtworkLoaded, -2)
        PerformanceRecorder.increment(PerfCounter.ArtworkLoaded, 0)
        PerformanceRecorder.increment("", 1)
        assertEquals(3L, PerformanceRecorder.snapshot().counters.getValue(PerfCounter.ArtworkLoaded))

        val before = PerformanceRecorder.snapshot()
        PerformanceRecorder.record("x", 5.0)
        assertEquals(1, PerformanceRecorder.snapshot().timings.getValue("x").count)
        assertFalse(before.timings.containsKey("x"))

        PerformanceRecorder.setEnabled(false)
        assertTrue(before.counters.isNotEmpty())
        PerformanceRecorder.record("x", 9.0)
        PerformanceRecorder.increment(PerfCounter.ArtworkLoaded)
        assertEquals(1, PerformanceRecorder.snapshot().timings.getValue("x").count)
        assertEquals(3L, PerformanceRecorder.snapshot().counters.getValue(PerfCounter.ArtworkLoaded))

        PerformanceRecorder.reset()
        assertTrue(PerformanceRecorder.snapshot().isEmpty)
        assertTrue(PerformanceRecorder.enabled.not())
        PerformanceRecorder.record("x", 1.0)
        assertTrue(PerformanceRecorder.snapshot().isEmpty)
    }

    @Test
    fun recorderFormatMsAndReport() {
        assertEquals("5.0", PerformanceRecorder.formatMs(5.0))
        assertEquals("12.3", PerformanceRecorder.formatMs(12.34))
        assertEquals("0.0", PerformanceRecorder.formatMs(0.0))

        val empty = PerformanceRecorder.formatReport(PerformanceSnapshot())
        assertTrue(empty.contains("No data recorded."))
        assertFalse(empty.contains("Timings:"))

        PerformanceRecorder.setEnabled(true)
        PerformanceRecorder.reset()
        PerformanceRecorder.record(PerfMetric.AppStart, 10.0)
        PerformanceRecorder.record(PerfMetric.AppStart, 20.0)
        PerformanceRecorder.increment(PerfCounter.ArtworkLoaded, 3)
        val report = PerformanceRecorder.formatReport()
        assertTrue(report.startsWith("Glass Player performance report"))
        assertTrue(report.contains("Timings:"))
        assertTrue(report.contains("app_start: runs=2 avg=15.0 ms min=10.0 ms max=20.0 ms last=20.0 ms"))
        assertTrue(report.contains("Counters:"))
        assertTrue(report.contains("artwork_loaded=3"))
        assertFalse(report.contains("No data recorded."))
    }

    @Test
    fun recorderTimedMeasuresOnlyWhenEnabled() {
        PerformanceRecorder.setEnabled(false)
        assertEquals(42, PerformanceRecorder.timed(PerfMetric.AppStart) { 42 })
        assertTrue(PerformanceRecorder.snapshot().isEmpty)

        PerformanceRecorder.setEnabled(true)
        PerformanceRecorder.reset()
        assertEquals("ok", PerformanceRecorder.timed(PerfMetric.PaletteLoad) { "ok" })
        val stat = PerformanceRecorder.snapshot().timings.getValue(PerfMetric.PaletteLoad.key)
        assertEquals(1, stat.count)
        assertTrue(stat.lastMs >= 0.0)
        assertEquals(stat.lastMs, stat.avgMs, 0.0001)
    }

    // --- Resources, locales config and manifest -----------------------------------

    @Test
    fun localesConfigListsAllSixteenLanguages() {
        val root = parseXml(File(resDir(), "xml/locales_config.xml"))
        val tags = elements(root, "locale").map { it.getAttribute("android:name") }
        assertEquals(16, tags.size)
        assertEquals(AppLanguage.configTags.toSet(), tags.toSet())
        tags.forEach { assertTrue(it.isNotBlank()) }
    }

    @Test
    fun manifestStaysOfflineAndDeclaresLocaleConfig() {
        val manifest = manifestFile().readText()
        assertFalse(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertTrue(manifest.contains("android:localeConfig=\"@xml/locales_config\""))
        assertTrue(manifest.contains("android:supportsRtl=\"true\""))
        assertTrue(manifest.contains("android.permission.READ_MEDIA_AUDIO"))
    }

    @Test
    fun everyLocaleHasEveryNewStringWithMatchingPlaceholders() {
        val base = stringsByKey(File(resDir(), "values/strings.xml"))
        val baseOnly = setOf(
            "app_name",
            "tile_play_music", "tile_shuffle_all", "tile_last_queue", "tile_sleep_timer",
            "widget_bar_name", "widget_bar_description", "widget_controls_name", "widget_controls_description",
            "widget_grid_name", "widget_grid_description", "widget_pill_name", "widget_pill_description",
            "widget_lyrics_name", "widget_lyrics_description",
        )
        val required = base.keys - baseOnly
        assertTrue(required.size >= 120)
        listOf("common_back", "common_next", "common_close", "common_done", "settings_title", "card_language").forEach {
            assertTrue("missing base key $it", it in required)
        }

        localeFolders().forEach { (folder, language) ->
            val file = File(resDir(), "$folder/strings.xml")
            assertTrue("missing $file", file.isFile)
            val entries = stringsByKey(file)
            required.forEach { key ->
                val value = entries[key]
                assertNotNull("$folder missing string $key", value)
                assertTrue("$folder empty string $key", value!!.isNotBlank())
                assertEquals(
                    "$folder placeholder mismatch for $key",
                    placeholders(base.getValue(key)),
                    placeholders(value),
                )
            }
            if (folder == "values") {
                // The base file also keeps the existing widget and tile strings.
                assertEquals(base.size, entries.size)
                baseOnly.forEach { key -> assertTrue("base missing $key", key in entries) }
            } else {
                // Existing base-only entries fall back to values/strings.xml.
                assertEquals(required.size, entries.size)
                baseOnly.forEach { key -> assertFalse("$folder should not override $key", key in entries) }
            }
            assertTrue(language.nativeName.isNotBlank())
        }
    }

    @Test
    fun everyLocaleHasBothChangelogArraysWithRightCounts() {
        assertEquals(listOf("1.1", "1.0"), APP_CHANGELOG.map { it.version })
        localeFolders().forEach { (folder, _) ->
            val root = parseXml(File(resDir(), "$folder/strings.xml"))
            val arrays = elements(root, "string-array").associateBy { it.getAttribute("name") }
            val v11 = arrays["changelog_1_1"]
            val v10 = arrays["changelog_1_0"]
            assertNotNull("$folder missing changelog_1_1", v11)
            assertNotNull("$folder missing changelog_1_0", v10)
            val items11 = elements(v11!!, "item").map { unescape(it.textContent) }
            val items10 = elements(v10!!, "item").map { unescape(it.textContent) }
            assertEquals("$folder changelog_1_1 size", 5, items11.size)
            assertEquals("$folder changelog_1_0 size", 4, items10.size)
            assertTrue(items11.all { it.isNotBlank() })
            assertTrue(items10.all { it.isNotBlank() })
            assertTrue("$folder duplicate 1.1 bullets", items11.toSet().size == 5)
            assertTrue("$folder duplicate 1.0 bullets", items10.toSet().size == 4)
            if (folder == "values") {
                assertEquals(APP_CHANGELOG[0].highlights, items11)
                assertEquals(APP_CHANGELOG[1].highlights, items10)
            }
        }
    }

    @Test
    fun everyLocaleHasPluralsInEveryRequiredCategory() {
        localeFolders().forEach { (folder, language) ->
            val root = parseXml(File(resDir(), "$folder/strings.xml"))
            val plurals = elements(root, "plurals").associateBy { it.getAttribute("name") }
            listOf("plural_runs", "plural_audio_outputs").forEach { name ->
                val element = plurals[name]
                assertNotNull("$folder missing plurals $name", element)
                val items = elements(element!!, "item")
                val byQuantity = items.associate { it.getAttribute("quantity") to it.textContent }
                assertEquals("$folder $name duplicate quantity", items.size, byQuantity.size)
                val expected = pluralCategories(language).map { it.key }
                assertEquals("$folder $name categories", expected.toSet(), byQuantity.keys)
                pluralCategories(language).forEach { quantity ->
                    val text = byQuantity.getValue(quantity.key)
                    assertTrue("$folder $name/${quantity.key} blank or missing %d", text.contains("%d"))
                }
            }
        }
    }

    // --- Helpers -----------------------------------------------------------------

    private fun resDir(): File {
        val direct = File("src/main/res")
        return if (direct.isDirectory) direct else File("app/src/main/res")
    }

    private fun manifestFile(): File {
        val direct = File("src/main/AndroidManifest.xml")
        return if (direct.isFile) direct else File("app/src/main/AndroidManifest.xml")
    }

    private fun localeFolders(): List<Pair<String, AppLanguage>> =
        listOf("values" to AppLanguage.English) + AppLanguage.translated.map { it.resourceQualifier to it }

    private fun parseXml(file: File): Element {
        val factory = DocumentBuilderFactory.newInstance()
        val document = factory.newDocumentBuilder().parse(file)
        return document.documentElement
    }

    private fun elements(parent: Element, tag: String): List<Element> {
        val nodes = parent.getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun stringsByKey(file: File): Map<String, String> {
        val root = parseXml(file)
        return elements(root, "string").associate { it.getAttribute("name") to it.textContent }
    }

    private fun placeholders(text: String): List<String> =
        Regex("%(\\d+\\$)?[ds]").findAll(text).map { it.value }.sorted().toList()

    private fun unescape(text: String): String =
        text.replace("\\'", "'").replace("\\\"", "\"")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
}
