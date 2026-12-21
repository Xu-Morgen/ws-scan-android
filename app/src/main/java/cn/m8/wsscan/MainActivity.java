package cn.m8.wsscan;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.util.Size;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.*;
import com.google.common.util.concurrent.ListenableFuture;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;

public class MainActivity extends ComponentActivity {
 static final int BG=0xff0d2928,TEAL=0xff116d5e,MINT=0xffa3f1ce,INK=0xff123c36,GRAY=0xff556b68,WHITE=Color.WHITE;
 final ExecutorService vision=Executors.newSingleThreadExecutor(),net=Executors.newSingleThreadExecutor();
 final ExecutorService diagnostics=Executors.newSingleThreadExecutor();
 volatile Endpoint api;
 CollectionBook collection;
 DeckRoom room;
 private boolean firstStart=true;
 private boolean hasStarter;
 OfflinePacks packs;
 UpdateCheck updates;
 volatile GlobalIndex global;
 String scope="全库";
 ActivityResultLauncher<String[]> importPack,importBook;
 ActivityResultLauncher<String> exportBook;
 private Library recentShelf;
 Library reader,refreshing;
 JSONArray catalog=new JSONArray();
 final Map<Integer,Long> nextLookup=new HashMap<>();
 List<String> candidatesShown;
 boolean sureShown;
 int missed;
 CardPage details;
 androidx.activity.OnBackPressedCallback back;
 LinearLayout scanner,results;
 byte[] cameraData;
 volatile Library lib;
 volatile boolean locked=true,onScreen=false,album=false;
 volatile int epoch=0;
 boolean busy=false;
 private long lastFrame;
 String last="";int repeat=0;
 FrameLayout stage;PreviewView preview;ImageView still;Overlay overlay;
 TextView status,hold,network,pack,torch,setup;
 ProcessCameraProvider provider;androidx.camera.core.Camera camera;boolean flash=false;
 ActivityResultLauncher<String> permission,photos;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 LinearLayout row(boolean vertical){
  LinearLayout v=new LinearLayout(this);v.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);v.setGravity(vertical?Gravity.START:Gravity.CENTER_VERTICAL);return v;
 }
 TextView txt(String s,int size,int color,boolean bold){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1.08f);
  if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
 }
 GradientDrawable rounded(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
 TextView btn(String s,int bg,int fg,Runnable fn){
  TextView t=txt(s,14,fg,true);t.setBackground(rounded(bg,12));t.setGravity(Gravity.CENTER);t.setPadding(dp(10),dp(9),dp(10),dp(9));t.setMinHeight(dp(42));
  t.setOnClickListener(v->fn.run());t.setFocusable(true);return t;
 }
 void add(LinearLayout row,View v,float weight,int gap){
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(weight>0?0:-2,-2,weight);p.leftMargin=dp(gap);row.addView(v,p);
 }
 void say(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
 void info(String s){if(!isDestroyed()){network.setText(s);details.network.setText(s);}}
 void build(){
  FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);setContentView(root);
  scanner=row(true);root.addView(scanner,-1,-1);
  WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
  ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
   androidx.core.graphics.Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
   v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
  });ViewCompat.requestApplyInsets(root);
  LinearLayout head=row(false);head.setPadding(dp(14),dp(8),dp(12),dp(8));
  TextView title=txt("WS 识卡",17,WHITE,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);add(head,title,1,0);
  pack=btn("系列 ▾",0xff214a44,MINT,this::pickSeries);pack.setMaxWidth(dp(90));pack.setSingleLine();pack.setEllipsize(TextUtils.TruncateAt.END);add(head,pack,0,4);
  add(head,btn("查卡",0xff214a44,WHITE,this::manual),0,6);
  add(head,btn("资源",0xff214a44,WHITE,packs::chooser),0,6);
  add(head,btn("连接",0xff214a44,MINT,this::settings),0,6);scanner.addView(head,-1,-2);
  updates=new UpdateCheck(this);
  scanner.addView(updates.banner,-1,-2);
  stage=new FrameLayout(this);stage.setBackgroundColor(0xff071815);
  preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);
  still=new ImageView(this);still.setScaleType(ImageView.ScaleType.FIT_CENTER);still.setVisibility(View.GONE);
  overlay=new Overlay();stage.addView(preview,-1,-1);stage.addView(still,-1,-1);stage.addView(overlay,-1,-1);
  setup=txt("",18,MINT,true);setup.setGravity(Gravity.CENTER);setup.setPadding(dp(18),dp(8),dp(18),dp(42));
  setup.setBackgroundColor(BG);setup.setVisibility(View.GONE);setup.setOnClickListener(v->packs.chooser());stage.addView(setup,-1,-1);
  status=txt("准备识别库…",13,WHITE,true);status.setPadding(dp(10),dp(5),dp(10),dp(5));status.setGravity(Gravity.CENTER);status.setBackground(rounded(0xcc112e2a,12));
  FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);sp.bottomMargin=dp(8);stage.addView(status,sp);
  scanner.addView(stage,new LinearLayout.LayoutParams(-1,0,1f));
  preview.setOnClickListener(v->focus(v.getWidth()/2f,v.getHeight()/2f));
  preview.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP)focus(e.getX(),e.getY());return true;});
  LinearLayout bar=row(false);bar.setPadding(dp(12),dp(8),dp(12),dp(8));
  add(bar,btn("相册",0xff244944,WHITE,()->{if(busy||lib==null)say("请等待当前操作完成");else if(!scanReady())packs.chooser();else photos.launch("image/*");}),1,0);
  hold=btn("开始扫描",MINT,BG,this::toggle);add(bar,hold,1.45f,6);
  add(bar,btn("卡组",0xffd2efdf,BG,collection::show),1,6);
  torch=btn("补光",0xff244944,WHITE,()->{if(camera!=null&&camera.getCameraInfo().hasFlashUnit()){flash=!flash;camera.getCameraControl().enableTorch(flash);torch.setText(flash?"关灯":"补光");}else say("相机未开启或没有闪光灯");});add(bar,torch,1,8);
  scanner.addView(bar,-1,-2);
  network=txt("读取本地资料…",12,MINT,false);network.setPadding(dp(16),0,dp(12),dp(8));network.setSingleLine(true);network.setEllipsize(TextUtils.TruncateAt.END);network.setOnClickListener(v->settings());scanner.addView(network,-1,-2);
  ScrollView tray=new ScrollView(this){
   @Override protected void onMeasure(int w,int h){
    int cap=Math.min(dp(234),getResources().getDisplayMetrics().heightPixels/3);
    super.onMeasure(w,MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST));
   }
  };
  tray.setBackgroundColor(0xfff5faf7);results=row(true);results.setPadding(dp(16),dp(10),dp(16),dp(12));tray.addView(results,-1,-2);scanner.addView(tray,-1,-2);
  room=new DeckRoom(this,collection);root.addView(room,-1,-1);
  details=new CardPage(this);root.addView(details.page,-1,-1);welcome();
  back=new androidx.activity.OnBackPressedCallback(false){
   @Override public void handleOnBackPressed(){if(reader!=null)details.back();else if(room.active())room.back();else start();}
  };
  getOnBackPressedDispatcher().addCallback(this,back);
 }
 void welcome(){
  results.removeAllViews();candidatesShown=null;missed=0;
  if(lib!=null&&!scanReady()){
   results.addView(txt(lib.cards.isEmpty()?"先安装基础卡文包":"已可查卡 · 扫描还需识别特征",17,INK,true));
   TextView guide=txt("在「资源 → 单系列安装包」选择识别包，或直接导入 ZIP。离线卡图可选。",14,GRAY,false);
   guide.setPadding(0,dp(5),0,dp(4));results.addView(guide);return;
  }
  TextView hint=txt("对准卡面，或从相册选图",18,INK,true);
  hint.setPadding(0,dp(4),0,dp(5));results.addView(hint);
  TextView sub=txt("核对下方卡名和编号，点「识别」查看效果。\n照片只在本机分析，查卡可离线切换系列。",14,GRAY,false);
  sub.setPadding(0,0,0,dp(4));results.addView(sub);
 }
 void candidates(List<String> ids,boolean sure,Map<String,Library> sources){
  missed=0;
  if(ids.equals(candidatesShown)&&sure==sureShown)return;
  candidatesShown=ids;sureShown=sure;results.removeAllViews();
  results.addView(txt(sure?"已找到匹配 · 确认卡名后查看详情":"请核对候选 · 点选你手中的卡",12,TEAL,true));
  for(String id:ids){
   Library source=sources.get(id);if(source==null)continue;JSONObject c=source.cards.get(id);if(c==null)continue;
   boolean first=id.equals(ids.get(0));LinearLayout item=row(false);
   item.setPadding(0,dp(6),0,dp(4));
   LinearLayout lines=row(true);
   TextView name=txt(Library.display(c),first?17:15,INK,true);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
   lines.addView(name);
   String subtitle=Library.secondary(c);
   if(!subtitle.isEmpty()){
    TextView original=txt(subtitle,13,GRAY,false);original.setMaxLines(2);original.setEllipsize(TextUtils.TruncateAt.END);
    lines.addView(original);
   }
   lines.addView(txt(id+"  ·  "+Library.text(c,"rare"),13,GRAY,false));add(item,lines,1,0);
   Runnable choose=()->{if(reader==null&&candidatesShown==ids)open(source,id,sure&&first?"扫描识别":"候选确认");};
   item.setOnClickListener(v->choose.run());
   TextView action=btn(first?"识别":"查看",first?TEAL:0xffdceee6,first?WHITE:TEAL,choose);
   action.setMinWidth(dp(66));add(item,action,0,8);results.addView(item,-1,-2);
  }
 }
 @Override public void onCreate(Bundle b){
  super.onCreate(b);api=ConnectionSheet.restore(getPreferences(0));
  permission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{if(ok)start();else{status.setText("未授予相机权限，仍可用相册和查卡");hold.setText("启用相机");}});
  photos=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{if(uri!=null)photo(uri);});
  importPack=registerForActivityResult(new ActivityResultContracts.OpenDocument(){
   @Override public Intent createIntent(Context context,String[] types){
    return super.createIntent(context,types).putExtra(Intent.EXTRA_LOCAL_ONLY,true);
   }
  },uri->packs.external(uri));
  importBook=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->collection.transfer(uri,false));
  exportBook=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"),uri->collection.transfer(uri,true));
  packs=new OfflinePacks(this);collection=new CollectionBook(this);
  build();
  int sid=getPreferences(0).getInt("sid",Library.CPK);
  net.execute(()->{try{packs.prepare();SeriesPicker.migrate(this);boolean bundled=Library.hasStarter(this);Library loaded=Library.load(this,sid);
   JSONArray directory;
   try{directory=OfflinePacks.catalog(this);}catch(Exception ex){directory=new JSONArray();}
   JSONArray available=directory;
   Library l=loaded;runOnUiThread(()->{
    if(isDestroyed())return;catalog=available;hasStarter=bundled;activate(l);
    if((l.engine==null||getPreferences(0).getBoolean("global",true))&&!packs.indexes().isEmpty())restoreScope();
    else if(!album)start();
    if(bundled&&sid!=l.sid&&l.engine!=null)say("旧识别库不可用，已载入内置系列");
   });}
   catch(Exception e){runOnUiThread(()->info("读取失败："+e.getMessage()));}});
 }
 void restoreScope(){
  String selected=getPreferences(0).getString("scan.shard","");
  for(File f:packs.indexes())if(f.getName().equals(selected)){enableGlobal(f);return;}
  enableGlobal();
 }
 void enableGlobal(){enableGlobal(null);}
 void enableGlobal(File only){
  if(busy||lib==null)return;
  List<File> files=only==null?packs.indexes():Collections.singletonList(only);
  if(files.isEmpty()){say("请先导入识别包");return;}
  busy=true;freeze();status.setText(only==null?"读取所有已安装分片…":"正在切换识别库…");
  vision.execute(()->{
   closeGlobal();recentShelf=null;
   try{
    GlobalIndex current=GlobalIndex.open(files);global=current;
    runOnUiThread(()->{
     if(isDestroyed())return;busy=false;
     getPreferences(0).edit().putBoolean("global",true).putString("scan.shard",only==null?"":only.getName()).apply();
     scope=only==null?"全库":packs.shardName(only);pack.setText(scope+" ▾");summary();start();
    });
   }catch(Exception ex){runOnUiThread(()->{if(isDestroyed())return;busy=false;getPreferences(0).edit().putBoolean("global",false).apply();pack.setText(lib.name+" ▾");summary();say((lib.engine==null?"分片未启用":"已恢复单系列")+" · "+Endpoint.message(ex));start();});}
  });
 }
 void closeGlobal(){
  GlobalIndex old=global;global=null;if(old!=null)try{old.close();}catch(IOException ignored){}
 }
 void activate(Library l){
  epoch++;lib=l;refreshing=null;nextLookup.clear();pack.setText(l.name+" ▾");last="";repeat=0;
  getPreferences(0).edit().putInt("sid",l.sid).apply();summary();welcome();overlay.clear();
 }
 void summary(){
  Library l=reader==null?lib:reader;if(l==null)return;
  if(reader!=null&&room.active()){info("对局查阅 · 本机卡文  ·  "+l.name+"  ·  点此设置连接");return;}
  if(reader!=null){info((api.offline?"离线":api.automatic?"自动核对":"手动同步")+"  ·  "+l.name+"  ·  "+l.cards.size()+" 张卡");return;}
  if(l.cards.isEmpty()){info("尚未安装卡文 · 点「资源」下载或导入");return;}
  GlobalIndex snapshot=global;if(snapshot!=null){info(scope+"扫描 · "+snapshot.size()+" 张已安装识别特征 · "+(api.offline?"离线":"本机识别"));return;}
  if(l.engine==null){info("本机卡文 · "+catalog.length()+" 个系列 · 可离线查卡");return;}
  info((api.offline?"离线":api.automatic?"自动核对":"手动同步")+"  ·  "+l.name+"  ·  "+l.engine.refs.length+" 张可识别 / "+l.cards.size()+" 张可查");}
 void focus(float x,float y){if(camera!=null){MeteringPoint pt=preview.getMeteringPointFactory().createPoint(x,y);camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(pt).build());}}
 private boolean scanReady(){Library l=lib;return l!=null&&!l.cards.isEmpty()&&(global!=null||l.engine!=null);}
 void start(){
  if(isDestroyed()||lib==null||reader!=null||room.active())return;
  if(firstStart){firstStart=false;if(room.launchPinned())return;}
  album=false;back.setEnabled(false);welcome();epoch++;locked=true;still.setImageDrawable(null);still.setVisibility(View.GONE);preview.setVisibility(View.VISIBLE);overlay.clear();
  if(!scanReady()){
   if(provider!=null)provider.unbindAll();camera=null;flash=false;torch.setText("补光");
   setup.setText(lib.cards.isEmpty()?"安装卡文，开始查卡或组卡\n\n打开资源管理  ›":"添加识别特征，启用离线扫描\n\n打开资源管理  ›");
   setup.setVisibility(View.VISIBLE);hold.setText("安装资源");status.setText("照片只在本机分析");return;
  }
  setup.setVisibility(View.GONE);
  if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){permission.launch(Manifest.permission.CAMERA);return;}
  status.setText("正在启动相机…");int token=epoch;
  ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);
  f.addListener(()->{
   if(isDestroyed()||token!=epoch)return;
   try{
    provider=f.get();provider.unbindAll();
    CameraSelector sel=CameraSelector.DEFAULT_BACK_CAMERA;
    if(!provider.hasCamera(sel))throw new IOException("未找到后置摄像头");
    int rot=preview.getDisplay()!=null?preview.getDisplay().getRotation():Surface.ROTATION_0;
    Preview stream=new Preview.Builder().setTargetRotation(rot).setTargetAspectRatio(AspectRatio.RATIO_4_3).build();stream.setSurfaceProvider(preview.getSurfaceProvider());
    ImageAnalysis frames=new ImageAnalysis.Builder().setTargetRotation(rot).setTargetResolution(new Size(1080,1440)).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
    frames.setAnalyzer(vision,this::frame);camera=provider.bindToLifecycle(this,sel,stream,frames);
    flash=false;torch.setText("补光");locked=false;last="";repeat=0;hold.setText("锁定结果");status.setText("对准卡片 · 点击画面对焦");
   }catch(Exception ex){camera=null;status.setText("相机不可用 · 可使用相册");hold.setText("重试相机");}
  },ContextCompat.getMainExecutor(this));
 }
 void freeze(){locked=true;epoch++;hold.setText("继续扫描");}
 void toggle(){
  if(busy){say("请等待当前操作完成");return;}
  if(!scanReady()){packs.chooser();return;}
  if(album||camera==null){start();return;}
  if(!locked){freeze();status.setText("已锁定 · 点下面的识别结果查看详情");}
  else{epoch++;locked=false;last="";repeat=0;welcome();overlay.clear();hold.setText("锁定结果");status.setText("正在识别…");}
 }
 @Override protected void onResume(){super.onResume();onScreen=true;updates.resume();}
 @Override protected void onPause(){onScreen=false;updates.pause();super.onPause();}
 @Override protected void onDestroy(){updates.close();epoch++;onScreen=false;room.dispose();if(provider!=null)provider.unbindAll();diagnostics.shutdownNow();net.shutdownNow();vision.execute(this::closeGlobal);vision.shutdown();super.onDestroy();}
 void frame(ImageProxy image){
  try{
   int token=epoch;Library l=lib;
   long now=SystemClock.elapsedRealtime();
   if(l==null||!onScreen||album||locked||now-lastFrame<155)return;
   lastFrame=now;
   ImageProxy.PlaneProxy p=image.getPlanes()[0];java.nio.ByteBuffer buf=p.getBuffer();
   int w=image.getWidth(),h=image.getHeight(),angle=image.getImageInfo().getRotationDegrees(),step=p.getPixelStride(),stride=p.getRowStride();
   if(cameraData==null||cameraData.length!=w*h)cameraData=new byte[w*h];
   byte[] data=cameraData;int off=buf.position();
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int k=angle==90?x*h+h-1-y:angle==270?(w-1-x)*h+y:angle==180?w*h-1-y*w-x:y*w+x;
    data[k]=buf.get(off+y*stride+x*step);
   }
   Vision.Img im=new Vision.Img(angle%180==0?w:h,angle%180==0?h:w,data);
   analyse(l,im,token,false);
  }catch(Exception ex){runOnUiThread(()->status.setText("未能读帧，请重新对焦"));}finally{image.close();}
 }
 void photo(Uri uri){
  if(lib==null||reader!=null)return;freeze();album=true;back.setEnabled(true);hold.setText("返回相机");int token=epoch;Library l=lib;
  if(provider!=null)provider.unbindAll();camera=null;flash=false;torch.setText("补光");preview.setVisibility(View.GONE);still.setVisibility(View.VISIBLE);overlay.clear();welcome();status.setText("本机分析照片…");
  vision.execute(()->{try{
   BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
   try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
   if(opt.outWidth<80||opt.outHeight<80||Math.max(opt.outWidth,opt.outHeight)>4L*Math.min(opt.outWidth,opt.outHeight))throw new IOException();
   opt.inJustDecodeBounds=false;opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>3000)opt.inSampleSize*=2;
   Bitmap raw;try(InputStream in=getContentResolver().openInputStream(uri)){raw=BitmapFactory.decodeStream(in,null,opt);}if(raw==null)throw new IOException();
   int rotation=0;boolean mirror=false;try(InputStream in=getContentResolver().openInputStream(uri)){androidx.exifinterface.media.ExifInterface exif=new androidx.exifinterface.media.ExifInterface(in);rotation=exif.getRotationDegrees();mirror=exif.isFlipped();}catch(Exception ignored){}
   Matrix m=new Matrix();if(mirror)m.postScale(-1,1);m.postRotate(rotation);Bitmap bmp=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);
   runOnUiThread(()->{if(epoch==token)still.setImageBitmap(bmp);});analyse(l,Library.gray(bmp),token,true);
  }catch(Exception e){runOnUiThread(()->{if(token==epoch)status.setText("图片读取失败，请换一张清晰照片");});}});
 }
 void analyse(Library l,Vision.Img img,int token,boolean single){
  long startMs=SystemClock.elapsedRealtime();List<Vision.Hit> hits;
  Map<String,Library> sources=new HashMap<>();
  try{
   GlobalIndex g=global;if(g==null&&l.engine==null)return;hits=g==null?(single?l.engine.scanAlbum(img):l.engine.scan(img)):(single?g.scanAlbum(img):g.scan(img));
   if(!hits.isEmpty()&&hits.get(0).score>=7&&hits.get(0).votes>=4){
    List<String> ids=new ArrayList<>();ids.add(hits.get(0).id);
    if(hits.get(0).readId!=null)ids.add(hits.get(0).readId);
    for(Vision.Hit hit:hits)if(ids.size()<4&&hit.score>=Math.max(6,hits.get(0).score*.45)&&!ids.contains(hit.id))ids.add(hit.id);
    Map<Integer,Library> libraries=new HashMap<>();
    for(String id:ids){
     int sid=g==null?l.sid:g.sid(id);if(sid==Integer.MIN_VALUE)continue;
     Library source=sid==l.sid?l:recentShelf!=null&&recentShelf.sid==sid?recentShelf:libraries.get(sid);
     if(source==null){try{source=Library.reference(this,sid);libraries.put(sid,source);}catch(Exception ignored){continue;}}
     if(source.cards.containsKey(id))sources.put(id,source);
    }
    recentShelf=sources.get(hits.get(0).id);
   }
  }catch(Exception ex){runOnUiThread(()->{if(token==epoch)status.setText("识别库不可用 · 请重新导入");});return;}
  long elapsed=SystemClock.elapsedRealtime()-startMs;
  runOnUiThread(()->{
   if(epoch!=token||isDestroyed()||(!single&&(!onScreen||locked)))return;
   if(Vision.missed(hits)){
    last="";repeat=0;if(candidatesShown!=null&&++missed>=2)welcome();overlay.clear();status.setText("未识别 · 请靠近、避开反光或切换系列");return;
   }
   Vision.Hit h=hits.get(0);if(!sources.containsKey(h.id)){status.setText("识别到 "+h.id+" · 请同步该系列卡文");return;}
   boolean agree=h.id.equals(h.readId)&&h.ocr>.53&&h.margin>.008;
   boolean clash=h.readId!=null&&!h.id.equals(h.readId)&&h.ocr>.57&&h.margin>.025;
   boolean sure=!clash&&h.score>=10&&h.votes>=6&&(agree||hits.size()==1||h.score>hits.get(1).score*1.40);
   if(h.id.equals(last))repeat++;else{last=h.id;repeat=1;}
   overlay.mark(h.corners,img.w,img.h,sure);
   if(!single&&repeat<2&&!(sure&&h.score>=14&&h.votes>=9&&h.photo>=.45)){if(candidatesShown!=null&&!h.id.equals(candidatesShown.get(0)))welcome();status.setText("正在确认 · "+h.id);return;}
   String label=(sure?(agree?"插画与卡号吻合":"插画匹配"):"请核对候选")+"  ·  "+h.id;
   status.setText(label+" · "+elapsed+" ms");
   ArrayList<String> ids=new ArrayList<>();ids.add(h.id);if(clash&&sources.containsKey(h.readId))ids.add(h.readId);
   for(Vision.Hit x:hits)if(ids.size()<3&&x.score>=Math.max(6,h.score*.45)&&!ids.contains(x.id)&&sources.containsKey(x.id))ids.add(x.id);
   candidates(ids,sure,sources);
  });
 }

 void leaveScanner(){
  freeze();
  if(provider!=null)provider.unbindAll();camera=null;flash=false;torch.setText("补光");
  still.setImageDrawable(null);album=false;scanner.setVisibility(View.GONE);
  back.setEnabled(true);
 }
 void open(Library l,String id,String reason){
  if(!l.cards.containsKey(id))return;
  leaveScanner();
  if(room.active())room.setVisibility(View.INVISIBLE);
  reader=l;summary();
  details.open(id,reason);
  if(!room.active())lookup();
 }
 void resumeCamera(){
  details.close();reader=null;
  if(room.active()){room.returnFromCard();return;}
  scanner.setVisibility(View.VISIBLE);summary();
  if(!scanReady()||ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED){start();return;}
  // Returning from a manual lookup should not trigger a new permission prompt.
  back.setEnabled(false);welcome();overlay.clear();preview.setVisibility(View.VISIBLE);
  still.setVisibility(View.GONE);hold.setText("启用相机");status.setText("未授予相机权限，仍可用相册和查卡");
 }
 void settings(){
  if(busy){say("请等待同步或翻译完成");return;}
  ConnectionSheet.show(this);
 }
 void configure(Endpoint e){
  api=e;updates.settingsChanged();nextLookup.clear();refreshing=null;summary();say("连接设置已保存");
  if(reader!=null){details.refresh();if(!room.active())lookup();}
 }
 boolean online(){
  if(api.base.isEmpty()){say("请在「连接」中设置译卡簿服务");return false;}
  if(!api.offline)return true;say("离线模式 · 请在「连接」中取消");return false;
 }
 void lookup(){
  Library l=reader;Endpoint e=api;
  if(l==null||e.offline||e.base.isEmpty()||!e.automatic||busy||refreshing==l)return;
  if(SystemClock.elapsedRealtime()<nextLookup.getOrDefault(l.sid,0L))return;
  String id=details.shown;refreshing=l;
  info("已显示本机资料  ·  正在向译卡簿核对…");
  LinkedHashMap<String,JSONObject> snapshot=new LinkedHashMap<>(l.cards);
  net.execute(()->{
   try{
    if(api!=e||isDestroyed())return;
    long started=SystemClock.elapsedRealtime();
    JSONArray rows=Library.validate(e.request(e.cards(l.sid,id),false,true));
    LinkedHashMap<String,JSONObject> merged=new LinkedHashMap<>(snapshot);
    boolean found=false,changed=false;
    for(int i=0;i<rows.length();i++){
     JSONObject card=rows.getJSONObject(i);String key=card.getString("id");
     if(key.equals(id))found=true;
     JSONObject prior=snapshot.get(key);if(prior==null)continue;
     if(Library.text(prior,"jp").equals(Library.text(card,"jp"))){
      for(String field:new String[]{"ai","zh","author","name"})
       if(Library.text(card,field).isEmpty()&&!Library.text(prior,field).isEmpty())card.put(field,prior.get(field));
     }
     if(!prior.toString().equals(card.toString())){changed=true;merged.put(key,card);}
    }
    if(!found)throw new IOException("译卡簿未返回当前卡号");
    if(changed&&api==e&&!isDestroyed()){
     JSONArray saved=new JSONArray();for(JSONObject c:merged.values())saved.put(c);
     Library.atomic(Library.file(this,l.sid,".json"),saved.toString());
    }
    long ms=SystemClock.elapsedRealtime()-started;
    CardLinks links=changed?Library.index(merged.values()):null;
    runOnUiThread(()->{
     if(isDestroyed()||api!=e)return;
     if(refreshing==l)refreshing=null;nextLookup.put(l.sid,SystemClock.elapsedRealtime()+60000);
     if(links!=null){l.cards.putAll(merged);l.links=links;}
     if(busy||reader!=l)return;
     info("译卡簿已连接  ·  "+ms+" ms  ·  "+l.name+" 已核对");
     if(links!=null)details.refresh();
    });
   }catch(Exception ex){
    runOnUiThread(()->{if(isDestroyed()||api!=e)return;
     if(refreshing==l)refreshing=null;nextLookup.put(l.sid,SystemClock.elapsedRealtime()+15000);
     if(!busy&&reader==l)info("使用本地资料 · "+Endpoint.message(ex)+" · 点此设置");
    });
   }
  });
 }
 void manual(){
  Library l=reader==null?lib:reader;if(l==null||busy){say("请等待当前操作完成");return;}
  if(l.cards.isEmpty()){packs.chooser();return;}
  boolean resume=reader==null&&!album&&!locked&&camera!=null;
  if(resume)freeze();
  new CardSearch(this,l,()->{if(resume&&reader==null&&locked&&!album&&camera!=null)toggle();});
 }
 void pickSeries(){
  if(lib==null||busy){say("请等待当前操作完成");return;}
  List<File> shards=packs.indexes();
  SeriesPicker picker=new SeriesPicker(this,"选择本机识别库",false,null,packs::chooser,shards.isEmpty()?null:this::enableGlobal);
  if(hasStarter)picker.local(Library.CPK,"CPK","series-175.bin","内置 / 旧库",()->legacySeries(Library.CPK));
  File[] fs=getFilesDir().listFiles();
  if(fs!=null)for(File f:fs)if(f.getName().matches("series--?[0-9]{1,8}\\.json")){
   int id=Integer.parseInt(f.getName().substring(7,f.getName().length()-5));
   File bin=Library.file(this,id,".bin");
   if((hasStarter&&id==Library.CPK)||!bin.isFile())continue;
   picker.local(id,getPreferences(0).getString("name"+id,"系列 "+id),bin.getName(),"旧库",()->legacySeries(id));
  }
  String selected=getPreferences(0).getString("scan.shard","");
  for(File f:shards){
   String name=f.getName();int id=name.equals("global.wsi")?Integer.MIN_VALUE:Integer.parseInt(name.substring(0,name.length()-4));
   String suffix=global!=null&&name.equals(selected)?"当前识别库":"已装分片";
   picker.local(id,id==Integer.MIN_VALUE?"合并索引":packs.shardName(f),"indexes/"+name,suffix,()->enableGlobal(f));
  }
  picker.show();
 }
 private void legacySeries(int id){
  freeze();status.setText("切换系列");busy=true;
  net.execute(()->{try{
   Library l=Library.load(this,id);
   runOnUiThread(()->{if(isDestroyed())return;busy=false;getPreferences(0).edit().putBoolean("global",false).remove("scan.shard").apply();closeGlobal();activate(l);start();});
  }catch(Exception e){fail(e);}});
 }
 void translate(JSONObject card){
  if(!online())return;
  if(reader==null)return;
  if(refreshing==reader){say("正在核对译文，稍后再试");return;}
  if(busy){say("请求处理中");return;}
  busy=true;freeze();String id=card.optString("id");Library l=reader;info("译卡簿翻译中 · "+id);
  net.execute(()->{try{
   String json=api.request("translate?s="+l.sid+"&id="+Endpoint.encode(id),true,false);
   String ai=new JSONObject(json).getString("ai");JSONObject updated=new JSONObject(card.toString());updated.put("ai",ai);
   JSONArray arr=new JSONArray();for(JSONObject c:l.cards.values())arr.put(id.equals(c.optString("id"))?updated:c);
   Library.atomic(Library.file(this,l.sid,".json"),arr.toString());
   runOnUiThread(()->{if(isDestroyed())return;busy=false;l.cards.put(id,updated);if(reader==l){info("已保存译文 · "+id);if(details.shown.equals(id))details.refresh();}else if(reader==null)summary();});
  }catch(Exception e){fail(e);}});
 }
 void fail(Exception e){runOnUiThread(()->{if(isDestroyed())return;busy=false;info("未完成 · "+Endpoint.message(e));if(reader==null&&locked)status.setText(scanReady()?"更新未完成 · 点继续扫描":"更新未完成 · 点资源重试");say(Endpoint.message(e));});}
 class Overlay extends View{
  Paint line=new Paint(Paint.ANTI_ALIAS_FLAG);double[] corners;int w,h;boolean certain;
  Overlay(){super(MainActivity.this);line.setStyle(Paint.Style.STROKE);line.setStrokeWidth(dp(2));}
  void mark(double[] pts,int width,int height,boolean ok){certain=ok;w=width;h=height;corners=pts;invalidate();}
  void clear(){corners=null;invalidate();}
  @Override protected void onDraw(Canvas canvas){
   int width=getWidth(),height=getHeight();
   if(corners==null){float cw=Math.min(width*.68f,height*.61f),ch=cw*1.4f;
    line.setColor(0xaaffffff);line.setPathEffect(new DashPathEffect(new float[]{dp(10),dp(7)},0));canvas.drawRoundRect((width-cw)/2,(height-ch)/2,(width+cw)/2,(height+ch)/2,dp(8),dp(8),line);line.setPathEffect(null);return;}
   float s=Math.min((float)width/w,(float)height/h);Path path=new Path();
   for(int i=0;i<4;i++){float x=(float)((width-w*s)/2+corners[2*i]*w*s),y=(float)((height-h*s)/2+corners[2*i+1]*h*s);if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
   path.close();line.setColor(certain?MINT:0xffffcf73);canvas.drawPath(path,line);
  }
 }
}

