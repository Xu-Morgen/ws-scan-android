package cn.m8.wsscan;
import android.content.Context;
import android.graphics.Bitmap;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Library{
 static final int CPK=175;
 final int sid;
 final String name;
 final LinkedHashMap<String,JSONObject> cards=new LinkedHashMap<>();
 final Vision engine; // null for text-only shelves and the empty first-run state
 CardLinks links;
 static CardLinks index(Collection<JSONObject> rows){
  CardLinks index=new CardLinks();
  for(JSONObject c:rows)index.add(text(c,"id"),text(c,"title"),text(c,"name"),text(c,"tw"));
  for(JSONObject c:rows)index.index(text(c,"id"),text(c,"jp"));
  return index;
 }
 static Library reference(Context ctx,int sid)throws Exception{return new Library(sid,rows(ctx,sid),null);}
 private Library(){
  sid=Integer.MIN_VALUE;name="未安装";engine=null;links=new CardLinks();
 }
 static boolean hasStarter(Context ctx){
  try(InputStream ignored=ctx.getAssets().open("cpk.bin")){return true;}
  catch(IOException absent){return false;}
 }
 // A repository manifest is not an installed catalog. A standalone series ZIP may
 // contain nothing but catalog/<id>.json, so its shelf must also be discoverable.
 static JSONArray installedCatalog(Context ctx)throws Exception{
  File dir=ctx.getFilesDir();
  Set<Integer> available=new TreeSet<>();
  String[] bundled=null;
  try{bundled=ctx.getAssets().list("catalog");}catch(IOException absent){/* No bundled resources. */}
  if(bundled!=null)for(String f:bundled)if(f.matches("-?[0-9]{1,8}\\.json"))
   available.add(Integer.parseInt(f.substring(0,f.length()-5)));
  String[] local=dir.list();
  if(local!=null)for(String f:local)if(f.matches("series--?[0-9]{1,8}\\.json"))
   available.add(Integer.parseInt(f.substring(7,f.length()-5)));
  JSONArray result=new JSONArray();
  if(available.isEmpty())return result;
  for(boolean disk:new boolean[]{true,false}){
   try{
    InputStream in=disk?new FileInputStream(new File(dir,"catalog.json")):ctx.getAssets().open("catalog.json");
    JSONArray catalog=new JSONArray(Endpoint.string(in,4000000));
    for(int i=0;i<catalog.length();i++){
     JSONObject s=catalog.optJSONObject(i);
     if(s!=null&&s.optInt("count")>0&&available.remove(s.optInt("id",Integer.MIN_VALUE)))result.put(s);
    }
   }catch(Exception absent){/* Optional when installing individual resource packs. */}
   if(available.isEmpty())return result;
  }
  // Only parse missing metadata once per file version; a full set can be large.
  android.content.SharedPreferences meta=ctx.getSharedPreferences("shelves",Context.MODE_PRIVATE);
  for(int id:available)try{
   File f=file(ctx,id,".json");
   String key="s"+id,version=f.length()+":"+f.lastModified();
   JSONObject row=new JSONObject(meta.getString(key,"{}"));
   if(!version.equals(row.optString("version"))){
    JSONArray cards=rows(ctx,id);
    JSONObject first=cards.getJSONObject(0);
    row=new JSONObject().put("code",first.getString("id").split("/",2)[0])
     .put("id",id).put("name",text(first,"pack")).put("count",cards.length()).put("version",version);
    meta.edit().putString(key,row.toString()).apply();
   }
   result.put(row);
  }catch(Exception invalid){/* One bad shelf must not prevent opening the others. */}
  return result;
 }
 static JSONArray rows(Context ctx,int sid)throws Exception{
  // A text-only cache must never replace the active camera's visual index.
  File json=file(ctx,sid,".json");
  if(json.isFile())try{return validate(Endpoint.string(new FileInputStream(json),32000000));}
   catch(Exception ignored){/* Retry the read-only bundled snapshot. */}
  return validate(Endpoint.string(ctx.getAssets().open("catalog/"+sid+".json"),32000000));
 }
 static File file(Context c,int s,String suffix){return new File(c.getFilesDir(),"series-"+s+suffix);}
 static void atomic(File to,String data)throws IOException{
  File tmp=new File(to.getPath()+".tmp");
  try(FileOutputStream stream=new FileOutputStream(tmp)){stream.write(data.getBytes(StandardCharsets.UTF_8));}
  if(!tmp.renameTo(to))throw new IOException("保存失败");
 }
 static Library load(Context ctx,int sid)throws Exception{
  if(file(ctx,sid,".bin").isFile()||sid==CPK&&hasStarter(ctx)){
   try{return legacy(ctx,sid);}catch(Exception unavailable){/* Try other local data. */}
  }
  if(sid!=CPK&&hasStarter(ctx)){
   try{return legacy(ctx,CPK);}catch(Exception unavailable){/* Allow a text-only fallback. */}
  }
  if(file(ctx,sid,".json").isFile())try{return reference(ctx,sid);}catch(Exception ignored){}
  JSONArray installed=installedCatalog(ctx);
  for(int i=0;i<installed.length();i++){
   int other=installed.getJSONObject(i).getInt("id");
   if(other!=sid)try{return reference(ctx,other);}catch(Exception ignored){}
  }
  return new Library();
 }
 private static Library legacy(Context ctx,int sid)throws Exception{
  File json=file(ctx,sid,".json"),bin=file(ctx,sid,".bin");
  if(sid!=CPK&&(!json.isFile()||!bin.isFile()))throw new IOException("系列文件不完整，请重新添加");
  try{
   InputStream data=json.isFile()?new FileInputStream(json):ctx.getAssets().open("cpk.json");
   JSONArray rows=validate(Endpoint.string(data,32000000));
   try(InputStream stream=bin.isFile()?new FileInputStream(bin):ctx.getAssets().open("cpk.bin")){
    return new Library(sid,rows,new Vision(stream));
   }
  }catch(Exception e){
   if(sid!=CPK)throw new IOException("系列缓存无效，请重新添加");
   try(InputStream stream=ctx.getAssets().open("cpk.bin")){
    return new Library(CPK,validate(Endpoint.string(ctx.getAssets().open("cpk.json"),32000000)),new Vision(stream));
   }
  }
 }
 static JSONArray validate(String payload)throws Exception{
  JSONArray rows=new JSONArray(payload);
  if(rows.length()==0||rows.length()>12000)throw new IOException("卡片数量不在可用范围内");
  for(int i=0;i<rows.length();i++){
   JSONObject c=rows.getJSONObject(i);
   if(text(c,"id").isEmpty()||text(c,"title").isEmpty()||!c.has("jp")||!c.has("img"))throw new IOException("卡片字段不完整");
  }
  return rows;
 }
 Library(int s,JSONArray rows,Vision vision)throws Exception{
  sid=s;engine=vision;for(int i=0;i<rows.length();i++){JSONObject c=rows.getJSONObject(i);cards.put(c.getString("id"),c);}
  if(engine!=null){
   int matched=0;for(Vision.Ref ref:engine.refs)if(cards.containsKey(ref.id))matched++;
   if(matched==0)throw new IOException("卡图与系列不匹配");
  }
  links=index(cards.values());
  name=rows.getJSONObject(0).getString("id").split("/",2)[0];
 }
 static String text(JSONObject c,String field){return c.isNull(field)?"":c.optString(field,"").trim();}
 static String display(JSONObject c){String z=text(c,"name");if(z.isEmpty())z=text(c,"tw");return z.isEmpty()?text(c,"title"):z;}
 static String secondary(JSONObject c){
  String jp=text(c,"title");
  return jp.replaceAll("[\\s　]+","").equals(display(c).replaceAll("[\\s　]+",""))?"":jp;
 }
 static Vision.Img gray(Bitmap b){
  int w=b.getWidth(),h=b.getHeight();byte[] data=new byte[w*h];int[] line=new int[w];
  for(int j=0,k=0;j<h;j++){b.getPixels(line,0,w,0,j,w,1);for(int px:line)data[k++]=(byte)((77*((px>>16)&255)+150*((px>>8)&255)+29*(px&255))>>8);}
  return new Vision.Img(w,h,data);
 }
}
