# Generic adapter (custom harness)

# Generic adapter (custom harness)

Preferred for OpenAI-compatible HTTP: paste [setup-prompt.md](setup-prompt.md) into the agent on this machine so it prints Settings fields for you.

Two supported ways to plug in “anything”:

1. **OpenAI-compatible HTTP** — run the [bundled sidecar](../../adapters/README.md) with `HARNESS_KIND=openai` and point `HARNESS_BASE_URL` at your server’s `/v1`.
2. **Speak the glasses WebSocket yourself** — implement [protocol.md](../protocol.md) in any language. The phone is the client.

## Phone handshake (if you write your own server)

- Listen on TLS (`wss://`) or a private overlay (`ws://` on Tailscale; debug APK allows cleartext).
- Require `Authorization: Bearer <token>`. Reject missing/invalid tokens **before** any audio.
- First client message is `session_start`.

## Minimal loop

```
on session_start:
  remember sessionId

on audio_chunk:
  decode base64 → PCM s16le mono (16 kHz)
  feed VAD / STT
  when a user utterance ends:
    send transcript_update
    send turn_start
    run your agent
    stream TTS as audio_chunk (sequence 0, 1, 2, …)
    send turn_end { transcript }

on interrupt / session_end:
  cancel TTS and the in-flight harness request
```

Treat `sessionId` as your correlation id. Treat `sequence` as monotonic per direction. Treat `interrupt` as a cancellation boundary. Never send the harness’s device token, pairing data, or provider keys to the phone.

## Commands you may send (optional)

```json
{ "type": "command", "action": "capture_photo", "params": { "context": "analyze" } }
{ "type": "command", "action": "task_start", "params": { "message": "Searching…" } }
{ "type": "command", "action": "task_end" }
```

Do not send camera commands unless you intend to receive JPEG of the wearer’s view. Allowlist `action` values.

## Audio

| Direction | Rate | Format |
|---|---|---|
| Phone → you | 16000 Hz | PCM s16, mono, base64 in `payload` |
| You → phone | 16000 Hz | same; the app plays the buffer on `turn_end` |

## Security checklist

- [ ] Bearer token required; empty token closed
- [ ] Bind loopback or tailnet only
- [ ] `wss://` if the hop leaves the machine
- [ ] Payload / JPEG size limits
- [ ] Session TTL and bounded audio queues
- [ ] No Authorization or base64 media in logs
