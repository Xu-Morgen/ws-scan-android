# 公开版本验收 · 2026-12-20

- [v1.5.0](https://github.com/Xu-Morgen/ws-scan-android/releases/tag/v1.5.0) 源码 7c00b7d010f2ad7898db9d179797bd092059ebe8，Android 8+，versionCode 7。离线构建及 JVM 下载测试通过；Android Lint 0 错误、27 警告。
- [data-v1](https://github.com/Xu-Morgen/ws-scan-resources/releases/tag/data-v1) 源码 6bdff1d1b1bae37c87f5b2a82eb3f4e255598ec1。对照 [SHA256SUMS](https://github.com/Xu-Morgen/ws-scan-resources/blob/data-v1/SHA256SUMS) 匿名回下载并校验 176/176 个附件；facts.py 复核清单及全部 173 个分片。
- 公开下载的 APK 为 3,447,495 字节。SHA-256：bbdef5d6b17ad0b093d18c28e9a53b4e70b5375a659ec3add44f40c1e0b291b5。zipalign、v2/v3 签名验证通过。证书 SHA-256：0c1ff6422758b29f763234d6fabe585b0b5a4649741d1a7fc535843a9491b4f4。
- Android 11 / API 30 x86_64 模拟器全新安装回下载版，空库启动。未配置自建服务或登录 GitHub，在应用内下载 DEMO 三包及 CPK 基础包，本机 169 条记录、1 张图、1 个视觉特征。复查识别包已是最新。
- 禁用模拟器移动数据及 Wi-Fi，确认无默认网络。未提供相机权限，从相册识别原创参考图得到 DEMO/EX-001，进入详情可见卡图和双语效果。此为同图冒烟测试，不代表实拍准确率。
- 断网导入公开整包后，171 个系列、69,719 条记录（含 1 张 DEMO），离线打开 SFN/S108-001 的稀有度和数值。恢复网络并冷启动，应用联网核对 171/171 个基础包均为最新，无需重复下载。

以上不是实体手机、实拍、全量 WS 视觉识别或全网络环境测试。公开 WS 卡号与数值不能代替图片、特征及效果库。

## 1.5.1 · 2026-12-20

- 正式签名与 1.5.0 一致。versionCode 8，3,463,879 字节，SHA-256：325931892183ab09e29d5f0352096f5ee263def22347e1576d655c8247d79aad。离线 release 构建、zipalign、v2/v3、GitHubReleaseCheck、ImageShardCheck 通过。Lint 0 错误、27 警告。
- Android 11 模拟器：在正式版 1.5.0 导入本地测试集后覆盖安装，171 个卡文系列、5 个识别分片（1,887 条特征）及一张示例图保留。测试四种手动排序、空结果、清空、组合搜索 cPk 175、单库 CPK（164 条）冷启动恢复、离线查卡切换 SFN（765 张），以及在线目录搜索。
- 向测试安装追加来自本地 data-v2 快照的全部 149 个索引（含 DEMO），原有 5 个索引的时间及选中范围不变。切换全库后 34,994 个不同卡号。模拟器相册导入 6 张 CPK 实拍照片（5 个不同目标），首选卡号 6/6 正确，部分需人工确认。仅小样本回归，不代表真机取景或其他系列准确率。未将实拍样本发布。
