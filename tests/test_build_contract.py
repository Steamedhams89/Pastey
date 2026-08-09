from pathlib import Path

root = Path(__file__).resolve().parents[1]
build_script = (root / "build.sh").read_text(encoding="utf-8")

required = [
    "ANDROID_SDK_ROOT",
    "ANDROID_HOME",
    "ANDROID_BUILD_TOOLS",
    "resolve_tmp_base",
    "PASTEY_KEYSTORE",
    "PASTEY_CERT_SHA256",
    "unset PASTEY_STORE_PASS PASTEY_KEY_PASS",
    "PUBLISH_TMP",
    "BUILD_LOCK",
    'mv -- "$PUBLISH_TMP" "$ROOT/dist/Pastey.apk"',
    "Configured keystore does not exist",
    "-storepass:file",
    '--ks-pass "file:',
    '--key-pass "file:',
    "UploadTask.java",
    "AAPT=",
    "D8=",
    "APKSIGNER=",
]
for token in required:
    assert token in build_script, f"build.sh missing portable or secure build support: {token}"

for unsafe in [
    "${TMPDIR:-/tmp}",
    '--ks-pass "pass:',
    '--key-pass "pass:',
    '-storepass "$PASTEY_STORE_PASS"',
    '-keypass "$PASTEY_KEY_PASS"',
]:
    assert unsafe not in build_script, f"build.sh contains unsafe pattern: {unsafe}"

assert build_script.index("unset PASTEY_STORE_PASS PASTEY_KEY_PASS") < build_script.index("ROOT="), \
    "signing credentials are not scrubbed before subprocesses"
sdk_executable_check = 'elif [[ -f "$sdk_path" && -x "$sdk_path" ]]'
assert build_script.index(sdk_executable_check) < build_script.index('elif command -v "$name"'), \
    "build.sh does not prefer executable configured SDK tools"

apk_test = (root / "tests/test_apk.py").read_text(encoding="utf-8")
assert 'build_tools_override = os.environ.get("ANDROID_BUILD_TOOLS")' in apk_test
assert "candidate.is_file() and os.access(candidate, os.X_OK)" in apk_test

test_script = (root / "test.sh").read_text(encoding="utf-8")
assert test_script.index("unset PASTEY_STORE_PASS PASTEY_KEY_PASS") < test_script.index("ROOT="), \
    "test.sh does not scrub signing credentials before test subprocesses"
assert 'PASTEY_STORE_PASS=$TEST_STORE_PASS PASTEY_KEY_PASS=$TEST_KEY_PASS "$ROOT/build.sh"' in test_script

print("test_build_contract: passed")
