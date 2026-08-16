# Troubleshooting

## `Could not resolve com.meta.wearable:mwdat-core:0.9.0`

The Meta Android SDK is on GitHub Packages. Set `GITHUB_TOKEN` (classic PAT, `read:packages`) in the environment or `local.properties` as `github_token=...`, then Gradle sync / `./gradlew assembleDebug`.

## Session dies after locking the phone

A live session needs the **Listening on glasses** notification (microphone foreground service). Allow notifications for the app. In Settings tap **Allow listening with the screen off**. On Samsung, add the app to **Never sleeping apps** / disable battery optimization. Swiping the app away from Recents should not stop it (`stopWithTask=false`); **End** on the notification will.

## Glasses microphone not routed

Sessions and **Loopback test** fail closed unless Android’s communication device is a Bluetooth SCO headset that looks like Meta / Ray-Ban glasses (or the only SCO device). Disconnect other Bluetooth headsets. Enable **Settings → Phone mic (debug)** only for desk testing without glasses.

HFP is 8 kHz and suppresses other talkers — that is beamforming, not a broken mic. Replies (and loopback) play on the same SCO route (glasses speakers), not the phone earpiece.

To isolate capture from agent TTS: Voice tab → **Loopback test**. Loopback writes raw PCM. Agent replies are base64 `audio_chunk`s played on `turn_end`. If loopback works but a session is silent, filter Logcat with `PcmPlayer|SessionController`. No `audio_chunk` means the socket dropped audio. `Playing turn … pcmBytes=` then silence is HFP/volume.

## Transcript shows but glasses stay silent

Same Logcat filter. Confirm the adapter is sending `audio_chunk` then `turn_end`, and that the glasses HFP route is still up (A2DP music can steal it).

## Glasses connected in Bluetooth but camera fails

Voice uses HFP; camera uses DAT registration. Open **Settings → Register with Meta AI**, then **Request glasses camera permission**. Confirm Developer Mode, and that **your** App ID was present at build time (`MWDAT_APPLICATION_ID`). Only one third-party DAT app can be registered in Developer Mode.

If the session is `PAUSED`, the app stops expecting frames and does not force a restart.

## `CLEARTEXT communication not permitted`

Release builds only allow `ws://` to localhost / emulator. Use the debug APK for Tailscale `ws://100.x.x.x`, or put Tailscale Serve in front and use `wss://`.

## Pointed the app at the harness’s own port and nothing works

The phone must speak the glasses protocol to **this repo’s sidecar** (default **7443**), not OpenClaw’s gateway, Hermes’s API port, or any other harness listen port. Give your harness the [setup prompt](harnesses/setup-prompt.md) and paste the two fields it prints. OpenClaw users: the sidecar calls OpenClaw over loopback HTTP; that is not the URL that goes in Settings. See [openclaw.md](harnesses/openclaw.md).

## Session drops mid-conversation (`sent ping but didn't receive pong`)

The phone closed the WebSocket because the sidecar stopped answering pings. Typical causes: the laptop slept, Tailscale stalled, or the sidecar process died when the editor closed.

On the sidecar host: `cd adapters && ./scripts/sidecar start` (macOS uses `caffeinate` so idle sleep does not take Tailscale down). Leave a MacBook lid open; closing it still sleeps the machine. Check `./scripts/sidecar status` and `./scripts/sidecar logs`.

A long agent turn should not block pings — the sidecar runs STT/harness/TTS off the receive loop. If it still drops only during huge tool runs, the host or tailnet is the problem, not VAD.

## Session button does nothing / immediately errors

URL and auth token must both be set. The client fail-closes without them. If the glasses mic is not routed, the UI shows **Glasses microphone not routed.**

## DAT 0.4 samples do not compile

This repo is on **0.9.0**. `Wearables.startStreamSession` was removed. Camera is `createSession` + wait `STARTED` + `addCamera`. Do not mix 0.4 symbols. See [AGENTS.md](../AGENTS.md).
