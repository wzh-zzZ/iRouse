# iRouse 的 GitHub 更新

## 在手机上

首次安装请使用[最新发行版](https://github.com/wzh-zzZ/iRouse/releases/latest)中的 APK。1.7.x 用户也需手动覆盖安装一次，原来的版本没有检查入口。请核对签名，保留应用数据，避免卸载。

从 1.8.0 开始打开「记录」，点一次「检查更新」即可。发现新版本后会自动下载并交给系统安装。首次使用可能跳转至「安装未知应用」设置。仅在信任本软件并确认来源后允许 iRouse，然后返回。可以拒绝授权，照常使用其余功能。

Android 11 会弹出系统确认。Android 12 及以上在满足系统条件时可自动更新自身，仍可能要求用户确认。系统限制、厂商检查和网络状态均可影响安装。安装时应用可能关闭，重新打开后请核对版本、下次闹钟和通知权限。重要提醒应准备独立的备用闹钟。

- 联网只发生在主动检查后。没有定时任务。网络异常时请稍后重试。
- 发行信息取自固定仓库的 [GitHub 最新正式版接口](https://docs.github.com/en/rest/releases/releases#get-the-latest-release)。只读取符合 vX.Y.Z 的正式版，按三个数字比较。不会执行公告或网络返回的脚本。
- 客户端限制下载地址和大小，核对 GitHub 提供的 SHA-256、安装包名、版本号、系统要求及固定发行证书。向 Android 写入安装会话时再次校验摘要。系统最终验证签名并决定是否需要交互。参见 [Android 自更新条件](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setRequireUserAction(int))。
- 有活动挑战、贪睡、待复查或五分钟内的闹钟时，应用暂缓发起安装。安装确认页如果长时间停留在系统界面，请避开闹钟时段。系统开始安装后应用无法控制完成时刻。
- 已安装的调试版和正式版签名不同。不会尝试修改签名、降级、卸载或删除数据。调试版用户可在另一台设备安装发行版。

## 在 Mac 上

用 Android Studio 安装 SDK Platform-Tools 和 Build-Tools，准备 Python 3.9 或更高版本。在手机上授权这台 Mac 调试。打开项目根目录，双击「更新iRouse.command」，或者使用下列命令。脚本使用公开的发行附件，不需要 GitHub 凭据。

```sh
# 仅查询公开版本
python3 tools/update.py --check

# 更新唯一一台已授权的设备
python3 tools/update.py

# 连接多台设备时，指定 adb devices 列出的序列号
python3 tools/update.py --serial emulator-5556

# 仅在希望首次安装时使用这一项
python3 tools/update.py --install
```

Mac 脚本仅在本机运行，使用 Android SDK 的 apksigner、aapt2 和 adb 核验并覆盖安装。脚本会检查可见的响铃服务和近期排程，厂商系统的输出格式可能不同。请在没有临近闹钟的时段执行。更新后比对设备上 APK 的 SHA-256。

## 维护者发布约定

1. 同时递增 versionCode 和三段式 versionName，使用相同发行证书。请勿提交密钥、密钥库、密码或本机配置。
2. 创建 GitHub Release 草稿，标签为 vX.Y.Z。上传签名包 iRouse-X.Y.Z.apk 和校验文件 iRouse-X.Y.Z.apk.sha256，包体上限 128 MiB。
3. 从草稿下载并核对签名、摘要、版本、包名及附件大小。确认 GitHub 的 APK 附件包含 sha256 摘要后，发布为最新正式版。预发布版、草稿及仅提交到 main 的代码不会成为更新。
4. 匿名下载复查，使用旧版测试覆盖升级。不要替换已经发布的同版本安装包。

© 2026 王子涵 · [版权说明](../COPYRIGHT.md)
