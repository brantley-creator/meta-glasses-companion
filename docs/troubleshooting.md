# Troubleshooting

## `Could not resolve com.meta.wearable:mwdat-core:0.4.0`

The Meta Android SDK is on GitHub Packages. Set `GITHUB_TOKEN` (classic PAT, `read:packages`) in the environment or `android/local.properties` as `github_token=...`, then `npx expo prebuild --clean`.

## Expo Go / “native module not available”

Expected. Use a dev client or release APK. See [getting started](getting-started.md).

## Glasses connected in Bluetooth but camera fails

Voice uses HFP; camera uses DAT registration. Open **Settings → Register with Meta AI**, confirm Developer Mode, and that **your** App ID was present at prebuild. Only one third-party DAT app can be registered in Developer Mode.

## No glasses mic / replies play on the phone speaker

HFP/SCO did not win the audio route. Disconnect other Bluetooth headsets. The app falls back to the phone mic if SCO times out. HFP is 8 kHz and suppresses other talkers — that is beamforming, not a broken mic.

## `CLEARTEXT communication not permitted`

You are using `ws://` to a host that is not in [`plugins/withCleartextTraffic.js`](../plugins/withCleartextTraffic.js). Add that host or switch to `wss://`, then prebuild again.

## Session button does nothing / immediately errors

URL and auth token must both be set. The client fail-closes without them.

## Duplicate class / Gradle Meta AAR vs React Native

The `withDuplicateClassFix` plugin strips overlapping `com.facebook.jni` / SoLoader classes from Meta AARs. If you change Gradle by hand, keep that task. `minSdkVersion` must stay 31.

## DAT 0.9 samples do not compile

This repo is on **0.4.0**. `startStreamSession` exists here; 0.9 uses `createSession` + `addCamera`. Do not mix them. See [AGENTS.md](../AGENTS.md).
