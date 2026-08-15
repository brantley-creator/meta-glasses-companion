# Hermes

**Verdict:** community recipe. Confirm you mean an **agent harness** named Hermes (the same community as OpenClaw), not [Nous-Hermes LLM weights](https://huggingface.co/NousResearch).

This companion will not speak a Hermes-native RPC. Use the same pattern as OpenClaw:

1. Run Hermes (or its gateway) on your machine/VM.
2. Run a small WebSocket server that implements [the glasses protocol](../protocol.md).
3. STT → Hermes chat/tools → TTS → PCM back to the phone.
4. Auth token required; Tailscale or `wss://`; no public unauthenticated bind.

If Hermes already exposes streaming PCM over WebSocket, map its schema onto `session_start` / `audio_chunk` / `turn_end` in the sidecar rather than forking this Android app.

If you maintain a known-good Hermes adapter, open a PR against this page with official doc URLs and a placeholder config (no secrets).
