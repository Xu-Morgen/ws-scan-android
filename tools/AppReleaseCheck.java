package cn.m8.wsscan;
import java.io.IOException;
final class AppReleaseCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  String tag="https://github.com/Xu-Morgen/ws-scan-android/releases/tag/v";
  check(AppRelease.newer("1.10.0","1.9.99")&&AppRelease.newer("2.0.0","1.99.99")&&AppRelease.newer("1.5.2","1.5.1"));
  check(!AppRelease.newer("1.5.1","1.5.1")&&!AppRelease.newer("1.8.12","1.9.0"));
  check(AppRelease.newer("1.6.0","1.6.0-beta1")&&!AppRelease.newer("1.5.3","1.6.0-beta1"));
  check(!AppRelease.newer("1.6.0-beta2","1.6.0-beta1"));
  check(AppRelease.parse(tag+"1.5.1").equals("1.5.1")&&AppRelease.page("1.5.1").equals(tag+"1.5.1"));
  for(String v:new String[]{"","1.2","1.2.03","1.2.3-rc1","1.2.3#x","1.2.3/a","1.2.3?q","1.2.3000000000"}){
   check(!AppRelease.newer(v,"0.0.1"));
   try{AppRelease.page(v);throw new AssertionError(v);}catch(IllegalArgumentException ok){}
   try{AppRelease.parse(tag+v);throw new AssertionError(v);}catch(IOException ok){}
  }
  for(String bad:new String[]{null,tag.replace("https:","http:")+"1.2.3",tag.replace("github.com","github.com.evil.test")+"1.2.3",tag.replace("android","resources")+"1.2.3"}){
   try{AppRelease.parse(bad);throw new AssertionError(bad);}catch(IOException ok){}
  }
  check(AppRelease.due(100,0)&&AppRelease.due(1,2)&&AppRelease.due(86400001,1)&&!AppRelease.due(86400000,1));
  String hash="a".repeat(64),name="ws-scan-community-1.5.3.apk";
  check(AppRelease.apk("1.5.3").equals(name));
  check(AppRelease.digest(hash+"  "+name+"\n","1.5.3").equals(hash));
  for(String bad:new String[]{hash,hash+" x.apk",hash+"1  "+name,hash+"  "+name+" extra",hash+"  ../"+name}){
   try{AppRelease.digest(bad,"1.5.3");throw new AssertionError(bad);}catch(IOException ok){}
  }
  System.out.println("Offline tests passed");
  if(args.length==1&&args[0].equals("--live"))System.out.println(AppRelease.page(AppRelease.latest(10)));
 }
}
