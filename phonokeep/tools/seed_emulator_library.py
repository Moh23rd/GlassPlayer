#!/usr/bin/env python3
"""Puts the test library on a running Android emulator for CodaUiFlowTest.

CodaUiFlowTest drives the real app against the songs in MediaStore. It needs
at least 8 songs with different titles, artists and albums. This script makes
13 short instrumental tracks of two minutes each (the same titles, artists and
albums as the library used while writing the test), pushes them to the
emulator's Music folder and has MediaStore index them. Run it while the
emulator is booted and adb is available:

    python3 tools/seed_emulator_library.py
"""

import os
import shutil
import subprocess
import sys
import tempfile
import time

# (album folder, file name, title, artist, album)
TRACKS = [
    ("Quiet Rooms", "01 - Still Water.mp3", "01 - Still Water", "The Slow Pines", "Quiet Rooms"),
    ("Quiet Rooms", "02 - Quiet Rooms.mp3", "02 - Quiet Rooms", "The Slow Pines", "Quiet Rooms"),
    ("Quiet Rooms", "03 - Morning Dust.mp3", "03 - Morning Dust", "The Slow Pines", "Quiet Rooms"),
    ("Quiet Rooms", "04 - Paper Skies.mp3", "04 - Paper Skies", "The Slow Pines", "Quiet Rooms"),
    ("Paper Moons", "01 - Paper Moons.mp3", "01 - Paper Moons", "Luna Fields", "Paper Moons"),
    ("Paper Moons", "02 - Slow Motion Sunday.mp3", "02 - Slow Motion Sunday", "Luna Fields", "Paper Moons"),
    ("Paper Moons", "03 - Blue Hour.mp3", "03 - Blue Hour", "Luna Fields", "Paper Moons"),
    ("Midnight Drive", "01 - Night Signal.mp3", "01 - Night Signal", "Neon Harbour", "Midnight Drive"),
    ("Midnight Drive", "02 - Chrome & Rain.mp3", "02 - Chrome & Rain", "Neon Harbour", "Midnight Drive"),
    ("Midnight Drive", "03 - Last Exit Glow.mp3", "03 - Last Exit Glow", "Neon Harbour", "Midnight Drive"),
    ("Golden Hour", "01 - Sunlit Avenue.mp3", "01 - Sunlit Avenue", "The Slow Pines", "Golden Hour"),
    ("Golden Hour", "02 - Paper Kites.mp3", "02 - Paper Kites", "The Slow Pines", "Golden Hour"),
    ("Golden Hour", "03 - Golden Hour.mp3", "03 - Golden Hour", "The Slow Pines", "Golden Hour"),
]

DURATION_SEC = 120
# PHONOKEEP_SEED_FOLDER lets a local check use a scratch folder; CI keeps the default.
DEVICE_FOLDER = os.environ.get("PHONOKEEP_SEED_FOLDER", "/sdcard/Music/Phonokeep")


def find_adb():
    for candidate in (os.environ.get("ADB"), shutil.which("adb")):
        if candidate and os.path.isfile(candidate):
            return candidate
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        root = os.environ.get(key)
        if root:
            candidate = os.path.join(root, "platform-tools", "adb")
            if os.path.isfile(candidate):
                return candidate
    sys.exit("error: adb not found; put platform-tools on PATH or set ANDROID_HOME")


def run(command, what):
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit("error: %s failed (%s): %s" % (what, " ".join(command), (result.stderr or result.stdout).strip()))
    return result.stdout


def make_track(ffmpeg, path, title, artist, album, frequency):
    run(
        [
            ffmpeg, "-hide_banner", "-loglevel", "error", "-y",
            "-f", "lavfi", "-i", "sine=frequency=%d:sample_rate=22050:duration=%d" % (frequency, DURATION_SEC),
            "-af", "volume=0.06", "-ac", "1", "-c:a", "libmp3lame", "-b:a", "32k",
            "-id3v2_version", "3",
            "-metadata", "title=" + title, "-metadata", "artist=" + artist, "-metadata", "album=" + album,
            path,
        ],
        "ffmpeg for %s" % title,
    )


def main():
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        sys.exit("error: ffmpeg is needed to make the test songs")
    adb = find_adb()
    titles = [title for _, _, title, _, _ in TRACKS]
    with tempfile.TemporaryDirectory(prefix="phonokeep-seed-") as tmp:
        for index, (album_folder, file_name, title, artist, album) in enumerate(TRACKS):
            folder = os.path.join(tmp, album_folder)
            os.makedirs(folder, exist_ok=True)
            make_track(ffmpeg, os.path.join(folder, file_name), title, artist, album, 180 + 15 * index)
        # Replace the folder on the device so a second run does not duplicate songs.
        run([adb, "shell", "rm -rf " + DEVICE_FOLDER], "clearing %s" % DEVICE_FOLDER)
        run([adb, "shell", "mkdir -p " + DEVICE_FOLDER], "creating %s" % DEVICE_FOLDER)
        for album_folder in ("Quiet Rooms", "Paper Moons", "Midnight Drive", "Golden Hour"):
            run([adb, "push", os.path.join(tmp, album_folder), DEVICE_FOLDER + "/"], "pushing " + album_folder)
    # Ask MediaStore to index the new files, then wait until all 13 songs are listed.
    run([adb, "shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary"], "media scan")
    deadline = time.time() + 90
    while True:
        listing = subprocess.run(
            [adb, "shell", "content", "query", "--uri", "content://media/external/audio/media", "--projection", "title"],
            capture_output=True, text=True,
        ).stdout
        missing = [title for title in titles if ("title=" + title + ",") not in listing and ("title=" + title + "\n") not in listing]
        if not missing:
            break
        if time.time() > deadline:
            sys.exit("error: MediaStore is missing test songs after the scan: %s" % missing)
        time.sleep(2)
    print("Seeded %d test songs in %s; MediaStore lists them all." % (len(titles), DEVICE_FOLDER))
    return 0


if __name__ == "__main__":
    sys.exit(main())
