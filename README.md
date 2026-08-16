# Meta Glasses Companion

Android companion app that turns **Meta Ray-Ban / Oakley Meta glasses** into a voice (and optional camera) front-end for **your own** AI agent.

The glasses do not run this app. The phone does not speak OpenClaw, Hermes, or any other harness protocol. It speaks one WebSocket contract; a small **sidecar** maps that to whichever harness you run:

```
Meta glasses  --Bluetooth HFP-->  this Android app  --glasses protocol WS-->  sidecar  -->  OpenClaw / Hermes / anything
                  (mic/speakers)                         (photos optional)
```

**Android only** for now. Build in Android Studio or with `./gradlew assembleDebug` and sideload the APK. iOS is a [roadmap item](docs/ios-roadmap.md).

This repo pins **Meta Wearables DAT 0.9.0** (`mwdat-core` + `mwdat-camera`). Voice works over Bluetooth Hands-Free even when the DAT SDK is not registered. Camera uses `Wearables.createSession` → wait for `STARTED` → `addCamera()` / `Camera.stream`. Sessions fail closed unless the glasses HFP microphone is actually routed (or you enable **Phone mic (debug)** in Settings).

## Quick start

1. Pair glasses over Bluetooth (HFP). See [Glasses setup](docs/glasses-setup.md).
2. Build and sideload the APK. See [Getting started](docs/getting-started.md).
3. On the Voice tab, tap **Loopback test** and speak. You should hear your own voice in the glasses. No agent or sidecar is required.
4. Copy the [setup prompt](docs/harnesses/setup-prompt.md) into your harness (OpenClaw, Hermes, or any coding agent). It should start the sidecar and print a WebSocket URL + token.
5. In the app Settings, paste those two values. Do not use port `18789`.

Manual sidecar commands: [adapters/README.md](adapters/README.md) (`./scripts/sidecar start` to keep it running). Protocol: [docs/protocol.md](docs/protocol.md). Per-harness notes: [Harness adapters](docs/harnesses/README.md).

## Security

- Do not use someone else’s Meta App ID or bake a real agent token into the APK. Enter the **sidecar** URL + token in Settings. Harness API keys stay on the machine that runs the adapter.
- Your adapter **must reject missing tokens**. This client cannot protect an open WebSocket.
- After connect, a custom adapter can request photos/video. Treat that socket as full glasses mic + camera access. Details: [docs/security.md](docs/security.md).

## Docs

| Doc | What it covers |
|---|---|
| [Getting started](docs/getting-started.md) | Android Studio, JDK 17, GitHub Packages token, sideload |
| [Glasses setup](docs/glasses-setup.md) | Developer Mode, fail-closed HFP, DAT camera permission |
| [Give this prompt to your harness](docs/harnesses/setup-prompt.md) | Copy-paste prompt that configures the sidecar and prints app Settings fields |
| [Harness adapters](docs/harnesses/README.md) | OpenClaw, Hermes, Pipecat, custom, community recipes |
| [Adapter sidecar](adapters/README.md) | Runnable STT → harness HTTP → TTS bridge (manual) |
| [Security](docs/security.md) | Tokens, Tailscale, remote camera |
| [Troubleshooting](docs/troubleshooting.md) | Builds, SCO/HFP, one DAT app at a time |
| [iOS roadmap](docs/ios-roadmap.md) | Not supported yet |
| [AGENTS.md](AGENTS.md) | Notes for coding agents touching DAT |

## License

[MIT](LICENSE)
