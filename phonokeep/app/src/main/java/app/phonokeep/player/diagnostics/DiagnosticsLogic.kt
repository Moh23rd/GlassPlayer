package app.phonokeep.player.diagnostics

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Rules for the local diagnostics log: a small buffer of the last warnings
 * and errors from the library load, tag saves and update installs.
 *
 * Plain Kotlin, so the rules are unit tested on the JVM. DiagnosticsLog keeps
 * the buffer in memory and in the app settings; the rest of the app records
 * entries through it. Nothing here or in the log touches the network, and the
 * log is left out of backups.
 */

/** The parts of the app that write to the log. The names stay in English in every language: they are for bug reports. */
object DiagnosticSource {
    /** Loading the song library (the library screen, and the car and voice browse tree). */
    const val LIBRARY = "library"

    /** Saving edited tags back to a music file. */
    const val TAGS = "tags"

    /** Downloading, checking and installing an app update. */
    const val UPDATE = "update"
}

/** How many entries the buffer keeps; older ones fall out by themselves. */
const val DIAGNOSTIC_MAX_ENTRIES = 40

/** Longest message kept; longer text is cut short. */
const val DIAGNOSTIC_MAX_MESSAGE_CHARS = 300

/**
 * The same warning from the same source within this time counts once, so a
 * retry loop (the car browse tree loads the library again every few seconds)
 * cannot fill the buffer with copies.
 */
const val DIAGNOSTIC_REPEAT_WINDOW_MS = 60_000L

/** One warning or error: when it happened, which part of the app wrote it, and what it says. */
data class DiagnosticEntry(val atMs: Long, val source: String, val message: String)

/** [raw] on one line: line breaks and runs of spaces become a single space, and very long text is cut short. */
fun cleanDiagnosticMessage(raw: String): String {
    val oneLine = raw.replace(Regex("\\s+"), " ").trim()
    if (oneLine.length <= DIAGNOSTIC_MAX_MESSAGE_CHARS) return oneLine
    return oneLine.take(DIAGNOSTIC_MAX_MESSAGE_CHARS - 1).trimEnd() + "…"
}

/**
 * The text for a warning or error that says [detail], with the type and text
 * of [error] when there is one, for example "Library load failed
 * (IllegalStateException: disk full)".
 */
fun diagnosticMessage(detail: String, error: Throwable? = null): String {
    val base = detail.trim()
    if (error == null) return cleanDiagnosticMessage(base)
    val kind = error.javaClass.simpleName.ifEmpty { "Error" }
    val text = errorText(kind, error.message?.trim().orEmpty())
    val cause = if (text.isEmpty()) kind else "$kind: $text"
    return cleanDiagnosticMessage(if (base.isEmpty()) cause else "$base ($cause)")
}

/**
 * [message] without the error type in front when the message already starts
 * with it. Android's FileNotFoundException reads "java.io.FileNotFoundException:
 * No item at …", which would otherwise give "FileNotFoundException:
 * java.io.FileNotFoundException: …".
 */
private fun errorText(kind: String, message: String): String {
    val cut = message.indexOf(": ")
    if (cut > 0) {
        val head = message.substring(0, cut)
        if (head == kind || head.endsWith(".$kind")) return message.substring(cut + 2).trim()
    }
    return message
}

/**
 * Adds [entry] to [entries] and keeps only the newest [max] entries. An entry
 * with an empty message is not added. An entry that repeats the newest one
 * from the same source within [repeatWindowMs] is left out too.
 */
fun addDiagnostic(
    entries: List<DiagnosticEntry>,
    entry: DiagnosticEntry,
    max: Int = DIAGNOSTIC_MAX_ENTRIES,
    repeatWindowMs: Long = DIAGNOSTIC_REPEAT_WINDOW_MS,
): List<DiagnosticEntry> {
    if (max <= 0) return emptyList()
    val clean = entry.copy(message = cleanDiagnosticMessage(entry.message))
    if (clean.message.isEmpty()) return entries
    val last = entries.lastOrNull()
    if (last != null && last.source == clean.source && last.message == clean.message &&
        clean.atMs >= last.atMs && clean.atMs - last.atMs < repeatWindowMs
    ) {
        return entries
    }
    val next = entries + clean
    return if (next.size > max) next.subList(next.size - max, next.size) else next
}

/** One log line for [entry], for example "2026-12-31 14:05:22  library  Library load failed", in [zone]. */
fun diagnosticLine(entry: DiagnosticEntry, zone: TimeZone = TimeZone.getDefault()): String =
    diagnosticLine(entry, lineFormat(zone))

private fun diagnosticLine(entry: DiagnosticEntry, format: SimpleDateFormat): String =
    format.format(Date(entry.atMs)) + "  " + entry.source + "  " + entry.message

/**
 * The text the Copy button puts on the clipboard: one line per entry, newest
 * first. An empty log gives an empty string.
 */
fun formatDiagnostics(entries: List<DiagnosticEntry>, zone: TimeZone = TimeZone.getDefault()): String {
    val format = lineFormat(zone)
    return entries.asReversed().joinToString("\n") { entry -> diagnosticLine(entry, format) }
}

/**
 * Writes [entries] as text for the app settings: one "atMs|source|message"
 * line per entry, oldest first. A message holds no line break (see
 * [cleanDiagnosticMessage]), so each entry stays on one line.
 */
fun encodeDiagnostics(entries: List<DiagnosticEntry>): String =
    entries.joinToString("\n") { entry ->
        "${entry.atMs}|${entry.source}|${cleanDiagnosticMessage(entry.message)}"
    }

/** Reads the text written by [encodeDiagnostics]. Bad lines are skipped and at most the newest entries are kept. */
fun decodeDiagnostics(text: String?): List<DiagnosticEntry> {
    if (text.isNullOrBlank()) return emptyList()
    val entries = mutableListOf<DiagnosticEntry>()
    text.lineSequence().forEach { line ->
        // A message may hold "|", so only the first two bars split the line.
        val parts = line.split('|', limit = 3)
        if (parts.size != 3) return@forEach
        val atMs = parts[0].trim().toLongOrNull() ?: return@forEach
        val source = parts[1].trim()
        val message = cleanDiagnosticMessage(parts[2])
        if (source.isEmpty() || message.isEmpty()) return@forEach
        entries += DiagnosticEntry(atMs, source, message)
    }
    return entries.takeLast(DIAGNOSTIC_MAX_ENTRIES)
}

private fun lineFormat(zone: TimeZone): SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = zone }
