# Getting started (Android)

You need a **physical Android phone** (API 31+) and, for glasses audio, **physical Meta glasses**. Emulators cannot exercise Bluetooth HFP.

**Expo Go cannot run this app.** It depends on `expo-meta-wearables` and a patched native module.

## Prerequisites

| Requirement | Notes |
|---|---|
| Node.js 20+ | `nvm install 20` |
| Android Studio / SDK | For local Gradle builds |
| GitHub PAT (classic) | Scope `read:packages` — Meta DAT AARs are on GitHub Packages |
| Meta AI app | **V282+** on the phone ([glasses setup](glasses-setup.md)) |
| Wearables Developer Center project | Optional for voice; required for camera |

Each person uses **their own** Meta App ID and client token. Do not copy a maintainer’s credentials.

## 1. Clone and install

```bash
git clone https://github.com/brantley-creator/meta-glasses-companion.git
cd meta-glasses-companion
cp .env.example .env
# Put GITHUB_TOKEN in .env or your shell. Do not commit it.
npm install
```

`postinstall` runs `patch-package` and copies [`scripts/meta-wearables-files/`](../scripts/meta-wearables-files/) into `node_modules/expo-meta-wearables`.

## 2. Meta credentials (camera only)

For Bluetooth-only voice you can leave:

```
EXPO_PUBLIC_META_APP_ID=0
EXPO_PUBLIC_META_CLIENT_TOKEN=
```

For camera, create a project at [wearables.developer.meta.com](https://wearables.developer.meta.com/) and set `EXPO_PUBLIC_META_APP_ID` / `EXPO_PUBLIC_META_CLIENT_TOKEN` before prebuild.

## 3. Local APK

```bash
export GITHUB_TOKEN=ghp_your_read_packages_token
npx expo prebuild --clean
cd android
./gradlew assembleRelease
```

Install `android/app/build/outputs/apk/release/app-release.apk` with `adb install` (enable Unknown sources).

If Gradle cannot resolve `com.meta.wearable:mwdat-core`, the GitHub token is missing or lacks `read:packages`. See [troubleshooting](troubleshooting.md).

### local.properties (optional)

After prebuild you may add (file is gitignored):

```
github_token=ghp_...
```

The config plugin also reads `GITHUB_TOKEN` / `GITHUB_USERNAME`.

## 4. EAS Build

```bash
npx eas login
npx eas init    # creates YOUR Expo project — do not reuse someone else’s projectId
npx eas secret:create --name GITHUB_TOKEN --value ghp_...
npx eas build --platform android --profile preview
```

[`eas.json`](../eas.json) already builds an APK for `preview` / `production`.

## 5. Configure the agent connection

Open the app → **Settings**:

- **Agent WebSocket URL** — `wss://…` preferred. `ws://` only on Tailscale/LAN (you may need to allowlist that host in [`plugins/withCleartextTraffic.js`](../plugins/withCleartextTraffic.js) and re-prebuild).
- **Auth token** — required. The app will not connect without it.

Then implement or run an adapter: [protocol](protocol.md) and [harnesses](harnesses/README.md).

## Dev client (JS iteration)

After a native build is on the device:

```bash
npx expo start --dev-client
```
