package app.phonokeep.player

import app.phonokeep.player.info.APP_CHANGELOG
import app.phonokeep.player.info.APP_LICENCES
import app.phonokeep.player.info.ChangelogVersion
import app.phonokeep.player.info.LicenceKind
import app.phonokeep.player.info.releaseFor
import app.phonokeep.player.i18n.AppLanguage
import app.phonokeep.player.i18n.PluralQuantity
import app.phonokeep.player.i18n.pluralCategories
import app.phonokeep.player.i18n.pluralQuantity
import app.phonokeep.player.ui.uiPluralCounts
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
    @Test
    fun pluralCountFormsCoverRussianCzechAndSlovak() {
        // The eight count templates of the app: songs, albums, artists, plays, minutes, days,
        // times and channels.
        val templateIds = listOf(
            R.string.ui_t_songs, R.string.ui_t_albums, R.string.ui_t_artists, R.string.ui_t_plays,
            R.string.ui_t_minutes, R.string.ui_t_days, R.string.ui_t_times, R.string.ui_t_channels,
        )
        assertEquals(templateIds.size, templateIds.toSet().size)
        assertEquals(templateIds.size, uiPluralCounts.size)
        templateIds.forEach { id -> assertTrue("$id should map to a plurals resource", id in uiPluralCounts) }

        val names = listOf(
            "ui_p_songs", "ui_p_albums", "ui_p_artists", "ui_p_plays",
            "ui_p_minutes", "ui_p_days", "ui_p_times", "ui_p_channels",
        )
        // Counts that pick every integer form of the three languages (1, 2..4, 5+, 11..14, 21, 22, 25...).
        val counts = listOf(0L, 1L, 2L, 3L, 4L, 5L, 11L, 14L, 21L, 22L, 25L, 100L, 101L, 111L)
        mapOf(
            "values-ru" to AppLanguage.Russian,
            "values-cs" to AppLanguage.Czech,
            "values-sk" to AppLanguage.Slovak,
        ).forEach { (folder, language) ->
            val plurals = pluralsByKey(File(resDir(), "$folder/strings.xml"))
            names.forEach { name ->
                val forms = plurals[name]
                assertNotNull("$folder should hold the plurals $name", forms)
                counts.forEach { count ->
                    val key = pluralQuantity(language, count).key
                    val form = forms!![key]
                    assertNotNull("$folder $name should hold the \"$key\" form for $count", form)
                    assertTrue("$folder $name \"$key\" should hold %d", form!!.contains("%d"))
                    assertTrue("$folder $name \"$key\" should have a word", form.replace("%d", "").isNotBlank())
                }
            }
        }

        // The three languages differ in their forms: 1, 2..4 and 5+ never read the same as before.
        assertEquals("%d песня", pluralForm("values-ru", "ui_p_songs", "one"))
        assertEquals("%d песни", pluralForm("values-ru", "ui_p_songs", "few"))
        assertEquals("%d песен", pluralForm("values-ru", "ui_p_songs", "many"))
        assertEquals("%d альбома", pluralForm("values-ru", "ui_p_albums", "few"))
        assertEquals("%d исполнителя", pluralForm("values-ru", "ui_p_artists", "few"))
        assertEquals("%d воспроизведения", pluralForm("values-ru", "ui_p_plays", "few"))
        assertEquals("%d píseň", pluralForm("values-cs", "ui_p_songs", "one"))
        assertEquals("%d písně", pluralForm("values-cs", "ui_p_songs", "few"))
        assertEquals("%d písní", pluralForm("values-cs", "ui_p_songs", "other"))
        assertEquals("%d alba", pluralForm("values-cs", "ui_p_albums", "few"))
        assertEquals("%d skladba", pluralForm("values-sk", "ui_p_songs", "one"))
        assertEquals("%d skladby", pluralForm("values-sk", "ui_p_songs", "few"))
        assertEquals("%d skladieb", pluralForm("values-sk", "ui_p_songs", "other"))
        assertEquals("%d albumy", pluralForm("values-sk", "ui_p_albums", "few"))
        assertEquals("%d prehratia", pluralForm("values-sk", "ui_p_plays", "few"))

        // Every locale defines the eight plurals. English has "one" and "other"; the twelve
        // languages without true plural forms keep their "%d ..." template as "other", so
        // their output is exactly the same as before.
        assertEquals("%d song", pluralForm("values", "ui_p_songs", "one"))
        assertEquals("%d songs", pluralForm("values", "ui_p_songs", "other"))
        val fullFormLocales = setOf("values-ru", "values-cs", "values-sk")
        (listOf("values") + AppLanguage.translated.map { it.resourceQualifier }).forEach { folder ->
            val file = File(resDir(), "$folder/strings.xml")
            val plurals = pluralsByKey(file)
            val strings = stringsByKey(file)
            names.forEach { name ->
                val forms = plurals[name]
                assertNotNull("$folder should hold the plurals $name", forms)
                val other = forms!!["other"]
                assertNotNull("$folder $name should hold the \"other\" item", other)
                assertTrue("$folder $name \"other\" should hold %d", other!!.contains("%d"))
                if (folder != "values" && folder !in fullFormLocales) {
                    val template = strings.getValue("ui_t_" + name.removePrefix("ui_p_"))
                    assertEquals("$folder $name should keep its template", template, other)
                }
            }
        }
    }

    // --- Changelog and licences ------------------------------------------------

    @Test
    fun releaseForMatchesExactPrefixedAndBuildVersions() {
        val entries = listOf(
            ChangelogVersion("1.1", "2027-01-10", listOf("Later")),
            ChangelogVersion("1.0", "2026-12-29", listOf("First")),
        )
        assertEquals("1.1", releaseFor("1.1", entries).version)
        assertEquals("1.1", releaseFor("v1.1", entries).version)
        assertEquals("1.1", releaseFor("1.1-beta", entries).version)
        assertEquals("1.1", releaseFor("1.1+4", entries).version)
        assertEquals("1.0", releaseFor("1.0", entries).version)
        assertEquals("1.0", releaseFor("v1.0", entries).version)
        assertEquals("1.0", releaseFor(" 1.0 ", entries).version)
        assertEquals("1.0", releaseFor("1.0-beta", entries).version)
        assertEquals("1.0", releaseFor("1.0+debug", entries).version)
        assertEquals("1.1", releaseFor("", entries).version)
        assertEquals("1.1", releaseFor("   ", entries).version)
        assertEquals("1.1", releaseFor("9.9", entries).version)
        // A full three-part build version has no entry of its own, so it gets the newest notes.
        assertEquals("1.1", releaseFor("1.0.0", entries).version)
        // The real changelog starts at 1.0, newest first, and is the fallback for every other version.
        assertEquals("1.0", releaseFor("1.0").version)
        assertEquals("1.1", releaseFor("1.1").version)
        assertEquals("1.2", releaseFor("1.2").version)
        assertEquals("1.3", releaseFor("1.3").version)
        assertEquals("1.3", releaseFor("9.9").version)
    }

    @Test
    fun changelogStartsAtOnePointZeroWithNonEmptyHighlights() {
        assertEquals(listOf("1.3", "1.2", "1.1", "1.0"), APP_CHANGELOG.map { it.version })
        assertEquals(listOf("2026-12-30", "2026-12-30", "2026-12-30", "2026-12-30"), APP_CHANGELOG.map { it.date })
        assertEquals(2, APP_CHANGELOG[0].highlights.size)
        assertEquals(3, APP_CHANGELOG[1].highlights.size)
        assertEquals(2, APP_CHANGELOG[2].highlights.size)
        assertEquals(10, APP_CHANGELOG[3].highlights.size)
        assertTrue(APP_CHANGELOG.all { entry -> entry.highlights.all { it.isNotBlank() } })
    }

    @Test
    fun licencesCoverTheProjectsAndKinds() {
        assertEquals(10, APP_LICENCES.size)
        val byName = APP_LICENCES.associateBy { it.name }
        assertEquals(LicenceKind.Gpl, byName[Brand.NAME]?.licence)
        assertEquals(LicenceKind.Mit, byName["Phosphor Icons"]?.licence)
        assertEquals(LicenceKind.Mit, byName["Liquid Glass kit (tab bar motion and glass tokens)"]?.licence)
        assertEquals(LicenceKind.Apache, byName["AndroidX Media3"]?.licence)
        assertEquals(LicenceKind.Apache, byName["Kotlin"]?.licence)
        assertEquals(LicenceKind.Apache, byName["Kotlin Coroutines"]?.licence)
        assertEquals(LicenceKind.Apache, byName["Guava"]?.licence)
        assertEquals(LicenceKind.Apache, byName["LiquidDroid glass (RuneBackdrop)"]?.licence)
        assertEquals(LicenceKind.Ofl, byName["Allo"]?.licence)
        val allNames = APP_LICENCES.joinToString(" ") { it.name }
        assertTrue(allNames.contains("AndroidX"))
        assertTrue(allNames.contains("Compose"))
        assertEquals(APP_LICENCES.size, APP_LICENCES.map { it.name }.toSet().size)
        assertTrue(APP_LICENCES.all { it.name.isNotBlank() && it.copyright.isNotBlank() })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Mit })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Apache })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Ofl })
        assertTrue(APP_LICENCES.any { it.licence == LicenceKind.Gpl })
        // The panel shows the short licence name, never the enum name.
        assertEquals(listOf("MIT", "Apache 2.0", "OFL 1.1", "GPL-3.0"), LicenceKind.entries.map { it.label })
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
        assertTrue(manifest.contains(".update.UpdateInstalledReceiver"))
        assertTrue(manifest.contains("android.intent.action.MY_PACKAGE_REPLACED"))
        assertTrue(manifest.contains("android:localeConfig=\"@xml/locales_config\""))
        assertTrue(manifest.contains("android:supportsRtl=\"true\""))
        assertTrue(manifest.contains("android.permission.READ_MEDIA_AUDIO"))
    }

    @Test
    fun installedUpdateNotificationTextsAreTranslatedInEveryLocale() {
        val english = stringsByKey(File(resDir(), "values/strings.xml"))
        assertEquals("{app} %1\$s is installed", english.getValue("ui_t_update_complete"))
        assertEquals("Tap to open the app and see what's new.", unescape(english.getValue("ui_0469")))
        assertEquals("Installed updates", english.getValue("ui_0470"))
        localeFolders().filter { it.first != "values" }.forEach { (folder, _) ->
            val strings = stringsByKey(File(resDir(), "$folder/strings.xml"))
            listOf("ui_t_update_complete", "ui_0469", "ui_0470").forEach { id ->
                val text = strings[id]
                assertTrue("$folder should hold $id", !text.isNullOrBlank())
                assertTrue("$folder copies $id from English", text != english[id])
            }
            val title = strings.getValue("ui_t_update_complete")
            assertTrue("$folder title should hold {app}", title.contains("{app}"))
            assertTrue("$folder title should hold %1\$s", title.contains("%1\$s"))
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

    private fun pluralsByKey(file: File): Map<String, Map<String, String>> {
        val root = parseXml(file)
        return elements(root, "plurals").associate { plural ->
            val items = elements(plural, "item").associate { it.getAttribute("quantity") to it.textContent }
            plural.getAttribute("name") to items
        }
    }

    private fun pluralForm(folder: String, name: String, quantity: String): String =
        pluralsByKey(File(resDir(), "$folder/strings.xml")).getValue(name).getValue(quantity)

    private fun placeholders(text: String): List<String> =
        Regex("%(\\d+\\$)?[ds]").findAll(text).map { it.value }.sorted().toList()

    private fun unescape(text: String): String =
        text.replace("\\'", "'").replace("\\\"", "\"")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
}
