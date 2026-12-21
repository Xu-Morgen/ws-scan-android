package cn.m8.wsscan;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import java.util.zip.*;
import org.json.JSONException;

/** Local data only. The picker filename, extension and provider MIME type are not trusted. */
final class ResourceImport {
 private ResourceImport(){}

 static String install(MainActivity a,File file)throws Exception{
  try(InputStream in=new FileInputStream(file)){return install(a,in);}
 }

 // Peek at one local header, then replay it. A multi-GB image pack never needs a second copy.
 // Caller owns the stream; even a failed peek must release its inflater, not close the source.
 static String install(MainActivity a,InputStream input)throws Exception{
  OfflinePacks packs=a.packs;
  packs.checkStop();
  BufferedInputStream in=new BufferedInputStream(input,65536);
  in.mark(132*1024); // fixed header + 65535 bytes each for name and extra
  try{
   String first;
   try(ZipInputStream zip=new ZipInputStream(new FilterInputStream(in){@Override public void close(){}})){
    ZipEntry e=zip.getNextEntry();
    if(e==null)throw new IOException("请选择未解压的资源 ZIP 或 WS-AI 策略 ZIP");
    first=e.getName();
   }
   in.reset();
   if(OfflineAssistant.component(first)){
    packs.status("正在校验 AI 对战策略…");
    OfflineAssistant ai=OfflineAssistant.install(a,in);
    return "已导入 AI 对战策略 · "+ai.name;
   }
   if(first.endsWith(".zip")||first.endsWith(".apk")||first.equals("安装说明.txt")){
    packs.status("正在核验离线套件…");
    try(Kit kit=new Kit()){
     kit.read(a,in);
     return packs.install(null,null,kit);
    }
   }
   return packs.install(new Archive(in,packs),null);
  }catch(ZipException|EOFException|IllegalArgumentException invalid){
   throw new IOException("ZIP 格式错误、内容损坏或版本不支持，请重新选择完整资源包",invalid);
  }catch(JSONException|java.nio.charset.CharacterCodingException invalid){
   throw new IOException("资源数据格式不正确，请检查文件和应用版本",invalid);
  }
 }

 // ZipInputStream verifies local CRCs but silently accepts an archive cut off between
 // entries. Keep only the largest possible end record and check it before committing.
 static final class Archive extends FilterInputStream {
  private final OfflinePacks packs;
  private final byte[] tail=new byte[22+65535];
  private long bytes;
  Archive(InputStream in,OfflinePacks packs){super(in);this.packs=packs;}
  @Override public void close(){} // picker owns the stream
  @Override public int read(byte[] b,int off,int len)throws IOException{
   packs.checkStop();
   int n=in.read(b,off,len);if(n<=0)return n;
   if(bytes+n>OfflinePacks.MAX+64L*1024*1024)throw new IOException("资源 ZIP 过大");
   int kept=Math.min(n,tail.length),at=(int)((bytes+n-kept)%tail.length),head=Math.min(kept,tail.length-at);
   System.arraycopy(b,off+n-kept,tail,at,head);
   System.arraycopy(b,off+n-kept+head,tail,0,kept-head);
   bytes+=n;return n;
  }
  @Override public int read()throws IOException{
   byte[] one=new byte[1];return read(one,0,1)<0?-1:one[0]&255;
  }
  void finish(int count)throws IOException{
   byte[] buf=new byte[65536];
   while(read(buf,0,buf.length)!=-1){} // include central directory, even if the reader prefetched part of it
   int len=(int)Math.min(bytes,tail.length),at=(int)((bytes-len)%tail.length);
   byte[] end=new byte[len];int head=Math.min(len,tail.length-at);
   System.arraycopy(tail,at,end,0,head);System.arraycopy(tail,0,end,head,len-head);
   checkEnd(end,bytes,count);
  }
 }
 static void checkEnd(byte[] end,long length,int count)throws IOException{
  ByteBuffer b=ByteBuffer.wrap(end).order(ByteOrder.LITTLE_ENDIAN);
  for(int i=end.length-22;i>=Math.max(0,end.length-22-65535);i--){
   if(b.getInt(i)!=0x06054b50||i+22+(b.getShort(i+20)&65535)!=end.length)continue;
   int entries=b.getShort(i+10)&65535;
   if(b.getInt(i+4)!=0||entries!=Math.min(count,65535)||(b.getShort(i+8)&65535)!=entries)continue;
   long size=b.getInt(i+12)&0xffffffffL,offset=b.getInt(i+16)&0xffffffffL;
   if(size>=46L*count&&offset+size<=length-end.length+i||offset==0xffffffffL)return; // ZIP64 offset
  }
  throw new IOException("ZIP 不完整或文件数量不符，请重新选择完整资源包");
 }

 // Legacy RZ-offline-kit has no manifest. Pin the four original data ZIPs, not the
 // wrapper: changing/removing instructions or an APK must never cause it to run.
 static final class Kit implements AutoCloseable {
  private static final String[] NAMES={"RZ-base-72.zip","RZ-index-72.zip","ws-effects-72.zip","RZ-Emilia-AI.zip"};
  private static final String[] HASH={
   "f55b2704e62fb0353a7a9ac0a768b4d53342a7085a0ee85f7e635c388a7603a9",
   "a78800767f84f4530cd3574cd81bc2319dedabed6a34233e67058db029a4a8de",
   "04f837a55ab53d169b5234af4d2958d0657c93a162c742d2f4dd1807a582b546",
   "573b3fdc9bed487366cdde70153a79f83692575626a45c024c0e07276d854716"
  };
  private static final int[] LIMIT={1024*1024,16*1024*1024,2_000_000,OfflineAssistant.ZIP_KIB*1024};
  private final File[] data=new File[NAMES.length];
  private File outer;
  private Kit(){}
  private static long copy(MainActivity a,InputStream in,File dest,int limit)throws IOException{
   int total=0,n;byte[] buf=new byte[65536];
   try(OutputStream out=new FileOutputStream(dest)){
    while((n=in.read(buf))!=-1){
     a.packs.checkStop();
     if((total+=n)>limit)throw new IOException("套件或内层 ZIP 超限，请直接选择原版资源包");
     out.write(buf,0,n);
    }
   }
   return total;
  }
  private void read(MainActivity a,InputStream in)throws Exception{
   outer=File.createTempFile("kit-",".zip",a.getCacheDir());
   copy(a,in,outer,32*1024*1024);
   try(ZipFile zip=new ZipFile(outer)){
    if(zip.size()>16)throw new IOException("套件文件过多，请选择原版 RZ 离线套件");
    Set<String> seen=new HashSet<>();
    Enumeration<? extends ZipEntry> items=zip.entries();
    while(items.hasMoreElements()){
     ZipEntry e=items.nextElement();String name=e.getName();
     if(name.length()>255||name.contains("/")||name.contains("\\")||name.contains("..")||!seen.add(name))
      throw new IOException("套件路径无效或文件重复");
     int i=Arrays.asList(NAMES).indexOf(name);
     if(i<0){
      if(name.endsWith(".apk")||name.endsWith(".txt")||name.endsWith(".md"))continue;
      throw new IOException("不是支持的 RZ 离线套件，请选择单独的资源 ZIP");
     }
     if(e.getSize()<1||e.getSize()>LIMIT[i])throw new IOException("套件组件大小无效："+name);
     data[i]=File.createTempFile("part-",".zip",a.getCacheDir());
     CRC32 crc=new CRC32();
     try(InputStream src=new CheckedInputStream(zip.getInputStream(e),crc)){
      if(copy(a,src,data[i],LIMIT[i])!=e.getSize()||crc.getValue()!=e.getCrc()
        ||!HASH[i].equals(OfflinePacks.digest(new FileInputStream(data[i]))))
       throw new IOException("离线套件组件校验失败："+name+"，请使用原版套件或单独导入");
     }
    }
    for(int i=0;i<data.length;i++)if(data[i]==null)throw new IOException("不是完整的 RZ 离线套件，缺少 "+NAMES[i]);
   }
  }
  InputStream open(int i)throws IOException{return new FileInputStream(data[i]);}
  int resources(){return data.length-1;}
  String stageAssistant(MainActivity a,File stage,List<String> changed)throws Exception{
   try(InputStream in=open(resources())){return OfflineAssistant.install(a,in,stage,changed).name;}
  }
  @Override public void close(){
   if(outer!=null)outer.delete();
   for(File file:data)if(file!=null)file.delete();
  }
 }
}
