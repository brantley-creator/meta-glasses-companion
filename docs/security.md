# Security for operators

This app is a **remote mic (and optionally camera)** for whatever is on the other end of the WebSocket. Configure the backend as if it could hear and see everything the glasses can.

**You run this at your own risk.** You are solely responsible for authenticating and isolating the sidecar. The authors and contributors are not liable for security breaches, unauthorized access, or leaked glasses audio/video if the sidecar is bound too widely, the token is weak or shared, or the socket is otherwise left open. See the [MIT License](../LICENSE).

## Must do

1. **Require a token** on the adapter. The Android client refuses to connect with an empty URL or token, but a misconfigured server that accepts anonymous sockets is still your incident.
2. **Do not bind the harness to the public internet.** The phone should only reach the glasses-protocol sidecar. Keep OpenClaw/Hermes on loopback; put the sidecar on Tailscale or `wss://`.
3. **Never bake a live token into the APK.** Enter the sidecar URL + token on the Settings screen. Harness API keys stay on the adapter host. Settings are stored in DataStore, not compiled in.
4. **Use your own Meta App ID.** Sharing one developer project means other people’s glasses traffic and quota sit on your Meta account.
5. Treat inbound `command` (`capture_photo`, `start_video`) as **privileged**. Anyone who authenticates to the socket can request camera frames.

## Transport

- Auth header only: `Authorization: Bearer`. Tokens are not placed on the query string.
- Tokens and transcripts are stored in DataStore (not the Android Keystore). Device backups may include them. Uninstall or clear storage if you hand the phone to someone else.
- Cleartext `ws://` on **debug** builds is allowed (Tailscale IPs). Release builds only allow `localhost` / `127.0.0.1` / `10.0.2.2` in [`network_security_config.xml`](../app/src/main/res/xml/network_security_config.xml). Prefer `wss://` (Tailscale Serve) whenever there is a non-loopback hop.

## What a stolen or cloned APK cannot do by default

The public tree has **empty** WebSocket defaults. A sideloaded build does not phone home to a maintainer agent. It does nothing until you type a URL and token.
