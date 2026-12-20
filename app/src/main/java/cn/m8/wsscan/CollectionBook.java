package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.EditText;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.json.*;

/** Local-first favorites and decks. Sync always shows a choice and never overwrites a changed revision. */
final class CollectionBook {
 final MainActivity a;
 private JSONObject state;private final SharedPreferences prefs;
 CollectionBook(MainActivity app){
  a=app;prefs=a.getSharedPreferences("card-book",0);
  try{state=prefs.contains("data")?validate(new JSONObject(prefs.getString("data","{}"))):empty();}
  catch(Exception e){state=empty();a.say("无法读取卡册，原有存档保留");}
 }
 private static JSONObject empty(){
  try{return new JSONObject().put("rev",0).put("favorites",new JSONArray()).put("decks",new JSONArray()).put("index",new JSONObject()).put("info",new JSONObject());}
  catch(JSONException e){throw new IllegalStateException(e);}
 }
 private static JSONObject validate(JSONObject s)throws Exception{
  JSONArray stars=s.getJSONArray("favorites"),decks=s.getJSONArray("decks");
  if(stars.length()>10000||decks.length()>100)throw new IOException("卡册过大");
  for(int i=0;i<stars.length();i++)if(stars.getString(i).isEmpty()||stars.getString(i).length()>120)throw new IOException("无效卡号");
  for(int i=0;i<decks.length();i++){
   JSONObject d=decks.getJSONObject(i),cards=d.getJSONObject("cards");
   if(d.getString("name").trim().isEmpty()||d.getString("name").length()>100)throw new IOException("无效卡组名");
   if(cards.length()>10000)throw new IOException("单组卡号过多");
   for(Iterator<String> it=cards.keys();it.hasNext();){
    String id=it.next();long count=cards.getLong(id);
    if(id.isEmpty()||id.length()>120||count<1||count>Integer.MAX_VALUE||count!=cards.getDouble(id))throw new IOException("卡组数量异常");
   }
  }
  if(s.optJSONObject("index")==null)s.put("index",new JSONObject());
  if(s.optJSONObject("info")==null)s.put("info",new JSONObject());
  return s;
 }
 private JSONArray stars(){return state.optJSONArray("favorites");}
 JSONArray decks(){return state.optJSONArray("decks");}
 JSONObject meta(String id){JSONObject c=state.optJSONObject("info").optJSONObject(id);return c==null?new JSONObject():c;}
 private String label(String id){String name=Library.display(meta(id));return name.isEmpty()?id:name+"\n"+id;}
 void remember(int sid,JSONObject card)throws JSONException{
  String id=card.getString("id");JSONObject info=new JSONObject();
  for(String k:new String[]{"name","title","type","level","rare","img","tw"})info.put(k,card.opt(k));
  state.getJSONObject("index").put(id,sid);
  state.getJSONObject("info").put(id,info);
 }
 private int position(String id){for(int i=0;i<stars().length();i++)if(id.equals(stars().optString(i)))return i;return -1;}
 boolean favorite(String id){return position(id)>=0;}
 void save(){prefs.edit().putString("data",state.toString()).apply();}
 private void backupAndReplace(JSONObject replacement){
  if(a.busy){a.say("请稍后重试");return;}
  prefs.edit().putString("previous",state.toString()).apply();
  state=replacement;save();a.say("已更新卡册，可恢复之前的版本");
  if(a.room.active())a.room.home();
  if(a.reader!=null)a.details.refresh();
 }
 void toggle(Library l,JSONObject card){
  try{
   String id=card.getString("id");int pos=position(id);
   if(pos>=0)stars().remove(pos);else{remember(l.sid,card);stars().put(id);}save();
  }catch(Exception ex){a.say("未能修改收藏");}
 }
 void show(){
  if(a.busy||a.lib==null){a.say("请等待当前操作完成");return;}
  if(a.room.active()&&a.reader!=null){a.resumeCamera();return;}
  a.room.home();
 }
 void tools(){
  ArrayList<String> menu=new ArrayList<>(Arrays.asList("与服务器同步卡册","导出卡册 JSON","导入卡册 JSON"));
  if(prefs.contains("previous"))menu.add("恢复上一次同步或导入前的卡册");
  new AlertDialog.Builder(a).setTitle("整本卡册 · 备份与恢复").setItems(menu.toArray(new String[0]),(d,i)->{
   if(i==0)sync();
   else if(i==1)a.exportBook.launch("ws-collection.json");
   else if(i==2)a.importBook.launch(new String[]{"application/json","text/plain","application/octet-stream"});
   else try{confirmRestore(validate(new JSONObject(prefs.getString("previous","{}"))));}catch(Exception ex){a.say("没有有效的备份");}
  }).setNegativeButton("关闭",null).show();
 }
 void favorites(){

  if(stars().length()==0){a.say("在卡牌详情点击「收藏」即可加入");return;}
  String[] names=new String[stars().length()];for(int i=0;i<names.length;i++)names[i]=label(stars().optString(i));
  new AlertDialog.Builder(a).setTitle("我的收藏").setItems(names,(d,i)->open(stars().optString(i))).setNegativeButton("返回",(d,i)->show()).show();
 }
 private void open(String id){
  if(a.busy)return;
  int sid=state.optJSONObject("index").optInt(id,Integer.MIN_VALUE);if(sid==Integer.MIN_VALUE){a.say("没有系列信息，请在查卡中搜索 "+id);return;}
  a.busy=true;a.net.execute(()->{
   try{Library lib=Library.reference(a,sid);if(!lib.cards.containsKey(id))throw new IOException();
    a.runOnUiThread(()->{if(a.isDestroyed())return;a.busy=false;a.open(lib,id,"我的卡册");});
   }catch(Exception e){a.runOnUiThread(()->{a.busy=false;a.say("本机未收录此卡，请更新卡库");});}
  });
 }
 int sid(String id){return state.optJSONObject("index").optInt(id,Integer.MIN_VALUE);}
 int find(String name){
  for(int i=0;i<decks().length();i++)if(name.equals(decks().optJSONObject(i).optString("name")))return i;
  return -1;
 }
 String pinned(){return prefs.getString("pin","");}
 void pin(String name){prefs.edit().putString("pin",name).apply();}
 void select(JSONObject deck){prefs.edit().putString("recent",deck.optString("name")).apply();}
 JSONObject recent(){
  if(a.room.current!=null)return a.room.current;
  int index=find(prefs.getString("recent",""));
  return decks().optJSONObject(index<0?0:index);
 }
 String quickLabel(){
  JSONObject d=recent();return d==null?"＋ 加入卡组":"＋ 加入 · "+d.optString("name");
 }
 void quickAdd(Library l,JSONObject card){
  JSONObject d=recent();
  if(d==null)create(l,card);else addTo(d,l,card,true);
 }
 boolean change(JSONObject deck,String id,int delta){
  JSONObject cards=deck.optJSONObject("cards");int old=cards.optInt(id);
  if(delta>0&&(old==Integer.MAX_VALUE||(old==0&&cards.length()>=10000))){
   a.say("已到本机存储上限");return false;
  }
  try{
   if(delta==0||old+delta<=0)cards.remove(id);
   else cards.put(id,old+delta);
   select(deck);save();return true;
  }catch(JSONException bad){a.say("未能修改卡组");return false;}
 }
 void addTo(JSONObject d,Library l,JSONObject c,boolean notify){
  try{
   String id=c.getString("id");remember(l.sid,c);
   if(!change(d,id,1))return;
   if(notify)a.say("已加入「"+d.optString("name")+"」 · 这张卡 × "+d.optJSONObject("cards").optInt(id));
   if(a.reader!=null)a.details.refresh();
  }catch(Exception ex){a.say("加入失败");}
 }
 void add(Library l,JSONObject c){
  String[] menu=new String[decks().length()+1];for(int i=0;i<decks().length();i++)menu[i]=decks().optJSONObject(i).optString("name");
  menu[menu.length-1]="＋ 新建卡组";
  new AlertDialog.Builder(a).setTitle("加入哪副卡组？").setItems(menu,(d,i)->{
   if(i==decks().length())create(l,c);else addTo(decks().optJSONObject(i),l,c,true);
  }).setNegativeButton("取消",null).show();
 }
 void create(Library lib,JSONObject card){
  EditText input=new EditText(a);input.setSingleLine();input.setHint("输入卡组名称");
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("新建卡组").setView(input).setPositiveButton("保存",null).setNegativeButton("取消",null).show();
  dlg.getButton(-1).setOnClickListener(v->{
   String name=input.getText().toString().trim();
   if(name.isEmpty()||name.length()>100||decks().length()>=100){input.setError("名称 1–100 字，最多 100 副卡组");return;}
   if(find(name)>=0){input.setError("已存在同名卡组");return;}
   try{
    JSONObject d=new JSONObject().put("name",name).put("cards",new JSONObject());
    decks().put(d);select(d);save();dlg.dismiss();
    if(card!=null)addTo(d,lib,card,true);
    else a.room.display(d);
   }catch(Exception ex){a.say("未能新建卡组");}
  });
 }
 static long total(JSONObject cards){long n=0;for(Iterator<String> it=cards.keys();it.hasNext();)n+=cards.optInt(it.next());return n;}
 void remove(JSONObject d){
  for(int i=0;i<decks().length();i++)if(decks().optJSONObject(i)==d){
   if(pinned().equals(d.optString("name")))pin("");
   decks().remove(i);save();break;
  }
 }
 String code(JSONObject d)throws Exception{
  Map<String,Integer> counts=new LinkedHashMap<>(),sids=new HashMap<>();JSONObject cards=d.getJSONObject("cards");
  for(Iterator<String> it=cards.keys();it.hasNext();){
   String id=it.next();counts.put(id,cards.getInt(id));int sid=sid(id);if(sid!=Integer.MIN_VALUE)sids.put(id,sid);
  }
  return DeckCode.encode(d.getString("name"),counts,sids);
 }
 JSONObject append(String name,DeckCode code,Map<String,Integer> resolved,Map<String,JSONObject> rows)throws Exception{
  if(find(name)>=0||decks().length()>=100)throw new IOException("同名卡组或卡组数量过多");
  JSONObject cards=new JSONObject();for(String id:code.counts.keySet())cards.put(id,code.counts.get(id));
  JSONObject deck=new JSONObject().put("name",name).put("cards",cards);
  for(String id:rows.keySet())remember(resolved.get(id),rows.get(id));
  decks().put(deck);select(deck);save();return deck;
 }
 private String summary(JSONObject obj){return obj.optJSONArray("favorites").length()+" 张收藏、"+obj.optJSONArray("decks").length()+" 副卡组";}
 private void confirmRestore(JSONObject value){
  new AlertDialog.Builder(a).setTitle("替换本机卡册？").setMessage("本机："+summary(state)+"\n导入："+summary(value)+"\n原卡册留一份本机备份。")
   .setPositiveButton("导入",(x,y)->backupAndReplace(value)).setNegativeButton("取消",null).show();
 }
 private JSONObject enrich(JSONObject value)throws Exception{
  Set<String> remaining=new HashSet<>();JSONArray favorites=value.getJSONArray("favorites"),decks=value.getJSONArray("decks");
  for(int i=0;i<favorites.length();i++)remaining.add(favorites.getString(i));
  for(int i=0;i<decks.length();i++){
   for(Iterator<String> it=decks.getJSONObject(i).getJSONObject("cards").keys();it.hasNext();)remaining.add(it.next());
  }
  JSONObject index=new JSONObject(),info=new JSONObject();
  value.put("index",index).put("info",info);
  JSONArray catalog=a.catalog;
  for(int i=0;i<catalog.length()&&!remaining.isEmpty();i++){
   JSONObject entry=catalog.getJSONObject(i);if(entry.optInt("count")<1)continue;
   int sid=entry.getInt("id");JSONArray rows=Library.rows(a,sid);
   for(int k=0;k<rows.length();k++){
    JSONObject c=rows.getJSONObject(k);String id=c.getString("id");
    if(!remaining.remove(id))continue;
    JSONObject meta=new JSONObject();
    for(String key:new String[]{"title","name","type","level","rare","img","tw"})meta.put(key,c.opt(key));
    index.put(id,sid);info.put(id,meta);
   }
  }
  return value;
 }
 void transfer(Uri uri,boolean export){
  if(uri==null||a.busy)return;a.busy=true;String raw=state.toString();
  a.net.execute(()->{
   try{
    JSONObject incoming;
    if(export){try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){out.write(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));}incoming=null;}
    else incoming=enrich(validate(new JSONObject(Endpoint.string(a.getContentResolver().openInputStream(uri),8*1024*1024))));
    a.runOnUiThread(()->{if(a.isDestroyed())return;a.busy=false;if(export)a.say("卡册已导出");else confirmRestore(incoming);});
   }catch(Exception e){a.runOnUiThread(()->{a.busy=false;a.say("卡册文件不可用");});}
  });
 }
 private void sync(){
  if(a.busy)return;
  if(a.api.base.isEmpty()||a.api.base.equals(Endpoint.HOME)||a.api.offline){
   new AlertDialog.Builder(a).setTitle("交换卡册").setMessage("使用 JSON 交换个人收藏与卡组。导入前会保留本机备份。卡册不会发往 GitHub。")
     .setPositiveButton("导出卡册",(w,i)->a.exportBook.launch("ws-collection.json"))
     .setNeutralButton("导入卡册",(w,i)->a.importBook.launch(new String[]{"application/json","text/plain","application/octet-stream"}))
     .setNegativeButton("取消",null).show();return;
  }
  a.busy=true;Endpoint e=a.api;a.info("正在读取服务器卡册…");
  a.net.execute(()->{
   try{
    JSONObject server=enrich(validate(new JSONObject(e.request("library",false,true))));
    int rev=server.getInt("rev");
    a.runOnUiThread(()->{
     if(a.isDestroyed())return;a.busy=false;a.summary();
     new AlertDialog.Builder(a).setTitle("卡册同步 · 版本 "+rev)
       .setMessage(e.origin+"\n本机："+summary(state)+"\n服务器："+summary(server)+"\n下载前保留本地备份；上传会替换服务器当前卡册。仅同步卡号和卡组，不含照片。")
       .setPositiveButton("下载替换本机",(q,i)->backupAndReplace(server))
       .setNeutralButton("上传本机",(q,i)->new AlertDialog.Builder(a).setTitle("确认覆盖服务器卡册？").setMessage(e.origin+"\n"+summary(state)).setPositiveButton("覆盖",(w,n)->push(e,rev)).setNegativeButton("取消",null).show())
       .setNegativeButton("取消",null).show();
    });
   }catch(Exception ex){a.fail(ex);}
  });
 }
 private void push(Endpoint e,int rev){
  if(a.busy||a.api!=e)return;
  a.busy=true;String raw=state.toString();
  a.net.execute(()->{
   try{
    JSONObject body=new JSONObject(raw).put("rev",rev);
    JSONObject saved=new JSONObject(e.json("library",body.toString(),false));
    if(saved.getInt("rev")<=rev)throw new IOException("服务器未确认写入");
    a.runOnUiThread(()->{if(!a.isDestroyed()){a.busy=false;a.summary();a.say("卡册已上传");}});
   }catch(Exception ex){a.fail(ex);}
  });
 }
}
