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
  a=owner;packs=source;repo=a.getPreferences(0).getString(GitHubRelease.PREF,GitHubRelease.DEFAULT_REPO);
 }
 private void source(AlertDialog home){
  LinearLayout box=panel();
  EditText input=new EditText(a);input.setSingleLine(true);input.setHint("用户名/资源仓库名");input.setText(repo);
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
  a.getPreferences(0).edit().putString(GitHubRelease.PREF,name).apply();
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
 void home(){
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("离线资源管理").setNegativeButton("关闭",null).create();
  LinearLayout box=panel();
  ScrollView scroll=new ScrollView(a);scroll.addView(box);
  TextView local=note("正在统计本机已安装的资源…");box.addView(local);
  box.addView(action("检查更新 · 应用与已装资源",()->{dlg.dismiss();a.updates.show();}),-1,-2);
  boolean unset=repo.isEmpty()&&a.api.base.isEmpty();
  box.addView(action(unset?"设置 GitHub 资源仓库":repo.isEmpty()?"当前：译卡簿 · 切换至 GitHub":"GitHub · "+repo+"  ›",()->source(dlg)),-1,-2);
  if(!repo.isEmpty()){
   String last=repo.equals(a.getPreferences(0).getString("coverage.repo",""))?a.getPreferences(0).getString("coverage.summary",""):"";
   box.addView(note((last.isEmpty()?"选择下方资源包查看仓库覆盖。":"上次核对 · "+last+"\n")+"建议先装基础包。效果译文以卡片详情为准。"));
  }
  String[] tips={"卡号或卡文，内容以系列说明为准","预计算分片，装好即可离线扫描","按需安装，离线查看详情图"};
  for(int i=0;i<KINDS.length;i++){
   final int which=i;
   TextView card=action((i+1)+"   "+TYPES[i]+"包     ›",()->{
    if(unset){source(dlg);return;}
    if(a.api.offline){a.say("仅离线使用已开启，请在连接设置中关闭");return;}
    dlg.dismiss();packs.check(which,repo);
   });
   card.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);box.addView(card,-1,-2);box.addView(note(tips[i]));
  }
  box.addView(a.btn("导入离线资源 ZIP",MainActivity.TEAL,MainActivity.WHITE,()->{
   dlg.dismiss();a.importPack.launch(new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});
  }),-1,-2);
  box.addView(note("支持单系列及全量包。仅导入可信的新版本；旧包可能覆盖较新的本机资料。"));
  box.addView(action("我的卡册 · 收藏 / 组卡 / 导入导出",()->{dlg.dismiss();a.collection.show();}),-1,-2);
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
    String label="本机 · "+series+" 个系列 / "+rows+" 条记录\n"+indexes.size()+" 个分片 / "+refs+" 条特征 · "+names.size()+" 张离线图\n按系列计数，跨系列卡号可能重复。";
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
  return n>=1000000?String.format(Locale.CHINA,"%.2f MB",n/1000000d):Math.max(1,(n+999)/1000)+" KB";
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
  SeriesPicker.Seen dates=new SeriesPicker.Seen(a,repo.isEmpty()?a.api.base:repo,KINDS[type]);
  for(int i=0;i<remote.length();i++){
   JSONObject s=remote.getJSONObject(i);int sid=s.getInt("id"),total=s.optInt("count");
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
    a.runOnUiThread(()->a.info(progress));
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
     p.put("_series",new JSONObject(s,new String[]{"id","count","code","name","zh","tw","hash"}));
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
   if(a.isDestroyed())return;a.busy=false;a.summary();
   list(manifest,type,rows,delta,amount,current,published,coverage,selected!=null);
  });
 }
 private void list(JSONObject manifest,int type,List<Item> all,List<JSONObject> delta,long amount,int current,int published,String coverage,boolean limited){
  LinearLayout box=a.row(true);
  SeriesPicker picker=new SeriesPicker(a,TYPES[type]+"包",true,box,null,null);
  AlertDialog dlg=picker.dialog();
  if(limited)box.addView(note("仅显示本次提醒的已装分片。请核对来源，仓库版本可能早于本机资料。"));
  else box.addView(note((repo.isEmpty()?"译卡簿":"GitHub · "+repo)+" 已发布 "+published+" / "+all.size()+" 个系列 · 本机最新 "+current+"\n"+coverage+"\n点系列单独安装。更新全部不受筛选影响。\n无新增日期时按首次发现，同批按系列编号排。"));
  boolean dynamic=!limited&&type==0&&repo.isEmpty();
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
