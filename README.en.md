# iRouse Public Beta

[简体中文](README.md) · [Download the 1.9.2 beta APK](https://github.com/wzh-zzZ/iRouse/releases/download/v1.9.2/iRouse-1.9.2.apk) · [Report a result](https://github.com/wzh-zzZ/iRouse/issues/new?template=beta.yml) · [Release notes](https://github.com/wzh-zzZ/iRouse/releases/tag/v1.9.2)

**Does the alarm ring on time after your phone has been asleep for a while?** I’d love to hear how it goes on your phone, especially if you use OPPO. Try the 20-minute test under **Alarms → Bedtime check**. Save the alarm, unplug your phone and leave the screen locked. Keep a backup alarm for important mornings.

Open **History → Email feedback**. Pick a template, review the details, then finish the message in your email app. You can leave out the device details and last alarm times. If you use webmail, copy the address and template.

## Why I made iRouse

How awake do you have to be to tap Stop? Probably not very. That’s why I made iRouse. To turn off an alarm, solve three math problems, tap the numbers from 1 to 6 in order, or repeat a short sequence from memory.

With every answer, the sun comes up a little further. Get the last one right and the alarm stops. You can stamp a postcard of that morning’s sunrise or start the first task on your list.

iRouse runs on Android 11 and later. You don’t need an account. Alarms, audio files, tasks and history stay on your phone. The app only goes online when you check for updates.

## What’s new in 1.9

If your work schedule follows mainland China’s holiday calendar, open **Repeat** and choose **Workdays**. It skips official days off and rings on weekends designated as workdays. For example, Sunday, February 14, 2027 is a workday. If you’re taking that day off, tap **Skip next alarm**.

**This option only appears when the system language or the iRouse app language is Simplified or Traditional Chinese.** Switching languages leaves saved alarms alone. The calendar covers [2026](https://www.beijing.gov.cn/zhengce/zhengcefagui/202511/t20251104_4258873.html) and [2027](https://www.forestry.gov.cn/lyj/1/szxx/20261105/695102.html). For other years it falls back to Monday through Friday. Existing weekday selections keep their usual days.

## Before you trust it with an early flight

One of my test alarms started playing at 04:07:00.060 according to the log. The recording was silent. Total silence was on. That’s why I added **Bedtime check**.

Open it on the welcome screen or in Alarms. A green check means the setting passed. Tap a red item to change it. Gray items need a manual check. Allow alarms in every mode your phone uses overnight. Check the alarm volume separately from the ringer. Review exact alarm, notification and full-screen access.

On OPPO, allow auto launch and background activity for iRouse. If you only hear the alarm when the screen wakes, try the battery exemption. It may increase battery use. Check Sleep standby optimization if the delay only happens overnight.

Choose **2 min** for a quick check or **20 min** to test standby with your phone unplugged. Tap **Set test alarm** and check the proposed time. Pick the sound you plan to use, save and lock the screen. This is a real one-time alarm. You’ll need to finish the challenge and it will show up in History. Total silence can block sound, vibration and the lock-screen alert.

## A few things to try

- Swipe across the sky to move the time in five-minute steps. Tap the time for wheels or a keyboard. Tap the lake once in daylight and again after dark.
- Import a song under **Ringtone → Import from files**. The file must be 64 MiB or smaller. iRouse saves its own copy. Before the first unlock after a restart, or if your sound fails to play, it uses Dawn.
- Try a game before saving. Memory has three rounds of 3, 4 and 5 digits. Random picks one challenge per alarm. Alarms set for the same minute take turns.
- In **More options**, turn on a gradual start, vibration or one five-minute snooze. With **Wake-up check** on, iRouse asks if you’re up three minutes after you finish. If you don’t confirm within a minute, the alarm rings once more.
- Tap a postcard to replay the sunrise. Add a postmark to launch a paper plane. History keeps one card per day, with separate times for each alarm. Practice stamps are temporary.
- Choose a task in Focus. Drag the dot clockwise once around the dial and release, or tap **Start focus**. Pick 25/5, 50/10 or your own intervals. Every fourth completed round offers a 15-minute break. Alarms pause the timer. End early and the time you worked still counts, even if the round doesn’t.

The interface follows your theme, text size and motion settings. It’s available in English, Simplified and Traditional Chinese, Japanese, Korean, French, German and Spanish.

## Installing an update

From 1.8.0 onwards, tap **History → Check for updates**. iRouse downloads and verifies the latest public build, then asks Android to install it. You may need to allow installs from iRouse or confirm the installation. Check your next alarm after reopening. Updates wait while an alarm is active or due soon.

If you use a signed 1.7 release, install the APK above once over your existing copy. Debug builds have a different signature. **Uninstalling erases your data.** You can also use the [Mac script](tools/update.py) with an authorized USB debugging connection.

## Building a copy

Open this directory in Android Studio with JDK 17 or newer and Android SDK 37. I use Kotlin, Jetpack Compose, Room and DataStore.

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleDebug
./gradlew -Pirouse.qa=true :app:connectedDebugAndroidTest
```

The second command runs tests under a separate application ID ending in `.qa`. Use a test device. To try two alarms together, set one math alarm with snooze enabled and one number game for the same minute. Start a timer and lock the screen. Snooze the first, finish the second and check that Focus paused. Five minutes later, the math alarm should return without another snooze.

I checked the fix on stock Android 11 and 17 emulators. I still need to repeat the overnight test on ColorOS. If an alarm runs late, Bedtime check shows three times for the last alarm on this phone. They tell us when it was scheduled, when Android delivered it and when the player started.

[Beta feedback tests in Chinese](docs/acceptance-1.9.2.md) · [Workday tests in Chinese](docs/acceptance-1.9.md) · [Update tests](docs/acceptance-1.8.md) · [Alarm tests](docs/acceptance-1.6.md) · [Android exact alarms](https://developer.android.com/develop/background-work/services/alarms) · [Direct Boot](https://developer.android.com/privacy-and-security/direct-boot)

© 2026 王子涵 · [Email me](mailto:iam_wzh@qq.com) · [Copyright](COPYRIGHT.md) · [Privacy policy in Simplified Chinese](app/src/main/assets/privacy-zh-CN.txt)
