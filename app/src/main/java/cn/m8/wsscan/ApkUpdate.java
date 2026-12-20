package cn.m8.wsscan;

import android.content.*;
import android.content.pm.*;
import android.net.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.Arrays;
import java.util.concurrent.*;

/** Opt-in foreground fetch. The system installer is opened only by a user tap. */
final class ApkUpdate {
 private static final int LIMIT=64*1024*1024;
 private final MainActivity a;
 private final SharedPreferences prefs;
 private final ConnectivityManager cm;
 private final File dir;
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final Runnable render;
 private final String local;
 private volatile int generation;
 private String version="",status="";
 private boolean listening,busy,failed;

 ApkUpdate(MainActivity activity,SharedPreferences prefs,String local,Runnable render){
  a=activity;this.prefs=prefs;this.local=local;this.render=render;
  cm=a.getSystemService(ConnectivityManager.class);
  dir=new File(a.getCacheDir(),"app-updates");
  io.execute(()->{
   String latest=prefs.getString("latest","");
   String keep=AppRelease.newer(latest,local)?AppRelease.apk(latest):"";
   File[] files=dir.listFiles();
   if(files!=null)for(File f:files)if(!f.getName().equals(keep)||!keep.equals(prefs.getString("verified","")))discard(f);
  });
 }
 private static void discard(File file){if(file.isFile()&&!file.delete()){ /* Retry cleanup on the next launch. */ }}
 boolean enabled(){return prefs.getBoolean("wifiApk",false);}
 private File file(){return new File(dir,AppRelease.apk(version));}
 boolean ready(){return !version.isEmpty()&&file().getName().equals(prefs.getString("verified",""))&&file().isFile();}
 String message(){return ready()?"安装包已下载并校验":status;}
 private Network wifi(){
  Network n=cm.getActiveNetwork();
  if(n==null)return null;
  NetworkCapabilities c=cm.getNetworkCapabilities(n);
  return c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
   &&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
   &&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?n:null;
 }
 private final ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback(){
  @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities c){a.runOnUiThread(()->sync(false));}
  @Override public void onLost(Network n){a.runOnUiThread(()->sync(false));}
 };
 void pause(){
  if(listening){cm.unregisterNetworkCallback(callback);listening=false;}
  cancel();failed=false;
 }
 void close(){pause();io.shutdownNow();}
 private void cancel(){generation++;busy=false;status="";}
 void sync(boolean retry){
  if(io.isShutdown())return;
  String v=prefs.getString("latest","");
  if(!AppRelease.newer(v,local))v="";
  if(!version.equals(v)){cancel();version=v;failed=false;}
  if(!a.onScreen||a.api.offline||!enabled()||!prefs.getBoolean("auto",true)||version.isEmpty()){
   pause();render.run();return;
  }
  if(ready()||prefs.getBoolean("appError",false)){render.run();return;}
  if(!listening){
   try{cm.registerDefaultNetworkCallback(callback);listening=true;}
   catch(RuntimeException ignored){/* Still check on the next foreground entry. */}
  }
  Network network=wifi();
  if(network==null){
   cancel();failed=false;status="等待非计费 Wi-Fi";render.run();return;
  }
  if(busy||failed&&!retry)return;
  failed=false;busy=true;status="正在下载安装包…";render.run();
  int token=++generation;
  String tag=version;
  io.execute(()->{
   try{
    String hash=download(network,tag,token);
    a.runOnUiThread(()->{
     if(token!=generation)return;
     prefs.edit().putString("verified",AppRelease.apk(tag)).putString("apkHash",hash).apply();
     busy=false;status="";render.run();
    });
   }catch(Exception e){
    a.runOnUiThread(()->{
     if(token!=generation)return;
     busy=false;failed=true;status="下载或校验失败 · 点「立即检查」重试";render.run();
    });
   }
  });
 }
 private void guard(Network network,int token)throws IOException{
  if(token!=generation||!a.onScreen||!network.equals(wifi()))throw new InterruptedIOException();
 }
 private String download(Network network,String v,int token)throws Exception{
  String name=AppRelease.apk(v),path="download/v"+v+"/"+name;
  GitHubRelease gh=new GitHubRelease(AppRelease.REPO,12);
  GitHubRelease.Connection bound=url->{
   guard(network,token);
   return (HttpURLConnection)network.openConnection(url);
  };
  String hash;
  HttpURLConnection sum=gh.open(path+".sha256",bound);
  try{hash=AppRelease.digest(Endpoint.string(sum.getInputStream(),512),v);}
  finally{sum.disconnect();}
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
  File tmp=File.createTempFile("incoming-",".apk",dir);
  try{
   HttpURLConnection c=gh.open(path,bound);
   try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(tmp)){
    long size=c.getContentLengthLong();
    if(size<=0||size>LIMIT||dir.getUsableSpace()<size+8*1024*1024)throw new IOException();
    int total=0,last=0,n;byte[] buf=new byte[65536];
    while((n=in.read(buf))!=-1){
     total+=n;
     if(token!=generation||total>size)throw new IOException();
     out.write(buf,0,n);
     int progress=(int)(100L*total/size);
     if(progress>=last+5){
      guard(network,token);last=progress;
      a.runOnUiThread(()->{if(token==generation){status="正在下载 · "+progress+"%";render.run();}});
     }
    }
    if(total!=size)throw new IOException();
   }finally{c.disconnect();}
   verify(tmp,v,hash);guard(network,token);
   File dest=new File(dir,name);
   if(!tmp.renameTo(dest))throw new IOException();
   File[] files=dir.listFiles();
   if(files!=null)for(File f:files)if(!dest.equals(f))discard(f);
   return hash;
  }finally{discard(tmp);}
 }
 @SuppressWarnings("deprecation")
 private void verify(File apk,String v,String hash)throws Exception{
  if(apk.length()<=0||apk.length()>LIMIT)throw new IOException();
  if(!OfflinePacks.digest(new FileInputStream(apk)).equalsIgnoreCase(hash))throw new IOException();
  PackageManager pm=a.getPackageManager();
  int flags=android.os.Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
  PackageInfo old=pm.getPackageInfo(a.getPackageName(),flags),next=pm.getPackageArchiveInfo(apk.getPath(),flags);
  if(next==null||!old.packageName.equals(next.packageName)||!v.equals(next.versionName)||!AppRelease.newer(v,old.versionName))throw new IOException();
  Signature[] current,incoming;
  if(android.os.Build.VERSION.SDK_INT>=28){
   if(next.getLongVersionCode()<=old.getLongVersionCode())throw new IOException();
   current=old.signingInfo.getApkContentsSigners();incoming=next.signingInfo.getApkContentsSigners();
  }else{
   if(next.versionCode<=old.versionCode)throw new IOException();
   current=old.signatures;incoming=next.signatures;
  }
  if(current==null||current.length==0||!Arrays.equals(current,incoming))throw new IOException();
 }
 void install(){
  if(!ready()||busy||a.api.offline)return;
  int token=++generation;busy=true;
  File apk=file();String tag=version,hash=prefs.getString("apkHash","");
  io.execute(()->{
   try{verify(apk,tag,hash);}
   catch(Exception e){
    a.runOnUiThread(()->{
     if(token!=generation)return;
     busy=false;failed=true;prefs.edit().remove("verified").remove("apkHash").apply();
     status="安装包校验失败 · 请重新下载";render.run();
    });
    return;
   }
   a.runOnUiThread(()->{
    if(token!=generation)return;
    busy=false;
    if(!a.onScreen||a.api.offline||!ready())return;
    try{
     Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".updates",apk);
     a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }catch(RuntimeException e){a.say("无法打开系统安装器，请改从 GitHub 下载");}
   });
  });
 }
}
