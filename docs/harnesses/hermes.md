# Hermes Agent

**Verdict:** first-class via the [in-repo sidecar](../../adapters/README.md). This is the [Hermes agent harness](https://hermes-agent.nousresearch.com/), not [Nous-Hermes LLM weights](https://huggingface.co/NousResearch).

Hermes owns voice in its own CLI / Discord paths. The documented integration surface for other clients is an **OpenAI-compatible HTTP API** (SSE), not raw PCM WebSocket. Do not teach the Android app Hermes’s native protocol.

Official docs: [API server](https://hermes-agent.nousresearch.com/docs/user-guide/features/api-server), [Voice mode](https://hermes-agent.nousresearch.com/docs/user-guide/features/voice-mode). Recheck ports; they can change.

## Recommended shape

Fastest: paste [setup-prompt.md](setup-prompt.md) into Hermes on this machine. Otherwise:

1. Run Hermes with its API server on **loopback**. It requires `API_SERVER_KEY`.
2. Run the sidecar on the same host.
3. Phone → sidecar glasses protocol; sidecar → `POST {HERMES}/v1/chat/completions`.

```
HARNESS_KIND=hermes
HARNESS_BASE_URL=http://127.0.0.1:8642/v1
HARNESS_API_KEY=<Hermes API_SERVER_KEY>
GLASSES_ADAPTER_TOKEN=<different phone token>
```

Confirm the API port against current Hermes docs if `8642` is wrong on your build.

Never make the Hermes API phone-facing. It is full operator access to that agent.

## Limitations

- Hermes voice-mode barge-in / Discord audio is **not** reused. The sidecar owns VAD, STT, and TTS so the phone protocol stays stable.
- Images: if you later send `capture_photo`, the sidecar can attach a JPEG data URL on the next chat turn (OpenAI-style `image_url`). Hermes must actually accept multimodal content for that to work.
