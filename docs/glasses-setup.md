# Glasses setup

Requirements below match Meta Wearables DAT **0.9.0** public docs (August 2026). This app builds against DAT 0.9.0.

| Component | Expect |
|---|---|
| Android phone | API 31+ (app `minSdk`) |
| Meta AI app | **V282+** |
| Ray-Ban Meta / “Meta glasses” | Firmware **V126+** |
| Oakley Meta HSTN / Vanguard | Firmware **V126+** |
| Meta Ray-Ban Display | Firmware **V125+** (display APIs are **not** used by this app) |

## Developer Mode

1. Open **Meta AI** on the phone.
2. **Settings → App Info**.
3. Tap the **app version number five times**.
4. Enable **Developer Mode**.

In Developer Mode only **one** third-party DAT app can stay registered. Registering another unregisters the previous one.

## Two different connections

### 1. Bluetooth HFP — voice (this is enough to talk)

Pair the glasses in Android Bluetooth settings as a headset. The OS routes mic/speakers through **Hands-Free Profile**:

| Profile | Role here |
|---|---|
| **HFP** | Bidirectional, typically **8 kHz mono**. Used to capture your voice and play replies. Quality drops vs music. Beamforming favors the **wearer** and suppresses nearby voices — that is expected. |
| **A2DP** | High-quality playback only. **Mutually exclusive** with HFP. |

DAT does **not** stream glasses microphone samples. This app uses Android `AudioRecord` + `AudioManager.setCommunicationDevice()` on the glasses SCO device. Glasses audio is upsampled to 16 kHz before it is sent on the WebSocket.

The app **fails closed** if that SCO route is not verified. It will not open the agent WebSocket, and the Voice tab shows **Not routed**. Enable **Phone mic (debug)** in Settings only for desk testing without glasses.

Pairing path in the app: **Settings → Bluetooth settings**.

**Loopback test:** on the Voice tab, tap **Loopback test** (no sidecar needed). Speak. Your own voice should play in the glasses. That proves this app’s HFP capture and playback before you connect an agent.

After you start an agent session, a **Listening on glasses** notification stays up. You can lock the phone. Hold the in-app stop button, or tap **End** on the notification. Camera/DAT is not kept alive in the background.

Voice works in **Bluetooth-only mode** even if Meta SDK registration fails (no App ID, or `Wearables.initialize` errors). Camera commands will return a failure transcript.

### 2. DAT registration — camera / photos

Registration links **this** Android package to Meta AI. Wearable **camera permission** is a second step inside Meta AI (temporary or persistent). `RECORD_AUDIO` is not a substitute.

In the app:

1. **Settings → Register with Meta AI**
2. **Settings → Request glasses camera permission**

Then:

- You need your own Wearables Developer Center **App ID** and **client token** at build time (`MWDAT_APPLICATION_ID` / `MWDAT_CLIENT_TOKEN` in `local.properties` or the environment).
- If you are not registered or camera permission is denied, photo/video commands from the agent fail closed.

## Package identity

This public app uses `com.smartglasses.companion`. It will **not** upgrade over an older `com.jarvisglasses.app` install — uninstall the old build first if you had a private fork.

## Next: connect your agent

After HFP works, give your harness the [setup prompt](harnesses/setup-prompt.md) and paste the URL + token it prints into Settings. That URL is the sidecar, not your agent’s own listen port.
