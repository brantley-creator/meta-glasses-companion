# Harness adapters

The Android app speaks a **stable glasses WebSocket protocol** ([protocol.md](../protocol.md)). It does **not** implement OpenClaw’s native gateway protocol or any other harness RPC.

Recommended architecture:

```
Glasses companion  --JSON/PCM WS-->  small adapter (STT/TTS + tools)  -->  OpenClaw / Hermes / other
```

Keep one protocol on the phone. Put harness-specific code next to the agent, not in this APK.

| Harness | Voice native to this protocol? | Integration | Notes |
|---|---|---|---|
| Any WebSocket server | Yes, if you implement [generic.md](generic.md) | First-class | You own STT/TTS |
| OpenClaw | No (gateway is `connect` / RPC on `:18789`) | Sidecar / channel | [openclaw.md](openclaw.md) |
| Hermes (agent harness) | Unlikely as PCM WS | Sidecar | [hermes.md](hermes.md) — confirm you mean the agent, not Nous-Hermes weights |

Security: the adapter must require a token, prefer Tailscale or `wss://`, and never expose an unauthenticated gateway on `0.0.0.0`.
