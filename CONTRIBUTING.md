# Contributing

Thanks for helping make glasses + self-hosted agents easier.

## Before you change native DAT code

Read [AGENTS.md](AGENTS.md). This repo pins **DAT 0.9.0**. Do not reintroduce 0.4 APIs (`startStreamSession`). Voice/HFP does not use camera APIs.

## Development

```bash
cp local.properties.example local.properties
# set sdk.dir and github_token
./gradlew assembleDebug
```

Open the repo in Android Studio (JDK 17).

## Pull requests

- Keep the on-wire protocol stable (`session_start`, `audio_chunk`, `turn_end`, …) unless you are versioning it on purpose.
- New harnesses belong in `adapters/` (shared media core + a connector) or `docs/harnesses/`, not as extra client protocols in the APK. Human setup should stay on [docs/harnesses/setup-prompt.md](docs/harnesses/setup-prompt.md).
- Do not add Replit, Express landing pages, or a bundled agent backend.
- Android-first. iOS belongs in a dedicated follow-up.
- `./gradlew assembleDebug` should succeed when `GITHUB_TOKEN` / `github_token` is present.

## Issue types

Use the GitHub templates: bug, harness adapter, or Meta SDK build failure.
