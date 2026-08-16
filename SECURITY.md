# Security policy

This project is provided **as is**. Operators are solely responsible for securing the sidecar (token, bind address, private network). Maintainers are not liable for breaches that follow from an open or misconfigured adapter. See [docs/security.md](docs/security.md) and the [MIT License](LICENSE).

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

- Never commit `.env`, `local.properties`, keystores, or real agent tokens / Meta client tokens.
- Default WebSocket URL and token must stay empty.
- Do not add `?token=` query-string auth. Use `Authorization: Bearer` only.
