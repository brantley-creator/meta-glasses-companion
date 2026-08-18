# Getting started (Android)

There is **no downloadable APK**. This repo is source only — you build and sideload your own. That is on purpose: empty WebSocket defaults, your signing key, your Meta credentials if you need camera.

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

This produces the APK. Nothing in the tree is already an installable app.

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

This repo does not include your agent. It includes a **sidecar** (`adapters/`) and a **prompt** so *your* harness can wire that sidecar up.

**Easiest:** copy the [setup prompt](harnesses/setup-prompt.md) into OpenClaw, Hermes, Cursor, or any coding agent on the machine that already runs your harness. It should install the sidecar and print:

```
WebSocket URL: …
Adapter auth token: …
```

Paste those into the app **Settings**, then **Save connection**. Use whatever URL the prompt printed — do not invent one, and do not paste your harness’s own listen port.

The prompt’s job includes picking a path the phone can reach. You should not have to configure a VPN by hand unless the harness says it could not find one.

You run the sidecar **at your own risk**. If it is reachable without a token or on the public internet, that is a live glasses microphone. See [security](security.md).

**Manual:** run the [sidecar](../adapters/README.md) yourself only if you want to skip the prompt.

Then start a session. Confirm glasses audio with **Loopback test** first if you have not already.

A live agent session keeps a **Listening on glasses** notification so you can lock the phone and keep talking. Hold the red button or tap **End** on that notification to stop. In Settings, tap **Allow listening with the screen off** (Samsung: also Never sleeping apps) or the OS may still kill the session in a pocket.

Sessions will not start unless the glasses HFP microphone is routed, unless you enable **Phone mic (debug)** for desk testing.
