package app.phonokeep.player.info

import app.phonokeep.player.Brand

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
        version = "1.0",
        date = "2026-12-29",
        highlights = listOf(
            "First release: a calm, local music player for the songs on your phone.",
            "Offline playback, playlists, smart playlists, Daily Mix, lyrics, stats, equaliser and ReplayGain.",
            "Home screen widget in four sizes, launcher shortcuts and Quick Settings tiles.",
            "Backup and restore, crossfade rules, a sleep timer and playback tools.",
            "In-app updates: read what is new, download and install it without opening GitHub.",
            "Runs on Android 14 and newer, with a second APK for Android 13.",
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

/** The licence families used by Phonokeep, with the short name shown in the panel. */
enum class LicenceKind(val label: String) {
    Mit("MIT"),
    Apache("Apache 2.0"),
    Ofl("OFL 1.1"),
    Gpl("GPL-3.0"),
}

/** One open-source project listed in the licences panel. */
data class LicenceEntry(
    val name: String,
    val licence: LicenceKind,
    val copyright: String,
)

/**
 * The open-source projects bundled with or used to build Phonokeep. Only what the
 * app really ships: Phonokeep itself, AndroidX with Jetpack Compose, AndroidX
 * Media3, Kotlin, Kotlin Coroutines, Guava, the Allo typeface, the Phosphor
 * icons, the LiquidDroid glass (RuneBackdrop) and the Liquid Glass kit (tab bar
 * motion and glass tokens).
 */
val APP_LICENCES: List<LicenceEntry> = listOf(
    LicenceEntry(Brand.NAME, LicenceKind.Gpl, "Copyright (c) 2026 Rikin Marfatia and MOH23RD"),
    LicenceEntry("AndroidX and Jetpack Compose", LicenceKind.Apache, "Android Open Source Project"),
    LicenceEntry("AndroidX Media3", LicenceKind.Apache, "Android Open Source Project"),
    LicenceEntry("Kotlin", LicenceKind.Apache, "JetBrains"),
    LicenceEntry("Kotlin Coroutines", LicenceKind.Apache, "JetBrains s.r.o. and contributors"),
    LicenceEntry("Guava", LicenceKind.Apache, "The Guava Authors"),
    LicenceEntry("Allo", LicenceKind.Ofl, "Copyright 2026 Josh Puckett. Based on Inter, Copyright (c) 2016 The Inter Project Authors."),
    LicenceEntry("Phosphor Icons", LicenceKind.Mit, "Copyright (c) 2023 Phosphor Icons"),
    LicenceEntry("LiquidDroid glass (RuneBackdrop)", LicenceKind.Apache, "Copyright the LiquidDroid authors"),
    LicenceEntry("Liquid Glass kit (tab bar motion and glass tokens)", LicenceKind.Mit, "Copyright the Liquid Glass authors (unzoid, bilalgursen)"),
)
