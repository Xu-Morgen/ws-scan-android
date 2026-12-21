package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** The signed APK pins only the catalog, not the playable mappings.
 * Both ZIP imports and downloads must match it. No classes, paths or code from decks. */
final class EffectPacks {
 final Map<Integer,JSONObject> entries=new LinkedHashMap<>();
 final JSONObject full,terms;
 private final Context ctx;
 private final Map<Integer,JSONObject> loaded=new HashMap<>();
 EffectPacks(Context a)throws Exception{
  ctx=a;
  JSONObject cat=new JSONObject(Endpoint.string(a.getAssets().open("effects-v1.json"),1000000));
  if(cat.getInt("version")!=1)throw new IOException("效果目录版本不兼容");
  full=cat.getJSONObject("full");terms=cat.getJSONObject("terms");
  JSONArray list=cat.getJSONArray("series");
  for(int i=0;i<list.length();i++){
   JSONObject e=list.getJSONObject(i);
   if(entries.put(e.getInt("id"),e)!=null)throw new IOException("效果目录重复");
  }
 }
 static String key(int sid){return "effects/"+sid+".json";}
 File local(int sid){return new File(ctx.getFilesDir(),key(sid));}
 void check(int sid,File f)throws Exception{
  JSONObject e=entries.get(sid);
  if(e==null||!e.has("hash"))throw new IOException("没有兼容的系列效果包："+sid);
  if(!f.isFile())throw new IOException("请下载 #"+sid+" "+e.getString("code")+" 效果包");
  if(f.length()>2000000||!e.getString("hash").equals(OfflinePacks.digest(new FileInputStream(f))))
   throw new IOException("效果包 #"+sid+" 版本或校验不符，请安装本版配套文件");
 }
 JSONObject cards(int sid)throws Exception{
  JSONObject saved=loaded.get(sid);
  if(saved!=null)return saved;
  File f=local(sid);check(sid,f);
  JSONObject p=new JSONObject(Endpoint.string(new FileInputStream(f),2000000));
  JSONObject cards=p.getJSONObject("cards");
  if(p.getInt("sid")!=sid||p.getInt("version")!=1||cards.length()!=entries.get(sid).getInt("count"))
   throw new IOException("系列效果包数据不完整："+sid);
  loaded.put(sid,cards);
  return cards;
 }
 static EffectAgentRule match(JSONObject c)throws Exception{
  if(c.has("factsOnly")&&!Boolean.FALSE.equals(c.opt("factsOnly")))return null;
  JSONArray f=c.getJSONArray("features");String[] tags=new String[f.length()];
  for(int i=0;i<tags.length;i++){if(!(f.get(i) instanceof String))return null;tags[i]=f.getString(i);}
  for(String k:new String[]{"id","title","jp","type","color"})if(!(c.get(k) instanceof String))return null;
  return EffectAgentRule.match(c.getString("id"),c.getString("title"),c.getString("jp"),c.getString("type"),c.getString("color"),
    c.get("level"),c.get("cost"),c.get("power"),c.get("soul"),EffectAgentRule.featureKey(tags));
 }
 static int validate(JSONObject c,JSONArray entry)throws Exception{
  if(entry==null)throw new IOException("系列包尚未收录该卡，不可按无效果处理");
  EffectAgentRule rule=match(c);
  if(rule==null||!rule.signature.equals(entry.getString(0))||!rule.rule.equals(entry.getString(1)))
   throw new IOException("原文、特征、面板或指令不匹配");
  int n=entry.getInt(2);
  if(n!=-1)rule.approval(n);
  return n;
 }
 static void open(MainActivity a){
  if(a.busy){a.say("请等当前任务完成");return;}
  a.busy=true;
  a.net.execute(()->{
   try{
    EffectPacks packs=new EffectPacks(a);
    Set<Integer> installed=new HashSet<>();
    for(int sid:packs.entries.keySet())if(packs.local(sid).isFile())try{
     packs.check(sid,packs.local(sid));installed.add(sid);
    }catch(IOException invalid){/* allow repair */}
    a.runOnUiThread(()->{a.busy=false;if(!a.isDestroyed()&&!a.isFinishing())packs.show(a,installed);});
   }catch(Exception e){a.fail(e);}
  });
 }
 private void show(MainActivity a,Set<Integer> installed){
  LinearLayout header=a.row(true);
  SeriesPicker picker=new SeriesPicker(a,"对战效果包 · "+installed.size()+" 已装",true,header,a.packs::chooser,null);
  AlertDialog dlg=picker.dialog();
  header.addView(a.txt("先装效果包才能对战。CPK 可使用练习简称，其他系列另需基础卡文。未收录的卡不能上场；待核对卡请到卡效助手确认卡面。",13,MainActivity.GRAY,false));
  LinearLayout bar=a.row(false);header.addView(bar,-1,-2);
  a.add(bar,a.btn("全量下载 · "+size(full),MainActivity.TEAL,MainActivity.WHITE,()->confirm(a,dlg,full,false)),1,0);
  a.add(bar,a.btn("导入 ZIP",0xffe4f4ed,MainActivity.TEAL,()->ResourceCenter.pick(a,dlg)),0,5);
  header.addView(a.btn("术语与通用函数",0xffe4f4ed,MainActivity.TEAL,()->{
   StringJoiner names=new StringJoiner("、");for(Iterator<String> it=terms.keys();it.hasNext();){String k=it.next();names.add(k+"（"+terms.optString(k)+"）");}
   new AlertDialog.Builder(a).setTitle("通用函数库 · v3").setMessage("全员条件：舞台、前列或后列；可排除自身，可指定最低人数。逐人匹配特征、卡名、颜色或竖置状态；空位不计。例如全员精灵才获得集中，并非必须站满。\n\n只按完整日文与参数匹配。译名仅供阅读，修改词典不会改写对战。例：应援与弃角色再演可组合为 ASSIST:500;ENCORE_HAND。集中、经验、共鸣、联动等须同时满足费用、对象和时点。\n\n"+names+"\n\n"+EffectFunctions.prompt()+"\n\n组合函数\n"+SharedLibrary.prompt(null,0)).setPositiveButton("返回",null).show();
  }),-1,-2);
  for(JSONObject e:entries.values()){
   int sid=e.optInt("id"),count=e.optInt("count"),ready=e.optInt("ready");
   boolean ok=installed.contains(sid);
   String code=e.optString("code");
   String status=ok?"已安装":local(sid).exists()?"需修复":"未安装";
   String sub=status+" · 直接可用 "+ready+" · 待核 "+(count-ready)+" · 总计收录 "+count+"/"+e.optInt("total");
   picker.add(new SeriesPicker.Entry(sid,code,code+" · "+e.optString("title")+"  #"+sid,sub,e.optString("jp"),sid,ok,()->confirm(a,dlg,e,ok)));
  }
  picker.show();
 }
 private static String size(JSONObject p){return String.format(Locale.ROOT,"%.1f KB",p.optLong("bytes")/1024.0);}
 private void confirm(MainActivity a,AlertDialog parent,JSONObject e,boolean installed){
  int sid=e.optInt("sid");
  String repo=ResourceCenter.repo(a);
  String source=ResourceCenter.label(a);
  String desc=sid==0?"一次下载全部 "+entries.size()+" 个系列的已收录规则，不代表全卡支持。":
   "已收录 "+e.optInt("count")+" / "+e.optInt("total")+" 个编号，其中 "+e.optInt("ready")+" 个无需再核对。";
  AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(sid==0?"全部效果包":e.optString("code")+" · #"+sid)
   .setMessage(desc+"\n"+e.optString("name")+" · "+size(e)+"\n\n"+(a.api.offline?"仅离线模式，可导入 ZIP。":source+(ResourceCenter.publishedBattle(a)?"":"\n请先设置 GitHub 资源仓库或导入配套 ZIP。"))+"\n不会下载或覆盖卡文、卡图和卡组。")
   .setNegativeButton("返回",null);
  if(!a.api.offline&&!ResourceCenter.publishedBattle(a)&&ResourceCenter.hasMirror())
   b.setPositiveButton("切换内网",(d,w)->ResourceCenter.useMirror(a,parent,()->open(a)));
  else if(!a.api.offline&&ResourceCenter.publishedBattle(a))b.setPositiveButton(installed?"重新下载":"下载并安装",(d,w)->{
   parent.dismiss();a.packs.downloadAll(Collections.singletonList(e),repo);
  });
  if(installed)b.setNeutralButton("移除效果包",(d,w)->new AlertDialog.Builder(a).setTitle("只移除 #"+sid+" 效果包？")
   .setMessage("不删除卡组、卡文和核对记录。依赖此包的卡组将不能开局。")
   .setPositiveButton("移除",(v,i)->{if(a.busy)return;parent.dismiss();a.say(local(sid).delete()?"已移除":"移除失败");open(a);})
   .setNegativeButton("取消",null).show());
  b.show();
 }
}
