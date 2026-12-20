# 公开版本验收 · 2026-12-20

- [v1.5.0](https://github.com/Xu-Morgen/ws-scan-android/releases/tag/v1.5.0) 源码 7c00b7d010f2ad7898db9d179797bd092059ebe8，Android 8+，versionCode 7。离线构建及 JVM 下载测试通过；Android Lint 0 错误、27 警告。
- [data-v1](https://github.com/Xu-Morgen/ws-scan-resources/releases/tag/data-v1) 源码 6bdff1d1b1bae37c87f5b2a82eb3f4e255598ec1。对照 [SHA256SUMS](https://github.com/Xu-Morgen/ws-scan-resources/blob/data-v1/SHA256SUMS) 匿名回下载并校验 176/176 个附件；facts.py 复核清单及全部 173 个分片。
- 公开下载的 APK 为 3,447,495 字节。SHA-256：bbdef5d6b17ad0b093d18c28e9a53b4e70b5375a659ec3add44f40c1e0b291b5。zipalign、v2/v3 签名验证通过。证书 SHA-256：0c1ff6422758b29f763234d6fabe585b0b5a4649741d1a7fc535843a9491b4f4。
- Android 11 / API 30 x86_64 模拟器全新安装回下载版，空库启动。未配置自建服务或登录 GitHub，在应用内下载 DEMO 三包及 CPK 基础包，本机 169 条记录、1 张图、1 个视觉特征。复查识别包已是最新。
- 禁用模拟器移动数据及 Wi-Fi，确认无默认网络。未提供相机权限，从相册识别原创参考图得到 DEMO/EX-001，进入详情可见卡图和双语效果。此为同图冒烟测试，不代表实拍准确率。
- 断网导入公开整包后，171 个系列、69,719 条记录（含 1 张 DEMO），离线打开 SFN/S108-001 的稀有度和数值。恢复网络并冷启动，应用联网核对 171/171 个基础包均为最新，无需重复下载。

以上不是实体手机、实拍、全量 WS 视觉识别或全网络环境测试。公开 WS 卡号与数值不能代替图片、特征及效果库。
