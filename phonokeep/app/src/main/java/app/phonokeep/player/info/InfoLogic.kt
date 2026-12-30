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
        version = "1.3",
        date = "2026-12-30",
        highlights = listOf(
            "Update prompts now show the release notes in the app language.",
            "Updates now install without a confirmation screen once you allow the app to install updates.",
        ),
    ),
    ChangelogVersion(
        version = "1.2",
        date = "2026-12-30",
        highlights = listOf(
            "Setting an update aside now cancels its reminder and clears any reminder notification.",
            "The update reminder notification title, text and channel name now follow the app language.",
            "The changelog no longer lists which APK to pick; the updater chooses the right one for your phone.",
        ),
    ),
    ChangelogVersion(
        version = "1.1",
        date = "2026-12-30",
        highlights = listOf(
            "The app icon is now optically centered in every launcher shape.",
            "The default profile avatar now has a neutral gray background instead of red.",
        ),
    ),
    ChangelogVersion(
        version = "1.0",
        date = "2026-12-30",
        highlights = listOf(
            "${Brand.NAME} is a calm, local music player for Android. It plays the audio files on your phone and keeps playlists, likes, lyrics, stats and settings on the device. No accounts, no ads, no tracking.",
            "The only network use is the in-app updater: it reads the release notes, then downloads and installs an update only when you ask.",
            "Local library: songs, albums, artists, genres, playlists and smart playlists, with cover art and lyrics (plain and synced). Playlist import and export as M3U files.",
            "Home, Explore and Library tabs with Daily Mix, Your Mix, Top Songs and Recently Played, built on the device from your listening habits, plus likes, search and listening stats.",
            "Now Playing with cover art, lyrics, the queue, a Close button and swipe down to close. Long song titles glide smoothly instead of getting cut off.",
            "Equaliser (including the system equaliser), ReplayGain loudness, crossfade with per-pair rules and bar-aligned smart crossfade, sleep timer, playback speed, skip silence, play/pause fade and a sound output picker.",
            "Rhythm haptics, headset resume and Bluetooth auto-play where the phone supports them, and screen reader labels on icon-only controls.",
            "A Now Playing home screen widget in four sizes, launcher shortcuts (Search, Shuffle all, Now Playing) and Quick Settings tiles for play/pause, shuffle all, last queue and sleep timer.",
            "Backup and restore of settings, playlists, likes, lyrics and stats to a plain or passphrase-protected JSON file, with a preview, warnings and restore history.",
            "15 languages with an in-app picker: Arabic, Chinese (Simplified), Czech, French, German, Indonesian, Italian, Korean, Norwegian Bokmål, Portuguese (Brazil), Russian, Slovak, Spanish, Turkish and Vietnamese.",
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
