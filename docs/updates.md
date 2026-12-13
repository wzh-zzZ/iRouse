# iRouse 安装与更新

## 应用内更新

从 1.8 版起，可在「记录 → 检查更新」中获取 GitHub 发布的最新版本。检测到新版本后，应用自动下载并校验安装包，再交由 Android 安装。检查仅由用户主动发起。

首次安装更新时，系统可能要求允许 iRouse 安装应用。请核对来源后决定是否授权，返回应用继续安装。部分设备还需确认本次安装。具体流程取决于 Android 版本、安装来源和设备策略。详见[更新流程测试](acceptance-1.8.md)。

1.7 系列用户请从 [GitHub Releases](https://github.com/wzh-zzZ/iRouse/releases/latest) 下载签名 APK，手动覆盖安装。1.9.3 的最低系统要求为 Android 8.1。更新完成后，请打开应用核对版本、下次响铃时间和通知权限。

## 版本变更

| 版本 | 主要变更 |
| --- | --- |
| [1.9.3](acceptance-1.9.3.md) | 扩展系统和设备兼容性，增加厂商后台设置指引，优化横屏时间选择及应用文案 |
| [1.9.2](acceptance-1.9.2.md) | 增加邮件反馈，可选附设备及最近一次响铃记录 |
| [1.9.1](acceptance-1.9.1.md) | 调整熄屏时的响铃启动流程，增加权限检查和试响记录 |
| [1.9](acceptance-1.9.md) | 支持中国大陆调休安排。仅在系统语言或应用语言为简体中文或繁体中文时显示 |

## 更新限制

- **签名不一致**。请保留原应用并核对安装来源。卸载将删除本地数据并取消闹钟。
- **临近响铃**。应用在响铃、起床确认期间或未来 5 分钟内有闹钟时暂缓更新。请在提醒结束后重试。安装交由系统处理后，具体完成时间由系统决定。
- **网络连接失败**。请检查 GitHub 访问状态。无需更新即可继续使用闹钟和专注功能。

应用仅读取标记为 Latest 的发行版，按三段式版本号比较，跳过草稿及 Pre-release 版本。仅向主分支提交代码不会触发更新。

下载时检查地址、文件大小及 GitHub 提供的 SHA-256 摘要。下载完成后校验包名、签名证书、版本和系统要求，提交安装时再次核对摘要。最终由 [Android 安装程序](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setRequireUserAction(int)) 验证签名并决定是否需要用户确认。手机不会执行代码仓库中的脚本。

## 在 Mac 上更新

需要 Python 3.9 或更高版本、Android SDK Platform-Tools 及 Build-Tools。请在设备上启用 USB 调试并授权本机。双击 `更新iRouse.command` 默认仅更新已安装的签名版。也可在仓库根目录执行以下命令。

```sh
# 仅获取最新版本信息
python3 tools/update.py --check

# 更新唯一连接的设备
python3 tools/update.py

# 指定设备
adb devices
python3 tools/update.py --serial emulator-5556

# 允许首次安装
python3 tools/update.py --install
```

[更新脚本](../tools/update.py)在 Mac 本地运行，无需登录 GitHub。脚本使用 apksigner、aapt2 和 adb 核对安装包、设备系统版本、响铃服务及近期闹钟。安装完成后再次核对设备上 APK 的 SHA-256。不同系统返回的闹钟信息格式可能有差异，建议避开提醒时段操作。

## 发布流程

1. 递增 versionCode 和三段式 versionName，使用原发行密钥签名。密钥库、密码和本机配置均保存在仓库外。
2. 创建 `vX.Y.Z` 发行草稿，上传 `iRouse-X.Y.Z.apk` 和对应的 `.apk.sha256` 文件。APK 大小上限为 128 MiB。
3. 下载草稿附件，核对包名、版本、文件大小、签名证书和摘要，确认 GitHub 已返回附件的 SHA-256 后发布为 Latest。
4. 通过公开链接重新下载并验证，使用上一版签名包测试覆盖安装。已发布的安装包保留原始内容，修订使用新版本号。

© 2026 王子涵 · [版权说明](../COPYRIGHT.md)
