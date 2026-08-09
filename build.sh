#!/usr/bin/env bash
set -euo pipefail

SIGN_STORE_PASS=${PASTEY_STORE_PASS:-android}
SIGN_KEY_PASS=${PASTEY_KEY_PASS:-$SIGN_STORE_PASS}
unset PASTEY_STORE_PASS PASTEY_KEY_PASS
export -n SIGN_STORE_PASS SIGN_KEY_PASS 2>/dev/null || true

ROOT=$(cd "$(dirname "$0")" && pwd)
SDK_ROOT=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-"$HOME/.android-sdk"}}
ANDROID_JAR=${ANDROID_JAR:-"$SDK_ROOT/platforms/android-36/android.jar"}
ANDROID_BUILD_TOOLS=${ANDROID_BUILD_TOOLS:-"$SDK_ROOT/build-tools/36.0.0"}

resolve_tool() {
    local override=$1
    local name=$2
    local sdk_path=$3
    if [[ -n "$override" ]]; then
        printf '%s\n' "$override"
    elif [[ -f "$sdk_path" && -x "$sdk_path" ]]; then
        printf '%s\n' "$sdk_path"
    elif command -v "$name" >/dev/null 2>&1; then
        command -v "$name"
    else
        printf 'Missing build tool: %s\n' "$name" >&2
        return 1
    fi
}

resolve_tmp_base() {
    if [[ -n "${TMPDIR:-}" && -d "$TMPDIR" && -w "$TMPDIR" ]]; then
        printf '%s\n' "$TMPDIR"
    elif [[ -n "${PREFIX:-}" && -d "$PREFIX/tmp" && -w "$PREFIX/tmp" ]]; then
        printf '%s\n' "$PREFIX/tmp"
    else
        printf '%s\n' /tmp
    fi
}

AAPT=$(resolve_tool "${AAPT:-}" aapt "$ANDROID_BUILD_TOOLS/aapt")
D8=$(resolve_tool "${D8:-}" d8 "$ANDROID_BUILD_TOOLS/d8")
APKSIGNER=$(resolve_tool "${APKSIGNER:-}" apksigner "$ANDROID_BUILD_TOOLS/apksigner")

for tool in javac jar keytool; do
    command -v "$tool" >/dev/null || {
        printf 'Missing build tool: %s\n' "$tool" >&2
        exit 1
    }
done

if [[ ! -f "$ANDROID_JAR" ]]; then
    printf 'Missing Android platform jar: %s\n' "$ANDROID_JAR" >&2
    exit 1
fi

TMP_BASE=$(resolve_tmp_base)
WORK=$(mktemp -d "$TMP_BASE/pastey-build.XXXXXX")
PUBLISH_TMP=
BUILD_LOCK=
cleanup() {
    if [[ -n "$PUBLISH_TMP" ]]; then
        rm -f -- "$PUBLISH_TMP"
    fi
    rm -rf -- "$WORK"
    if [[ -n "$BUILD_LOCK" ]]; then
        rmdir -- "$BUILD_LOCK" 2>/dev/null || true
    fi
}
trap cleanup EXIT
umask 077

mkdir -p "$ROOT/dist"
LOCK_PATH="$ROOT/dist/.pastey-build.lock"
if ! mkdir "$LOCK_PATH" 2>/dev/null; then
    printf 'Another Pastey build is running (or a stale lock exists): %s\n' "$LOCK_PATH" >&2
    exit 1
fi
BUILD_LOCK=$LOCK_PATH
mkdir -p "$WORK/classes" "$WORK/dex"

javac --release 8 -Xlint:all,-options -Werror \
    -cp "$ANDROID_JAR" \
    -d "$WORK/classes" \
    "$ROOT/app/src/main/java/com/steamedhams/pastey/PasteClient.java" \
    "$ROOT/app/src/main/java/com/steamedhams/pastey/TextResolver.java" \
    "$ROOT/app/src/main/java/com/steamedhams/pastey/UploadTask.java" \
    "$ROOT/app/src/main/java/com/steamedhams/pastey/PasteActivity.java"

jar --create --file "$WORK/classes.jar" -C "$WORK/classes" .

"$AAPT" package -f \
    -M "$ROOT/app/src/main/AndroidManifest.xml" \
    -S "$ROOT/app/src/main/res" \
    -I "$ANDROID_JAR" \
    -F "$WORK/Pastey-unsigned.apk"

"$D8" --release \
    --min-api 23 \
    --lib "$ANDROID_JAR" \
    --output "$WORK/dex" \
    "$WORK/classes.jar"

(
    cd "$WORK/dex"
    "$AAPT" add "$WORK/Pastey-unsigned.apk" classes.dex >/dev/null
)

CUSTOM_KEYSTORE=false
if [[ -n "${PASTEY_KEYSTORE:-}" ]]; then
    KEYSTORE=$PASTEY_KEYSTORE
    CUSTOM_KEYSTORE=true
else
    KEYSTORE="$HOME/.android/debug.keystore"
fi
KEY_ALIAS=${PASTEY_KEY_ALIAS:-androiddebugkey}
EXPECTED_CERT=${PASTEY_CERT_SHA256:-}

STORE_PASS_FILE="$WORK/store.pass"
KEY_PASS_FILE="$WORK/key.pass"
printf '%s' "$SIGN_STORE_PASS" > "$STORE_PASS_FILE"
printf '%s' "$SIGN_KEY_PASS" > "$KEY_PASS_FILE"
SIGN_STORE_PASS=
SIGN_KEY_PASS=
chmod 600 "$STORE_PASS_FILE" "$KEY_PASS_FILE"

if [[ "$CUSTOM_KEYSTORE" == true ]]; then
    if [[ ! -f "$KEYSTORE" ]]; then
        printf 'Configured keystore does not exist: %s\n' "$KEYSTORE" >&2
        exit 1
    fi
    if [[ -z "$EXPECTED_CERT" ]]; then
        printf 'PASTEY_CERT_SHA256 is required with a configured keystore\n' >&2
        exit 1
    fi
else
    mkdir -p "$(dirname "$KEYSTORE")"
    chmod 700 "$(dirname "$KEYSTORE")"
    if [[ ! -f "$KEYSTORE" ]]; then
        keytool -genkeypair \
            -keystore "$KEYSTORE" \
            -storetype JKS \
            -storepass:file "$STORE_PASS_FILE" \
            -alias "$KEY_ALIAS" \
            -keypass:file "$KEY_PASS_FILE" \
            -dname "CN=Pastey Development,O=Pastey,C=AU" \
            -keyalg RSA \
            -keysize 2048 \
            -validity 10000 \
            -noprompt >/dev/null 2>&1
        chmod 600 "$KEYSTORE"
    fi
fi

"$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "file:$STORE_PASS_FILE" \
    --key-pass "file:$KEY_PASS_FILE" \
    --out "$WORK/Pastey.apk" \
    "$WORK/Pastey-unsigned.apk"

PUBLISH_TMP=$(mktemp "$ROOT/dist/.Pastey.apk.XXXXXX")
install -m 0644 "$WORK/Pastey.apk" "$PUBLISH_TMP"
VERIFY_OUTPUT=$("$APKSIGNER" verify --verbose --print-certs "$PUBLISH_TMP")
if [[ -n "$EXPECTED_CERT" ]]; then
    ACTUAL_CERT=
    while IFS= read -r line; do
        case "$line" in
            *"certificate SHA-256 digest: "*)
                if [[ -z "$ACTUAL_CERT" ]]; then
                    ACTUAL_CERT=${line##*: }
                fi
                ;;
        esac
    done <<< "$VERIFY_OUTPUT"
    EXPECTED_CERT=${EXPECTED_CERT//:/}
    EXPECTED_CERT=${EXPECTED_CERT,,}
    ACTUAL_CERT=${ACTUAL_CERT,,}
    if [[ -z "$ACTUAL_CERT" || "$ACTUAL_CERT" != "$EXPECTED_CERT" ]]; then
        printf 'APK signer certificate mismatch\n' >&2
        exit 1
    fi
fi

mv -- "$PUBLISH_TMP" "$ROOT/dist/Pastey.apk"
PUBLISH_TMP=
"$APKSIGNER" verify --verbose "$ROOT/dist/Pastey.apk" >/dev/null
if [[ "$CUSTOM_KEYSTORE" == true ]]; then
    printf 'Built %s with verified release signer\n' "$ROOT/dist/Pastey.apk"
else
    printf 'Built %s with development signer\n' "$ROOT/dist/Pastey.apk"
fi
