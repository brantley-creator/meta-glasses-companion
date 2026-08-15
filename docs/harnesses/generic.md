# Generic adapter

Implement a WebSocket server in any language. The phone is the client.

## Handshake

- Listen on TLS (`wss://`) or a private overlay (`ws://` on Tailscale).
- Require `Authorization: Bearer <token>`. Reject missing/invalid tokens **before** any audio.
- First client message is `session_start` (see [protocol.md](../protocol.md)).

## Minimal loop

```
on session_start:
  remember sessionId, sampleRate from later audio_chunk messages (expect 16000)

on audio_chunk:
  decode base64 → PCM s16le mono
  feed STT
  when a user utterance ends:
    send transcript_update
    send turn_start
    run your agent
    stream TTS as audio_chunk (sequence 0, 1, 2, …)
    send turn_end { transcript }

on interrupt / session_end:
  cancel TTS, close or idle
```

## Commands you may send

```json
{ "type": "command", "action": "capture_photo", "params": { "context": "analyze" } }
{ "type": "command", "action": "task_start", "params": { "message": "Searching…" } }
{ "type": "command", "action": "task_end" }
```

Do not send camera commands unless you intend to receive JPEG of the wearer’s view.

## Audio

| Direction | Rate | Format |
|---|---|---|
| Phone → you | 16000 Hz | PCM s16, mono, base64 in `payload` |
| You → phone | 16000 Hz | same; play happens on `turn_end` |

## Node sketch (illustrative)

```js
import { WebSocketServer } from 'ws';

const TOKEN = process.env.GLASSES_ADAPTER_TOKEN;
const wss = new WebSocketServer({ port: 7443 });

wss.on('connection', (socket, req) => {
  const auth = req.headers.authorization || '';
  if (auth !== `Bearer ${TOKEN}`) {
    socket.close(1008, 'unauthorized');
    return;
  }
  socket.on('message', (raw) => {
    const msg = JSON.parse(raw.toString());
    // handle session_start, audio_chunk, ...
  });
});
```

Fill in STT/TTS yourself. This is not a complete server.
