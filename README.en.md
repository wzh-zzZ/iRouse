# iRouse

[简体中文](README.md) · [Download the signed APK](https://github.com/wzh-zzZ/iRouse/releases/download/v1.8.0/iRouse-1.8.0.apk) · [Release and checksum](https://github.com/wzh-zzZ/iRouse/releases/latest)

The production signing certificate differs from the debug certificate. Uninstalling the debug version erases local data.

An offline-capable alarm clock for Android 11 and newer. Finish a short challenge before the alarm goes quiet, then start the first task of the day.

## Updates

Install the signed APK once, including when upgrading from an earlier release. Starting with 1.8.0, tap **History → Check for updates**. A newer stable GitHub release is downloaded, verified and submitted to the Android installer automatically. Allow installation from iRouse if prompted. Some versions of Android require confirmation for each update. Check the next alarm after reopening.

Only a manual update check connects to GitHub. No account, access token or background polling is needed. Alarms and focus sessions work offline. Installation is deferred around active or imminent alarms. The optional [Mac script](tools/update.py) updates a connected device with USB debugging enabled.

## Before bed

Open **Bedtime check** on the welcome screen or below the alarms. Allow alarms in every overnight mode, adjust alarm volume and review the permission prompts. Total silence can block alarms, vibration and the lock-screen alert. iRouse cannot override this setting. **Set test alarm** opens a regular one-time draft about two minutes ahead. Review it, save and lock your phone. A saved test uses the real challenge and is included in History. Keep an independent backup for important wake-ups until you have tested your device.

## Getting started

1. Choose a time on the **Alarms** tab and tap **Add alarm**. The time is a draft until you save. Review the next date, repeat days, ringtone and challenge.
2. Try a challenge in the editor. Math requires three correct answers. Number order runs from 1 to 6. Memory has three rounds of 3, 4 and 5 digits. Random picks one challenge for that occurrence.
3. Open **More options** to change gradual volume, vibration, a single five-minute snooze or the wake-up check. With the check enabled, a reminder appears three minutes after you finish. You have one minute to confirm before one more challenge.
4. Save, allow notifications and review any remaining access notices above the list. Set a short test alarm with the screen locked before relying on a new phone.

Tap an alarm to edit or delete it. **Skip next alarm** leaves a repeating schedule in place and can be undone until the skipped time. When multiple alarms coincide, iRouse plays one at a time. A snoozed alarm keeps its own return time.

## Follow the light

- Slide the sky horizontally on the first alarm screen or in the editor. Each notch moves the draft by five minutes, even across midnight. Tap the time to spin the independent hour and minute wheels. Choose **Enter time** for numeric entry. The clock respects 12- and 24-hour settings. The sky uses illustrated day and night colors without location access. Tap the lake for jumping fish by day or a meteor shower by night. A tap leaves the draft time untouched.
- Each correct step brings the sun higher in every challenge, including practice. Tap the scene on the completion card to watch the sunrise again. The alarm stops as soon as the last answer is accepted.
- Stamp a sunrise postcard after a challenge to launch a paper plane. The seven illustrations and fourteen short messages rotate by local date. Tap the stamp to fly again. You can close the result or enter Focus immediately.
- In **History**, select **Last 7 days** to revisit the cards. Multiple alarms on one day share a card. Each alarm still has its own statistics. Practice stamps are temporary.
- To wind the focus timer, drag the orange dot clockwise around the dial and release at the top. Lift early to cancel. The **Start focus** button starts the same timer. Each finished work round lights a sun, with four suns marking the long break.

The time picker and focus button remain available with large text or a screen reader. With system animations disabled the scenes update directly and the replay control is hidden.

## Sounds and access

**Ringtone → Import from files** opens the Android document picker. Preview a sound and select **Use ringtone** before saving. iRouse checks that a decoder can read the audio and keeps a private copy of up to 64 MB. Reimporting identical audio reuses the stored copy, even if the file was renamed.

The clock uses the device alarm volume. An in-app notice links to system settings if alarm audio is muted, unusually quiet or blocked by Do Not Disturb. iRouse does not change volume, override Do Not Disturb or request control of notification policy. Check that alarms are allowed in all scheduled modes. A system restriction can suppress sound even when playback starts on time. Notification access lets you open a challenge when full-screen alerts are unavailable. Missing permissions appear only when relevant. Before the first unlock after a reboot, iRouse uses its bundled Dawn sound. Alarms, imported audio, task names and history stay on the device. Only alarm state and stamped calendar dates need storage accessible before the first unlock. Uninstalling removes local data.

## Focus and history

- **Focus** offers 25/5, 50/10 and custom durations. Tap a task name to associate or deselect it. Use the checkbox to mark it complete and the menu to rename, reorder or delete it. Every fourth completed work round offers a 15-minute break.
- An alarm pauses the timer. Resume at your own pace. Skipping a break returns to the next work setup without starting the clock.
- **History** switches between today and the last seven local calendar days. Early stops count the actual time worked. Only finished rounds count toward the round total.

The app follows the device language, theme, font size and animation scale. It includes English, Simplified Chinese, Traditional Chinese, Japanese, Korean, French, German and Spanish.

## Build

Open this directory in Android Studio with JDK 17 or newer and Android SDK 37. The project uses Kotlin, Jetpack Compose, Room and DataStore.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Test without touching a personal alarm schedule

The optional Gradle property below changes the debug application ID to `app.irouse.android.qa`. It uses separate storage, notifications and alarms. Connect a test device or emulator first. Build without the property when preparing the normal APK.

```sh
./gradlew -Pirouse.qa=true :app:connectedDebugAndroidTest
```

For a manual regression check, set a math alarm with snooze enabled and a second number-order alarm for the same minute. Start a focus timer and lock the device. Snooze the first alarm, finish the next challenge and verify the timer is paused. After five minutes, the math challenge should return with no second snooze. Check the elapsed focus time and both wake-ups in History.

The minimum-version test device uses Android 11. The reference emulator uses stock Android 17 at 1272 × 2772 and 480 dpi. ColorOS lock-screen alerts, autostart and battery-management behavior still need validation on an OPPO device.

[Android exact alarms](https://developer.android.com/develop/background-work/services/alarms) · [Direct Boot](https://developer.android.com/privacy-and-security/direct-boot) · [Apple HIG onboarding](https://developer.apple.com/design/human-interface-guidelines/onboarding)

[1.6.0 acceptance report (简体中文)](docs/acceptance-1.6.md)

---

© 2026 王子涵 · [Contact](mailto:iam_wzh@qq.com) · [Copyright](COPYRIGHT.md) · [Privacy policy in Simplified Chinese](app/src/main/assets/privacy-zh-CN.txt)
