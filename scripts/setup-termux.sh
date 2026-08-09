#!/usr/bin/env bash
set -euo pipefail

SDK_ROOT=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-"$HOME/.android-sdk"}}
ANDROID_JAR="$SDK_ROOT/platforms/android-36/android.jar"
ARCHIVE_SHA256=37607369a28c5b640b3a7998868d45898ebcb777565a0e85f9acf36f29631d2e
JAR_SHA256=d9eb9da824d9e247a352f570f01e1169e725b2954bca9e283a71786c59b59f9a

hash_matches() {
    local file=$1
    local expected=$2
    local actual
    [[ -f "$file" ]] || return 1
    actual=$(sha256sum "$file")
    actual=${actual%% *}
    [[ "$actual" == "$expected" ]]
}

pkg install -y openjdk-21 aapt d8 apksigner unzip python curl

if hash_matches "$ANDROID_JAR" "$JAR_SHA256"; then
    printf 'Verified Android platform: %s\n' "$ANDROID_JAR"
    exit 0
fi

mkdir -p "$SDK_ROOT/platforms"
WORK=$(mktemp -d "$SDK_ROOT/platforms/.pastey-android36.XXXXXX")
cleanup() {
    rm -rf -- "$WORK"
}
trap cleanup EXIT
ARCHIVE="$WORK/platform-36.zip"
EXTRACT_ROOT="$WORK/extracted"

curl -L --fail --show-error \
    https://dl.google.com/android/repository/platform-36_r02.zip \
    -o "$ARCHIVE"

if ! hash_matches "$ARCHIVE" "$ARCHIVE_SHA256"; then
    printf 'Android platform archive checksum mismatch\n' >&2
    exit 1
fi

unzip -q "$ARCHIVE" 'android-36/android.jar' -d "$EXTRACT_ROOT"
EXTRACTED_JAR="$EXTRACT_ROOT/android-36/android.jar"
if ! hash_matches "$EXTRACTED_JAR" "$JAR_SHA256"; then
    printf 'Extracted Android platform jar checksum mismatch\n' >&2
    exit 1
fi

mkdir -p "$(dirname "$ANDROID_JAR")"
chmod 644 "$EXTRACTED_JAR"
mv -- "$EXTRACTED_JAR" "$ANDROID_JAR"
printf 'Installed and verified Android platform: %s\n' "$ANDROID_JAR"
