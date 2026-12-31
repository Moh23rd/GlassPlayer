package app.phonokeep.player.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.TimeZone

/** Unit tests for the local diagnostics log rules (DiagnosticsLogic.kt). */
class DiagnosticsLogicTest {

    @Test
    fun messageStaysOnOneLineAndLongTextIsCut() {
        assertEquals("Line one Line two done", cleanDiagnosticMessage("  Line one\n\tLine two   done \n"))
        val long = cleanDiagnosticMessage("a".repeat(400))
        assertEquals(DIAGNOSTIC_MAX_MESSAGE_CHARS, long.length)
        assertTrue(long.endsWith("…"))
        assertEquals("short", cleanDiagnosticMessage("short"))
    }

    @Test
    fun messageAddsTheErrorTypeAndText() {
        assertEquals(
            "Library load failed (IllegalStateException: disk full)",
            diagnosticMessage("Library load failed", IllegalStateException("disk full")),
        )
        assertEquals("Tag save failed (IOException)", diagnosticMessage("Tag save failed", IOException()))
        assertEquals("plain detail", diagnosticMessage(" plain detail "))
        assertEquals("IOException: no space", diagnosticMessage("", IOException("no space")))
        assertEquals("", diagnosticMessage("   "))
    }

    @Test
    fun anErrorTypeAlreadyInTheMessageIsNotRepeated() {
        // Android's FileNotFoundException carries its own class name in the message.
        assertEquals(
            "Tag save failed (FileNotFoundException: No item at content://media/external/audio/media/1000001445)",
            diagnosticMessage(
                "Tag save failed",
                java.io.FileNotFoundException("java.io.FileNotFoundException: No item at content://media/external/audio/media/1000001445"),
            ),
        )
        // A message that only mentions a type keeps it.
        assertEquals(
            "Update failed (IOException: wrapped java.io.IOException)",
            diagnosticMessage("Update failed", IOException("wrapped java.io.IOException")),
        )
        assertEquals("Tag save failed (FileNotFoundException)", diagnosticMessage("Tag save failed", java.io.FileNotFoundException()))
    }

    @Test
    fun anEmptyMessageIsNotAdded() {
        val entries = listOf(DiagnosticEntry(1_000L, DiagnosticSource.LIBRARY, "first"))
        assertSame(entries, addDiagnostic(entries, DiagnosticEntry(2_000L, DiagnosticSource.LIBRARY, " \n ")))
    }

    @Test
    fun bufferKeepsOnlyTheNewestEntries() {
        var entries = emptyList<DiagnosticEntry>()
        for (i in 1..45) {
            entries = addDiagnostic(entries, DiagnosticEntry(i * 1_000L, DiagnosticSource.TAGS, "failure $i"))
        }
        assertEquals(DIAGNOSTIC_MAX_ENTRIES, entries.size)
        assertEquals("failure 6", entries.first().message)
        assertEquals("failure 45", entries.last().message)

        val small = addDiagnostic(
            addDiagnostic(
                addDiagnostic(emptyList(), DiagnosticEntry(1L, DiagnosticSource.UPDATE, "one"), max = 2),
                DiagnosticEntry(2L, DiagnosticSource.UPDATE, "two"),
                max = 2,
            ),
            DiagnosticEntry(3L, DiagnosticSource.UPDATE, "three"),
            max = 2,
        )
        assertEquals(listOf("two", "three"), small.map { it.message })
        assertEquals(emptyList<DiagnosticEntry>(), addDiagnostic(emptyList(), DiagnosticEntry(1L, DiagnosticSource.UPDATE, "x"), max = 0))
    }

    @Test
    fun aRepeatedWarningWithinAMinuteCountsOnce() {
        val first = listOf(DiagnosticEntry(1_000_000L, DiagnosticSource.LIBRARY, "Library load failed (IOException)"))
        // The same text from the same source 30 seconds later is left out.
        assertSame(first, addDiagnostic(first, DiagnosticEntry(1_030_000L, DiagnosticSource.LIBRARY, "Library load failed (IOException)")))
        // A minute later it is a new warning again.
        assertEquals(2, addDiagnostic(first, DiagnosticEntry(1_060_000L, DiagnosticSource.LIBRARY, "Library load failed (IOException)")).size)
        // Another source or another text is always added.
        assertEquals(2, addDiagnostic(first, DiagnosticEntry(1_001_000L, DiagnosticSource.TAGS, "Library load failed (IOException)")).size)
        assertEquals(2, addDiagnostic(first, DiagnosticEntry(1_001_000L, DiagnosticSource.LIBRARY, "Library load failed (SecurityException)")).size)
    }

    @Test
    fun encodeAndDecodeKeepEveryEntry() {
        val entries = listOf(
            DiagnosticEntry(1_767_000_000_000L, DiagnosticSource.LIBRARY, "Library load failed (IOException: path a|b)"),
            DiagnosticEntry(1_767_000_100_000L, DiagnosticSource.TAGS, "Tag save failed: Помилка «тег»"),
            DiagnosticEntry(1_767_000_200_000L, DiagnosticSource.UPDATE, "Update 1.4 failed (IOException)"),
        )
        val text = encodeDiagnostics(entries)
        assertEquals(3, text.lines().size)
        assertEquals(entries, decodeDiagnostics(text))
        assertEquals("", encodeDiagnostics(emptyList()))
        assertEquals(emptyList<DiagnosticEntry>(), decodeDiagnostics(null))
        assertEquals(emptyList<DiagnosticEntry>(), decodeDiagnostics("  "))
    }

    @Test
    fun decodeSkipsBadLinesAndKeepsTheNewestEntries() {
        val text = listOf(
            "not a log line",
            "123|library",
            "abc|library|bad time",
            "|library|no time",
            "10|library|   ",
            "11||no source",
            "20|library|good one",
            "30|tags|good two",
        ).joinToString("\n")
        assertEquals(
            listOf(
                DiagnosticEntry(20L, DiagnosticSource.LIBRARY, "good one"),
                DiagnosticEntry(30L, DiagnosticSource.TAGS, "good two"),
            ),
            decodeDiagnostics(text),
        )

        val many = (1..50).joinToString("\n") { "$it|update|failure $it" }
        val decoded = decodeDiagnostics(many)
        assertEquals(DIAGNOSTIC_MAX_ENTRIES, decoded.size)
        assertEquals("failure 11", decoded.first().message)
        assertEquals("failure 50", decoded.last().message)
    }

    @Test
    fun copiedTextIsNewestFirstWithTimeSourceAndMessage() {
        val utc = TimeZone.getTimeZone("GMT")
        val entries = listOf(
            DiagnosticEntry(0L, DiagnosticSource.LIBRARY, "Library load failed (IOException)"),
            DiagnosticEntry(1_000_000_000_000L, DiagnosticSource.UPDATE, "Update 1.4 failed (IOException)"),
        )
        assertEquals(
            "2001-09-09 01:46:40  update  Update 1.4 failed (IOException)\n" +
                "1970-01-01 00:00:00  library  Library load failed (IOException)",
            formatDiagnostics(entries, utc),
        )
        assertEquals(
            "1970-01-01 00:00:00  library  Library load failed (IOException)",
            diagnosticLine(entries.first(), utc),
        )
        assertEquals("", formatDiagnostics(emptyList(), utc))
    }
}
