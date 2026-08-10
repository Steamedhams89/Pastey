# Pastey

Select text in almost any Android app, turn it into a public `paste.rs` URL, and put the link straight on your clipboard.

[![CI](https://github.com/steamedhams89/Pastey/actions/workflows/ci.yml/badge.svg)](https://github.com/steamedhams89/Pastey/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/steamedhams89/Pastey)](https://github.com/steamedhams89/Pastey/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

## What it does

1. Select some text.
2. Open the selection toolbar's `⋮` menu.
3. Tap **Create Pastey URL**.
4. Pastey uploads the text and copies the resulting link.

It also appears as a normal Android share target when an app does not expose `ACTION_PROCESS_TEXT` actions.

- No account
- No daemon
- No launcher clutter
- No analytics
- One permission: internet access

## Install

Download `Pastey.apk` from the [Latest release](https://github.com/steamedhams89/Pastey/releases/latest), open it, and allow installation from your browser or file manager if Android asks.

Pastey supports Android 6.0 (API 23) and newer.

There is intentionally no launcher activity. After installation, select text in another app and look for **Create Pastey URL** in the overflow menu. Some apps replace Android's standard selection toolbar; use **Share → Create Pastey URL** in those apps.

## Privacy

The selected text is uploaded to the third-party service [paste.rs](https://paste.rs/) and receives a public URL. Do not use Pastey for passwords, private keys, tokens, personal records, or anything else that should remain secret.

Pastey itself stores no history and includes no telemetry. See [PRIVACY.md](PRIVACY.md).

## How it works

Pastey is deliberately small:

- `ACTION_PROCESS_TEXT` provides selected text.
- `ACTION_SEND` provides the share-sheet fallback.
- `HttpURLConnection` posts the exact UTF-8 text to the configured paste endpoint (default: `https://paste.rs/`).
- Android's `ClipboardManager` receives the returned HTTPS URL.
- A retained one-shot upload task survives configuration changes without creating duplicate pastes.
- A transparent Activity exits immediately after success or failure.

There are no runtime libraries and no Gradle dependency graph. The build uses the Android SDK tools directly.

## Self-hosted paste backend

Pastey defaults to the public `paste.rs` service, but the paste endpoint is fully configurable. A [Cloudflare Worker + KV](https://developers.cloudflare.com/workers/) backend is included in `worker/` — it's a paste.rs-compatible service that runs serverless (no always-on server, free tier covers personal use, pastes auto-expire).

### Deploy the worker

```bash
cd worker

# 1. Install wrangler (Cloudflare CLI)
npm install

# 2. Create a KV namespace
npx wrangler kv:namespace create PASTES
#   Paste the returned id into wrangler.toml → [[kv_namespaces]] → id

# 3. Deploy
npx wrangler deploy
```

You'll get a URL like `https://pastey-worker.your-subdomain.workers.dev`. The worker exposes the same API as paste.rs: `POST /` with raw text → `201` + paste URL, `GET /{id}` → raw text.

### Point Pastey at your worker

Edit `app/src/main/res/values/strings.xml` and change the endpoint:

```xml
<string name="paste_endpoint" translatable="false">https://pastey-worker.your-subdomain.workers.dev/</string>
```

Rebuild the APK with `./build.sh` and you're running entirely on your own infrastructure.

## Build and test

### Termux

```bash
./scripts/setup-termux.sh
./test.sh
```

### Linux / GitHub Actions

Install JDK 17+, Python 3, and Android SDK packages `platforms;android-36` and `build-tools;36.0.0`, then run:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
./test.sh
```

Both the build and APK tests resolve tools from `ANDROID_SDK_ROOT` (or `ANDROID_HOME`), so the build-tools directory does not need to be added to `PATH`.

The development APK is written to `dist/Pastey.apk` and uses a machine-local development key. Development and CI artifacts built on different machines may have different signatures and therefore may not install as updates over one another; use tagged release APKs for normal upgrades.

For a stable release signer, set `PASTEY_KEYSTORE` to an existing keystore and provide `PASTEY_KEY_ALIAS`, `PASTEY_STORE_PASS`, `PASTEY_KEY_PASS`, and the expected `PASTEY_CERT_SHA256` certificate digest. The build refuses missing keystores or mismatched certificates. This stabilizes signing identity; it does not claim byte-for-byte reproducible APKs.

## Project layout

```text
app/src/main/       Android source, manifest, and resources
worker/             Cloudflare Worker for self-hosted paste backend
scripts/            Termux toolchain setup
tests/              JVM, manifest, packaging, and APK checks
build.sh            Portable no-Gradle APK build
test.sh             Full test and build pipeline
```

## Limitations

- `paste.rs` is public, rate-limited, and operated independently of this project. Deploy the included worker (see [Self-hosted paste backend](#self-hosted-paste-backend)) to use your own backend instead.
- Custom selection toolbars may hide `ACTION_PROCESS_TEXT` actions.
- Pastey copies the URL; it deliberately does not replace the selected text.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Bug reports and small, focused pull requests are welcome.

## License

[MIT](LICENSE)
