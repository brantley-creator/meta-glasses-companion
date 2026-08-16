# Give this prompt to your harness

You should not have to hand-configure OpenClaw, Hermes, Tailscale, and STT/TTS unless you want to. Copy the block below into **your** agent (OpenClaw, Hermes, Cursor, etc.). It should set up the glasses sidecar on the machine that already runs the harness, then print two values for the Android app.

You still paste those two values into **Glasses Companion → Settings**. The phone does not speak OpenClaw’s gateway protocol or Hermes RPC.

## Copy everything in this block

```text
You are setting up Meta Glasses Companion on this machine.

Goal: the Android app must connect to a small glasses-protocol sidecar, not to the harness’s native port. After you finish, print exactly two fields the human will paste into the app Settings: WebSocket URL and adapter token.

Read these files in the repo (clone https://github.com/brantley-creator/meta-glasses-companion if needed):
- adapters/README.md
- adapters/.env.example
- docs/protocol.md
- docs/harnesses/README.md

Hard rules:
- Do NOT tell the phone to use OpenClaw gateway port 18789, Hermes’s API port, or any connect/hello-ok WebSocket. Those are different protocols.
- The phone speaks JSON text WebSocket: session_start, audio_chunk (16 kHz PCM16 mono, base64 in payload), interrupt, session_end. Replies: transcript_update, turn_start, audio_chunk, turn_end. Auth is Authorization: Bearer <token> only. No ?token= query string.
- Keep the harness (OpenClaw/Hermes/other) on loopback. The sidecar calls POST {HARNESS_BASE_URL}/chat/completions. Do not await that POST on the WebSocket receive loop.
- GLASSES_ADAPTER_TOKEN must be a new long random secret, different from the harness API key. Never print harness keys, OpenAI keys, or .env contents except the two paste fields.
- Do not invent a URL. If you cannot determine a reachable address, say why and stop.
- Do not claim you created a Meta Developer Center app. Package identity for this APK is com.smartglasses.companion, URL scheme glassescompanion. Developer Mode can use App ID 0 for voice + Register with Meta AI. Camera on a release-signed APK needs their own Wearables project matching that package and signing cert.

Do this:
1. Detect what is running: OpenClaw (typical loopback :18789 /v1), Hermes API server, or another OpenAI-compatible /v1. If none, use HARNESS_KIND=echo so they can test glasses audio.
2. From the repo, set up adapters/: venv, pip install -r requirements.txt, copy .env.example to .env (gitignored).
3. Fill .env:
   - GLASSES_ADAPTER_TOKEN = cryptographically random (e.g. 32+ bytes hex)
   - HARNESS_KIND = openclaw | hermes | openai | echo
   - HARNESS_BASE_URL = loopback /v1 for that harness
   - HARNESS_API_KEY = existing harness key from their config (do not create a new OpenClaw token unless they ask)
   - STT_* and TTS_* from env they already have (OPENAI_API_KEY is fine). Echo still needs STT/TTS. If missing, tell them STT/TTS is required.
   - Leave SEND_TASK_FRAMES=0. Do not send task_start; a missed task_end mutes the glasses for the rest of the session.
4. Network:
   - If Tailscale is up, use `tailscale ip -4` and bind the sidecar so the phone can reach it (tailnet-only). URL like ws://100.x.x.x:7443 for the debug APK, or wss:// if they use Tailscale Serve.
   - If no Tailscale and no TLS hostname, do not guess. Tell them to install Tailscale on phone + this host, or put Serve in front.
   - Default bind in .env.example is 127.0.0.1 which the phone cannot reach. Only change to 0.0.0.0 on a tailnet-only host.
5. Start the sidecar from adapters/ with `./scripts/sidecar start` so it survives closing the editor. On macOS that also runs under caffeinate so idle sleep does not kill Tailscale pings. Confirm it listens (`./scripts/sidecar status`). `python -m glasses_adapter` is fine for a watched foreground run.
6. Finish with this block and nothing else sensitive:

PASTE INTO GLASSES COMPANION → SETTINGS
WebSocket URL: …
Adapter auth token: …
Notes: (Tailscale required / echo mode / STT missing / etc.)
```

## What you do after it answers

1. Sideload the Android app if you have not ([getting started](../getting-started.md)).
2. Pair glasses ([glasses setup](../glasses-setup.md)).
3. Open **Settings**, paste **WebSocket URL** and **Adapter auth token**, tap **Save connection**.
4. Start a session on the Voice tab.

If it printed `echo` mode, glasses audio works but there is no agent yet. Re-run the prompt after STT/TTS keys and the harness HTTP API are available.

## Meta credentials (not in that prompt’s job)

The prompt must not pretend it registered an app with Meta. You create that in [Wearables Developer Center](https://wearables.developer.meta.com/) if you need camera on your own signed build. Voice over Bluetooth does not need it. Details: [glasses-setup.md](../glasses-setup.md).
