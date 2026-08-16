# Notes for coding agents

This is an **Android DAT** companion (phone-as-bridge). It is not a Meta Ray-Ban Display Web App and does not use native `MWDATDisplay`.

## Pin the SDK

Installed version: **DAT 0.9.0** via `mwdat-core` and `mwdat-camera` in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). GitHub Packages: `https://maven.pkg.github.com/facebook/meta-wearables-dat-android`. Auth is `GITHUB_TOKEN` or `local.properties` `github_token`.

Camera is `Wearables.createSession` → wait for `STARTED` → `addCamera()` / `Camera.stream`. Do not use 0.4 symbols (`Wearables.startStreamSession`, `StreamSession`). Do not restart a `PAUSED` session.

## Live docs (before changing DAT code)

1. Query `https://mcp.developer.meta.com/wearables` with `search_dat_docs` (Markdown).
2. Cross-check `https://wearables.developer.meta.com/llms.txt` (or `?full=true`).
3. Resolve symbols against the **0.9** Android API reference, not older pages.

Cursor MCP snippet:

```json
{
  "mcpServers": {
    "wearables": {
      "type": "http",
      "url": "https://mcp.developer.meta.com/wearables"
    }
  }
}
```

## Audio vs camera

DAT does not provide glasses microphone samples. Voice is Android Bluetooth **HFP** (`AudioRouter` + `setCommunicationDevice` + `AudioRecord`). Wearable **camera** permission is a separate Meta AI grant via `Wearables.RequestPermissionContract()`. `RECORD_AUDIO` is not a substitute.

Sessions **fail closed** unless the glasses SCO device is the active communication device. The Settings **Phone mic (debug)** toggle is the only bypass.

The Voice tab **Loopback test** routes HFP and plays captured PCM back on the glasses speakers. It does not open a WebSocket. Use it to verify mic/speakers before a harness.

Agent sessions run in a **microphone foreground service** (`SessionService`) so they survive Home / lock screen. Do not tear the socket or `AudioRecord` down in `ViewModel.onCleared`. Camera stays gated and may `PAUSE` in the background — do not force-restart a `PAUSED` DAT session.

Keep Bluetooth-only fallback: if `Wearables.initialize` fails, voice must still work. Camera stays gated.

## Harness setup (for humans, not DAT)

If you are helping someone connect OpenClaw, Hermes, or another agent: do **not** point the phone at the harness’s native listen port. Give them [docs/harnesses/setup-prompt.md](docs/harnesses/setup-prompt.md), or follow that prompt yourself on the machine that already runs the harness. Print only the sidecar WebSocket URL and `GLASSES_ADAPTER_TOKEN` for Settings.

## Credentials

Meta App ID / client token come from `local.properties` or env `MWDAT_APPLICATION_ID` / `MWDAT_CLIENT_TOKEN` (default App ID `0` for voice-only). Manifest meta-data keys: `com.meta.wearable.mwdat.APPLICATION_ID` and `CLIENT_TOKEN`. Never commit real values.
