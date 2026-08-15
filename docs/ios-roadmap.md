# iOS roadmap

**Not supported in this repository.** The product path today is Android sideload.

What a future iOS port would need:

- DAT **0.9.0** on iOS requires **iOS 17.2+** (older “iOS 15.2” overview text is stale).
- Pin `https://github.com/facebook/meta-wearables-dat-ios` at a tag; do not follow unversioned snippets.
- Audio is still OS Bluetooth HFP, not a DAT microphone API. Documented order when combining HFP with DAT camera: attach Camera, start HFP, verify the route, then start `Camera.stream`.
- App Store distribution of a glasses companion is a separate policy problem from Android sideload. This project does not currently pursue that.

Until then, iOS targets in `app.config.js` are placeholders so Expo prebuild does not explode. Do not claim iOS works.
