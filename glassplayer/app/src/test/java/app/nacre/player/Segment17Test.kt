package app.nacre.player

import app.nacre.player.info.APP_CHANGELOG
import app.nacre.player.info.APP_LICENCES
import app.nacre.player.info.LicenceKind
import app.nacre.player.info.releaseFor
import app.nacre.player.i18n.AppLanguage
import app.nacre.player.i18n.PluralQuantity
import app.nacre.player.i18n.pluralCategories
import app.nacre.player.i18n.pluralQuantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Segment 17: info logic and 15 languages. */
class Segment17Test {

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
    // --- Changelog and licences ------------------------------------------------

    @Test
    fun releaseForMatchesExactPrefixedAndBuildVersions() {
        assertEquals("1.3", releaseFor("1.3").version)
        assertEquals("1.3", releaseFor("v1.3").version)
        assertEquals("1.3", releaseFor("1.3-beta").version)
        assertEquals("1.3", releaseFor("1.3+4").version)
        assertEquals("1.2", releaseFor("1.2").version)
        assertEquals("1.2", releaseFor("v1.2").version)
        assertEquals("1.2", releaseFor("1.2-beta").version)
        assertEquals("1.2", releaseFor("1.2+3").version)
        assertEquals("1.1", releaseFor("1.1").version)
        assertEquals("1.1", releaseFor("v1.1").version)
        assertEquals("1.1", releaseFor(" 1.1 ").version)
        assertEquals("1.1", releaseFor("1.1-beta").version)
        assertEquals("1.1", releaseFor("1.1+debug").version)
        assertEquals("1.0", releaseFor("1.0").version)
        assertEquals("1.0", releaseFor("v1.0").version)
        assertEquals("1.0", releaseFor("1.0-alpha").version)
        assertEquals("1.0", releaseFor("1.0+2").version)
        assertEquals("1.3", releaseFor("").version)
        assertEquals("1.3", releaseFor("   ").version)
        assertEquals("1.3", releaseFor("9.9").version)
        // A full three-part build version has no entry of its own, so it gets the newest notes.
        assertEquals("1.3", releaseFor("1.0.0").version)
    }

    @Test
    fun changelogHasNewestFirstWithNonEmptyHighlights() {
        assertEquals(listOf("1.3", "1.2", "1.1", "1.0"), APP_CHANGELOG.map { it.version })
        assertEquals(listOf("2026-12-28", "2026-12-28", "2026-12-24", "2026-12-23"), APP_CHANGELOG.map { it.date })
        assertEquals(5, APP_CHANGELOG[0].highlights.size)
        assertEquals(5, APP_CHANGELOG[1].highlights.size)
        assertEquals(5, APP_CHANGELOG[2].highlights.size)
        assertEquals(4, APP_CHANGELOG[3].highlights.size)
        assertTrue(APP_CHANGELOG.all { entry -> entry.highlights.all { it.isNotBlank() } })
    }

    @Test
    fun licencesCoverTheProjectsAndKinds() {
        assertEquals(6, APP_LICENCES.size)
        val byName = APP_LICENCES.associateBy { it.name }
        assertEquals(LicenceKind.Mit, byName["Nacre"]?.licence)
        assertEquals(LicenceKind.Mit, byName["Phosphor Icons"]?.licence)
        assertEquals(LicenceKind.Apache, byName["AndroidX Media3"]?.licence)
        assertEquals(LicenceKind.Apache, byName["Kotlin"]?.licence)
        assertEquals(LicenceKind.Apache, byName["LiquidDroid glass (RuneBackdrop)"]?.licence)
        val allNames = APP_LICENCES.joinToString(" ") { it.name }
        assertTrue(allNames.contains("AndroidX"))
        assertTrue(allNames.contains("Compose"))
        assertEquals(APP_LICENCES.size, APP_LICENCES.map { it.name }.toSet().size)
        assertTrue(APP_LICENCES.all { it.name.isNotBlank() && it.copyright.isNotBlank() })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Mit })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Apache })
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
    fun manifestDeclaresUpdaterPermissionsAndLocaleConfig() {
        val manifest = manifestFile().readText()
        // Network access exists only for the in-app updater, and installing needs the install permission.
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertTrue(manifest.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertTrue(manifest.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue(manifest.contains(".update.UpdateInstallReceiver"))
        assertTrue(manifest.contains("android:localeConfig=\"@xml/locales_config\""))
        assertTrue(manifest.contains("android:supportsRtl=\"true\""))
        assertTrue(manifest.contains("android.permission.READ_MEDIA_AUDIO"))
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
