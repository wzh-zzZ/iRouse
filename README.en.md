# iRouse Public Beta

[简体中文](README.md) · [Download the 1.9.3 beta APK](https://github.com/wzh-zzZ/iRouse/releases/download/v1.9.3/iRouse-1.9.3.apk) · [Submit feedback](https://github.com/wzh-zzZ/iRouse/issues/new?template=beta.yml) · [Release notes](https://github.com/wzh-zzZ/iRouse/releases/tag/v1.9.3)

iRouse is a challenge-based alarm and focus timer for **Android 8.1 and later**. Complete three math problems, tap numbers in order or repeat a sequence to dismiss an alarm. After the challenge, view the sunrise postcard or start a focus session with the first pending task.

No account is required. Alarms, imported sounds, tasks and history are stored locally. iRouse connects to GitHub only when you select **Check for updates**.

## Set up and test an alarm

1. Open **Alarms → Bedtime check**. Review exact alarms, notifications, full-screen alerts, battery settings and alarm volume. A green check indicates that a system check passed. Red indicates a setting that needs attention. Gray indicates a manual check.
2. Review the device-specific instructions and confirm that scheduled Do Not Disturb or Sleep modes permit alarms.
3. Choose the 2-minute test or the 20-minute standby test. Save the alarm, disconnect the charger and lock the screen. Complete the challenge to stop playback.

**Use a backup system alarm for critical events during the beta.** Device power policies may delay delivery. A playback timestamp alone cannot confirm that sound was audible.

Version 1.9.3 adds guidance for OPPO, OnePlus, realme, Xiaomi, Redmi, POCO, Black Shark, vivo, iQOO, Huawei, Honor and Samsung. Other devices receive standard Android or general guidance. Menu names may vary by region and OS version. The [compatibility report](docs/acceptance-1.9.3.md) distinguishes emulator results from manufacturer testing.

## Features

- One-time, daily and selected-day alarms, with an option to skip the next occurrence. Set the sound, gradual volume, vibration and challenge per alarm.
- Import an audio file up to 64 MiB. A private copy remains available after the original file is removed. The bundled tone is used before the first unlock after a restart or when playback fails.
- Allow one five-minute snooze. Optional wake confirmation appears three minutes after dismissal. The alarm repeats once if no response is received within a minute.
- Choose 25/5 or 50/10 minute intervals or set custom durations. Alarms pause focus sessions. History includes actual focus time, completed rounds, tasks, challenge duration and snoozes.
- Mainland China holiday and make-up workday schedules cover 2026 and 2027. The option appears only when the system or app language is Simplified or Traditional Chinese. Saved schedules remain active after a language change. Other years use Monday through Friday.

## Installation and feedback

Download the signed APK from [GitHub Releases](https://github.com/wzh-zzZ/iRouse/releases/latest). From version 1.8 onward, select **History → Check for updates** to download, verify and submit a new build to Android for installation. Android may require confirmation. Uninstalling clears local data and cancels alarms.

Use **History → Email feedback** for a private report. Review the message before sending it in your email app. For delayed alarms, include the scheduled time, system delivery time, playback start time and the time sound was first heard. Remove personal details from public reports.

The [Chinese README](README.md) includes the signing fingerprint, build commands and version history.

© 2026 王子涵 · [Contact](mailto:iam_wzh@qq.com) · [Copyright](COPYRIGHT.md) · [Privacy policy](app/src/main/assets/privacy-zh-CN.txt)
