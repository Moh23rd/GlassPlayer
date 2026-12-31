package app.phonokeep.player

import app.phonokeep.player.info.APP_CHANGELOG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards the changelog texts in every app language.
 *
 * Every note of [APP_CHANGELOG] is shown through UiTextMap, and the release
 * workflow uses the same map to fill the translated notes of update.json. The
 * map is generated Kotlin source, so a note that names the app is stored with
 * the `${Brand.NAME}` placeholder. A check that reads the map as raw text does
 * not see that note (the name differs at run time), and the note silently stays
 * English. This test resolves the name the way the app does and checks that
 * every changelog note has a map entry with text in English and all 15
 * translated languages.
 */
class ChangelogTextTest {

    @Test
    fun everyChangelogNoteHasUiTextInEnglishAndAllFifteenLanguages() {
        val notes = APP_CHANGELOG.flatMap { it.highlights }
        assertTrue("The changelog should hold notes", notes.size >= 17)
        assertTrue("The changelog should hold a note that names the app", notes.any { it.contains(Brand.NAME) })

        // Keys are resolved the way the app sees them: escapes undone, ${Brand.NAME} filled in.
        val ids = uiTextIds()
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!.sortedBy { it.name }
        assertEquals("All 15 translated locales should be present", 15, locales.size)
        val localeStrings = locales.associate { dir -> dir.name to stringsByKey(File(dir, "strings.xml")) }

        notes.forEach { note ->
            val id = ids[note]
            assertNotNull("Changelog note has no UiTextMap entry: $note", id)
            val english = defaultStrings[id]
            assertFalse("values/strings.xml should hold $id with text", english.isNullOrBlank())
            assertEquals(
                "values/strings.xml $id should read like the changelog note",
                note,
                english!!.replace(Brand.TOKEN, Brand.NAME),
            )
            localeStrings.forEach { (locale, strings) ->
                val translated = strings[id]
                assertFalse("$locale/strings.xml is missing $id ($note)", translated.isNullOrBlank())
                assertFalse("$locale/strings.xml keeps $id in English ($note)", translated == english)
            }
        }
    }

    private fun resDir(): File {
        val direct = File("src/main/res")
        return if (direct.isDirectory) direct else File("app/src/main/res")
    }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }

    /** UiTextMap.kt as English note -> string id, with `${Brand.NAME}` resolved to the app name. */
    private fun uiTextIds(): Map<String, String> {
        val mapText = sourceFile("ui/UiTextMap.kt").readText()
        return Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s+to\\s+R\\.string\\.(ui_\\d+)")
            .findAll(mapText)
            .associate { match ->
                val key = unescapeKotlin(match.groupValues[1]).replace("\${Brand.NAME}", Brand.NAME)
                key to match.groupValues[2]
            }
    }

    private fun stringsByKey(file: File): Map<String, String> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val nodes = root.getElementsByTagName("string")
        return (0 until nodes.length).associate { index ->
            val element = nodes.item(index) as Element
            element.getAttribute("name") to androidUnescape(element.textContent)
        }
    }

    /** Undoes the Kotlin escapes used in UiTextMap.kt string literals. */
    private fun unescapeKotlin(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                val next = text[i + 1]
                when (next) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    '"', '\\', '\'', '$' -> out.append(next)
                    else -> out.append(c).append(next)
                }
                i += 2
            } else {
                out.append(c)
                i += 1
            }
        }
        return out.toString()
    }

    /** Undoes the Android string escapes used in strings.xml. */
    private fun androidUnescape(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                val next = text[i + 1]
                when (next) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    '\'', '"', '@', '?', '\\' -> out.append(next)
                    else -> out.append(c).append(next)
                }
                i += 2
            } else {
                out.append(c)
                i += 1
            }
        }
        return out.toString()
    }
}
