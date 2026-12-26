package app.nacre.player.info

import java.util.Locale

/**
 * Pure Segment 17 info logic: the in-app changelog, What's New version
 * matching, the open-source licence list, the device capability facts and
 * formatters, and the bug report text builder. No Android types, so all of it
 * runs in JVM unit tests.
 */

/** One release in the in-app changelog. Newest first. */
data class ChangelogVersion(
    val version: String,
    val date: String,
    val highlights: List<String>,
)

/** The changelog shown in the app. The UI uses translated resources for the bullets. */
val APP_CHANGELOG: List<ChangelogVersion> = listOf(
    ChangelogVersion(
        version = "1.1",
        date = "2026-12-24",
        highlights = listOf(
            "New setup wizard, splash screen and What's New panel.",
            "About, open-source licences, device capabilities and changelog panels.",
            "Experimental settings and a local performance recorder.",
            "15 languages with an in-app picker and correct plural forms.",
            "Still fully offline: no network code and no internet permission.",
        ),
    ),
    ChangelogVersion(
        version = "1.0",
        date = "2026-12-23",
        highlights = listOf(
            "First release with offline music playback, playlists, lyrics, themes, stats, mixes and home-screen widgets.",
            "Glass controls only on fixed floating controls.",
            "Local library, local cover art and local lyrics.",
            "No accounts, no ads and no analytics.",
        ),
    ),
)

/**
 * The release notes for [versionName]. An exact match wins; else the base
 * version before "-" or "+" is tried so test builds get their release notes.
 * A version with no entry falls back to the newest entry.
 */
fun releaseFor(versionName: String, entries: List<ChangelogVersion> = APP_CHANGELOG): ChangelogVersion {
    val clean = versionName.trim().removePrefix("v").trim()
    if (clean.isEmpty()) return entries.first()
    entries.firstOrNull { it.version.equals(clean, ignoreCase = true) }?.let { return it }
    val base = clean.substringBefore('-').substringBefore('+')
    entries.firstOrNull { it.version.equals(base, ignoreCase = true) }?.let { return it }
    return entries.first()
}

/** The licence families used by Nacre. */
enum class LicenceKind { Mit, Apache, Isc, Ofl }

/** One open-source project listed in the licences panel. */
data class LicenceEntry(
    val name: String,
    val licence: LicenceKind,
    val copyright: String,
)

/** The open-source projects bundled with or used to build Nacre. */
val APP_LICENCES: List<LicenceEntry> = listOf(
    LicenceEntry("Nacre", LicenceKind.Mit, "Copyright (c) 2026 MOH23RD"),
    LicenceEntry("Material Glass", LicenceKind.Mit, "Copyright (c) 2026 Rikin Marfatia"),
    LicenceEntry("Material Kolor", LicenceKind.Apache, "Jordond"),
    LicenceEntry("Jetpack Compose", LicenceKind.Apache, "Android Open Source Project"),
    LicenceEntry("AndroidX Media3 and Glance", LicenceKind.Apache, "Android Open Source Project"),
    LicenceEntry("Lucide Icons", LicenceKind.Isc, "Copyright (c) for portions of Lucide are held by Cole Bemis 2013-2022 as part of Feather (MIT). All other copyright (c) for Lucide are held by Lucide Contributors 2022."),
    LicenceEntry("Generative Icons", LicenceKind.Mit, "Copyright (c) LottieFiles. Icons from generativeicons.com, MIT licence."),
    LicenceEntry("Allo", LicenceKind.Ofl, "Copyright 2026 Josh Puckett. Based on Inter, Copyright (c) 2016 The Inter Project Authors. SIL Open Font License 1.1."),
    LicenceEntry("Kotlin", LicenceKind.Apache, "JetBrains"),
)

/**
 * The local device facts shown on the Device capabilities panel. Every value
 * is read from the phone; no network is used.
 */
data class DeviceCapabilities(
    val device: String = "",
    val android: String = "",
    val audioOutputs: List<String> = emptyList(),
    val outputSampleRateHz: Int = 0,
    val framesPerBuffer: Int = 0,
    val lowLatencySupported: Boolean = false,
    val proAudioSupported: Boolean = false,
    val rhythmHapticsAvailable: Boolean = false,
    val equalizerAvailable: Boolean = false,
    val audioFormats: List<String> = emptyList(),
    val audioDecoderCount: Int = 0,
    val batteryUnrestricted: Boolean = false,
    val totalMemoryBytes: Long = 0L,
    val availableStorageBytes: Long = 0L,
    val totalStorageBytes: Long = 0L,
)

/**
 * Builds the plain-text bug report from the user's text and the local device
 * details. The app never sends it: the user copies the report or shares it
 * with another app.
 */
fun formatBugReport(description: String, steps: String, details: List<Pair<String, String>>): String {
    val body = description.trim().ifEmpty { "(not filled in)" }
    val repro = steps.trim().ifEmpty { "(not filled in)" }
    return buildString {
        appendLine("Nacre bug report")
        appendLine("================")
        appendLine()
        appendLine("What happened:")
        appendLine(body)
        appendLine()
        appendLine("Steps to reproduce:")
        appendLine(repro)
        if (details.isNotEmpty()) {
            appendLine()
            appendLine("Device details:")
            details.forEach { (name, value) -> appendLine("- $name: $value") }
        }
    }.trimEnd()
}

/** Formats a byte count with binary units: "1.5 GB", "12.0 MB", "512 KB", "0 B". */
fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "—"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

/** Formats the audio output sample rate: "48 kHz", "44.1 kHz", or "—". */
fun formatSampleRate(hz: Int): String = when {
    hz <= 0 -> "—"
    hz % 1000 == 0 -> "${hz / 1000} kHz"
    else -> String.format(Locale.US, "%.1f kHz", hz / 1000.0)
}

/**
 * The common audio formats the phone has a decoder for, in a stable order:
 * MP3, AAC, FLAC, Opus, Vorbis, WAV and ALAC.
 */
fun commonAudioFormats(decoderMimes: Set<String>): List<String> {
    val known = listOf(
        "MP3" to listOf("audio/mpeg"),
        "AAC" to listOf("audio/mp4a-latm", "audio/aac"),
        "FLAC" to listOf("audio/flac", "audio/x-flac"),
        "Opus" to listOf("audio/opus"),
        "Vorbis" to listOf("audio/vorbis", "audio/x-vorbis"),
        "WAV" to listOf("audio/raw", "audio/pcm"),
        "ALAC" to listOf("audio/alac"),
    )
    return known.filter { (_, mimes) -> mimes.any { it in decoderMimes } }.map { it.first }
}
