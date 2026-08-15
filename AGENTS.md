# Notes for coding agents

This is an **Android DAT** companion (phone-as-bridge). It is not a Meta Ray-Ban Display Web App and does not use native `MWDATDisplay`.

## Pin the SDK

Installed / patched version: **DAT 0.4.0** via `expo-meta-wearables@0.4.0` and [`scripts/meta-wearables-files/build.gradle`](scripts/meta-wearables-files/build.gradle).

Native Kotlin is copied over `node_modules` on `npm install` by [`scripts/patch-meta-wearables.js`](scripts/patch-meta-wearables.js). Edit files under `scripts/meta-wearables-files/`, not only `node_modules`.

DAT **0.9.0** removed `Wearables.startStreamSession`. Camera is `Wearables.createSession` → wait for `STARTED` → `addCamera()` / `Camera.stream`. Do not copy 0.9 symbols into this 0.4 tree. Do not restart a `PAUSED` session if/when 0.9 is adopted.

## Live docs (before changing DAT code)

1. Query `https://mcp.developer.meta.com/wearables` with `search_dat_docs` (Markdown).
2. Cross-check `https://wearables.developer.meta.com/llms.txt` (or `?full=true`).
3. Resolve symbols against the **0.4** Android API reference, not `latest`.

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

DAT does not provide glasses microphone samples. Voice is Android Bluetooth **HFP** (`AudioRecord` + SCO) in the patched native module. Wearable **camera** permission is a separate Meta AI grant. `RECORD_AUDIO` is not a substitute.

Keep Bluetooth-only fallback: if `Wearables.initialize` fails, voice must still work.

## Credentials

Meta App ID / client token come from env (`EXPO_PUBLIC_META_APP_ID`, `EXPO_PUBLIC_META_CLIENT_TOKEN`) at prebuild. Never commit real values. GitHub Packages auth is `GITHUB_TOKEN` / `local.properties` `github_token`.
