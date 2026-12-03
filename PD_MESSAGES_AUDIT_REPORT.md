# PD MESSAGES — Complete Feature Audit & Implementation Status Report

**Generated:** 2026-12-03  
**Audit Type:** Static Source, Resource, Manifest, Database, CI/CD & Test Inspection (Read-Only)  
**Environment Note:** No live Android Emulator, ADB, physical SIM hardware, or wireless carrier network is available in this container. Compile-time unit/Robolectric tests are present, while live carrier SMSC delivery, dual-SIM radio handoff, OEM edge-lighting, and physical device APK upgrade prompts remain **UNVERIFIED on real hardware**.

---

## 1. Project Snapshot

| Property | Value | Source |
|---|---|---|
| **Application Name** | PD MESSAGES | `app/src/main/res/values/strings.xml` |
| **Developer** | Philipo Dickson | `SettingsScreen.kt:178`, `strings.xml` |
| **GitHub Repository** | `philipo618/PD-MESSAGES-NEW` (`main`) | `GitHubReleaseClient.kt:35-36` |
| **Application ID** | `com.aistudio.pdmessages.pdxsmq` | `app/build.gradle.kts:17` |
| **Namespace** | `com.example` | `app/build.gradle.kts:13` |
| **Baseline Archive (`v1.0.0`)** | `versionCode = 1`, `versionName = "1.0"` | `PD_MESSAGES_PreRepair_Backup.zip` |
| **Current Workspace Version** | `versionCode = 2`, `versionName = "1.1"` | `app/build.gradle.kts:20-21` |
| **Hardcoded Settings Label** | `Version 1.0 • Developer: Philipo Dickson` | `SettingsScreen.kt:178` |
| **Planned Next Release** | `v1.0.1` | Release target |
| **Room Database Version** | `5` (Migrations `1→2→3→4→5`) | `PdDatabase.kt:28, 61-120+` |
| **Release Cert SHA-256** | `46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c` | `ApkVerifier.kt:64-65`, `android-build.yml:377` |
| **Release Cert SHA-1** | `0603dfaa7e79a554069298ea9b12acc072a20e45` | `android-build.yml:378` |

---

## 2. Executive Summary & Audit Scorecard

Across the **22 core enhancement & reliability requirements** plus **Requirement 23 (Automatic Update System)**:

| Classification | Count (Req 1–22) | Requirement 23 |
|---|---:|---|
| **IMPLEMENTED** | **12** | — |
| **PARTIALLY IMPLEMENTED** | **10** | **PARTIALLY IMPLEMENTED** (Current Workspace) |
| **NOT IMPLEMENTED** | **0** | **NOT PRESENT** in `v1.0.0` Baseline |

> **Important Runtime Caveat:** Even for code-complete features (`IMPLEMENTED`), live carrier SMS/MMS transport, dual-SIM carrier selection, delivery status PDU edge cases across operators, and on-device package-installer prompts require verification on a physical Android phone with active SIM card(s).

---

## 3. Critical Pre-Release Blockers (Must Address Before `v1.0.1`)

1. **Version Identity Conflict (`1.1` vs `1.0.1` vs `"Version 1.0"`):**
   - `app/build.gradle.kts:20-21` currently sets `versionCode = 2` and `versionName = "1.1"`.
   - `SettingsScreen.kt:178` hardcodes `"Version 1.0 • Developer: Philipo Dickson"` instead of reading `PackageManager`.
   - `UpdateManager.kt:54, 360` falls back to `"1.1"`.
   - If an APK with `versionName = "1.1"` is already installed and you tag GitHub Release `v1.0.1`, `VersionComparator.isNewer("1.0.1", "1.1")` evaluates to **`false`** (`1.1 > 1.0.1`), so update detection will think the app is already newer than `v1.0.1`. Align `versionName` and `versionCode` consistently before releasing.

2. **`v1.0.0` Devices Cannot Auto-Update to `v1.0.1`:**
   - Inspection of `PD_MESSAGES_PreRepair_Backup.zip` (`v1.0.0`, `versionCode = 1`, `versionName = "1.0"`) confirms there is **zero** `com.example.update` package, no `GitHubReleaseClient`, no `ApkVerifier`, and no `REQUEST_INSTALL_PACKAGES` update flow.
   - Users still on `v1.0.0` will not receive any in-app prompt or notification for `v1.0.1`. They must install `v1.0.1` (or `v1.1`) manually once; from that version onward, automatic detection for `v1.0.2+` will work.

3. **Unpushed Local Workspace vs GitHub `main`:**
   - There is no `.git` metadata directory in this workspace container. Local edits (including the updated certificate SHA-256 `...6bffeb4f...` in `ApkVerifier.kt:65` and `.github/workflows/android-build.yml:377`) must be synced and pushed to `philipo618/PD-MESSAGES-NEW` (`main`) before GitHub Actions builds and GitHub Releases reflect them.

4. **CI Workflow Does Not Auto-Publish GitHub Releases:**
   - `.github/workflows/android-build.yml:427-446` builds, tests, lints, verifies signing certificates, computes `.sha256` files, and uploads `PD-MESSAGES-Debug-APK` and `PD-MESSAGES-Release-APK` as **GitHub Actions workflow artifacts**.
   - `GitHubReleaseClient.kt:47, 57` fetches from the **GitHub Releases API** (`/releases/latest` and `/releases`). Someone (or a release workflow job) must publish a GitHub Release with the `.apk` (and `.apk.sha256`) attached; otherwise the app reports `NoPublishedRelease`.

---

## 4. Section A — Baseline & Version Comparison

| Aspect | `v1.0.0` (`PD_MESSAGES_PreRepair_Backup.zip`) | Current Workspace | Planned `v1.0.1` |
|---|---|---|---|
| **`applicationId`** | `com.aistudio.pdmessages.pdxsmq` | `com.aistudio.pdmessages.pdxsmq` | Preserve `com.aistudio.pdmessages.pdxsmq` |
| **`versionCode`** | `1` | `2` | Must be `>= 2` (and higher than any shipped `1.1` build if updating from `1.1`) |
| **`versionName`** | `"1.0"` | `"1.1"` (`SettingsScreen` still displays `"Version 1.0"`) | Must reconcile (`"1.0.1"` vs `"1.1"`) |
| **Smart Update Engine** | Absent (`0` files) | Present (`com.example.update.*`, `UpdateScreen.kt`, `UpdateCheckWorker.kt`) | Required + background notification |
| **Room DB Version** | Earlier schema | Version `5` (`1→2→3→4→5` preserved) | Preserve schema & upgrade paths |
| **Release Signing Cert** | Matches `46d860...6b7629c` / `0603df...20e45` | `ApkVerifier` & CI workflow enforced against `46d860...6b7629c` | Must keep same upload keystore & GitHub Secrets |

---

## 5. Section B — Detailed Audit of Original Requirements (1–22)

### Summary Matrix

| # | Requirement Area | Status | Key Files |
|---:|---|---|---|
| 1 | Native SMS Sending, Receiving & Default SMS Role | **PARTIALLY IMPLEMENTED** | `SmsEngine.kt`, `SmsDeliverReceiver.kt`, `ConversationScreen.kt`, `MainViewModel.kt`, `MainActivity.kt` |
| 2 | Multi-SIM Selection, Dual-SIM Metadata & Safety Checks | **IMPLEMENTED** (Live SIM UNVERIFIED) | `SimManager.kt`, `SmsSettingsScreen.kt`, `NewMessageScreen.kt`, `ConversationScreen.kt` |
| 3 | Delivery Reports & Honest Status Representation | **PARTIALLY IMPLEMENTED** | `SmsStatusReceiver.kt`, `DeliveryReportParser.kt`, `ConversationScreen.kt` |
| 4 | Attachment Tray (Location Removed, Contact Picker Added) | **IMPLEMENTED** | `ConversationScreen.kt`, `ContactAttachmentSheet.kt`, `AndroidManifest.xml` |
| 5 | Direct Calling with `CALL_PHONE` + Dialer Fallback | **IMPLEMENTED** | `ConversationScreen.kt`, `NewMessageScreen.kt`, `AndroidManifest.xml` |
| 6 | Conversation Swipe-to-Reply & Structured Quote Display | **IMPLEMENTED** | `ConversationScreen.kt`, `ReplyProtocol.kt`, `PdDatabase.kt` |
| 7 | Per-Message & Multi-Message Actions + Word Selection | **IMPLEMENTED** | `ConversationScreen.kt` |
| 8 | Inbox Categories (`All`, `Unread`, `Contacts`, `Groups`, `Alerts & OTP`) | **IMPLEMENTED** | `ChatsScreen.kt`, `Categorizer.kt` |
| 9 | Inbox Multi-Select & Thread Context Actions | **PARTIALLY IMPLEMENTED** | `ChatsScreen.kt` |
| 10 | Group SMS & Group MMS Conversations | **PARTIALLY IMPLEMENTED** | `GroupScreens.kt`, `GroupAndBulkRepository.kt`, `MmsHelper.kt`, `MainActivity.kt` |
| 11 | Multiple Text (Bulk SMS up to 100 Recipients + Tracking) | **PARTIALLY IMPLEMENTED** | `MultipleTextScreen.kt`, `GroupAndBulkRepository.kt`, `GroupAndBulkStatusSync.kt` |
| 12 | Scheduled SMS (WorkManager + Exact Alarm + Persistence) | **IMPLEMENTED** (Background OEM UNVERIFIED) | `ScheduledSmsWorker.kt`, `ScheduledSmsAlarmReceiver.kt`, `BackupAndScheduleScreens.kt` |
| 13 | Custom Contact & Group Avatars | **IMPLEMENTED** | `ContactAvatarRepository.kt`, `ContactAvatarModels.kt`, `ContactsScreen.kt`, `ChatsScreen.kt` |
| 14 | Themes, Fonts, Bubble Styles & Per-Chat Wallpapers | **IMPLEMENTED** | `ThemesScreen.kt`, `CustomizationScreen.kt`, `WallpaperRepository.kt`, `PdDatabase.kt` |
| 15 | Send/Receive Audio Tones, Vibration & Haptics | **IMPLEMENTED** | `MessageTonePlayer.kt`, `SecondarySettingsScreens.kt`, `ConversationScreen.kt`, `MainActivity.kt` |
| 16 | Incoming SMS Edge Lighting & System Channel Integration | **IMPLEMENTED** | `EdgeLightingOverlay.kt`, `SecondarySettingsScreens.kt`, `MainActivity.kt`, `NotificationHelper.kt` |
| 17 | Notifications: High Importance Channel & Quick Reply | **PARTIALLY IMPLEMENTED** | `NotificationHelper.kt`, `NotificationActionReceiver.kt` |
| 18 | Smart Links (URLs, Phone Numbers, Calendar Dates) | **PARTIALLY IMPLEMENTED** | `SmartLinks.kt`, `ConversationScreen.kt` |
| 19 | Blocked Numbers & Local Spam Filtering | **IMPLEMENTED** | `SecondarySettingsScreens.kt`, `SmsDeliverReceiver.kt`, `PdDatabase.kt` |
| 20 | App Lock (4-Digit PIN & Biometrics) | **IMPLEMENTED** | `AppLockManager.kt`, `AppLockScreen.kt`, `SecondarySettingsScreens.kt` |
| 21 | Encrypted Local Backup & Restore (`.pdbak`) | **IMPLEMENTED** | `EncryptedBackupManager.kt`, `BackupAndScheduleScreens.kt` |
| 22 | Settings Search, App Info & Navigation Consistency | **PARTIALLY IMPLEMENTED** | `SettingsScreen.kt`, `SecondarySettingsScreens.kt`, `ChatsScreen.kt` |

---

### Detailed Breakdown (1–22)

#### 1. Native SMS Sending, Receiving & Default SMS Role — **PARTIALLY IMPLEMENTED**
- **What works:** Real `SmsManager` multi-part sending (`SmsEngine.kt`), `SMS_DELIVER`/`SMS_RECEIVED` receiver (`SmsDeliverReceiver.kt`), `WAP_PUSH_DELIVER` (`MmsWapPushReceiver.kt`), `HeadlessSmsSendService.kt`, and `DefaultSmsHelper.kt`.
- **Concrete bugs found:**
  1. **Premature draft wipe & false positive haptic/tone (`ConversationScreen.kt:349-370` + `MainActivity.kt:731-738` + `MainViewModel.kt:355-389`):** `executeDispatch()` plays the sent sound, triggers haptics, clears `draftText` and `activeReplyTarget`, calls async `onSendMessage(...)`, and immediately sets `isSendingDispatch = false` on line 369 before `SmsEngine.sendSms()` finishes validating permissions, SIM state, or recipient format. If SMS permission is missing or `SmsEngine` returns `SmsSendResult.Rejected`, the user already heard the sent tone and lost their typed message (and `MainActivity.kt:732-734` doesn't even invoke `onSent()` when missing permission).
  2. **2-second duplicate cooldown bypassed (`MainViewModel.kt:361` + `SmsEngine.kt:150`):** `MainViewModel.sendMessage()` passes a fresh millisecond-timestamp `operationNonce`. In `SmsEngine.kt:150`, the cooldown check is gated by `if (overrideTrackingKey.isNullOrBlank() && operationNonce.isNullOrBlank())`, so `recentSendSignatures` cooldown is skipped on normal sends, while `inFlightSignatures` clears as soon as `SmsManager.sendTextMessage()` returns synchronously.

#### 2. Multi-SIM Selection, Dual-SIM Metadata & Safety Checks — **IMPLEMENTED** *(Live SIM UNVERIFIED)*
- `SimManager.kt` enumerates active subscriptions, checks airplane mode & cellular hardware readiness, and persists `simSlotIndex` + `simDisplayLabel`. Exposed in `SmsSettingsScreen.kt`, `NewMessageScreen.kt`, and `ConversationScreen.kt`.

#### 3. Delivery Reports & Honest Status Representation — **PARTIALLY IMPLEMENTED**
- **What works:** Tracks `QUEUED → SENT → DELIVERED / UNCONFIRMED / FAILED` with per-part bitmasks (`sentPartsMask`, `deliveredPartsMask`) in `SmsStatusReceiver.kt` and `DeliveryReportParser.kt`.
- **Concrete bug found:** In `SmsStatusReceiver.kt:250-264`, `CarrierFailedOrUnavailable` writes `Telephony.Sms.STATUS_FAILED` to the system Android SMS provider while storing `MessageStatus.UNCONFIRMED` locally. Meanwhile `ConversationScreen.kt:660` triggers `messageForDetails` on `UNCONFIRMED` even when displayed with `"Sent"` semantics, creating an inconsistency between system DB state and UI messaging.

#### 4. Attachment Tray (Location Removed, Contact Picker Added) — **IMPLEMENTED**
- Location permissions and UI tile removed (`REPAIR_NOTES.md`, `AndroidManifest.xml`).
- `ConversationScreen.kt:673+` shows a 2×3 tray (`Gallery`, `Camera`, `Video`, `Audio`, `Contact / Phone No.`, `Files`) and `ContactAttachmentSheet.kt` inserts contact name + number into the SMS composer.

#### 5. Direct Calling with `CALL_PHONE` + Dialer Fallback — **IMPLEMENTED**
- `AndroidManifest.xml:23` declares `CALL_PHONE`; `ConversationScreen.kt:335-338` and `NewMessageScreen.kt` request runtime permission and launch `ACTION_CALL` when granted or safely fall back to `ACTION_DIAL` when denied.

#### 6. Conversation Swipe-to-Reply & Structured Quote Display — **IMPLEMENTED**
- Swipe-to-reply gesture (`ConversationScreen.kt:644-652`), reply quote banner, `ReplyProtocol.kt` encoding/decoding, and local Room `message_reply_meta` storage work cleanly with plain-text SMS fallback.

#### 7. Per-Message & Multi-Message Actions + Word Selection — **IMPLEMENTED**
- Long-press action menu supports Copy Text, Select Words to Copy (selectable text dialog), Reply, Message Details, and `"Select multiple messages"` bulk delete with confirmation.

#### 8. Inbox Categories (`All`, `Unread`, `Contacts`, `Groups`, `Alerts & OTP`) — **IMPLEMENTED**
- `Categorizer.kt` classifies conversations accurately into categories with pill tabs and live counts in `ChatsScreen.kt`.

#### 9. Inbox Multi-Select & Thread Context Actions — **PARTIALLY IMPLEMENTED**
- **Concrete bugs found in `ChatsScreen.kt`:**
  1. The multi-select toolbar (`ChatsScreen.kt:502-553`) only supports **Select All**, **Bulk Delete**, and **Cancel** — there are no bulk **Pin**, **Mute**, or **Mark Read/Unread** actions.
  2. Each row defines `var showItemMenu by remember { mutableStateOf(false) }` (`ChatsScreen.kt:562`) and a full `DropdownMenu` (`ChatsScreen.kt:796-874` with Pin, Mute, Mark Read/Unread, Change Avatar, Block, Delete), but `showItemMenu` is never set to `true` because long-press goes straight into multi-select mode—leaving that entire context menu unreachable dead code.

#### 10. Group SMS & Group MMS Conversations — **PARTIALLY IMPLEMENTED**
- **What works:** Full group creation, editing, member management, `GROUP_SMS` (individual SMS per member + per-recipient tracking) and `GROUP_MMS` handoff via `MmsHelper.kt`.
- **Concrete bug found:** In `GroupScreens.kt:1063-1067` + `MainActivity.kt:548-558`, if SMS permissions are not granted when tapping Confirm Send in `GROUP_SMS` mode, `MainActivity` requests permissions, shows a notice, and still calls `onDone()`, which unconditionally clears `draftText = ""` (`GroupScreens.kt:1065`) and wipes the user's unsent group message.

#### 11. Multiple Text (Bulk SMS up to 100 Recipients + Tracking) — **PARTIALLY IMPLEMENTED**
- **What works:** Recipient selection up to 100 contacts/manual numbers, batch `SmsEngine` dispatch, and `GroupAndBulkStatusSync` propagation.
- **Concrete bug found (`MultipleTextScreen.kt:646-680`):** Expanding `"View Recipients"` renders inside a non-scrollable `Column(Modifier.heightIn(max = 220.dp))` and explicitly truncates at `recipients.take(30)` (`+N more recipients`), preventing inspection or error-detail review for recipients 31–100.

#### 12. Scheduled SMS — **IMPLEMENTED** *(Background OEM scheduling UNVERIFIED)*
- Combines `WorkManager` (`ScheduledSmsWorker.kt`) and `AlarmManager` (`ScheduledSmsAlarmReceiver.kt`) with Room persistence (`ScheduledSmsEntity`), SIM preference, cancel/send-now actions, and reboot/lifecycle recovery.

#### 13. Custom Contact & Group Avatars — **IMPLEMENTED**
- Built-in avatar catalog + Photo Picker crop/save (`ContactAvatarRepository.kt`, `ContactAvatarModels.kt`) linked by identity key + normalized phone number.

#### 14. Themes, Fonts, Bubble Styles & Per-Chat Wallpapers — **IMPLEMENTED**
- Live preview before applying (`ThemesScreen.kt`), bubble shapes, font styles/weights/sizes, preset + custom cropped wallpapers globally and per thread (`PdDatabase.kt` migration `3→4`).

#### 15. Send/Receive Audio Tones, Vibration & Haptics — **IMPLEMENTED**
- `MessageTonePlayer.kt` provides 3 built-in styles plus custom `OpenDocument` audio pickers with accessible-URI fallback checks; persisted in DataStore and included in `.pdbak` backups.

#### 16. Incoming SMS Edge Lighting & System Channel Integration — **IMPLEMENTED**
- `EdgeLightingOverlay.kt` renders animated glowing perimeter styles inside the active app window (`MainActivity.kt:194-198`), with a preview button and honest disclaimer (`SecondarySettingsScreens.kt:495-500`) noting OS/OEM lock-screen restrictions.

#### 17. Notifications: High Importance Channel & Quick Reply — **PARTIALLY IMPLEMENTED**
- **What works:** `pd_incoming_sms_v2` channel at `IMPORTANCE_HIGH`, `MessagingStyle` updates on quick-reply success, visible error notifications on failure, and `Mark Read`.
- **Concrete bug found (`NotificationActionReceiver.kt:39-82`):** If a user submits an empty or whitespace-only quick reply (`replyText.isNotEmpty()` is false), `NotificationActionReceiver` neither resets/updates nor cancels the notification, which can leave the notification's `RemoteInput` inline-reply spinner stuck spinning.

#### 18. Smart Links (URLs, Phone Numbers, Calendar Dates) — **PARTIALLY IMPLEMENTED**
- **What works:** Priority-resolved detection (`WEB_URL > CALENDAR_DATE > PHONE_NUMBER`) with anti-OTP and 8-digit-date guards (`SmartLinks.kt:160-187`).
- **Concrete bug & limitation:**
  1. `SmartLinks.kt:101`: Slash-date parsing has identical branches: `if (first > 12) first to (second - 1) else first to (second - 1)`. While this treats all `slashDateRegex` matches as `dd/MM/yyyy` (avoiding US-vs-UK ambiguity bugs when `first <= 12`), the `if/else` itself is redundant dead branching.
  2. No **Email address**, **physical/map address**, or **one-tap OTP Copy** smart chip actions are implemented.

#### 19. Blocked Numbers & Local Spam Filtering — **IMPLEMENTED**
- Blocked numbers hide conversations, filter incoming broadcasts (`SmsDeliverReceiver.kt`) into a separate `Filtered` tab (`SecondarySettingsScreens.kt:527-600`), and suppress notifications. Includes clear Local Filter vs Carrier notice.

#### 20. App Lock (4-Digit PIN & Biometrics) — **IMPLEMENTED**
- Salted PIN verification + `BiometricPrompt` integration (`AppLockManager.kt`, `AppLockScreen.kt`), PIN-verified disable flow (`SecondarySettingsScreens.kt:912-953`), and deep-link deferral until unlocked (`MainActivity.kt:209-219`).

#### 21. Encrypted Local Backup & Restore (`.pdbak`) — **IMPLEMENTED**
- AES-256-GCM + PBKDF2-SHA256 passphrase-encrypted `.pdbak` export/import (`EncryptedBackupManager.kt`) covering preferences, tones, themes, blocked numbers, scheduled messages, and metadata.

#### 22. Settings Search, App Info & Navigation Consistency — **PARTIALLY IMPLEMENTED**
- **What works:** Real-time settings search filter (`SettingsScreen.kt:194-203`), About screen dynamically reading `versionName` (`SecondarySettingsScreens.kt:963-969`), Help & Support cards.
- **Concrete bugs found:**
  1. `SettingsScreen.kt:178`: Hardcodes `"Version 1.0 • Developer: Philipo Dickson"` instead of reading the installed package `versionName`.
  2. `ChatsScreen.kt:308-315`: `Modifier.weight(1f)` on `"PD MESSAGES"` pushes `HeaderUpdatePulseBadge` all the way to the right edge next to the search icon instead of keeping it visually paired beside the app title.

---

## 6. Section C — Requirement 23: Smart GitHub Release Update System Audit

**Status:** **PARTIALLY IMPLEMENTED** in Current Workspace | **NOT PRESENT** in `v1.0.0`

### What Is Implemented
- **GitHub API Client (`GitHubReleaseClient.kt`):** Queries `philipo618/PD-MESSAGES-NEW` (`/releases/latest` with fallback to `/releases?per_page=10`), filters out drafts/prereleases, downloads APK over HTTPS only (redirect limit 5, HTTPS-only redirect enforcement, byte-count completeness validation).
- **APK Security Verifier (`ApkVerifier.kt`):** Checks file size & ZIP `PK` magic bytes, computes streaming SHA-256, validates `packageName == context.packageName`, prevents downgrades (`archiveVersionCode > installedVersionCode`), extracts signing certificate digests, compares against currently installed app signature AND hardcoded expected certificate SHA-256 (`46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`).
- **In-App Update UI (`UpdateScreen.kt`) & Worker (`UpdateCheckWorker.kt`):** Displays Installed vs Latest version cards, release date, changelog bullets, APK size, live download progress bar, error states, `"Later"` snooze (`skippedUpdateTag`), and FileProvider package-installer launch (including `ACTION_MANAGE_UNKNOWN_APP_SOURCES` check on Android 8+).

### Remaining Gaps in Requirement 23
1. **No Background Notification When Update Is Found (`UpdateManager.kt` + `UpdateCheckWorker.kt`):** Both `UpdateManager.start()` and `UpdateCheckWorker.doWork()` only update an in-memory `StateFlow` (`_uiState`). There is **no** `NotificationHelper` call to post an Android system notification when a newer version is discovered in the background.
2. **Optional Checksum Bypass If Release Lacks `.sha256` Asset (`UpdateManager.kt:193-198`):** `expectsSha` is `false` if a GitHub release does not provide an inline digest or `.sha256` asset, allowing SHA-256 verification to be skipped (signing certificate check still runs).
3. **Version Name Comparison Risk (`UpdateManager.kt:54, 130` vs `app/build.gradle.kts:21`):** Workspace declares `1.1`, whereas next planned release is `1.0.1` (addressed in Section 3).
4. **Clean `v1.0.0` Baseline Lacks All Update Code:** Confirmed via inspection of `PD_MESSAGES_PreRepair_Backup.zip`.

---

## 7. Section D — Technical Infrastructure Audit

- **Manifest & Permissions (`AndroidManifest.xml`):** Declares SMS/MMS/WAP push, `READ_CONTACTS`, `READ_PHONE_STATE`, `READ_PHONE_NUMBERS`, `CALL_PHONE`, `INTERNET`, `ACCESS_NETWORK_STATE`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS`, `VIBRATE`, `USE_BIOMETRIC`, `CAMERA`, `SCHEDULE_EXACT_ALARM`, and `FileProvider` (`${applicationId}.fileprovider`). Location permissions are cleanly removed.
- **Room Database (`PdDatabase.kt`):** Version `5` with explicit non-destructive migrations `1→2`, `2→3`, `3→4`, `4→5` (`UPDATE local_message_status SET status = 'UNCONFIRMED' WHERE status = 'DELIVERY_UNAVAILABLE'`, plus group & bulk tables).
- **CI/CD Workflow (`.github/workflows/android-build.yml`):**
  - Uses Java 21, SDK 36 / build-tools `36.1.0`, repository Gradle wrapper (`gradlew`).
  - Validates all 4 signing secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`) and tests key unlock before Gradle runs.
  - Dynamically injects `KEY_ALIAS` on the CI runner, runs `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`.
  - Verifies package ID (`com.aistudio.pdmessages.pdxsmq`), `versionCode >= 2`, `apksigner` SHA-256 (`46d860...6b7629c`) and SHA-1 (`0603df...20e45`), generates `.sha256` checksum files, and uploads artifacts.
- **Automated Test Suite (`app/src/test/java/com/example/`):** 10 unit/Robolectric test files present (`MasterPromptFeatureTest.kt`, `SmartUpdateVerificationTest.kt`, `RepairEnhancementVerificationTest.kt`, `GroupAndBulkFeatureTest.kt`, `SmsEngineAndSimAuditTest.kt`, `ContactAvatarAuditTest.kt`, `PdCoreUnitTest.kt`, `PdMessagesTest.kt`, `ExampleRobolectricTest.kt`, `ExampleUnitTest.kt`).

---

## 8. Section E — Consolidated Code Bugs & Fix Targets

| Priority | Severity | Location | Exact Issue | Fix Summary |
|---:|---|---|---|---|
| 1 | **Blocker** | `app/build.gradle.kts:20-21`, `UpdateManager.kt:54,360` | `versionName = "1.1"` conflicts with planned `v1.0.1` (`1.1 > 1.0.1`) | Align `versionCode` & `versionName` (`1.0.1` or `1.1.0`) consistently across Gradle, fallback, and Release tag |
| 2 | **High** | `ConversationScreen.kt:349-370`, `MainActivity.kt:731-738`, `MainViewModel.kt:355-389` | Draft & reply cleared and sent tone/haptic played before permission/SIM/dispatch validation; `isSendingDispatch` resets synchronously | Clear draft + play tone only inside `onSent` callback after `Dispatched`, and reset `isSendingDispatch` on both `Dispatched` and `Rejected` |
| 3 | **High** | `GroupScreens.kt:1063-1067`, `MainActivity.kt:548-558` | Group SMS clears `draftText` even when SMS permission was denied | Only clear `draftText` on confirmed send start, not on missing-permission `onDone()` |
| 4 | **High** | `MainViewModel.kt:361`, `SmsEngine.kt:150` | Passing fresh timestamp `operationNonce` bypasses the 2-second `recentSendSignatures` duplicate-send cooldown | Enforce `recentSendSignatures` cooldown properly or gate double-tap cooldown separately from unique `operationNonce` |
| 5 | **Medium** | `UpdateManager.kt`, `UpdateCheckWorker.kt`, `NotificationHelper.kt` | Background update check updates `StateFlow` only; no system notification posted | Add `NotificationHelper.postAppUpdateAvailableNotification(...)` triggered once per new tag |
| 6 | **Medium** | `NotificationActionReceiver.kt:39` | Blank/whitespace quick-reply leaves notification spinner hanging without update/cancel | Handle blank `replyText` by refreshing/cancelling the notification cleanly |
| 7 | **Medium** | `MultipleTextScreen.kt:646-680` | `"View Recipients"` truncates at `recipients.take(30)` in non-scrollable `Column` | Make recipient status list scrollable (`LazyColumn` / vertical scroll) without dropping items 31–100 |
| 8 | **Medium** | `ChatsScreen.kt:502-553, 562, 796-874` | Multi-select toolbar only supports Delete; per-row `DropdownMenu` (`showItemMenu`) is unreachable dead code | Add Pin/Mute/Mark Read to multi-select toolbar and expose per-row overflow/menu trigger |
| 9 | **Low** | `SettingsScreen.kt:178` | Hardcoded `"Version 1.0 • Developer: Philipo Dickson"` | Read `versionName` dynamically from `PackageManager` (like `AboutScreen`) |
| 10 | **Low** | `SmsStatusReceiver.kt:262`, `ConversationScreen.kt:660` | `CarrierFailedOrUnavailable` writes `STATUS_FAILED` to Android provider while UI treats `UNCONFIRMED` as `"Sent"` | Align system SMS provider status update with `UNCONFIRMED` semantics |
| 11 | **Low** | `SmartLinks.kt:101` | Identical `if/else` branches in slash-date parsing; no Email / Map / OTP Copy actions | Clean up date branch; optionally add Email / Map / OTP Copy chips |
| 12 | **Low** | `ChatsScreen.kt:308-315` | `weight(1f)` on `"PD MESSAGES"` pushes update badge away from logo/title | Keep `HeaderUpdatePulseBadge` anchored beside title using `Spacer(Modifier.weight(1f))` before search |

---

## 9. Section F — Recommended Execution Plan for `v1.0.1`

1. **Resolve Versioning & Display:** Decide canonical version (`1.0.1` vs `1.1`) in `app/build.gradle.kts`, update `SettingsScreen.kt:178` to display dynamic `versionName`, and check CI rule `VER_CODE >= 2` (`.github/workflows/android-build.yml:353`).
2. **Fix Dispatch Reliability & UI Bugs:** Apply Priority 2–12 fixes above (`ConversationScreen`, `GroupScreens`, `MainActivity`, `MainViewModel`, `SmsEngine`, `NotificationActionReceiver`, `MultipleTextScreen`, `ChatsScreen`, `SmartLinks`, `SmsStatusReceiver`).
3. **Complete Background Update Alerting:** Wire `NotificationHelper` into `UpdateManager` so periodic `UpdateCheckWorker` notifies users when a new GitHub Release is published.
4. **Verify Build & Tests:** Run unit/Robolectric tests (`gradle :app:testDebugUnitTest`) and APK compilation (`compile_applet`).
5. **Push to GitHub & Publish Release:** Sync workspace changes to `philipo618/PD-MESSAGES-NEW` (`main`), verify green GitHub Actions run, and publish a GitHub Release containing the signed `.apk` and `.apk.sha256` from the workflow artifacts.
6. **Physical Device QA:** Test clean install, upgrade install over prior release, real dual-SIM SMS/MMS/delivery reports, quick-reply, and in-app update download/install flow on real hardware.
