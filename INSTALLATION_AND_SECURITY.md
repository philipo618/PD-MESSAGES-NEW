# PD MESSAGES — APK Installation & Security Guide

## 1. Current Signing & Build Identity

- **Application ID**: `com.aistudio.pdmessages.pdxsmq`
- **Namespace**: `com.example`
- **Current Version**: `1.3.0` (`versionCode = 8`)
- **Min SDK**: `24` (Android 7.0) • **Target SDK**: `36` • **Compile SDK**: `36.1`
- **Native Libraries (ABI)**: None — pure Kotlin/Java DEX bytecode (compatible with `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`).
- **Expected Signing Certificate (SHA-256)**: `46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`
- **Expected Signing Certificate (SHA-1)**: `0603dfaa7e79a554069298ea9b12acc072a20e45`
- **Backup Setting**: `android:allowBackup="false"`

## 2. Verifying Downloaded APKs

Before installing or distributing any build, verify both the **APK SHA-256 checksum** and the **signing certificate**:

```bash
sha256sum pd-messages-release.apk
apksigner verify --min-sdk-version 24 --verbose --print-certs pd-messages-release.apk
```

Confirm that:
1. `apksigner` reports verification succeeded for v2/v3 signatures (and v1 if targeting Android 7.0).
2. The SHA-256 certificate digest matches the expected digest above (same certificate required for in-place upgrades over existing installs).
3. `versionCode` is strictly greater than the installed version.

PD MESSAGES' built-in **Smart Auto Update** enforces these checks automatically before presenting the Android package installer (`SHA-256` match, signing certificate match, and `versionCode` downgrade protection).

## 3. Why Sideloaded APKs May Trigger Play Protect or Samsung Auto Blocker

**Important honesty note:** PD MESSAGES is not published on Google Play and has **not** been pre-approved by Google Play Protect.

When installing an APK outside Google Play, Android security systems such as **Google Play Protect** and **Samsung Auto Blocker** legitimately inspect and may warn about or block sideloaded apps — especially apps requesting high-sensitivity permissions required for real telephony functionality:
- SMS (`READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`)
- Phone & Call Log (`CALL_PHONE`, `READ_CALL_LOG`, `WRITE_CALL_LOG`, `READ_PHONE_STATE`)
- Contacts (`READ_CONTACTS`, `WRITE_CONTACTS`)
- Full-Screen Incoming Call Intent (`USE_FULL_SCREEN_INTENT`)
- Package Installation for self-updates (`REQUEST_INSTALL_PACKAGES`)

These warnings are normal OS protections for sideloaded SMS/Phone apps and do **not** mean malware is present, provided you downloaded the APK from the official `philipo618/PD-MESSAGES-NEW` GitHub Releases page and verified its signature and SHA-256 checksum.

Do **not** permanently disable device security protections. Users should review Android's warning carefully, confirm the source and checksum, and only install builds they trust.

## 4. In-Place Upgrade Compatibility

- Keep the exact same `applicationId` and signing keystore across releases so users never lose local data, themes, Room database records, or DataStore preferences.
- Never downgrade `versionCode`.
- Android preserves Room data automatically via non-destructive migrations (`1→2` through `8→9`).

## 5. Additional Security Controls

- **Zero hardcoded admin credentials**: PD Official Communication Center authentication is handled server-side with `scrypt` password hashing and short-lived in-memory Bearer tokens.
- **No dynamic code loading**: Zero `.dex`/`.jar`/`.so` downloads at runtime.
- **Safe external links**: Official announcements permit `https://` links only and strip raw HTML/scripts.
- **Explicit user permissions**: Runtime dangerous permissions are requested transparently when needed, with graceful fallbacks when denied.
