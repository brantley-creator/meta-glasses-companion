# LiveKit Agents

**Verdict:** community recipe. LiveKit’s primary client media path is **WebRTC** into a room, not this app’s JSON PCM WebSocket.

A bridge would subscribe as a room participant (or inject into the agent audio pipeline) from a sidecar that still speaks [protocol.md](../protocol.md) to the phone. Give the sidecar—not the phone—room-token authority, and run LiveKit privately.

This is a larger project than the OpenAI-compatible HTTP sidecar. Use it when you already standardized on LiveKit rooms.
