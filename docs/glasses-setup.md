# Glasses setup

Requirements below match Meta Wearables DAT **0.9.0** public docs (August 2026). This app still **builds against DAT 0.4.0** for native camera code; firmware/Meta AI versions on the device should still be current.

| Component | Expect |
|---|---|
| Android phone | API 31+ (app `minSdkVersion`) |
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

DAT does **not** stream glasses microphone samples. This app uses Android `AudioRecord` + Bluetooth SCO. Glasses audio is upsampled to 16 kHz before it is sent on the WebSocket.

Pairing path in the app: **Settings → Meta Smart Glasses** (opens system Bluetooth).

Voice works in **Bluetooth-only mode** even if Meta SDK registration fails (no App ID, or `Wearables.initialize` errors). Camera buttons/commands will no-op.

### 2. DAT registration — camera / photos

Registration links **this** Android package to Meta AI. Wearable **camera permission** is a second step inside Meta AI (temporary or persistent). `RECORD_AUDIO` is not a substitute.

In the app: **Settings → Register with Meta AI**.

Then:

- You need your own Wearables Developer Center **App ID** and **client token** baked in at prebuild (`EXPO_PUBLIC_META_*`).
- If you are not registered, photo/video commands from the agent fail closed.

## Package identity

This public app uses `com.smartglasses.companion`. It will **not** upgrade over an older `com.jarvisglasses.app` install — uninstall the old build first if you had a private fork.
