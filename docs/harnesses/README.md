# Harness adapters

The Android app speaks **one** glasses WebSocket protocol ([protocol.md](../protocol.md)). It does **not** implement OpenClaw’s gateway handshake, Hermes RPC, Pipecat transports, or any other harness-native API.

```
Meta glasses --HFP--> Android companion --glasses protocol WS--> sidecar --harness API--> your agent
```

Put STT/TTS, turn control, and protocol mapping in the sidecar. The harness keeps tools, memory, and its own auth. The phone only stores the sidecar URL and a bearer token.

This repo ships a runnable sidecar in [`adapters/`](../../adapters/README.md). **Preferred setup:** paste [setup-prompt.md](setup-prompt.md) into your harness and let it print the URL + token for the Android app. Use the sidecar README only if you want to configure `.env` by hand.

| Harness | Native live PCM on this protocol? | How to connect | Status |
|---|---|---|---|
| **OpenClaw** | No. Gateway WS is `connect` / `hello-ok` on `:18789`. | Sidecar → OpenClaw OpenAI-compatible HTTP API (loopback). | [First-class](openclaw.md) |
| **Hermes Agent** | No. Voice stays inside Hermes; HTTP API is OpenAI-compatible. | Sidecar → Hermes `/v1/chat/completions`. | [First-class](hermes.md) |
| **Any OpenAI-compatible HTTP API** | No. | Same sidecar, `HARNESS_KIND=openai`. | [First-class](generic.md) |
| **Pipecat** | Not this schema, but it has WebSocket transports. | Implement the glasses protocol as a Pipecat transport, or run this sidecar in front. | [First-class](pipecat.md) |
| **Custom WebSocket server** | Yes, if you speak [protocol.md](../protocol.md). | Skip the Python sidecar. | [First-class](generic.md) |
| **Letta App Server** | No (`/ws` is runtime control, not PCM). | Community recipe. | [letta.md](letta.md) |
| **LiveKit Agents** | No (WebRTC rooms). | Community recipe. | [livekit.md](livekit.md) |
| **NanoClaw** | No documented realtime PCM path. | Not a fit for low-latency glasses voice. | — |

## What to type in the Android app

Settings fields are **sidecar** coordinates, never the harness’s native port.

| Field | Example | Not this |
|---|---|---|
| WebSocket URL | `ws://100.x.x.x:7443` or `wss://adapter.your-tailnet.ts.net` | `ws://127.0.0.1:18789` (OpenClaw gateway) |
| Auth token | `GLASSES_ADAPTER_TOKEN` | OpenClaw gateway token / Hermes `API_SERVER_KEY` |

The debug APK allows cleartext `ws://` so Tailscale IPs work. Prefer `wss://` (Tailscale Serve) whenever there is a non-loopback hop.

## Security envelope

- The sidecar is the only thing the phone can reach. Require Bearer auth; reject missing tokens before audio.
- Keep the harness on loopback. Give the sidecar—not the phone—the harness key.
- Do not put tokens on the query string. Do not log Authorization headers or base64 media.
- Inbound `command` (`capture_photo`, `start_video`) is glasses camera access. The bundled sidecar does not send those unless you add that yourself.
