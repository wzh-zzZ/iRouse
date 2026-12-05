# iRouse

iRouse is an offline Android alarm and focus app. Stop a wake-up alarm by completing a math challenge, number-order puzzle, or memory sequence. Each alarm can have its own offline ringtone, one optional five-minute snooze, and an optional wake-up check.

- **Alarms** supports one-time and repeating schedules, skipping the next repeat, built-in sounds, the system alarm sound, and audio imported through the Android file picker.
- **Focus** combines a reorderable to-do list with configurable work and break timers. Every fourth completed work round offers a 15-minute break.
- **History** shows seven days of focus time and rounds, time by task, challenge duration, and snoozes.

## Build and run

Open the project directory in Android Studio. Set the Gradle JDK to JDK 17 or later and install Android SDK 37. The project uses Gradle 9.6, Android Gradle Plugin 9.5.3, Kotlin, Jetpack Compose, Room, and DataStore. It runs on Android 11 and later.

With an Android SDK configured, run these commands from the project root.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The app follows the system language, with English, Simplified Chinese, Traditional Chinese, Japanese, Korean, French, German, and Spanish translations.

## Alarm access

Use **Alarms → Alarm access** to review notification and full-screen access on the device. On Android 12, the app also shows the exact-alarm permission when needed. Alarm playback uses the system’s alarm volume. When full-screen access is unavailable, the wake notification opens the challenge. Try a scheduled alarm once when setting up a physical phone.

Imported audio files up to 64 MB are validated and copied into app-private storage. During the first locked boot after a restart, iRouse can schedule and ring with its bundled sound. The user’s custom audio is available after the first unlock.

The launcher mark and the two bundled waveforms were made for iRouse. The app stores alarms, audio, tasks, and history on the device.

[Android exact alarms](https://developer.android.com/develop/background-work/services/alarms) · [Android Direct Boot](https://developer.android.com/privacy-and-security/direct-boot) · [Apple design principles](https://developer.apple.com/design/human-interface-guidelines/design-principles)
