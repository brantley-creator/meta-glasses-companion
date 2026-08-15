# Security policy

## Reporting a vulnerability

Do **not** file secrets, tokens, or exploit details in a public GitHub issue.

Email the maintainer through GitHub, or open a **private** security advisory on this repository if that is enabled.

Include:

- Affected version / commit
- What an attacker would need (physical phone, Tailscale access, stolen APK, etc.)
- Whether glasses camera/mic could be reached

## What this project will not do

- We will not accept reports that require publishing someone else’s OpenClaw/Hermes token or Meta App credentials.
- We will not ship a prebuilt APK signed with a maintainer keystore. Build your own.

## Hard rules for contributors

- Never commit `.env`, `local.properties`, keystores, or real `EXPO_PUBLIC_AUTH_TOKEN` / Meta client tokens.
- Default WebSocket URL and token must stay empty.
- Do not add `?token=` query-string auth. Use `Authorization: Bearer` only.
