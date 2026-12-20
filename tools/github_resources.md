# 用 GitHub Releases 分发离线资源

使用单独的**公开资源仓库**；不要把 APK 和资源混用同一个 latest Release。APK 只读，不需要 GitHub 令牌。安装后，查卡、看图及识别可离线使用。首次下载及更新仍需联网；也可离线导入可信的 ZIP。

## 本地准备（Python 3.11+，仅标准库）

`github_resources.py` 只整理已生成的分片，不会下载图片、调用服务器、上传或修改原文件。请在仓库外保存以下输入：

1. 已保存的 `/sync` JSON 快照，版本 1，含 `series` 和 `packs` 两个数组。
2. 与快照匹配的单系列 ZIP 目录。逻辑文件名为 `<sid>.zip`、`<sid>-index.zip`、`<sid>-images.zip`，分别只含 `catalog/<sid>.json`、`indexes/<sid>.wsi`、`images/<img>.webp`。不能使用全量合并包。
3. 人工审核通过的 `approved.json`：键为逻辑文件名，值为对应 ZIP 的 **64 位小写 SHA-256**。每次写本次要公开的**全部**分片，不是只写增量。不要自动把整个目录加入白名单。未给 `--allow` 或内容为 `{}` 时，仅生成空目录清单。

例如，仅给一份原创示例卡文授权（以下哈希只适用于该版本的示例 ZIP）：

```json
{
  "990001.zip": "d74a2fed3571ed542d862d2adbf795687466d572e9137bd8e22027572591ffb3"
}
```

在项目根目录执行。目标目录必须不存在，其父目录必须已存在：

```text
python tools/github_resources.py --manifest ../input/sync-local.json --packs ../input/packs --allow ../input/approved.json --tag data-v1 --out ../data-v1
```

增量示例：上一份清单必须来自**同一仓库、已成功发布且仍可下载**的资源版本。只有 ZIP 的哈希不变才会复用旧标签。

```text
python tools/github_resources.py --manifest ../input/sync-local.json --packs ../input/packs --allow ../input/approved.json --tag data-v2 --previous ../data-v1/sync.json --out ../data-v2
```

工具会检查白名单、分片名、文件大小、哈希、ZIP 路径和 CRC，以及卡文条数、WSI2 头及索引哈希、WebP 文件标记。它不代替手机端完整校验，也不会识别素材版权或清洗 ZIP 内的私人信息。**ZIP 按原字节分发**，请逐项审查卡文、图片、译文、署名、衍生特征和元数据的公开分发权限，保留必要许可及来源说明。仅能个人使用或未经确认的素材不要加入。白名单过期时应重新审查，而非机械更新哈希。

## 发布与核验

1. 使用全新的标签（例如 `data-v2`）创建资源 Release 草稿。标签必须与命令行一致。仅上传输出目录中的 `sync.json` 和新增的 `<sha256>.zip`，不要上传上面的原始输入或审批文件。每个资源文件须小于 2 GiB，单次最多 999 个新 ZIP 加 1 份清单，见 [GitHub Releases 限制](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases#storage-and-bandwidth-quotas)。
2. 核对资源范围、许可和署名后再将其发布为最新正式版，不要发布为预览版。不要覆盖旧标签，或删掉当前清单仍引用的旧附件。需要断开旧版本依赖时，不传 `--previous` 即可导出完整的一套已授权分片。如需撤销公开分发，须另外检查和处理历史附件，仅移除当前清单中的条目并不会下架旧包。
3. 从未登录的客户端核对 [latest 附件](https://docs.github.com/en/repositories/releasing-projects-on-github/linking-to-releases#linking-to-the-latest-release) 和每个引用的下载地址。检查最终响应确为附件，并逐个比对长度和 SHA-256；清单与附件同源，校验和不是身份签名，请仅信任已核实的仓库。

## 清单格式

在 `https://github.com/<owner>/<repo>/releases/latest/download/sync.json` 提供版本 1 的清单：

- `series[]`：`id, code, name, zh, tw, count, hash`；`hash` 是解压后卡文 JSON 的 SHA-256。只包含获选分片涉及的系列。术语库与用户数据不属于本协议。
- `packs[]`：`sid, kind, name, url, count, refs, images, bytes, sha256, tag, asset`；识别包额外提供 `indexSha256`，对应解压后 WSI。类型为 `base`、`index`、`images`。逻辑 `name` 和 `url=packs/<name>` 用于兼容旧协议，并不是 GitHub 下载地址。
- 每个附件都锚定自己的 `tag`，实际地址固定为 `https://github.com/<owner>/<repo>/releases/download/<tag>/<sha256>.zip`。不要从清单接收任意域名或访问令牌。为使识别结果可以显示详情，请同时提供对应系列的基础卡文，优先安装卡文，再装识别和卡图包。

## 整包导入与卡图核验

导入 ZIP 不联网，也不信任包内自报的分片状态。下次打开「离线卡图包」时，应用使用当前来源的清单核对。首次核验用匹配 `series[].hash` 的本机卡文取候选 `img`，仅统计已安装的独立文件，不含临时缓存。按系列去重，跨系列共享的图片在各自分片中分别核验。数量、重现的 ZIP 字节数和 SHA-256 都匹配才记录为最新。清单未提供逐卡译文覆盖，卡文条数不等于翻译条数。

data-v2 的图片分片按 **图号**（不带扩展名）升序排列；使用 Python `zipfile.ZipInfo("images/"+code+".webp", (2026,1,1,0,0,0))`、`create_system=0`、`ZIP_STORED` 和默认文件属性。应用只向摘要写入这些 ZIP 字节，不生成第二份 ZIP。其他打包方式若无法重现，仍可按系列下载。通过下载校验后保存确切成员和内容指纹，后续检查逐一核对文件。Android 8.1+ 在文件身份、大小和纳秒级修改及状态变更时间均未变化时复用核验结果，否则重新计算内容指纹；Android 8.0 每次重算。缺失或内容不符的分片可重新安装。

JDK 17 离线回归（PowerShell，使用已配置的 Android SDK）：

```powershell
$src = 'app/src/main/java/cn/m8/wsscan'
$sdk = "$env:ANDROID_HOME/platforms/android-35/android.jar"
javac -encoding UTF-8 -cp $sdk -d build/tests "$src/Endpoint.java" "$src/Artwork.java" "$src/ImageShard.java" tools/ImageShardCheck.java
java -cp "build/tests;$sdk" cn.m8.wsscan.ImageShardCheck
```
