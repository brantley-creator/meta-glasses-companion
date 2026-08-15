# OpenClaw

**Verdict:** first-class via the [in-repo sidecar](../../adapters/README.md). Do **not** point the glasses app at `ws://…:18789`. That is OpenClaw’s gateway RPC (`connect.challenge` → `connect` → `hello-ok`), not `session_start` / `audio_chunk`.

Official docs (they move): [Gateway protocol](https://docs.openclaw.ai/gateway/protocol), [OpenAI HTTP API](https://docs.openclaw.ai/gateway/openai-http-api), [Tailscale](https://docs.openclaw.ai/gateway/tailscale), [Talk Mode](https://docs.openclaw.ai/nodes/talk).

## Recommended shape

Fastest: paste [setup-prompt.md](setup-prompt.md) into OpenClaw on this machine. Otherwise:

1. OpenClaw gateway stays on **loopback** (`18789`) with its own token.
2. Run [`adapters/`](../../adapters/README.md) on the same machine (or the same tailnet host).
3. Sidecar STT → `POST http://127.0.0.1:18789/v1/chat/completions` → TTS.
4. Phone connects to the **sidecar** (`:7443` by default) with `GLASSES_ADAPTER_TOKEN`.

```
.env (sidecar)
HARNESS_KIND=openclaw
HARNESS_BASE_URL=http://127.0.0.1:18789/v1
HARNESS_API_KEY=<openclaw gateway token>
GLASSES_ADAPTER_TOKEN=<different long random string for the phone>
```

The glasses token and the OpenClaw token must be different. The phone should never hold the gateway secret.

## Why not Talk Mode / gateway WS on the phone

Talk Mode and the gateway WebSocket are operator/device RPC with confirmation gates. Mapping that 1:1 into the APK would couple every OpenClaw protocol change to an Android release and put a privileged gateway token on the device. The sidecar keeps OpenClaw’s confirmation policy on the OpenClaw side.

## Safe remote access

- Leave `gateway.bind` on loopback unless you have a documented reason not to.
- Reach the sidecar over Tailscale (`ws://100.x.x.x:7443` on the debug APK) or Tailscale Serve (`wss://`).
- SSH tunnel is also fine: `ssh -N -L 7443:127.0.0.1:7443 user@host` then `ws://127.0.0.1:7443` (USB debugging / termux not required — the phone still needs a route to that listener).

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

## Camera

Only after DAT registration on the phone. The bundled sidecar does not request photos by default. If you add `command` / `capture_photo`, a stolen sidecar token implies glasses vision — keep the sidecar private.

## If OpenClaw is down

Set `HARNESS_KIND=echo` to verify glasses mic → STT → TTS without any agent. Or point `HARNESS_BASE_URL` at any other OpenAI-compatible server (Hermes, a local llama.cpp server, a cloud API). The phone settings do not change.
