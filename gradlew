#!/bin/sh
# Glass Player's Gradle launcher.
#
# The Gradle wrapper jar is not checked in, so this repo holds no binary files.
# Like the standard wrapper, this script reads gradle/wrapper/gradle-wrapper.properties,
# downloads that Gradle distribution once, caches it under GRADLE_USER_HOME
# (default ~/.gradle), and runs it with the arguments you pass:
#
#   ./gradlew :app:testDebugUnitTest
#   ./gradlew :app:assembleDebug
set -e

APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROPS="$APP_HOME/gradle/wrapper/gradle-wrapper.properties"

if [ ! -f "$PROPS" ]; then
  echo "gradlew: missing $PROPS" >&2
  exit 1
fi

DIST_URL=$(sed -n 's/^distributionUrl=//p' "$PROPS" | tr -d '\r' | sed 's/\\:/:/g')
if [ -z "$DIST_URL" ]; then
  echo "gradlew: cannot read distributionUrl from $PROPS" >&2
  exit 1
fi

DIST_NAME=$(basename "$DIST_URL")
DIST_VERSION=${DIST_NAME#gradle-}
DIST_VERSION=${DIST_VERSION%-bin.zip}
DIST_VERSION=${DIST_VERSION%-all.zip}

if [ -n "$GRADLE_USER_HOME" ]; then
  CACHE="$GRADLE_USER_HOME/wrapper/dists"
else
  CACHE="$HOME/.gradle/wrapper/dists"
fi
DIST_DIR="$CACHE/gradle-$DIST_VERSION-bin"
GRADLE_BIN="$DIST_DIR/gradle-$DIST_VERSION/bin/gradle"

if [ ! -x "$GRADLE_BIN" ]; then
  mkdir -p "$CACHE"
  TMP_ZIP="$CACHE/$DIST_NAME.part"
  echo "Downloading $DIST_URL" >&2
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL -o "$TMP_ZIP" "$DIST_URL"
  elif command -v wget >/dev/null 2>&1; then
    wget -q -O "$TMP_ZIP" "$DIST_URL"
  else
    echo "gradlew: need curl or wget to download Gradle $DIST_VERSION" >&2
    exit 1
  fi
  rm -rf "$DIST_DIR"
  mkdir -p "$DIST_DIR"
  unzip -q "$TMP_ZIP" -d "$DIST_DIR"
  rm -f "$TMP_ZIP"
fi

exec "$GRADLE_BIN" "$@"
