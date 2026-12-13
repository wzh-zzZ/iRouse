# iRouse 怎么更新？

手机上打开 **记录 → 检查更新**，点一次就行。找到新版后，iRouse 会从 GitHub 下载，检查文件，再请 Android 安装。

第一次用，手机可能跳到「安装未知应用」。看清楚来源是 iRouse，确认信任后再允许。返回就能接着装。有的手机还会弹一次「安装」。在我测试的两台模拟器上，Android 11 要再点一下，17 能直接装好。[当时的记录和截图](acceptance-1.8.md)

还在用 1.7 系列？那个版本里没做更新按钮。先从 [Releases](https://github.com/wzh-zzZ/iRouse/releases/latest) 下载一次 APK，直接覆盖安装公测版。

## 1.9.2 开始公测

这次加了「记录 → 邮件反馈」。选个模板，点「打开邮箱」，补充完再发送。刚试过闹钟的话，可以把最近一次的计划响铃、系统送达和开始播放时间一起带上。[这次的测试记录](acceptance-1.9.2.md)

## 1.9.1 改了熄屏响铃

这次遇到的问题是 OPPO 要等亮屏才响。我改了从系统送达闹钟到播放器启动的这段流程。更新后，打开「闹钟 → 睡前检查」，点红色的项目去调整。OPPO 上还要手动看一下自启动和耗电管理。

试一下 20 分钟的锁屏闹钟。要是晚了，看看「上次响铃」里的三个时间。[我是怎么测的](acceptance-1.9.1.md)

## 1.9.0 加了调休

在闹钟的「重复」里选「调休」。中国大陆法定假期不响，周末补班会响。**仅当系统语言或 iRouse 的应用语言设为简体中文或繁体中文时，才会显示「调休」选项。** 切换语言不会改动已经保存的闹钟。

这版带了 [2026 和 2027 年的安排](workdays.md)。其他年份按周一至周五响。以前手动选的星期保持原样。

## 碰到这几种情况，先别急着重装

- **提示签名不同。** 你可能装的是调试版。卸载会删掉手机里的闹钟、铃声、待办和记录。先留着原来的应用，想试公测版可以换台设备。
- **刚好快响了。** 五分钟内有闹钟，或者正在响铃、贪睡、等你确认起床，iRouse 会先不装。等这次结束再检查。如果已经停在 Android 的安装确认页，也避开闹钟时段。系统接手后，iRouse 控制不了具体完成时间。
- **连不上 GitHub。** 等网络恢复再试。不开更新也能照常设闹钟、做专注。
- **更新时应用关了。** 装完重新打开，看一下版本、下次响铃时间和通知权限。

## 为什么要校验这么多次？

我不想让一个同名文件就能替换手机上的闹钟。iRouse 只读[GitHub 标为 Latest 的版本](https://github.com/wzh-zzZ/iRouse/releases/latest)，按三个数字比较版本。1.9.2 公测版也从这里更新。标成草稿或 Pre-release 的版本会跳过。仅仅往 main 提交代码，手机也不会收到更新。

下载时会限制地址和大小，核对 GitHub 给出的 SHA-256。下载完再查包名、签名证书、版本和系统要求。把文件交给 Android 时，还会重新算一次摘要。最后由系统检查签名，决定要不要[弹出安装确认](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setRequireUserAction(int))。更新只在你点按钮后开始，手机不会运行仓库里的脚本。

## 我在 Mac 上怎么装

准备 Python 3.9 或更新版本，在 Android Studio 里装好 SDK Platform-Tools 和 Build-Tools。手机打开 USB 调试并授权这台 Mac。双击仓库里的 `更新iRouse.command`，默认只更新已安装的签名版。也可以自己选一条命令运行。

```sh
# 只看 GitHub 上发到哪个版本了，不碰手机
python3 tools/update.py --check

# 只有一台设备时，更新这台
python3 tools/update.py

# 连了好几台，先看序列号，再指定其中一台
adb devices
python3 tools/update.py --serial emulator-5556

# 手机没装过，允许首次安装
python3 tools/update.py --install
```

[脚本](../tools/update.py)在 Mac 本地运行，不用登录 GitHub。它用 apksigner、aapt2 和 adb 检查安装包，查看响铃服务和近期排程，更新完再读回 APK 比对 SHA-256。各家手机返回的系统信息格式可能不同，最好挑一段没有闹钟的时间操作。

## 下次发版时要记得的事

1. versionCode 和三段式 versionName 一起往上加。用同一把正式密钥签名，密钥库、密码和本机配置都留在仓库外。
2. 先建 `vX.Y.Z` 的发行草稿，上传 `iRouse-X.Y.Z.apk` 和同名的 `.apk.sha256`。APK 最大 128 MiB。
3. 从草稿下回来，核对包名、版本、大小、签名和摘要。确认 GitHub 也返回了附件的 SHA-256，再发布为 Latest。
4. 发完用公开链接重新下载核对。覆盖升级另用旧版本测试。同一版本发过的包保持原样，有修改就另发一个版本。

© 2026 王子涵 · [版权说明](../COPYRIGHT.md)
