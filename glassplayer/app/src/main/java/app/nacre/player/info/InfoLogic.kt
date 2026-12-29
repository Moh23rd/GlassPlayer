package app.nacre.player.info

import app.nacre.player.Brand

/**
 * Pure Segment 17 info logic: the in-app changelog, What's New version
 * matching and the open-source licence list. No Android types, so all of it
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
        version = "1.3",
        date = "2026-12-28",
        highlights = listOf(
            "A new Now Playing widget in four sizes, filled with the song's cover and controls that change as you resize it.",
            "In-app updates: read what a new version brings, then download and install it without opening GitHub.",
            "A What's new sheet after each update shows what changed.",
            "Smoother motion across the app, with fewer jumps and a calmer welcome tour.",
            "Queue and lyrics now slide down to the Now Playing screen when you swipe down.",
        ),
    ),
    ChangelogVersion(
        version = "1.2",
        date = "2026-12-28",
        highlights = listOf(
            "A new welcome tour with theme and accent picks on the first launch.",
            "A home screen widget with live covers, controls and progress.",
            "A new frosted tab bar with fine grain and simple taps.",
            "Song titles and artists that glide smoothly when they are too long.",
            "Launcher shortcuts for Search, Shuffle all and the player.",
        ),
    ),
    ChangelogVersion(
        version = "1.1",
        date = "2026-12-24",
        highlights = listOf(
            "Backup and restore of settings, playlists, likes, lyrics and stats.",
            "Per-pair crossfade rules and bar-aligned smart crossfade.",
            "15 languages with an in-app picker and correct plural forms.",
            "Still fully offline: no network code and no internet permission.",
        ),
    ),
    ChangelogVersion(
        version = "1.0",
        date = "2026-12-23",
        highlights = listOf(
            "First release with offline music playback, playlists, lyrics, stats and mixes.",
            "Equaliser, ReplayGain loudness, sleep timer and playback tools.",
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

/** The licence families used by Nacre, with the short name shown in the panel. */
enum class LicenceKind(val label: String) {
    Mit("MIT"),
    Apache("Apache 2.0"),
    Ofl("OFL 1.1"),
}

/** One open-source project listed in the licences panel. */
data class LicenceEntry(
    val name: String,
    val licence: LicenceKind,
    val copyright: String,
)

/**
 * The open-source projects bundled with or used to build Nacre. Only what the
 * app really ships: Nacre itself, AndroidX with Jetpack Compose, AndroidX
 * Media3, Kotlin, the Allo typeface, the Phosphor icons and the LiquidDroid
 * glass (RuneBackdrop).
 */
val APP_LICENCES: List<LicenceEntry> = listOf(
    LicenceEntry(Brand.NAME, LicenceKind.Mit, "Copyright (c) 2026 MOH23RD"),
    LicenceEntry("AndroidX and Jetpack Compose", LicenceKind.Apache, "Android Open Source Project"),
    LicenceEntry("AndroidX Media3", LicenceKind.Apache, "Android Open Source Project"),
    LicenceEntry("Kotlin", LicenceKind.Apache, "JetBrains"),
    LicenceEntry("Allo", LicenceKind.Ofl, "Copyright 2026 Josh Puckett. Based on Inter, Copyright (c) 2016 The Inter Project Authors."),
    LicenceEntry("Phosphor Icons", LicenceKind.Mit, "Copyright (c) 2023 Phosphor Icons"),
    LicenceEntry("LiquidDroid glass (RuneBackdrop)", LicenceKind.Apache, "Copyright the LiquidDroid authors"),
)
