package cn.m8.wsscan;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** WS-AI v1: independent data archive, not a plug-in. No archive paths are extracted.
 * The APK authenticates the effects; bounded strategy weights are user-selected data. */
final class OfflineAssistant {
 final String id,name,info,strategy,code,version;
 final JSONObject deck,effects;
 final int sid;
 final QuickStrategy policy;
 private final String digest;
 static final int ZIP_KIB=512;
 private static final int MAX=ZIP_KIB*1024;
 private static final String ID="[a-z][a-z0-9-]{0,47}";
 private static final String META="assistant.json", CODE="deck.txt", PLAN="strategy.tsv", RULES="effects.json";
 static boolean component(String name){return META.equals(name)||CODE.equals(name)||PLAN.equals(name)||RULES.equals(name);}
 private static void require(boolean ok,String why)throws IOException{if(!ok)throw new IOException(why);}
 private static byte[] bytes(InputStream in,int max)throws IOException{
  return bytes(in,max,"助手文件超出大小限制");
 }
 private static byte[] bytes(InputStream in,int max,String error)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
  while((n=in.read(b))!=-1){
   require(n<=max-out.size(),error);out.write(b,0,n);
  }
  return out.toByteArray();
 }
 private static String sha(byte[] b)throws Exception{return OfflinePacks.digest(new ByteArrayInputStream(b));}
 private static String text(byte[] b)throws Exception{return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();}
 private static String field(JSONObject m,String k,int limit)throws Exception{
  require(m.opt(k) instanceof String,"缺少助手字段："+k);
  String v=m.getString(k);
  require(!v.trim().isEmpty()&&v.length()<=limit&&!v.matches("(?s).*[\\p{Cc}\\p{Cf}].*"),"无效助手字段："+k);
  return v;
 }
 private OfflineAssistant(Context a,byte[] data)throws Exception{
  digest=sha(data);
  Map<String,byte[]> files=new HashMap<>();
  Set<String> allowed=new HashSet<>(Arrays.asList(META,CODE,PLAN,RULES));
  try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(data))){
   ZipEntry e;
   while((e=z.getNextEntry())!=null){
    String key=e.getName();
    require(allowed.remove(key)&&!e.isDirectory(),"助手 ZIP 含未知或重复文件");
    files.put(key,bytes(z,key.equals(RULES)?MAX:32768,"助手组件解压后超出大小限制："+key));z.closeEntry();
   }
  }
  require(allowed.isEmpty(),"不是完整的离线助手 ZIP");
  ResourceImport.checkEnd(data,data.length,files.size());
  JSONObject m=new JSONObject(text(files.get(META)));
  require("WS-AI/1".equals(m.opt("format"))&&Integer.valueOf(72).equals(m.opt("sid")),"不支持的助手版本或系列");
  sid=m.getInt("sid");id=field(m,"id",48);name=field(m,"name",60);
  version=field(m,"version",24);info=field(m,"info",800);strategy=field(m,"strategy",1200);
  require(id.matches(ID)&&version.matches("[0-9]{1,6}(\\.[0-9]{1,6}){0,2}"),"助手编号或版本有误");
  JSONObject hashes=m.getJSONObject("sha256");
  for(String key:new String[]{CODE,PLAN,RULES})require(sha(files.get(key)).equals(hashes.opt(key)),"助手组件校验失败："+key);
  JSONObject pinned=new EffectPacks(a).entries.get(sid);
  require(pinned!=null&&pinned.getString("hash").equals(sha(files.get(RULES))),"卡效与应用版本不匹配，请更新助手");
  JSONObject library=new JSONObject(text(files.get(RULES))).getJSONObject("cards");
  code=text(files.get(CODE)).trim();DeckCode dc=DeckCode.decode(code);
  policy=QuickStrategy.parse(text(files.get(PLAN)));
  JSONObject counts=new JSONObject();effects=new JSONObject();List<Duel.Card> check=new ArrayList<>();
  for(Map.Entry<String,Integer> item:dc.counts.entrySet()){
   String k=item.getKey();int n=item.getValue();
   require(Integer.valueOf(sid).equals(dc.sids.get(k))&&n>0&&n<=4&&check.size()+n<=50,"卡组数量或系列不匹配");
   JSONArray e=library.optJSONArray(k);
   require(e!=null&&e.getInt(2)>=0,"未审核的卡效："+k);
   effects.put(k,e);counts.put(k,n);
   boolean cx=e.getString(1).startsWith("CX:");
   for(int j=0;j<n;j++)check.add(new Duel.Card(k,k,"","",cx?"cx":"char",cx?e.getString(1).substring(3):"none",e.getString(1),0,0,0,0,false,false));
  }
  policy.validate(check);
  deck=new JSONObject().put("name",dc.name).put("cards",counts);
 }
 private static File folder(Context a){return new File(a.getFilesDir(),"ai-assistants");}
 private static AtomicFile file(Context a,String id){return new AtomicFile(new File(folder(a),id+".zip"));}
 static List<OfflineAssistant> list(Context a)throws Exception{
  List<OfflineAssistant> result=new ArrayList<>();
  File root=folder(a);if(!root.exists())return result;
  String[] names=root.list();require(names!=null,"助手目录不可读");Arrays.sort(names);
  for(String name:names)if(name.matches(ID+"\\.zip")){
   String id=name.substring(0,name.length()-4);
   try(InputStream in=file(a,id).openRead()){
    OfflineAssistant item=new OfflineAssistant(a,bytes(in,MAX));
    require(item.id.equals(id),"助手文件名不符");result.add(item);
   }catch(Exception bad){
    // Keep independent working opponents available; allow reinstall/removal after a resource upgrade.
    result.add(new OfflineAssistant(id,bad.getMessage()));
   }
  }
  return result;
 }
 private OfflineAssistant(String id,String error)throws Exception{
  this.id=id;name="需修复 · "+id;version="不可用";info=error==null?"校验失败":error;
  sid=72;strategy=code=digest="";effects=new JSONObject();deck=new JSONObject();policy=null;
 }
 static OfflineAssistant install(Context a,InputStream in)throws Exception{
  return install(a,in,null,null);
 }
 // For a kit, check conflicts against live data but only write beneath the common stage.
 static OfflineAssistant install(Context a,InputStream in,File stage,List<String> changed)throws Exception{
  byte[] raw=bytes(in,MAX,"所选文件超过助手 ZIP 的 "+ZIP_KIB+" KiB 上限，未安装。");
  OfflineAssistant pack=new OfflineAssistant(a,raw);
  File dir=folder(a);require(dir.isDirectory()||dir.mkdirs(),"无法建立助手目录");
  AtomicFile f=file(a,pack.id);String[] names=dir.list();
  require(names!=null&&(f.getBaseFile().exists()||names.length<32),"助手数量已达上限");
  if(f.getBaseFile().exists()){
   try(InputStream old=f.openRead()){
    if(pack.digest.equals(sha(bytes(old,MAX))))return pack;
   }
   throw new IOException("同一编号已有其他版本，请先在助手列表移除旧版，卡组副本会保留");
  }
  if(stage!=null){
   String path="ai-assistants/"+pack.id+".zip";
   f=new AtomicFile(new File(stage,path));
   require(f.getBaseFile().getParentFile().mkdirs(),"无法暂存助手");
   changed.add(path);
  }
  FileOutputStream out=f.startWrite();
  try{out.write(raw);f.finishWrite(out);}catch(Exception ex){f.failWrite(out);throw ex;}
  try(InputStream saved=f.openRead()){require(pack.digest.equals(sha(bytes(saved,MAX))),"写入助手失败");}
  return pack;
 }
 void remove(Context a)throws Exception{
  AtomicFile f=file(a,id);f.delete();require(!f.getBaseFile().exists(),"未能删除助手");
 }
}
