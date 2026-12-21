package cn.m8.wsscan;
import java.util.*;
import java.io.*;

public final class Vision {
 public static class Img {
  public final int w,h; public final byte[] y;
  public Img(int w,int h,byte[] y){this.w=w;this.h=h;this.y=y;}
  int get(int x,int v){return y[v*w+x]&255;}
  int sample(double x,double v){
   if(x<0||v<0||x>=w-1||v>=h-1)return 128;
   int i=(int)x,j=(int)v;x-=i;v-=j;
   return (int)((get(i,j)*(1-x)+get(i+1,j)*x)*(1-v)+(get(i,j+1)*(1-x)+get(i+1,j+1)*x)*v);
  }
  Img scale(int width){
   double r=w/(double)width;int height=(int)(h/r+.5);byte[] out=new byte[width*height];
   for(int j=0,k=0;j<height;j++)for(int i=0;i<width;i++,k++){
    double x=(i+.5)*r-.5,v=(j+.5)*r-.5,d=.24*r;
    out[k]=(byte)((sample(x-d,v-d)+sample(x+d,v-d)+sample(x-d,v+d)+sample(x+d,v+d))/4);
   }
   return new Img(width,height,out);
  }
 }
 static class Pt{
  float x,y,s,angle;long a,b,c,d;int value;
  Pt(float x,float y,float s){this.x=x;this.y=y;this.s=s;}
 }
 static final int[][] dx=new int[48][512],dy=new int[48][512];
 static {
  Random rand=new Random(5117);
  for(int j=0;j<512;j++){
   double x,y;do{x=rand.nextGaussian()*6;y=rand.nextGaussian()*6;}while(x*x+y*y>225);
   for(int i=0;i<48;i++){double a=i*Math.PI/24;dx[i][j]=(int)Math.round(x*Math.cos(a)-y*Math.sin(a));dy[i][j]=(int)Math.round(x*Math.sin(a)+y*Math.cos(a));}
  }
 }
 // Reuse scratch space on the analyzer thread. Both passes traverse rows in
 // order; the temporary buffer allows the output to overwrite its input.
 static final class Buffers {
  int[] a,b,c,tmp,sum;boolean[] used;
  void size(int w,int n){
   if(a==null||a.length<n){a=new int[n];b=new int[n];c=new int[n];tmp=new int[n];used=new boolean[n];}
   if(sum==null||sum.length<w)sum=new int[w];
  }
  void box(int[] v,int w,int h){
   for(int p=0;p<w*h;p+=w){
    int s=v[p]+v[p+1]+v[p+2]+v[p+3]+v[p+4];tmp[p+2]=s;
    for(int i=p+3;i<p+w-2;i++){s+=v[i+2]-v[i-3];tmp[i]=s;}
   }
   Arrays.fill(sum,0,w,0);
   for(int p=0;p<5*w;p+=w)for(int i=2;i<w-2;i++)sum[i]+=tmp[p+i];
   System.arraycopy(sum,0,v,2*w,w);
   for(int p=3*w;p<w*(h-2);p+=w)for(int i=2;i<w-2;i++){
    sum[i]+=tmp[p+2*w+i]-tmp[p-3*w+i];v[p+i]=sum[i];
   }
  }
 }
 static final ThreadLocal<Buffers> BUFFERS=ThreadLocal.withInitial(Buffers::new);
 static List<Pt> points(Img src,int width,int count,boolean ref){
  Img im=src.scale(width);int w=im.w,h=im.h,n=w*h;
  if(w<38||h<38)return Collections.emptyList();
  Buffers scratch=BUFFERS.get();scratch.size(w,n);
  int[] a=scratch.a,b=scratch.b,c=scratch.c;byte[] raw=im.y;
  for(int p=w+1;p<n-w-1;p++){
   int x=(raw[p+1]&255)-(raw[p-1]&255),y=(raw[p+w]&255)-(raw[p-w]&255);
   a[p]=x*x;b[p]=x*y;c[p]=y*y;
  }
  scratch.box(a,w,h);scratch.box(b,w,h);scratch.box(c,w,h);
  int[] score=scratch.tmp;
  for(int p=0;p<n;p++){long x=a[p],y=b[p],z=c[p];score[p]=(int)((x*z-y*y)/(x+z+1));}
  List<Pt> out=new ArrayList<>();
  float sc=(float)src.w/w;
  for(int j=18;j<h-18;j++)for(int i=18;i<w-18;i++){
   int p=j*w+i,v=score[p];if(v<300||v<score[p+1]||v<=score[p-1]||v<score[p+w]||v<=score[p-w])continue;
   if(ref&&j>h*.865)continue;
   Pt pt=new Pt(i,j,sc);pt.value=v;
   if(ref&&j>h*.68)pt.value/=5;
   if(!ref)pt.value=(int)(v/(1+2*Math.pow((i-w*.5)/w,2)+3*Math.pow((j-h*.5)/h,2)));
   out.add(pt);
  }
  out.sort((p,q)->q.value-p.value);
  int[] pixels=a,smooth=b;for(int i=0;i<n;i++)pixels[i]=smooth[i]=raw[i]&255;
  scratch.box(smooth,w,h);
  ArrayList<Pt> kept=new ArrayList<>();boolean[] occupied=scratch.used;Arrays.fill(occupied,0,n,false);
  for(Pt pt:out){
   int x=(int)pt.x,y=(int)pt.y,p=y*w+x;if(occupied[p])continue;
   for(int j=-6;j<=6;j++)Arrays.fill(occupied,p+j*w-6,p+j*w+7,true);
   int sx=0,sy=0;
   for(int j=-10;j<=10;j++)for(int i=-10;i<=10;i++)if(i*i+j*j<=100){int v=pixels[p+i+j*w];sx+=i*v;sy+=j*v;}
   pt.angle=(float)Math.atan2(sy,sx);int r=((int)Math.round(pt.angle*24/Math.PI)+48)%48;
   int[] xx=dx[r],yy=dy[r];long[] vals=new long[4];
   for(int k=0;k<512;k+=2)if(smooth[p+xx[k]+yy[k]*w]>smooth[p+xx[k+1]+yy[k+1]*w])vals[k>>7]|=1L<<((k>>1)&63);
   pt.a=vals[0];pt.b=vals[1];pt.c=vals[2];pt.d=vals[3];
   pt.x=(x+.5f)*sc;pt.y=(y+.5f)*sc;
   kept.add(pt);if(kept.size()>=count)break;
  }
  return kept;
 }
 static class Ref{
  String id;boolean landscape;Pt[] pts;byte[] code,thumb;
 }
 static final int W=256,H=358;
 public static void encode(String id,boolean landscape,Img im,DataOutputStream o)throws IOException{
  o.writeUTF(id);o.writeBoolean(landscape);List<Pt> ps=points(im,W,135,true);o.writeInt(ps.size());
  for(Pt p:ps){
   o.writeFloat(p.x/p.s);o.writeFloat(p.y/p.s);o.writeFloat(p.angle);
   o.writeLong(p.a);o.writeLong(p.b);o.writeLong(p.c);o.writeLong(p.d);
  }
  for(int j=0;j<10;j++)for(int i=0;i<78;i++)o.writeByte(im.sample((landscape?38-j:27+i)*im.w/360.,(landscape?209+i:445+j)*im.h/503.));
  for(int j=0;j<56;j++)for(int i=0;i<40;i++)o.writeByte(im.sample((i+.5)*im.w/40.,(j+.5)*im.h/56.));
 }
 Ref[] refs;
 public Vision(InputStream input)throws IOException{
  DataInputStream d=new DataInputStream(new BufferedInputStream(input));int n=d.readInt();if(n<1||n>3000)throw new IOException("索引无效");
  refs=new Ref[n];for(int i=0;i<n;i++)refs[i]=readRef(d);
  prepare();
 }
 Vision(Ref[] selected){refs=selected;prepare();}
 static Ref readRef(DataInputStream d)throws IOException{
   Ref r=new Ref();r.id=d.readUTF();r.landscape=d.readBoolean();int count=d.readInt();if(count<0||count>135)throw new IOException("索引损坏");r.pts=new Pt[count];
   for(int j=0;j<r.pts.length;j++){
    Pt p=r.pts[j]=new Pt(d.readFloat(),d.readFloat(),1);p.angle=d.readFloat();
    p.a=d.readLong();p.b=d.readLong();p.c=d.readLong();p.d=d.readLong();
   }
   r.code=new byte[780];d.readFully(r.code);r.thumb=new byte[2240];d.readFully(r.thumb);
   return r;
 }
 private void prepare(){
  glyphs=new Glyph[refs.length];for(int i=0;i<refs.length;i++)glyphs[i]=new Glyph(refs[i]);
  index();
 }
 // Closed-vocabulary OCR. Locate the printed ID using horizontal stroke contrast,
 // independently search the whole legal word list, then check ID against the illustration.
 static final int CW=65,CH=8;
 static class Glyph{
  String id; float[] ink=new float[CW*CH];boolean horizontal;
  Glyph(Ref r){
   id=r.id;horizontal=r.landscape;
   double ss=0;
   for(int j=0;j<CH;j++)for(int i=0;i<CW;i++){
    int k=(j+1)*78+i+6;
    float v=(r.code[k]&255)-((r.code[k-2]&255)+(r.code[k+2]&255))*.5f;
    ink[j*CW+i]=v;ss+=v*v;
   }
   float norm=(float)(1./Math.sqrt(ss+1));for(int i=0;i<ink.length;i++)ink[i]*=norm;
  }
 }
 static class Read{
  String id;double confidence,margin;
 }
 Read read(Img src,Hit h,boolean land){
  int w=130,Ht=66;
  float[] buf=new float[w*Ht],f=new float[w*Ht];
  for(int j=0;j<Ht;j++)for(int i=0;i<w;i++){
   double x=i+1,y=j+417;
   if(land){x=33-(j-33);y=247+(i-64);}
   double u=x*W/360.,v=y*H/503.;
   buf[j*w+i]=src.sample(h.x(u,v),h.y(u,v));
  }
  for(int k=2;k<buf.length-2;k++)f[k]=buf[k]-(buf[k-2]+buf[k+2])*.5f;
  double[] scores=new double[glyphs.length];
  // Match a small set of representative prefixes to choose spatial alignment.
  double[] vals=new double[5];int[] loc=new int[5];
  int[] templates=new int[5];Arrays.fill(templates,-1);
  for(int i=0;i<glyphs.length;i++)if(glyphs[i].horizontal==land){int k=Math.min(4,glyphs[i].id.length()%5);if(templates[k]<0)templates[k]=i;}
  for(int u=0;u<5;u++){
   if(templates[u]<0)continue;
   float[] g=glyphs[templates[u]].ink;
   for(int j=3;j<56;j++)for(int i=5;i<60;i++){
    int pos=j*w+i;float dot=0,n=0;
    for(int y=0;y<CH;y++)for(int x=3;x<44;x++){
     float v=f[pos+y*w+x];dot+=v*g[y*CW+x];n+=v*v;
    }
    double corr=dot/Math.sqrt(1+n);
    if(corr>vals[u]){vals[u]=corr;loc[u]=pos;}
   }
  }
  float[] patch=new float[CW*CH];
  // Only the best aligned samples need comparison against every legal ID.
  float[] quality=new float[10];float[][] keep=new float[10][CW*CH];
  for(int u=0;u<5;u++){
   if(loc[u]==0)continue;
   for(int off=-2;off<=2;off++)for(int dy=-1;dy<=1;dy++)for(int scale=-2;scale<=2;scale++)for(int slope=-1;slope<=1;slope++){
    int pos=loc[u]+off+dy*w;
    double norm=0;
    for(int x=0;x<CW;x++){
     float sx=(x-25)*scale*.022f,sy=(x-25)*slope*.032f;
     int ix=(int)Math.floor(sx),iy=(int)Math.floor(sy);sx-=ix;sy-=iy;
     for(int y=0;y<CH;y++){
      int k=pos+(y+iy)*w+x+ix;
      float v=(f[k]*(1-sx)+f[k+1]*sx)*(1-sy)+(f[k+w]*(1-sx)+f[k+w+1]*sx)*sy;
      patch[y*CW+x]=v;norm+=v*v;
     }
    }
    if(norm<7000)continue;
    double inv=1/Math.sqrt(norm);
    float prefix=0;float[] g0=glyphs[templates[u]].ink;
    for(int y=0;y<CH;y++)for(int x=3;x<44;x++){int i=y*CW+x;prefix+=patch[i]*g0[i];}
    float grade=(float)(prefix*inv);
    int low=0;for(int t=1;t<quality.length;t++)if(quality[t]<quality[low])low=t;
    if(grade>quality[low]){quality[low]=grade;for(int i=0;i<patch.length;i++)keep[low][i]=(float)(patch[i]*inv);}
   }
  }
  for(int t=0;t<keep.length;t++){
   if(quality[t]<=0)continue;patch=keep[t];
   for(int i=0;i<glyphs.length;i++){
     Glyph g=glyphs[i];if(g.horizontal!=land)continue;
     float dot=0;for(int k=0;k<patch.length;k++)dot+=g.ink[k]*patch[k];
     scores[i]=Math.max(scores[i],dot);
   }
  }
  Read r=new Read();double second=0;
  for(int i=0;i<scores.length;i++){
   if(scores[i]>r.confidence){second=r.confidence;r.confidence=scores[i];r.id=glyphs[i].id;}
   else second=Math.max(second,scores[i]);
  }
  r.margin=r.confidence-second;return r;
 }
 Glyph[] glyphs;

 static class Pair{
  Pt a,b;int dist;
  Pair(Pt a,Pt b,int d){this.a=a;this.b=b;dist=d;}
 }
 public static class Hit{
  public String id,readId;public double margin; public double score,ocr,photo;public int votes;
  double a,b,tx,ty;public double[] corners=new double[8];
  double x(double x,double y){return a*x-b*y+tx;}
  double y(double x,double y){return b*x+a*y+ty;}
  public String toString(){return String.format(Locale.ROOT,"%s:%.2f (%d,%.2f,%.2f) @%.0f,%.0f w%.0f angle %.1f",id,score,votes,photo,ocr,x(128,179),y(128,179),Math.hypot(a,b)*256,Math.atan2(b,a)*57.3);}
 }
 static Hit verify(Ref ref,List<Pair> ps,Img src){
  Hit hit=new Hit();hit.id=ref.id;
  if(ps.size()<3)return hit;
  ps.sort((x,y)->x.dist-y.dist);int n=Math.min(36,ps.size());
  double best=0;
  for(int i=0;i<n;i++)for(int j=i+1;j<n;j++){
   Pair p=ps.get(i),q=ps.get(j);
   double x=q.a.x-p.a.x,y=q.a.y-p.a.y,u=q.b.x-p.b.x,v=q.b.y-p.b.y,ll=x*x+y*y;
   if(ll<1050)continue;
   double a=(u*x+v*y)/ll,b=(v*x-u*y)/ll,s=Math.sqrt(a*a+b*b);
   if(s<.22||s*W<Math.min(src.w,src.h)*.19||s*W>Math.max(src.w,src.h)*1.14||Math.abs(s/p.b.s-1)>.45||Math.abs(s/q.b.s-1)>.45)continue;
   double tx=p.b.x-a*p.a.x+b*p.a.y,ty=p.b.y-b*p.a.x-a*p.a.y;
   double cx=tx+a*128-b*179,cy=ty+b*128+a*179;
   if(cx<0||cx>src.w||cy<0||cy>src.h)continue;
   double score=0;int votes=0;
   for(int k=0;k<n;k++){
    Pair m=ps.get(k);double ex=(tx+a*m.a.x-b*m.a.y-m.b.x)/s,ey=(ty+b*m.a.x+a*m.a.y-m.b.y)/s;
    double err=ex*ex+ey*ey;if(err>105)continue;
    score+=(1.25-m.dist/110.)*(1-err/160);votes++;
   }
   if(score>best){best=score;hit.votes=votes;hit.a=a;hit.b=b;hit.tx=tx;hit.ty=ty;}
  }
  if(best>0){
   double cx=hit.x(128,179)/src.w-.5,cy=hit.y(128,179)/src.h-.5;
   hit.photo=corr(ref,src,hit);
   hit.score=(best+Math.max(0,hit.photo)*9)/(1+4*(cx*cx+cy*cy));
   for(int k=0;k<4;k++){double x=k==1||k==2?W:0,y=k>=2?H:0;hit.corners[k*2]=hit.x(x,y)/src.w;hit.corners[k*2+1]=hit.y(x,y)/src.h;}
  }
  return hit;
 }
 static double corr(Ref r,Img src,Hit h){
  double x=0,y=0,xx=0,yy=0,xy=0,n=0;
  for(int j=2;j<49;j++)for(int i=2;i<38;i++){
   if(j>27&&j<35&&i>8&&i<32)continue;
   double u=(i+.5)*W/40.,v=(j+.5)*H/56.,ax=h.x(u,v),ay=h.y(u,v);
   if(ax<0||ay<0||ax>=src.w||ay>=src.h)continue;
   int a=r.thumb[j*40+i]&255,b=src.sample(ax,ay);
   x+=a;y+=b;xx+=a*a;yy+=b*b;xy+=a*b;n++;
  }
  return (n*xy-x*y)/Math.sqrt(Math.max(1,(n*xx-x*x)*(n*yy-y*y)));
 }
 // Multiple short signatures shortlist descriptors; the full 256 bits and
 // geometric verification still decide each match. No frame or bitmap retained.
 static final int TABLES=12, BITS=11, MASK=(1<<BITS)-1;
 final int[] heads=new int[TABLES<<BITS];
 int[] nextLink, offsets, seen, firstDist, secondDist;
 Pt[] flat, closest;
 static int key(Pt p,int i){
  long word=(i&3)==0?p.a:(i&3)==1?p.b:(i&3)==2?p.c:p.d;
  return (i<<BITS)|((int)(word>>>((i>>2)*21))&MASK);
 }
 void index(){
  offsets=new int[refs.length+1];
  for(int i=0;i<refs.length;i++)offsets[i+1]=offsets[i]+refs[i].pts.length;
  int n=offsets[refs.length];flat=new Pt[n];firstDist=new int[n];secondDist=new int[n];seen=new int[n];closest=new Pt[n];
  // Cap memory for unusually large series. Build a compact index for each.
  tables=Math.max(3,Math.min(TABLES,1400000/Math.max(1,n)));
  nextLink=new int[n*tables];
  int k=0;for(Ref r:refs)for(Pt p:r.pts){
   flat[k]=p;
   for(int i=0;i<tables;i++){int b=key(p,i);nextLink[k*tables+i]=heads[b];heads[b]=k+1;}
   k++;
  }
 }
 int tables;
 List<Hit> match(Img src,List<Pt> qs){
  Arrays.fill(firstDist,75);Arrays.fill(secondDist,90);Arrays.fill(seen,0);
  int framePoint=0;
  for(Pt y:qs){
   framePoint++;
   for(int t=0;t<tables;t++){
    for(int n=heads[key(y,t)]-1;n>=0;n=nextLink[n*tables+t]-1){
     if(seen[n]==framePoint)continue;seen[n]=framePoint;
     Pt x=flat[n];
     int v=Long.bitCount(x.a^y.a)+Long.bitCount(x.b^y.b)+Long.bitCount(x.c^y.c)+Long.bitCount(x.d^y.d);
     if(v<firstDist[n]){secondDist[n]=firstDist[n];firstDist[n]=v;closest[n]=y;}
     else if(v<secondDist[n])secondDist[n]=v;
    }
   }
  }
  ArrayList<Hit> hits=new ArrayList<>();
  for(int k=0;k<refs.length;k++){
   ArrayList<Pair> pairs=new ArrayList<>();
   for(int n=offsets[k];n<offsets[k+1];n++){
    int d=firstDist[n];if(d<75&&(d<55||d<secondDist[n]*.94))pairs.add(new Pair(flat[n],closest[n],d));
    closest[n]=null;
   }
   Hit h=verify(refs[k],pairs,src);if(h.votes>=4&&h.score>=4)hits.add(h);
  }
  hits.sort((x,y)->Double.compare(y.score,x.score));return hits;
 }
 // Album-only retry for border-to-border card scans. Match the reference
 // scale before shortlist selection, without changing camera work or thresholds.
 static boolean cardCrop(Img img){
  return img.w>=184 && img.h>=img.w*1.33 && img.h<=img.w*1.47;
 }
 static ArrayList<Pt> cropQuery(Img img){
  return new ArrayList<>(points(img,W,190,false));
 }
 static boolean missed(List<Hit> hits){
  return hits.isEmpty()||hits.get(0).score<7||hits.get(0).votes<4;
 }
 static boolean retryCrop(Img img,List<Hit> original){
  if(!cardCrop(img))return false;
  if(missed(original))return true;
  Hit top=original.get(0);
  return !top.id.equals(top.readId)||top.ocr<=.53||top.margin<=.008;
 }
 static List<Hit> chooseCrop(List<Hit> original,List<Hit> crop){
  if(missed(crop))return original;
  Hit h=crop.get(0);
  // A second scale may overturn an existing candidate only with stronger
  // geometry and independent agreement from the printed identifier.
  if(missed(original)||h.id.equals(h.readId)&&h.ocr>.53&&h.margin>.008
     &&h.votes>=original.get(0).votes&&h.score>original.get(0).score)return crop;
  return original;
 }
 synchronized List<Hit> scanAlbum(Img img){
  List<Hit> hits=scan(img);
  return retryCrop(img,hits)?chooseCrop(hits,scan(img,cropQuery(img))):hits;
 }
 static ArrayList<Pt> query(Img src){
  ArrayList<Pt> qs=new ArrayList<>();
  int shortEdge=Math.min(src.w,src.h);
  for(int width:new int[]{410,540}){
   int actual=(int)(width*(double)src.w/shortEdge);
   if(actual<=src.w*1.4&&((long)actual*actual*src.h/src.w)<=1500000)qs.addAll(points(src,actual,190,false));
  }
  return qs;
 }
 public synchronized List<Hit> scan(Img src){return scan(src,query(src));}
 synchronized List<Hit> scan(Img src,ArrayList<Pt> qs){
  int shortEdge=Math.min(src.w,src.h);
  if(qs.size()<10&&shortEdge>=410)return Collections.emptyList();
  List<Hit> hits=match(src,qs);
  if(hits.isEmpty()||hits.get(0).score<13||hits.get(0).votes<8||
     hits.size()>1&&hits.get(0).score<hits.get(1).score*1.20){
   for(int width:new int[]{300,710,935}){
    int actual=(int)(width*(double)src.w/shortEdge);
    if(actual>src.w*1.4||((long)actual*actual*src.h/src.w)>1500000)break;
    qs.addAll(points(src,actual,175,false));
    hits=match(src,qs);if(!hits.isEmpty()&&hits.get(0).score>=14&&hits.get(0).votes>=8)break;
   }
  }
  if(!hits.isEmpty()&&hits.get(0).score>=7){
   Hit h=hits.get(0);boolean land=false;for(Ref r:refs)if(r.id.equals(h.id))land=r.landscape;
   Read r=read(src,h,land);h.readId=r.id;h.ocr=r.confidence;h.margin=r.margin;
   if(r.confidence>.52&&r.margin>.018&&r.id!=null){
    for(Hit z:hits)if(z.id.equals(r.id)&&z.score>=6){z.score+=4;z.ocr=r.confidence;z.readId=r.id;z.margin=r.margin;}
    hits.sort((x,y)->Double.compare(y.score,x.score));
   }
  }
  return hits;
 }
}
