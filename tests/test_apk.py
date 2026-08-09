import os
from pathlib import Path
import shutil
import subprocess
import zipfile

root = Path(__file__).resolve().parents[1]
apk = root / "dist" / "Pastey.apk"
assert apk.exists(), f"missing APK: {apk}"


def resolve_tool(name: str, override_name: str) -> str:
    override = os.environ.get(override_name)
    if override:
        return override

    build_tools_override = os.environ.get("ANDROID_BUILD_TOOLS")
    sdk_root = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or str(Path.home() / ".android-sdk")
    build_tools = Path(build_tools_override or Path(sdk_root) / "build-tools" / "36.0.0")
    candidate = build_tools / name
    if candidate.is_file() and os.access(candidate, os.X_OK):
        return str(candidate)

    found = shutil.which(name)
    if found:
        return found
    raise AssertionError(f"missing Android tool: {name}")


aapt = resolve_tool("aapt", "AAPT")
apksigner = resolve_tool("apksigner", "APKSIGNER")

with zipfile.ZipFile(apk) as archive:
    names = set(archive.namelist())
assert "AndroidManifest.xml" in names
assert "classes.dex" in names
assert "resources.arsc" in names

signature = subprocess.run(
    [apksigner, "verify", "--verbose", "--print-certs", str(apk)],
    check=True,
    text=True,
    capture_output=True,
)
signature_output = signature.stdout + signature.stderr
assert "Verified using v1 scheme (JAR signing): true" in signature_output
assert "Verified using v2 scheme (APK Signature Scheme v2): true" in signature_output

badging = subprocess.run(
    [aapt, "dump", "badging", str(apk)],
    check=True,
    text=True,
    capture_output=True,
).stdout
assert "package: name='com.steamedhams.pastey' versionCode='1' versionName='1.0'" in badging
assert "sdkVersion:'23'" in badging
assert "targetSdkVersion:'36'" in badging
assert "application-label:'Pastey'" in badging

manifest = subprocess.run(
    [aapt, "dump", "xmltree", str(apk), "AndroidManifest.xml"],
    check=True,
    text=True,
    capture_output=True,
).stdout
assert "android.intent.action.PROCESS_TEXT" in manifest
assert "android.intent.action.SEND" in manifest
assert "android.intent.action.MAIN" not in manifest
assert "android.intent.category.LAUNCHER" not in manifest
assert "android.permission.INTERNET" in manifest
assert "android:allowBackup(0x01010280)=(type 0x12)0x0" in manifest
assert "android:usesCleartextTraffic(0x010104ec)=(type 0x12)0x0" in manifest
assert "Create Pastey URL" in manifest

permissions = subprocess.run(
    [aapt, "dump", "permissions", str(apk)],
    check=True,
    text=True,
    capture_output=True,
).stdout.splitlines()
permission_lines = [line for line in permissions if line.startswith("uses-permission:")]
assert permission_lines == ["uses-permission: name='android.permission.INTERNET'"]

print(f"test_apk: passed ({apk.stat().st_size} bytes)")
