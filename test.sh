#!/usr/bin/env bash
set -euo pipefail

TEST_STORE_PASS=${PASTEY_STORE_PASS:-android}
TEST_KEY_PASS=${PASTEY_KEY_PASS:-$TEST_STORE_PASS}
unset PASTEY_STORE_PASS PASTEY_KEY_PASS
export -n TEST_STORE_PASS TEST_KEY_PASS 2>/dev/null || true

ROOT=$(cd "$(dirname "$0")" && pwd)
PYTHON=${PYTHON:-python3}

resolve_tmp_base() {
    if [[ -n "${TMPDIR:-}" && -d "$TMPDIR" && -w "$TMPDIR" ]]; then
        printf '%s\n' "$TMPDIR"
    elif [[ -n "${PREFIX:-}" && -d "$PREFIX/tmp" && -w "$PREFIX/tmp" ]]; then
        printf '%s\n' "$PREFIX/tmp"
    else
        printf '%s\n' /tmp
    fi
}

TMP_BASE=$(resolve_tmp_base)
WORK=$(mktemp -d "$TMP_BASE/pastey-tests.XXXXXX")
cleanup() {
    rm -rf -- "$WORK"
}
trap cleanup EXIT

cd "$ROOT"

"$PYTHON" -I tests/test_manifest.py
"$PYTHON" -I tests/test_activity_contract.py
"$PYTHON" -I tests/test_build_contract.py
"$PYTHON" -I tests/test_repo_contract.py

mkdir -p "$WORK/classes"
javac -Xlint:all -Werror --add-modules jdk.httpserver \
    -d "$WORK/classes" \
    app/src/main/java/com/steamedhams/pastey/PasteClient.java \
    app/src/main/java/com/steamedhams/pastey/TextResolver.java \
    app/src/main/java/com/steamedhams/pastey/UploadTask.java \
    tests/com/steamedhams/pastey/PasteClientTest.java \
    tests/com/steamedhams/pastey/TextResolverTest.java \
    tests/com/steamedhams/pastey/UploadTaskTest.java

java --add-modules jdk.httpserver \
    -cp "$WORK/classes" \
    com.steamedhams.pastey.PasteClientTest
java -cp "$WORK/classes" com.steamedhams.pastey.TextResolverTest
java -cp "$WORK/classes" com.steamedhams.pastey.UploadTaskTest

PASTEY_STORE_PASS=$TEST_STORE_PASS PASTEY_KEY_PASS=$TEST_KEY_PASS "$ROOT/build.sh"
TEST_STORE_PASS=
TEST_KEY_PASS=
"$PYTHON" -I tests/test_apk.py
printf 'Pastey: all checks passed\n'
