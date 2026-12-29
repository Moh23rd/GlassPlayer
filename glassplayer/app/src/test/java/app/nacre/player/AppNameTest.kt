package app.nacre.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the app-name setup.
 *
 * The name lives in one place, `app.name` in `glassplayer/gradle.properties`. The
 * build makes the launcher label (`app_name`) and [Brand.NAME] from it, and every
 * translated text holds the `{app}` placeholder instead of the name. When the name
 * changes, [theOldNameIsGoneFromUserFacingText] scans the strings, the English UI
 * text map and the string literals in the app code for the old name and fails with
 * every place that was not updated. Saved-data keys such as `nacre_settings` are
 * lowercase and on the keep list, so they never match the old name.
 */
class AppNameTest {
    /** The app's first name; after a rename it must not be left in user-facing text. */
    private val oldName = "Nacre"

    private fun resDir(): File {
        val direct = File("src/main/res")
        return (if (direct.isDirectory) direct else File("app/src/main/res")).absoluteFile
    }

    /** app/src/main. */
    private fun mainDir(): File = resDir().parentFile!!

    /** The Android project folder (glassplayer), which holds gradle.properties. */
    private fun projectDir(): File = mainDir().parentFile!!.parentFile!!.parentFile!!

    private fun stringsFiles(): List<File> = resDir().listFiles { file ->
        file.isDirectory && file.name.startsWith("values") && File(file, "strings.xml").isFile
    }!!.sortedBy { it.name }.map { File(it, "strings.xml") }

    /** A `strings.xml` as id -> text, with the XML escapes undone. */
    private fun stringsByKey(file: File): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>").findAll(file.readText()).associate { match ->
            val text = match.groupValues[2]
                .replace("\\'", "'")
                .replace("\\\"", "\"")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
            match.groupValues[1] to text
        }

    @Test
    fun nameComesFromOnePlace() {
        val gradleProperties = File(projectDir(), "gradle.properties").readText()
        val property = Regex("(?m)^app\\.name=(.+)$").find(gradleProperties)?.groupValues?.get(1)?.trim()
        assertEquals("gradle.properties should hold app.name", Brand.NAME, property)
        assertTrue(Brand.NAME.isNotBlank())

        // The build makes the launcher label and Brand.NAME from that same property.
        val appGradle = File(projectDir(), "app/build.gradle.kts").readText()
        assertTrue(appGradle.contains("resValue(\"string\", \"app_name\", appName)"))
        assertTrue(appGradle.contains("buildConfigField(\"String\", \"APP_NAME\""))
        val settings = File(projectDir(), "settings.gradle.kts").readText()
        assertTrue(settings.contains("rootProject.name = providers.gradleProperty(\"app.name\").get()"))

        // No second copy of the name in the resources or the manifest.
        val manifest = File(mainDir(), "AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:label=\"@string/app_name\""))
        stringsFiles().forEach { file ->
            assertFalse(
                "${file.parentFile.name}/strings.xml should not define app_name (the build generates it)",
                file.readText().contains("name=\"app_name\""),
            )
        }
    }

    @Test
    fun nameTextsUseThePlaceholderInEveryLanguage() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        // Every English UI key that names the app must point to a text with the {app} placeholder.
        val map = File(mainDir(), "java/app/nacre/player/ui/UiTextMap.kt").readText()
        var namedKeys = 0
        Regex("\"([^\"\\n]*)\" to R\\.string\\.(ui_\\w+)").findAll(map).forEach { match ->
            if ("Brand.NAME" in match.groupValues[1]) {
                namedKeys++
                val id = match.groupValues[2]
                assertTrue("values/strings.xml $id should hold the {app} placeholder", defaultStrings[id]?.contains(Brand.TOKEN) == true)
            }
        }
        assertEquals("UiTextMap should hold the 7 texts that name the app", 7, namedKeys)
        assertTrue(defaultStrings["ui_0008"]?.startsWith("About ") == true)

        // Every phrase pattern that names the app must point to a text with the placeholder.
        var namedPatterns = 0
        map.lines().filter { it.contains("Regex(") && it.contains("R.string.") && it.contains("Brand.NAME") }.forEach { line ->
            namedPatterns++
            val id = Regex("R\\.string\\.(ui_\\w+)").find(line)!!.groupValues[1]
            assertTrue("values/strings.xml $id should hold the {app} placeholder", defaultStrings[id]?.contains(Brand.TOKEN) == true)
        }
        assertEquals("UiTextMap should hold the 3 update texts that name the app", 3, namedPatterns)

        // The default strings name the app 10 times, and every locale keeps the placeholder in the same texts.
        val tokenIds = defaultStrings.filterValues { it.contains(Brand.TOKEN) }.keys
        assertEquals(10, tokenIds.size)
        val locales = stringsFiles().filter { it.parentFile.name != "values" }
        assertEquals(15, locales.size)
        locales.forEach { file ->
            val translated = stringsByKey(file)
            val missing = tokenIds.filter { id -> translated[id]?.contains(Brand.TOKEN) != true }
            assertTrue("${file.parentFile.name}/strings.xml: texts without the {app} placeholder: $missing", missing.isEmpty())
            // And no locale adds the placeholder to a text that does not have it in English.
            val extra = translated.filterValues { it.contains(Brand.TOKEN) }.keys - tokenIds
            assertTrue("${file.parentFile.name}/strings.xml: unexpected {app} placeholder in $extra", extra.isEmpty())
        }
    }

    /** True when a translated or English UI text still carries the old name. */
    private fun uiTextHasOldName(text: String, old: String): Boolean = text.contains(old, ignoreCase = true)

    /**
     * True when one line of Kotlin source has a string literal with the old name.
     * Comments are ignored, and the match is case-sensitive ("Nacre"), so the keep-list
     * keys such as "nacre_settings", "nacre-backup" and "app.nacre.player" never match.
     */
    private fun kotlinLineHasOldName(line: String, old: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) return false
        val code = line.substringBefore("//")
        return Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(code).any { match ->
            match.groupValues[1].contains(old)
        }
    }

    @Test
    fun theScanCatchesTheOldNameWhenTheNameChanges() {
        // The detectors work while the app still has its first name.
        assertTrue(uiTextHasOldName("Welcome to Nacre", oldName))
        assertTrue(uiTextHasOldName("Diese Datei ist keine Nacre-Sicherung.", oldName))
        assertTrue(uiTextHasOldName("关于 nacre", oldName))
        assertFalse(uiTextHasOldName("Welcome to {app}", oldName))

        assertTrue(kotlinLineHasOldName("CodaText(\"About Nacre\")", oldName))
        assertTrue(kotlinLineHasOldName("val x = \"Nacre\" + y", oldName))
        assertTrue(kotlinLineHasOldName("\"Allow access to audio files so Nacre can build your library\"", oldName))
        assertFalse(kotlinLineHasOldName("CodaText(\"About ${'$'}{Brand.NAME}\")", oldName))
        assertFalse(kotlinLineHasOldName("SheetNote(\"${'$'}{Brand.NAME} 1.3 · 2026-12-29\") // was Nacre", oldName))
        assertFalse(kotlinLineHasOldName("private const val PREFS = \"nacre_widget\"", oldName))
        assertFalse(kotlinLineHasOldName("private const val MARK = \"nacre-backup\"", oldName))
        assertFalse(kotlinLineHasOldName("val uri = \"content://app.nacre.player/track\"", oldName))
        assertFalse(kotlinLineHasOldName("// The Nacre icon in the launcher", oldName))
    }

    @Test
    fun theOldNameIsGoneFromUserFacingText() {
        if (Brand.NAME == oldName) return // Still on the first name: nothing to check yet.
        val hits = mutableListOf<String>()

        // Every string resource in every language.
        stringsFiles().forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                if (uiTextHasOldName(line, oldName)) hits += "${file.parentFile.name}/strings.xml:${index + 1}"
            }
        }

        // The generated English UI text map: keys and phrase patterns.
        val mapFile = File(mainDir(), "java/app/nacre/player/ui/UiTextMap.kt")
        mapFile.readLines().forEachIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("import ") || trimmed.startsWith("package ")) return@forEachIndexed
            if (uiTextHasOldName(line, oldName)) hits += "UiTextMap.kt:${index + 1}"
        }

        // String literals in the app code (screens, widget, backup, update, info, tags, exports).
        File(mainDir(), "java").walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                if (kotlinLineHasOldName(line, oldName)) hits += "${file.name}:${index + 1}: ${line.trim()}"
            }
        }

        assertTrue(
            "Old name \"$oldName\" is still in user-facing text (${hits.size} places):\n" + hits.joinToString("\n"),
            hits.isEmpty(),
        )
    }
}
