package cn.m8.wsscan;
import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Only fetch public card references from the configured card service. */
final class Artwork {
 static final int LIMIT=3*1024*1024;
 static final long CACHE_MAX=256L*1024*1024;
 static final String SAFE="[A-Za-z0-9%_.!~*'()+-]{1,190}";
 static boolean valid(String code){return code.matches(SAFE)&&!code.contains("..");}
 static Bitmap decode(byte[] raw)throws IOException{
  BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
  BitmapFactory.decodeByteArray(raw,0,raw.length,opt);
  if(opt.outWidth<60||opt.outHeight<60||opt.outWidth>4096||opt.outHeight>4096)throw new IOException("卡图尺寸无效");
  opt.inJustDecodeBounds=false;opt.inSampleSize=1;
  while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>1200)opt.inSampleSize*=2;
  Bitmap bmp=BitmapFactory.decodeByteArray(raw,0,raw.length,opt);
  if(bmp==null)throw new IOException("卡图不可用");return bmp;
 }
 static byte[] bytes(InputStream in)throws IOException{
  try(InputStream is=in;ByteArrayOutputStream buf=new ByteArrayOutputStream()){
   int n;byte[] chunk=new byte[16384];
   while((n=is.read(chunk))!=-1){if(buf.size()+n>LIMIT)throw new IOException("卡图过大");buf.write(chunk,0,n);}
   return buf.toByteArray();
  }
 }
 static Bitmap local(Context ctx,String code){
  if(!valid(code))return null;
  String path="images/"+code+".webp";
  File f=new File(ctx.getFilesDir(),path);
  if(f.isFile())try{return decode(bytes(new FileInputStream(f)));}catch(Exception ignored){}
  try{return decode(bytes(ctx.getAssets().open(path)));}catch(Exception ignored){}
  f=new File(ctx.getFilesDir(),"art-cache/"+code+".webp");
  if(f.isFile())try{Bitmap b=decode(bytes(new FileInputStream(f)));f.setLastModified(System.currentTimeMillis());return b;}catch(Exception ignored){}
  return null;
 }
 static byte[] fetch(Endpoint e,String code)throws Exception{
  if(!valid(code))throw new IOException("无效卡图编号");
  HttpURLConnection c=e.connect("image?img="+Endpoint.encode(code));
  try{
   c.setReadTimeout(Math.max(12000,e.seconds*1000));
   int status=c.getResponseCode();
   if(status!=200)throw new IOException("卡图服务 HTTP "+status);
   if(c.getContentType()==null||!c.getContentType().startsWith("image/"))throw new IOException("请检查卡图服务地址");
   return bytes(c.getInputStream());
  }finally{c.disconnect();}
 }
 static synchronized Bitmap get(Context ctx,Endpoint e,String code)throws Exception{
  if(!valid(code))throw new IOException("暂无卡图");
  Bitmap found=local(ctx,code);if(found!=null)return found;
  if(e.offline)throw new IOException("离线卡图未收录 · 可导入图片包或联网后重试");
  if(e.base.isEmpty())throw new IOException("请在资源页安装该系列离线卡图包");
  File dir=new File(ctx.getFilesDir(),"art-cache");dir.mkdirs();
  File dest=new File(dir,code+".webp"),tmp=new File(dir,code+".part");
  File retry=new File(dir,code+"."+Integer.toHexString(e.base.hashCode())+".miss");
  if(retry.isFile()&&retry.lastModified()>System.currentTimeMillis())throw new IOException("卡图暂缺 · 稍后重试");
  byte[] buf;Bitmap bm;
  try{buf=fetch(e,code);bm=decode(buf);}
  catch(Exception ex){
   String reason=Endpoint.message(ex);
   if(!reason.endsWith("401")&&!reason.endsWith("403")){
    try{retry.createNewFile();retry.setLastModified(System.currentTimeMillis()+(reason.endsWith("404")?TimeUnit.HOURS.toMillis(12):60000));}catch(IOException ignored){}
   }
   throw ex;
  }
  try{
   try(FileOutputStream out=new FileOutputStream(tmp)){out.write(buf);}
   if(tmp.renameTo(dest)){retry.delete();prune(dir);}
  }catch(IOException ignored){}finally{tmp.delete();}
  return bm;
 }
 private static int writes;
 private static void prune(File dir){
  if((writes++%16)!=0)return;
  File[] files=dir.listFiles();if(files==null)return;
  long size=0;for(File f:files){if(f.getName().endsWith(".miss")&&f.lastModified()<System.currentTimeMillis())f.delete();size+=f.length();}
  if(size<=CACHE_MAX)return;
  Arrays.sort(files,Comparator.comparingLong(File::lastModified));
  for(File f:files){
   if(!f.getName().endsWith(".webp"))continue;
   long bytes=f.length();if(f.delete())size-=bytes;
   if(size<CACHE_MAX*9/10)break;
  }
 }
}
