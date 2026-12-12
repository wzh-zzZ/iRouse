# 下载后，手机弹了安全提示怎么办？

我把 iRouse 的正式版放在[这个 GitHub 仓库的 Releases](https://github.com/wzh-zzZ/iRouse/releases/latest) 里。下载时看好文件名，装的是 `.apk`，旁边的 `.sha256` 是用来[核对文件](../README.md)的。

手机弹窗时，先看它具体写了什么。

- 如果问是否允许浏览器、文件管理器或 iRouse 安装应用，先确认刚才是从哪里点的安装，再决定是否允许。
- 如果提示开发者身份未经验证，先检查下载地址和签名。各家手机会按自己的验证结果提示，装了签名包也可能看到这一步。
- 如果明确提示恶意应用或高风险，**先停下来，别关掉安全防护。** 可以把机型、系统版本、下载地址和弹窗原文[发给我](mailto:iam_wzh@qq.com)。截图里有个人信息的话，记得遮掉。我会先核对文件，再看需要向哪个平台反馈。

包名是 `app.irouse.android`。正式版签名证书的 SHA-256 指纹是 `ee0560dd49ce61fefdc3f47e51a2739990aad709dd4601b2cbc8e4a8ed4d79e7`。如果装的是调试版，签名不同，不能直接覆盖。先别卸载，闹钟和记录都在里面。

[Android 站外安装说明](https://developer.android.com/distribute/marketing-tools/alternative-distribution) · [Google Play 保护机制](https://support.google.com/googleplay/answer/2812853?hl=zh-Hans) · [以后怎么更新](updates.md)

## 我查过的厂商验证和商店要求

这段是我在 2026 年 12 月 13 日记下来的，平台要求以后可能会变。现在从 GitHub 发，安装和更新都沿用同一个[签名证书](https://developer.android.com/studio/publish/app-signing)。如果以后交给商店托管签名，先确认老用户能不能直接升级。

[荣耀的互认说明](https://developer.honor.com/cn/doc/guides/101798)里提到了荣耀、OPPO、vivo 和小米。[小米的申请规范](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2366)也提到，没完成验证可能多一次安装确认。身份验证和商店上架要分开办，做过验证也可能还有安全提示。

以后办验证，我需要先在对应平台实名。按 [OPPO 的流程](https://open.oppomobile.com/documentation/page/info?id=13895)，从「应用分发 → 应用管理 → 应用验证」进去，核对包名、证书指纹和[互认涉及的信息](https://open.oppomobile.com/documentation/page/info?id=11139)。如果平台要求[签验证空包](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2324)，就在本机签，只交签好的文件。私钥、密钥库和密码都别上传。办完还得用手机从实际下载地址装一遍。

| 我看过的渠道 | 还要注意什么 |
| --- | --- |
| [OPPO 软件商店](https://open.oppomobile.com/new/developmentDoc/info?id=10035) | 要准备应用资料、隐私政策地址和截图。个人能否发这个类别、还要哪些资质及费用，得以提交时的要求为准。现在的版本能联网更新，不能照搬以前的离线包声明。 |
| [Galaxy Store](https://developer.samsung.com/galaxy-store/faq.html) | 当时查到免注册费和年费。免费应用也要申请[商业卖家资格](https://developer.samsung.com/galaxy-store/prepare.html)。 |
| [Google Play](https://support.google.com/googleplay/android-developer/answer/6112435) | 当时的注册费是一次性 25 美元。首次提交还要看账号的测试要求和权限声明。 |
| [F-Droid](https://f-droid.org/docs/Inclusion_Policy/) | 收录要求包含自由开源许可和可供审核构建的源码。这个仓库公开了，还没选开源许可证。 |

© 2026 王子涵
