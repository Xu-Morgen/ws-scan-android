package cn.m8.wsscan;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Pattern;

/** Read only the stable release redirect. Never fetch an APK or follow an arbitrary Location. */
final class AppRelease {
 private static final String ROOT="https://github.com/Xu-Morgen/ws-scan-android/releases/",TAG=ROOT+"tag/v";
 private static final Pattern VERSION=Pattern.compile("(?:0|[1-9][0-9]{0,8})(?:[.](?:0|[1-9][0-9]{0,8})){2}");
 static String latest(int timeoutSeconds)throws IOException{
  int ms=Math.max(3,Math.min(timeoutSeconds,15))*1000;
  HttpURLConnection c=(HttpURLConnection)new URL(ROOT+"latest").openConnection();
  try{
   c.setRequestMethod("HEAD");c.setInstanceFollowRedirects(false);c.setUseCaches(false);
   c.setConnectTimeout(ms);c.setReadTimeout(ms);c.setRequestProperty("User-Agent","WSScan-Updates/1");
   int code=c.getResponseCode();
   if(code!=301&&code!=302&&code!=303&&code!=307&&code!=308)throw new IOException("无法检查应用版本 · HTTP "+code);
   return parse(c.getHeaderField("Location"));
  }finally{c.disconnect();}
 }
 static String parse(String location)throws IOException{
  if(location!=null&&location.startsWith(TAG)){
   String v=location.substring(TAG.length());
   if(VERSION.matcher(v).matches())return v;
  }
  throw new IOException("未找到有效的应用正式版");
 }
 static String page(String version){
  if(version==null||!VERSION.matcher(version).matches())throw new IllegalArgumentException("应用版本号无效");
  return TAG+version;
 }
 static boolean newer(String remote,String local){
  if(remote==null||local==null||!VERSION.matcher(remote).matches()||!VERSION.matcher(local).matches())return false;
  String[] r=remote.split("[.]"),l=local.split("[.]");
  for(int i=0;i<3;i++){
   int diff=Integer.parseInt(r[i])-Integer.parseInt(l[i]);
   if(diff!=0)return diff>0;
  }
  return false;
 }
 static boolean due(long now,long last){
  return last<=0||now<last||now-last>=86400000L;
 }
}
