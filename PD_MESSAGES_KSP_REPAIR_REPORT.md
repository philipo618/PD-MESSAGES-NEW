# PD MESSAGES — Complete Recovery, KSP Root-Cause, Regression Repair & CI Report

**Date:** 2026-12-03  
**Project:** PD MESSAGES  
**Developer:** Philipo Dickson  
**Application ID:** `com.aistudio.pdmessages.pdxsmq`  
**Namespace:** `com.example`  
**GitHub Repository:** `https://github.com/philipo618/PD-MESSAGES-NEW` (branch `main`)  
**Prepared Version:** `versionCode = 4`, `versionName = "1.2.0"` (last confirmed published release: `v1.1.1`, `versionCode = 3`)  
**Primary Physical Target Device:** Samsung Galaxy S9 Plus (Android 10 / API 29)  

---

> **Environment & Remote Access Disclosure:**  
> Live GitHub Actions logs and `.git/` commit history from `philipo618/PD-MESSAGES-NEW` cannot be accessed directly from this build environment because the workspace contains no `.git/` directory, the repository is not publicly indexed, and this container has no `gh` CLI or GitHub credentials. Every root cause, repair, and test/build result below was verified directly against the local project files and Gradle/KSP/Lint/Robolectric execution on disk.

---

## 1. Executive Summary of Issues & Repairs

| Area | Symptom / Finding | Root Cause | Resolution | Verification Status |
|---|---|---|---|---|
| **Secrets Gradle Plugin** | Gradle configuration failed on initial import (`/.env.example` not found) | `app/build.gradle.kts` configures `defaultPropertiesFileName = ".env.example"`, absent in imported workspace | Created `/.env.example` | **Verified** (`compile_applet` & Gradle config pass) |
| **KSP NullPointerException** | CI annotation: `Cannot invoke "ksp.com.intellij.openapi.application.Application.getService(java.lang.Class)" because ApplicationManager.getApplication() is null` | Upstream **KSP `2.3.5` bug (`google/ksp#2763`)** on `AWT-EventQueue-0` during `:app:kspDebugUnitTestKotlin`, plus lag behind Kotlin `2.4.21` / AGP `9.1.1` | Upgraded `googleDevtoolsKsp` from `"2.3.5"` to `"2.3.6"` in `gradle/libs.versions.toml` | **Verified** (0 `AWT-EventQueue-0` errors across all KSP tasks) |
| **GitHub Actions Node 20 Warning** | Warnings on `actions/checkout@v4`, `setup-java@v4`, `setup-gradle@v4` | Workflows pinned `v4` actions targeting deprecated Node.js 20 runtime | Upgraded to Node 24-native `checkout@v6`, `setup-java@v5`, `setup-gradle@v6` (`cache-provider: basic`), `upload-artifact@v6`, `download-artifact@v7` | **Workflow updated** (pending GitHub Actions run) |
| **Missing 12 WAV Sound Assets** | `all12SoundAssetsExistWithValidWavHeadersAndDistinctCategories` failed (`expected:<6> but was:<0>`); `MessageTonePlayer.kt` had `rawResId = null` fallbacks | `app/src/main/res/raw/*.wav` files were missing in the imported workspace | Generated all 12 original **CC0 1.0** 48 kHz 16-bit mono PCM `.wav` files in `app/src/main/res/raw/` and mapped `R.raw.*` in `MessageTonePlayer.kt` | **Verified** (`4/4` tests pass in `SoundAndQuickReplyRegressionTest`) |
| **Send Haptic Regression Test** | `instantSendHapticTriggersSynchronouslyOnTapEvenBeforeAsyncSendCallbackCompletes` failed on Robolectric SDK 29 (`isVibrating == false`) | `MessageTonePlayer.triggerSendHaptic()` uses `VibrationEffect.createPredefined(EFFECT_CLICK)` on API 29+, which sets `ShadowVibrator.effectId` rather than timed `isVibrating` | Preserved immediate synchronous `triggerSendHaptic()` implementation and updated test to assert `ShadowVibrator.effectId == VibrationEffect.EFFECT_CLICK` inside `onSendMessage` before async callback completes (+ disabled guard) | **Verified** (`4/4` tests pass in `SoundAndQuickReplyRegressionTest`) |

---

## 2. KSP Build Failure Root-Cause Analysis

### Reproduced Error & Stack Trace
Running `gradle --no-daemon :app:kspDebugKotlin :app:kspReleaseKotlin :app:kspDebugUnitTestKotlin --rerun-tasks --stacktrace` with `googleDevtoolsKsp = "2.3.5"` reproduced the exact error emitted in GitHub Actions during `:app:kspDebugUnitTestKotlin`:

```text
Exception in thread "AWT-EventQueue-0" java.lang.NullPointerException: Cannot invoke "ksp.com.intellij.openapi.application.Application.getService(java.lang.Class)" because the return value of "ksp.com.intellij.openapi.application.ApplicationManager.getApplication()" is null
	at ksp.com.intellij.openapi.fileEditor.FileDocumentManager.getInstance(FileDocumentManager.java:35)
	at ksp.com.intellij.openapi.fileTypes.BinaryFileTypeDecompilers.lambda$notifyDecompilerSetChange$1(BinaryFileTypeDecompilers.java:29)
	...
> Task :app:kspDebugUnitTestKotlin
```

### Root-Cause Findings
1. **Stage:** KSP2 symbol processing (`:app:kspDebugUnitTestKotlin`), **not** Gradle configuration and **not** Room entity/DAO code generation.
2. **Upstream Defect (`google/ksp#2763`):** Shaded IntelliJ Platform code inside KSP `2.3.5` (`BinaryFileTypeDecompilers.notifyDecompilerSetChange`) dispatches a runnable onto `AWT-EventQueue-0` that invokes `FileDocumentManager.getInstance()`, dereferencing `ApplicationManager.getApplication()` in a headless Gradle/CI JVM where no IntelliJ `Application` container exists (`null`).
3. **Kotlin / AGP Alignment:** KSP `2.3.5` also predated KSP `2.3.6` fixes for Kotlin `2.4.x` module naming (`#2964`) and AGP `9.1.1` built-in Kotlin `R`-class resolution (`#2857`).
4. **Processor Audit:** `app/build.gradle.kts` declares a single KSP processor (`"ksp"(libs.androidx.room.compiler)` = `androidx.room:room-compiler:2.7.0`); `moshi-kotlin-codegen` is commented out, with zero duplicate or conflicting processors.
5. **Why `Process completed with exit code 1` occurred:** Although `AWT-EventQueue-0` printed the stack trace (flagged as an Error annotation by `setup-gradle`), the KSP tasks themselves exited 0. Running the CI workflow's build/test command locally showed `:app:testDebugUnitTest` exited with code `1` due to the two failures in `SoundAndQuickReplyRegressionTest` (resolved in Sections 4 and 5 below).

---

## 3. Toolchain, Dependency & GitHub Actions Versions (Before vs. After)

| Component | File | Before | After | Notes |
|---|---|---|---|---|
| `com.google.devtools.ksp` | `gradle/libs.versions.toml` | `2.3.5` | `2.3.6` | Fixes `google/ksp#2763` + Kotlin `2.4.x` / AGP built-in Kotlin support |
| Gradle Wrapper | `gradle/wrapper/gradle-wrapper.properties` | `9.3.1` | `9.3.1` | Preserved |
| Android Gradle Plugin (`agp`) | `gradle/libs.versions.toml` | `9.1.1` | `9.1.1` | Preserved (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`) |
| Kotlin (`kotlin`) | `gradle/libs.versions.toml` | `2.4.21` | `2.4.21` | Preserved |
| Room (`runtime`, `ktx`, `compiler`) | `gradle/libs.versions.toml` | `2.7.0` | `2.7.0` | Preserved (`PdDatabase` schema `v5`, migrations `1..5`) |
| `actions/checkout` | `.github/workflows/android-build.yml` | `@v4` | `@v6` | Node.js 24 native |
| `actions/setup-java` | `.github/workflows/android-build.yml` | `@v4` | `@v5` | Node.js 24 native (Temurin JDK 21) |
| `gradle/actions/setup-gradle` | `.github/workflows/android-build.yml` | `@v4` | `@v6` | Node.js 24 native; uses `cache-provider: basic` for open-source `actions/cache` compatibility on private repos |
| `actions/upload-artifact` | `.github/workflows/android-build.yml` | `@v4` | `@v6` | Node.js 24 native (Debug & Release APK steps) |
| `actions/download-artifact` | `.github/workflows/android-build.yml` | `@v4` | `@v7` | Node.js 24 native (`publish-release` job) |

All existing CI triggers, `publish_release` default (`false`), keystore validation, dynamic `KEY_ALIAS` injection, package ID check (`com.aistudio.pdmessages.pdxsmq`), `versionCode >= 4` check, and pinned release signing fingerprint enforcement (`SHA-1: 0603dfaa7e79a554069298ea9b12acc072a20e45`, `SHA-256: 46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`) were preserved untouched.

---

## 4. Sound Assets Restored, Licensing & Resource Mappings

### Restored Assets & Verified License (`SOUND_ASSET_LICENSES.md`)
All 12 `.wav` files in `app/src/main/res/raw/` are **100% original custom DSP-synthesized 48 kHz, 16-bit signed little-endian mono PCM `.wav` assets** with 4 ms cosine-tapered edge fades, dedicated under **CC0 1.0 Universal (Public Domain Dedication)** (`https://creativecommons.org/publicdomain/zero/1.0/`) by **Philipo Dickson / PD MESSAGES** (zero attribution required, zero third-party redistribution restrictions).

### Resource Mappings (`app/src/main/java/com/example/audio/MessageTonePlayer.kt`)

#### Outgoing / Sent Message Tones (`SentToneOption` — brief tactile confirmations, `95–190 ms`)
| Enum Entry | ID | Label | Resource (`R.raw.*`) | Normalized Peak | Duration |
|---|---|---|---|---|---|
| `SOFT_DIGITAL_TAP` | `soft_digital_tap` | Soft Digital Tap (Default) | `R.raw.pd_out_soft_digital_tap` | `-6.0 dBFS` | `95 ms` |
| `GENTLE_MESSAGE_POP` | `gentle_message_pop` | Gentle Message Pop | `R.raw.pd_out_gentle_message_pop` | `-5.5 dBFS` | `105 ms` |
| `PREMIUM_GLASS_CLICK` | `premium_glass_click` | Premium Glass Click | `R.raw.pd_out_premium_glass_click` | `-6.0 dBFS` | `110 ms` |
| `SMOOTH_CONFIRMATION` | `smooth_confirmation` | Smooth Confirmation | `R.raw.pd_out_smooth_confirmation` | `-5.5 dBFS` | `190 ms` |
| `SUBTLE_MESSENGER_TONE` | `subtle_messenger_tone` | Subtle Messenger Tone | `R.raw.pd_out_subtle_messenger_tone` | `-5.5 dBFS` | `145 ms` |
| `MODERN_BUBBLE_POP` | `modern_bubble_pop` | Modern Bubble Pop | `R.raw.pd_out_modern_bubble_pop` | `-5.5 dBFS` | `115 ms` |
| `SYSTEM_DEFAULT` | `system_default` | System Default | `null` (system notification fallback) | — | — |
| `CUSTOM` | `custom` | Custom Audio | `null` (user-selected URI) | — | — |

#### Incoming / Received Message Alerts (`ReceivedToneOption` — distinct warmer chimes, `340–500 ms`)
| Enum Entry | ID | Label | Resource (`R.raw.*`) | Normalized Peak | Duration |
|---|---|---|---|---|---|
| `SOFT_INCOMING_CHIME` | `soft_incoming_chime` | Soft Incoming Chime (Default) | `R.raw.pd_in_soft_incoming_chime` | `-4.0 dBFS` | `420 ms` |
| `GENTLE_GLASS_NOTIFICATION` | `gentle_glass_notification` | Gentle Glass Alert | `R.raw.pd_in_gentle_glass_notification` | `-4.5 dBFS` | `440 ms` |
| `WARM_MESSAGE_ARRIVAL` | `warm_message_arrival` | Warm Message Arrival | `R.raw.pd_in_warm_message_arrival` | `-4.0 dBFS` | `500 ms` |
| `MINIMAL_DIGITAL_BELL` | `minimal_digital_bell` | Minimal Digital Bell | `R.raw.pd_in_minimal_digital_bell` | `-4.5 dBFS` | `360 ms` |
| `MODERN_MESSENGER_ALERT` | `modern_messenger_alert` | Modern Messenger Alert | `R.raw.pd_in_modern_messenger_alert` | `-4.5 dBFS` | `390 ms` |
| `ELEGANT_SHORT_NOTIFICATION` | `elegant_short_notification` | Elegant Short Alert | `R.raw.pd_in_elegant_short_notification` | `-4.5 dBFS` | `340 ms` |
| `SYSTEM_NOTIFICATION` | `system_notification` | System Notification | `null` (system notification fallback) | — | — |
| `CUSTOM` | `custom` | Custom Audio | `null` (user-selected URI) | — | — |

- `NotificationSettingsScreen` (`SecondarySettingsScreens.kt`) previews each selected/row sound via `MessageTonePlayer.previewSentTone(...)` and `MessageTonePlayer.previewReceivedTone(...)`, playing through low-latency `SoundPool` (`warmUp`) with `MediaPlayer` fallback on the main looper and clean stop/lifecycle release via `stopPlayback()` / `releaseAll()`.

---

## 5. Immediate Send Haptic & Quick Reply Audit

### Send Haptics (`ConversationScreen.kt` + `MessageTonePlayer.kt`)
- **Verified Call Order:** `ConversationScreen.performSend()` calls `fireInstantSendHaptic()` synchronously on tap **before** `executeDispatch()` invokes `onSendMessage`.
- **Guards Preserved:**
  - Respects `preferences.outgoingHapticEnabled`.
  - Respects `AudioManager.RINGER_MODE_SILENT` and `Settings.System.HAPTIC_FEEDBACK_ENABLED`.
  - Prevents duplicate vibration via `HAPTIC_DEBOUNCE_MS = 80L` (`AtomicLong.compareAndSet`).
  - Uses `VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)` on Android 10+ (API 29+), `VibrationEffect.createOneShot(16L, 95)` on API 26–28, and legacy `vibrate(16L)` on `< O`.
- **Test Fix (`SoundAndQuickReplyRegressionTest.kt`):**
  - Robolectric's `ShadowVibrator.isVibrating` only tracks timed durations (`milliseconds > 0`) and resets once `composeRule.waitForIdle()` advances the looper, whereas `createPredefined(EFFECT_CLICK)` populates `ShadowVibrator.effectId == VibrationEffect.EFFECT_CLICK`.
  - Updated `instantSendHapticTriggersSynchronouslyOnTapEvenBeforeAsyncSendCallbackCompletes` to capture `shadowOf(vibrator).effectId` **inside `onSendMessage`** (proving synchronous execution strictly before async dispatch completes) and verify both `VibrationEffect.EFFECT_CLICK` and `enabled = false` suppression.

### Quick Reply Threading (Preserved)
- `SimManager.kt` posts `registerSubscriptionsListenerOnMain()` via `Handler(Looper.getMainLooper())`, and `NotificationActionReceiver.kt` runs inside `goAsync()` + IO coroutine with `withTimeoutOrNull(8_500L)`. Verified passing on Android 10 (SDK 29) non-Looper worker thread.

---

## 6. Files Created or Modified

### Created
- `/.env.example` — Default placeholder file required by Secrets Gradle Plugin (`app/build.gradle.kts`).
- `/app/src/main/res/raw/pd_out_*.wav` (6 files) and `/app/src/main/res/raw/pd_in_*.wav` (6 files) — 12 custom CC0 48 kHz 16-bit mono PCM sound effects.
- `/PD_MESSAGES_KSP_REPAIR_REPORT.md` — This complete recovery, KSP, regression repair, and CI report.

### Modified
- `/gradle/libs.versions.toml` — Upgraded `googleDevtoolsKsp` from `"2.3.5"` to `"2.3.6"`.
- `/.github/workflows/android-build.yml` — Updated GitHub Actions steps (`checkout@v6`, `setup-java@v5`, `setup-gradle@v6` with `cache-provider: basic`, `upload-artifact@v6`, `download-artifact@v7`) for Node.js 24 compatibility.
- `/app/src/main/java/com/example/audio/MessageTonePlayer.kt` — Imported `com.example.R` and mapped all 12 `SentToneOption` and `ReceivedToneOption` entries to their `R.raw.*` resources.
- `/app/src/test/java/com/example/SoundAndQuickReplyRegressionTest.kt` — Strengthened WAV PCM/energy/category/preview checks and updated the synchronous haptic assertion to verify `ShadowVibrator.effectId` ordering inside `onSendMessage` and `enabled = false` safety.

---

## 7. Complete Validation Results

| Check | Command | Result | Details |
|---|---|---|---|
| **KSP Debug & Release** | `gradle --no-daemon :app:kspDebugKotlin :app:kspReleaseKotlin --rerun-tasks` | **PASSED** (`BUILD SUCCESSFUL in 33s`) | KSP `2.3.6`; zero `AWT-EventQueue-0` / `ApplicationManager` errors |
| **Regression Suite (SDK 29)** | `gradle --no-daemon :app:testDebugUnitTest --tests "com.example.SoundAndQuickReplyRegressionTest"` | **PASSED (4/4)** | `quickReplyAndSimManagerRunSafelyOnAndroid10WorkerThreadWithoutLooper`, `all12SoundAssetsExistWithValidWavHeadersAndDistinctCategories`, `instantSendHapticTriggersSynchronouslyOnTapEvenBeforeAsyncSendCallbackCompletes`, and `redesignedSoundSettingsShowsAll12AudioOptionsWithPerRowPreviewButtons` all passed |
| **Full Unit & Robolectric Suite** | `gradle --no-daemon :app:testDebugUnitTest --continue` | **10 PASSED / 9 BLOCKED OFFLINE** | **Passed:** `PdCoreUnitTest` (5/5), `ExampleUnitTest` (1/1), `SoundAndQuickReplyRegressionTest` (4/4). **Failed offline only:** 9 `@Config(sdk = [36])` suites (`ContactAvatarAuditTest`, `ExampleRobolectricTest`, `GroupAndBulkFeatureTest`, `MasterPromptFeatureTest`, `PdDeepRepairRegressionTest`, `PdMessagesTest`, `RepairEnhancementVerificationTest`, `SmartUpdateVerificationTest`, `SmsEngineAndSimAuditTest`) failed in sandbox initialization (`MavenArtifactFetcher` `IOException`) because this offline container cannot download Robolectric SDK 36 `android-all` over HTTP |
| **Android Lint** | `gradle --no-daemon :app:lintDebug` | **PASSED** | `BUILD SUCCESSFUL`, 0 errors |
| **Debug APK Build** | `gradle --no-daemon :app:assembleDebug` & `compile_applet` | **PASSED** | `applicationId = "com.aistudio.pdmessages.pdxsmq"`, `versionCode = 4`, `versionName = "1.2.0"`, `app-debug.apk` generated |
| **Signed Release APK & Signing Check** | N/A locally (runs in GitHub Actions) | **NOT EXECUTED LOCALLY** | Keystore & passwords (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`) reside exclusively in GitHub Actions Secrets |

---

## 8. Remaining Work & Next Steps

1. **Git Commit & Push to `philipo618/PD-MESSAGES-NEW` (`main`):**  
   Because this AI Studio container has no `.git/` repository or GitHub CLI credentials, export/sync these verified project files into your local Git clone, inspect `git status` / `git diff`, and commit + push to `main`.
2. **Run GitHub Actions CI (`publish_release = false` first):**  
   Trigger `.github/workflows/android-build.yml` on GitHub to verify:
   - Zero KSP `ApplicationManager` annotations and zero Node.js 20 deprecation warnings.
   - All 9 `@Config(sdk = [36])` Robolectric test suites passing with Maven Central network access alongside `PdCoreUnitTest`, `ExampleUnitTest`, and `SoundAndQuickReplyRegressionTest`.
   - `lintDebug`, `assembleDebug`, signed `assembleRelease`, certificate SHA-1/SHA-256 fingerprint match, and `.sha256` artifact generation.
3. **Physical Verification on Samsung Galaxy S9+ (Android 10):**  
   Confirm real SIM Quick Reply from the notification shade, immediate Send button vibration, speaker playback & preview of all 12 incoming/outgoing tones, and Smart Auto Update upgrade continuity from `v1.1.1` before authorizing a public release (`publish_release = true` for `v1.2.0`).
