# Contributing

Thanks for helping improve Pastey. Keep changes small, understandable, and free of unnecessary dependencies.

## Setup

On Termux:

```bash
./scripts/setup-termux.sh
```

On Linux, install JDK 17+, Python 3, Android SDK platform 36, and build-tools 36.0.0. Set `ANDROID_SDK_ROOT` or `ANDROID_HOME` to the SDK directory; the scripts resolve `aapt`, `d8`, and `apksigner` from there without requiring a `PATH` change.

## Before opening a pull request

```bash
./test.sh
```

The command runs JVM behavior tests, validates the manifest and repository structure, builds a signed development APK, and verifies its signature and packaged intent filters.

## Guidelines

- Preserve the exact selected text; do not trim uploads.
- Keep network work off Android's main thread.
- Never add analytics or silently collect extra data.
- Add a failing test before changing behavior.
- Document any new permission and why it is required.
- Do not commit APKs, keystores, passwords, or generated build files.

Pastey currently targets `paste.rs`. Endpoint changes must include tests for status handling, exact UTF-8 upload behavior, and HTTPS URL validation.
