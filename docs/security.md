# Security for operators

This app is a **remote mic (and optionally camera)** for whatever is on the other end of the WebSocket. Configure the backend as if it could hear and see everything the glasses can.

## Must do

1. **Require a token** on the adapter. The Android client refuses to connect with an empty URL or token, but a misconfigured server that accepts anonymous sockets is still your incident.
2. **Do not bind the agent to the public internet** without TLS (`wss://`) and auth. Tailscale (or equivalent overlay) is the usual path. OpenClaw’s gateway defaults to loopback for a reason.
3. **Never put a live token in `EXPO_PUBLIC_AUTH_TOKEN`.** Those env vars are compiled into the JS bundle and can be extracted from the APK. Use the Settings screen.
4. **Use your own Meta App ID.** Sharing one developer project means other people’s glasses traffic and quota sit on your Meta account.
5. Treat inbound `command` (`capture_photo`, `start_video`) as **privileged**. Anyone who authenticates to the socket can request camera frames.

## Transport

- Auth header only: `Authorization: Bearer`. Tokens are not placed on the query string.
- Tokens and transcripts are stored in AsyncStorage (not the Android Keystore). Device backups may include them. Uninstall or clear storage if you hand the phone to someone else.
- Cleartext `ws://` is allowed only for `localhost`, `127.0.0.1`, and the emulator (`10.0.2.2`). To use Tailscale `ws://`, add **your** node IP in [`plugins/withCleartextTraffic.js`](../plugins/withCleartextTraffic.js) and re-run `npx expo prebuild --clean`. Prefer `wss://`.

## What a stolen or cloned APK cannot do by default

The public tree has **empty** WebSocket defaults. A sideloaded build does not phone home to a maintainer agent. It does nothing until you type a URL and token.
