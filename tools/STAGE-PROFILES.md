# V3 参数字段：#72 本地开发快照

本轮只编译数据并验证 Java 引擎。未更新 beta5 签名目录或任何 APK，开发包和旧版 APK 不兼容。旧版助手与蓝书证据仍按 RZ.md 复核。未调用模型，未给未识别的触发图标赋默认值。

## 输入和绑定

- stage_profiles.py 固定原始 catalog/72.json 和原 beta5 #72 ZIP 的 SHA-256。只处理未在 beta5 收录的角色；要求逐行完整匹配、时点不冲突、所有操作都属于已接通的白名单，助太刀检查主指令、等级和附加能力。单行能匹配不代表整卡可用。
- v3-fields.json 为离线生成的锁表。prints 每条保存完整原文 SHA-256、顺序程序和 effect-v1 面板指纹。fields 每条为 [[动作,回合,选择器,阈值,数值,...备选项],说明]。操作名后缀仅用于区分参数，不作为鉴权依据。compile_library.py 生成 Java 常量；客户端不解释外部参数，额外核验面板、原文、特征、卡号和程序的联合指纹。原有 ZIP 目录及触发复核仍是独立准入门槛。
- 对战中每条指令独立绑定。MIN/EACH 排除来源，EARLY 看全场；特征按角色做或，同一人多特征不重计。SUPPORT 检查相邻前方和当前等级。持续修正按当前局面重算，攻击/登场修正结算后保留到回合结束。绊限打出，非绊的手牌登场也可由效果从手牌登场；BURN2 的 2 表示弃两张，费用和伤害分别看阈值、数值。真实效果仍以卡面为准，不宣称覆盖赛事全部时点。
- build/v3-fields/72.json 与 ws-effects-72.zip 内 effects/72.json 相同，cards[卡号]=[指纹,程序,魂触发]，-1 始终待核。fields.json 只给出新参数操作，旧指令复用旧库。Web 端若不执行等价引擎，只应显示编译结果，不得将收录等同于已能对战。

## 重现（工程根目录，JDK17 和 Python 3.12）

$facts 见 GCR.md，$packs 和 $src 见 RZ.md；先设置路径。逐项检查退出码，缺少本地证据就停止。原 beta5 的 build/effects 也可作 $base。核查新规则时先生成到单独临时目录与锁表比较，不自动改写白名单。

~~~powershell
$base='build\before-v3-fields-1221'
$out='build\v3-fields'
python tools\compile_library.py
python tools\check_stage_profiles.py "$packs\72.zip" "$base\ws-effects-72.zip" $facts
$files='Duel','DuelTactics','QuickStrategy','StageCondition','EffectFunctions','SharedLibrary','EffectAgentRule','DeckCode' | ForEach-Object {"$src\$_.java"}
javac -encoding UTF-8 -d "$out\classes" $files tools\DuelCheck.java tools\StageProfilesCheck.java
java -cp "$out\classes" cn.m8.wsscan.StageProfilesCheck "$out\ops.txt" "$out\programs.txt"
~~~

StageProfilesCheck 使用合成面板与固定触发以隔离结算逻辑，不写入正式数据。不要直接运行 effects.py 覆盖签名版 assets；整库开发对照时需先把 effects.OUT 和 effects.ASSETS 分别指向 build/v3-fields/full 及其 assets 子目录。
