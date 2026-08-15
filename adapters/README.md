# Glasses protocol sidecar

The Android app does **not** speak OpenClaw, Hermes, or any other harness’s native protocol. It speaks one JSON WebSocket contract ([protocol.md](../docs/protocol.md)). This folder is a small **sidecar** that:

1. Authenticates the phone (`Authorization: Bearer`).
2. Turns 16 kHz PCM into text (STT).
3. Calls **your** agent over an OpenAI-compatible HTTP API.
4. Speaks the reply (TTS) as 16 kHz PCM the phone already knows how to play.

```
Meta glasses --HFP--> Android app --glasses WS--> this sidecar --HTTP /v1--> OpenClaw / Hermes / anything
```

Keep harness tokens on the machine that runs the sidecar. The phone only needs the sidecar URL and `GLASSES_ADAPTER_TOKEN`.

**Preferred:** give your harness the copy-paste prompt in [docs/harnesses/setup-prompt.md](../docs/harnesses/setup-prompt.md). It should write `adapters/.env`, start this process, and print the two Settings fields.

## Quick start (manual)

```bash
cd adapters
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
# edit .env — at least GLASSES_ADAPTER_TOKEN, STT_API_KEY, TTS_API_KEY, HARNESS_*
python -m glasses_adapter
```

In the app **Settings**:

- WebSocket URL: `ws://<this-machine-tailscale-ip>:7443` (debug APK) or `wss://…`
- Auth token: the same `GLASSES_ADAPTER_TOKEN`

Do **not** point the app at OpenClaw `:18789` or Hermes’s API port. Those are HTTP/RPC, not this protocol.

## Harness kinds (`HARNESS_KIND`)

| Value | What it calls |
|---|---|
| `openclaw` / `hermes` / `openai` | `POST {HARNESS_BASE_URL}/chat/completions` |
| `echo` | Speaks the STT transcript back (no agent). Use this to test glasses audio first. |

OpenClaw: leave the gateway on loopback and set `HARNESS_BASE_URL=http://127.0.0.1:18789/v1` with the gateway token as `HARNESS_API_KEY`.  
Hermes: point at the Hermes API server `/v1` and `API_SERVER_KEY`.  
Custom: any OpenAI-compatible server.

STT/TTS default to OpenAI’s `/v1/audio/transcriptions` and `/v1/audio/speech`. Point `STT_BASE_URL` / `TTS_BASE_URL` at a local Whisper/TTS server if you want to stay off OpenAI.

## Security

- Require a long random `GLASSES_ADAPTER_TOKEN`. Reject connections without it (this server does).
- Default bind is `127.0.0.1`. On Tailscale you can bind `0.0.0.0` **on a tailnet-only host**, or use Tailscale Serve for `wss://`.
- Do not log Authorization headers or base64 audio. This process does not.
- Camera `command` values are not sent automatically. If you add that later, treat it as full glasses vision.

See [docs/harnesses](../docs/harnesses/README.md) for OpenClaw, Hermes, Pipecat, and custom notes.
