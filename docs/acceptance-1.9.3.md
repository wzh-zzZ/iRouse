# iRouse 1.9.3 公测版兼容性测试

测试日期为 2026 年 12 月 13 日。发行包为 `iRouse-1.9.3.apk`，版本代码为 15。最低系统要求为 Android 8.1（API 27），目标版本为 Android 17（API 37）。

## 锁屏响铃

在三台独立的原生 Android ARM64 模拟器上安装签名版。通过「睡前检查」设置一次性试响，保存后返回桌面并熄屏，在后台执行 `am kill`，等待系统送达闹钟。该操作只请求回收符合条件的后台进程，未对应用执行强行停止。

| Android 版本 | 计划时间 | 应用记录的送达延迟 | 播放器启动日志时间 | 挑战及停铃 |
| --- | --- | ---: | --- | --- |
| 8.1 | 17:22:00 | 47 毫秒 | 17:22:00.178 | 锁屏进入挑战，答对 3 题后服务停止 |
| 11 | 17:25:00 | 134 毫秒 | 17:25:00.212 | 锁屏进入挑战，答对 3 题后服务停止 |
| 17 | 17:23:00 | 82 毫秒 | 17:23:00.262 | 锁屏进入挑战，答对 3 题后服务停止 |

各版本均记录到前台响铃服务及处于播放状态的 `USAGE_ALARM` 音频。每个系统仅记录本轮一次试响，时间为模拟器当地时间。上述结果不代表长期延迟分布。模拟器未启用主机音频输出，实际扬声器音量及可听性尚未验证。

**最低版本说明**。早期测试包在 Android 8.0 模拟器上使用虚拟导航键时可以完成挑战。切换为实体导航键配置后，系统界面进程在显示锁屏挑战时发生异常。Android 8.1 在实体导航键配置下通过试响。发行包因此将最低版本设为 Android 8.1。

## 系统与设备适配

- Android 8.1 使用兼容的签名证书读取方式。在缺少后台限制查询接口的版本中，应用保留手动检查说明。无法判断勿扰策略是否允许闹钟时显示待确认状态。
- Android 11 和 17 均完成从 1.9.2 签名版到 1.9.3 的覆盖安装。Android 17 升级前建立的 07:00 闹钟在升级后仍启用。Android 8.1 完成首次安装和更新检查。
- 通过设备品牌、制造商、大小写、空白、子品牌及未知品牌输入测试设置说明的选择逻辑。无法通过 Android 接口读取的厂商设置始终标记为需手动确认。
- 系统文件选择器不可用时，尝试通过其他系统音频选择入口导入。未在移除系统文件管理器的真机上测试该路径。
- 发行包包含 arm64-v8a、armeabi-v7a、x86 和 x86_64 原生库。APK 的 16 KB ZIP 对齐检查及 64 位原生库 ELF 加载段检查均通过。尚未在采用 16 KB 内存页的真机上运行。

设置说明参考[小米后台自启动](https://www.mi.com/global/support/faq/details/KA-497677/)、[小米应用省电策略](https://www.mi.com/global/support/faq/details/KA-538010/)、[三星后台使用限制](https://www.samsung.com/us/support/answer/ANS10002534/)、[华为应用启动管理](https://consumer.huawei.com/cn/support/content/zh-cn00458250/)、[荣耀后台运行](https://www.honor.com/cn/support/content/zh-cn00406916/)、[vivo 后台管理](https://kefu.vivo.com.cn/robot/imgmsgData/2616a9cd7cd64a5083a264d16e5767da/index_1.html)及 [OnePlus 用户手册](https://service.oneplus.com/content/dam/support/user-manuals/common/OxygenOS_14.0_User_Manual.pdf#page=122)。界面和安装包检查依据 [Android 自适应布局](https://developer.android.com/develop/ui/compose/layouts/adaptive/support-different-display-sizes)及 [16 KB 内存页兼容性说明](https://developer.android.com/guide/practices/page-sizes)。

## 界面与文案

Android 11 采用 320 × 560 dp 窗口及 1.4 倍系统字体。横屏使用左右分栏，滚轮与操作按钮同时可见。将时间从 07:00 调至 08:01 后旋转至竖屏，切换为键盘输入，小时与分钟均保持原值。

![小屏横屏时间选择器](1.9.3/landscape.png)

Android 17 采用约 674 dp 宽的窗口及 1.5 倍系统字体，检查深色模式、闹钟编辑和调休说明。该窗口模拟宽屏布局，未覆盖折叠屏铰链或实机开合过程。无邮件客户端时，应用显示复制邮箱地址和反馈模板的替代方式。测试未发送邮件。

| 宽屏深色模式 | 设置状态与手动检查 | 邮件反馈预览 |
| :---: | :---: | :---: |
| ![编辑调休闹钟](1.9.3/large.png) | ![设备后台与锁屏检查项](1.9.3/permissions.png) | ![可选择附上设备信息及响铃记录](1.9.3/email.png) |

## 自动化检查

| 检查项目 | 结果 |
| --- | --- |
| JVM 单元测试 | 40 项通过，无失败或跳过 |
| Android 8.1、11、17 设备测试 | 每个系统 16 项通过，合计 48 次 |
| 多语言 | 检查八种语言的设备指引、三类反馈模板及邮件字段，验证未选择附加信息时的正文 |
| Release Lint | 0 个错误、11 项警告，涉及依赖更新、应用语言配置和电池优化豁免 |
| 发行证书 | APK v2、v3 签名验证通过，与历史发行证书一致 |

## 真机验证范围

本次仅验证原生 Android 模拟器。仍需在 ColorOS、HyperOS、OriginOS、MagicOS、One UI 等厂商系统上测试整夜待机、应用清理、重启后首次解锁前、静音及不同勿扰策略下的可听性。当前结果无法确认此前 OPPO 真机亮屏后才响铃的问题已消除。重要日程建议同时设置系统闹钟。

© 2026 王子涵 · [返回首页](../README.md) · [公测反馈](https://github.com/wzh-zzZ/iRouse/issues/new?template=beta.yml)
