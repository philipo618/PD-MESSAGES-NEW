# PD MESSAGES — Complete Engineering Repair, Enhancement & Release Validation Final Report

**Generated:** 2026-12-03  
**Application Name:** PD MESSAGES (`com.aistudio.pdmessages.pdxsmq`, namespace `com.example`)  
**Developer:** Philipo Dickson  
**GitHub Repository:** `philipo618/PD-MESSAGES-NEW` (branch `main`)  
**Prepared Release Identity:** `versionCode = 3`, `versionName = "1.1.1"`  
**Primary Physical Target Device:** Samsung Galaxy S9 Plus (Android 10)  

---

## A. Summary

### What Was Repaired
- **SMS Dispatch, Draft Preservation & Group Send Flows:** Draft text, active reply targets, sent tones, and outgoing haptics are now cleared/triggered only inside confirmed dispatch acceptance callbacks (`onSent(accepted == true)` / `onDone(accepted == true)`). Missing permissions or rejected sends preserve user drafts and reply context.
- **Duplicate-Send Cooldown Bypass:** `SmsEngine.kt` now enforces the 2-second duplicate-send cooldown (`DUPLICATE_COOLDOWN_MS`) on normal sends regardless of fresh per-attempt `operationNonce` values.
- **Delivery Status Alignment:** `DeliveryReportParser.kt`, `SmsStatusReceiver.kt`, `SmsRepository.kt`, and `ConversationScreen.kt` map permanent carrier errors (`TP-ST >= 0x40` / `3gpp2 errorClass == 3`) to `FAILED`, and missing/unconfirmed PDUs to `UNCONFIRMED` (`STATUS_NONE` / honest UI wording rather than labeling unconfirmed messages as confirmed failures).
- **Background Notification Suppression & Blank Quick Reply Spinner:** `ActiveChatTracker.kt` now tracks `isAppForeground` (`ON_RESUME`/`ON_PAUSE` in `MainActivity.kt`) so notifications are not suppressed when the app is backgrounded or the phone is locked. Blank/whitespace `RemoteInput` replies in `NotificationActionReceiver.kt` silently re-post (`onlyAlertOnce = true`, `vibrate = false`, `soundEnabled = false`) to clear Android's stuck inline-reply loading spinner without sending an SMS.
- **Direct Chat & Contacts Navigation:** Tapping an SMS notification, launching `smsto:`/`sms:`/`mms:`/`mmsto:` from Phone/Contacts (`ACTION_SENDTO`/`ACTION_VIEW`/`ACTION_SEND`), or tapping a Background Update notification now navigates directly to the target conversation/composer or `ApplicationUpdate` screen after `Splash` and `AppLockGate`.
- **Version Identity Conflict:** Resolved the baseline conflict (`1.1` vs planned `v1.0.1` vs hardcoded `"1.0"`) by monotonically setting `versionCode = 3`, `versionName = "1.1.1"` in `app/build.gradle.kts`, and updating `SettingsScreen.kt` and `AboutScreen` to read the installed version dynamically via `PackageManager` / `BuildConfig.VERSION_NAME`.
- **Inbox Multi-Select & Row Context Menu (`ChatsScreen.kt`):** Exposed reachable per-row `MoreVert` overflow menus (`chat_item_menu_*`) and expanded the multi-select toolbar with bulk **Pin/Unpin**, **Mute/Unmute**, **Mark Read/Unread**, **Select All**, **Delete**, and **Cancel**.
- **Header Update Pulse Positioning (`ChatsScreen.kt`):** Positioned `HeaderUpdatePulseBadge` (`header_update_pill`) directly beside `"PD MESSAGES"` instead of allowing a weighted title to push it next to the Search icon.
- **Bulk Recipient List Truncation (`MultipleTextScreen.kt`):** Replaced `recipients.take(30)` with a bounded scrollable `LazyColumn` (`multiple_text_recipients_list`) displaying up to all 100 recipients with individual tracking status and error details.
- **Smart Links (`SmartLinks.kt`):** Cleaned redundant `if/else` slash-date parsing branches while preserving date accuracy and anti-OTP phone number guards.

### What Was Enhanced
- **Notification Channels & Lock-Screen Privacy (`NotificationHelper.kt`):** Added 4 high-importance `CATEGORY_MESSAGE` channels (`pd_incoming_sms_v2`, `pd_incoming_sms_novib_v2`, `pd_incoming_sms_silent_v2`, `pd_incoming_sms_muted_v2`), `pd_delivery_reports`, and `pd_app_updates`, alongside `MessagingStyle` and redacted `setPublicVersion` lock-screen summaries matching the user's `notificationShowPreview` setting.
- **Audio, Vibration & Haptic Controls (`MessageTonePlayer.kt`, `SecondarySettingsScreens.kt`, `PreferencesRepository.kt`, `EncryptedBackupManager.kt`):** Added `playbackLock` with `stopPlayback()` to prevent overlapping audio or resource leaks, DND interruption-filter audio suppression, `triggerIncomingVibration`, persistent `outgoingHapticEnabled` preference (included in `.pdbak` encrypted backups), `"Restore Default"` buttons for sent/received tones, Samsung One UI Edge Lighting instructions, and a direct OS notification channel settings button.
- **Smart Links Expansion (`SmartLinks.kt`, `SmartLinkText.kt`):** Added **Email** (`mailto:`), **Physical Address** (`geo:`), and clickable **Copy OTP Code** chips (`copy_otp_chip_*`).
- **Smart Auto Update Reliability (`UpdateManager.kt`, `UpdateCheckWorker.kt`, `.github/workflows/android-build.yml`):** Added persistent DataStore caching (`cachedAvailableReleaseJson`) across restarts, once-per-tag background update notifications (`lastNotifiedUpdateTag`), mandatory SHA-256 verification (`requireSha256 = true` + pre-download checksum requirement), WorkManager coroutine `checkForUpdatesSuspend(false)` with exponential retry backoff, stale cached APK cleanup, and an automated conditional `publish-release` job in GitHub Actions.

### What Was Newly Added
- `app/src/main/java/com/example/telephony/PdDeepLinkParser.kt` — Parses notification extras, `sms:`/`smsto:`/`mms:`/`mmsto:` URIs, `ACTION_SEND`, and `ROUTE_APPLICATION_UPDATE` into typed `PdLaunchTarget` destinations.
- `app/src/test/java/com/example/PdDeepRepairRegressionTest.kt` — 15 regression tests covering dispatch acceptance/rejection, duplicate cooldown, carrier failure PDU status, blank/valid `RemoteInput`, lock-screen privacy, deep links, tone persistence/backup/defaults, update pulse placement, inbox bulk actions, dynamic version display, 45+ bulk recipient scrolling, OTP/Email/Address Smart Links, update caching, notification deduplication, and mandatory SHA-256 enforcement.

### What Was Preserved
- `applicationId = "com.aistudio.pdmessages.pdxsmq"` and `namespace = "com.example"`.
- Native Kotlin, Jetpack Compose, Material 3 UI, existing 15 themes, fonts, bubble styles, per-chat wallpapers, custom avatars, App Lock (PIN + biometrics), encrypted `.pdbak` backups, dual-SIM logic, scheduled SMS, group SMS/MMS, and real `SmsManager` telephony integration (no Firebase, no cloud backend, no fake SMS simulation).
- Room Database schema version `5` and all non-destructive migrations (`1→2→3→4→5`).
- Pinned release signing certificate identity (`SHA-256: 46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`, `SHA-1: 0603dfaa7e79a554069298ea9b12acc072a20e45`) and GitHub Actions signing secrets.

---

## B. Feature Status Table (Requirements 1–22 & Requirement 23)

All 12 consolidated audit bugs from `PD_MESSAGES_AUDIT_REPORT.md` are resolved inside their corresponding requirement rows below.

| # | Requirement Area | Previous Status | Changes Made | Files Modified / Added | Tests Performed | Current Status | Physical-Device Verification Required? |
|---:|---|---|---|---|---|---|---|
| 1 | Native SMS sending, receiving & default SMS role | Partially Implemented | Fixed early draft clear & false-positive tone/haptic before dispatch acceptance; enforced 2s cooldown regardless of `operationNonce` (Audit Bugs 2, 4) | `SmsEngine.kt`, `ConversationScreen.kt`, `MainViewModel.kt`, `MainActivity.kt` | `PdDeepRepairRegressionTest`, `SmsEngineAndSimAuditTest`, `MasterPromptFeatureTest` | Working in JVM/Robolectric tests; live SIM RF dispatch pending hardware | **Yes** (real SIM send/receive on Galaxy S9+) |
| 2 | Multi-SIM selection, dual-SIM metadata & safety checks | Implemented | Preserved SIM resolution, airplane-mode/SIM-ready checks, and Quick Reply subscription forwarding | `SimManager.kt`, `NotificationActionReceiver.kt`, `SmsSettingsScreen.kt` | `SmsEngineAndSimAuditTest`, `PdDeepRepairRegressionTest` | Implemented & tested with Robolectric shadows | **Yes** (dual-SIM hardware / carrier routing) |
| 3 | Delivery reports & honest status representation | Partially Implemented | Aligned permanent carrier failures (`TP-ST >= 0x40` / CDMA class 3 → `FAILED`) vs missing/unconfirmed PDU → `UNCONFIRMED` & consistent provider/UI state (Audit Bug 10) | `DeliveryReportParser.kt`, `SmsStatusReceiver.kt`, `SmsRepository.kt`, `ConversationScreen.kt` | `PdDeepRepairRegressionTest`, `PdCoreUnitTest` | Working in unit/Robolectric tests | **Yes** (live carrier SMSC delivery PDU) |
| 4 | Attachment tray (location removed, contact picker added) | Implemented | Preserved zero-location attachment tray & contact picker integration | `ConversationScreen.kt`, `ContactAttachmentSheet.kt` | `MasterPromptFeatureTest` | Working & preserved | Recommended sanity check |
| 5 | Direct calling with `CALL_PHONE` + dialer fallback | Implemented | Preserved permission request + `ACTION_CALL`/`ACTION_DIAL` fallback and deep-link compatibility | `ConversationScreen.kt`, `NewMessageScreen.kt`, `MainActivity.kt` | `MasterPromptFeatureTest` | Working & preserved | Recommended sanity check |
| 6 | Swipe-to-reply & structured reply quotes | Implemented | Fixed reply target preservation when dispatch is rejected | `ConversationScreen.kt`, `MainViewModel.kt`, `ReplyProtocol.kt` | `MasterPromptFeatureTest`, `PdDeepRepairRegressionTest` | Working & verified in Compose/Robolectric | No (verified in UI tests) |
| 7 | Per-message & multi-message actions + word selection | Implemented | Preserved action sheet, word-copy selector, and bulk message deletion | `ConversationScreen.kt` | `MasterPromptFeatureTest`, `RepairEnhancementVerificationTest` | Working & verified | No |
| 8 | Inbox categories (`All`, `Unread`, `Contacts`, `Groups`, `Alerts & OTP`) | Implemented | Preserved classification & badge counts; integrated with Smart Links/OTP extraction | `ChatsScreen.kt`, `Categorizer.kt` | `PdCoreUnitTest`, `PdMessagesTest` | Working & verified | No |
| 9 | Inbox multi-select & thread context actions | Partially Implemented | Added bulk Pin/Unpin, Mute/Unmute, Mark Read/Unread, Select All & Delete; exposed reachable per-row `MoreVert` menu (`chat_item_menu_*`) (Audit Bug 8) | `ChatsScreen.kt`, `SmsRepository.kt`, `MainViewModel.kt`, `MainActivity.kt` | `PdDeepRepairRegressionTest` (Compose UI assertions) | Working & verified in UI tests | **Yes** (manual UX check with real threads) |
| 10 | Group SMS & Group MMS conversations | Partially Implemented | Fixed Group SMS draft preservation when SMS permission is missing; surfaced `CarrierMmsBlocked` notices (Audit Bug 3) | `GroupScreens.kt`, `MainActivity.kt`, `GroupAndBulkRepository.kt` | `PdDeepRepairRegressionTest`, `GroupAndBulkFeatureTest` | Working in tests | **Yes** (real Group MMS carrier APN behavior) |
| 11 | Bulk SMS up to 100 recipients & status tracking | Partially Implemented | Replaced `take(30)` truncation with scrollable `LazyColumn` showing up to all 100 recipients and per-recipient errors (Audit Bug 7) | `MultipleTextScreen.kt` | `PdDeepRepairRegressionTest` (45-item scroll check), `GroupAndBulkFeatureTest` | Working & verified in Compose tests | **Yes** (real multi-recipient carrier throttling check) |
| 12 | Scheduled SMS & persistence | Implemented | Preserved WorkManager + AlarmManager + Room persistence + reboot recovery; verified Room migrations `1..5` | `ScheduledSmsWorker.kt`, `ScheduledSmsAlarmReceiver.kt`, `PdDatabase.kt` | `MasterPromptFeatureTest` | Working in JVM tests | **Yes** (Android 10 / One UI Doze & battery optimization test) |
| 13 | Custom contact & group avatars | Implemented | Preserved catalog avatars + Photo Picker crop/save | `ContactAvatarRepository.kt`, `ContactAvatarModels.kt`, `ContactsScreen.kt` | `ContactAvatarAuditTest` (7 tests) | Working & verified | No |
| 14 | Themes, fonts, bubble styles & per-chat wallpapers | Implemented | Preserved all 15 themes, typography, bubbles, and Room per-chat wallpapers | `ThemesScreen.kt`, `CustomizationScreen.kt`, `WallpaperRepository.kt` | `RepairEnhancementVerificationTest` | Working & verified | No |
| 15 | Send/receive audio tones, vibration & haptics | Implemented | Added `playbackLock` / `stopPlayback()`, DND audio suppression, `outgoingHapticEnabled`, `triggerIncomingVibration`, `"Restore Default"` actions & backup field | `MessageTonePlayer.kt`, `PreferencesRepository.kt`, `EncryptedBackupManager.kt`, `SecondarySettingsScreens.kt`, `MainActivity.kt` | `PdDeepRepairRegressionTest` | Working in Robolectric/unit tests | **Yes** (real speaker, Ringer/DND, vibrator hardware) |
| 16 | Incoming SMS Edge Lighting & system channels | Implemented | Added 4 `CATEGORY_MESSAGE` channels + One UI Galaxy S9+ system Edge Lighting instructions & channel shortcut; kept honest in-app vs screen-off distinction | `NotificationHelper.kt`, `SecondarySettingsScreens.kt`, `EdgeLightingOverlay.kt` | `PdDeepRepairRegressionTest`, `RepairEnhancementVerificationTest` | Implemented with accurate OEM guidance | **Yes** (Samsung Galaxy S9+ screen-off Edge Lighting opt-in) |
| 17 | Notifications: high importance, lock screen, quick reply & direct routing | Partially Implemented | Fixed `ActiveChatTracker` background suppression, blank `RemoteInput` spinner clear (`onlyAlertOnce`), `FLAG_MUTABLE` quick reply, lock-screen `setPublicVersion`, and direct chat/Contacts `smsto:` routing (Audit Bug 6) | `ActiveChatTracker.kt`, `NotificationHelper.kt`, `NotificationActionReceiver.kt`, `PdDeepLinkParser.kt`, `HeadlessSmsSendService.kt`, `NewMessageScreen.kt`, `MainActivity.kt`, `Routes.kt` | `PdDeepRepairRegressionTest` | Working & verified in Robolectric | **Yes** (Galaxy S9+ shade Quick Reply, lock screen & Contacts app tap) |
| 18 | Smart Links (URL, Email, Address, Date, Phone, OTP Copy) | Partially Implemented | Cleaned redundant slash-date `if/else`, added Email (`mailto:`), Physical Address (`geo:`), and clickable `"Copy code"` OTP chips while preserving anti-OTP phone guards (Audit Bug 11) | `SmartLinks.kt`, `SmartLinkText.kt` | `PdDeepRepairRegressionTest`, `PdCoreUnitTest` | Working & verified | Recommended launcher intent check (`mailto:`, `geo:`) |
| 19 | Blocked numbers & local spam filtering | Implemented | Preserved Room blocked-number table, receiver filtering & notification suppression | `SmsDeliverReceiver.kt`, `SecondarySettingsScreens.kt` | `PdMessagesTest` | Working & verified | Recommended carrier/SMS test |
| 20 | App Lock (4-digit PIN & biometrics) | Implemented | Preserved PIN + Biometric gate and deep-link deferral until unlocked | `AppLockManager.kt`, `AppLockScreen.kt`, `MainActivity.kt` | `MasterPromptFeatureTest` | Working & verified | **Yes** (hardware biometric sensor + deep link after unlock) |
| 21 | Encrypted local backup & restore (`.pdbak`) | Implemented | Added `outgoingHapticEnabled` serialization inside AES-256-GCM `.pdbak` payload | `EncryptedBackupManager.kt`, `PreferencesRepository.kt` | `PdDeepRepairRegressionTest`, `MasterPromptFeatureTest` | Working & verified | Recommended device storage restore check |
| 22 | Settings search, app info & navigation consistency | Partially Implemented | Fixed hardcoded `"Version 1.0"`, synchronized `AboutScreen`/`SettingsScreen` to dynamic `versionName`, anchored update pulse badge beside title (Audit Bugs 1, 9, 12) | `app/build.gradle.kts`, `SettingsScreen.kt`, `SecondarySettingsScreens.kt`, `ChatsScreen.kt` | `PdDeepRepairRegressionTest`, `RepairEnhancementVerificationTest` | Working & verified | No |
| 23 | Smart Auto Update System | Partially Implemented (`v1.1`) / Not Present (`v1.0.0`) | Resolved version conflict (`3 / "1.1.1"`), persisted discovered releases in DataStore, added once-per-tag background notification, enforced mandatory SHA-256 verification, awaited worker retry/backoff, and added CI `publish-release` job (Audit Bugs 1, 5) | `GitHubReleaseModels.kt`, `UpdateManager.kt`, `UpdateCheckWorker.kt`, `PreferencesRepository.kt`, `NotificationHelper.kt`, `.github/workflows/android-build.yml`, `app/build.gradle.kts` | `PdDeepRepairRegressionTest`, `SmartUpdateVerificationTest` | Implemented & unit/Robolectric verified; live GitHub Release end-to-end unexecuted | **Yes** (live GitHub Release + unknown-sources prompt + PackageInstaller upgrade on Galaxy S9+) |

---

## C. Notification Verification

1. **Notification Panel Quick Reply (`NotificationActionReceiver.kt` + `NotificationHelper.kt`):**
   - Each incoming conversation uses a stable, normalized per-address notification ID (`notificationIdForAddress(address)`) and distinct request codes/URIs (`pdnotif://sms/<address>/<id>/quick_reply`), preventing cross-conversation collisions.
   - `buildQuickReplyAction(...)` attaches `RemoteInput(KEY_QUICK_REPLY)` with `PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE` on Android 12+ (`API 31+`) and `FLAG_UPDATE_CURRENT` on Android 10 (API 29) and older.
   - `NotificationActionReceiver` uses `goAsync()` + IO coroutine to validate replies:
     - **Blank/whitespace reply:** Does **not** send an SMS; silently re-posts the notification (`onlyAlertOnce = true`, `vibrate = false`, `soundEnabled = false`) preserving the message preview so Android clears the stuck inline-reply loading spinner.
     - **Valid reply:** Dispatches via `SmsEngine.sendSms(...)` using the incoming notification's `subscriptionId` (or user default SIM). On `Dispatched`, marks the thread read (when default SMS app), refreshes `SmsRepository`, and updates the notification via `postQuickReplySuccessNotification(...)` in silent `MessagingStyle` (`You` + sender messages). On `Rejected` or exception, updates the notification via `postQuickReplyFailureNotification(...)` with an honest failure reason and keeps the Reply action available for retry.

2. **Lock-Screen Notifications (`NotificationHelper.kt` + `ActiveChatTracker.kt`):**
   - `ActiveChatTracker` tracks `isAppForeground` (`ON_RESUME` / `ON_PAUSE` in `MainActivity.kt`). `isChatActive(address)` returns `false` whenever the app is backgrounded or locked, ensuring incoming SMS alerts are not silently suppressed.
   - Incoming channels use `NotificationManager.IMPORTANCE_HIGH` with `NotificationCompat.CATEGORY_MESSAGE`, `PRIORITY_HIGH`, cyan lights (`enableLights(true)`), and `VISIBILITY_PRIVATE` default lockscreen visibility.
   - `setPublicVersion(publicSummary)` renders a redacted summary (`"PD MESSAGES"` / `"New SMS message received"`) when `showPreview = false` (`VISIBILITY_PRIVATE`), or full preview (`VISIBILITY_PUBLIC`) when enabled—subject to Android's system-wide lock-screen privacy toggle and Do Not Disturb settings. No abusive `fullScreenIntent` is used.

3. **Samsung Edge Lighting Compatibility (`EdgeLightingOverlay.kt` + `NotificationHelper.kt` + `SecondarySettingsScreens.kt`):**
   - In-app `EdgeLightingOverlay` animates around the PD MESSAGES screen when open.
   - Backgrounded/system incoming SMS alerts post on `IMPORTANCE_HIGH` `CATEGORY_MESSAGE` channels compatible with Samsung Edge Lighting.
   - `SecondarySettingsScreens.kt` states honestly that an in-app overlay cannot wake/illuminate a powered-off screen on its own, provides Samsung Galaxy S9+ (Android 10 / One UI) setup steps (*Android Settings -> Display -> Edge screen -> Edge lighting -> Choose apps*, with Alerting/Pop-up enabled), and provides a direct `"System Notification Sound & Channel Settings"` shortcut (`ACTION_CHANNEL_NOTIFICATION_SETTINGS`).

4. **Notification Tap Opens Exact Chat (`NotificationHelper.kt` + `PdDeepLinkParser.kt` + `MainActivity.kt`):**
   - Notification body `PendingIntent` targets `MainActivity` with `EXTRA_OPEN_ROUTE = ROUTE_CONVERSATION`, `EXTRA_ADDRESS`, `EXTRA_THREAD_ID`, unique `pdnotif://sms/.../open` data URI, and `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_SINGLE_TOP`.
   - `MainActivity` observes `currentBackStackEntryAsState()` and defers pending navigation until `Splash` completes and `AppLockGate` unlocks, then navigates directly to `Route.Conversation(...)` (`launchSingleTop = true`).

5. **Contacts & Phone App Message Actions (`PdDeepLinkParser.kt` + `AndroidManifest.xml` + `MainActivity.kt` + `HeadlessSmsSendService.kt`):**
   - `PdDeepLinkParser.parseIntent(...)` parses `ACTION_SENDTO`, `ACTION_VIEW`, and `ACTION_SEND` across `sms:`, `smsto:`, `mms:`, and `mmsto:` URIs, URI-decodes recipient numbers (`?body=` / `?sms_body=` / `EXTRA_TEXT`), and returns `OpenConversation(address, -1L, initialDraft)` directly when a recipient is provided or `OpenNewMessage(initialDraft)` when omitted.
   - `HeadlessSmsSendService` also URI-decodes quick-respond incoming call numbers before sending.

---

## D. Sound Settings

In `SecondarySettingsScreens.kt`, `MessageTonePlayer.kt`, `PreferencesRepository.kt`, and `MainActivity.kt`:
- **Incoming Message Sound:** Toggle on/off (`notif_chat_incoming_sound_switch`), choose from built-in tones (`Gentle Bell`, `Soft Chime`, `Classic Alert`, `Digital Ping`, `System Notification`) or `Custom Audio` (`OpenDocument` audio picker with URI accessibility check & safe default fallback), live **Preview** (`preview_received_tone_btn`), and **Restore Default** (`restore_default_received_tone_btn` -> `BELL_DROP`, clears custom URI).
- **Outgoing Message Sound:** Toggle on/off (`notif_sent_sound_switch`), choose from built-in tones (`Crisp Chime`, `Soft Pop`, `Classic Confirm`, `Digital Blip`, `System Default`) or `Custom Audio`, live **Preview** (`preview_sent_tone_btn`), and **Restore Default** (`restore_default_sent_tone_btn` -> `CHIME`, clears custom URI).
- **Vibration & Haptics:** Independent toggles for Incoming Notification Vibration, Outgoing Send Vibration / Haptic Feedback (`outgoing_haptic_switch`), and incoming haptic waveform helper (`triggerIncomingVibration`).
- **Playback Safety & System Respect:**
  - `playbackLock` + `stopPlayback()` ensures at most one `Ringtone` or `ToneGenerator` is active at any time (canceling prior playback cleanly and releasing resources).
  - `isAudioMutedBySystem()` suppresses playback when ringer mode is silent/vibrate or Android DND is `INTERRUPTION_FILTER_NONE` / `INTERRUPTION_FILTER_ALARMS`.
  - Sent tone and outgoing haptic execute only after `SmsEngine` confirms dispatch (`onSent(true)`), never on previews or rejected sends.

---

## E. Smart Auto Update

- **Update Discovery:** `UpdateManager` checks `philipo618/PD-MESSAGES-NEW` via `GitHubReleaseClient` (`/releases/latest` with fallback to non-draft/non-prerelease entries in `/releases`), throttled to 6-hour automatic intervals (`AUTO_CHECK_MIN_INTERVAL_MS`), triggered on app startup, connectivity restoration, and 24-hour periodic `UpdateCheckWorker` (`NetworkType.CONNECTED`, exponential retry backoff when network/API fails). Discovered releases serialize to DataStore (`cachedAvailableReleaseJson`) across restarts.
- **Green Pulse Indicator (`ChatsScreen.kt`):** `HeaderUpdatePulseBadge` (`header_update_pill`) sits directly beside `"PD MESSAGES"`, displays only when a newer valid un-snoozed release is cached/discovered, and taps directly into `Route.ApplicationUpdate`.
- **Background Update Notification (`UpdateManager.kt` + `NotificationHelper.kt`):** Posts once per newly discovered tag (`lastNotifiedUpdateTag`) on channel `pd_app_updates` when `!manual`, respecting `notificationsEnabled`, `POST_NOTIFICATIONS`, and `skippedUpdateTag`. Tapping it routes directly to `ApplicationUpdate`; choosing `"Later"` cancels the notification and suppresses re-prompting for that tag.
- **APK Download, SHA-256 & Certificate Verification:** Enforces HTTPS downloads & redirects with byte-count checks inside `cacheDir/updates` (cleaning stale APKs). `startDownloadAndVerify` resolves the expected SHA-256 before downloading and **aborts safely if missing (`requireSha256 = true`)**. `DefaultApkVerifier` validates ZIP `PK` magic bytes, streaming SHA-256 match, package ID (`com.aistudio.pdmessages.pdxsmq`), monotonic `versionCode > installedVersionCode`, and pinned signing certificate SHA-256 (`46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c`).
- **Installation Flow:** Checks `canRequestPackageInstalls()` (routing to `ACTION_MANAGE_UNKNOWN_APP_SOURCES` when needed), uses `${applicationId}.fileprovider`, resolves Android's package installer, and launches `ACTION_VIEW` for explicit user confirmation. `refreshInstalledVersion()` clears the update prompt once upgraded.
- **Version Compatibility:** `versionCode = 3`, `versionName = "1.1.1"` cleanly upgrades both original `v1.0.0` (`versionCode = 1`, `versionName = "1.0"`) and workspace `v1.1` (`versionCode = 2`, `versionName = "1.1"`). Note: `v1.0.0` has no built-in updater and requires one manual upgrade to `v1.1.1`; future releases (`v1.1.2+` / `versionCode >= 4`) will then auto-discover.
- **GitHub Release CI (`.github/workflows/android-build.yml`):** Packages `PD-MESSAGES-v${VER_NAME}.apk` + `.sha256`, exports outputs, and provides a conditional `publish-release` job (`workflow_dispatch` with `publish_release = true`, `contents: write`) using `gh release create/upload`.

---

## F. Build and Test Results

1. **Unit & Robolectric Test Suite (`gradle :app:testDebugUnitTest`):**
   - **PASSED — 75 tests across 11 suites, 0 failures, 0 errors, 0 skipped.**
   - Suites: `PdDeepRepairRegressionTest` (15), `GroupAndBulkFeatureTest` (11), `MasterPromptFeatureTest` (10), `RepairEnhancementVerificationTest` (8), `ContactAvatarAuditTest` (7), `SmartUpdateVerificationTest` (7), `PdMessagesTest` (6), `PdCoreUnitTest` (5), `SmsEngineAndSimAuditTest` (4), `ExampleRobolectricTest` (1), `ExampleUnitTest` (1).
2. **Android Lint & Debug Build (`gradle lintDebug assembleDebug`):**
   - **PASSED (`BUILD SUCCESSFUL`).**
   - `app/build/outputs/apk/debug/output-metadata.json`: `applicationId = "com.aistudio.pdmessages.pdxsmq"`, `versionCode = 3`, `versionName = "1.1.1"`, `outputFile = "app-debug.apk"`.
   - Note: `MessageTonePlayer.kt:141` retains deprecated `Settings.System.HAPTIC_FEEDBACK_ENABLED` (warning only, kept for Android 10 compatibility).
3. **Applet Build Check (`compile_applet`):**
   - **PASSED** (`Build succeeded - the applet is compiled`).
4. **Signed Release APK Build:**
   - **NOT EXECUTED LOCALLY (Blocked by Missing Local Keystore Secrets):** `my-upload-key.jks`, `STORE_PASSWORD`, and `KEY_PASSWORD` are stored in GitHub Actions Secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`), not in the AI Studio sandbox. Run `.github/workflows/android-build.yml` on GitHub to build and verify the signed Release APK.

---

## G. Physical-Device Test Checklist (Samsung Galaxy S9 Plus — Android 10)

### Automated JVM / Robolectric / Compose Tests Passed
- Draft & reply-target preservation on rejected sends (`ConversationScreen`, `GroupConversationScreen`)
- 2-second duplicate-send cooldown across distinct `operationNonce` values (`SmsEngine`)
- Carrier permanent failure PDU (`0x40`) -> `FAILED` mapping (`SmsStatusReceiver`)
- Blank `RemoteInput` spinner clear (`onlyAlertOnce = true`, 0 SMS sent) & valid reply dispatch (`NotificationActionReceiver`)
- Mutable `PendingIntent` reply flag, `CATEGORY_MESSAGE`, lock-screen `VISIBILITY_PRIVATE` + `publicVersion` redaction (`NotificationHelper`)
- Background notification non-suppression (`ActiveChatTracker`)
- Deep-link parsing for notification taps, `smsto:` with encoded body, and Update route (`PdDeepLinkParser`)
- Tone/haptic preference persistence, disabled safety, `.pdbak` encrypted backup round-trip, and default tone restoration
- Header update pulse placement next to `"PD MESSAGES"`, reachable row overflow menu, multi-select bulk actions, dynamic `1.1.1` version display, scrollable 45+ bulk list, and Email/Address/Date/OTP Smart Links
- Background update persistence across restarts, per-tag notification deduplication, WorkManager retry return on error, and mandatory SHA-256 rejection without checksum

### NOT VERIFIED — Requires Physical Samsung Galaxy S9 Plus Hardware Testing
All 26 manual hardware/carrier scenarios remain **NOT VERIFIED** until executed on your Galaxy S9+:
- **SMS/MMS & Permissions (Tests 1–2, 18–21):** Live SMS receive open/backgrounded, missing-permission recovery, carrier duplicate/group SMS failure & retry, and real 100-recipient bulk carrier behavior.
- **Lock Screen & Samsung Edge Lighting (Tests 3–5):** Lock-screen illumination, privacy preview toggle, and Samsung Edge Lighting with display off (after enabling PD MESSAGES under Samsung Edge lighting settings).
- **Live Notification Shade & Intents (Tests 6–12):** Pulling down shade in another app, submitting live `RemoteInput` reply over cellular SIM, thread refresh, tapping notification directly into exact chat (cold start + locked + App Lock), and Phone/Contacts SMS icon launch (`smsto:`).
- **Audio & Haptic Hardware (Tests 13–17):** Speaker playback, Samsung document picker custom audio URI playback, silent/DND muting, and vibration motor output.
- **Live GitHub Release Update Flow (Tests 22–26):** Pushing code + running CI with `publish_release = true`, live discovery of a newer tag over `v1.1.1`, pulse badge & notification tap, live HTTPS `.apk`/`.sha256` download & verification, unknown-sources permission prompt, `PackageInstaller` upgrade confirmation, and verifying existing SMS/Room/DataStore data remains intact after upgrading.

---

## H. Files Changed

### Newly Created
- `app/src/main/java/com/example/telephony/PdDeepLinkParser.kt` — Unified intent & URI deep-link parser.
- `app/src/test/java/com/example/PdDeepRepairRegressionTest.kt` — 15 unit/Robolectric/Compose regression tests.
- `PD_MESSAGES_FINAL_REPORT.md` — Exportable engineering repair & release validation report.

### Key Modified Files
- `app/build.gradle.kts` — Updated to `versionCode = 3`, `versionName = "1.1.1"`; preserved `applicationId`, `namespace`, and signing config.
- `app/src/main/java/com/example/telephony/SmsEngine.kt`, `DeliveryReportParser.kt`, `SmsStatusReceiver.kt` — Restored 2s cooldown across nonces and aligned `FAILED` vs `UNCONFIRMED`/`STATUS_NONE`.
- `app/src/main/java/com/example/telephony/ActiveChatTracker.kt`, `HeadlessSmsSendService.kt` — Foreground lifecycle tracking & `Uri.decode` recipient parsing.
- `app/src/main/java/com/example/telephony/NotificationHelper.kt`, `NotificationActionReceiver.kt`, `SmsDeliverReceiver.kt` — 4 high-importance SMS channels + `pd_app_updates`, lock-screen redaction, blank quick-reply silent re-post fix, and update notifications.
- `app/src/main/java/com/example/audio/MessageTonePlayer.kt`, `PreferencesRepository.kt`, `EncryptedBackupManager.kt` — Single-active playback lock, DND audio check, `outgoingHapticEnabled`, `triggerIncomingVibration`, restore-default tone methods, and DataStore update persistence fields.
- `app/src/main/java/com/example/domain/SmartLinks.kt`, `SmartLinkText.kt` — Date cleanup + Email, Address, and OTP copy chips.
- `app/src/main/java/com/example/data/sms/SmsRepository.kt`, `GroupAndBulkRepository.kt` — Batch `setPin`/`setMute` and `CarrierMmsBlocked` group notice support.
- `app/src/main/java/com/example/MainActivity.kt`, `MainViewModel.kt`, `Routes.kt` — Foreground tracking, deferred deep links after Splash/AppLock, dispatch-accepted callbacks, and tone/bulk actions.
- `app/src/main/java/com/example/ui/screens/ChatsScreen.kt`, `ConversationScreen.kt`, `GroupScreens.kt`, `MultipleTextScreen.kt`, `NewMessageScreen.kt`, `SettingsScreen.kt`, `SecondarySettingsScreens.kt` — Pulse badge anchor, bulk multi-select + row overflow menu, draft preservation, scrollable 100-recipient list, dynamic versions, tone/haptic controls, and Samsung Edge Lighting guidance.
- `app/src/main/java/com/example/update/GitHubReleaseModels.kt`, `UpdateManager.kt`, `UpdateCheckWorker.kt` — Persistent update cache, background notification deduplication, mandatory SHA-256 verification, installed version refresh, and retry backoff.
- `.github/workflows/android-build.yml` — Added `PD-MESSAGES-v<version>.apk` + `.sha256` packaging and conditional `publish-release` job.
- `app/src/test/java/com/example/MasterPromptFeatureTest.kt` — Updated `onSent` signature compatibility.

---

## I. Remaining Issues & Environment Limitations

1. **Signed Release Build Must Run in GitHub Actions:** Release keystore credentials live in GitHub Secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`), so push these changes to `philipo618/PD-MESSAGES-NEW` (`main`) and trigger `.github/workflows/android-build.yml` (`publish_release = true` to publish `v1.1.1`).
2. **Legacy `v1.0.0` Upgrade Constraint:** Original `v1.0.0` APKs contain no update engine; install `v1.1.1` manually once on `v1.0.0` devices, after which `v1.1.2+` releases will auto-update.
3. **Android OS & Samsung One UI Restrictions:** Third-party SMS apps cannot silently install updates without user confirmation, force screen-off Samsung Edge Lighting without the user enabling PD MESSAGES in Samsung's Edge Lighting settings, or bypass Android Do Not Disturb / carrier SMS delivery-report behavior. Physical validation on Samsung Galaxy S9+ (Android 10) is required for Section G hardware items.
