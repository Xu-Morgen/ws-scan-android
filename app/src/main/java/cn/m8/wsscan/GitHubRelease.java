package cn.m8.wsscan;

import java.io.*;
import java.net.*;
import java.util.Locale;

/** Anonymous static downloads only. No service headers, tokens, POSTs or user-provided URLs. */
final class GitHubRelease {
 static final String DEFAULT_REPO="Xu-Morgen/ws-scan-resources";
 static final String PREF="github.release.repo";
 final String repo;
 private final int seconds;
 GitHubRelease(String value,int timeout){
  repo=value.trim();
  if(!repo.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?/[A-Za-z0-9_.-]{1,100}")||
     repo.contains("..")||repo.endsWith("/.")||repo.endsWith(".git"))
   throw new IllegalArgumentException("请填写 GitHub 的 用户名/仓库名，不含网址、令牌或 .git");
  seconds=Math.max(5,Math.min(30,timeout));
 }
 String manifest()throws IOException{
  HttpURLConnection c=open("latest/download/sync.json");
  try{return Endpoint.string(c.getInputStream(),4000000);}
  finally{c.disconnect();}
 }
 static String assetPath(String tag,String asset,String sha)throws IOException{
  if(!tag.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")||tag.contains("..")||
     !sha.matches("[0-9a-f]{64}")||!asset.equals(sha+".zip"))
   throw new IOException("GitHub 分片标识无效");
  return "download/"+tag+"/"+asset;
 }
 HttpURLConnection asset(String tag,String asset,String sha)throws IOException{
  return open(assetPath(tag,asset,sha));
 }
 void validate(URI uri)throws IOException{
  String host=uri.getHost();
  if(!"https".equals(uri.getScheme())||host==null||uri.getRawUserInfo()!=null||
     uri.getPort()!=-1||uri.getRawFragment()!=null||!uri.normalize().equals(uri))
   throw new IOException("GitHub 下载地址无效");
  String path=uri.getRawPath();
  switch(host.toLowerCase(Locale.ROOT)){
   case "github.com":
    if(path.startsWith("/"+repo+"/releases/")&&!path.contains("%")&&uri.getRawQuery()==null)return;
    break;
   case "release-assets.githubusercontent.com":
   case "objects.githubusercontent.com":
   case "github-releases.githubusercontent.com":
    return;
  }
  throw new IOException("已拒绝非 GitHub Release 下载地址");
 }
 interface Connection { HttpURLConnection connect(URL url)throws IOException; }
 private HttpURLConnection open(String tail)throws IOException{
  return open(tail,url->(HttpURLConnection)url.openConnection());
 }
 HttpURLConnection open(String tail,Connection connection)throws IOException{
  URI uri=URI.create("https://github.com/"+repo+"/releases/"+tail);
  for(int hop=0;hop<=5;hop++){
   validate(uri);
   HttpURLConnection c=connection.connect(uri.toURL());
   boolean keep=false;
   try{
    c.setInstanceFollowRedirects(false);c.setUseCaches(false);
    c.setConnectTimeout(seconds*1000);c.setReadTimeout(52000);
    c.setRequestProperty("Accept-Encoding","identity");
    c.setRequestProperty("User-Agent","WSScan-Resources/1");
    int code=c.getResponseCode();
    if(code==200){keep=true;return c;}
    if(code==301||code==302||code==303||code==307||code==308){
     String dest=c.getHeaderField("Location");
     if(dest==null)throw new IOException("GitHub 未返回下载地址");
     try{uri=uri.resolve(dest);}catch(IllegalArgumentException ex){throw new IOException("GitHub 跳转格式错误");}
    }else if(code==404)throw new IOException("未找到公开资源，请检查仓库、正式 Release 和 sync.json");
    else if(code==403||code==429)throw new IOException("GitHub 限制访问，请稍后重试或导入 ZIP");
    else throw new IOException("GitHub 下载失败 · HTTP "+code);
   }finally{if(!keep)c.disconnect();}
  }
  throw new IOException("GitHub 跳转次数过多");
 }
}
