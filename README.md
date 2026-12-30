<div align="center">

# Phonokeep

**A calm, local music player for Android.**

Your music stays on your phone. No accounts. No ads. No tracking.

[![Build](https://github.com/Moh23rd/Phonokeep/actions/workflows/build.yml/badge.svg)](https://github.com/Moh23rd/Phonokeep/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/Moh23rd/Phonokeep?sort=semver)](https://github.com/Moh23rd/Phonokeep/releases/latest)
[![Licence: MIT](https://img.shields.io/badge/licence-MIT-blue.svg)](phonokeep/LICENSE)
[![Android 13+](https://img.shields.io/badge/Android-13%20and%20newer-3DDC84.svg?logo=android&logoColor=white)](#download)

[Download](#download) · [Features](#features) · [Build](#build) · [Licence](#licence)

</div>

---

## What is Phonokeep?

Phonokeep plays the audio files that are already on your phone. It reads your local library, keeps playlists, likes, lyrics, stats and settings on the device, and works fully offline. There are no accounts, no ads and no analytics.

The only network use is the in-app updater: it checks GitHub Releases for a new version, shows you the release notes, and downloads and installs the update only when you ask it to.

Phonokeep is written in Kotlin with Jetpack Compose and AndroidX Media3. The Android project lives in the [`phonokeep/`](phonokeep) folder.

## Download

Get the latest APKs from the [Releases page](https://github.com/Moh23rd/Phonokeep/releases/latest).

| Your phone | APK | Minimum Android |
| --- | --- | --- |
| Android 14 and newer | `Phonokeep-<version>.apk` | Android 14 (API 34) |
| Android 13 | `Phonokeep-<version>-android13.apk` | Android 13 (API 33) |

- Both APKs come from the same code, with the same features, package name and signing key. Pick the one that matches your phone.
- Android 12 and older are not supported.
- To update later, open **Settings → Software update** in the app, or install a newer APK over the old one. Your data stays.

## Features

### 🎧 Play your music

- Local library built from the phone's audio files: songs, albums, artists, genres, playlists and smart playlists.
- Cover art and lyrics from the files, with plain and synced lyrics.
- Playlists you make, smart playlists from rules, and M3U playlist import and export.
- Queue with reordering, and swipe down on Now Playing to close it.
- Long song titles and artist names glide smoothly instead of getting cut off.

### 🎛️ Shape the sound

- Equaliser, including the phone's system equaliser.
- ReplayGain loudness analysis.
- Crossfade with per-pair rules and bar-aligned smart crossfade.
- Sleep timer, playback speed, skip silence, and play/pause fade.
- Sound output picker for speakers, headphones and Bluetooth.

### 🧭 Find your way

- Home, Explore and Library tabs.
- Daily Mix, Your Mix, Top Songs and Recently Played, built on the device from your listening habits.
- Likes, search, and listening stats.
- A short welcome tour on first launch, with theme and accent picks.

### 🏠 On your home screen

- A Now Playing widget in four sizes, with live covers, controls and progress.
- Launcher shortcuts (long-press the app icon): Search, Shuffle all and Now Playing.
- Quick Settings tiles for play/pause, shuffle all, last queue and sleep timer.
- Rhythm haptics, headset resume and Bluetooth auto-play where the phone supports them.

### 🔒 Keep it yours

- Backup and restore of settings, playlists, likes, lyrics and stats to a plain or passphrase-protected JSON file, with a preview, warnings and restore history.
- In-app updates: read what is new, then download and install without opening GitHub. Each APK is checked against its SHA-256 and the app's signing certificate before it is installed.
- Screen reader labels on icon-only controls.

### 🌍 Speak your language

15 languages with an in-app picker: Arabic, Chinese (Simplified), Czech, French, German, Indonesian, Italian, Korean, Norwegian Bokmål, Portuguese (Brazil), Russian, Slovak, Spanish, Turkish and Vietnamese.

## Build

**Requirements**

- JDK 21
- Android SDK with platform 37.1, build-tools 37.0.0 and platform-tools
- An Android device or emulator with Android 14 (API 34) or newer, or Android 13 (API 33) for the compat APK

There are two flavours with the same code, package and signature:

| Flavour | Minimum Android | Use |
| --- | --- | --- |
| `modern` | Android 14 (API 34) | The main build |
| `compat` | Android 13 (API 33) | The second APK for Android 13 phones |

Run the commands from the `phonokeep` folder:

```sh
cd phonokeep

# Both debug APKs:
#   app/build/outputs/apk/modern/debug/app-modern-debug.apk
#   app/build/outputs/apk/compat/debug/app-compat-debug.apk
./gradlew :app:assembleDebug

# JVM unit tests for both flavours
./gradlew :app:testModernDebugUnitTest :app:testCompatDebugUnitTest

# Compose UI tests on a device or emulator (English app language)
./gradlew :app:connectedModernDebugAndroidTest
```

### Signing and updates

Debug and release builds are both signed with the project's own key, `phonokeep/keystore/phonokeep-release.jks` (alias `phonokeep`, password `phonokeep-release`). The key is public and is kept in the repository on purpose: every build has the same signature, so a new build installs over the old one as an update — no uninstall needed, and installed data stays.

Release builds use your own key instead when `PHONOKEEP_KEYSTORE`, `PHONOKEEP_KEYSTORE_PASSWORD`, `PHONOKEEP_KEY_ALIAS` and `PHONOKEEP_KEY_PASSWORD` are set. A build signed with a different key cannot install over the project-key build; uninstall once before switching keys.

### Publishing an update

1. Bump `versionCode` and `versionName` in `phonokeep/app/build.gradle.kts`, and add the same version at the top of `APP_CHANGELOG` in `phonokeep/app/src/main/java/app/phonokeep/player/info/InfoLogic.kt`.
2. Commit the change, then tag it with the changelog in the tag body and push the tag:

   ```sh
   git tag -a v1.1 -m "Phonokeep 1.1" -m "- First change" -m "- Second change"
   git push origin v1.1
   ```

The `release` job in [`.github/workflows/build.yml`](.github/workflows/build.yml) builds both release APKs, names them `Phonokeep-<version>.apk` (Android 14 and newer) and `Phonokeep-<version>-android13.apk` (Android 13), writes `update.json` (version code, version name, date, SHA-256, size and the notes) for the Android 13 APK — it installs on every supported phone — and publishes all three files as a GitHub Release. Installed apps read the latest release from the public GitHub Releases API and show its notes in the update sheet. `UpdateFeed.baseUrl` is the one place that names the repository the updater reads; it is built from the app name.

The workflow also runs the unit tests on every push and uploads the debug APKs as an artifact.

### Changing the app name

The name lives in one place: `app.name` in [`phonokeep/gradle.properties`](phonokeep/gradle.properties). The build makes the launcher label, the shortcut label, every screen text (through the `{app}` placeholder in the translations) and the release file names from it. After a change, run the unit tests: `AppNameTest` fails if the name is hard-coded in any user-facing text instead of the placeholder.

The rest of the project follows the name too: the package `app.phonokeep.player`, saved-data keys and file names that start with `phonokeep_` or `phonokeep-`, the `phonokeep-backup` markers and the keystore alias. Keep those stable between releases, so installed apps keep their data and can still update.

## Project layout

```
phonokeep/
  app/src/main/java/app/phonokeep/player/
    ui/          Compose screens, sheets and the text map (UiTextMap.kt)
    player/      PlayerController and queue logic
    playback/    PlaybackService, crossfade, equaliser, ReplayGain, sleep timer
    library/     MediaStore loading, library sections and filters
    playlist/    Playlists, smart playlists and playlist import
    mixes/       Daily Mix and Your Mix
    stats/       Listening stats
    widget/      Home screen Now Playing widget and its sync
    update/      In-app updater: release feed, download, install and changelog decisions
    lyrics/      Lyrics loading and editing
    backup/      Backup, restore and the backup sheet flow
    system/      Audio outputs, rhythm haptics, tiles and system rules
    sleep/       Sleep timer
    settings/    Saved preferences
  app/src/main/res/values*/strings.xml   UI text, one file per language
  app/src/test/              JVM unit tests
  app/src/androidTest/       Compose UI tests
  keystore/                  Project signing key
  licenses/                  Third-party licence texts
```

All UI text is passed through `localizedText()` and the map in `ui/UiTextMap.kt`, so it is translated in every language. Count phrases ("12 songs") and phrase templates ("Artist: Rock", "Version 1.1") use the `ui_t_*` templates in the same files.

## Licence

Phonokeep is released under the MIT Licence; see [`phonokeep/LICENSE`](phonokeep/LICENSE).

Phonokeep uses and ships these open-source projects. The same list is in the app under **Settings → Open-source licences**.

| Project | Licence |
| --- | --- |
| AndroidX and Jetpack Compose | Apache 2.0 |
| AndroidX Media3 | Apache 2.0 |
| Kotlin, Kotlin Coroutines | Apache 2.0 |
| Guava | Apache 2.0 |
| Allo font (based on Inter) | OFL 1.1 |
| Phosphor Icons | MIT |
| LiquidDroid glass (RuneBackdrop) | Apache 2.0 |
| Liquid Glass kit (tab bar motion and glass tokens) | MIT |

Third-party licence texts are in [`phonokeep/licenses/`](phonokeep/licenses).
