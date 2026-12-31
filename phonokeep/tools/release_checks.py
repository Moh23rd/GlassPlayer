#!/usr/bin/env python3
"""Checks that guard a Phonokeep release.

Run from the phonokeep project folder (the GitHub workflow does).

  release_checks.py notes <app_name> <notes_file> <arm64_apk> <armv7_apk>
      Checks that every release note maps to a UiTextMap entry (the app name
      filled in for ${Brand.NAME}) and has text in English and all 15 app
      languages. The {app} placeholder of the translated texts is filled with
      the app name. Writes dist/update.json and dist/release-notes.md only
      when every note passes, so an untranslated note fails the release
      instead of silently staying English. The version code and name come
      from app/build.gradle.kts; the two APK names are files in dist/.

  release_checks.py apk <tag> <apk> [<apk> ...]
      Checks that the built APKs carry the application id, the version name
      the tag names (v1.3 -> 1.3) and the version code and name of
      app/build.gradle.kts, so the uploaded APKs and update.json always agree
      with the tag.
"""

import datetime
import glob
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET

PROJECT_FILES = (
    "app/build.gradle.kts",
    "app/src/main/java/app/phonokeep/player/ui/UiTextMap.kt",
    "app/src/main/java/app/phonokeep/player/i18n/LanguageLogic.kt",
)


APP_TOKEN = "{app}"


def fill_app(text, app_name):
    """Replaces the {app} placeholder like Brand.fill does in the app."""
    return text.replace(APP_TOKEN, app_name) if APP_TOKEN in text else text


def fail(errors):
    for error in errors:
        print("error: " + error, file=sys.stderr)
    print("Release check failed with %d problem(s)." % len(errors), file=sys.stderr)
    return 1


def check_project_folder():
    for path in PROJECT_FILES:
        if not os.path.isfile(path):
            sys.exit("error: %s not found; run this script from the phonokeep project folder" % path)


# --- Notes: UiTextMap, translations, update.json -------------------------------------


def kotlin_unescape(text):
    """Undoes the Kotlin escapes in UiTextMap.kt string literals."""
    out = []
    i = 0
    while i < len(text):
        c = text[i]
        if c == "\\" and i + 1 < len(text):
            nxt = text[i + 1]
            out.append({"n": "\n", "t": "\t", '"': '"', "'": "'", "$": "$", "\\": "\\"}.get(nxt, c + nxt))
            i += 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def android_unescape(text):
    """Undoes the Android string escapes in strings.xml."""
    out = []
    i = 0
    while i < len(text):
        c = text[i]
        if c == "\\" and i + 1 < len(text):
            nxt = text[i + 1]
            out.append({"n": "\n", "t": "\t", "'": "'", '"': '"', "@": "@", "?": "?", "\\": "\\"}.get(nxt, c + nxt))
            i += 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def read_ui_text_map(app_name):
    """English UI text -> string id, with ${Brand.NAME} filled in like the app does."""
    source = open("app/src/main/java/app/phonokeep/player/ui/UiTextMap.kt", encoding="utf-8").read()
    entries = {}
    for match in re.finditer(r'"((?:[^"\\]|\\.)*)"\s+to\s+R\.string\.(ui_\d+)', source):
        key = kotlin_unescape(match.group(1)).replace("${Brand.NAME}", app_name)
        entries.setdefault(key, match.group(2))
    return entries


def read_languages():
    """The (tag, resource folder) pairs from LanguageLogic.kt: English and the 15 translations."""
    source = open("app/src/main/java/app/phonokeep/player/i18n/LanguageLogic.kt", encoding="utf-8").read()
    pairs = re.findall(r'\w+\(\s*"([^"]*)"\s*,\s*"[^"]*"\s*,\s*"([^"]*)"', source)
    pairs = [(tag, folder) for tag, folder in pairs if tag and folder]
    return pairs


def strings_xml(folder):
    path = "app/src/main/res/%s/strings.xml" % folder
    if not os.path.isfile(path):
        return None
    root = ET.parse(path).getroot()
    table = {}
    for element in root.findall("string"):
        key = element.attrib.get("name")
        if key:
            table[key] = android_unescape("".join(element.itertext()))
    return table


def check_notes(notes, app_name):
    """Returns (localized notes by language tag, list of problems)."""
    errors = []
    if not notes:
        return {}, ["the release has no notes; the tag body needs at least one note"]

    note_ids = read_ui_text_map(app_name)
    for note in notes:
        if note not in note_ids:
            errors.append("release note has no UiTextMap entry: %r" % note)

    languages = read_languages()
    folders = [folder for _, folder in languages]
    if "values" not in folders or len(languages) != 16:
        errors.append("expected English and 15 translated languages in LanguageLogic.kt, found %d" % len(languages))
        return {}, errors

    default_strings = strings_xml("values")
    if default_strings is None:
        return {}, ["app/src/main/res/values/strings.xml is missing"]
    localized = {}
    for tag, folder in languages:
        table = default_strings if folder == "values" else strings_xml(folder)
        if table is None:
            errors.append("app/src/main/res/%s/strings.xml is missing" % folder)
            table = {}
        lines = []
        for note in notes:
            rid = note_ids.get(note)
            text = table.get(rid) if rid else None
            english = default_strings.get(rid) if rid else None
            if rid and not (text and text.strip()):
                errors.append("%s/strings.xml is missing text for %s: %r" % (folder, rid, note))
            elif rid and folder != "values" and text == english:
                errors.append("%s/strings.xml keeps %s in English: %r" % (folder, rid, note))
            lines.append(fill_app(text, app_name) if text else note)
        localized[tag] = lines
    return localized, errors


def write_release_notes(app_name, notes_file, arm64_apk, armv7_apk):
    check_project_folder()
    version_code, version_name = gradle_version()
    notes = [line.strip() for line in open(notes_file, encoding="utf-8") if line.strip()]
    localized, errors = check_notes(notes, app_name)
    if errors:
        return fail(errors)

    def entry(abi, apk):
        path = os.path.join("dist", apk)
        with open(path, "rb") as f:
            digest = hashlib.sha256(f.read()).hexdigest()
        return {"abi": abi, "apk": apk, "size": os.path.getsize(path), "sha256": digest}

    manifest = {
        "versionCode": version_code,
        "versionName": version_name,
        "date": datetime.date.today().isoformat(),
        "apks": [entry("arm64-v8a", arm64_apk), entry("armeabi-v7a", armv7_apk)],
        "notes": notes,
        "localizedNotes": localized,
    }
    with open("dist/update.json", "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
    with open("dist/release-notes.md", "w", encoding="utf-8") as f:
        f.write("%s %s\n\n" % (app_name, version_name))
        for line in notes:
            f.write("- %s\n" % line)
    print("Checked %d release notes in %d languages; wrote dist/update.json and dist/release-notes.md." % (len(notes), len(localized)))
    return 0


# --- APK version against the tag ------------------------------------------------------


def gradle_version():
    source = open("app/build.gradle.kts", encoding="utf-8").read()
    code = re.search(r'^\s*versionCode\s*=\s*(\d+)', source, re.M)
    name = re.search(r'^\s*versionName\s*=\s*"([^"]+)"', source, re.M)
    if not code or not name:
        sys.exit("error: versionCode or versionName not found in app/build.gradle.kts")
    return int(code.group(1)), name.group(1)


def gradle_application_id():
    source = open("app/build.gradle.kts", encoding="utf-8").read()
    app_id = re.search(r'^\s*applicationId\s*=\s*"([^"]+)"', source, re.M)
    namespace = re.search(r'^\s*namespace\s*=\s*"([^"]+)"', source, re.M)
    found = app_id or namespace
    if not found:
        sys.exit("error: applicationId or namespace not found in app/build.gradle.kts")
    return found.group(1)


def find_aapt2():
    explicit = os.environ.get("AAPT2")
    if explicit and os.path.isfile(explicit):
        return explicit
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        root = os.environ.get(key)
        if not root:
            continue
        candidates = glob.glob(os.path.join(root, "build-tools", "*", "aapt2"))
        candidates.sort(key=lambda path: [int(part) for part in re.findall(r"\d+", os.path.basename(os.path.dirname(path)))])
        for candidate in reversed(candidates):
            if os.path.isfile(candidate) and os.access(candidate, os.X_OK):
                return candidate
    found = shutil.which("aapt2")
    if found:
        return found
    sys.exit("error: aapt2 not found; install Android build-tools or set AAPT2")


def check_apks(tag, apks):
    check_project_folder()
    errors = []
    if not tag.startswith("v") or len(tag) < 2:
        errors.append("tag %r should look like v1.3" % tag)
    expected_name = tag[1:] if tag.startswith("v") else tag
    gradle_code, gradle_name = gradle_version()
    app_id = gradle_application_id()
    if gradle_name != expected_name:
        errors.append("app/build.gradle.kts versionName is %r, but tag %r means %r" % (gradle_name, tag, expected_name))

    aapt2 = find_aapt2()
    versions = set()
    for apk in apks:
        if not os.path.isfile(apk):
            errors.append("missing APK: %s" % apk)
            continue
        result = subprocess.run([aapt2, "dump", "badging", apk], capture_output=True, text=True)
        if result.returncode != 0:
            errors.append("aapt2 could not read %s: %s" % (apk, result.stderr.strip()))
            continue
        package = re.search(r"^package: name='([^']*)' versionCode='([^']*)' versionName='([^']*)'", result.stdout, re.M)
        if not package:
            errors.append("no package line in the badging of %s" % apk)
            continue
        package_name, apk_code, apk_name = package.groups()
        versions.add((package_name, apk_code, apk_name))
        print("%s: %s versionCode=%s versionName=%s" % (os.path.basename(apk), package_name, apk_code, apk_name))
        if package_name != app_id:
            errors.append("%s has package %r, but app/build.gradle.kts builds %r" % (os.path.basename(apk), package_name, app_id))
        if apk_name != expected_name:
            errors.append("%s has versionName %r, but tag %r needs %r" % (os.path.basename(apk), apk_name, tag, expected_name))
        if apk_code != str(gradle_code):
            errors.append("%s has versionCode %r, but app/build.gradle.kts has %d" % (os.path.basename(apk), apk_code, gradle_code))
    if len(versions) > 1:
        errors.append("the APKs disagree on package or version: %s" % sorted(versions))
    if errors:
        return fail(errors)
    print("APK check passed: versionName %s and versionCode %d match tag %s." % (expected_name, gradle_code, tag))
    return 0


def main(argv):
    if len(argv) < 2:
        print(__doc__.strip(), file=sys.stderr)
        return 2
    command = argv[1]
    if command == "notes" and len(argv) == 6:
        return write_release_notes(argv[2], argv[3], argv[4], argv[5])
    if command == "apk" and len(argv) >= 4:
        return check_apks(argv[2], argv[3:])
    print(__doc__.strip(), file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
