# PD MESSAGES — Smart Auto Update, APK Signature Verification, GitHub Release Pipeline & Green Pulse Audit & Repair Report

- **Project:** PD MESSAGES (`com.aistudio.pdmessages.pdxsmq`, namespace `com.example`)
- **Developer:** Philipo Dickson
- **Repository:** `https://github.com/philipo618/PD-MESSAGES-NEW` (branch `main`)
- **Test Target Device:** Samsung Galaxy S9+ (Android 10 / API 29)
- **Overall Verification Verdict:** **PARTIALLY VERIFIED** — Root causes confirmed empirically against live GitHub release binaries (`v1.0.0`, `v1.1.1`, `v1.2.0`), all code/workflow repairs implemented, **86/86 unit/Robolectric/Compose UI tests passing**, `lintDebug` and `assembleDebug` passing (`app-debug.apk` verified with `aapt2` and `apksigner`), and real `PD-MESSAGES-v1.1.1.apk` & `PD-MESSAGES-v1.2.0.apk` binaries cryptographically verified against the pinned release certificate. Release APK compilation (`assembleRelease`), GitHub push/CI execution, and physical Samsung Galaxy S9+ installation remain to be executed once pushed to GitHub Actions (where the Release keystore secrets reside) and installed on-device.

---

## 1. Exact Root Cause of `"Downloaded APK is unsigned or has no readable signing certificate."`

### Observed Failure Mechanism
Live `PD-MESSAGES-v1.2.0.apk` on GitHub Releases **is genuinely signed** using APK Signature Scheme v2 (`Verified using v2 scheme: true`, zero v1 JAR signature entries in `META-INF/*.RSA/*.DSA/*.EC`), using the exact authorized release certificate:
- **Subject DN:** `CN=PD MESSAGES, OU=Android, O=PD, C=TZ` (RSA 2048-bit)
- **Certificate SHA-256:** `46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`
- **Certificate SHA-1:** `0603dfaa7e79a554069298ea9b12acc072a20e45`

However, `v1.1.1` (and pre-repair `v1.2.0`) ran `DefaultApkVerifier.kt` using:
```kotlin
PackageManager.GET_SIGNING_CERTIFICATES
```
alone on API 28+ (`Build.VERSION.SDK_INT >= Build.VERSION_CODES.P`), **without** combining `PackageManager.GET_SIGNATURES`.

On **Android 9/10 AOSP (`PackageParser.getPackageArchiveInfo` / Samsung One UI 2.5 Android 10)**:
- `PackageParser.collectCertificates()` is only triggered when `(flags & PackageManager.GET_SIGNATURES) != 0` in `getPackageArchiveInfo()` on several Android 9/10 builds.
- Passing `GET_SIGNING_CERTIFICATES` alone caused `getPackageArchiveInfo()` to return a non-null `PackageInfo` whose `signingInfo` was `null` and legacy `signatures` was `null`/`empty`.
- `extractSignatureDigests(archiveInfo)` therefore returned `emptySet()`, immediately failing at:
  > `"Downloaded APK is unsigned or has no readable signing certificate."`

---

## 2. Previous Release `v1.1.1` Audit Findings

- **Commit / Tag:** `v1.1.1` (`fae219a4`)
- **Asset:** `PD-MESSAGES-v1.1.1.apk` (`15,242,723` bytes) + `PD-MESSAGES-v1.1.1.apk.sha256` (`325bd02db591d17e28325849903be1f9884ecadf81034c25ac8e116892641163`)
- **Metadata (`aapt2`):** `package: name='com.aistudio.pdmessages.pdxsmq' versionCode='3' versionName='1.1.1' minSdkVersion='24' targetSdkVersion='36'`
- **Signing (`apksigner`):** v1=`false`, v2=`true`, v3=`false`; Certificate SHA-256 `46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`, SHA-1 `0603dfaa7e79a554069298ea9b12acc072a20e45`.
- **Source Audit:** Verified against `v1.1.1` on `raw.githubusercontent.com` — `ApkVerifier.kt`, `UpdateManager.kt`, `GitHubReleaseModels.kt`, `GitHubReleaseClient.kt`, `ChatsScreen.kt`, and `UpdateScreen.kt` all carried the exact `GET_SIGNING_CERTIFICATES`-without-`GET_SIGNATURES` bug and the `UpdateManager` Green Pulse reset bug.
- **Implication for Upgrading Existing `v1.1.1` Devices:** Because the buggy verifier binary is already baked into the installed `v1.1.1` APK on the Samsung Galaxy S9+, **no remote release change can make `v1.1.1` verify v2-only APKs via `PackageManager` alone**. Existing `v1.1.1` installs require **one manual upgrade** (to the repaired APK built after these fixes) so all subsequent updates (`v1.3.0`, `v1.4.0`, `v2.0.0+`) verify automatically in-app.

---

## 3. Current Release `v1.2.0` Audit Findings

- **Commit / Tag:** `v1.2.0` (`5529d503`)
- **Assets Published on GitHub:**
  - `PD-MESSAGES-v1.2.0.apk` (`15,569,979` bytes, APK SHA-256: `f6d9b868eaa162fa02109316495cf41f15c2d61666d407a705ddfe18d5b615c3`)
  - `app-release.apk.sha256` (checksum content `f6d9b868...` matches `PD-MESSAGES-v1.2.0.apk`, **but** the filename was `app-release.apk.sha256` instead of canonical `PD-MESSAGES-v1.2.0.apk.sha256`).
- **Baseline `v1.0.0` (`38aa818c`):** `app-release.apk` (`15,045,159` bytes, `versionCode='1'`, `versionName='1.0'`, APK SHA-256 `f07432bc2a76d2c968cce156fe8008bc7ddf3b2f5c6f472b721f1b10c312a93c`), signed by the **exact same** `CN=PD MESSAGES, OU=Android, O=PD, C=TZ` certificate (`46d8...` / `0603...`).
- **Signing & Integrity of `v1.2.0`:** Cryptographically valid v2 APK signed with the permanent PD MESSAGES upload/release key. No tampering or unsigned build occurred — the error came strictly from `DefaultApkVerifier` on Android 10.
- **Note on App-Level State:** The published `v1.2.0` binary still contained the pre-repair `ApkVerifier.kt` and `UpdateManager.kt`, which are now fixed in this workspace (currently at `versionCode = 4`, `versionName = "1.2.0"`, ready to be tagged/bumped for the next release such as `v1.2.1` or `v1.3.0`).

---

## 4. GitHub Release Workflow (`.github/workflows/android-build.yml`) Audit & Fixes

### Defects Found in Previous Workflow
1. `.sha256` sidecar asset had filename mismatch risk (`app-release.apk.sha256` in `v1.2.0` vs canonical `PD-MESSAGES-v${VER_NAME}.apk.sha256`).
2. Step 14 did not enforce APK signature & pinned certificate fingerprint verification *both* before copying to `PD-MESSAGES-v${VER_NAME}.apk` and *after* packaging, nor run `sha256sum -c` verification.
3. No `release_notes` workflow dispatch input and hardcoded release-notes assumptions could misreport future versions.
4. `publish-release` job did not double-check that the downloaded `PD-MESSAGES-v${VER_NAME}.apk` digest matched both `needs.build.outputs.release_sha256` and the `.sha256` sidecar file before publishing.

### Repairs Implemented in `.github/workflows/android-build.yml`
- Added optional `release_notes` `workflow_dispatch` input plus automatic commit-log generation from the previous git tag (`PREV_TAG..HEAD`) paired with `versionCode:` and `sha256:` footer lines.
- Enforced strict execution order in **Step 14**:
  1. `aapt2 dump badging` validates `com.aistudio.pdmessages.pdxsmq`, integer `versionCode >= 4`, and non-empty `versionName`.
  2. `verify_signed_apk "$RELEASE_APK"` runs `apksigner verify --min-sdk-version 24 --verbose --print-certs` and asserts **exact match** against pinned `EXPECTED_SHA256` (`46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`) and `EXPECTED_SHA1` (`0603dfaa7e79a554069298ea9b12acc072a20e45`).
  3. Copies `app-release.apk` → `PD-MESSAGES-v${VER_NAME}.apk` and re-runs `verify_signed_apk "$RELEASE_ASSET_APK"`.
  4. Computes `(cd app/build/outputs/apk/release && sha256sum "${RELEASE_ASSET_NAME}" > "${RELEASE_ASSET_NAME}.sha256")` and verifies with `sha256sum -c`.
- Added strict pre-publish SHA-256 verification inside `publish-release` comparing computed binary SHA-256, recorded `.sha256` file content, and job output `APK_SHA256`, failing the job on any discrepancy.
- **Note:** Signing secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`) remain untouched in GitHub Actions Secrets.

---

## 5. Signature Verification Permanent Repair

Implemented a **dual-layer cryptographic + OS verifier**:

1. **New Pure-Kotlin APK Signature Block Verifier (`app/src/main/java/com/example/update/ApkSigningVerifier.kt`):**
   - Directly parses ZIP End-of-Central-Directory (EOCD), Central Directory bounds, and APK Signing Block (`"APK Sig Block 42"` magic).
   - Verifies **APK Signature Scheme v2 (`0x7109871a`)** and **APK Signature Scheme v3 (`0xf05368c0`, including proof-of-rotation lineage `0x3ba06f8c`)**:
     - Validates RSA-PSS (`SHA256/512withRSA/PSS`), RSA PKCS#1 (`SHA256/512withRSA`), ECDSA (`SHA256/512withECDSA`), and DSA (`SHA256withDSA`) signatures over `signedData`.
     - Confirms leaf `X509Certificate` public key matches the signer public key.
     - Recomputes chunked 1 MiB SHA-256 / SHA-512 Merkle content digests across ZIP Section 1 (entries), Section 3 (Central Directory), and Section 4 (patched EOCD).
   - Strict **v1 JAR fallback** (`JarFile(..., verify = true)`) runs **only** when neither a v2 nor v3 block is present, rejecting unsigned or inconsistently signed entries (`AndroidManifest.xml` mandatory).

2. **Hardened `DefaultApkVerifier` (`app/src/main/java/com/example/update/ApkVerifier.kt`):**
   - Verifies ZIP `PK\x03\x04` header, streaming APK SHA-256 integrity, and `ApkSigningBlockVerifier.verify(apkFile)` cryptographically first.
   - Always requests **`PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES`** on API 28+ (`DefaultPackageArchiveInspector` includes a defensive `GET_SIGNATURES`-only fallback if OEM ROMs return null for combined flags).
   - Validates `packageName == context.packageName` and monotonic `archiveVersionCode > installedVersionCode`.
   - Cross-checks OS-reported certs against `cryptoActiveCerts` if both are present, uses cryptographically verified `cryptoActiveCerts` if Android 9/10 `getPackageArchiveInfo` returns `signingInfo == null`, and verifies both installed app certificate and pinned `EXPECTED_RELEASE_CERT_SHA256` (supporting uppercase/colon/`sha256:` normalization and v3 rotation lineage).

---

## 6. Exact Root Cause of Green Pulse Disappearance

1. **Primary Cause (`UpdateManager.startDownloadAndVerify`):** Whenever SHA-256 metadata retrieval failed OR `DefaultApkVerifier.verify(...)` returned `ApkVerificationResult.Failed` (such as the Android 10 `"unsigned"` false positive), `UpdateManager` explicitly set **`showPulseIndicator = false`**, extinguishing the Green Pulse even though the newer release (`v1.2.0`) remained legitimately available on GitHub.
2. **Secondary Cause (`MainActivity.kt` Navigation):** Tapping the Update action from `ChatsScreen` invoked `checkForUpdates(manual = false)`, subjecting user-initiated update inspection to the 6-hour `AUTO_CHECK_MIN_INTERVAL_MS` throttle.
3. **Concurrency / UI Causes:**
   - `init { restoreCachedUpdate() }` and `checkForUpdatesSuspend()` could race over `_uiState`.
   - `postponeUpdate()` launched `preferencesRepository.updateSkippedUpdateTag(...)` asynchronously while updating `_uiState` synchronously, allowing an immediate subsequent `checkForUpdatesSuspend()` to read stale `skippedUpdateTag` from DataStore and briefly flip `showPulseIndicator` back on.
   - `HeaderUpdatePulseBadge` lacked a 48dp minimum touch target, explicit `contentDescription` semantics, and `zIndex(1f)` priority, and had softer border/pill contrast across bright or dark themes.

---

## 7. Green Pulse & State Machine Repair

1. **Dedicated State Enum (`UpdatePhase` in `UpdateManager.kt`):**
   Explicitly tracks `IDLE`, `CHECKING`, `UPDATE_AVAILABLE`, `UP_TO_DATE`, `NO_INTERNET`, `CHECK_FAILED`, `DOWNLOADING`, `VERIFYING`, `VERIFIED`, `VERIFICATION_FAILED`, and `INSTALL_READY`, plus `UpdateStatus.Verifying(release)`.
2. **Separation of Concerns:**
   - Update discovery (`checkForUpdates`) never triggers APK downloads and immediately sets `showPulseIndicator = true` for newer non-skipped releases.
   - Download/verification failures delete any bad temporary `.apk`, block `ReadyToInstall`, transition cleanly to `UpdatePhase.VERIFICATION_FAILED`, and **preserve `availableRelease` and `showPulseIndicator`** (unless explicitly postponed via `postponeUpdate()`).
   - Offline (`NO_INTERNET`) and API errors (`CHECK_FAILED`) never falsely report `UP_TO_DATE` or clear an already-discovered update badge.
   - Added `stateMutex = Mutex()` and synchronous `localSkippedTag` tracking so `restoreCachedUpdate()`, `postponeUpdate()`, and `checkForUpdatesSuspend()` cannot race.
3. **Navigation & UI Polish:**
   - `MainActivity.kt` calls `vm.checkForUpdates(manual = true)` when opening `ApplicationUpdate`.
   - `ChatsScreen.kt` `HeaderUpdatePulseBadge` (`testTag = "header_update_pill"`) uses a `48.dp` min touch target, explicit accessibility `contentDescription`, high-contrast `#15803D` pill + `1.2.dp` white border + `maxLines = 1, softWrap = false`, positioned cleanly left of `inbox_search_button`.
   - `UpdateScreen.kt` renders `update_verifying_card` & `verifying_update_button` during `UpdateStatus.Verifying` and prevents concurrent check taps during verification.

---

## 8. Automated Test Results (Executed Locally)

Command executed:
```bash
JAVA_TOOL_OPTIONS="-Dmaven.repo.local=/home/appuser/.m2/repository" gradle --no-daemon :app:testDebugUnitTest
```

### Suite Summary — **86 / 86 Passed (0 Failed, 0 Errors, 0 Skipped)**
| Test Class | Tests | Failures | Errors | Skipped | Focus |
|---|---:|---:|---:|---:|---|
| `SmartUpdateAndPulseRegressionTest` *(SDK 29)* | 7 | 0 | 0 | 0 | Real v2/v3/unsigned/wrong-cert/corrupt/truncated APKs, Android 10 null `signingInfo`, live `v1.1.1`/`v1.2.0` binary cert verification, SemVer (`v1.3.0`/`v1.4.0`/`v2.0.0`), Green Pulse state machine & DataStore restart, Light & Dark Compose UI checks (`BlueDefault`, `GreenEmerald`, `DarkBlue`, `Black`) |
| `SmartUpdateVerificationTest` *(SDK 36)* | 7 | 0 | 0 | 0 | `VersionComparator`, `ReleaseAssetMapper`, `DefaultApkVerifier` edges, `UpdateManager` failure cleanup + Green Pulse retention, Unknown Sources & `FileProvider` install intent |
| `SoundAndQuickReplyRegressionTest` | 4 | 0 | 0 | 0 | 12 WAV sound assets, instant send haptic on SDK 29, reply protocol |
| `PdDeepRepairRegressionTest` | 15 | 0 | 0 | 0 | Core SMS, Room, UI & deep repair regressions |
| `GroupAndBulkFeatureTest` | 11 | 0 | 0 | 0 | Group messaging & bulk SMS workflows |
| `MasterPromptFeatureTest` | 10 | 0 | 0 | 0 | Themes, app lock, encrypted backup, SMS engine |
| `RepairEnhancementVerificationTest` | 8 | 0 | 0 | 0 | Sound, reply, update, wallpaper & avatar enhancements |
| `ContactAvatarAuditTest` | 7 | 0 | 0 | 0 | Contact avatars & Room integration |
| `PdMessagesTest` | 6 | 0 | 0 | 0 | Messaging domain models & flows |
| `PdCoreUnitTest` | 5 | 0 | 0 | 0 | Core categorizer & smart links |
| `SmsEngineAndSimAuditTest` | 4 | 0 | 0 | 0 | Real SIM manager & SMS dispatch |
| `ExampleRobolectricTest` | 1 | 0 | 0 | 0 | App launch sanity |
| `ExampleUnitTest` | 1 | 0 | 0 | 0 | JVM sanity |
| **TOTAL** | **86** | **0** | **0** | **0** | **100% Passing** |

Real binary fixture tests included in `app/src/test/resources/apks/`:
- `pd_test_v2_only.apk` (real `aapt2` + `apksigner` v2-only APK)
- `pd_test_v3_only.apk` (real `aapt2` + `apksigner` v3-only APK)
- `pd_test_wrong_cert.apk` (real signed APK with unauthorized certificate)
- `pd_test_unsigned.apk` (real unsigned APK > 3 KB)

---

## 9. Build Verification Results (Debug Executed vs Release Blocked Locally)

- **`compile_applet`:** **PASSED** (`Build succeeded - the applet is compiled`).
- **`gradle --no-daemon :app:lintDebug :app:assembleDebug`:** **PASSED** (0 fatal lint errors; generated `app/build/outputs/apk/debug/app-debug.apk`).
- **`aapt2 dump badging app-debug.apk`:** Confirmed `package: name='com.aistudio.pdmessages.pdxsmq' versionCode='4' versionName='1.2.0' minSdkVersion:'24' targetSdkVersion:'36'`.
- **`apksigner verify --min-sdk-version 24 --verbose --print-certs app-debug.apk`:** Verified v2 signature (`CN=Android Debug, O=Android, C=US`, `SHA-256: 79d60f27e23eefad89bb08b7a563847bd6296f6f8dc0666ff19bbf4da5f40c6e`).
- **Release APK (`assembleRelease`):** **NOT EXECUTED LOCALLY** — The production Release keystore (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`) exists only inside encrypted GitHub Actions Secrets and is intentionally absent from this local workspace. Release build & signing verification run automatically when pushed to `main` in `.github/workflows/android-build.yml`.

---

## 10. Security Verification

- **Strict Signature Pinning Preserved:** Pinned release cert SHA-256 (`46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`) and CI SHA-1 (`0603dfaa7e79a554069298ea9b12acc072a20e45`) remain enforced end-to-end.
- **No Trust Bypass on Android 10:** `ApkSigningBlockVerifier` performs full RSA/PSS/ECDSA/DSA X.509 signature + 1 MiB chunked SHA-256/SHA-512 content digest verification across ZIP Sections 1, 3, and patched EOCD — rather than blindly trusting unsigned files or falling back to insecure checks.
- **Mandatory Checksum & HTTPS Enforcement:** HTTP URLs, debug/unsigned/prerelease tags, tampered bytes, wrong certs, wrong package IDs, and equal/lower `versionCode` downgrades are all strictly rejected and deleted before installation.

---

## 11. Future Release Pipeline Readiness (`v1.3.0`, `v1.4.0`, `v2.0.0+`)

- **`GitHubReleaseClient.fetchLatestRelease`:** Queries `/releases?per_page=20`, filters out `draft`, `prerelease`, and `-alpha`/`-beta`/`-rc` SemVer tags, and selects the **highest semantic version** (`VersionComparator.compare`) rather than blindly relying on GitHub's timestamp ordering of `/releases/latest`.
- **`ReleaseAssetMapper.mapRelease`:** Rejects pre-release tags even when `dto.prerelease == false`, scores canonical `PD-MESSAGES-*.apk` filenames (`+6`) ahead of generic `app-release.apk` (`+4`), and matches exact `.sha256` sidecars first.
- **`UpdateManager.isReleaseNewer`:** Compares multi-part SemVer (`1.2.0` → `1.3.0` → `1.10.0` → `2.0.0`) AND `versionCode > installedVersionCode`.
- **Workflow Readiness:** When `versionCode` (e.g., `5`) and `versionName` (e.g., `1.3.0`) are bumped in `app/build.gradle.kts` and pushed to `main`, triggering `workflow_dispatch` with `publish_release = true` builds, unit-tests, lints, verifies `apksigner` + certificate fingerprint, packages `PD-MESSAGES-v1.3.0.apk` + `PD-MESSAGES-v1.3.0.apk.sha256`, verifies checksum consistency, and publishes the GitHub Release cleanly.

---

## 12. Samsung Galaxy S9+ (Android 10) Safe Upgrade Path & Physical Device Verification Plan

### Why Existing `v1.1.1` Cannot Self-Upgrade In-App Once
Because the currently installed `v1.1.1` binary on the Galaxy S9+ still contains the pre-repair `DefaultApkVerifier` (`GET_SIGNING_CERTIFICATES` without `GET_SIGNATURES`), tapping **Download Update** inside `v1.1.1` fails locally with `"Downloaded APK is unsigned..."` even though `v1.2.0` on GitHub is properly signed.

### Safe Upgrade Procedure (Zero Data Loss)
1. Push these repairs to `main` (and bump `versionCode`/`versionName`, e.g., `versionCode = 5`, `versionName = "1.2.1"` or `"1.3.0"`, in `app/build.gradle.kts` before publishing a new release tag).
2. Run **PD MESSAGES Android Build** workflow (`publish_release = true` when ready).
3. Download the verified signed Release APK (`PD-MESSAGES-v<version>.apk`) once onto the Samsung Galaxy S9+ and tap to install directly **over** `v1.1.1` (do **not** uninstall `v1.1.1` first — Room DB v5, SMS preferences, custom themes/wallpapers/avatars, and PIN lock are preserved because the `applicationId` and signing key are unchanged).

### Physical Samsung Galaxy S9+ (Android 10) Verification Checklist
1. **Upgrade Preservation:** Launch newly installed release over `v1.1.1`; confirm existing SMS threads, SIM routing, DataStore preferences, and themes remain intact.
2. **Cold Launch Header Check:** On Chats screen, confirm Green Pulse `"UPDATE"` badge sits cleanly left of Search with crisp contrast across Blue (Light) and Dark Blue / Black (Dark) themes.
3. **Update Discovery Separation:** When a newer release tag (e.g., `v1.3.0` / `v1.4.0`) is published later, confirm Green Pulse appears automatically without auto-downloading the APK.
4. **Update Screen & Download:** Tap Green Pulse → confirm `Application Update` refreshes immediately (`manual = true`), tap **Download Update**, verify progress bar → `Verifying Signature…` (`VERIFYING`) → `Verified APK Ready to Install` (`INSTALL_READY`).
5. **Android 10 Verification Success:** Confirm `DefaultApkVerifier` + `ApkSigningBlockVerifier` succeeds on Android 10 with **zero** `"unsigned or has no readable signing certificate"` error.
6. **Installer Handoff:** Tap **Install Now**, approve `Allow from this source` if prompted on first install, and confirm system Package Installer installs smoothly.
7. **Post-Upgrade Cleanup:** Re-open PD MESSAGES after installation finishes; confirm `Installed Version` updated and Green Pulse disappears cleanly (`UP_TO_DATE`).
8. **Postpone Behavior:** Tap **Later** on a simulated/staged update; confirm Green Pulse hides for that tag and automatically returns when a strictly higher tag is published.

---

## 13. Remaining Limitations & Final Honest Verdict

### Remaining Limitations
1. **No Local Release Keystore / GitHub Auth in Container:** `assembleRelease`, GitHub Actions workflow execution, and live `gh release` publishing cannot execute inside this isolated container because `RELEASE_KEYSTORE_BASE64` and repository push credentials live only in GitHub.
2. **Physical Device Execution Pending:** Behavior on Samsung Galaxy S9+ (Android 10 One UI) has been modeled and verified under Robolectric SDK 29 (including simulated `signingInfo == null`), not yet run on physical hardware.
3. **First-Time Manual Hop from `v1.1.1`:** Any device still running `v1.1.1` (or unpatched `v1.2.0`) requires one manual APK install of the repaired build before OTA self-updates become permanently self-healing from `v1.3.0` onward.

### Final Verdict: **PARTIALLY VERIFIED**
- **Verified in Workspace:** Signature bug root cause on Android 10; live `v1.0.0`, `v1.1.1`, and `v1.2.0` GitHub APK certificates; pure-Kotlin v2/v3/v1 cryptographic verifier (`ApkSigningBlockVerifier`); dual-layer `DefaultApkVerifier`; Green Pulse state separation & race-condition fixes (`UpdateManager`); workflow hardening (`.github/workflows/android-build.yml`); **86/86 tests passing** across SDK 29 & SDK 36; `lintDebug`, `assembleDebug`, and `compile_applet` passing.
- **Pending User Action:** Push changes to `philipo618/PD-MESSAGES-NEW` `main`, trigger CI Release build + verification (after bumping `versionCode`/`versionName` if publishing a new tag), and perform one manual upgrade on the Samsung Galaxy S9+ to validate OTA updates end-to-end on physical hardware.
