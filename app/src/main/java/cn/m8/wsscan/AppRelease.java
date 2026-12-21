package cn.m8.wsscan;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Pattern;

/** Stable app tags and exact versioned assets, independent of the resource repository. */
final class AppRelease {
 static final String REPO="Xu-Morgen/ws-scan-android";
 private static final String ROOT="https://github.com/"+REPO+"/releases/",TAG=ROOT+"tag/v";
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
 static String apk(String version){
  page(version);
  return "ws-scan-community-"+version+".apk";
 }
 static String digest(String line,String version)throws IOException{
  String[] parts=line.trim().split("\\s+");
  if(parts.length!=2||!parts[0].matches("[0-9a-fA-F]{64}")||!apk(version).equals(parts[1]))
   throw new IOException("安装包校验文件无效");
  return parts[0];
 }
 static boolean newer(String remote,String local){
  if(remote==null||local==null||!VERSION.matcher(remote).matches())return false;
  // Only a local beta may use a suffix. Remote releases must still be stable.
  boolean beta=local.matches("[0-9.]+-beta[1-9][0-9]*");
  if(beta)local=local.substring(0,local.indexOf('-'));
  if(!VERSION.matcher(local).matches())return false;
  if(beta&&remote.equals(local))return true;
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
