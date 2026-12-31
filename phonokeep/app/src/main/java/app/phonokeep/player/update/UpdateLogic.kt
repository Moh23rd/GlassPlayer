package app.phonokeep.player.update

import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure logic of the in-app updater: reading the release feed, comparing
 * versions, checking the download, and the small decisions around the launch
 * check and the "What's new" sheet. No Android types, so all of it runs in
 * JVM unit tests.
 */

/** One file attached to a GitHub release. */
data class ReleaseAsset(val name: String, val url: String, val size: Long)

/** The parts of a GitHub release that the updater reads. */
data class ReleaseInfo(
    val tag: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val assets: List<ReleaseAsset>,
)

/** One APK file in update.json, built for one phone CPU type. */
data class UpdateApk(
    val abi: String,
    val apk: String,
    val size: Long,
    val sha256: String,
)

/** The update.json file attached to a release. */
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val date: String,
    val apks: List<UpdateApk>,
    val notes: List<String>,
    /** The same notes in other app languages, keyed by language tag ("de", "pt-BR"). Empty on older releases. */
    val localizedNotes: Map<String, List<String>> = emptyMap(),
)

/** The result of one update check. */
sealed interface UpdateCheck {
    /** The repository has no published release yet. */
    data object NoReleases : UpdateCheck

    /** The installed version is the newest one. */
    data object UpToDate : UpdateCheck

    /** A newer version is out, with its notes and the APK picked for this phone. */
    data class Available(
        val manifest: UpdateManifest,
        val apk: UpdateApk,
        val apkUrl: String,
        val notes: List<String>,
    ) : UpdateCheck

    /** The check did not finish; [reason] is a short text for the user. */
    data class Failed(val reason: String) : UpdateCheck
}

/** What the update sheet and the Settings row show. */
sealed interface UpdatePhase {
    /** No check has run in this session. */
    data object Idle : UpdatePhase

    /** A check is running. */
    data object Checking : UpdatePhase

    /** The installed version is the newest one. */
    data object UpToDate : UpdatePhase

    /** A newer version is offered with its notes. */
    data class Available(val versionName: String, val versionCode: Int, val date: String, val notes: List<String>) : UpdatePhase

    /** The APK is downloading; [fraction] runs from 0 to 1. */
    data class Downloading(val versionName: String, val fraction: Float) : UpdatePhase

    /** The APK is verified and handed to Android's installer. */
    data class Installing(val versionName: String) : UpdatePhase

    /** Android must allow this app to install updates before the install can run. */
    data class NeedsPermission(val versionName: String) : UpdatePhase

    /** The update stopped with [message] for version [versionName]. */
    data class Failed(val versionName: String, val message: String) : UpdatePhase

    /** Android installed the update; the app restarts into it. */
    data class Installed(val versionName: String) : UpdatePhase
}

/**
 * Smallest gap between two quiet launch checks. The check runs each time the
 * app opens, so a new release is offered at once; the gap only stops a quick
 * restart or a rotation from asking the server twice.
 */
const val CHECK_INTERVAL_MS: Long = 60L * 1000L

/** How old the last finished check must be before a return to the front checks again. */
const val FOREGROUND_CHECK_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

/** How long "Remind me in 24 hours" keeps the update prompt away. */
const val REMIND_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

// --- Reading JSON ------------------------------------------------------------------

/**
 * Small JSON reader for the updater: objects, arrays, strings, numbers, booleans
 * and null. Android's org.json is only a stub in JVM unit tests, so the feed
 * parser carries its own reader. Malformed text throws [IllegalArgumentException].
 */
internal class JsonReader(private val text: String) {
    private var at = 0

    fun parse(): Any? {
        val value = readValue(0)
        skipSpace()
        if (at != text.length) fail("text after the end of the value")
        return value
    }

    private fun readValue(depth: Int): Any? {
        if (depth > 32) fail("nesting is too deep")
        skipSpace()
        if (at >= text.length) fail("unexpected end")
        return when (val c = text[at]) {
            '{' -> readObject(depth)
            '[' -> readArray(depth)
            '"' -> readString()
            't' -> { expect("true"); true }
            'f' -> { expect("false"); false }
            'n' -> { expect("null"); null }
            else -> if (c == '-' || c.isDigit()) readNumber() else fail("unexpected character")
        }
    }

    private fun readObject(depth: Int): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        at++
        skipSpace()
        if (peek() == '}') { at++; return out }
        while (true) {
            skipSpace()
            if (peek() != '"') fail("expected a name")
            val key = readString()
            skipSpace()
            if (peek() != ':') fail("expected ':'")
            at++
            out[key] = readValue(depth + 1)
            skipSpace()
            when (peek()) {
                ',' -> at++
                '}' -> { at++; return out }
                else -> fail("expected ',' or '}'")
            }
        }
    }

    private fun readArray(depth: Int): List<Any?> {
        val out = ArrayList<Any?>()
        at++
        skipSpace()
        if (peek() == ']') { at++; return out }
        while (true) {
            out.add(readValue(depth + 1))
            skipSpace()
            when (peek()) {
                ',' -> at++
                ']' -> { at++; return out }
                else -> fail("expected ',' or ']'")
            }
        }
    }

    private fun readString(): String {
        at++
        val out = StringBuilder()
        while (true) {
            if (at >= text.length) fail("unclosed text")
            val c = text[at++]
            when {
                c == '"' -> return out.toString()
                c == '\\' -> {
                    if (at >= text.length) fail("unclosed escape")
                    when (val e = text[at++]) {
                        '"' -> out.append('"')
                        '\\' -> out.append('\\')
                        '/' -> out.append('/')
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            if (at + 4 > text.length) fail("short unicode escape")
                            val hex = text.substring(at, at + 4)
                            val code = hex.toIntOrNull(16) ?: fail("bad unicode escape")
                            out.append(code.toChar())
                            at += 4
                        }
                        else -> fail("unknown escape \\$e")
                    }
                }
                c < ' ' -> fail("control character in text")
                else -> out.append(c)
            }
        }
    }

    private fun readNumber(): Any {
        val start = at
        if (peek() == '-') at++
        while (at < text.length && text[at].isDigit()) at++
        var whole = true
        if (at < text.length && text[at] == '.') {
            whole = false
            at++
            while (at < text.length && text[at].isDigit()) at++
        }
        if (at < text.length && (text[at] == 'e' || text[at] == 'E')) {
            whole = false
            at++
            if (at < text.length && (text[at] == '+' || text[at] == '-')) at++
            while (at < text.length && text[at].isDigit()) at++
        }
        val raw = text.substring(start, at)
        if (raw.isEmpty() || raw == "-") fail("bad number")
        return if (whole) raw.toLongOrNull() ?: raw.toDouble() else raw.toDoubleOrNull() ?: fail("bad number")
    }

    private fun expect(word: String) {
        if (!text.startsWith(word, at)) fail("expected $word")
        at += word.length
    }

    private fun peek(): Char = if (at < text.length) text[at] else '\u0000'

    private fun skipSpace() {
        while (at < text.length && (text[at] == ' ' || text[at] == '\n' || text[at] == '\r' || text[at] == '\t')) at++
    }

    private fun fail(message: String): Nothing = throw IllegalArgumentException("Malformed JSON: $message at $at")
}

/** Reads the answer of the "latest release" call. Returns null when the text is not a release. */
fun parseRelease(json: String): ReleaseInfo? = runCatching {
    val root = JsonReader(json).parse() as? Map<*, *> ?: return@runCatching null
    val assets = (root["assets"] as? List<*>)?.mapNotNull { item ->
        val map = item as? Map<*, *> ?: return@mapNotNull null
        val name = map["name"] as? String ?: return@mapNotNull null
        val url = map["browser_download_url"] as? String ?: return@mapNotNull null
        ReleaseAsset(name, url, (map["size"] as? Number)?.toLong() ?: 0L)
    }.orEmpty()
    ReleaseInfo(
        tag = root["tag_name"] as? String ?: "",
        name = root["name"] as? String ?: "",
        body = root["body"] as? String ?: "",
        publishedAt = root["published_at"] as? String ?: "",
        assets = assets,
    )
}.getOrNull()

/** Reads the update.json asset. Returns null when a required field is missing or invalid. */
fun parseManifest(json: String): UpdateManifest? = runCatching {
    val root = JsonReader(json).parse() as? Map<*, *> ?: return@runCatching null
    val versionCode = (root["versionCode"] as? Number)?.toInt() ?: return@runCatching null
    val versionName = (root["versionName"] as? String)?.trim().orEmpty()
    if (versionCode <= 0 || versionName.isEmpty()) return@runCatching null
    val rawApks = root["apks"] as? List<*> ?: return@runCatching null
    val apks = rawApks.map { item ->
        val map = item as? Map<*, *> ?: return@runCatching null
        val abi = (map["abi"] as? String)?.trim().orEmpty()
        val apk = (map["apk"] as? String)?.trim().orEmpty()
        val size = (map["size"] as? Number)?.toLong() ?: 0L
        val sha256 = normalizeDigest(map["sha256"] as? String ?: "")
        if (abi.isEmpty() || size < 0L || !isSafeApkName(apk) || !isSha256(sha256)) return@runCatching null
        UpdateApk(abi, apk, size, sha256)
    }
    if (apks.isEmpty()) return@runCatching null
    val date = (root["date"] as? String)?.trim().orEmpty()
    val notes = cleanNotes((root["notes"] as? List<*>)?.mapNotNull { it as? String }.orEmpty())
    // Optional translated notes written by the release workflow. Unknown shapes are ignored.
    val localizedNotes = (root["localizedNotes"] as? Map<*, *>)?.entries?.mapNotNull { (key, value) ->
        val tag = (key as? String)?.trim().orEmpty()
        if (tag.isEmpty()) return@mapNotNull null
        val lines = cleanNotes((value as? List<*>)?.mapNotNull { it as? String }.orEmpty())
        if (lines.isEmpty()) return@mapNotNull null
        tag to lines
    }?.toMap().orEmpty()
    UpdateManifest(versionCode, versionName, date, apks, notes, localizedNotes)
}.getOrNull()

/** Lower-case language tag with legacy and Android-only codes mapped to the app's tags. */
private fun normalizeLanguageTag(tag: String?): String? {
    val clean = tag?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT).orEmpty()
    val parts = clean.split('-').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val base = when (parts[0]) {
        "id" -> "in"
        "no", "nn" -> "nb"
        else -> parts[0]
    }
    return (listOf(base) + parts.drop(1)).joinToString("-")
}

/**
 * The release notes in the app's language: a matching entry of
 * [UpdateManifest.localizedNotes] (the same tag first, then the same language with
 * another region, so "pt-PT" gets "pt-BR"), else the English [UpdateManifest.notes].
 * An older update.json without translations keeps showing the English notes.
 */
fun notesForLanguage(manifest: UpdateManifest, languageTag: String?): List<String> {
    if (manifest.localizedNotes.isEmpty()) return manifest.notes
    val wanted = normalizeLanguageTag(languageTag) ?: return manifest.notes
    val base = wanted.substringBefore('-')
    val entries = manifest.localizedNotes.entries.mapNotNull { (tag, lines) ->
        normalizeLanguageTag(tag)?.let { it to lines }
    }
    entries.firstOrNull { (tag, _) -> tag == wanted }?.let { return it.second }
    entries.firstOrNull { (tag, _) -> tag.substringBefore('-') == base }?.let { return it.second }
    return manifest.notes
}

/** True when [name] is a plain file name that cannot leave the cache folder. */
private fun isSafeApkName(name: String): Boolean =
    name.isNotEmpty() && !name.contains('/') && !name.contains('\\') && !name.contains("..")

// --- Notes and versions -------------------------------------------------------------

private val NOTE_BULLET = Regex("^[-–—*•]+\\s*")
private val NOTE_SPACES = Regex("\\s+")

/** Tidies the release notes: trims each line, drops bullet marks and empty lines, and caps the count. */
fun cleanNotes(raw: List<String>, max: Int = 12): List<String> {
    val out = ArrayList<String>()
    for (line in raw) {
        // Drop any leading bullet mark (one or more, with or without a space), then squeeze spaces.
        val clean = line.trim().replace(NOTE_BULLET, "").replace(NOTE_SPACES, " ").trim()
        if (clean.isEmpty()) continue
        if (out.any { it.equals(clean, ignoreCase = true) }) continue
        out.add(clean)
        if (out.size >= max) break
    }
    return out
}

/**
 * Decides what a release means for the installed app: only a strictly higher
 * version code is an update, the release must have an APK for one of the
 * phone's CPU types ([deviceAbis], most preferred first), and that APK asset
 * must be attached to the release.
 */
fun decideUpdate(
    installedVersionCode: Int,
    manifest: UpdateManifest,
    assets: List<ReleaseAsset>,
    deviceAbis: List<String>,
    languageTag: String = "",
): UpdateCheck {
    if (manifest.versionCode <= installedVersionCode) return UpdateCheck.UpToDate
    val apk = pickApk(manifest, deviceAbis)
        ?: return UpdateCheck.Failed("This release has no update file for this phone.")
    val apkUrl = assets.firstOrNull { it.name == apk.apk }?.url
    if (apkUrl.isNullOrBlank()) return UpdateCheck.Failed("The release has no update file.")
    return UpdateCheck.Available(manifest, apk, apkUrl, notesForLanguage(manifest, languageTag))
}

/** Picks the APK built for the first of [deviceAbis] that the release has. */
fun pickApk(manifest: UpdateManifest, deviceAbis: List<String>): UpdateApk? {
    for (abi in deviceAbis) {
        manifest.apks.firstOrNull { it.abi.equals(abi, ignoreCase = true) }?.let { return it }
    }
    return null
}

/**
 * Download URLs must stay on the update feed: the feed itself (a local test server over http,
 * or the GitHub API repository), or the GitHub repository's own release files, where the
 * feed's assets link to. Any other address is refused before the download starts.
 */
fun isAllowedDownloadUrl(url: String, feedBaseUrl: String): Boolean {
    val base = feedBaseUrl.trimEnd('/')
    if (url.startsWith("$base/")) return base.startsWith("http://") || url.startsWith("https://")
    // GitHub release assets link to the repository's web address, not to the API host.
    val api = "https://api.github.com/repos/"
    if (base.startsWith(api)) {
        val repo = base.removePrefix(api)
        if (repo.length > 2 && repo.count { it == '/' } == 1) return url.startsWith("https://github.com/$repo/releases/")
    }
    return false
}

// --- Download checks ----------------------------------------------------------------

private fun isSha256(value: String): Boolean = value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' }

private fun normalizeDigest(value: String): String = value.trim().lowercase().removePrefix("sha256:").trim()

/** SHA-256 of [bytes] as 64 lower-case hex digits. */
fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/** SHA-256 of a file as 64 lower-case hex digits. */
fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** True when both digests name the same SHA-256, ignoring case and an optional "sha256:" prefix. */
fun sameSha256(a: String, b: String): Boolean {
    val left = normalizeDigest(a)
    return left.isNotEmpty() && left == normalizeDigest(b)
}

/** Download progress from 0 to 1; 0 when the server does not say how big the file is. */
fun downloadFraction(downloaded: Long, total: Long): Float =
    if (total <= 0L) 0f else (downloaded.toDouble() / total.toDouble()).coerceIn(0.0, 1.0).toFloat()

/** A whole percentage for a progress fraction in 0..1. */
fun percentLabel(fraction: Float): String = "${(fraction.coerceIn(0f, 1f) * 100f).roundToInt()}%"

// --- Launch decisions ---------------------------------------------------------------

/** True when the quiet launch check may run: the first time, or after [intervalMs] since the last check. */
fun shouldCheckOnLaunch(nowMs: Long, lastCheckMs: Long, intervalMs: Long = CHECK_INTERVAL_MS): Boolean =
    lastCheckMs <= 0L || nowMs < lastCheckMs || nowMs - lastCheckMs >= intervalMs

/**
 * True when coming back to the front may run the quiet check again: automatic
 * checks are on, a check has been tried before, and the last attempt is a day
 * old (or the clock moved back). A failed attempt counts too, so an offline
 * phone does not call the server on every return; a cold open still retries.
 */
fun shouldCheckOnForeground(
    nowMs: Long,
    lastAttemptMs: Long,
    autoCheck: Boolean,
    intervalMs: Long = FOREGROUND_CHECK_INTERVAL_MS,
): Boolean {
    if (!autoCheck || lastAttemptMs <= 0L) return false
    return nowMs < lastAttemptMs || nowMs - lastAttemptMs >= intervalMs
}

/**
 * True when a new version should be offered: it is newer, the user has not set
 * this same version aside ("Not now"), and its 24-hour reminder is not still
 * waiting ("Remind me in 24 hours"). A release newer than the snoozed one is
 * offered at once.
 */
fun shouldPromptUpdate(
    installedVersionCode: Int,
    availableVersionCode: Int,
    dismissedVersionCode: Int,
    snoozedVersionCode: Int = 0,
    snoozeUntilMs: Long = 0L,
    nowMs: Long = 0L,
): Boolean {
    if (availableVersionCode <= installedVersionCode || availableVersionCode == dismissedVersionCode) return false
    if (snoozedVersionCode == availableVersionCode && nowMs < snoozeUntilMs) return false
    return true
}

/** The time the 24-hour reminder is due, [intervalMs] after [nowMs]. */
fun remindAt(nowMs: Long, intervalMs: Long = REMIND_INTERVAL_MS): Long = nowMs + intervalMs

/**
 * True when the app should show "What's new": the stored version is known
 * (not the first run) and the installed version is newer than it.
 */
fun whatsNewAfterUpdate(lastSeenVersionCode: Int, installedVersionCode: Int): Boolean =
    lastSeenVersionCode > 0 && installedVersionCode > lastSeenVersionCode

// --- Texts for the Settings row -----------------------------------------------------

/** One short line for the "Software update" row in Settings. */
fun updateRowDetail(installedVersionName: String, phase: UpdatePhase): String = when (phase) {
    UpdatePhase.Idle -> "Version $installedVersionName"
    UpdatePhase.Checking -> "Checking…"
    UpdatePhase.UpToDate -> "Up to date"
    is UpdatePhase.Available -> "${phase.versionName} available"
    is UpdatePhase.Downloading -> "Downloading… ${percentLabel(phase.fraction)}"
    is UpdatePhase.Installing -> "Installing…"
    is UpdatePhase.NeedsPermission -> "${phase.versionName} available"
    is UpdatePhase.Failed -> if (phase.versionName.isBlank()) "Version $installedVersionName" else "${phase.versionName} available"
    is UpdatePhase.Installed -> "Update finished"
}
