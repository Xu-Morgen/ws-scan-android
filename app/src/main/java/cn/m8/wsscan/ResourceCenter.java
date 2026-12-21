package cn.m8.wsscan;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** A local dashboard and a searchable server catalog. Opening the dashboard never contacts M8. */
final class ResourceCenter {
 private final MainActivity a;
 private final OfflinePacks packs;
 private final String repo;
 private static final String[] KINDS={"base","index","images"};
 private static final String[] TYPES={"基础卡文","识别特征","离线卡图"};
 ResourceCenter(MainActivity owner,OfflinePacks source){
  a=owner;packs=source;repo=repo(a);
 }
 private static final String LAN="resources.privateMirror";
 static boolean hasMirror(){return Endpoint.privateV4(BuildConfig.RESOURCE_MIRROR);}
 static boolean mirror(MainActivity a){return hasMirror()&&a.getPreferences(0).getBoolean(LAN,false);}
 static String repo(MainActivity a){
  return mirror(a)?"":a.getPreferences(0).getString(GitHubRelease.PREF,GitHubRelease.DEFAULT_REPO);
 }
 static Endpoint endpoint(MainActivity a){
  // The optional mirror is for data only. Never borrow a configured service's token or enable lookups.
  return mirror(a)?new Endpoint(BuildConfig.RESOURCE_MIRROR,a.api.seconds,a.api.offline,false):a.api;
 }
 static String label(MainActivity a){
  String r=repo(a);
  return !r.isEmpty()?"GitHub · "+r:mirror(a)?"内网 · "+BuildConfig.RESOURCE_MIRROR:a.api.base.isEmpty()?"未设置下载来源":"译卡簿 · "+a.api.base;
 }
 static boolean publishedBattle(MainActivity a){
  return !repo(a).isEmpty()||!endpoint(a).base.isEmpty();
 }
 static void useMirror(MainActivity a,AlertDialog parent,Runnable next){
  new AlertDialog.Builder(a).setTitle("使用内网资源？")
   .setMessage("仅在可信的家庭 Wi-Fi 下使用。资源将从 "+BuildConfig.RESOURCE_MIRROR+" 通过 HTTP 下载，包含测试版卡效果和蓝书策略。不会更改查卡服务或发送令牌。")
   .setPositiveButton("使用内网",(d,w)->{
    a.getPreferences(0).edit().putBoolean(LAN,true).apply();a.updates.settingsChanged();parent.dismiss();next.run();
   }).setNegativeButton("取消",null).show();
 }
 private void source(AlertDialog home){
  LinearLayout box=panel();
  EditText input=new EditText(a);input.setSingleLine(true);input.setHint("用户名/资源仓库名");input.setText(repo.isEmpty()?a.getPreferences(0).getString(GitHubRelease.PREF,GitHubRelease.DEFAULT_REPO):repo);
  input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  box.addView(input,-1,-2);
  box.addView(note("仅使用你信任的公开资源仓库。读取正式 Release 的 sync.json，按需下载 ZIP。不会向 GitHub 发送照片、卡组或译卡簿令牌。"));
  AlertDialog pick=new AlertDialog.Builder(a).setTitle("GitHub 资源仓库").setView(box)
   .setPositiveButton("使用 GitHub",null).setNegativeButton("取消",null)
   .setNeutralButton(a.api.base.isEmpty()?"移除仓库":"用译卡簿服务",(d,w)->setSource(home,"")).show();
  pick.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{String name=new GitHubRelease(input.getText().toString(),a.api.seconds).repo;pick.dismiss();setSource(home,name);}
   catch(IllegalArgumentException e){input.setError(e.getMessage());}
  });
 }
 private void setSource(AlertDialog dlg,String name){
  a.getPreferences(0).edit().remove(LAN).putString(GitHubRelease.PREF,name).apply();
  a.updates.settingsChanged();dlg.dismiss();packs.chooser();
 }
 private LinearLayout panel(){
  LinearLayout box=a.row(true);
  box.setPadding(a.dp(18),a.dp(10),a.dp(18),a.dp(4));
  return box;
 }
 private TextView note(String s){
  TextView text=a.txt(s,13,MainActivity.GRAY,false);
  text.setPadding(0,a.dp(5),0,a.dp(9));return text;
 }
 private TextView action(String label,Runnable fn){
  TextView button=a.btn(label,0xffe4f4ed,MainActivity.TEAL,fn);
  button.setPadding(a.dp(10),a.dp(7),a.dp(10),a.dp(7));
  return button;
 }
 static void pick(MainActivity a,AlertDialog parent){
  if(a.busy){a.say("请等当前任务完成");return;}
  try{
   a.importPack.launch(new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});
   parent.dismiss();
  }catch(Exception ex){a.say("无法打开系统文件选择器");}
 }
 void browse(AlertDialog dlg,int type){
  if(a.busy){a.say("请等当前任务完成");return;}
  if(a.api.offline){
   new AlertDialog.Builder(a).setTitle("仅离线使用已开启").setMessage("联网下载请在连接设置中关闭「仅离线使用」，或直接导入本机 ZIP。")
    .setPositiveButton("导入 ZIP",(d,w)->pick(a,dlg)).setNeutralButton("连接设置",(d,w)->{dlg.dismiss();ConnectionSheet.show(a);}).setNegativeButton("返回",null).show();return;
  }
  if(type==InstallMenu.BLUE&&!publishedBattle(a)){
   if(hasMirror())useMirror(a,dlg,()->packs.check(type,""));
   else a.say("请先设置 GitHub 资源仓库或导入策略 ZIP");
   return;
  }
  if(repo.isEmpty()&&endpoint(a).base.isEmpty()){source(dlg);return;}
  dlg.dismiss();packs.check(type,repo);
 }
 private void section(LinearLayout box,String title){
  TextView h=a.txt(title,15,MainActivity.INK,true);h.setPadding(0,a.dp(13),0,a.dp(6));box.addView(h);
 }
 private void line(LinearLayout box,TextView v){
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=a.dp(5);box.addView(v,p);
 }
 void home(){
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("资源中心").setNegativeButton("关闭",null).create();
  LinearLayout box=panel();
  ScrollView scroll=new ScrollView(a);scroll.addView(box);
  TextView local=note("正在统计本机已安装的资源…");box.addView(local);
  LinearLayout pair=a.row(false);box.addView(pair,-1,-2);
  a.add(pair,a.btn("一键安装包",MainActivity.TEAL,MainActivity.WHITE,()->browse(dlg,InstallMenu.ALL)),1,0);
  a.add(pair,a.btn("单系列安装包",MainActivity.TEAL,MainActivity.WHITE,()->browse(dlg,InstallMenu.SINGLE)),1,7);
  line(box,action("自动识别导入 ZIP",()->pick(a,dlg)));
  box.addView(note("单包、整库或 RE0 套件都不用解压。只选可信文件，同名资源可能被覆盖。"));
  String[] labels={"基础卡文","识别特征","离线卡图","卡效果","AI 对战策略"};
  String[] tips={"查卡与组卡","相机与相册扫描","离线看图","练习规则与覆盖","离线助手与预组"};
  box.addView(note((a.api.offline?"仅离线使用 · ":"")+label(a)+(GitHubRelease.DEFAULT_REPO.equalsIgnoreCase(repo)?"\n支持五类资源 · AI 策略目前仅限 RE0 蓝书。":"")));
  if(hasMirror()&&!mirror(a))line(box,action("切换到内网 · 五类资源",()->useMirror(a,dlg,packs::chooser)));
  section(box,"按类别管理");
  for(int i=0;i<labels.length;i++){
   final int which=i;
   TextView item=action((i+1)+"   "+labels[i]+"    ·    "+tips[i],()->{
    if(which<3){browse(dlg,which);return;}
    dlg.dismiss();if(which==3)EffectPacks.open(a);else AssistantCenter.resources(a);
   });
   item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);line(box,item);
  }
  section(box,"来源与更新");
  line(box,action("设置 GitHub / 译卡簿来源",()->source(dlg)));
  line(box,action("检查更新 · 应用与已装资源",()->{dlg.dismiss();a.updates.show();}));
  line(box,action("我的卡册 · 收藏 / 组卡 / 备份",()->{dlg.dismiss();a.collection.show();}));
  dlg.setView(scroll);dlg.show();
  a.net.execute(()->{
   try{
    int series=0,rows=0,refs=0;JSONArray catalog=OfflinePacks.catalog(a);
    for(int i=0;i<catalog.length();i++){
     JSONObject item=catalog.getJSONObject(i);int n=item.optInt("count");
     if(n>0){series++;rows+=n;}
    }
    List<File> indexes=packs.indexes();
    for(File f:indexes)try(DataInputStream d=new DataInputStream(new FileInputStream(f))){
     if(d.readInt()==0x57534932)refs+=d.readInt();
    }
    String[] asset=a.getAssets().list("images");
    String[] installed=new File(a.getFilesDir(),"images").list((dir,name)->name.endsWith(".webp"));
    Set<String> names=new HashSet<>();
    if(asset!=null)for(String name:asset)if(name.endsWith(".webp"))names.add(name);
    if(installed!=null)Collections.addAll(names,installed);
    EffectPacks effects=new EffectPacks(a);int rules=0,ai=0;
    for(int sid:effects.entries.keySet())if(effects.local(sid).isFile())try{effects.check(sid,effects.local(sid));rules++;}catch(IOException invalid){}
    for(OfflineAssistant item:OfflineAssistant.list(a))if(item.policy!=null)ai++;
    String label="卡文 "+series+" 系列 / "+rows+" 条 · 特征 "+refs+" 条\n卡图 "+names.size()+" 张 · 卡效果 "+rules+" 系列 · AI 策略 "+ai+" 套";
    a.runOnUiThread(()->{if(dlg.isShowing())local.setText(label);});
   }catch(Exception ex){a.runOnUiThread(()->{if(dlg.isShowing())local.setText("本机统计失败 · "+Endpoint.message(ex));});}
  });
 }
 static class Item {
  final String title,detail,search,code;
  final long added;
  final int sid;
  final JSONObject pack;
  final boolean installed;
  final long size;
  Item(int id,long when,String prefix,String t,String d,String q,JSONObject p,boolean ready){
   sid=id;added=when;code=prefix;title=t;detail=d;search=q;pack=p;installed=ready;size=p==null?0:p.optLong("bytes");}
 }
 static String size(long n){
  return n>=1000000000?String.format(Locale.CHINA,"%.2f GB",n/1000000000d):n>=1000000?String.format(Locale.CHINA,"%.2f MB",n/1000000d):Math.max(1,(n+999)/1000)+" KB";
 }
 static Map<String,JSONObject> validatedFiles(JSONObject manifest,String repo)throws Exception{
  JSONArray remote=manifest.getJSONArray("series"),packsMeta=manifest.getJSONArray("packs");
  if(remote.length()>2000||packsMeta.length()>6000)throw new IOException("更新目录过大");
  Map<String,JSONObject> files=new HashMap<>();
  for(int i=0;i<packsMeta.length();i++){
   JSONObject p=packsMeta.getJSONObject(i);
   String kind=p.optString("kind");
   if(!Arrays.asList(KINDS).contains(kind)||!p.has("sid"))continue;
   int sid=p.getInt("sid");
   String wanted=sid+("base".equals(kind)?"":"-"+kind)+".zip";
   if(!wanted.equals(p.optString("name"))||!("packs/"+wanted).equals(p.optString("url"))||
     !p.optString("sha256").matches("(?i)[0-9a-f]{64}")||p.optLong("bytes")<1||p.optLong("bytes")>6L*1024*1024*1024)continue;
   if(!repo.isEmpty()){
    GitHubRelease.assetPath(p.getString("tag"),p.getString("asset"),p.getString("sha256"));
    if(p.getLong("bytes")>=2147483648L||files.containsKey(wanted))throw new IOException("GitHub 资源目录无效");
   }
   files.put(wanted,p);
  }
  return files;
 }
 // A notification can open only the changed installed shards. Revalidate before offering downloads.
 void catalog(JSONObject manifest,int type,Set<String> selected)throws Exception{
  JSONArray remote=manifest.getJSONArray("series");
  Map<String,JSONObject> files=validatedFiles(manifest,repo);
  List<Item> rows=new ArrayList<>();List<JSONObject> delta=new ArrayList<>();long bytes=0;int same=0;
  int text=0,factsOnly=0,indexes=0,images=0;
  Set<Integer> seen=new HashSet<>();
  SeriesPicker.Seen dates=new SeriesPicker.Seen(a,repo.isEmpty()?endpoint(a).base:repo,KINDS[type]);
  for(int i=0;i<remote.length();i++){
   packs.checkStop();JSONObject s=remote.getJSONObject(i);int sid=s.getInt("id"),total=s.optInt("count");
   if(total<=0)continue;
   if(!seen.add(sid))throw new IOException("资源目录含重复系列");
   JSONObject base=files.get(sid+".zip"),index=files.get(sid+"-index.zip"),art=files.get(sid+"-images.zip");
   if(art!=null&&(art.optInt("images")<1||art.optInt("images")>Math.min(total,12000)))art=null;
   if(index!=null&&(index.optInt("refs")<1||index.optInt("refs")>total))index=null;
   if(base!=null){if(s.optBoolean("factsOnly",false))factsOnly++;else text++;}
   if(index!=null)indexes++;
   if(art!=null)images++;
   JSONObject p=type==0?base:type==1?index:art;
   if(selected!=null&&(p==null||!selected.contains(p.getString("name"))))continue;
   if(type==2&&i%5==0){
    String progress="正在核验本机卡图 · "+(i+1)+" / "+remote.length();
    packs.status(progress);
   }
   String code=s.optString("code"),cn=sid==175&&code.equals("CPK")?"超辉夜姬":Library.text(s,"zh");
   long added=p==null?0:dates.get(sid,p.optLong("addedAt",s.optLong("addedAt")));
   String title=code+" · "+(cn.isEmpty()?s.optString("name"):cn);
   String search=(title+" "+s.optString("name")+" "+s.optString("tw")+" "+sid).toLowerCase(Locale.ROOT);
   if(p!=null){
    p.remove("_series");p.remove("_indexMeta");
    if(type==1)p.put("_indexMeta",new JSONObject(s,new String[]{"code","name","zh","tw"}));
    if(!repo.isEmpty()&&type==0){
     if(!s.optString("hash").matches("[0-9a-f]{64}")||total>12000)throw new IOException("卡文清单无效");
     p.put("_series",new JSONObject(s,new String[]{"id","count","code","name","zh","tw","hash","factsOnly"}));
    }
   }
   boolean ready=p!=null&&packs.same(s,p,type);
   boolean facts=type==0&&s.optBoolean("factsOnly",false);
   if(facts)title=code+" · 卡号索引";
   if(facts&&p!=null&&!ready){
    File local=Library.file(a,sid,".json");
    if(local.isFile()&&!packs.isPublicIndex(local)){
     rows.add(new Item(sid,added,code,title,"已保留本机资料 · 不用卡号索引覆盖",search,null,true));
     continue;
    }
   }
   String d;
   if(p==null)d="暂未发布 · "+total+" 张卡";
   else{
    int n=type==0?total:p.optInt(type==1?"refs":"images");
    d=(ready?"已是最新":"可安装")+" · "+n+(type==0?(facts?" 个卡号":" 条卡文"):" / "+total+(type==1?" 条特征":" 张图"))+" · "+size(p.getLong("bytes"));
    if(ready)same++;
    else{delta.add(p);bytes+=p.getLong("bytes");}
   }
   if(type==1&&p!=null&&base!=null&&!packs.same(s,base,0))d+="\n请先安装或更新同系列基础卡文";
   if(type==0&&p!=null)d+="\n识别特征 "+(index==null?"未发布":index.optInt("refs")+" 条")+" · 卡图 "+(art==null?"未发布":art.optInt("images")+" 张");
   rows.add(new Item(sid,added,code,title,d,search,p,ready));
  }
  dates.save();
  rows.sort(Comparator.comparingInt(it->it.pack==null?2:it.installed?1:0));
  String coverage="按系列：卡文 "+text+" · 仅卡号 "+factsOnly+" · 识别 "+indexes+" · 卡图 "+images;
  if(!repo.isEmpty())a.getPreferences(0).edit().putString("coverage.repo",repo).putString("coverage.summary",coverage).apply();
  final int published=type==0?text+factsOnly:type==1?indexes:images;
  final long amount=bytes;
  final int current=same;
  a.runOnUiThread(()->{
   if(!packs.endCheck())return;
   list(manifest,type,rows,delta,amount,current,published,coverage,selected!=null);
  });
 }
 private void list(JSONObject manifest,int type,List<Item> all,List<JSONObject> delta,long amount,int current,int published,String coverage,boolean limited){
  LinearLayout box=a.row(true);
  SeriesPicker picker=new SeriesPicker(a,TYPES[type]+"包",true,box,packs::chooser,null);
  AlertDialog dlg=picker.dialog();
  if(limited)box.addView(note("仅显示本次提醒的已装分片。请核对来源，仓库版本可能早于本机资料。"));
  else box.addView(note((repo.isEmpty()?"译卡簿":"GitHub · "+repo)+" 已发布 "+published+" / "+all.size()+" 个系列 · 本机最新 "+current+"\n"+coverage+"\n点系列单独安装。更新全部不受筛选影响。\n无新增日期时按首次发现，同批按系列编号排。"));
  boolean dynamic=!limited&&type==0&&repo.isEmpty()&&!mirror(a);
  String title=delta.isEmpty()?(dynamic?"核对卡文和术语":"暂无可更新的分片"):(limited?"更新已装 ":"更新全部 ")+delta.size()+" 份 · "+size(amount);
  TextView update=a.btn(title,MainActivity.TEAL,MainActivity.WHITE,()->{
   if(dynamic){dlg.dismiss();packs.syncText(manifest);}
   else confirm(dlg,delta,amount,TYPES[type]);
  });
  if(delta.isEmpty()&&!dynamic){update.setEnabled(false);update.setAlpha(.55f);}
  box.addView(update,-1,-2);
  for(Item item:all){
   picker.add(new SeriesPicker.Entry(item.sid,item.code,item.title,item.detail,item.search,item.added,
    !item.installed&&item.pack!=null,item.pack==null?null:()->{
     if(item.installed){a.say("已是最新，无需重复下载");return;}
     confirm(dlg,Collections.singletonList(item.pack),item.size,item.title+" · "+TYPES[type]);
    }));
  }
  picker.show();
 }
 private void confirm(AlertDialog parent,List<JSONObject> list,long bytes,String name){
  if(list.isEmpty())return;
  new AlertDialog.Builder(a).setTitle(name).setMessage("下载 "+list.size()+" 份 ZIP，合计 "+size(bytes)+"。请保持前台，已安装的分片会保留，暂停后可重新检查并续传剩余分片。")
   .setPositiveButton("下载安装",(q,x)->{parent.dismiss();packs.downloadAll(list,repo);}).setNegativeButton("取消",null).show();
 }
}
