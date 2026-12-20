package cn.m8.wsscan;

import java.io.*;
import java.util.*;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;

/**
 * WSI2: big-endian header (magic, count, directory offset as long, directory CRC32),
 * random-access Vision records, then directory entries (sid, modified UTF card ID,
 * record length, record CRC32, signature count byte, up to 40 long signatures).
 * No image or network access. Open files are immutable snapshots; install by rename.
 */
public final class GlobalIndex implements Closeable {
 private static final int MAGIC=0x57534932, MAX_CARDS=100000, MAX_KEYS=40;
 // Keep secondary artwork candidates alive for geometric verification when multiple
 // cards overlap. The cache fits two complete shortlists without scaling with the library.
 private static final int DIRECT=240, SHORTLIST=128, CACHE=256;
 private static final class Entry {
  RandomAccessFile file;long offset;int length,crc,sid,index,count;String id;
 }
 private final ArrayList<RandomAccessFile> files=new ArrayList<>();
 private final ArrayList<Entry> entries=new ArrayList<>();
 private final HashMap<String,Entry> ids=new HashMap<>();
 private final LinkedHashMap<Integer,Vision.Ref> cache=new LinkedHashMap<Integer,Vision.Ref>(256,.75f,true){
  @Override protected boolean removeEldestEntry(Map.Entry<Integer,Vision.Ref> eldest){return size()>CACHE;}
 };
 private int keys;
 private long[] signatures;
 private int[] heads,links,votes,lastQuery,best,touched;
 private int ntouched;
 private Vision direct;
 private boolean closed;
 private GlobalIndex(){}
 public static GlobalIndex open(File file)throws IOException{return open(Collections.singletonList(file));}
 /** Duplicate IDs are resolved in favour of the last shard. */
 public static GlobalIndex open(List<File> paths)throws IOException{
  return open(paths,false);
 }
 static GlobalIndex open(List<File> paths,boolean forceShortlist)throws IOException{
  if(paths==null||paths.isEmpty()||paths.size()>256)throw new IOException("识别包数量无效");
  GlobalIndex g=new GlobalIndex();
  try{
   int count=0;
   for(File file:paths){
    RandomAccessFile f=new RandomAccessFile(file,"r");g.files.add(f);
    if(f.readInt()!=MAGIC)throw new IOException("不是 WSI2 离线识别包");
    int n=f.readInt();long pos=f.readLong();
    if(n<1||n>MAX_CARDS||n>2*MAX_CARDS-count||pos<20L+3027L*n||pos>20L+9600L*n||
      f.length()-pos<16L*n||f.length()-pos>900L*n)throw new IOException("识别包长度无效");
    count+=n;
   }
   // Keep the persistent lookup below half the configured heap. freeMemory()
   // can fluctuate wildly between camera frames before GC reclaims scratch.
   count=Math.min(count,MAX_CARDS);
   Runtime rt=Runtime.getRuntime();
   long spare=rt.maxMemory()/2-220L*count;
   g.keys=(int)Math.min(MAX_KEYS,spare/(24L*count));
   if(g.keys<10)throw new IOException("内存不足，请减少同时启用的系列");
   g.signatures=new long[count*g.keys];
   for(RandomAccessFile f:g.files)g.directory(f);
   if(!forceShortlist&&g.size()<=DIRECT){
    Vision.Ref[] refs=new Vision.Ref[g.size()];
    for(int i=0;i<refs.length;i++)refs[i]=g.load(i);
    g.direct=new Vision(refs);g.cache.clear();g.signatures=null;
   }else g.index();
   return g;
  }catch(IOException|RuntimeException|Error x){
   try{g.close();}catch(IOException ignored){}throw x;
  }
 }
 private void directory(RandomAccessFile f)throws IOException{
  f.seek(4);int n=f.readInt();long end=f.readLong();int expected=f.readInt();f.seek(end);
  // Stream the directory rather than keeping one extra full copy in the Android heap.
  InputStream source=new InputStream(){
   @Override public int read()throws IOException{return f.read();}
   @Override public int read(byte[] b,int off,int len)throws IOException{return f.read(b,off,len);}
  };
  CRC32 checksum=new CRC32();
  DataInputStream d=new DataInputStream(new CheckedInputStream(new BufferedInputStream(source,65536),checksum));
  long offset=20;
  for(int i=0;i<n;i++){
   int sid=d.readInt();String id=d.readUTF();int len=d.readInt(),crc=d.readInt(),nkeys=d.readUnsignedByte();
   if(id.isEmpty()||id.length()>180||id.indexOf('\0')>=0||nkeys<6||nkeys>MAX_KEYS||
      len<3027||len>9600||offset+len>end)throw new IOException("识别包目录损坏");
   Entry e=ids.get(id);
   if(e==null){
    if(entries.size()>=MAX_CARDS)throw new IOException("识别包卡号过多");
    e=new Entry();e.index=entries.size();e.id=id;entries.add(e);ids.put(id,e);
   }
   e.file=f;e.offset=offset;e.length=len;e.crc=crc;e.sid=sid;e.count=Math.min(nkeys,keys);
   for(int j=0;j<nkeys;j++){
    long key=d.readLong();if(j<keys)signatures[e.index*keys+j]=key;
   }
   offset+=len;
  }
  if(offset!=end||d.read()!=-1||(int)checksum.getValue()!=expected)throw new IOException("识别包目录校验失败");
 }
 public int size(){return entries.size();}
 public int sid(String cardId){Entry e=ids.get(cardId);return e==null?Integer.MIN_VALUE:e.sid;}
 private Vision.Ref load(int index)throws IOException{
  Vision.Ref ref=cache.get(index);if(ref!=null)return ref;
  Entry e=entries.get(index);e.file.seek(e.offset);byte[] raw=new byte[e.length];e.file.readFully(raw);
  CRC32 crc=new CRC32();crc.update(raw);
  if((int)crc.getValue()!=e.crc)throw new IOException("卡图特征校验失败："+e.id);
  DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
  ref=Vision.readRef(in);
  if(in.available()!=0||!e.id.equals(ref.id)||ref.pts.length<e.count)throw new IOException("卡图特征不匹配");
  cache.put(index,ref);return ref;
 }
 /** Optional, blocking validation for an import worker; not needed on every launch. */
 public synchronized void verifyAll()throws IOException{
  ensureOpen();if(direct!=null)return;
  // Importing a large pack should not construct millions of unused point objects.
  byte[] raw=new byte[9600];CRC32 crc=new CRC32();
  for(Entry e:entries){
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("已中止导入");
   e.file.seek(e.offset);e.file.readFully(raw,0,e.length);crc.reset();crc.update(raw,0,e.length);
   if((int)crc.getValue()!=e.crc)throw new IOException("卡图特征校验失败："+e.id);
   DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw,0,e.length));
   String id=in.readUTF();in.readBoolean();int count=in.readInt();
   if(!e.id.equals(id)||count<e.count||count>135||in.available()!=count*44+3020)
    throw new IOException("卡图特征记录损坏："+e.id);
  }
 }
 private void index(){
  heads=new int[4*65536];links=new int[size()*keys*4];
  for(Entry e:entries)for(int j=0;j<e.count;j++){
   int p=e.index*keys+j;long sig=signatures[p];
   for(int t=0;t<4;t++){
    int bucket=(t<<16)|((int)(sig>>>(t*16))&65535);
    links[p*4+t]=heads[bucket];heads[bucket]=p+1;
   }
  }
  votes=new int[size()];lastQuery=new int[size()];best=new int[size()];touched=new int[size()];
 }
 private void probe(long sig,int t,int bucket,int query){
  // Bound work for very common artwork/text patterns, which carry little evidence.
  int remain=192;
  for(int p=heads[bucket]-1;p>=0&&remain-->0;p=links[p*4+t]-1){
   int distance=Long.bitCount(sig^signatures[p]);if(distance>12)continue;
   int idx=p/keys;
   if(lastQuery[idx]!=query){lastQuery[idx]=query;touched[ntouched++]=idx;best[idx]=distance;}
   else best[idx]=Math.min(best[idx],distance);
  }
 }
 private Vision shortlist(ArrayList<Vision.Pt> q)throws IOException{
  Arrays.fill(votes,0);Arrays.fill(lastQuery,0);int query=0;
  for(Vision.Pt pt:q){
   ++query;long sig=pt.a;ntouched=0;
   for(int t=0;t<4;t++){
    int bucket=(t<<16)|((int)(sig>>>(t*16))&65535);
    probe(sig,t,bucket,query);
    // Small databases can afford more probes; large ones must avoid main-memory thrashing.
    int flips=size()<5000?16:size()<24000?6:2;
    for(int b=0;b<flips;b++)probe(sig,t,bucket^(1<<((query+b*7)&15)),query);
   }
   // Do not let repeated frame decorations or identical rule text swamp the picture.
   int min=13;
   for(int i=0;i<ntouched;i++)min=Math.min(min,best[touched[i]]);
   int near=0;
   for(int i=0;i<ntouched;i++)if(best[touched[i]]<=min+2)near++;
   for(int i=0;i<ntouched;i++){
    int idx=touched[i],d=best[idx];
    if(d<=min+2)votes[idx]+=((15-d)*(15-d)*128)/(near*(1+d-min));
   }
  }
  int[] winners=new int[Math.min(size(),SHORTLIST)];int n=0;
  for(int i=0;i<votes.length;i++){
   int score=votes[i];if(score==0||n==winners.length&&score<=votes[winners[n-1]])continue;
   int j=Math.min(n,winners.length-1);
   while(j>0&&score>votes[winners[j-1]]){winners[j]=winners[j-1];--j;}
   winners[j]=i;if(n<winners.length)n++;
  }
  if(n==0)return null;
  Vision.Ref[] refs=new Vision.Ref[n];
  for(int i=0;i<n;i++)refs[i]=load(winners[i]);
  return new Vision(refs);
 }
 public synchronized List<Vision.Hit> scan(Vision.Img img)throws IOException{
  ensureOpen();if(direct!=null)return direct.scan(img);
  ArrayList<Vision.Pt> qs=Vision.query(img);
  if(qs.size()<10)return Collections.emptyList();
  Vision engine=shortlist(qs);
  if(engine==null)return Collections.emptyList();
  return engine.scan(img,qs);
 }
 private void ensureOpen()throws IOException{if(closed)throw new IOException("识别包已关闭");}
 @Override public synchronized void close()throws IOException{
  if(closed)return;
  closed=true;direct=null;signatures=null;heads=links=votes=lastQuery=best=touched=null;cache.clear();
  IOException problem=null;
  for(RandomAccessFile f:files)try{f.close();}catch(IOException ex){problem=ex;}
  files.clear();if(problem!=null)throw problem;
 }
}
