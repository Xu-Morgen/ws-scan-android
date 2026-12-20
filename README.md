# WS 识卡 · 社区版

Android 8.0+ 的离线卡牌查询、视觉识别与对局卡组工具。非官方项目，不附带第三方卡牌数据库、图片、译文或特征库。应用可在没有译卡簿服务器的情况下使用。

[下载签名 APK](https://github.com/Xu-Morgen/ws-scan-android/releases/latest) · [资源与覆盖说明](https://github.com/Xu-Morgen/ws-scan-resources) · [更新记录](CHANGELOG.md)

## 第一次使用

1. 在 Android 8.0 及以上的设备上安装 Release 中的 APK。无需注册、登录或自建服务。
2. 在「资源 → 基础卡文包」中按系列代码搜索，点一行下载安装。再装同系列的识别特征；离线卡图可选。实际可用的系列以[资源库最新正式版](https://github.com/Xu-Morgen/ws-scan-resources/releases/latest)和应用内「已发布」为准。只有 DEMO 时，请等待新版资源发布，或自行导入可信 ZIP；升级 APK 不会自动安装数据库。
3. 体验完整流程：分别安装 DEMO 的基础、识别和卡图包，用相册识别[示例图](https://github.com/Xu-Morgen/ws-scan-resources/releases/latest/download/demo.webp)。相机权限仅用于拍照识别。
4. 对局时打开「卡组」，点图看已收录的详情。可以分享 WSD1 卡组码，接收方还需安装相应资源。卡组码未加密，不含卡图、照片或服务凭据。

## 检查更新（1.5.2 起）

进入应用时默认每 24 小时最多自动检查一次，不在后台定时唤醒。到「资源 → 检查更新」可关闭自动检查或点「立即检查」重试。仅离线模式不发起检查。联网检查时 GitHub 会收到请求和 IP 地址，不发送照片、卡组、已装系列列表或服务令牌。

- 应用：只读取本仓库最新正式版的跳转信息（标签格式 v主.次.修订），发现新版后点首页提示前往 GitHub 下载，手动覆盖安装。切换资源来源不会改变应用更新地址。
- 资源：只读取所选 GitHub 仓库的 sync.json，在本机比对已装卡文、带 indexSha256 的系列识别库和有下载凭据的卡图包。不自动联系自建服务检查更新。ZIP 导入的卡图请在「离线卡图包」中核验。不会把未装分片算作更新。
- 首页提示 → 查看差异 → 核对后确认下载。差异不一定表示仓库较新，可能是本机有独立译文；不会自动覆盖。常规资源列表中的「更新全部」仍包含未安装的系列。

## 快速选库（1.5.1 起）

- 点扫描首页上方的系列名或「全库」，输入代码、中日文系列名或编号。可用空格组合条件（例如 `cpk 175`），不区分字母大小写、全半角。选择单系列后，重启或更新仍保留该范围；点「全库扫描」恢复所有分片。
- 查卡、查卡加牌的「全系列」只切换查卡范围。三个资源下载列表也能筛选；点一行只下载该系列，「更新全部」始终面向该类别全部差异。
- 排序可选新增时间双向、系列代码 A-Z / Z-A。已安装库按本机首次安装时间（旧库升级时取文件修改时间），更新不置顶。远端按清单新增时间，缺失时用本机首次发现该分包时间，同批按系列编号排序，并可按安装状态排列。这里的时间不是卡牌发售日。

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
