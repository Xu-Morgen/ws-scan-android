package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Foreground-triggered metadata check. APK fetching is separately opt-in. */
final class UpdateCheck {
 private static final String[] TYPES={"基础卡文","识别特征","离线卡图"};
 private static final String[] SUFFIX={".zip","-index.zip","-images.zip"};
 private final MainActivity a;
 private final SharedPreferences prefs;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final String local;
 final TextView banner;
 private AlertDialog dialog;
 private TextView state,open,install;
 private CheckBox wifiApk;
 private final ApkUpdate apk;
 private final TextView[] actions=new TextView[3];
 private volatile int generation;
 private boolean running;

 UpdateCheck(MainActivity owner){
  a=owner;prefs=a.getSharedPreferences("updates",0);
  try{local=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}
  catch(android.content.pm.PackageManager.NameNotFoundException e){throw new IllegalStateException(e);}
  banner=a.btn("",MainActivity.MINT,MainActivity.BG,this::show);
  banner.setVisibility(View.GONE);
  apk=new ApkUpdate(a,prefs,local,this::render);
 }
 private String repo(){return a.getPreferences(0).getString(GitHubRelease.PREF,GitHubRelease.DEFAULT_REPO);}
 private boolean auto(){return prefs.getBoolean("auto",true);}
 private String latest(){return prefs.getString("latest","");}
 private Set<String> changes(int type){return prefs.getStringSet("delta"+type,Collections.emptySet());}
 void resume(){
  render();
  if(auto()&&AppRelease.due(System.currentTimeMillis(),prefs.getLong("attempt",0)))check();
  else apk.sync(false);
 }
 void pause(){apk.pause();}
 void close(){generation++;apk.close();worker.shutdownNow();}
 void settingsChanged(){
  generation++;running=false;
  if(!repo().equals(prefs.getString("source","")))clearResources();
  apk.sync(false);
  render();
 }
 private void clearResources(){
  prefs.edit().remove("delta0").remove("delta1").remove("delta2").remove("summary")
   .remove("source").remove("resourceError").apply();
 }
 void installed(String file){
  // Never let a slow check restore obsolete badges after a local import or download.
  if(running){generation++;running=false;}
  if(file==null)clearResources();
  else{
   SharedPreferences.Editor edit=prefs.edit().remove("summary");
   for(int i=0;i<3;i++){
    Set<String> pending=new HashSet<>(changes(i));
    if(pending.remove(file))edit.putStringSet("delta"+i,pending);
   }
   edit.apply();
  }
  render();
 }
 private void check(){
  if(a.api.offline||running||a.isDestroyed())return;
  running=true;
  int token=++generation,timeout=Math.min(12,a.api.seconds);
  String source=repo();
  prefs.edit().putLong("attempt",System.currentTimeMillis()).apply();
  render();
  worker.execute(()->{
   android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
   if(token!=generation||a.api.offline)return;
   String remote=null;
   try{remote=AppRelease.latest(timeout);}catch(Exception ignored){/* Report separately; still check resources. */}
   String version=remote;
   a.runOnUiThread(()->{
    if(token!=generation||a.isDestroyed())return;
    SharedPreferences.Editor edit=prefs.edit().putBoolean("appError",version==null);
    if(version!=null)edit.putString("latest",version);
    edit.apply();apk.sync(true);render();
   });
   if(token!=generation||a.api.offline)return;
   Result result=null;
   if(!source.isEmpty())try{
    JSONObject manifest=new JSONObject(new GitHubRelease(source,timeout).manifest());
    result=compare(manifest,source,token);
   }catch(Exception ignored){/* Keep previous successful differences on a transient failure. */}
   Result found=result;
   a.runOnUiThread(()->{
    if(token!=generation||a.isDestroyed())return;
    running=false;
    SharedPreferences.Editor edit=prefs.edit().putString("source",source)
     .putBoolean("resourceError",!source.isEmpty()&&found==null);
    if(found!=null){
     for(int i=0;i<3;i++)edit.putStringSet("delta"+i,found.delta.get(i));
     edit.putString("summary",found.summary());
    }
    edit.apply();render();
   });
  });
 }
 private static final class Result {
  final List<Set<String>> delta=Arrays.asList(new HashSet<>(),new HashSet<>(),new HashSet<>());
  int checked;
  String summary(){
   int n=0;for(Set<String> set:delta)n+=set.size();
   return checked==0?"暂无可比对的已装分片":"已核对 "+checked+" 份 · "+(n==0?"未发现差异":n+" 份与仓库不同");
  }
 }
 private Result compare(JSONObject manifest,String source,int token)throws Exception{
  if(manifest.getInt("version")!=1)throw new IOException("不兼容的清单");
  Map<String,JSONObject> files=ResourceCenter.validatedFiles(manifest,source);
  JSONArray series=manifest.getJSONArray("series");
  if(files.isEmpty()||series.length()==0)throw new IOException("资源目录为空");
  Set<Integer> seen=new HashSet<>();
  File dir=a.getFilesDir();
  Result r=new Result();
  for(int i=0;i<series.length();i++){
   if(generation!=token||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
   JSONObject s=series.getJSONObject(i);
   int sid=s.getInt("id"),total=s.getInt("count");
   if(total<=0)continue;
   if(!seen.add(sid))throw new IOException("重复的系列");
   for(int type=0;type<3;type++){
    String name=sid+SUFFIX[type];JSONObject p=files.get(name);
    if(p==null)continue;
    boolean same;
    if(type==2){
     // Do not reconstruct multi-GB image ZIPs during a startup check.
     File receipt=new File(dir,OfflinePacks.receipt(sid));
     if(!receipt.isFile()||p.optInt("images")<1||p.optInt("images")>Math.min(total,12000))continue;
     JSONObject saved=new JSONObject(Endpoint.string(new FileInputStream(receipt),4000000));
     same=p.getString("sha256").equalsIgnoreCase(saved.getString("sha256"))&&p.getLong("bytes")==saved.getLong("bytes");
    }else{
     File file=type==0?Library.file(a,sid,".json"):new File(dir,"indexes/"+sid+".wsi");
     if(!file.isFile())continue;
     if(type==0&&(!s.optString("hash").matches("[0-9a-f]{64}")||total>12000))throw new IOException("卡文目录无效");
     if(type==1&&(p.optInt("refs")<1||p.optInt("refs")>total||!p.optString("indexSha256").matches("(?i)[0-9a-f]{64}")))continue;
     same=a.packs.same(s,p,type);
     if(!same&&type==0&&s.optBoolean("factsOnly")&&!a.packs.isPublicIndex(file))continue;
    }
    r.checked++;
    if(!same)r.delta.get(type).add(name);
   }
  }
  return r;
 }
 private void render(){
  boolean newer=AppRelease.newer(latest(),local),offline=a.api.offline;
  int n=0;for(int i=0;i<3;i++)n+=changes(i).size();
  String title=newer?(apk.ready()?"新版已下载 · 查看安装 v":"发现新版 v")+latest():"";
  if(n>0)title+=(newer?" · ":"")+n+" 份资源有差异";
  banner.setText(title+"  ›");
  banner.setVisibility(!offline&&!title.isEmpty()?View.VISIBLE:View.GONE);
  if(dialog==null||!dialog.isShowing())return;
  String app=latest().isEmpty()?"":newer?"可更新至 v"+latest():local.equals(latest())?"已是最新":"公开版 v"+latest();
  if(prefs.getBoolean("appError",false))app="检测失败"+(newer?" · 上次发现 v"+latest():"");
  String summary=prefs.getString("summary",n>0?"仍有 "+n+" 份待核对":"请检查更新");
  if(prefs.getBoolean("resourceError",false))summary="检测失败"+(n>0?" · 保留上次提醒":"");
  if(repo().isEmpty())summary="未启用 GitHub 资源仓库";
  long time=prefs.getLong("attempt",0);
  String status=offline?"仅离线使用中 · 请在「连接」中关闭":running?"正在检查更新…":
   time==0?"尚未检查":"上次尝试 · "+java.text.DateFormat.getDateTimeInstance(3,2).format(new Date(time));
  if(newer&&!offline&&!apk.message().isEmpty())app+="\n"+apk.message();
  state.setText("社区版 v"+local+(app.isEmpty()?"":" · "+app)+"\n资源 · "+summary+"\n"+status);
  wifiApk.setEnabled(!offline&&auto());
  install.setVisibility(newer&&!offline&&apk.ready()?View.VISIBLE:View.GONE);
  open.setVisibility(newer&&!offline?View.VISIBLE:View.GONE);
  for(int i=0;i<3;i++){
   int count=changes(i).size();
   actions[i].setVisibility(!offline&&count>0?View.VISIBLE:View.GONE);
   actions[i].setText("查看"+TYPES[i]+"差异 · "+count+" 份");
  }
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!offline&&!running);
 }
 void show(){
  LinearLayout box=a.row(true);box.setPadding(a.dp(20),a.dp(10),a.dp(20),a.dp(4));
  ScrollView scroll=new ScrollView(a);scroll.addView(box);
  state=a.txt("",15,MainActivity.INK,true);box.addView(state,-1,-2);
  CheckBox enabled=new CheckBox(a);enabled.setText("自动检查更新");enabled.setChecked(auto());box.addView(enabled);
  enabled.setOnCheckedChangeListener((v,on)->{
   prefs.edit().putBoolean("auto",on).apply();
   if(on)resume();else{apk.pause();render();}
  });
  wifiApk=new CheckBox(a);wifiApk.setText("Wi-Fi 下自动下载新版 APK");wifiApk.setChecked(apk.enabled());box.addView(wifiApk);
  wifiApk.setOnCheckedChangeListener((v,on)->{
   prefs.edit().putBoolean("wifiApk",on).apply();
   apk.sync(true);
   if(on&&(latest().isEmpty()||prefs.getBoolean("appError",false)))check();
  });
  install=a.btn("打开系统安装器",MainActivity.TEAL,MainActivity.WHITE,apk::install);
  box.addView(install,-1,-2);
  open=a.btn("前往 GitHub 下载新版",MainActivity.TEAL,MainActivity.WHITE,()->{
   if(!a.api.offline&&AppRelease.newer(latest(),local))try{
    a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(AppRelease.page(latest()))));
   }catch(ActivityNotFoundException e){a.say("请安装浏览器后重试");}
  });
  box.addView(open,-1,-2);
  for(int i=0;i<3;i++){
   int type=i;
   actions[i]=a.btn("",0xffe4f4ed,MainActivity.TEAL,()->{
    if(a.busy||a.lib==null){a.say("请等待当前任务完成");return;}
    if(a.api.offline||repo().isEmpty()||changes(type).isEmpty())return;
    dialog.dismiss();a.packs.check(type,repo(),new HashSet<>(changes(type)));
   });
   box.addView(actions[i],-1,-2);
  }
  TextView hint=a.txt("进入应用时每 24 小时最多自动检查一次。开启自动下载后，仅在应用前台、非计费 Wi-Fi 下下载新版 APK。安装需手动确认，系统可能要求允许此来源。不会自动下载资源。\n\n只比较已装卡文、系列特征和有下载记录的卡图。ZIP 卡图请到「离线卡图包」核验。差异不一定代表仓库更新，请确认后再覆盖。",13,MainActivity.GRAY,false);
  hint.setPadding(0,a.dp(10),0,0);box.addView(hint);
  dialog=new AlertDialog.Builder(a).setTitle("检查更新").setView(scroll)
   .setPositiveButton("立即检查",null).setNegativeButton("关闭",null).show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->check());
  dialog.setOnDismissListener(d->{if(dialog==d){dialog=null;state=null;open=null;install=null;wifiApk=null;Arrays.fill(actions,null);}});
  render();
 }
}
