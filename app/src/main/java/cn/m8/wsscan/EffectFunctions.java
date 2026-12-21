package cn.m8.wsscan;

import java.util.*;
import java.util.regex.*;

/** Whole-clause dictionary shared by the pack compiler, card assistant and duel verifier.
 * Text is an input to strict matching, never a program or a source of privileges. */
final class EffectFunctions {
 private static final String TURN="【永】あなたのターン中、";
 private static final String OPP="【永】相手のターン中、";
 private static final String PLAY="【自】このカードが手札から舞台に置かれた時、そのターン中、";
 private static final Pattern POWER=Pattern.compile("("+TURN+"|"+OPP+"|"+PLAY+")このカードのパワーを＋(500|[1-9][05]00)。");
 private static final String CX="【永】あなたのキャラすべてに、パワーを＋1000し、ソウルを＋1。\n（[[";
 private static final String TRIGGER=".gif]]：このカードがトリガーした時、あなたは";
 private static final String GET="自分の控え室の", RETURN="を1枚選び、手札に戻してよい）";

 private static final String ASSIST="【永】応援 このカードの前のあなたのキャラすべてに、パワーを＋500。";
 private static final String ASSIST_LV="【永】応援 このカードの前のあなたのキャラすべてに、パワーを＋Ｘ。Ｘはそのキャラのレベル×500に等しい。";
 private static final String ENCORE="【自】アンコール ［手札のキャラを1枚控え室に置く］ （このカードが舞台から控え室に置かれた時、あなたはコストを払ってよい。そうしたら、このカードがいた枠に【レスト】して置く）";
 private static final String CHEAP="【永】あなたのストックが2枚以下なら、このカードのパワーを＋1500。";
 private static final String HEAL="【自】このカードが手札から舞台に置かれた時、あなたは自分のクロックの上から1枚を、控え室に置いてよい。";
 private static final String STOCK="自分の山札の上から1枚を、ストック置場に置いてよい）";
 private static String backup(int power,int level,int cost){
  return "【起】【カウンター】 助太刀"+power+" レベル"+level+" ［"+(cost==1?"(1) ":"")+"手札のこのカードを控え室に置く］ （あなたは自分のフロントアタックされているキャラを1枚選び、そのターン中、パワーを＋"+power+"）";
 }
 // Canonical Japanese terms, never downloaded aliases or translated prose.
 private static final class Spec {
  final String op,group,description;
  Spec(String op,String group,String description){this.op=op;this.group=group;this.description=description;}
 }
 private static final Map<String,Spec> FIXED=new LinkedHashMap<>(),OPS=new LinkedHashMap<>();
 private static void define(String jp,String op,String group,String desc){
  Spec v=new Spec(op,group,desc);
  if(FIXED.put(jp,v)!=null||OPS.put(op,v)!=null)throw new AssertionError(op);
 }
 static {
  define("【永】あなたはイベントと『助太刀』を手札からプレイできない。","BLOCK_COUNTER_EVENT","BLOCK","自己不能从手牌使用事件和助太刀");
  define("【永】相手のキャラすべてに、『【自】 アンコール ［(2)］』を与える。","FOE_ENCORE_2","FOE","对方全体获得支付 2 费再演");
  define("【自】相手のアタックフェイズの始めに、あなたはこのカードを前列のキャラのいない枠に動かしてよい。","MOVE_FRONT","MOVE","对方攻击阶段开始，可移至己方前列空格");
  define("【永】このカードはサイドアタックできない。","NO_SIDE","SIDE","自身不能侧击");
  define("【自】このカードが手札から舞台に置かれた時、あなたは自分の山札の上から2枚を、控え室に置く。それらのカードにクライマックスがあるなら、このカードを【レスト】する。","MILL2_REST_CX","ENTRY","手牌登场，牌顶 2 张送休息室，含高潮则自身横置");
  define("【自】このカードがアタックした時、あなたは自分のキャラを1枚選び、そのターン中、パワーを＋2500。","ATTACK_BOOST:2500","ATTACK","攻击宣言，己方 1 角色本回合力量 +2500");
  define("【自】このカードが【リバース】した時、このカードのバトル相手のレベルが相手のレベルより高いなら、あなたはそのキャラを山札の下に置いてよい。","BOTTOM_OVER","REVERSE","倒置时可将超过对方等级的战斗对手送牌库底");
  define("【起】［(1)］ そのターン中、このカードのパワーを＋2000。","ACT_POWER:2000","ACT","启动支付 1 费，本回合自身力量 +2000");
  define("【自】このカードがアタックした時、このカードの正面のキャラのレベルが3以上なら、そのターン中、このカードのパワーを＋6000。","ATTACK_L3:6000","ATTACK","攻击时正面等级至少 3，本回合自身力量 +6000");
  define("【自】このカードがアタックした時、このカードの正面のキャラのレベルが3以上なら、そのターン中、このカードのパワーを＋6000し、ソウルを＋2。","ATTACK_L3_SOUL","ATTACK","攻击时正面等级至少 3，本回合自身力量 +6000、魂 +2");
  define("【永】前列の中央の枠にこのカードがいるなら、このカードのパワーを＋1000。","CENTER:1000","CENTER","前列中央自身力量 +1000");
  define("【永】あなたの手札が6枚以上なら、このカードのパワーを＋1500。","HAND6:1500","HAND","手牌至少 6 张时自身力量 +1500");
  define("【永】他のあなたのキャラが1枚以下なら、このカードのパワーを＋1500。","FEW:1500","FEW","己方其他角色至多 1 个时自身力量 +1500");
  define("【自】［(2)］ このカードが手札から舞台に置かれた時、あなたはコストを払ってよい。そうしたら、あなたは自分の控え室のカードすべてを、山札に戻し、その山札をシャッフルする。","PLAY_RECYCLE_2","ENTRY","手牌登场，可付 2 费将休息室全部洗回牌库");
  define("【自】このカードが【リバース】した時、このカードのバトル相手のレベルが1以下なら、あなたはそのキャラを【リバース】してよい。","REVERSE_L1","REVERSE","倒置时可倒置等级不超过 1 的战斗对手");
  define("【自】あなたのクライマックスがクライマックス置場に置かれた時、あなたは自分のキャラを1枚選び、そのターン中、パワーを＋1000。","CX_BOOST:1000","CX_PLAY","己方高潮登场，己方 1 角色本回合力量 +1000");
 }
 static String counterPair(String e,int level){
  String start="【自】あなたがこのカードの『助太刀』を使った時、あなたは自分の";
  if(level==1&&e.equals(start+"山札の上から3枚を、控え室に置く。\n"+backup(2000,1,1)))return "BACKUP:2000;MILL3";
  if(level==2&&e.equals(start+"バトル中のキャラを1枚選び、そのターン中、次の能力を与える。『【自】 このカードのバトル相手が【リバース】した時、あなたはそのキャラを思い出にする。』\n"+backup(3000,2,1)))return "BACKUP:3000;MEMORY_ON_WIN";
  if(level==2&&e.equals("【自】［(2)］ あなたがこのカードの『助太刀』を使った時、あなたはコストを払ってよい。そうしたら、あなたは自分の控え室のカードすべてを、山札に戻し、その山札をシャッフルする。\n"+backup(2500,2,1)))return "BACKUP:2500;RECYCLE_2";
  return null;
 }
 static String group(String op){
  if(OPS.containsKey(op))return OPS.get(op).group;
  if(op.equals("HEAL_TOP")||op.startsWith("POWER_PLAY:"))return "ENTRY";
  if(op.startsWith("ASSIST"))return "ASSIST";
  return op.split(":")[0];
 }
 static String prompt(){
  StringBuilder out=new StringBuilder("応援 前方+500 ASSIST:500、等级×500 ASSIST_LEVEL；アンコール 弃角色 ENCORE_HAND；手牌登场治顶 HEAL_TOP；库存≤2自身+1500 LOW_STOCK:1500；己方回合/对方回合/手牌登场当回合自身加力 POWER_TURN:N/POWER_OPP:N/POWER_PLAY:N，N为原文数值；助太刀 BACKUP:N（如附带能力，先写助太刀，再按效果附加 ;MILL3 或 ;MEMORY_ON_WIN 或 ;RECYCLE_2）；无能力 VANILLA。全体+1000魂+1的高潮按图标 salvage/draw/gate/treasure/choice/stock/bounce 对应 CX:door/book/gate/treasure/choice/stock/bounce，每项均有 CX: 前缀。全场魂+2 CX:soul2；登场抽1给1人+2000魂+1 CX:draw2k；待机 CX:standby。");
  for(Spec spec:OPS.values())out.append(spec.description).append(" → ").append(spec.op).append("；");
  return out.toString();
 }
 static String character(String effect,int level){
   String rule;
   if(effect.equals(ASSIST))rule="ASSIST:500";
   else if(effect.equals(ASSIST_LV))rule="ASSIST_LEVEL";
   else if(effect.equals(ENCORE))rule="ENCORE_HAND";
   else if(effect.equals(CHEAP))rule="LOW_STOCK:1500";
   else if(effect.equals(HEAL))rule="HEAL_TOP";
   else if(level==1&&effect.equals(backup(1500,1,0)))rule="BACKUP:1500";
   else if(level==1&&effect.equals(backup(2000,1,1)))rule="BACKUP:2000";
   else if(level==2&&effect.equals(backup(3000,2,1)))rule="BACKUP:3000";
   else if(level==1&&effect.equals(backup(2500,1,1)))rule="BACKUP:2500";
   else if(level==2&&effect.equals(backup(3500,2,1)))rule="BACKUP:3500";
   else if(FIXED.containsKey(effect))rule=FIXED.get(effect).op;
   else{
    Matcher m=POWER.matcher(effect);
    if(!m.matches())return null;
    rule=(TURN.equals(m.group(1))?"POWER_TURN:":OPP.equals(m.group(1))?"POWER_OPP:":"POWER_PLAY:")+m.group(2);
   }
   return rule;
 }
 static String climax(String effect,String color){
   String rule;
   String text=effect.replace("CX置場","クライマックス置場");
   if(text.equals("【永】あなたのキャラすべてに、ソウルを＋2。"))rule="CX:soul2";
   else if(text.equals("【自】このカードが手札からクライマックス置場に置かれた時、あなたは1枚引き、自分のキャラを1枚選び、そのターン中、パワーを＋2000し、ソウルを＋1。"))rule="CX:draw2k";
   else if(color.equals("red")&&text.equals("【自】このカードが手札からクライマックス置場に置かれた時、[[standby.gif]]の効果を行う。\n（[[standby.gif]]：このカードがトリガーした時、あなたは自分の控え室の自分のレベル＋1以下のレベルのキャラを1枚選び、舞台の好きな枠に【レスト】して置いてよい）"))rule="CX:standby";
   else if(color.equals("red")&&effect.equals(CX+"salvage"+TRIGGER+GET+"キャラ"+RETURN))rule="CX:door";
   else if(color.equals("blue")&&effect.equals(CX+"draw"+TRIGGER+"1枚引いてよい）"))rule="CX:book";
   else if(color.equals("blue")&&(effect.equals(CX+"gate"+TRIGGER+GET+"クライマックス"+RETURN)||
                                  effect.equals(CX+"gate"+TRIGGER+GET+"CX"+RETURN)))rule="CX:gate";
   else if(color.equals("yellow")&&effect.equals(CX+"bounce"+TRIGGER+"相手のキャラを1枚選び、手札に戻してよい）"))rule="CX:bounce";
   else if(color.equals("yellow")&&effect.equals(CX+"choice"+TRIGGER+GET+"トリガーアイコンに[[soul.gif]]があるキャラを1枚選び、手札に戻すかストック置場に置いてよい）"))rule="CX:choice";
   else if(color.equals("green")&&effect.equals(CX+"treasure"+TRIGGER+"このカードを手札に戻す。あなたは"+STOCK))rule="CX:treasure";
   else if(color.equals("green")&&effect.equals(CX+"stock"+TRIGGER+STOCK))rule="CX:stock";
   else return null;
   return rule;
 }
 static String explain(String rule){
  if(OPS.containsKey(rule))return OPS.get(rule).description;
  if(rule.equals("VANILLA"))return "无效果（请确认不是缺失卡文）";
  String cx="己方全体 +1000 / 魂 +1；触发：";
  switch(rule){
   case "CX:soul2":return "己方全体魂 +2；触发请核实双魂";
   case "CX:draw2k":return "手牌打出时抽 1，己方 1 角色本回合力量 +2000、魂 +1；触发请核实双魂";
   case "CX:standby":return "手牌打出或触发时可从休息室选择等级≤自己等级+1的角色横置登场";
   case "CX:door":return cx+"可从休息室回收 1 张角色";
   case "CX:book":return cx+"可抽 1 张";
   case "CX:gate":return cx+"可从休息室回收 1 张高潮";
   case "CX:treasure":return cx+"本牌回手，可把牌库顶 1 张放入库存";
   case "CX:choice":return cx+"休息室带魂触发的角色可回手或入库存";
   case "CX:stock":return cx+"可把牌库顶 1 张放入库存";
   case "CX:bounce":return cx+"可将对方 1 个角色送回手牌";
   case "ASSIST_LEVEL":return "应援：此卡前方的己方角色各加自身等级 × 500 力量";
   case "ASSIST:500":return "应援：此卡前方的己方角色力量 +500";
   case "LOW_STOCK:1500":return "己方库存不超过 2 张时自身力量 +1500";
   case "HEAL_TOP":return "从手牌登场时，可将时计区最上方 1 张送入休息室";
   case "ENCORE_HAND":return "再演：弃 1 张手牌角色，原格横置登场";
   case "BACKUP:1500":return "助太刀 L1，弃本卡，0 费 +1500";
   case "BACKUP:2000":return "助太刀 L1，弃本卡，1 费 +2000";
   case "MILL3":return "使用助太刀时，自己牌顶 3 张送休息室";
   case "MEMORY_ON_WIN":return "本回合己方战斗角色令战斗对手倒置时，将对手送回忆区";
   case "RECYCLE_2":return "使用助太刀时可再付 2 费将休息室全部洗回牌库";
   case "BACKUP:2500":return "助太刀，弃本卡，1 费 +2500（所需等级见卡面）";
   case "BACKUP:3500":return "助太刀 L2，弃本卡，1 费 +3500";
   case "BACKUP:3000":return "助太刀 L2，弃本卡，1 费 +3000";
  }
  if(SharedLibrary.explain(rule)!=null)return SharedLibrary.explain(rule);
  return (rule.startsWith("POWER_PLAY:")?"从手牌登场的当回合":rule.startsWith("POWER_OPP:")?"对手回合":"己方回合")+"自身力量 +"+rule.substring(rule.indexOf(':')+1);
 }
}
