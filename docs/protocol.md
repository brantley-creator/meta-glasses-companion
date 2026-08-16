# WebSocket protocol

This is the public API of the Android app. Adapters for OpenClaw, Hermes, or anything else should speak **this** protocol. The app does **not** speak OpenClaw’s native gateway handshake (port `18789`, `connect` / `hello-ok`). A runnable sidecar lives in [`adapters/`](../adapters/README.md). Humans setting up a harness should start from [setup-prompt.md](harnesses/setup-prompt.md).

Transport: one WebSocket. All frames are JSON text.

Auth: `Authorization: Bearer <token>` header. Token and URL are both **required**. Prefer `wss://`. `ws://` is for Tailscale/LAN only.

On-wire field names (`session_start`, `audio_chunk`, …) are stable even though the UI is no longer branded Jarvis.

## Session flow

1. User taps start (URL + token already set).
2. App connects, then sends `session_start`.
3. App streams `audio_chunk` while listening.
4. Adapter sends `transcript_update` / `turn_start` / `audio_chunk` / `turn_end`.
5. Optional `command` → app may send `image_capture` or `video_frame`.
6. User taps stop → `session_end`, then the socket closes.

The session stays open across turns. Mic send is muted during `thinking` / `responding` / `working` and resumes after playback (barge-in on a new `turn_start`).

## App → adapter

### `session_start`

```json
{
  "type": "session_start",
  "sessionId": "uuid",
  "metadata": {
    "deviceId": "android-v1",
    "audioSource": "phone",
    "traits": { "appVersion": "v1" }
  }
}
```

`audioSource` is `"phone"` or `"glasses"`.

### `audio_chunk`

```json
{
  "type": "audio_chunk",
  "sessionId": "uuid",
  "sequence": 0,
  "encoding": "pcm_16bit",
  "mimeType": "audio/pcm",
  "sampleRate": 16000,
  "payload": "<base64 PCM>"
}
```

PCM is signed 16-bit mono. Glasses capture is 8 kHz upsampled to 16 kHz; phone mic is native 16 kHz. Chunk interval is about 100–500 ms.

### `interrupt`

```json
{ "type": "interrupt", "sessionId": "uuid", "reason": "user_interrupted" }
```

### `session_end`

```json
{ "type": "session_end", "sessionId": "uuid", "reason": "client_closed" }
```

### `image_capture`

```json
{ "type": "image_capture", "sessionId": "uuid", "data": "<base64 JPEG>", "context": "" }
```

### `video_frame`

```json
{ "type": "video_frame", "sessionId": "uuid", "data": "<base64 JPEG>", "frameIndex": 0 }
```

## Adapter → app

### `audio_chunk`

```json
{
  "type": "audio_chunk",
  "sessionId": "uuid",
  "sequence": 0,
  "encoding": "pcm_16bit",
  "payload": "<base64 PCM>"
}
```

Buffered by `sequence` and played when `turn_end` arrives. Playback sample rate is 16 kHz.

### `transcript_update`

```json
{ "type": "transcript_update", "transcript": "live text" }
```

### `turn_start`

```json
{ "type": "turn_start" }
```

Mutes mic send, interrupts in-progress playback (barge-in).

### `turn_end`

```json
{ "type": "turn_end", "transcript": "optional final assistant text" }
```

Starts playback of buffered audio for that turn.

### `interrupt`

```json
{ "type": "interrupt" }
```

Stops playback and resumes listening (ignored while a `task_start` is in flight).

### `command`

```json
{ "type": "command", "action": "capture_photo", "params": { "context": "analyze" } }
```

Known `action` values:

| Action | Effect |
|---|---|
| `capture_photo` | DAT photo if registered; else a failure transcript |
| `start_video` / `stop_video` | JPEG frames over `video_frame` |
| `task_start` / `task_end` | Mute mic while the agent runs a long tool |
| `session_ready` | Logged only |

`params` may also arrive as `payload`.

### `error`

```json
{ "type": "error", "message": "human readable" }
```

Logged on the device. Do not put secrets in `message`. The bundled sidecar also speaks a short line and sends `turn_end`, because `error` alone does not show in the UI.

Do **not** send `task_start` unless you always send a matching `task_end` (success, error, cancel, and socket close). A missed `task_end` leaves the glasses muted for the rest of the session. The bundled sidecar leaves these off.
