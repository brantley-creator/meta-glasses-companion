# Pipecat

**Verdict:** first-class *as a place to implement the glasses protocol*, not as something the Android app speaks natively.

[Pipecat](https://github.com/pipecat-ai/pipecat) has FastAPI WebSocket and WebSocket server transports plus STT–LLM–TTS pipelines. That is the same job the [Python sidecar](../../adapters/README.md) does with a smaller dependency surface.

## Options

1. **Use the bundled sidecar** and point `HARNESS_BASE_URL` at whatever LLM Pipecat would have called. Fastest path.
2. **Write a Pipecat transport** that accepts this app’s JSON frames (`session_start`, `audio_chunk`, …) and feeds Pipecat’s audio pipeline. Keep credentials on the Pipecat process. Terminate the phone connection on Tailscale / `wss://`.

Do not add a Pipecat-specific client to the APK. If Pipecat’s WebSocket schema differs, adapt on the server.
