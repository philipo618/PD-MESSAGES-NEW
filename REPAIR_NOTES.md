# PD MESSAGES – Repair Notes

This package contains the Android Studio source project supplied for this repair.

## Implemented in this revision

1. **Notification quick reply**
   - Quick-reply now checks the `SmsSendResult` instead of silently ignoring failures.
   - Successful replies update the notification with a MessagingStyle notification containing the sent text.
   - Failed replies keep a visible notification with an error explanation and a path back to the conversation.
   - Exceptions are caught so the asynchronous broadcast is always finished.

2. **Notification importance**
   - Incoming SMS notifications use a new `pd_incoming_sms_v2` channel at `IMPORTANCE_HIGH`.
   - The channel configures vibration, notification sound, notification light color, private lock-screen visibility and badge behavior.
   - The in-app settings link opens Android's channel settings so the user can choose the system sound and popup behavior.

3. **Attachments**
   - Removed the Location attachment option and its location permissions from the manifest.
   - Added a Contact attachment picker that inserts the selected contact name and phone number into the SMS composer.

4. **Bulk deletion**
   - Long-pressing conversations enters multi-select mode; selected conversations can be deleted together after confirmation.
   - Long-press a message, choose “Select multiple messages”, tap more messages, then delete them together after confirmation.

5. **Text selection**
   - Added a dedicated “Select words to copy” action with a selectable text view.
   - The existing “Copy Text” action remains for copying the complete message.

6. **Send and in-chat feedback**
   - Added short vibration feedback and configurable sent-message sound.
   - Added an incoming-message tone while a conversation is open.
   - Added three tone styles: Soft beep, Classic confirmation and Digital key tone.
   - These settings are stored in DataStore and included in encrypted settings backup/restore.

7. **Direct calling**
   - The conversation call action now requests `CALL_PHONE` and starts a direct call when permission is granted.
   - If permission is denied, it safely falls back to the dialer.

## Android platform limitations

- An app cannot apply its own theme to the entire Android/Samsung Notification Shade. The system owns that panel. PD MESSAGES can configure notification channels and the accent/light color, but cannot repaint the OS panel.
- Samsung Edge Lighting and “Show as pop-up” remain controlled by Samsung/Android settings. A high-importance channel improves eligibility, but the app cannot force Edge Lighting while the screen is off or override user-disabled channel settings.
- Notification channel sound and popup controls are user-controlled by Android. Open **Settings → Notifications → PD MESSAGES → Incoming SMS** to adjust them.

## Validation status

- AndroidManifest.xml parsed successfully.
- Static source checks passed for the new preferences, contact attachment, bulk-selection entry points, notification channel and removal of the location attachment.
- Delimiter-balance checks passed for all modified Kotlin files.
- **Gradle compilation and unit tests have not been verified.** The Gradle wrapper was restored, but this environment could not resolve `services.gradle.org` because network DNS access is unavailable. Run `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` in Android Studio or a connected build environment before installing or releasing the APK.
