package cn.m8.wsscan;

import android.app.AlertDialog;
import android.net.Uri;
import android.content.Context;
import android.system.*;
import java.nio.ByteBuffer;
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
 static final long MAX=6L*1024*1024*1024;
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
  try{return new JSONObject(a.getSharedPreferences("index-meta",0).getString(name,"{}")).optString("code",name);}
  catch(JSONException invalid){return name;}
 }
 void status(String message){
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
 void checkStop()throws IOException{
  if(pause||Thread.currentThread().isInterrupted())throw new InterruptedIOException("已暂停 · 重新检查可继续安装");
 }
 private void stopped(Exception error){
  if(a.isDestroyed())return;
  String text=prefix+Endpoint.message(error);
  try{finish(text,changedIndex,false);}
  catch(Exception reload){a.runOnUiThread(()->{end();a.fail(error);});}
 }
 void chooser(){
  if(a.lib==null||a.busy){a.say("请等待当前任务完成");return;}
  new ResourceCenter(a,this).home();
 }
 void external(Uri uri){
  if(uri==null){chooser();return;}
  if(a.busy||a.lib==null){a.say("请等待当前任务完成后再选择文件");return;}
  if(!"content".equals(uri.getScheme())){a.say("请从文件管理器选择本机 ZIP");return;}
  begin();progress.setTitle("识别并导入资源");
  a.net.execute(()->{
   try(InputStream in=a.getContentResolver().openInputStream(uri)){
    if(in==null)throw new IOException("文件不可用");
    String result=ResourceImport.install(a,in);
    finish(result,changedIndex);
   }catch(Exception e){stopped(e);}
  });
 }
 void check(int type,String repo){check(type,repo,null);}
 void beginCheck(String message){
  a.busy=true;prefix="";pause=false;a.info(message);
  progress=new AlertDialog.Builder(a).setTitle("检查资源").setMessage(message).setCancelable(false)
    .setNegativeButton("取消",null).show();
  progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{pause=true;v.setEnabled(false);progress.setMessage("取消中…");});
 }
 boolean endCheck(){
  if(a.isDestroyed()||a.isFinishing())return false;
  end();a.busy=false;a.summary();return !pause;
 }
 void checkFailed(Exception e){
  a.runOnUiThread(()->{if(endCheck())new AlertDialog.Builder(a).setTitle("无法获取安装包")
   .setMessage(Endpoint.message(e)).setNegativeButton("关闭",null).setPositiveButton("返回资源",(q,w)->chooser()).show();});
 }
 void check(int type,String repo,Set<String> selected){
  if(a.api.offline||a.busy||repo.isEmpty()&&ResourceCenter.endpoint(a).base.isEmpty())return;
  beginCheck("正在核对本机资源与"+(repo.isEmpty()?"译卡簿":" GitHub ")+"目录…");
  a.net.execute(()->{try{
   JSONObject manifest=new JSONObject(repo.isEmpty()?ResourceCenter.endpoint(a).request("sync",false,false):new GitHubRelease(repo,a.api.seconds).manifest());
   checkStop();
   if(!repo.isEmpty()&&manifest.optInt("version")!=1)throw new IOException("GitHub 资源目录版本不兼容");
   if(type>=InstallMenu.ALL)new InstallMenu(a,repo).read(manifest,type);
   else new ResourceCenter(a,this).catalog(manifest,type,selected);
  }catch(Exception e){checkFailed(e);}});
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
  }else return sameImages(s,p);
  return p.getString("sha256").equalsIgnoreCase(a.getPreferences(0).getString("installed:"+p.getString("name"),""));
 }
 // Receipts are app-private, never accepted as ZIP entries. An old installed:
 // flag or a matching number of files is not evidence of image membership.
 static String receipt(int sid){return "image-state-"+sid+".json";}
 private static JSONObject imageState(JSONObject pack,SortedSet<String> codes,ImageShard actual)throws JSONException{
  return new JSONObject().put("sha256",pack.getString("sha256")).put("bytes",pack.getLong("bytes"))
   .put("codes",new JSONArray(codes)).put("content",actual.sha256);
 }
 // Skip rereading gigabytes only for previously verified, unchanged files.
 // Include inode and change time: replacing a shared image invalidates every
 // affected receipt even if file length and modification time are preserved.
 private static String imageStamp(File dir,SortedSet<String> codes)throws Exception{
  if(android.os.Build.VERSION.SDK_INT<27)return null; // No nanosecond stat on API 26.
  MessageDigest md=MessageDigest.getInstance("SHA-256");
  ByteBuffer fields=ByteBuffer.allocate(7*8);
  for(String code:codes){
   if(!Artwork.valid(code))throw new IOException("卡图编号无效");
   StructStat s;
   try{s=Os.lstat(new File(dir,code+".webp").getPath());}
   catch(ErrnoException missing){throw new IOException("卡图缺失",missing);}
   if(!OsConstants.S_ISREG(s.st_mode)||s.st_size<1||s.st_size>Artwork.LIMIT)throw new IOException("卡图文件异常");
   md.update(code.getBytes(StandardCharsets.US_ASCII));md.update((byte)0);
   fields.clear();
   fields.putLong(s.st_dev).putLong(s.st_ino).putLong(s.st_size)
    .putLong(s.st_mtim.tv_sec).putLong(s.st_mtim.tv_nsec).putLong(s.st_ctim.tv_sec).putLong(s.st_ctim.tv_nsec);
   md.update(fields.array());
  }
  return hex(md.digest());
 }
 private boolean sameImages(JSONObject series,JSONObject pack)throws Exception{
  int sid=series.getInt("id"),count=pack.optInt("images");
  File dir=new File(root,"images"),state=new File(root,receipt(sid));
  if(count<1||count>12000||!dir.isDirectory())return false;
  String hash=pack.getString("sha256");
  long bytes=pack.getLong("bytes");
  SortedSet<String> codes=new TreeSet<>();
  JSONObject known=null;
  if(state.isFile())try{
   JSONObject saved=new JSONObject(Endpoint.string(new FileInputStream(state),4000000));
   if(hash.equalsIgnoreCase(saved.getString("sha256"))&&bytes==saved.getLong("bytes")
      &&saved.getString("content").matches("[0-9a-f]{64}")){
    JSONArray list=saved.getJSONArray("codes");
    if(list.length()==count){
     for(int i=0;i<count;i++)codes.add(list.getString(i));
     if(codes.size()==count)known=saved;
    }
   }
  }catch(IOException|JSONException invalid){/* Rebuild from the verified shelf below. */}

  String stamp;
  ImageShard actual;
  try{
   if(known==null){
    // sync.json v1 has no image file list. A matching base supplies candidates
    // only; the reconstructed ZIP must still match the source byte for byte.
    File shelf=Library.file(a,sid,".json");
    if(!shelf.isFile()||!digest(new FileInputStream(shelf)).equalsIgnoreCase(series.getString("hash")))return false;
    JSONArray cards=Library.validate(Endpoint.string(new FileInputStream(shelf),32000000));
    if(cards.length()!=series.getInt("count"))return false;
    codes.clear();
    for(int i=0;i<cards.length();i++){
     String code=Library.text(cards.getJSONObject(i),"img");
     if(Artwork.valid(code)&&new File(dir,code+".webp").isFile())codes.add(code);
    }
    if(codes.size()!=count)return false;
   }
   stamp=imageStamp(dir,codes);
   if(known!=null&&stamp!=null&&stamp.equals(known.optString("stamp")))return true;
   actual=ImageShard.read(dir,codes);
   if(known==null){
    if(actual.bytes!=bytes||!actual.sha256.equalsIgnoreCase(hash))return false;
   }else if(!actual.sha256.equals(known.getString("content")))return false;
  }catch(InterruptedIOException stop){throw stop;}
  catch(IOException|JSONException invalid){return false;}
  if(known==null||stamp!=null)Library.atomic(state,imageState(pack,codes,actual).put("stamp",stamp).toString());
  return true;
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
    SeriesPicker.remember(a,Collections.singletonList("series-"+sid+".json"),System.currentTimeMillis());
   }
   String termsHash=manifest.getString("termsHash");File terms=new File(root,"terms.json");
   if(!terms.isFile()||!digest(new FileInputStream(terms)).equalsIgnoreCase(termsHash)){
    String raw=a.api.request("terms",false,false);verify(raw,termsHash);checkTerms(raw);Library.atomic(terms,raw);
   }
   Library.atomic(new File(root,"catalog.json"),manifest.getJSONArray("series").toString());
   finish("已核对词典，更新 "+n+" 个系列",false);
 }
 void downloadAll(List<JSONObject> packs,String repo){
  if(a.api.offline||a.busy||packs.isEmpty()||repo.isEmpty()&&ResourceCenter.endpoint(a).base.isEmpty())return;
  begin();a.net.execute(()->{
   try{
    int done=0;
    GitHubRelease github=repo.isEmpty()?null:new GitHubRelease(repo,a.api.seconds);
    for(JSONObject pack:packs){
     checkStop();prefix=(done+1)+" / "+packs.size()+" · "+pack.getString("name")+" · ";
     status("正在下载…");download(pack,github);
     if(!"images".equals(pack.getString("kind")))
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
    String path=pack.getString("url");
    if(ResourceCenter.mirror(a)&&"effects".equals(pack.getString("kind")))path="packs/ws-effects-"+pack.getString("sha256")+".zip";
    c=github==null?ResourceCenter.endpoint(a).connect(path):github.asset(pack.getString("tag"),pack.getString("asset"),pack.getString("sha256"));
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
    checkStop();
    try(FileInputStream in=new FileInputStream(temp)){
     if("strategy".equals(pack.getString("kind")))OfflineAssistant.install(a,in);
     else install(in,pack);
    }
   }finally{if(c!=null)c.disconnect();if(temp!=null)temp.delete();}
 }
 private static String hex(byte[] raw){StringBuilder sb=new StringBuilder();for(byte b:raw)sb.append(Integer.toHexString(256+(b&255)).substring(1));return sb.toString();}
 static String digest(InputStream stream)throws Exception{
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
 String install(InputStream input,JSONObject pack)throws Exception{
  return install(input,pack,null);
 }
 String install(InputStream input,JSONObject pack,ResourceImport.Kit kit)throws Exception{
  File stage=new File(root,"import-"+UUID.randomUUID());if(!stage.mkdir())throw new IOException("无法创建临时目录");
  File undo=new File(stage,"backup");List<String> changed=new ArrayList<>();Set<String> names=new HashSet<>();
  int images=0,count=0,shards=0,text=0,effects=0;EffectPacks catalog=null;long total=0;
  boolean preserve=false;
  try{
   status("校验离线资源包…");
   // A verified legacy kit shares one stage and rollback set; the effects ZIP is last.
   for(int part=0;part<(kit==null?1:kit.resources());part++){
   try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(kit==null?input:kit.open(part),65536))){
    byte[] buf=new byte[65536];ZipEntry entry;
    while((entry=zip.getNextEntry())!=null){
     checkStop();
     if(++count>110000)throw new IOException("资源包文件过多");
     String key=entry.getName();
     if(entry.isDirectory()&&key.matches("(catalog|images|indexes)/")&&entry.getSize()==0&&zip.read()==-1)continue;
     if(key.contains("..")||key.contains("\\")||key.startsWith("/"))throw new IOException("资源路径无效");
     if(key.equals("index.wsi")||key.equals("global.wsi"))key="indexes/global.wsi";
     if(key.matches("catalog/-?[0-9]{1,8}\\.json"))key="series-"+key.substring(8);
     boolean image=key.matches("images/"+Artwork.SAFE+"\\.webp"),index=key.matches("indexes/(-?[0-9]{1,8}|global)\\.wsi"),series=key.matches("series--?[0-9]{1,8}\\.json");
     boolean effect=key.matches("effects/-?[1-9][0-9]{0,7}\\.json");
     if(effect){
      if(kit==null&&count!=effects+1)throw new IOException("效果 ZIP 不能混入其他资源");
      if(catalog==null)catalog=new EffectPacks(a);
     }else if(catalog!=null)throw new IOException("请单独导入效果包");
     boolean note=key.equals("manifest.json")||key.equals("README.txt")||key.equals("pack.json");
     if(!effect&&!image&&!index&&!series&&!key.equals("catalog.json")&&!key.equals("terms.json")&&!note)throw new IOException("资源包包含未知文件");
     if(pack!=null&&!note){
      String kind=pack.getString("kind");int sid=pack.getInt("sid");
      boolean ok="effects".equals(kind)&&effect&&(sid==0||key.equals(EffectPacks.key(sid)))||
       "base".equals(kind)&&key.equals("series-"+sid+".json")||
       "index".equals(kind)&&key.equals("indexes/"+sid+".wsi")||"images".equals(kind)&&image;
      if(!ok)throw new IOException("资源包内容和目录不一致");
     }
     if(!names.add(key))throw new IOException("重复的资源文件");
     long limit=effect?2000000:image?Artwork.LIMIT:index?1100000000L:series?32000000:4000000;
     File file=new File(stage,key);file.getParentFile().mkdirs();
     try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
      long written=0;int n;
      while((n=zip.read(buf))!=-1){
       checkStop();
       if((written+=n)>limit||(total+=n)>MAX)throw new IOException("解压数据过大");
       out.write(buf,0,n);
      }
      if(written==0&&!note)throw new IOException("空资源文件");
     }
     if(note)continue;
     if(effect){
      int sid=Integer.parseInt(key.substring(8,key.length()-5));
      catalog.check(sid,file);effects++;
     }else if(index){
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
   }
   if(input instanceof ResourceImport.Archive)((ResourceImport.Archive)input).finish(count);
   String strategy=null;
   if(kit!=null){
    if(text!=1||shards!=1||effects!=1||count!=3)throw new IOException("RZ 离线套件数据不完整");
    strategy=kit.stageAssistant(a,stage,changed);
   }
   checkStop();
   if(pack!=null&&"images".equals(pack.getString("kind"))){
    if(images!=pack.getInt("images"))throw new IOException("卡图数量不符");
    // download() checked ZIP size and digest. Commit exact membership with
    // the images so custom ZIP layouts also work without an installed base.
    SortedSet<String> codes=new TreeSet<>();
    for(String path:changed)codes.add(path.substring("images/".length(),path.length()-".webp".length()));
    String key=receipt(pack.getInt("sid"));
    ImageShard actual=ImageShard.read(new File(stage,"images"),codes);
    Library.atomic(new File(stage,key),imageState(pack,codes,actual).toString());
    changed.add(key);
    checkStop();
   }
   if(effects>0&&effects!=1&&effects!=catalog.entries.size())throw new IOException("全量效果包不完整，请重新下载");
   if(pack!=null&&"effects".equals(pack.getString("kind"))&&(effects==0||effects!=(pack.getInt("sid")==0?catalog.entries.size():1)))
    throw new IOException("效果包数量不符");
   if(changed.isEmpty())throw new IOException("没有可导入的数据");
   ArrayList<String> replaced=new ArrayList<>();
   try{
    for(String key:changed){
     File to=new File(root,key);
     if(to.exists()&&!to.isFile())throw new IOException("无法保存离线资源，目标路径异常");
     if(to.isFile())move(to,new File(undo,key));
     replaced.add(key);move(new File(stage,key),to);
    }
   }catch(IOException error){
    for(String key:replaced){
     File old=new File(undo,key),to=new File(root,key);
     if(old.exists()){
      if(!old.renameTo(to)&&!(to.isFile()&&to.delete()&&old.renameTo(to)))preserve=true;
     }else if(to.isFile()&&!to.delete())preserve=true;
    }
    if(preserve)throw new IOException("安装失败，已保留还原资料");throw error;
   }
   a.runOnUiThread(()->{if(!a.isDestroyed())a.updates.installed(pack==null?null:pack.optString("name"));});
   SeriesPicker.remember(a,changed,System.currentTimeMillis());
   if(pack!=null&&pack.has("_indexMeta"))a.getSharedPreferences("index-meta",0).edit()
    .putString(pack.optString("sid"),pack.optString("_indexMeta")).apply();
   changedIndex|=shards>0;
   if(kit!=null)return "已导入 RZ #72 卡文、识别特征、卡效果和 AI 策略 · "+strategy;
   if(effects>0)return "已安装 "+effects+" 个系列效果包";
   return "已导入 "+text+" 个系列、"+shards+" 份索引、"+images+" 张卡图";
  }finally{if(!preserve)clean(stage);}
 }
 private void finish(String note,boolean hasNewIndex)throws Exception{finish(note,hasNewIndex,true);}
 private void finish(String note,boolean hasNewIndex,boolean success)throws Exception{
  boolean use=hasNewIndex||a.global!=null;
  Library fresh=Library.load(a,a.lib.sid);
  JSONArray catalog=catalog(a);
  a.runOnUiThread(()->{
   end();if(a.isDestroyed()||a.isFinishing())return;a.catalog=catalog;a.busy=false;a.activate(fresh);
   if(use)a.restoreScope();else a.start();
   AlertDialog.Builder result=new AlertDialog.Builder(a).setTitle(success?"资源已安装":pause?"已暂停":"安装未完成")
    .setMessage(note+(success||prefix.isEmpty()?"":"\n已完成的分片会保留，重新检查即可继续。"))
    .setPositiveButton("完成",null).setNegativeButton("资源中心",(q,w)->chooser());
   if(!success&&prefix.isEmpty()&&!pause)result.setNeutralButton("重新选择",(q,w)->ResourceCenter.pick(a,(AlertDialog)q));
   result.show();
  });
 }
}
