# 安装来源与安全提示

公测版通过 [GitHub Releases](https://github.com/wzh-zzZ/iRouse/releases/latest) 发布。请下载扩展名为 `.apk` 的安装包。对应的 `.sha256` 文件用于[校验下载内容](../README.md)。

## 安装提示处理

- **安装来源授权**。请核对发起安装的浏览器、文件管理器或 iRouse，再决定是否授权。
- **开发者身份未经验证**。请核对下载地址及签名证书。即使安装包已签名，设备仍可能显示厂商验证提示。
- **恶意应用或高风险提示**。请暂停安装并保留系统安全防护。可将机型、系统版本、下载地址及提示原文[提交给开发者](mailto:iam_wzh@qq.com)。请事先遮盖截图中的个人信息。

包名为 `app.irouse.android`。公测版签名证书的 SHA-256 指纹为 `ee0560dd49ce61fefdc3f47e51a2739990aad709dd4601b2cbc8e4a8ed4d79e7`。不同签名的调试版无法直接覆盖安装。卸载前请注意本地数据及闹钟将被清除。

[Android 站外安装说明](https://developer.android.com/distribute/marketing-tools/alternative-distribution) · [Google Play 保护机制](https://support.google.com/googleplay/answer/2812853?hl=zh-Hans) · [版本更新](updates.md)

## 厂商验证与应用商店

以下信息为 2026 年 12 月 13 日的分发资料记录，具体要求以各平台当前规则为准。现有 GitHub 发行版使用同一[签名证书](https://developer.android.com/studio/publish/app-signing)。若改用商店托管签名，需先评估原有安装版本的升级兼容性。

[荣耀互认说明](https://developer.honor.com/cn/doc/guides/101798)涉及荣耀、OPPO、vivo 和小米。[小米申请规范](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2366)列出了应用验证要求。完成身份验证与应用商店上架属于不同流程，验证通过后仍可能出现安装提示。

按 [OPPO 应用验证流程](https://open.oppomobile.com/documentation/page/info?id=13895)，开发者需完成实名认证，在「应用分发 → 应用管理 → 应用验证」中核对包名、证书指纹及[互认信息](https://open.oppomobile.com/documentation/page/info?id=11139)。如平台要求[签署验证空包](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2324)，仅在本机签名并提交签名后的文件。请勿上传私钥、密钥库或密码。

| 分发渠道 | 发布前核对事项 |
| --- | --- |
| [OPPO 软件商店](https://open.oppomobile.com/new/developmentDoc/info?id=10035) | 需提交应用资料、隐私政策地址及截图。个人开发者的品类限制、资质和费用以提交时的要求为准。材料应说明联网更新功能。 |
| [Galaxy Store](https://developer.samsung.com/galaxy-store/faq.html) | 资料显示免注册费及年费。免费应用仍需申请[商业卖家资格](https://developer.samsung.com/galaxy-store/prepare.html)。 |
| [Google Play](https://support.google.com/googleplay/android-developer/answer/6112435) | 资料所列注册费为一次性 25 美元。首次提交前需核对账号测试要求及权限声明。 |
| [F-Droid](https://f-droid.org/docs/Inclusion_Policy/) | 收录要求包含自由开源许可和可供审核构建的源码。当前项目尚未采用开源许可证。 |

© 2026 王子涵
