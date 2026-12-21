# V3 / RE0 蓝书离线助手 · WS-AI/1

本地练习，不是赛事裁判。分析和制包在对局外；手机只加载受限数据。没有发布、上传或远程推理步骤。
本版支持 BLUE_BOOK 一种构筑模板，不支持任意 WSD1 自动生成；不应为开放未知卡而放松验证。

## 可复现流程（工程目录，PowerShell，Python 3.12 + JDK 17）

先按 GCR.md 的相同本地证据版本再生成 SharedLibrary 和效果包，或使用对应签名版所在工程的 build/effects。$study 为本地已审核的研究目录，$packs 为本机卡文 ZIP 所在目录；只可使用已获授权的输入，缺失时停止，不从互联网取样。

Set the WS_* environment variables below to your own authorized local input paths first.

~~~powershell
$study=$env:WS_STUDY
$packs=$env:WS_PACKS
$src='app\src\main\java\cn\m8\wsscan'
python tools\check_rz_pack.py $study "$packs\72.zip" build\rz-review
python tools\assistant_pack.py "$study\RZ-deck.txt" "$packs\72.zip" build\effects\ws-effects-72.zip build\rz --test-fixture
$files='Duel','DuelTactics','QuickStrategy','StageCondition','EffectFunctions','SharedLibrary','EffectAgentRule','DeckCode' | ForEach-Object {"$src\$_.java"}
javac -encoding UTF-8 -d build\rz\classes $files tools\DuelCheck.java tools\RzCheck.java
Push-Location build\rz
java -Xmx512m -cp classes cn.m8.wsscan.RzCheck 600
Pop-Location
~~~

逐步检查退出码。旧索引比对参数 build\rz-review 可省略；提供时须有 beta4 原始 effects-v1.json 和 ws-effects-72.zip。--test-fixture 仅为本机测试写出 fixture.tsv 和 RZ-deck.txt；这些不装入 APK。对外的助手是 RZ-Emilia-AI.zip，analysis.csv 和 strategy.tsv 供审核。助手 ZIP 不收录图片、牌库原文、凭据、模型权重、第三方策略脚本或可执行文件。

## 分工与信任边界

1. 编译器校验已审核原文、卡号、特征、数值和触发元数据。原始三轮记录来自前序本地实验；遇到争议只认单独复核，未核对图标不得猜测。全员条件由 tools/all-fields.tsv 定义：指令、STAGE/FRONT/BACK、INCLUDE/OTHER、最低人数、TRAIT/NAME/NAME_PART/COLOR/STANDING、若干备选值。先筛选己方指定区域非空槽位，再逐个角色匹配其中任一值；OTHER 排除自身；仅最低人数为 0 时可空集成立。状态变化后重算。现版每条完整程序至多绑定一个全员谓词，多个不同谓词须先扩展绑定方式，不能互相覆盖。
2. assistant_pack.py 读取 WSD1、基础卡文和已固定的系列规则，重新编译核对后统计等级、颜色、角色和名称关联。quick_strategy.py 按审核过的原型生成 WSQS：17 种职责、105 个有界参数和逐卡张数，不是训练或自由生成的脚本。缺搭档、高潮或关键角色则中止。新增构筑须单独验证分析、参数和局面反例。
3. 导入包仅允许 assistant.json（说明和校验值）、deck.txt（WSD1）、strategy.tsv（WSQS/1）、effects.json（APK 目录已固定的 #72 内容）。安装前核对大小、条目、哈希和牌表。包内摘要不证明作者身份，只从可信方导入。安装后只向本助手对局提供牌表内的卡效，不更新全局效果库。卡组副本不随删除助手而删除。同 ID 不同内容须先移除再安装。
4. 开局仍校验基础卡文、卡片信息、卡效签名、卡组数量与策略。只有对手使用 WSQS；玩家可手动操作或托管。手机根据当前可见局面执行规则和评分，不在对局里询问模型或重生成策略；单卡编译的可选内网复核与对战完全隔离。
5. 模拟回放检查不是胜率评测。覆盖升级后用飞行模式核验相册、卡组、助手导入、镜像演示、当前卡组挑战、托管、冷启动和错误包。只在本机处理实拍或相册；不带样本发布，也不以同源图测试推断实拍准确率。

## 下一阶段

将角色标注和组合关系从蓝书原型推广到可审核的多构筑方案；把未覆盖条件、费用、目标、时点回流为函数库的新增需求。策略候选只在制包端由本地模型提议；先过规则与信息可见性测试，再用未参与调参的种子换边评测，冻结策略版本后方可导入手机。不能用原型胜率替代正式版本或原版 AI 的直接对照。
