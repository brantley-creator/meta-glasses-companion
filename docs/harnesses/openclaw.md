# OpenClaw

**Verdict:** community recipe — a sidecar that speaks [this app’s protocol](../protocol.md) and drives OpenClaw. Do not point the glasses app at `ws://127.0.0.1:18789`; that is a different protocol.

Official docs: [Gateway](https://docs.openclaw.ai/gateway), [Remote access](https://docs.openclaw.ai/gateway/remote), [Protocol](https://docs.openclaw.ai/gateway/protocol). Recheck these; they move quickly.

## Why a sidecar

OpenClaw’s gateway expects a `connect` handshake, device identity, and RPC methods (`chat.send`, `agent.run`, …). This companion sends `session_start` and base64 PCM. Something in the middle must:

1. Accept the glasses WebSocket (token required).
2. Run STT on inbound PCM (16 kHz mono).
3. Send text into OpenClaw (operator/chat/agent API — not invented here).
4. TTS the reply back as 16 kHz PCM `audio_chunk` + `turn_start` / `turn_end`.
5. Optionally map agent tool results to `command` (`capture_photo`, `task_start`).

## Safe remote access

- Leave the OpenClaw gateway on **loopback** (`18789`) unless you know you need `bind: lan`.
- Put the **glasses adapter** on Tailscale (`ws://100.x.x.x:<adapter-port>`) or behind `wss://`.
- The adapter authenticates the phone with the token you paste in Settings.
- SSH tunnel or Tailscale Serve is the documented way to reach a remote gateway. Do not “just listen on 0.0.0.0”.

Placeholder (not a complete `openclaw.json`):

```json5
{
  "gateway": {
    "port": 18789,
    "bind": "loopback",
    "auth": { "mode": "token", "token": "YOUR_GATEWAY_TOKEN" }
  }
}
```

Never commit that token. The glasses Settings token can be a **different** secret that only the sidecar knows.

## Sample rates and barge-in

- Inbound: 16 kHz PCM from the app (glasses were 8 kHz HFP, already upsampled).
- Outbound TTS: 16 kHz PCM in `audio_chunk`, then `turn_end` so the app plays the buffer.
- Send `turn_start` before TTS so the app mutes the mic (echo / barge-in).

## Camera

Only after DAT registration. If OpenClaw wants vision, the sidecar sends `command` / `capture_photo` and waits for `image_capture`. A compromised OpenClaw token then implies glasses camera access — lock the gateway down.

A first-class in-repo `adapters/openclaw/` example is a follow-up, not required to use the app.
