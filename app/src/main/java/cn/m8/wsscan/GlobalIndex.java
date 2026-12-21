package cn.m8.wsscan;

import java.io.*;
import java.nio.ByteBuffer;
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
 private static final int DIRECT=240, SHORTLIST=48, CACHE=2*SHORTLIST;
 private static final int TABLES=3, WIDTH=18, MASK=(1<<WIDTH)-1, BUCKETS=TABLES<<WIDTH;
 private static final int MAX_POINTS=80, MAX_BUCKET=384, MAX_DISTANCE=10, ANCHORS=8;
 private static final class Entry {
  RandomAccessFile file;long offset;int length,crc,sid,index,count,order;String id;
 }
 private final ArrayList<RandomAccessFile> files=new ArrayList<>();
 private final ArrayList<Entry> entries=new ArrayList<>();
 private final HashMap<String,Entry> ids=new HashMap<>();
 private final LinkedHashMap<Integer,Vision.Ref> cache=new LinkedHashMap<Integer,Vision.Ref>(CACHE,.75f,true){
  @Override protected boolean removeEldestEntry(Map.Entry<Integer,Vision.Ref> eldest){return size()>CACHE;}
 };
 private int keys,order;
 private long[] signatures;
 private int[] heads,links,positions,votes,lastQuery,best,touched,chosen,anchors;
 private float[] centerX,centerY;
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
   for(RandomAccessFile f:g.files)g.directory(f);
   if(!forceShortlist&&g.size()<=DIRECT){
    Vision.Ref[] refs=new Vision.Ref[g.size()];
    for(int i=0;i<refs.length;i++)refs[i]=g.load(i);
    g.direct=new Vision(refs);g.cache.clear();
   }else{
    // Budget after deduplication: directory and vote scratch per card, fixed
    // bucket offsets, then a long, packed pose and TABLES postings per point.
    long spare=Runtime.getRuntime().maxMemory()/2-4L*(BUCKETS+1)-360L*g.size();
    g.keys=(int)Math.min(MAX_POINTS,spare/((12L+4L*TABLES)*g.size()));
    if(g.keys<10)throw new IOException("内存不足，请减少同时启用的系列");
    // Last-shard wins can scatter replacements; restore sequential I/O order.
    g.entries.sort(Comparator.comparingInt(e->e.order));
    for(int i=0;i<g.size();i++)g.entries.get(i).index=i;
    g.index();
   }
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
   e.file=f;e.offset=offset;e.length=len;e.crc=crc;e.sid=sid;e.count=nkeys;e.order=order++;
   // Consume legacy signatures through the directory checksum; they lack pose.
   for(int j=0;j<nkeys;j++)d.readLong();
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
 /** Validate explicitly on import. When indexing, use the same checked record
  * buffer to build sketches, never an array of decoded Vision.Ref objects. */
 public synchronized void verifyAll()throws IOException{
  ensureOpen();if(direct==null)readRecords(false);
 }
 private void readRecords(boolean build)throws IOException{
  byte[] raw=new byte[256*1024];CRC32 crc=new CRC32();
  RandomAccessFile file=null;long start=0,end=0;
  ByteBuffer record=ByteBuffer.wrap(raw);
  for(Entry e:entries){
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("已中止导入");
   if(file!=e.file||e.offset<start||e.offset+e.length>end){
    file=e.file;start=e.offset;end=Math.min(file.length(),start+raw.length);
    if(end-start<e.length)throw new EOFException("卡图特征记录不完整");
    file.seek(start);file.readFully(raw,0,(int)(end-start));
   }
   int from=(int)(e.offset-start);
   crc.reset();crc.update(raw,from,e.length);
   if((int)crc.getValue()!=e.crc)throw new IOException("卡图特征校验失败："+e.id);
   DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw,from,e.length));
   String id=in.readUTF();in.readBoolean();int count=in.readInt();
   if(!e.id.equals(id)||count<e.count||count>135||in.available()!=count*44+3020)
    throw new IOException("卡图特征记录损坏："+e.id);
   if(build)addPoints(e,record,from+e.length-in.available(),count);
  }
 }

 // Vision rotates each patch so its brightness gradient points along X.
 // Comparisons parallel to that gradient have very predictable bits. Prefer
 // transverse pairs and distribute them across disjoint tables reproducibly.
 private static final int[] BITS=selectBits();
 private static int[] selectBits(){
  ArrayList<Integer> order=new ArrayList<>();
  for(int i=0;i<256;i++)order.add(i);
  order.sort(Comparator.comparingDouble(i->{
   int x=Vision.dx[0][2*i]-Vision.dx[0][2*i+1],y=Vision.dy[0][2*i]-Vision.dy[0][2*i+1];
   return (Math.abs(x)+1.)/(Math.abs(y)+1.);
  }));
  int[] bits=new int[64];
  Collections.shuffle(order.subList(0,bits.length),new Random(123));
  for(int j=0;j<bits.length;j++)bits[j]=order.get(j);
  return bits;
 }
 private static long sketch(long a,long b,long c,long d){
  long h=0;
  for(int i:BITS){
   long word=i<64?a:i<128?b:i<192?c:d;
   h=(h<<1)|((word>>>(i&63))&1);
  }
  return h;
 }
 private static int bucket(long sig,int t){
  return (t<<WIDTH)|((int)(sig>>>(t*WIDTH))&MASK);
 }
 private static int angle(float radians){return Math.round(radians*128/(float)Math.PI)&255;}
 private void addPoints(Entry e,ByteBuffer record,int offset,int count){
  // WSI2 point: x, y, orientation (three floats), four descriptor words.
  // Include the frame as well as artwork, but not the rule text at the bottom.
  int used=0;
  for(int j=0;j<count&&used<keys;j++){
   int o=offset+j*44;
   float x=record.getFloat(o),y=record.getFloat(o+4);
   if(!(x>=1&&x<Vision.W&&y>=1&&y<256))continue;
   int p=e.index*keys+used++;
   positions[p]=(angle(record.getFloat(o+8))<<16)|((int)y<<8)|(int)x;
   long sig=signatures[p]=sketch(record.getLong(o+12),record.getLong(o+20),
                                 record.getLong(o+28),record.getLong(o+36));
   for(int t=0;t<TABLES;t++)heads[bucket(sig,t)]++;
  }
 }
 private void index()throws IOException{
  int n=size()*keys;
  heads=new int[BUCKETS+1];links=new int[n*TABLES];
  signatures=new long[n];positions=new int[n];
  readRecords(true);
  // Counting sort: adjacent offsets give both the full length and range.
  int sum=0;
  for(int i=0;i<heads.length;i++){sum+=heads[i];heads[i]=sum;}
  for(int p=0;p<n;p++)if(positions[p]!=0){
   for(int t=0;t<TABLES;t++)links[--heads[bucket(signatures[p],t)]]=p;
  }
  votes=new int[size()];lastQuery=new int[size()];best=new int[size()];touched=new int[size()];
  chosen=new int[size()];anchors=new int[size()*ANCHORS];
  centerX=new float[anchors.length];centerY=new float[anchors.length];
 }
 private void probe(long sig,int bucket,int query){
  // Skip a common bucket as a whole, rather than favouring the last shards.
  int end=heads[bucket+1];if(end-heads[bucket]>MAX_BUCKET)return;
  for(int i=heads[bucket];i<end;i++){
   int p=links[i],distance=Long.bitCount(sig^signatures[p]);
   if(distance>MAX_DISTANCE)continue;
   int idx=p/keys;
   if(lastQuery[idx]!=query){lastQuery[idx]=query;touched[ntouched++]=idx;}
   else if(distance>=best[idx])continue;
   best[idx]=distance;chosen[idx]=p;
  }
 }
 private void vote(int idx,Vision.Pt pt){
  // Each correspondence predicts the card centre in this query pyramid level.
  // Keep a bounded set of strong anchors per card. Independent points agreeing
  // on both centre and rotation outweigh isolated matches on shared borders.
  int p=chosen[idx],xy=positions[p],rotation=(angle(pt.angle)-(xy>>>16))&255;
  int x=(xy&255)-Vision.W/2,y=((xy>>>8)&255)-Vision.H/2;
  double a=rotation*Math.PI/128,c=Math.cos(a),s=Math.sin(a);
  float cx=(float)(pt.x/pt.s-c*x+s*y),cy=(float)(pt.y/pt.s-s*x-c*y);
  int weight=MAX_DISTANCE+3-best[idx],score=weight*weight,slot=p%keys;
  int start=idx*ANCHORS,low=start;
  for(int j=start;j<start+ANCHORS;j++){
   int r=anchors[j];
   if(r==0){low=j;break;}
   if((r&255)==slot)return; // same reference point cannot corroborate itself
   if((r>>>16)<(anchors[low]>>>16))low=j;
   float dx=cx-centerX[j],dy=cy-centerY[j];
   // Signed byte subtraction wraps at one turn. Allow ~17 degrees and
   // ~12% of a card width. A pair is worth about three perfect singletons.
   if(Math.abs((byte)(rotation-(r>>>8)))<12&&dx*dx+dy*dy<30*30)
    score+=500+(r>>>16)*weight;
  }
  if(weight>(anchors[low]>>>16)){
   // High bits: weight. Low bytes: orientation and reference slot (0..79).
   anchors[low]=(weight<<16)|(rotation<<8)|slot;
   centerX[low]=cx;centerY[low]=cy;
  }
  votes[idx]+=score;
 }
 private Vision shortlist(ArrayList<Vision.Pt> q)throws IOException{
  Arrays.fill(votes,0);Arrays.fill(lastQuery,0);
  int query=0;float scale=0;
  for(Vision.Pt pt:q){
   if(pt.s!=scale){Arrays.fill(anchors,0);scale=pt.s;}
   ++query;long sig=sketch(pt.a,pt.b,pt.c,pt.d);ntouched=0;
   for(int t=0;t<TABLES;t++){
    int bucket=bucket(sig,t);
    probe(sig,bucket,query);
    for(int b=0;b<WIDTH;b++)probe(sig,bucket^(1<<b),query);
   }
   for(int i=0;i<ntouched;i++)vote(touched[i],pt);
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
 synchronized List<Vision.Hit> scanAlbum(Vision.Img img)throws IOException{
  ensureOpen();if(direct!=null)return direct.scanAlbum(img);
  List<Vision.Hit> hits=scan(img);
  if(!Vision.retryCrop(img,hits))return hits;
  return Vision.chooseCrop(hits,ranked(img,Vision.cropQuery(img)));
 }
 public synchronized List<Vision.Hit> scan(Vision.Img img)throws IOException{
  ensureOpen();if(direct!=null)return direct.scan(img);
  return ranked(img,Vision.query(img));
 }
 private List<Vision.Hit> ranked(Vision.Img img,ArrayList<Vision.Pt> qs)throws IOException{
  if(qs.size()<10)return Collections.emptyList();
  Vision engine=shortlist(qs);
  if(engine==null)return Collections.emptyList();
  List<Vision.Hit> hits=engine.scan(img,qs);
  // Check the illustration after geometry has aligned it. Shared borders and
  // rule text can give many inliers even when the actual card is absent.
  if(!hits.isEmpty()){
   int[] patch=new int[40*30];
   for(Iterator<Vision.Hit> it=hits.iterator();it.hasNext();){
    Vision.Hit h=it.next();
    if(matchesArt(load(ids.get(h.id).index),h,img,patch))continue;
    // Only the original leader was checked by the printed-ID reader.
    // Abstain instead of promoting an unchecked runner-up.
    if(h==hits.get(0))return Collections.emptyList();
    it.remove();
   }
  }
  return hits;
 }
 private static boolean matchesArt(Vision.Ref ref,Vision.Hit h,Vision.Img img,int[] patch){
  // Local differences on the interior of the existing 40x56 thumbnail
  // suppress lighting offsets and smooth backgrounds. Skip off-frame pairs.
  double dot=0,aa=0,bb=0;
  int pairs=0;
  for(int y=6;y<28;y++)for(int x=9;x<32;x++){
   double u=(x+.5)*Vision.W/40,v=(y+.5)*Vision.H/56;
   double px=h.x(u,v),py=h.y(u,v);
   int k=40*y+x;
   patch[k]=-1;
   if(px<0||px>=img.w-1||py<0||py>=img.h-1)continue;
   patch[k]=img.sample(px,py);
   for(int axis=0;axis<2;axis++){
    if(axis==0?x<11:y<8)continue;
    int j=k-(axis==0?2:80);
    if(patch[j]<0)continue;
    int a=(ref.thumb[k]&255)-(ref.thumb[j]&255),b=patch[k]-patch[j];
    // Limit the influence of a single high-contrast edge or foil reflection.
    a=Math.max(-32,Math.min(32,a));b=Math.max(-32,Math.min(32,b));
    dot+=a*b;aa+=a*a;bb+=b*b;pairs++;
   }
  }
  // Require at least a fifth of the patch and positive normalized agreement.
  return pairs>=200&&dot>.30*Math.sqrt(aa*bb);
 }
 private void ensureOpen()throws IOException{if(closed)throw new IOException("识别包已关闭");}
 @Override public synchronized void close()throws IOException{
  if(closed)return;
  closed=true;direct=null;signatures=null;heads=links=positions=votes=lastQuery=best=touched=chosen=anchors=null;
  centerX=centerY=null;cache.clear();
  IOException problem=null;
  for(RandomAccessFile f:files)try{f.close();}catch(IOException ex){problem=ex;}
  files.clear();if(problem!=null)throw problem;
 }
}
