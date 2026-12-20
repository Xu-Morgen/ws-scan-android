# WS 识卡 · 社区版

Android 8.0+ 的离线卡牌查询、视觉识别与对局卡组工具。非官方项目，不附带第三方卡牌数据库、图片、译文或特征库。应用可在没有译卡簿服务器的情况下使用。

[下载签名 APK](https://github.com/Xu-Morgen/ws-scan-android/releases/latest) · [资源与覆盖说明](https://github.com/Xu-Morgen/ws-scan-resources) · [更新记录](CHANGELOG.md)

## 第一次使用

1. 在 Android 8.0 及以上的设备上安装 Release 中的 APK。无需注册、登录或自建服务。
2. 在「资源 → 基础卡文包」中按系列代号搜索，点一行下载安装。[data-v2](https://github.com/Xu-Morgen/ws-scan-resources/releases/tag/data-v2) 已提供卡文、部分译文、图像和识别特征，也可[下载一体包](https://github.com/Xu-Morgen/ws-scan-resources/releases/download/data-v2/ws-full-v2.zip)后导入。v1.5.0 界面中的“只含卡号”提示针对旧库。大库实拍首选命中偏低，常用扫码建议先按系列安装识别分片；覆盖数量和测试限制见资源页。
3. 体验完整流程：分别安装 DEMO 的基础、识别和卡图包，用相册识别[示例图](https://github.com/Xu-Morgen/ws-scan-resources/releases/latest/download/demo.webp)。相机权限仅用于拍照识别。
4. 对局时打开「卡组」，点图看已收录的详情。可以分享 WSD1 卡组码，接收方还需安装相应资源。卡组码未加密，不含卡图、照片或服务凭据。

## 安装资源

- 默认使用 Xu-Morgen/ws-scan-resources。如需切换，点「资源」顶部的仓库名称，填入可信公开资源仓库的 `owner/repo`（不是应用源代码仓库，也不是网址）。分别选择基础卡文、识别特征和离线卡图。每类可以按系列下载或更新全部差异分片。建议先安装卡文，再安装相同系列的特征与图片。
- 也可以直接「导入离线资源 ZIP」。仅导入你有权使用且信任的文件，旧包可能覆盖新数据。卡组和收藏可在旧应用中导出 JSON 后手动导入；社区版有独立应用 ID，不直接访问其他应用数据。
- 下载后可开启「连接 → 仅离线使用」。照片只在手机处理。不保存 GitHub 密码或凭据。更新时 GitHub 会收到网络请求（包括 IP 地址和所请求的资源）。SHA-256 用于核验与仓库清单的一致性，并非独立的发布者签名。
- 可选的译卡簿地址用于在线核对卡文、单张补图和其他动态操作，默认留空。GitHub 只提供静态资源，不托管卡册，不提供在线推理。若同时配置了译卡簿，动态请求仍会发往配置的服务；不要填不可信的服务地址。

## 构建与验证

使用 Java 17、Gradle 8.11.1、Android SDK 35 / build-tools 35.0.0。配置 ANDROID_HOME 后运行：

    gradle :app:assembleDebug
    gradle :app:assembleRelease :app:lintRelease

Release 产物在 app/build/outputs/apk/release/，默认未签名。仅由维护者在仓库外对齐、签名和验证后发布。不要上传密钥、用户配置、数据库、样本及本机构建目录。发布 APK 和对应 SHA-256 到应用仓库的版本 Release。资源使用独立仓库，避免应用更新改变资源的 latest 链接。参见 [资源发布约定](tools/github_resources.md)。

原创代码采用 [0BSD](LICENSE)，不要求署名。AndroidX、Kotlin 等第三方组件仍遵循其原许可证，见 [第三方声明](app/src/main/res/raw/third_party.txt)。资源不随代码授权。本项目与发行商、素材权利人及资料网站无隶属关系。

JDK 离线传输层测试（无需 Android 设备）：

    javac -encoding UTF-8 -d build/tests app/src/main/java/cn/m8/wsscan/Endpoint.java app/src/main/java/cn/m8/wsscan/GitHubRelease.java tools/GitHubReleaseCheck.java
    java -cp build/tests cn.m8.wsscan.GitHubReleaseCheck
