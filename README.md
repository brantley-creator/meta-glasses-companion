# Meta Glasses Companion

Turns **Meta Ray-Ban / Oakley Meta glasses** into a voice (and optional camera) front-end for **your own** AI agent. This repo gives you three things:

1. **Android companion app** — the phone is the Bluetooth bridge. Glasses mic/speakers (and optional camera) never talk to your agent directly.
2. **Sidecar in [`adapters/`](adapters/README.md)** — a copyable glasses-protocol server. It does STT, calls your harness over HTTP, and speaks TTS back to the phone.
3. **A [setup prompt](docs/harnesses/setup-prompt.md)** — paste it into OpenClaw, Hermes, Cursor, or any coding agent on the machine that already runs your harness. That agent should install the sidecar and print two Settings fields. You should not have to hand-wire networking.

```
Meta glasses  --Bluetooth HFP-->  this Android app  --glasses protocol WS-->  sidecar  -->  OpenClaw / Hermes / anything
                  (mic/speakers)                         (photos optional)
```

The glasses do not run this app. The phone does not speak OpenClaw, Hermes, or any other harness protocol. You paste a **WebSocket URL** and a **token** into Settings. The harness is responsible for making that URL reachable from the phone (private network, TLS, etc.) without exposing the agent’s native port.

**Android only** for now. There is **no prebuilt APK** in this repo and none on GitHub Releases or the Play Store. You clone, build, and sideload **your own** APK (Android Studio or `./gradlew assembleDebug`). iOS is a [roadmap item](docs/ios-roadmap.md).

This repo pins **Meta Wearables DAT 0.9.0** (`mwdat-core` + `mwdat-camera`). Voice works over Bluetooth Hands-Free even when the DAT SDK is not registered. Camera uses `Wearables.createSession` → wait for `STARTED` → `addCamera()` / `Camera.stream`. Sessions fail closed unless the glasses HFP microphone is actually routed (or you enable **Phone mic (debug)** in Settings).

## Quick start

1. Pair glasses over Bluetooth (HFP). See [Glasses setup](docs/glasses-setup.md).
2. Build and sideload the APK. See [Getting started](docs/getting-started.md).
3. On the Voice tab, tap **Loopback test** and speak. You should hear your own voice in the glasses. No agent or sidecar is required.
4. Copy the [setup prompt](docs/harnesses/setup-prompt.md) into your harness. Paste the two values it prints into app Settings (the sidecar, not your agent’s own listen port).

Skip the prompt only if you want to run the sidecar by hand: [adapters/README.md](adapters/README.md). Protocol: [docs/protocol.md](docs/protocol.md). Per-harness notes: [Harness adapters](docs/harnesses/README.md).

## Security and disclaimer

**Use this at your own risk.** The glasses session is a live microphone (and optionally camera) into whatever answers the sidecar. You are solely responsible for locking that down: a long random token, a private bind / firewall, and never exposing the sidecar on the public internet.

The authors and contributors are **not liable** for unauthorized access, eavesdropping, leaked audio or photos, or any other harm if the sidecar, token, or network is left open or misconfigured. The software is provided **as is** under the [MIT License](LICENSE), without warranty.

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
| [Security](docs/security.md) | Tokens, private network, remote camera |
| [Troubleshooting](docs/troubleshooting.md) | Builds, SCO/HFP, one DAT app at a time |
| [iOS roadmap](docs/ios-roadmap.md) | Not supported yet |
| [AGENTS.md](AGENTS.md) | Notes for coding agents touching DAT |

## License

[MIT](LICENSE)
