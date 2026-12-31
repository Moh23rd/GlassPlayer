<p align="center">
  <img src="docs/app-icon.png" width="160" height="160" alt="Phonokeep app icon">
</p>

<h1 align="center">Phonokeep</h1>

<p align="center"><strong>A calm, local music player for Android.</strong></p>

Phonokeep plays the audio files that are already on your phone. Playlists, likes, lyrics, stats and settings stay on the device, and the app works fully offline. There are no accounts, no ads and no tracking.

The only network use is the in-app updater. It checks GitHub Releases for a new version when the app opens, and again when the app comes back to the front if the last check is a day old. The "Check for updates automatically" switch in Settings turns these checks off, so the app uses no network unless you open Software update. The updater shows you the release notes and downloads and installs an update only when you ask.

## Download

Get the latest APKs from the [Releases page](https://github.com/Moh23rd/Phonokeep/releases/latest). Pick the file that matches your phone.

| Android version | CPU type | APK |
| --- | --- | --- |
| Android 14 and newer | arm64-v8a (most phones) | `Phonokeep-<version>-arm64-v8a.apk` |
| Android 14 and newer | armeabi-v7a (older 32-bit phones) | `Phonokeep-<version>-armeabi-v7a.apk` |
| Android 11 to 13 | arm64-v8a (most phones) | `Phonokeep-<version>-compat-android11-arm64-v8a.apk` |
| Android 11 to 13 | armeabi-v7a (older 32-bit phones) | `Phonokeep-<version>-compat-android11-armeabi-v7a.apk` |

- The four files are not duplicates. They are two CPU types (arm64-v8a for most phones, armeabi-v7a for older 32-bit phones) for each of two Android versions (Android 14 and newer, and Android 11 to 13). Each file holds only the code for its CPU type, so a phone installs just one of them.
- On Android 14 or newer use the `arm64-v8a` or `armeabi-v7a` file; on Android 11 to 13 use the `compat-android11` files.
- All four APKs have the same features, package name and signing key.
- Android 10 and older are not supported.
- Known issue on Android 11 and 12: a media key event with no sender package name (some Oppo and Redmi phones send these) can close the app. This is a bug in the Media3 playback library ([androidx/media#3563](https://github.com/androidx/media/issues/3563)), which the app cannot fix on its own.
- To update later, open Software update in Settings in the app, or install a newer APK over the old one. Your data stays.

## Installing outside Google Play

Phonokeep is published on GitHub Releases only.

- In-app updates install without a confirmation screen. Once you allow Phonokeep to install apps (a one-time switch: Settings > Apps > Phonokeep > Install unknown apps), the updater hands the checked APK to Android's package installer and Android replaces the app quietly. Your data stays. After the update, the app closes and a notification tells you the new version is installed; tap it to open the app and see what's new.
- Google Play Protect can warn that the app comes from an unknown developer. Android developer verification pairs an app with its registered developer. To register Phonokeep, the developer signs in with their Google account and adds these values in the [Android Developer Console](https://android.google.com/developerconsole) or under Android developer verification in [Google Play Console](https://play.google.com/console/u/0/developers/android-developer-verification):
  - Package name: `app.phonokeep.player`
  - Signing certificate SHA-256: `71c0fbb3b4b0b801b87effe35bab5b627973db4e2408e491c56a990db8a096eb`
  - More about how it works: [developer.android.com/developer-verification](https://developer.android.com/developer-verification).

## Features

### Your library

- Songs, albums, artists, genres, folders, playlists and smart playlists, built from the audio files on the phone. The library refreshes itself when songs are added or removed.
- Select many songs at once to add them to a playlist or the queue, like them or hide their folders.
- Cover art and lyrics from the files, with plain and synced lyrics.
- M3U playlist import and export.

### Listening

- Home, Explore and Library tabs with Daily Mix, Your Mix, Top Songs and Recently Played, built on the device from your listening habits.
- Likes, search and listening stats.
- Now Playing with cover art, lyrics, the queue, a Close button and swipe down to close.
- Long song titles and artist names glide smoothly instead of getting cut off.
- Long tracks (15 minutes and over, such as mixes and audiobooks) keep their place: they resume where you left them, even after another song plays, and start from the beginning again when they have ended.
- A short welcome tour on first launch, with theme and accent picks.

### Sound

- Equaliser, including the phone's system equaliser.
- ReplayGain loudness analysis.
- Crossfade with per-pair rules and bar-aligned smart crossfade.
- Sleep timer, playback speed, skip silence and play/pause fade.
- Sound output picker for speakers, headphones and Bluetooth.
- Rhythm haptics, headset resume and Bluetooth auto-play where the phone supports them.

### On the home screen

- A Now Playing widget in four sizes, with live covers, controls and progress.
- Launcher shortcuts (long-press the app icon): Search, Shuffle all and Now Playing.
- Quick Settings tiles for play/pause, shuffle all, last queue and sleep timer.

### In the car and with your voice

- Android Auto and voice assistants can browse Phonokeep by artist, album, playlist and mix (Made For You), search the library, and play a song, an artist, an album, a playlist or a mix. Android Automotive OS uses the same library service, but a separate car build of the app is not included.
- Only the app, the Android system and controllers Android trusts (such as Android Auto, Android Automotive, the assistant and apps with media control access) can browse the library. Other apps keep the playback controls only.
- Android Auto hides media apps that were not installed from Google Play until you allow them: in Android Auto's settings, tap **Version** ten times, open **Developer settings** and turn on **Unknown sources**.

### Updates

- The app checks for a new release when it opens, and again when it comes back to the front if the last check is a day old.
- The "Check for updates automatically" switch in Settings turns automatic checks off for zero network use. Software update in Settings still checks when you ask.
- A local diagnostics log in Settings keeps the last warnings and errors from the library, tag edits and app updates, with a Copy button for a bug report. It stays on the phone, is left out of backups and is never sent anywhere.

### Backup and privacy

- Backup and restore of settings, playlists, likes, lyrics and stats to a plain or passphrase-protected JSON file, with a preview, warnings and restore history.
- No accounts, no ads and no tracking. The only network use is the app updater.
- Screen reader labels on icon-only controls.

### Languages

15 languages with an in-app picker: Arabic, Chinese (Simplified), Czech, French, German, Indonesian, Italian, Korean, Norwegian Bokmål, Portuguese (Brazil), Russian, Slovak, Spanish, Turkish and Vietnamese.

## Build from source

Phonokeep is written in Kotlin with Jetpack Compose and AndroidX Media3. The Android project is in the [phonokeep](phonokeep) folder.

Requirements: JDK 21, and the Android SDK with platform 37.1, build-tools 37.0.0 and platform-tools.

```sh
cd phonokeep
./gradlew :app:assembleDebug    # debug APKs for both Android versions and CPU types
./gradlew :app:testModernDebugUnitTest :app:testCompatDebugUnitTest    # unit tests
./gradlew :app:connectedModernDebugAndroidTest    # Compose UI test on a connected emulator with at least 8 songs
```

The GitHub workflow runs the unit tests and the Compose UI test on an Android emulator. For a `v*` tag it also checks that the built APKs carry the tag's version name and the version code from `app/build.gradle.kts`, and that every release note maps to a UiTextMap entry with text in English and all 15 languages, before it publishes the APKs and `update.json`. The release checks run locally from the `phonokeep` folder: `python3 tools/release_checks.py apk <tag> <apk>...` checks built APKs against the tag, and `python3 tools/release_checks.py notes <app_name> <notes.txt> <arm64.apk> <armv7.apk>` checks the notes and writes `update.json` from the two compat APKs in `dist/`. `tools/seed_emulator_library.py` puts the test songs on a booted emulator.

## Licence

Phonokeep is free software, released under the GNU General Public License v3.0 (GPL-3.0). See [LICENSE](LICENSE). The full source code is in this repository.

Phonokeep uses and ships these open-source projects. The same list is in the app under Open-source licences in Settings.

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

Third-party licence texts are in [phonokeep/licenses](phonokeep/licenses).

<p align="center">𝓑𝓾𝓲𝓵𝓽 𝔀𝓲𝓽𝓱 ❤️ 𝓫𝔂 <strong>𝓜𝓞𝓗𝟐𝟑𝓻𝓭</strong></p>
