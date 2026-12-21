package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Decks are references, never trusted sources of rules, card text or executable content. */
final class DuelLobby {
 private final MainActivity a;
 private final Map<String,Integer> source=new HashMap<>();
 private EffectPacks effects;
 private final JSONArray starters;
 private final Map<String,JSONObject> data=new HashMap<>();
 private boolean installed;
 private static final String PREFIX="CPK/WE53-";
 // Short training labels, not card names or authoritative translations.
 private static final String[] LABELS=("|进攻强化·换位|时计交换·理牌|呼叫 40|揭示·除去|检索事件·应援|牺牲·换人|高潮计数·看四|倒置回手·回忆|交换 68/32|首轮回收·检索|同名集结|减力·救援|标记应援·再演|交换 70/30·相杀|敌方计数·回收|联动 30·取消入库|助太刀 2000·落三|等级应援·换人|助太刀 2500·经验|突击·送顶|封反击·时计换人|重置库存·交换|组合 61·联动 31|早出·治疗·应援|治疗·联动 32|抽弃·交换|分身·联动 33|联动 70·再攻|反击·治疗或横置|扉·联动 16|扉·联动 23|扉·联动 25|扉·联动 27|理牌·后列呼叫|揭示·回收|弃高潮·羁绊|经验 8000|等级交换·看三|时计检索·看顶|呼叫 03|集中·应援|回收·取消入库|揭示强化·回收|禁移动·换高潮|抽弃·落二|手牌强化·移动|书应援·集中|送底·重排|强化·触发增益|联动 68·落三|回收 65·保护|对二级强化·交换|书联动·看五|全场应援·联动 69|再演·高潮强化|进攻强化·追加伤害|倒置送底·交换|书强化·封启动|助太刀 2500·除去|牺牲回收·弹回|组合 23·换位|联动 69·送底|免刷新·闹钟|经验早出·联动 70|治疗·联动 69|揭示·治疗或重洗|回收·等级区经验|门·联动 50|书·抽牌加魂|门·联动 28/64").split("\\|");
 private static String rule(JSONObject m)throws Exception{
  String r=m.getString("rule");return r.equals("P02S")?"40":r.equals("P04EX")?"38":r;
 }
 private static String label(String r){return r.equals("P01")?"检索·赋予再演":LABELS[Integer.parseInt(r)];}
 private static String type(JSONObject m){
  switch(m.optString("type")){case "ch":return "キャラ";case "ev":return "イベント";default:return "クライマックス";}
 }
 private static JSONObject read(Context a)throws Exception{
  JSONObject p=new JSONObject(Endpoint.string(a.getAssets().open("cpk-practice.json"),300000));
  if(p.getInt("version")!=1||p.getInt("sid")!=175||p.getJSONObject("cards").length()!=168)throw new IOException("补充包不完整");
  return p;
 }
 static Library practice(Context a)throws Exception{
  JSONObject cards=read(a).getJSONObject("cards");JSONArray list=new JSONArray();
  for(Iterator<String> it=cards.keys();it.hasNext();){
   String id=it.next();JSONObject m=cards.getJSONObject(id);String r=rule(m);
   list.put(new JSONObject().put("id",id).put("type",type(m)).put("title","练习 "+r+" · "+label(r))
     .put("level",m.getInt("level")).put("soul",m.getInt("soul")).put("cost",m.getInt("cost"))
     .put("power",m.getInt("power")).put("color",m.getString("color")).put("img","").put("rare","")
     .put("practice",true).put("jp","").put("zh","内置练习索引，非正式卡名。安装 CPK 基础卡文查看原文。"));
  }
  return new Library(175,list,null);
 }
 private DuelLobby(MainActivity a)throws Exception{
  this.a=a;starters=read(a).getJSONArray("decks");installed=Library.file(a,175,".json").isFile();
 }
 static void open(MainActivity a,JSONObject deck){
  try{new DuelLobby(a).menu(deck);}catch(Exception e){a.say("无法载入 CPK 对战补充包");}
 }
 private void menu(JSONObject deck)throws Exception{
  List<String> names=new ArrayList<>();
  for(int i=0;i<starters.length();i++)names.add(starters.getJSONObject(i).getString("name"));
  String[] items=deck==null?new String[]{"快速开局 · "+names.get(0),"快速开局 · "+names.get(1),
   "加入我的卡组 · "+names.get(0),"加入我的卡组 · "+names.get(1),"补充包说明"}:
   new String[]{"挑战 AI · "+names.get(0),"挑战 AI · "+names.get(1),"镜像对战 · 同一副牌","选择其他已存卡组作为 AI","检查这副卡组","卡效助手 · 设置本地 Agent","补充包说明"};
  new AlertDialog.Builder(a).setTitle(deck==null?"超辉夜姬 · 对战练习":deck.optString("name")+" · 对战测试版")
   .setItems(items,(w,i)->{
    if(deck==null){
     if(i<2)start(starters.optJSONObject(i),starters.optJSONObject(1-i));
     else if(i<4)add(starters.optJSONObject(i-2));else info();
    }else if(i<3)start(deck,i==2?deck:starters.optJSONObject(i));
    else if(i==3)other(deck);else if(i==4)load(deck,null,0,false);
    else if(i==5)EffectAgent.open(a,deck);else info();
   }).setNegativeButton("返回",null).show();
 }
 private void info(){
  new AlertDialog.Builder(a).setTitle("CPK / WE53 · 168 个编号")
   .setMessage("两套 50 张预组可直接加入卡组；对战需下载 #175 效果包。加入卡组后可编辑、复制 WSD1 自有码。未装 CPK 卡文时仅显示训练简称；安装系列 175 后可查原文。\n\n正常规则检查 50 张、同名上限、至多 8 张高潮；不含赛事禁限表。普通、进阶和已安装的专属策略均离线运行，不请求模型。非赛事裁判。部分同时发动按固定顺序处理，特殊时点和选项尚未逐项验收。\n\n其他系列必须安装对应的卡文和效果包。待核对卡请用卡效助手；未收录的卡不能开局。")
   .setPositiveButton("知道了",null).show();
 }
 private void other(JSONObject deck){
  JSONArray list=a.collection.decks();String[] names=new String[list.length()];
  for(int i=0;i<list.length();i++)names[i]=list.optJSONObject(i).optString("name");
  new AlertDialog.Builder(a).setTitle("对手使用").setItems(names,(d,i)->start(deck,list.optJSONObject(i))).show();
 }
 private void add(JSONObject source){
  try{
   String base="CPK · "+source.getString("name"),name=base;int i=2;
   while(a.collection.find(name)>=0)name=base+" ("+(i++)+")";
   JSONObject cards=source.getJSONObject("cards");
   Map<String,Integer> counts=new LinkedHashMap<>(),sids=new LinkedHashMap<>();
   for(Iterator<String> it=cards.keys();it.hasNext();){String id=it.next();counts.put(id,cards.getInt(id));sids.put(id,175);}
   DeckCode code=DeckCode.decode(DeckCode.encode(name,counts,sids));
   Library lib=installed?Library.reference(a,175):practice(a);
   Map<String,JSONObject> rows=new HashMap<>();for(String id:counts.keySet())if(lib.cards.containsKey(id))rows.put(id,lib.cards.get(id));
   a.room.display(a.collection.append(name,code,sids,rows));
  }catch(Exception ex){a.say("未能添加预组，请检查卡册容量和 CPK 卡文");}
 }
 private DuelTactics.Mode mode=DuelTactics.Mode.BASIC;
 private OfflineAssistant assistant;
 static void challenge(MainActivity a,JSONObject mine,OfflineAssistant pack){
  try{
   DuelLobby lobby=new DuelLobby(a);
   lobby.assistant=pack;lobby.mode=DuelTactics.Mode.SEARCH;
   lobby.first(mine==null?pack.deck:mine,pack.deck);
  }catch(Exception invalid){a.say("无法打开离线助手，请检查资源");}
 }
 private void start(JSONObject mine,JSONObject bot){
  new AlertDialog.Builder(a).setTitle("选择 AI 对手").setItems(new String[]{
    "普通 · 本地规则","进阶 · 本地搜索"},(d,i)->{
   mode=i==0?DuelTactics.Mode.BASIC:DuelTactics.Mode.SEARCH;
   first(mine,bot);
  }).setNegativeButton("返回",null).show();
 }
 private void first(JSONObject mine,JSONObject bot){
  new AlertDialog.Builder(a).setTitle("先后攻 · 对手："+bot.optString("name"))
   .setMessage((assistant!=null?"快速策略 · 手机离线执行，助手自带预组卡效。其他牌需配套效果包。":"双方均需对应系列效果包。"+(installed?"读取已装卡文，核验原文及面板。":"未装 CPK 卡文，使用内置训练简称。"))+"\n练习版 · 同时发动部分按固定顺序，结果不作赛事裁定。")
   .setPositiveButton("我先攻",(w,i)->load(mine,bot,0,false))
   .setNegativeButton("我后攻",(w,i)->load(mine,bot,1,false))
   .setNeutralButton("AI 演示整局",(w,i)->demoChoice(mine,bot)).show();
 }
 private void demoChoice(JSONObject mine,JSONObject bot){
  if(assistant==null||mine!=bot){load(mine,bot,0,true);return;}
  new AlertDialog.Builder(a).setTitle("蓝书镜像 · AI 演示").setItems(new String[]{"随机开局","固定练习局 · 星幕"},(v,i)->load(mine,bot,0,true,i==1)).setNegativeButton("返回",null).show();
 }
 private void load(JSONObject mine,JSONObject bot,int first,boolean demo){load(mine,bot,first,demo,false);}
 private void load(JSONObject mine,JSONObject bot,int first,boolean demo,boolean fixed){
  if(a.busy){a.say("请等当前任务完成");return;}
  a.busy=true;
  AlertDialog progress=new AlertDialog.Builder(a).setMessage("检查卡组与本地规则…").setCancelable(false).show();
  a.net.execute(()->{
   Duel game=null;String msg=null;
   try{
    effects=new EffectPacks(a);data.clear();source.clear();
    Set<String> needed=new HashSet<>();
    for(JSONObject d:new JSONObject[]{mine,bot})if(d!=null){
     JSONObject cards=d.getJSONObject("cards");long total=CollectionBook.total(cards);
     if(total!=50)throw new IOException(d.optString("name")+" · 需要正好 50 张，目前 "+total+" 张");
     for(Iterator<String> it=cards.keys();it.hasNext();)needed.add(it.next());
    }
    if(needed.stream().anyMatch(id->id.startsWith(PREFIX))){
     effects.cards(175);
     if(installed)resolve(175,needed);
    }
    needed.removeIf(id->id.startsWith(PREFIX));
    Set<Integer> order=new LinkedHashSet<>();
    if(assistant!=null){
     if(!Library.file(a,assistant.sid,".json").isFile())throw new IOException("请先安装 #"+assistant.sid+" 基础卡文");
     order.add(assistant.sid);
    }
    for(String id:needed){int sid=a.collection.sid(id);if(sid!=Integer.MIN_VALUE)order.add(sid);}
    for(int i=0;i<a.catalog.length();i++)order.add(a.catalog.getJSONObject(i).getInt("id"));
    for(int sid:order){if(needed.isEmpty())break;if(sid!=175)try{resolve(sid,needed);}catch(IOException ignored){}}
    List<Duel.Card> me=build(mine);
    if(bot!=null){
     List<Duel.Card> opponent=build(bot);
     if(assistant!=null)assistant.policy.validate(opponent);
     game=new Duel(me,opponent,fixed?260000L:new Random().nextLong(),first,demo,mode,assistant==null?null:assistant.policy,demo);
    }
   }catch(Exception ex){msg=ex.getMessage()==null?"本地资源异常":ex.getMessage();}
   Duel result=game;String error=msg;
   a.runOnUiThread(()->{
    a.busy=false;if(a.isDestroyed()||a.isFinishing())return;progress.dismiss();
    if(error!=null||result==null){
     AlertDialog.Builder message=new AlertDialog.Builder(a).setTitle(error==null?"基本检查通过":"未开局")
     .setMessage(error==null?"50 张、同名及高潮数量符合练习要求，规则可载入。未检查赛事禁限表。":error)
     .setPositiveButton("返回",null);
     if(error!=null)message.setNeutralButton("前往资源",(d,w)->a.packs.chooser());
     message.show();
    }else {
     // Keep the resolved offline rows separate from engine identities and rule text.
     DuelScreen.open(a,result,new HashMap<>(data));
    }
   });
  });
 }
 private void resolve(int sid,Set<String> needed)throws Exception{
  JSONArray rows=Library.rows(a,sid);Set<String> seen=new HashSet<>();
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.getJSONObject(i);String id=row.getString("id");
   if(!seen.add(id)&&Integer.valueOf(sid).equals(source.get(id)))throw new JSONException("系列中存在重复卡号："+id);
   int expected=a.collection.sid(id);
   if(sid!=175&&expected!=Integer.MIN_VALUE&&expected!=sid&&Library.file(a,expected,".json").isFile())continue;
   if(needed.remove(id)){data.put(id,row);source.put(id,sid);}
  }
 }
 private List<Duel.Card> build(JSONObject deck)throws Exception{
  List<Duel.Card> result=new ArrayList<>();List<String> errors=new ArrayList<>();JSONObject cards=deck.getJSONObject("cards");
  for(Iterator<String> it=cards.keys();it.hasNext();){
   String id=it.next();int n=cards.getInt(id);if(n<=0||n>50)throw new IOException("卡牌数量无效");
   try{Duel.Card c=loadCard(id);while(n-->0)result.add(c);}
   catch(Exception e){errors.add(id+" · "+(e instanceof IOException?e.getMessage():"缺少有效的卡文数据"));}
  }
  if(!errors.isEmpty())throw new IOException(deck.optString("name")+" · "+errors.size()+" 种卡不可用\n"+String.join("\n",errors));
  Duel.validate(result);return result;
 }
 private static String hash(String s)throws Exception{
  StringBuilder h=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)))
   h.append(Integer.toHexString(256+(b&255)).substring(1));return h.toString();
 }
 private Duel.Card loadCard(String id)throws Exception{
  JSONObject c=data.get(id),m=id.startsWith(PREFIX)?effects.cards(175).optJSONObject(id):null;
  String r,trigger,title,body,kind;boolean vr,trait,music=false,band=false;List<String> tags=new ArrayList<>();
  if(m!=null){
   r=rule(m);trigger=m.getString("trigger");vr=m.getBoolean("vr");trait=m.getBoolean("trait");
   if(installed){
    if(c==null)throw new IOException("当前 CPK 包缺卡");
    JSONArray arr=c.getJSONArray("features");StringBuilder src=new StringBuilder(c.getString("title"));
    for(int i=0;i<arr.length();i++)src.append('\n').append(arr.getString(i));
    if(!hash(c.getString("jp")).equals(m.getString("sha256"))||!hash(src.toString()).equals(m.getString("identity"))||
      !type(m).equals(c.getString("type")))throw new IOException("原文、名称或特征与补充包不符");
    for(String k:new String[]{"color","level","cost","power","soul"})if(!m.get(k).equals(c.get(k)))throw new IOException("面板与补充包不符");
   }
   kind=type(m);title=c==null?"CPK "+r+" · "+label(r):c.getString("title");
  }else{
   if(id.startsWith("CPK/"))throw new IOException("本补充包没有该编号");
   if(c==null)throw new IOException("请先安装基础卡文");
   int sid=source.get(id);
   JSONArray entry=assistant!=null&&assistant.sid==sid?assistant.effects.optJSONArray(id):null;
   if(entry==null)entry=effects.cards(sid).optJSONArray(id);
   int n=EffectPacks.validate(c,entry);
   r=entry.getString(1);
   if(n<0){
    n=EffectAgent.trigger(a,c);
    if(n<0||!r.equals(EffectAgent.approved(a,c)))throw new IOException("请用卡效助手本地编译并核对卡面与触发图标");
   }
   trigger=n==2?"double":r.startsWith("CX:")?r.substring(3):n==1?"soul":"none";
   if(trigger.equals("gate")&&n==0)trigger="gate0";
   if(n==1&&(trigger.equals("bounce")||trigger.equals("stock")))trigger+="1";
   m=c;kind=c.getString("type");title=c.getString("title");
   JSONArray f=c.optJSONArray("features");
   if(f!=null)for(int i=0;i<f.length();i++)tags.add(f.optString(i));
   vr=tags.contains("VR");trait=vr||tags.contains("現実");
   music=tags.contains("音楽");band=tags.contains("トゲナシトゲアリ");
  }
  if(c==null)body=label(r)+"\n练习简称 · 安装 CPK 基础卡文包可查看原文。";
  else body=c.getString("jp");
  return new Duel.Card(id,title,body,m.getString("color"),kind.equals("キャラ")?"char":kind.equals("イベント")?"event":"cx",
   trigger,r,m.getInt("level"),m.getInt("cost"),m.getInt("power"),m.getInt("soul"),vr,trait).bind(music,band,c==null?"":c.getString("jp")).features(tags);
 }
}
