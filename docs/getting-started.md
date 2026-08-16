# Getting started (Android)

You need a **physical Android phone** (API 31+) and, for glasses audio, **physical Meta glasses**. Emulators cannot exercise Bluetooth HFP.

## Prerequisites

| Requirement | Notes |
|---|---|
| JDK 17 | Android Studio bundled JBR is fine |
| Android Studio / SDK | compile SDK 36, minSdk 31 |
| GitHub PAT (classic) | Scope `read:packages` — Meta DAT AARs are on GitHub Packages |
| Meta AI app | **V282+** on the phone ([glasses setup](glasses-setup.md)) |
| Wearables Developer Center project | Optional for voice; required for camera |

Each person uses **their own** Meta App ID and client token. Do not copy a maintainer’s credentials.

## 1. Clone

```bash
git clone https://github.com/brantley-creator/meta-glasses-companion.git
cd meta-glasses-companion
cp local.properties.example local.properties
```

Edit `local.properties`:

```
sdk.dir=/Users/YOU/Library/Android/sdk
github_token=ghp_your_read_packages_token
```

Android Studio writes `sdk.dir` for you if you open the project there.

## 2. Meta credentials (camera only)

For Bluetooth-only voice you can leave App ID at `0` (the Gradle default).

For camera, create a project at [wearables.developer.meta.com](https://wearables.developer.meta.com/) and set either environment variables or `local.properties`:

```
MWDAT_APPLICATION_ID=...
MWDAT_CLIENT_TOKEN=...
```

Never commit those values.

## 3. Build and sideload

Android Studio: **File → Open** this repo, wait for Gradle sync, **Run**.

Or from the command line:

```bash
export GITHUB_TOKEN=ghp_your_read_packages_token
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

If Gradle cannot resolve `com.meta.wearable:mwdat-core:0.9.0`, the GitHub token is missing or lacks `read:packages`. See [troubleshooting](troubleshooting.md).

## 4. Loopback test (no agent)

On the Voice tab, tap **Loopback test**. The app routes the glasses HFP mic and plays that PCM back on the glasses speakers. You should hear yourself with a short delay. Phone mic (debug) must stay off unless you are testing without glasses.

This does not open a WebSocket and does not need a sidecar URL. If loopback works, Bluetooth capture and playback are good. Then connect a harness.

## 5. Connect a harness

**Easiest:** copy the [setup prompt](harnesses/setup-prompt.md) into OpenClaw, Hermes, or any coding agent on the machine that already runs your harness. It should install the sidecar and print:

```
WebSocket URL: ws://100.x.x.x:7443
Adapter auth token: …
```

Paste those into the app **Settings**. Do not use port `18789`.

**Manual:** run the [sidecar](../adapters/README.md) yourself:

```bash
cd adapters
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
# set GLASSES_ADAPTER_TOKEN, STT/TTS keys, and HARNESS_*
./scripts/sidecar start    # background; holds Mac idle sleep
# or: python -m glasses_adapter
```

In Settings, paste the sidecar **WebSocket URL** and **adapter token**, then **Save connection**. Debug APK allows Tailscale `ws://`. Prefer `wss://` when you have Tailscale Serve.

Then start a session. Confirm glasses audio with **Loopback test** first if you have not already.

A live agent session keeps a **Listening on glasses** notification so you can lock the phone and keep talking. Hold the red button or tap **End** on that notification to stop. In Settings, tap **Allow listening with the screen off** (Samsung: also Never sleeping apps) or the OS may still kill the session in a pocket.

Sessions will not start unless the glasses HFP microphone is routed, unless you enable **Phone mic (debug)** for desk testing.
