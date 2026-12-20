package cn.m8.wsscan;

import android.app.AlertDialog;
import android.net.Uri;
import android.content.*;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** Staged ZIP import; only data files supported, no executable entries or arbitrary paths. */
final class OfflinePacks {
 private final MainActivity a;
 private final File root;
 private static final long MAX=6L*1024*1024*1024;
 OfflinePacks(MainActivity a){this.a=a;root=a.getFilesDir();}
 static JSONArray catalog(Context ctx)throws Exception{
  return Library.installedCatalog(ctx);
 }
 List<File> indexes(){
  File[] files=new File(root,"indexes").listFiles(f->f.isFile()&&f.getName().matches("(-?[0-9]{1,8}|global)\\.wsi"));
  List<File> result=new ArrayList<>();if(files!=null)result.addAll(Arrays.asList(files));
  result.sort(Comparator.comparingLong(File::lastModified));return result;
 }
 private AlertDialog progress;
 private volatile boolean pause;
 private String prefix="";
 private boolean changedIndex;
 // The starter WSI is built on M8, never on the phone. Keep it available when a different series is installed.
 void prepare(){
  File target=new File(root,"indexes/175.wsi");if(target.exists())return;
  File temp=new File(root,"starter.part");
  try{
   target.getParentFile().mkdirs();
   try(InputStream input=a.getAssets().open("cpk.wsi");OutputStream out=new FileOutputStream(temp)){
    byte[] data=new byte[65536];int n;while((n=input.read(data))!=-1)out.write(data,0,n);
   }
   if(!target.exists())temp.renameTo(target);
  }catch(IOException ignored){}finally{temp.delete();}
 }
 String shardName(File f){
  String name=f.getName().substring(0,f.getName().length()-4);
  for(int i=0;i<a.catalog.length();i++){
   JSONObject row=a.catalog.optJSONObject(i);
   if(row!=null&&name.equals(row.optString("id")))return row.optString("code",name);
  }
  return name;
 }
 private void status(String message){
  final String text=prefix+message;
  a.runOnUiThread(()->{if(a.isDestroyed())return;a.info(text);if(progress!=null)progress.setMessage(text);});
 }
 private void begin(){
  a.busy=true;a.freeze();a.status.setText("更新中 · 请保持前台");prefix="";pause=false;changedIndex=false;
  progress=new AlertDialog.Builder(a).setTitle("更新离线资源").setMessage("正在准备…").setCancelable(false).setNegativeButton("暂停",null).show();
  progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{pause=true;v.setEnabled(false);progress.setTitle("正在暂停，保留已安装分片…");});
 }
 private void end(){
  if(progress!=null){progress.dismiss();progress=null;}
 }
 private void checkStop()throws IOException{
  if(pause||Thread.currentThread().isInterrupted())throw new InterruptedIOException("已暂停 · 重新检查可继续安装");
 }
 private void stopped(Exception error){
  if(a.isDestroyed())return;
  String text=prefix+Endpoint.message(error);
  try{finish(text,changedIndex);}
  catch(Exception reload){a.runOnUiThread(()->{end();a.fail(error);});}
 }
 void chooser(){
  if(a.lib==null||a.busy){a.say("请等待当前任务完成");return;}
  new ResourceCenter(a,this).home();
 }
 void external(Uri uri){
  if(uri==null||a.busy||a.lib==null)return;begin();
  a.net.execute(()->{
   try(InputStream in=a.getContentResolver().openInputStream(uri)){
    if(in==null)throw new IOException("文件不可用");
    String result=install(in,null);
    finish(result,changedIndex);
   }catch(Exception e){stopped(e);}
  });
 }
 void check(int type,String repo){
  if(a.api.offline||a.busy||repo.isEmpty()&&!a.online())return;
  a.busy=true;a.info("正在核对本机分片与"+(repo.isEmpty()?"译卡簿":" GitHub ")+"目录…");
  a.net.execute(()->{try{
   JSONObject manifest=new JSONObject(repo.isEmpty()?a.api.request("sync",false,false):new GitHubRelease(repo,a.api.seconds).manifest());
   if(!repo.isEmpty()&&manifest.optInt("version")!=1)throw new IOException("GitHub 资源目录版本不兼容");
   new ResourceCenter(a,this).catalog(manifest,type);
  }catch(Exception e){a.fail(e);}});
 }
 boolean same(JSONObject s,JSONObject p,int type)throws Exception{
  int sid=s.getInt("id");File f;
  if(type==0){
   f=Library.file(a,sid,".json");
   try{return s.getString("hash").equalsIgnoreCase(digest(f.isFile()?new FileInputStream(f):a.getAssets().open("catalog/"+sid+".json")));}
   catch(FileNotFoundException ex){return false;}
  }
  if(type==1){
   f=new File(root,"indexes/"+sid+".wsi");
   if(!f.isFile())return false;
   String sum=p.optString("indexSha256");
   if(sum.matches("(?i)[0-9a-f]{64}"))return sum.equalsIgnoreCase(digest(new FileInputStream(f)));
  }else if(!new File(root,"images").isDirectory())return false;
  return p.getString("sha256").equalsIgnoreCase(a.getPreferences(0).getString("installed:"+p.getString("name"),""));
 }
 // Never downgrade an independently imported catalog to a numbers-only shelf.
 boolean isPublicIndex(File f){
  try{
   JSONArray rows=Library.validate(Endpoint.string(new FileInputStream(f),32000000));
   for(int i=0;i<rows.length();i++)if(!rows.getJSONObject(i).optBoolean("factsOnly",false))return false;
   return true;
  }catch(Exception invalid){return false;}
 }
 void syncText(JSONObject manifest){
  if(!a.online()||a.busy)return;
  begin();
  a.net.execute(()->{try{
   JSONArray items=manifest.getJSONArray("series");
   ArrayList<JSONObject> changed=new ArrayList<>();
   for(int i=0;i<items.length();i++){
    checkStop();JSONObject item=items.getJSONObject(i);
    if(item.getInt("count")<=0)continue;
    if(!item.getString("hash").matches("(?i)[0-9a-f]{64}"))throw new IOException("目录缺少校验码");
    if(!same(item,null,0))changed.add(item);
   }
   refresh(manifest,changed);
  }catch(Exception e){stopped(e);}});
 }
 private void refresh(JSONObject manifest,List<JSONObject> changed)throws Exception{
   int n=0;
   for(JSONObject entry:changed){
    checkStop();
    int sid=entry.getInt("id");status("更新卡文 "+(++n)+" / "+changed.size()+" · "+entry.optString("code"));
    String body=a.api.request(a.api.cards(sid,null),false,false);
    verify(body,entry.getString("hash"));
    JSONArray rows=Library.validate(body);
    if(rows.length()!=entry.getInt("count"))throw new IOException("目录和卡片数量不符，请稍后重试");
    Library.atomic(Library.file(a,sid,".json"),body);
   }
   String termsHash=manifest.getString("termsHash");File terms=new File(root,"terms.json");
   if(!terms.isFile()||!digest(new FileInputStream(terms)).equalsIgnoreCase(termsHash)){
    String raw=a.api.request("terms",false,false);verify(raw,termsHash);checkTerms(raw);Library.atomic(terms,raw);
   }
   Library.atomic(new File(root,"catalog.json"),manifest.getJSONArray("series").toString());
   finish("已核对词典，更新 "+n+" 个系列",false);
 }
 void downloadAll(List<JSONObject> packs,String repo){
  if(a.api.offline||a.busy||packs.isEmpty()||repo.isEmpty()&&!a.online())return;
  begin();a.net.execute(()->{
   try{
    int done=0;
    GitHubRelease github=repo.isEmpty()?null:new GitHubRelease(repo,a.api.seconds);
    for(JSONObject pack:packs){
     checkStop();prefix=(done+1)+" / "+packs.size()+" · "+pack.getString("name")+" · ";
     status("正在下载…");download(pack,github);
     a.getPreferences(0).edit().putString("installed:"+pack.getString("name"),pack.getString("sha256")).apply();
     done++;
    }
    finish("已安装 "+done+" 个资源包",changedIndex);
   }catch(Exception ex){stopped(ex);}
  });
 }
 private void download(JSONObject pack,GitHubRelease github)throws Exception{
   File temp=null;HttpURLConnection c=null;
   try{
    long length=pack.getLong("bytes");
    if(root.getUsableSpace()<2*length+32L*1024*1024)throw new IOException("空间不足，请预留资源包和解压空间");
    c=github==null?a.api.connect(pack.getString("url")):github.asset(pack.getString("tag"),pack.getString("asset"),pack.getString("sha256"));
    if(c.getResponseCode()!=200)throw new IOException("资源包 HTTP "+c.getResponseCode());
    temp=File.createTempFile("pack-",".zip",a.getCacheDir());long count=0;
    MessageDigest sha=MessageDigest.getInstance("SHA-256");
    try(InputStream in=new DigestInputStream(c.getInputStream(),sha);OutputStream out=new FileOutputStream(temp)){
     int n;byte[] buf=new byte[65536];long last=0;
     while((n=in.read(buf))!=-1){
      checkStop();
      if((count+=n)>length)throw new IOException("文件过大");out.write(buf,0,n);
      if(count-last>1000000){last=count;status("下载资源包 · "+(count*100/length)+"%");}
     }
    }
    if(count!=length||!hex(sha.digest()).equalsIgnoreCase(pack.getString("sha256")))throw new IOException("资源包校验失败");
    try(FileInputStream in=new FileInputStream(temp)){install(in,pack);}
   }finally{if(c!=null)c.disconnect();if(temp!=null)temp.delete();}
 }
 private static String hex(byte[] raw){StringBuilder sb=new StringBuilder();for(byte b:raw)sb.append(Integer.toHexString(256+(b&255)).substring(1));return sb.toString();}
 private static String digest(InputStream stream)throws Exception{
  MessageDigest md=MessageDigest.getInstance("SHA-256");
  try(InputStream in=new DigestInputStream(stream,md)){byte[] b=new byte[65536];while(in.read(b)!=-1){}}
  return hex(md.digest());
 }
 private static void verify(String raw,String hash)throws Exception{
  if(!hash.equalsIgnoreCase(digest(new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)))))throw new IOException("卡文版本发生变化，请重新检查");
 }
 private static void checkTerms(String raw)throws Exception{
  JSONArray terms=new JSONArray(raw);
  if(terms.length()<1||terms.length()>2000)throw new IOException("术语数量异常");
  for(int i=0;i<terms.length();i++)for(String key:new String[]{"jp","zh","value","group"})terms.getJSONObject(i).getString(key);
 }
 private static void clean(File f){if(f.isDirectory()){File[] files=f.listFiles();if(files!=null)for(File child:files)clean(child);}f.delete();}
 private static void move(File from,File to)throws IOException{
  File parent=to.getParentFile();
  if(parent==null||(!parent.isDirectory()&&!parent.mkdirs())||!from.renameTo(to))throw new IOException("无法保存离线资源");
 }
 private String install(InputStream input,JSONObject pack)throws Exception{
  File stage=new File(root,"import-"+UUID.randomUUID());if(!stage.mkdir())throw new IOException("无法创建临时目录");
  File undo=new File(stage,"backup");List<String> changed=new ArrayList<>();Set<String> names=new HashSet<>();
  int images=0,count=0,shards=0,text=0;long total=0;
  boolean preserve=false;
  try{
   status("校验离线资源包…");
   try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input,65536))){
    byte[] buf=new byte[65536];ZipEntry entry;
    while((entry=zip.getNextEntry())!=null){
     checkStop();
     if(++count>110000)throw new IOException("资源包文件过多");
     String key=entry.getName();
     if(entry.isDirectory()&&key.matches("(catalog|images|indexes)/")&&entry.getSize()==0)continue;
     if(key.contains("..")||key.contains("\\")||key.startsWith("/"))throw new IOException("资源路径无效");
     if(key.equals("index.wsi")||key.equals("global.wsi"))key="indexes/global.wsi";
     if(key.matches("catalog/-?[0-9]{1,8}\\.json"))key="series-"+key.substring(8);
     boolean image=key.matches("images/"+Artwork.SAFE+"\\.webp"),index=key.matches("indexes/(-?[0-9]{1,8}|global)\\.wsi"),series=key.matches("series--?[0-9]{1,8}\\.json");
     boolean note=key.equals("manifest.json")||key.equals("README.txt")||key.equals("pack.json");
     if(!image&&!index&&!series&&!key.equals("catalog.json")&&!key.equals("terms.json")&&!note)throw new IOException("资源包包含未知文件");
     if(pack!=null&&!note){
      String kind=pack.getString("kind");int sid=pack.getInt("sid");
      boolean ok="base".equals(kind)&&key.equals("series-"+sid+".json")||
       "index".equals(kind)&&key.equals("indexes/"+sid+".wsi")||"images".equals(kind)&&image;
      if(!ok)throw new IOException("资源包内容和目录不一致");
     }
     if(!names.add(key))throw new IOException("重复的资源文件");
     long limit=image?Artwork.LIMIT:index?1100000000L:series?32000000:4000000;
     File file=new File(stage,key);file.getParentFile().mkdirs();
     try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
      long written=0;int n;
      while((n=zip.read(buf))!=-1){
       if((written+=n)>limit||(total+=n)>MAX)throw new IOException("解压数据过大");
       out.write(buf,0,n);
      }
      if(written==0&&!note)throw new IOException("空资源文件");
     }
     if(note)continue;
     if(index){
      try(GlobalIndex g=GlobalIndex.open(file)){
       g.verifyAll();
       if(pack!=null&&pack.has("refs")&&g.size()!=pack.getInt("refs"))throw new IOException("分片数量不符");
      }
      if(pack!=null&&pack.optString("indexSha256").length()==64&&!digest(new FileInputStream(file)).equalsIgnoreCase(pack.getString("indexSha256")))throw new IOException("分片校验失败");
      shards++;
     }else if(image){
      BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
      BitmapFactory.decodeFile(file.getAbsolutePath(),opt);
      if(opt.outWidth<60||opt.outHeight<60||opt.outWidth>4096||opt.outHeight>4096)throw new IOException("卡图尺寸无效");
      images++;
     }else{
      String raw=Endpoint.string(new FileInputStream(file),(int)limit);
      if(series){
       if(new JSONArray(raw).length()==0)continue;
       JSONArray rows=Library.validate(raw);text++;
       File current=new File(root,key);
       if(rows.getJSONObject(0).optBoolean("factsOnly",false)&&current.isFile()&&!isPublicIndex(current))
        throw new IOException("已保留本机完整资料，不用卡号索引覆盖");
       if(pack!=null&&pack.has("_series")){
        JSONObject metadata=pack.getJSONObject("_series");
        verify(raw,metadata.getString("hash"));
        if(rows.length()!=metadata.getInt("count"))throw new IOException("资源包卡文数量不符");
        JSONArray merged=new JSONArray(),old=catalog(a);
        for(int j=0;j<old.length();j++)if(old.getJSONObject(j).getInt("id")!=pack.getInt("sid"))merged.put(old.getJSONObject(j));
        merged.put(metadata);
        if(merged.length()>2000||merged.toString().getBytes(StandardCharsets.UTF_8).length>4000000)throw new IOException("本机目录过大");
        Library.atomic(new File(stage,"catalog.json"),merged.toString());changed.add("catalog.json");
       }
      }
      else if(key.equals("terms.json"))checkTerms(raw);
      else{JSONArray cat=new JSONArray(raw);if(cat.length()==0||cat.length()>2000)throw new IOException("目录不可用");
       for(int i=0;i<cat.length();i++){JSONObject s=cat.getJSONObject(i);s.getInt("id");s.getInt("count");s.getString("code");}}
     }
     changed.add(key);
     if(count%50==0)status("已核验 "+count+" 个资源文件");
    }
   }
   checkStop();
   if(pack!=null&&"images".equals(pack.getString("kind"))&&pack.has("images")&&images!=pack.getInt("images"))throw new IOException("卡图数量不符");
   if(changed.isEmpty())throw new IOException("没有可导入的数据");
   ArrayList<String> replaced=new ArrayList<>();
   try{
    for(String key:changed){
     File to=new File(root,key);if(to.isFile())move(to,new File(undo,key));
     replaced.add(key);move(new File(stage,key),to);
    }
   }catch(IOException error){
    for(String key:replaced){
     File old=new File(undo,key),to=new File(root,key);
     if(old.exists()){if(!old.renameTo(to))preserve=true;}else to.delete();
    }
    if(preserve)throw new IOException("安装失败，已保留还原资料");throw error;
   }
   if(pack==null&&images>0){
    SharedPreferences preferences=a.getPreferences(0);
    SharedPreferences.Editor editor=preferences.edit();
    for(String k:preferences.getAll().keySet())if(k.startsWith("installed:")&&k.endsWith("-images.zip"))editor.remove(k);
    editor.apply();
   }
   changedIndex|=shards>0;
   return "已导入 "+text+" 个系列、"+shards+" 份索引、"+images+" 张卡图";
  }finally{if(!preserve)clean(stage);}
 }
 private void finish(String note,boolean hasNewIndex)throws Exception{
  boolean use=hasNewIndex||a.global!=null;
  Library fresh=Library.load(a,a.lib.sid);
  JSONArray catalog=catalog(a);
  a.runOnUiThread(()->{
   end();if(a.isDestroyed())return;a.catalog=catalog;a.busy=false;a.activate(fresh);a.say(note);
   if(use)a.enableGlobal();else a.start();
  });
 }
}
