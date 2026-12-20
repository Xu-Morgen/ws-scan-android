package cn.m8.wsscan;

import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** JVM-only redirect and response fixture. No live network, no credentials. */
public final class GitHubReleaseCheck {
 static final String HASH="a".repeat(64);
 static final String CDN="https://release-assets.githubusercontent.com/github-production-release-asset/1/x?sample=1";
 static final Queue<String> hops=new ArrayDeque<>();
 static int status=200;
 static void check(boolean b){if(!b)throw new AssertionError();}
 interface Trial {void run() throws Exception;}
 static void rejects(Trial test)throws Exception{
  try{test.run();throw new AssertionError("Should have rejected input");}
  catch(IllegalArgumentException|IOException expected){}
 }
 static class Fake extends HttpURLConnection {
  Fake(URL url){super(url);}
  public void connect(){}
  public void disconnect(){}
  public boolean usingProxy(){return false;}
  public int getResponseCode(){
   check(getRequestProperty("Authorization")==null&&getRequestProperty("Cookie")==null);
   check(!getInstanceFollowRedirects()&&getRequestMethod().equals("GET"));
   return hops.isEmpty()?status:302;
  }
  public String getHeaderField(String name){check(name.equals("Location"));return hops.remove();}
  public InputStream getInputStream(){return new ByteArrayInputStream("{\"version\":1}".getBytes(StandardCharsets.UTF_8));}
 }
 public static void main(String[] args)throws Exception{
  URL.setURLStreamHandlerFactory(scheme->new URLStreamHandler(){
   protected URLConnection openConnection(URL u){check(scheme.equals("https"));return new Fake(u);}
  });
  GitHubRelease g=new GitHubRelease("owner/resources",6);
  for(String bad:new String[]{"","../repository","https://github.com/project/a","user/repo.git","user/repo?key","a/@b","a/b/c"})
   rejects(()->new GitHubRelease(bad,10));
  hops.add("/owner/resources/releases/download/demo-v1/sync.json");hops.add(CDN);
  check(g.manifest().equals("{\"version\":1}"));
  HttpURLConnection asset=g.asset("demo-v1",HASH+".zip",HASH);
  check(asset.getURL().toString().equals("https://github.com/owner/resources/releases/download/demo-v1/"+HASH+".zip"));
  rejects(()->g.asset("../v1",HASH+".zip",HASH));
  rejects(()->g.asset("v1","other.zip",HASH));
  for(String bad:new String[]{"http://github.com/owner/resources/releases/example","https://github.com/other/repo/releases/x",
       "https://evil.example","https://github.com@evil.example","https://release-assets.githubusercontent.com.evil.example/x",
       "https://github.com:8080/owner/resources/releases/x","https://github.com/owner/resources/releases/%2e%2e/x"}){
   hops.add(bad);rejects(g::manifest);
  }
  for(int i=0;i<7;i++)hops.add(CDN);rejects(g::manifest);hops.clear();
  for(int code:new int[]{401,403,404,429,500}){status=code;rejects(g::manifest);}
  System.out.println("PASS: anonymous manifest, versioned assets, redirects, repository and failure checks");
 }
}
