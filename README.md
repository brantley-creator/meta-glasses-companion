# Meta Glasses Companion

Android companion app that turns **Meta Ray-Ban / Oakley Meta glasses** into a voice (and optional camera) front-end for **your own** AI agent — OpenClaw, Hermes, or any harness that speaks a small WebSocket protocol.

The glasses do not run this app. Your phone is the bridge:

```
Meta glasses  --Bluetooth HFP-->  this Android app  --WebSocket PCM-->  your agent adapter
                  (mic/speakers)                         (photos optional)
```

**Android only** for now. Build in Android Studio or with `./gradlew assembleDebug` and sideload the APK. iOS is a [roadmap item](docs/ios-roadmap.md).

This repo pins **Meta Wearables DAT 0.9.0** (`mwdat-core` + `mwdat-camera`). Voice works over Bluetooth Hands-Free even when the DAT SDK is not registered. Camera uses `Wearables.createSession` → wait for `STARTED` → `addCamera()` / `Camera.stream`. Sessions fail closed unless the glasses HFP microphone is actually routed (or you enable **Phone mic (debug)** in Settings).

## Quick start

1. Pair glasses over Bluetooth (HFP). See [Glasses setup](docs/glasses-setup.md).
2. Build and sideload the APK. See [Getting started](docs/getting-started.md).
3. In Settings, set your **WebSocket URL** and **auth token**. Sessions refuse to start without both.
4. Point that URL at a small adapter that speaks [the protocol](docs/protocol.md). OpenClaw and Hermes notes: [Harness adapters](docs/harnesses/README.md).

## Security

- Do not use someone else’s Meta App ID or bake a real agent token into the APK. Enter URL + token in Settings.
- Your adapter/gateway **must reject missing tokens**. This client cannot protect an open WebSocket.
- After connect, the backend can request photos/video. Treat the WebSocket as full glasses mic + camera access. Details: [docs/security.md](docs/security.md).

## Docs

| Doc | What it covers |
|---|---|
| [Getting started](docs/getting-started.md) | Android Studio, JDK 17, GitHub Packages token, sideload |
| [Glasses setup](docs/glasses-setup.md) | Developer Mode, fail-closed HFP, DAT camera permission |
| [Protocol](docs/protocol.md) | JSON WebSocket messages (source of truth) |
| [Harness adapters](docs/harnesses/README.md) | OpenClaw, Hermes, generic sidecar |
| [Security](docs/security.md) | Tokens, Tailscale, remote camera |
| [Troubleshooting](docs/troubleshooting.md) | Builds, SCO/HFP, one DAT app at a time |
| [iOS roadmap](docs/ios-roadmap.md) | Not supported yet |
| [AGENTS.md](AGENTS.md) | Notes for coding agents touching DAT |

## License

[MIT](LICENSE)
