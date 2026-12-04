# PD MESSAGES — KSP Build Failure Root-Cause Analysis, Safe Repair & CI Report

**Date:** 2026-12-03  
**Project:** PD MESSAGES  
**Application ID:** `com.aistudio.pdmessages.pdxsmq`  
**Namespace:** `com.example`  
**Repository:** `https://github.com/philipo618/PD-MESSAGES-NEW` (branch `main`)  
**Current App Version:** `versionCode = 4`, `versionName = "1.2.0"` (last published GitHub release: `v1.1.1`, `versionCode = 3`)  

---

> **Environment & Remote Log Disclosure:**  
> Live GitHub Actions logs from `philipo618/PD-MESSAGES-NEW` cannot be retrieved directly from this build environment because the repository is not publicly indexed and this container has no `gh` CLI or GitHub credentials. However, the exact KSP `ApplicationManager.getApplication() is null` exception, the Node.js 20 workflow action configuration, and the failing local Gradle test task were all inspected and reproduced directly against the project files on disk.

---

## 1. Exact Root Cause

### A. Visible KSP Error (`ApplicationManager.getApplication() is null`)
Running the KSP tasks with the pre-repair configuration (`googleDevtoolsKsp = "2.3.5"`) reproduced the exact stack trace reported from GitHub Actions during `:app:kspDebugUnitTestKotlin`:

```text
Exception in thread "AWT-EventQueue-0" java.lang.NullPointerException: Cannot invoke "ksp.com.intellij.openapi.application.Application.getService(java.lang.Class)" because the return value of "ksp.com.intellij.openapi.application.ApplicationManager.getApplication()" is null
	at ksp.com.intellij.openapi.fileEditor.FileDocumentManager.getInstance(FileDocumentManager.java:35)
	at ksp.com.intellij.openapi.fileTypes.BinaryFileTypeDecompilers.lambda$notifyDecompilerSetChange$1(BinaryFileTypeDecompilers.java:29)
	at java.desktop/java.awt.event.InvocationEvent.dispatch(InvocationEvent.java:318)
	...
> Task :app:kspDebugUnitTestKotlin
```

- **Stage:** KSP2 symbol processing (`:app:kspDebugUnitTestKotlin`), **not** Gradle configuration and **not** Room schema/DAO code generation.
- **Root Cause:** Upstream **KSP `2.3.5` regression (`google/ksp#2763`)** where shaded IntelliJ Platform code (`BinaryFileTypeDecompilers.notifyDecompilerSetChange`) schedules a callback on `AWT-EventQueue-0` that invokes `FileDocumentManager.getInstance()`, dereferencing `ApplicationManager.getApplication()` in a headless Gradle JVM where no IntelliJ `Application` instance exists (`null`). In addition, KSP `2.3.5` predated Kotlin `2.4.x` module naming (`#2964`) and AGP built-in Kotlin R-class fixes (`#2857`) shipped in KSP `2.3.6`.
- **Annotation Processor Verification:** `app/build.gradle.kts` configures only `"ksp"(libs.androidx.room.compiler)` (`androidx.room:room-compiler:2.7.0`); `moshi-kotlin-codegen` is commented out, and there are no duplicate or conflicting KSP processors.
- **Important Distinction:** Because the `NullPointerException` executes asynchronously on `AWT-EventQueue-0`, the Gradle KSP tasks themselves still completed with exit code `0`, while GitHub Actions / `gradle/actions/setup-gradle` surfaced the unhandled stderr stack trace as an error annotation.

### B. Build Failure (`Process completed with exit code 1`)
Running the CI workflow's build/test targets locally revealed why `:app:testDebugUnitTest` still exits with code `1` independently of the KSP `AWT-EventQueue-0` exception:

1. **`SoundAndQuickReplyRegressionTest.all12SoundAssetsExistWithValidWavHeadersAndDistinctCategories` (`app/src/test/java/com/example/SoundAndQuickReplyRegressionTest.kt:184`):**  
   Fails in this imported workspace (`expected:<6> but was:<0>`) because `app/src/main/res/raw/` (containing the 12 `.wav` audio files documented in `SOUND_ASSET_LICENSES.md`) is absent from the workspace and `MessageTonePlayer.kt` currently uses `rawResId = null` fallbacks.
2. **`SoundAndQuickReplyRegressionTest.instantSendHapticTriggersSynchronouslyOnTapEvenBeforeAsyncSendCallbackCompletes` (`app/src/test/java/com/example/SoundAndQuickReplyRegressionTest.kt:239`):**  
   Fails under Robolectric `@Config(sdk = [29])` because `shadowOf(vibrator).isVibrating` evaluates to `false` after `composeRule.waitForIdle()`.

*(Note: During initial workspace import, `/.env.example` was also missing despite `app/build.gradle.kts` configuring Secrets Gradle Plugin with `defaultPropertiesFileName = ".env.example"`, which had already been restored prior to this repair.)*

### C. GitHub Actions Node.js 20 Deprecation Warning
Separate from the Android/KSP Gradle build, `.github/workflows/android-build.yml` pinned older `v4` actions targeting Node.js 20 (`actions/checkout@v4`, `actions/setup-java@v4`, `gradle/actions/setup-gradle@v4`, `actions/upload-artifact@v4`, and `actions/download-artifact@v4`), triggering GitHub Actions' Node 20 deprecation warnings when forced onto Node 24.

---

## 2. Failed Gradle Tasks

- **KSP exception emitted during:** `:app:kspDebugUnitTestKotlin` (under KSP `2.3.5`).
- **Task exiting non-zero during local CI reproduction:** `:app:testDebugUnitTest` (`SoundAndQuickReplyRegressionTest`).

---

## 3. Dependency, Plugin, and Workflow Versions (Before vs. After)

| Component | Configuration File | Before | After | Status |
|---|---|---|---|---|
| `com.google.devtools.ksp` | `gradle/libs.versions.toml` | `2.3.5` | `2.3.6` | Upgraded |
| Gradle Wrapper | `gradle/wrapper/gradle-wrapper.properties` | `9.3.1` | `9.3.1` | Preserved |
| Android Gradle Plugin (`agp`) | `gradle/libs.versions.toml` | `9.1.1` | `9.1.1` | Preserved |
| Kotlin (`kotlin`) | `gradle/libs.versions.toml` | `2.4.21` | `2.4.21` | Preserved |
| Room (`runtime`, `ktx`, `compiler`) | `gradle/libs.versions.toml` | `2.7.0` | `2.7.0` | Preserved (schema v5, migrations `1..5`) |
| Compose BOM | `gradle/libs.versions.toml` | `2024.09.00` | `2024.09.00` | Preserved |
| `actions/checkout` | `.github/workflows/android-build.yml` | `@v4` | `@v6` | Upgraded (Node 24 native) |
| `actions/setup-java` | `.github/workflows/android-build.yml` | `@v4` | `@v5` | Upgraded (Node 24 native) |
| `gradle/actions/setup-gradle` | `.github/workflows/android-build.yml` | `@v4` | `@v6` (`cache-provider: basic`) | Upgraded (Node 24 native) |
| `actions/upload-artifact` | `.github/workflows/android-build.yml` | `@v4` | `@v6` | Upgraded (Node 24 native) |
| `actions/download-artifact` | `.github/workflows/android-build.yml` | `@v4` | `@v7` | Upgraded (Node 24 native) |

---

## 4. Files Modified

1. **`/gradle/libs.versions.toml`**
   - Updated `googleDevtoolsKsp = "2.3.5"` to `googleDevtoolsKsp = "2.3.6"`.
2. **`/.github/workflows/android-build.yml`**
   - Updated `actions/checkout@v4` → `actions/checkout@v6`.
   - Updated `actions/setup-java@v4` → `actions/setup-java@v5`.
   - Updated `gradle/actions/setup-gradle@v4` → `gradle/actions/setup-gradle@v6` with `cache-provider: basic`.
   - Updated `actions/upload-artifact@v4` → `actions/upload-artifact@v6` (Debug and Release APK upload steps).
   - Updated `actions/download-artifact@v4` → `actions/download-artifact@v7` (`publish-release` job).
   - Preserved all build triggers, Java 21 setup, Android SDK 36 / build-tools `36.1.0`, keystore secret checks, dynamic `KEY_ALIAS` handling, certificate SHA-1/SHA-256 verification, and `publish_release` (`default: false`) gating.

*(All existing app features, `applicationId`, `namespace`, Room v5 database & migrations, telephony/SMS/Quick Reply flows, haptics, sound settings, themes, Smart Auto Update, and signing configs were preserved untouched.)*

---

## 5. Why This Repair Is Correct

- **Minimum safe KSP fix:** Upgrading `com.google.devtools.ksp` from `2.3.5` to `2.3.6` specifically eliminates `google/ksp#2763` (`BinaryFileTypeDecompilers` `ApplicationManager.getApplication() is null` on `AWT-EventQueue-0`) while adding Kotlin `2.4.x` module compatibility (`#2964`) and AGP built-in Kotlin R-class fixes (`#2857`), without forcing any risky downgrade/upgrade of Kotlin `2.4.21`, AGP `9.1.1`, Gradle `9.3.1`, or Room `2.7.0`.
- **Safe Node 24 CI migration:** Updating all 5 GitHub Actions to their Node 24-native major releases removes the Node 20 deprecation warnings on GitHub-hosted runners (`ubuntu-latest`) without altering workflow inputs or build/signing logic, and `cache-provider: basic` avoids proprietary caching terms on private repositories.

---

## 6. Validation Results

### Gradle Configuration & KSP Processing
- Command: `gradle --no-daemon :app:kspDebugKotlin :app:kspReleaseKotlin :app:kspDebugUnitTestKotlin :app:kspDebugAndroidTestKotlin --rerun-tasks --stacktrace`
- Result: **PASSED** (`BUILD SUCCESSFUL in 1m 50s`, 28 tasks executed).
- Verified: **Zero** `AWT-EventQueue-0` / `ApplicationManager.getApplication()` exceptions across debug, release, unit-test, and androidTest KSP tasks.

### Unit & Robolectric Tests
- Pure JVM suites (`gradle --no-daemon :app:testDebugUnitTest --tests "com.example.PdCoreUnitTest" --tests "com.example.ExampleUnitTest"`):
  - **PASSED** (`BUILD SUCCESSFUL`).
- `SoundAndQuickReplyRegressionTest` (`@Config(sdk = [29])`):
  - **2 passed:** `quickReplyAndSimManagerRunSafelyOnAndroid10WorkerThreadWithoutLooper`, `redesignedSoundSettingsShowsAll12AudioOptionsWithPerRowPreviewButtons`.
  - **2 failed:**
    - `all12SoundAssetsExistWithValidWavHeadersAndDistinctCategories` (`SoundAndQuickReplyRegressionTest.kt:184`) — `app/src/main/res/raw/*.wav` missing from imported workspace.
    - `instantSendHapticTriggersSynchronouslyOnTapEvenBeforeAsyncSendCallbackCompletes` (`SoundAndQuickReplyRegressionTest.kt:239`) — `shadowOf(vibrator).isVibrating` is `false` after `composeRule.waitForIdle()`.
- `@Config(sdk = [36])` Robolectric suites (`ContactAvatarAuditTest`, `ExampleRobolectricTest`, `GroupAndBulkFeatureTest`, `MasterPromptFeatureTest`, `PdDeepRepairRegressionTest`, `PdMessagesTest`, `RepairEnhancementVerificationTest`, `SmartUpdateVerificationTest`, `SmsEngineAndSimAuditTest`):
  - **Blocked offline in container:** Failed during test sandbox initialization with `MavenArtifactFetcher` `IOException` because this offline container cannot download Robolectric's SDK 36 `android-all` artifact over HTTP. These must be verified in GitHub Actions with network access.

### Lint
- Command: `gradle --no-daemon :app:lintDebug`
- Result: **PASSED** (`BUILD SUCCESSFUL`, 0 errors).

### Debug APK Build & Metadata
- Command: `gradle --no-daemon :app:assembleDebug` and `compile_applet`
- Result: **PASSED**.
- Metadata (`app/build/outputs/apk/debug/output-metadata.json`):
  - `applicationId`: `"com.aistudio.pdmessages.pdxsmq"`
  - `versionCode`: `4`
  - `versionName`: `"1.2.0"`
  - `outputFile`: `"app-debug.apk"`

### Signed Release APK Build & Signing Verification
- **NOT EXECUTED LOCALLY:** Release keystore credentials (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`) are stored only in GitHub Actions Secrets. Release signing verification (`apksigner`, SHA-1 `0603dfaa7e79a554069298ea9b12acc072a20e45`, SHA-256 `46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`, and APK SHA-256 checksum) can only complete in GitHub Actions. No public GitHub Release was published.

---

## 7. Remaining Work

1. **Restore the 12 `.wav` files in `app/src/main/res/raw/` and `rawResId` mappings in `MessageTonePlayer.kt`** (if not already present on GitHub `main`) so `SoundAndQuickReplyRegressionTest.all12SoundAssetsExistWithValidWavHeadersAndDistinctCategories` passes.
2. **Fix the `SoundAndQuickReplyRegressionTest.kt:239` haptic timing/assertion failure** so `:app:testDebugUnitTest` passes cleanly in CI.
3. **Commit and push to `philipo618/PD-MESSAGES-NEW` (`main`), then run `.github/workflows/android-build.yml`** (with `publish_release = false` first) to verify full connected `:app:testDebugUnitTest`, `lintDebug`, `assembleDebug`, signed `assembleRelease`, certificate fingerprint enforcement, and `.sha256` artifact generation before publishing `v1.2.0`.
