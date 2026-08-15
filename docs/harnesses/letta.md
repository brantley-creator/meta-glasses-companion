# Letta App Server

**Verdict:** community recipe. Letta’s `/ws` is a runtime-control WebSocket, not 16 kHz PCM ingress.

Keep the Android protocol unchanged. A sidecar should own speech (STT/TTS) and call the Letta Agent SDK or App Server for turns. Use local-backend mode if you need fully self-hosted agent state; otherwise state may be cloud-hosted.

Do not promise native continuous conversational semantics until someone publishes an end-to-end barge-in test against this app.
