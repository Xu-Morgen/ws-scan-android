# GCR offline build and review

Use JDK 17, Python 3 UTF-8 and the existing signed-release environment. No model is required to reproduce a reviewed pack. Do not check proprietary cards, images, models, raw inference or credentials into this repository.

From the checkout in PowerShell:
Set the WS_* environment variables below to your own authorized local input paths first.

~~~powershell
$rev=$env:WS_REV
$live=$env:WS_LIVE
$terms=$env:WS_TERMS
$facts=$env:WS_FACTS
python tools/check_local_pack.py $rev "$rev\157.zip"
python tools/compile_library.py
python tools/effects.py $live $terms --facts $facts
python tools/gcr_fixture.py "$live\packs\157.zip"
$src='app\src\main\java\cn\m8\wsscan'
javac -encoding UTF-8 -d build\gcr\classes $src\Duel.java $src\DuelTactics.java $src\QuickStrategy.java $src\StageCondition.java $src\EffectFunctions.java $src\SharedLibrary.java $src\EffectAgentRule.java $src\DeckCode.java tools\DuelCheck.java tools\GcrCheck.java
java -Xmx768m -cp build\gcr\classes cn.m8.wsscan.GcrCheck build\gcr\fixture.tsv build\gcr\red.txt build\gcr\blue.txt
gradle.bat --offline :app:assembleRelease :app:lintRelease
~~~
Stop on any failure. Use the existing signing workflow, then run python tools/effect_catalog.py <signed-apk> <destination>. Compare every package to the signed APK index. The optional historical comparison in gcr_fixture.py is empty when there is no local pre-beta4 backup. The fixture and audit depend on the exact #157 snapshot and local evidence, not a live service.

The approved declarative sources are functions.tsv (complete clause SHA-256, opcode, explanation), programs.tsv (type, level, cost, ordered program) and verified-157.json (per-print JP digest, program, soul trigger). The installed index pins the entire data file. An opcode may implement one compound printed ability. Never admit arbitrary concatenations or interpret model-provided code. Gate new sets separately; review timing, costs, trait/name references and trigger icons before adding any new profile. Prefer a parameterized existing primitive over a new branch by card number. Test rejected as well as accepted cases. The initial study drafts in the private evidence directory are not release sources: do not replay old generation scripts over the reviewed files.

The runtime assistant is a separate whole-program check; a valid answer does not unlock missing expansion packs. Local batch candidates are constrained selections, not an independent blind accuracy benchmark. The practice engine still uses fixed ordering for some overlapping abilities.
