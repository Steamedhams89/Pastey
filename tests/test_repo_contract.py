from pathlib import Path

root = Path(__file__).resolve().parents[1]
required_files = [
    "README.md",
    "LICENSE",
    "CHANGELOG.md",
    "CONTRIBUTING.md",
    ".gitignore",
    "test.sh",
    "scripts/setup-termux.sh",
    ".github/workflows/ci.yml",
]
for relative in required_files:
    assert (root / relative).is_file(), f"missing repository file: {relative}"

readme = (root / "README.md").read_text(encoding="utf-8")
for phrase in ["ACTION_PROCESS_TEXT", "paste.rs", "public", "Android 6.0", "Latest release"]:
    assert phrase in readme, f"README missing: {phrase}"

ignore = (root / ".gitignore").read_text(encoding="utf-8")
for pattern in ["build/", "dist/", "*.keystore", ".gradle/"]:
    assert pattern in ignore, f".gitignore missing: {pattern}"

workflow = (root / ".github/workflows/ci.yml").read_text(encoding="utf-8")
for token in [
    "permissions:",
    "contents: read",
    'cmdline-tools/latest/bin/sdkmanager',
    '"$SDKMANAGER"',
    "./test.sh",
    "persist-credentials: false",
]:
    assert token in workflow, f"CI workflow missing: {token}"
for action in ["actions/checkout", "actions/setup-java", "actions/upload-artifact"]:
    assert f"{action}@v4" not in workflow, f"CI action is not commit-pinned: {action}"
    occurrences = [line for line in workflow.splitlines() if f"uses: {action}@" in line]
    assert len(occurrences) == 1, f"expected one {action} use"
    revision = occurrences[0].split("@", 1)[1].split()[0]
    assert len(revision) == 40 and all(ch in "0123456789abcdef" for ch in revision), revision
assert "pull_request_target" not in workflow

termux_setup = (root / "scripts/setup-termux.sh").read_text(encoding="utf-8")
for token in [
    "ANDROID_HOME",
    "sha256sum",
    "37607369a28c5b640b3a7998868d45898ebcb777565a0e85f9acf36f29631d2e",
    "d9eb9da824d9e247a352f570f01e1169e725b2954bca9e283a71786c59b59f9a",
    "mv --",
]:
    assert token in termux_setup, f"Termux setup missing integrity support: {token}"

license_text = (root / "LICENSE").read_text(encoding="utf-8")
assert "MIT License" in license_text
assert "2026 Dean" in license_text

print("test_repo_contract: passed")
