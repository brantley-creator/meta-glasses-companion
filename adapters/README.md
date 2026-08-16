# Glasses protocol sidecar

The Android app does **not** speak OpenClaw, Hermes, or any other harness’s native protocol. It speaks one JSON WebSocket contract ([protocol.md](../docs/protocol.md)). This folder is a small **sidecar** that:

1. Authenticates the phone (`Authorization: Bearer`).
2. Turns 16 kHz PCM into text (STT) after a hesitation window, not on the first pause.
3. Calls **your** agent over an OpenAI-compatible HTTP API (async, so WebSocket pings still get pongs).
4. Speaks the reply (TTS) as 16 kHz PCM the phone already knows how to play.

```
Meta glasses --HFP--> Android app --glasses WS--> this sidecar --HTTP /v1--> OpenClaw / Hermes / anything
```

Keep harness tokens on the machine that runs the sidecar. The phone only needs the sidecar URL and `GLASSES_ADAPTER_TOKEN`.

If your agent is **not** OpenAI-compatible, copy this folder and replace `harness.py`. Do not point the phone at the agent’s native port.

**Preferred:** give your harness the copy-paste prompt in [docs/harnesses/setup-prompt.md](../docs/harnesses/setup-prompt.md). It should write `adapters/.env`, start this process, and print the two Settings fields.

## Quick start (manual)

Python 3.11 or 3.12 (`audioop` is gone in 3.13 unless `audioop-lts` installs).

```bash
cd adapters
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
# edit .env — at least GLASSES_ADAPTER_TOKEN, STT_API_KEY, TTS_API_KEY, HARNESS_*
openssl rand -hex 32   # paste into GLASSES_ADAPTER_TOKEN
```

Foreground (fine while you watch logs):

```bash
python -m glasses_adapter
```

Background — survives closing Cursor, and on macOS holds idle sleep so Tailscale and port 7443 stay up:

```bash
./scripts/sidecar start
./scripts/sidecar status
./scripts/sidecar logs
./scripts/sidecar stop
```

Optional on macOS — also start at login:

```bash
./scripts/sidecar install     # launchd KeepAlive + RunAtLoad
./scripts/sidecar uninstall
```

Closing a MacBook lid still sleeps the machine. Leave the lid open (screen off is fine), or use clamshell with power. That is a Mac limit, not the sidecar. If the phone log shows `sent ping but didn't receive pong`, the sidecar host slept or Tailscale stalled — `./scripts/sidecar start` is the usual fix.

In the app **Settings**:

- WebSocket URL: `ws://<this-machine-tailscale-ip>:7443` (debug APK) or `wss://…`
- Auth token: the same `GLASSES_ADAPTER_TOKEN`

Paste the sidecar URL (this process, default port **7443**), not your harness’s own listen port. Do not paste `0.0.0.0` as the phone URL.

## Harness kinds (`HARNESS_KIND`)

| Value | What it calls |
|---|---|
| `openclaw` / `hermes` / `openai` | `POST {HARNESS_BASE_URL}/chat/completions` (timeout 300s) |
| `echo` | Speaks the STT transcript back (no agent). Use this to test glasses audio first. |

OpenClaw: leave the gateway on loopback and set `HARNESS_BASE_URL=http://127.0.0.1:18789/v1` with the gateway token as `HARNESS_API_KEY`.  
Hermes: point at the Hermes API server `/v1` and `API_SERVER_KEY`.  
Custom: any OpenAI-compatible server.

STT/TTS default to OpenAI `gpt-transcribe` and `gpt-4o-mini-tts` (`/v1/audio/transcriptions` and `/v1/audio/speech`). Point `STT_BASE_URL` / `TTS_BASE_URL` at a local Whisper/TTS server if you want to stay off OpenAI. OpenAI PCM is 24 kHz; the sidecar downsamples to 16 kHz before sending to the phone.

## Turn loop

Energy VAD (~450 ms silence) only suggests a pause. An **800 ms hesitation window** (`HESITATION_MS`) must pass with no new speech before STT or the harness run. If the user keeps talking, the timer cancels and audio is appended.

```
on utterance (VAD end + hesitation):
  STT → transcript_update → turn_start
  harness POST {HARNESS_BASE_URL}/chat/completions
  TTS → audio_chunk × N → turn_end
on session_end / socket close / interrupt:
  cancel generation, stop sending audio
```

- `error` frames are log-only on the phone. This sidecar also speaks a short line, then `turn_end`.
- `task_start` / `task_end` are **off** (`SEND_TASK_FRAMES=0`). A missed `task_end` leaves the glasses muted for the rest of the session. The user can still hold-to-end or tap **End** on the notification during a long harness POST.
- Markdown in the agent reply is stripped before TTS (headings, fences, link syntax).
- Camera `command` values are not sent automatically.

## Security

You run this sidecar **at your own risk**. Anyone who can reach an unauthenticated or publicly bound socket can hear (and, if you add camera commands, see) through the glasses. The authors are not liable if you leave it open. MIT License: [../LICENSE](../LICENSE).

- Require a long random `GLASSES_ADAPTER_TOKEN`. Reject connections without it (this server does).
- Default bind is `127.0.0.1`. On Tailscale you can bind `0.0.0.0` **on a tailnet-only host**, or use Tailscale Serve for `wss://`.
- Do not log Authorization headers or base64 audio. This process does not.
- Camera `command` values are not sent automatically. If you add that later, treat it as full glasses vision.

See [docs/harnesses](../docs/harnesses/README.md) for OpenClaw, Hermes, Pipecat, and custom notes.

## Tests

```bash
cd adapters
pip install -r requirements-dev.txt
python -m pytest
```
