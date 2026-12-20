# Emoji & Animation Asset Licenses

## Google Noto Emoji Animation (Bundled Offline Assets)
- **Location:** `app/src/main/assets/noto_emoji/*.json` (catalog in `manifest.json`, 59 assets total)
- **Official Showcase:** https://googlefonts.github.io/noto-emoji-animation/
- **Source Repository:** https://github.com/googlefonts/noto-emoji
- **License:** **CC BY 4.0** (Google Noto Emoji Animation artwork) and **Apache License 2.0** (project code / tooling where applicable).
- **Attribution:** Animated emoji artwork by Google (Noto Emoji Animation).
- **Usage in PD MESSAGES:** Bundled locally inside the APK for 100% offline playback. No internet requests are made to render emojis. Ordinary SMS messages continue to transmit standard Unicode text only (never Lottie JSON or MMS conversion).
- **Unavailable sequences handled gracefully:** Holiday sequences that returned 404 from Google's Noto Emoji Animation endpoint during bundling (`🎄` U+1F384, `🎅` U+1F385, `🤶` U+1F936, `🕯️` U+1F56F, `🎇` U+1F387) gracefully fall back to native Unicode emoji rendering with subtle reduced-motion-safe animation.

## Lottie for Android (`com.airbnb.android:lottie-compose:6.7.1`)
- **Repository:** https://github.com/airbnb/lottie-android
- **Documentation:** https://airbnb.io/lottie/#/android-compose
- **License:** **Apache License 2.0**
