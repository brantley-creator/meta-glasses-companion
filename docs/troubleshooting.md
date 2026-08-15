# Troubleshooting

## `Could not resolve com.meta.wearable:mwdat-core:0.9.0`

The Meta Android SDK is on GitHub Packages. Set `GITHUB_TOKEN` (classic PAT, `read:packages`) in the environment or `local.properties` as `github_token=...`, then Gradle sync / `./gradlew assembleDebug`.

## Glasses microphone not routed

Sessions fail closed unless Android’s communication device is a Bluetooth SCO headset that looks like Meta / Ray-Ban glasses (or the only SCO device). Disconnect other Bluetooth headsets. Enable **Settings → Phone mic (debug)** only for desk testing without glasses.

HFP is 8 kHz and suppresses other talkers — that is beamforming, not a broken mic. Replies play on the same SCO route (glasses speakers), not the phone earpiece.

## Glasses connected in Bluetooth but camera fails

Voice uses HFP; camera uses DAT registration. Open **Settings → Register with Meta AI**, then **Request glasses camera permission**. Confirm Developer Mode, and that **your** App ID was present at build time (`MWDAT_APPLICATION_ID`). Only one third-party DAT app can be registered in Developer Mode.

If the session is `PAUSED`, the app stops expecting frames and does not force a restart.

## `CLEARTEXT communication not permitted`

You are using `ws://` to a host that is not in [`network_security_config.xml`](../app/src/main/res/xml/network_security_config.xml) (`localhost`, `127.0.0.1`, `10.0.2.2`). Add that host or switch to `wss://`.

## Session button does nothing / immediately errors

URL and auth token must both be set. The client fail-closes without them. If the glasses mic is not routed, the UI shows **Glasses microphone not routed.**

## DAT 0.4 samples do not compile

This repo is on **0.9.0**. `Wearables.startStreamSession` was removed. Camera is `createSession` + wait `STARTED` + `addCamera`. Do not mix 0.4 symbols. See [AGENTS.md](../AGENTS.md).
