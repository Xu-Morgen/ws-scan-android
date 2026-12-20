package cn.m8.wsscan;

import android.graphics.Bitmap;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import static cn.m8.wsscan.MainActivity.*;

/** The gallery renders one tile per printing, not one per copy. */
final class DeckGrid extends GridView {
 private final MainActivity a;
 private final Consumer<String> open;
 private final BiConsumer<String,Integer> change;
 private final ExecutorService disk=Executors.newSingleThreadExecutor();
 private final ExecutorService online=Executors.newSingleThreadExecutor();
 private final LruCache<String,Bitmap> thumbs=new LruCache<String,Bitmap>(10*1024*1024){
  @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
 };
 private List<String> ids=Collections.emptyList();
 private Map<String,JSONObject> meta=Collections.emptyMap();
 private JSONObject counts;
 private boolean editing;
 private volatile boolean disposed;
 private final BaseAdapter tiles=new BaseAdapter(){
  @Override public int getCount(){return ids.size();}
  @Override public String getItem(int pos){return ids.get(pos);}
  @Override public long getItemId(int pos){return pos;}
  @Override public View getView(int pos,View recycled,ViewGroup parent){
   Tile t=recycled==null?new Tile():(Tile)recycled.getTag();
   t.bind(getItem(pos));return t.box;
  }
 };
 DeckGrid(MainActivity a,Consumer<String> open,BiConsumer<String,Integer> change){
  super(a);this.a=a;this.open=open;this.change=change;
  setNumColumns(AUTO_FIT);setColumnWidth(a.dp(104));setStretchMode(STRETCH_COLUMN_WIDTH);
  setHorizontalSpacing(a.dp(8));setVerticalSpacing(a.dp(9));
  setPadding(a.dp(8),a.dp(6),a.dp(8),a.dp(14));setClipToPadding(false);
  setSelector(android.R.color.transparent);setAdapter(tiles);
  setRecyclerListener(v->((Tile)v.getTag()).cancel());
 }

 void render(List<String> visibleIds,Map<String,JSONObject> meta,JSONObject counts,boolean edit){
  if(disposed)return;
  int first=getFirstVisiblePosition();
  View top=getChildAt(0);
  int offset=top==null?0:top.getTop()-getPaddingTop();
  String anchor=first>=0&&first<ids.size()?ids.get(first):null;
  this.ids=new ArrayList<>(visibleIds);this.meta=meta;this.counts=counts;editing=edit;
  tiles.notifyDataSetChanged();
  if(anchor!=null&&!ids.isEmpty()){
   int index=ids.indexOf(anchor);
   if(index<0){index=Math.min(first,ids.size()-1);offset=0;}
   setSelectionFromTop(index,offset);
  }
 }
 void retryMissing(){cancelVisible();}
 void dispose(){
  disposed=true;disk.shutdownNow();online.shutdownNow();thumbs.evictAll();
 }

 // Only start requests for attached cells. GridView also asks for measurement-only views.
 private void checkVisible(){
  if(disposed||!isShown()||getWindowVisibility()!=VISIBLE)return;
  for(int i=0;i<getChildCount();i++)((Tile)getChildAt(i).getTag()).load();
 }
 @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
  super.onLayout(changed,l,t,r,b);checkVisible();
 }
 @Override protected void onVisibilityChanged(View changed,int visibility){
  super.onVisibilityChanged(changed,visibility);
  if(visibility==VISIBLE)post(this::checkVisible);else cancelVisible();
 }
 @Override protected void onWindowVisibilityChanged(int visibility){
  super.onWindowVisibilityChanged(visibility);
  if(visibility==VISIBLE)post(this::checkVisible);else cancelVisible();
 }
 private void cancelVisible(){
  for(int i=0;i<getChildCount();i++)((Tile)getChildAt(i).getTag()).cancel();
 }
 private final class Tile {
  final LinearLayout box=a.row(true),body=a.row(true),controls=a.row(true);
  final TextView name=a.txt("",13,INK,true),original=a.txt("",11,GRAY,false),number=a.txt("",11,TEAL,false);
  final ImageView art=new ImageView(a);
  final TextView fallback=a.txt("",12,GRAY,false),quantity=a.txt("",13,WHITE,true);
  final TextView minus,plus,remove;
  String id="",code="";
  Request request;
  Tile(){
   box.setTag(this);box.setBackground(a.rounded(WHITE,10));
   box.setLayoutParams(new AbsListView.LayoutParams(-1,-2));
   body.setPadding(a.dp(4),a.dp(4),a.dp(4),a.dp(6));
   body.setFocusable(true);body.setOnClickListener(v->open.accept(id));
   FrameLayout face=new FrameLayout(a){
    @Override protected void onMeasure(int width,int height){
     super.onMeasure(width,MeasureSpec.makeMeasureSpec(Math.round(MeasureSpec.getSize(width)*1.395f),MeasureSpec.EXACTLY));
    }
   };
   face.setBackground(a.rounded(0xffe5f1ec,6));art.setScaleType(ImageView.ScaleType.FIT_CENTER);
   fallback.setGravity(Gravity.CENTER);
   face.addView(art,-1,-1);face.addView(fallback,-1,-1);
   quantity.setBackground(a.rounded(0xee0d3833,6));quantity.setPadding(a.dp(6),a.dp(3),a.dp(6),a.dp(3));
   quantity.setSingleLine();quantity.setEllipsize(TextUtils.TruncateAt.END);
   FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.BOTTOM);
   badge.bottomMargin=a.dp(3);badge.setMarginEnd(a.dp(3));face.addView(quantity,badge);
   body.addView(face,-1,-2);
   LinearLayout caption=a.row(true);caption.setGravity(Gravity.CENTER_VERTICAL);
   name.setEllipsize(TextUtils.TruncateAt.END);original.setSingleLine();original.setEllipsize(TextUtils.TruncateAt.END);
   caption.addView(name,-1,-2);caption.addView(original,-1,-2);
   body.addView(caption,-1,Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,39,a.getResources().getDisplayMetrics())));
   number.setMaxLines(1);number.setEllipsize(TextUtils.TruncateAt.MIDDLE);
   number.setAutoSizeTextTypeUniformWithConfiguration(9,11,1,TypedValue.COMPLEX_UNIT_SP);
   body.addView(number,-1,-2);box.addView(body,-1,-2);
   LinearLayout stepper=a.row(false);
   minus=action("−",-1);plus=action("＋",1);remove=action("移出卡组",0);
   a.add(stepper,minus,1,0);a.add(stepper,plus,1,4);
   controls.setPadding(a.dp(4),0,a.dp(4),a.dp(2));
   controls.addView(stepper,-1,-2);controls.addView(remove,-1,-2);box.addView(controls,-1,-2);
  }
  TextView action(String label,int delta){
   TextView button=a.btn(label,delta==0?WHITE:0xffe0f2eb,delta==0?0xffa13e32:TEAL,()->change.accept(id,delta));
   button.setTextSize(delta==0?12:19);button.setPadding(0,0,0,0);button.setMinHeight(a.dp(42));return button;
  }
  void cancel(){
   if(request!=null){request.cancelled=true;request=null;}
  }
  void bind(String key){
   id=key;JSONObject card=meta.get(id);
   String title=card==null?"":Library.display(card),jp=card==null?"":Library.secondary(card);
   String image=card==null?"":Library.text(card,"img");
   if(!image.equals(code)){cancel();code=image;art.setImageDrawable(null);art.setContentDescription(null);}
   if(request!=null&&request.endpoint!=a.api)cancel();
   name.setText(title.isEmpty()?"未收录卡名":title);name.setMaxLines(jp.isEmpty()?2:1);
   original.setText(jp);original.setVisibility(jp.isEmpty()?GONE:VISIBLE);
   number.setText(id);int n=counts.optInt(id);
   quantity.setText("×"+n);
   body.setContentDescription(id+" "+title+" "+n+" 张，查看效果");
   controls.setVisibility(editing?VISIBLE:GONE);
   if(editing){
    minus.setContentDescription(id+" 减少一张");plus.setContentDescription(id+" 增加一张");
    remove.setContentDescription(id+" 移出卡组");
   }
   if(code.isEmpty()){fallback.setText("暂无卡图");fallback.setVisibility(VISIBLE);return;}
   if(art.getDrawable()!=null){art.setContentDescription(id+" 卡图");return;}
   Bitmap cached=thumbs.get(code);
   if(cached!=null){display(cached);return;}
   if(request==null){
    fallback.setText("读取卡图…");fallback.setVisibility(VISIBLE);art.setImageDrawable(null);
    // During a fling GridView may fill rows without calling onLayout.
    DeckGrid.this.post(this::load);
   }
  }
  void load(){
   if(disposed||code.isEmpty()||art.getDrawable()!=null||box.getParent()!=DeckGrid.this||!box.isShown()||getWindowVisibility()!=VISIBLE)return;
   if(request!=null&&request.endpoint==a.api)return;
   cancel();
   Bitmap hit=thumbs.get(code);
   if(hit!=null){display(hit);return;}
   request=new Request(this,code,a.api);disk.execute(request);
  }
  void display(Bitmap bitmap){
   art.setImageBitmap(bitmap);fallback.setVisibility(GONE);art.setContentDescription(id+" 卡图");
  }
 }

 private final class Request implements Runnable {
  final Tile tile;final String code;final Endpoint endpoint;
  volatile boolean cancelled;
  Request(Tile tile,String code,Endpoint endpoint){this.tile=tile;this.code=code;this.endpoint=endpoint;}
  boolean stale(){return disposed||cancelled||a.api!=endpoint;}
  @Override public void run(){
   if(stale())return;
   Bitmap image=Artwork.local(a,code);
   if(image!=null||endpoint.offline||endpoint.base.isEmpty()){finish(image);return;}
   if(stale())return;
   try{
    online.execute(()->{
     if(stale())return;
     try{finish(Artwork.get(a,endpoint,code));}catch(Exception ex){finish(null);}
    });
   }catch(RejectedExecutionException ignored){/* Grid closed. */}
  }
  void finish(Bitmap image){
   if(stale())return;
   if(image!=null){
    int max=Math.max(image.getWidth(),image.getHeight());
    if(max>432)image=Bitmap.createScaledBitmap(image,Math.max(1,image.getWidth()*432/max),Math.max(1,image.getHeight()*432/max),true);
   }
   Bitmap result=image;
   a.runOnUiThread(()->{
    if(stale()||tile.request!=this||a.isDestroyed())return;
    if(result==null){
     tile.fallback.setVisibility(VISIBLE);
     tile.fallback.setText((endpoint.offline||endpoint.base.isEmpty())?"缺离线卡图\n点此看效果":"暂无卡图\n点此看效果");
    }else{thumbs.put(code,result);tile.display(result);}
   });
  }
 }
}
