package cn.m8.wsscan;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** One validated base for lookup, tests, sync, translation and deep links. */
final class Endpoint {
 static final String HOME="";
 final String base,origin,bearer;
 final int seconds;
 final boolean offline,automatic;
 Endpoint(String address,int seconds,boolean offline,boolean automatic){
  this(address,seconds,offline,automatic,"");
 }
 Endpoint(String address,int seconds,boolean offline,boolean automatic,String credential){
  String s=address.trim();
  if(s.isEmpty()&&HOME.isEmpty()&&credential.trim().isEmpty()){
   base=origin=bearer="";this.seconds=Math.min(30,Math.max(2,seconds));this.offline=offline;this.automatic=false;return;
  }
  if(s.isEmpty())throw new IllegalArgumentException("请输入译卡簿地址");
  if(!s.contains("://"))s="http://"+s;
  URI u;
  try{u=new URI(s);}catch(Exception e){throw new IllegalArgumentException("地址格式不正确");}
  String h=u.getHost();String scheme=u.getScheme().toLowerCase(Locale.ROOT);
  if(h==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||u.getPort()==0||u.getPort()>65535||u.getRawAuthority().endsWith(":"))
   throw new IllegalArgumentException("请填服务地址，不要带账号、查询参数或卡片链接");
  if(!scheme.equals("https")&&!scheme.equals("http"))throw new IllegalArgumentException("仅支持 HTTP 或 HTTPS");
  if(scheme.equals("http")&&!privateV4(h))throw new IllegalArgumentException("HTTP 仅限内网 IPv4 地址，域名请使用 HTTPS");
  String path=u.getRawPath();
  if(path.isEmpty())path="/ws-cards/";
  if(!path.matches("/[a-zA-Z0-9_./~-]*")||path.contains("..")||path.contains("//"))throw new IllegalArgumentException("请检查服务路径");
  origin=scheme+"://"+h+((u.getPort()<0||u.getPort()==(scheme.equals("http")?80:443))?"":":"+u.getPort());
  base=origin+path+(path.endsWith("/")?"":"/");
  bearer=credential.trim();
  if(!bearer.isEmpty()&&(!scheme.equals("https")||!bearer.matches("[a-zA-Z0-9_~+./=-]{12,2048}")))
   throw new IllegalArgumentException("移动令牌仅可通过 HTTPS 使用，请检查地址和令牌");
  this.seconds=Math.min(30,Math.max(2,seconds));this.offline=offline;this.automatic=automatic;
 }
 static boolean privateV4(String h){
  String[] bits=h.split("\\.",-1);if(bits.length!=4)return false;
  for(String part:bits)if(!part.matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(part)>255)return false;
  int a=Integer.parseInt(bits[0]),b=Integer.parseInt(bits[1]);
  return a==10||a==192&&b==168||a==172&&b>=16&&b<=31;
 }
 static String encode(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
 String web(String id)throws Exception{return base+"?series="+encode(id.split("/")[0])+"&card="+encode(id);}
 String cards(int sid,String id)throws Exception{return "cards?s="+sid+(id==null?"":"&id="+encode(id));}
 String request(String path,boolean post,boolean quick)throws Exception{return json(path,post?"":null,quick);}
 HttpURLConnection connect(String path)throws Exception{
  if(offline)throw new IOException("已开启离线模式");
  if(base.isEmpty())throw new IOException("未配置译卡簿服务，请从资源页安装离线包");
  if(path.startsWith("/")||path.contains(":")||path.contains(".."))throw new IOException("请求路径不正确");
  URL url=new URL(base+path);
  HttpURLConnection c=(HttpURLConnection)(url.getProtocol().equals("http")?url.openConnection(Proxy.NO_PROXY):url.openConnection());
  c.setInstanceFollowRedirects(false);c.setUseCaches(false);
  if(!bearer.isEmpty())c.setRequestProperty("Authorization","Bearer "+bearer);
  c.setConnectTimeout(seconds*1000);c.setReadTimeout(52000);return c;
 }
 String json(String path,String body,boolean quick)throws Exception{
  boolean post=body!=null;
  HttpURLConnection c=connect(path);
  try{
   c.setConnectTimeout(seconds*1000);c.setReadTimeout(post?630000:quick?seconds*1000:52000);
   c.setRequestProperty("Accept","application/json");
   if(post){
    c.setRequestMethod("POST");c.setRequestProperty("Origin",origin);c.setRequestProperty("X-WS","1");
    byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
    if(bytes.length>0)c.setRequestProperty("Content-Type","application/json; charset=utf-8");
    c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.length);
    try(OutputStream out=c.getOutputStream()){out.write(bytes);}
   }
   int status=c.getResponseCode();
   if(status==409)throw new IOException("NAS 收藏或卡组已变动，请先比较版本再同步");
   if(status==401||status==403)throw new IOException("访问被拒绝 · 请检查 NAS 应用移动令牌或服务权限");
   if(status!=200)throw new IOException("HTTP "+status+(status==403?" · 检查内网权限或服务地址":status==404?" · 检查 /ws-cards/ 路径":status==502?" · 译卡簿上游暂不可用":""));
   String mime=c.getContentType();
   if(mime==null||!mime.toLowerCase(Locale.ROOT).contains("application/json"))throw new IOException("返回的不是译卡簿数据，请检查路径");
   return string(c.getInputStream(),32000000);
  }finally{c.disconnect();}
 }
 static String string(InputStream in,int limit)throws IOException{
  try(InputStream is=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buf=new byte[16384];int n;
   while((n=is.read(buf))!=-1){if(out.size()+n>limit)throw new IOException("资料过大");out.write(buf,0,n);}
   return new String(out.toByteArray(),StandardCharsets.UTF_8);
  }
 }
 static String message(Exception e){
  if(e instanceof SocketTimeoutException)return "连接超时，请检查 Wi-Fi、地址或增加超时秒数";
  if(e instanceof UnknownHostException)return "域名解析失败，请检查网络";
  if(e instanceof ConnectException||e instanceof NoRouteToHostException)return "无法连接，请检查 Wi-Fi、IP、端口及译卡簿服务";
  if(e instanceof javax.net.ssl.SSLException)return "HTTPS 证书校验或握手失败";
  if(e instanceof IllegalArgumentException||e instanceof IOException)return e.getMessage()==null?"连接失败":e.getMessage();
  return "响应格式异常，请检查是否为译卡簿接口";
 }
}
