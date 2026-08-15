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

## 4. Configure the agent connection

Open the app → **Settings**:

- **Agent WebSocket URL** — `wss://…` preferred. `ws://` is allowed only for `localhost`, `127.0.0.1`, and the emulator (`10.0.2.2`) via [`app/src/main/res/xml/network_security_config.xml`](../app/src/main/res/xml/network_security_config.xml). Prefer `wss://` on Tailscale/LAN.
- **Auth token** — required. The app will not connect without it.

Then implement or run an adapter: [protocol](protocol.md) and [harnesses](harnesses/README.md).

Sessions will not start unless the glasses HFP microphone is routed, unless you enable **Phone mic (debug)** for desk testing.
