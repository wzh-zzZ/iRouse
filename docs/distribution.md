# iRouse 发行与安装验证

核对日期为 2026 年 12 月 13 日。当前渠道为公开的 [GitHub Releases](https://github.com/wzh-zzZ/iRouse/releases/latest)，见[升级说明](updates.md)。发行 APK 的包名是 `app.irouse.android`。请将正式签名密钥和密码分开加密备份，后续发行沿用同一签名并递增版本号。详情见 [Android 应用签名](https://developer.android.com/studio/publish/app-signing)。

## 国内手机的安装提示

从浏览器或文件管理器打开 APK 时，可能遇到安装来源授权、开发者身份未验证、恶意应用扫描等不同提示。安装来源由用户与系统决定，开发者身份需要向对应平台申请确认，签名和校验值只能验证签名者及文件一致性。遇到恶意或高风险判定时，应暂停分发和安装，核对文件、收集具体机型和提示，通过对应平台申诉。参见 [Android 站外分发](https://developer.android.com/distribute/marketing-tools/alternative-distribution) 和 [Google Play 保护机制](https://support.google.com/googleplay/answer/2812853?hl=zh-Hans)。

**建议优先完成开发者身份验证。** [荣耀的四方互认说明](https://developer.honor.com/cn/doc/guides/101798)列出荣耀、OPPO、vivo、小米在中国大陆按包名、签名及认证结果互认的流程。各厂商独立审核。[小米的申请规范](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2366)明确未完成身份验证可能出现二次确认。验证不代表已经上架，也无法保证所有机型都免提示。

1. 由实际持有人选择一家合作平台，完成个人或企业实名认证。以 [OPPO 开发者身份验证指南](https://open.oppomobile.com/documentation/page/info?id=13895) 为例，进入「应用分发 → 应用管理 → 应用验证」。
2. 按平台要求获取待签名的验证空包，核对下载来源，在本机用正式发行密钥签名。按要求关联包名、上传签好的验证文件。具体空包要求以登录后的页面为准，参见 [小米操作指南](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2324)。不要上传私钥、密钥库或密码。
3. 核对包名与证书指纹，阅读[互认所涉及的信息共享说明](https://open.oppomobile.com/documentation/page/info?id=11139)，由持有人决定是否授权提交。审核后，用真实下载渠道在目标设备上检查安装提示。
4. 手机安装时核对实际使用的证书。若以后通过商店托管签名，应先确认商店分发证书和站外发行证书的兼容方案。

## 应用商店

- **OPPO 软件商店**　[上传指南](https://open.oppomobile.com/new/developmentDoc/info?id=10035)列出应用资料、隐私声明地址、截图等要求。需核实当前个人主体能否发布本品类、单机应用的资质和费用。不要将能通过身份验证理解为必然可上架。当前 GitHub 包包含联网与自更新能力，不能沿用此前离线候选包的单机声明。
- **Samsung Galaxy Store**　[费用说明](https://developer.samsung.com/galaxy-store/faq.html)确认无注册费和年费。[入驻说明](https://developer.samsung.com/galaxy-store/prepare.html)要求免费应用也申请商业卖家资格，需按所在地区完成审核。
- **Google Play**　[开发者账号注册](https://support.google.com/googleplay/android-developer/answer/6112435)需一次性支付 25 美元。首次提交还需按控制台要求准备应用包、测试和权限声明。
- **F-Droid**　[收录政策](https://f-droid.org/docs/Inclusion_Policy/)要求自由开源许可及可供审核构建的源码。项目已公开，尚未指定开源许可证。
