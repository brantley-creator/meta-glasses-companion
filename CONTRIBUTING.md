# Contributing

Thanks for helping make glasses + self-hosted agents easier.

## Before you change native DAT code

Read [AGENTS.md](AGENTS.md). This repo pins **DAT 0.4.0**. Do not bump to 0.9.0 in a drive-by PR — the camera API is a breaking rewrite (`startStreamSession` was removed). Voice/HFP does not use those APIs.

## Development

```bash
npm install
npx expo prebuild --clean   # needs GITHUB_TOKEN for Meta Android SDK
npx expo run:android
```

Expo Go will not work.

## Pull requests

- Keep the on-wire protocol stable (`session_start`, `audio_chunk`, `turn_end`, …) unless you are versioning it on purpose.
- Do not add Replit, Express landing pages, or a bundled agent backend.
- Android-first. iOS belongs in a dedicated follow-up.
- Run `npx tsc --noEmit` and `npm run lint` when you can.

## Issue types

Use the GitHub templates: bug, harness adapter, or Meta SDK build failure.
