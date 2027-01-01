package app.phonokeep.player

import app.phonokeep.player.lyrics.LyricLine
import app.phonokeep.player.lyrics.LyricTranslation
import app.phonokeep.player.lyrics.Lyrics
import app.phonokeep.player.lyrics.LyricsParser
import app.phonokeep.player.lyrics.MAX_LYRICS_HITS_PER_SONG
import app.phonokeep.player.lyrics.plainText
import app.phonokeep.player.lyrics.searchLyricsTexts
import app.phonokeep.player.lyrics.translationFor
import app.phonokeep.player.lyrics.translationLanguageLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LyricsExtrasTest {
    private val head = """
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en">
    """.trimIndent()

    // --- TTML translations ------------------------------------------------------

    @Test
    fun inlineTranslationsSitUnderTheirLineAndRomanisationIsLeftOut() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en">
            <body><div>
            <p begin="00:01.000" end="00:04.000">Hello world<span ttm:role="x-translation" xml:lang="fr">Bonjour le monde</span><span ttm:role="x-translation" xml:lang="de">Hallo Welt</span></p>
            <p begin="00:05.000" end="00:08.000">Second line<span ttm:role="x-roman">Sekond lain</span></p>
            </div></body></tt>
        """.trimIndent()
        val lyrics = requireNotNull(LyricsParser.parse(raw))
        assertEquals(2, lyrics.lines.size)
        assertEquals("Hello world", lyrics.lines[0].text)
        assertEquals(listOf("fr", "de"), lyrics.lines[0].translations.map { it.lang })
        assertEquals("Bonjour le monde", lyrics.lines[0].translations[0].text)
        assertEquals("Hallo Welt", lyrics.lines[0].translations[1].text)
        // A romanised reading is neither sung text nor a translation.
        assertEquals("Second line", lyrics.lines[1].text)
        assertTrue(lyrics.lines[1].translations.isEmpty())
        assertEquals(listOf("fr", "de"), lyrics.translationLanguages)
        assertEquals("Bonjour le monde", lyrics.lines[0].translationFor("FR"))
        assertEquals("Hallo Welt", lyrics.lines[0].translationFor("de"))
        assertNull(lyrics.lines[0].translationFor("es"))
        assertNull(lyrics.lines[0].translationFor(null))
        assertEquals("Hello world\nSecond line", lyrics.plainText())
    }

    @Test
    fun headTranslationsLinkToLinesByKey() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:itunes="http://music.apple.com/lyric-ttml-extensions" xml:lang="en">
            <head><metadata><iTunesMetadata><translations>
            <translation xml:lang="ja"><text for="L1">こんにちは</text><text for="L2">さようなら</text></translation>
            <translation xml:lang="fr"><text for="L1">Salut</text></translation>
            </translations></iTunesMetadata></metadata></head>
            <body><div>
            <p begin="00:01.000" end="00:03.000" itunes:key="L1">Hello</p>
            <p begin="00:04.000" end="00:06.000" itunes:key="L2">Goodbye</p>
            <p begin="00:07.000" end="00:09.000" itunes:key="L3">Alone</p>
            </div></body></tt>
        """.trimIndent()
        val lyrics = requireNotNull(LyricsParser.parse(raw))
        assertEquals(3, lyrics.lines.size)
        assertEquals("Hello", lyrics.lines[0].text)
        assertEquals(listOf("ja" to "こんにちは", "fr" to "Salut"), lyrics.lines[0].translations.map { it.lang to it.text })
        assertEquals(listOf("ja" to "さようなら"), lyrics.lines[1].translations.map { it.lang to it.text })
        assertTrue(lyrics.lines[2].translations.isEmpty())
        assertEquals(listOf("ja", "fr"), lyrics.translationLanguages)
        assertEquals("Hello\nGoodbye\nAlone", lyrics.plainText())
    }

    @Test
    fun backgroundLineKeepsItsOwnTranslation() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en">
            <body><div>
            <p begin="00:01.000" end="00:05.000">Main line<span ttm:role="x-bg"> (echo)<span ttm:role="x-translation" xml:lang="fr">écho</span></span></p>
            </div></body></tt>
        """.trimIndent()
        val lyrics = requireNotNull(LyricsParser.parse(raw))
        assertEquals(2, lyrics.lines.size)
        assertEquals("Main line", lyrics.lines[0].text)
        assertTrue(lyrics.lines[0].translations.isEmpty())
        assertTrue(lyrics.lines[1].background)
        assertEquals("(echo)", lyrics.lines[1].text)
        assertEquals("écho", lyrics.lines[1].translationFor("fr"))
        assertEquals(listOf("fr"), lyrics.translationLanguages)
    }

    @Test
    fun inlineTranslationsWinAndEmptyOnesAreDropped() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xmlns:itunes="http://music.apple.com/lyric-ttml-extensions" xml:lang="en">
            <head><metadata><iTunesMetadata><translations>
            <translation xml:lang="fr"><text for="L1">Coucou</text></translation>
            <translation xml:lang="de"><text for="L1">Hallo</text></translation>
            </translations></iTunesMetadata></metadata></head>
            <body><div>
            <p begin="00:01.000" end="00:04.000" itunes:key="L1">Hi<span ttm:role="x-translation" xml:lang="fr">Salut</span><span ttm:role="x-translation" xml:lang="de">  </span><span ttm:role="x-translation">Hola</span></p>
            </div></body></tt>
        """.trimIndent()
        val lyrics = requireNotNull(LyricsParser.parse(raw))
        assertEquals(1, lyrics.lines.size)
        assertEquals("Hi", lyrics.lines[0].text)
        assertEquals(listOf("fr" to "Salut", "de" to "Hallo"), lyrics.lines[0].translations.map { it.lang to it.text })
    }

    @Test
    fun plainLyricsKeepBlankLinesOutOfTheCopiedText() {
        val lyrics = requireNotNull(LyricsParser.parse("First\n\nSecond"))
        assertEquals(listOf("First", "Second"), lyrics.lines.map { it.text })
        assertEquals("First\nSecond", lyrics.plainText())
        assertTrue(lyrics.translationLanguages.isEmpty())
    }

    @Test
    fun translationLanguagesListEachLanguageOnceInFileOrder() {
        val lyrics = Lyrics(
            synced = true,
            lines = listOf(
                LyricLine(0L, "a", translations = listOf(LyricTranslation("fr", "un"), LyricTranslation("FR", "deux"))),
                LyricLine(1000L, "b", translations = listOf(LyricTranslation("de", "zwei"), LyricTranslation("fr", "trois"))),
            ),
        )
        assertEquals(listOf("fr", "de"), lyrics.translationLanguages)
        assertEquals("un", lyrics.lines[0].translationFor("fr"))
        assertEquals("trois", lyrics.lines[1].translationFor("fr"))
        assertEquals("zwei", lyrics.lines[1].translationFor("DE"))
        assertNull(lyrics.lines[1].translationFor(""))
    }

    @Test
    fun languageLabelNamesTheTagInTheGivenLocale() {
        assertEquals("French", translationLanguageLabel("fr", Locale.ENGLISH))
        assertEquals("German", translationLanguageLabel("de", Locale.ENGLISH))
        assertEquals("français", translationLanguageLabel("fr", Locale.FRENCH))
        assertEquals("French (France)", translationLanguageLabel("fr-FR", Locale.ENGLISH))
        assertTrue(translationLanguageLabel("zh-Hans", Locale.ENGLISH).contains("Chinese"))
        assertEquals("xx", translationLanguageLabel("xx", Locale.ENGLISH))
        assertEquals("", translationLanguageLabel("  ", Locale.ENGLISH))
    }

    // --- Lyrics search ----------------------------------------------------------

    @Test
    fun searchFindsSongsInOrderWithTheirMatchingLines() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en">
            <body><div>
            <p begin="00:01.000" end="00:04.000">Hello world<span ttm:role="x-translation" xml:lang="fr">Bonjour le monde</span></p>
            </div></body></tt>
        """.trimIndent()
        val texts = listOf(
            1L to "[00:01.00]Golden lanterns drift\n[00:05.00]Home again",
            2L to "Nothing here",
            3L to ttml,
            4L to "[00:02.00]lantern glow",
        )
        val hits = searchLyricsTexts("LANTERN", texts)
        assertEquals(listOf(1L, 4L), hits.map { it.trackId })
        assertEquals(1, hits[0].lines.size)
        assertEquals("Golden lanterns drift", hits[0].lines[0].text)
        assertEquals(0, hits[0].lines[0].line)
        assertEquals(1000L, hits[0].lines[0].timeMs)
        assertEquals("lantern glow", hits[1].lines[0].text)
        // Words that only sit in a translation show the translation line.
        val translated = searchLyricsTexts("bonjour", texts)
        assertEquals(listOf(3L), translated.map { it.trackId })
        assertEquals("Bonjour le monde", translated[0].lines[0].text)
        assertEquals(1000L, translated[0].lines[0].timeMs)
        // A blank query and a word no line holds find nothing.
        assertTrue(searchLyricsTexts("   ", texts).isEmpty())
        assertTrue(searchLyricsTexts("zzzz", texts).isEmpty())
        assertTrue(searchLyricsTexts("lantern", emptyList()).isEmpty())
    }

    @Test
    fun searchShowsAtMostThreeLinesPerSong() {
        val raw = (1..6).joinToString("\n") { "[00:0${it}.00]echo $it" }
        val hits = searchLyricsTexts("echo", listOf(9L to raw))
        assertEquals(listOf(9L), hits.map { it.trackId })
        assertEquals(MAX_LYRICS_HITS_PER_SONG, hits[0].lines.size)
        assertEquals(3, MAX_LYRICS_HITS_PER_SONG)
        assertEquals(listOf(0, 1, 2), hits[0].lines.map { it.line })
        assertFalse(hits[0].lines.any { it.text.contains("echo 4") })
    }
}
