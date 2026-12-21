package cn.m8.wsscan;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Isolated OpenAI-compatible transport. Never use the translation server's credentials. */
final class EffectAgentClient {
 private static final Pattern ORIGIN=Pattern.compile("https?://([0-9.]+)(?::([1-9][0-9]{0,4}))?/?");
 final String origin,path,model;
 static final String HOME_PATH="/api/v1/image-studio/gpu-chat";
 final boolean homepage;
 private volatile HttpURLConnection active;
 private volatile boolean stopped;
 EffectAgentClient(String address,String path,String model){
  Matcher m=ORIGIN.matcher(address);
  if(address.length()>64||!m.matches()||!(Endpoint.privateV4(m.group(1))||"127.0.0.1".equals(m.group(1)))||
     m.group(2)!=null&&Integer.parseInt(m.group(2))>65535)
   throw new IllegalArgumentException("仅限 http(s)://内网 IPv4 或 127.0.0.1，可带端口");
  homepage=HOME_PATH.equals(path);
  if(!homepage&&(path.length()>160||!path.matches("(?:/[A-Za-z0-9_-][A-Za-z0-9_.-]*)*/chat/completions")||path.contains("..")))
   throw new IllegalArgumentException("路径须以 / 开头，以 /chat/completions 结束，不含参数");
  if(model.length()>128||!model.matches("[A-Za-z0-9_][A-Za-z0-9_.:/+-]*")||model.contains("//")||model.contains(".."))
   throw new IllegalArgumentException("请填写模型 ID（字母、数字或 _.-:/+）");
  origin=address.endsWith("/")?address.substring(0,address.length()-1):address;
  this.path=path;this.model=model;
 }
 void stop(){
  stopped=true;
  HttpURLConnection c=active;if(c!=null)c.disconnect();
 }
 private void guard(BooleanSupplier enabled)throws IOException{
  if(stopped||!enabled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
 }
 String post(String body,BooleanSupplier enabled)throws IOException{
  if(homepage)throw new IOException("use managed adapter");
  return exchange("",body,null,200,45000,enabled);
 }
 String exchange(String suffix,String body,String session,int expect,int timeout,BooleanSupplier enabled)throws IOException{
  guard(enabled);
  if(homepage!=(session!=null)||!suffix.isEmpty()&&(!homepage||!suffix.matches("/[a-f0-9-]{36}(/stop)?")))throw new IOException("route");
  HttpURLConnection c=(HttpURLConnection)new URL(origin+path+suffix).openConnection(Proxy.NO_PROXY);
  active=c;
  try{
   c.setConnectTimeout(Math.min(5000,timeout));c.setReadTimeout(timeout);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
   if(homepage){
    c.setRequestProperty("Origin",origin);
    c.setRequestProperty("X-Homepage-Client","image-studio");
    c.setRequestProperty("X-Homepage-Chat-Key",session);
   }
   c.setRequestMethod(body==null?"GET":"POST");c.setDoOutput(body!=null);
   c.setRequestProperty("Content-Type","application/json; charset=utf-8");
   c.setRequestProperty("Accept","application/json");c.setRequestProperty("Accept-Encoding","identity");
   long start=System.nanoTime();
   if(body!=null){
   byte[] data=body.getBytes(StandardCharsets.UTF_8);
   c.setFixedLengthStreamingMode(data.length);
   guard(enabled);
   try(OutputStream out=c.getOutputStream()){guard(enabled);out.write(data);}
   }
   guard(enabled);
   int status=c.getResponseCode();if(status!=expect)throw new IOException("HTTP "+status);
   String mime=c.getContentType();
   if(mime==null||!"application/json".equalsIgnoreCase(mime.split(";",2)[0].trim()))throw new IOException("MIME");
   try(InputStream in=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
    byte[] buf=new byte[4096];int n;
    while((n=in.read(buf))!=-1){
     guard(enabled);
     if(bytes.size()+n>32768||System.nanoTime()-start>TimeUnit.SECONDS.toNanos(55))throw new IOException("limit");
     bytes.write(buf,0,n);
    }
    guard(enabled);
    return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
   }
  }finally{active=null;c.disconnect();}
 }
}
