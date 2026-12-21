package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import org.json.JSONObject;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentDialog;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;
import static cn.m8.wsscan.MainActivity.*;

import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.util.LruCache;
import androidx.core.view.WindowInsetsControllerCompat;
import java.util.concurrent.*;
import cn.m8.wsscan.BattleChoices.Option;

import android.graphics.*;
import android.os.SystemClock;
/** Landscape practice table. Only confirmSelection can submit a human decision. */
final class DuelScreen {
 private static final int PANEL=0xff1b2345, PAPER=0xfff5f8ff, PALE=0xffe4edff, FAINT=0xffb8c5e2, GOLD=0xffffd693,
     BG=0xff0a1026, TEAL=0xff394f8d, INK=0xff171d39, AQUA=0xff8eeaff, CORAL=0xffffaaa0;
 private static final String[] SIDE={"我方","对手"}, SLOT=Duel.SLOT;
 private final MainActivity a;
 private Duel d;
 private final ComponentDialog dialog;
 private final List<AlertDialog> sheets=new ArrayList<>();
 private final Map<String,JSONObject> rows;
 private final SharedPreferences prefs;
 private static final String DETAIL_JA="detailJapanese";
 private final ExecutorService disk=Executors.newSingleThreadExecutor();
 private final LruCache<String,Bitmap> art=new LruCache<String,Bitmap>(16*1024*1024){
  @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
 };
 private final Set<String> missing=Collections.synchronizedSet(new HashSet<>());
 private final FrameLayout root,inspector;
 private final class Audio {
  final android.media.SoundPool pool=new android.media.SoundPool.Builder().setMaxStreams(1)
   .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME)
   .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
  final Map<String,Integer> cues=new HashMap<>();
  final Set<Integer> ready=Collections.synchronizedSet(new HashSet<>());
  int volume=prefs.getInt("volume",60),stream;
  boolean muted=prefs.getBoolean("muted",false),haptics=prefs.getBoolean("haptic",false);
  long lastPlayed;
  Audio(){
   pool.setOnLoadCompleteListener((sound,id,status)->{if(status==0)ready.add(id);});
   cues.put("aurora",pool.load(a,R.raw.star_aurora,1));
   cues.put("rescue",pool.load(a,R.raw.star_rescue,1));
   cues.put("pick",pool.load(a,R.raw.star_pick,1));
   cues.put("place",pool.load(a,R.raw.star_place,1));
   cues.put("flip",pool.load(a,R.raw.star_flip,1));
   cues.put("attack",pool.load(a,R.raw.star_slash,1));
   cues.put("hit",pool.load(a,R.raw.star_hit,1));
   cues.put("cancel",pool.load(a,R.raw.star_cancel,1));
   cues.put("turn",pool.load(a,R.raw.star_turn,1));
   cues.put("finish",pool.load(a,R.raw.star_finish,1));
  }
  void stop(){if(stream!=0){pool.stop(stream);stream=0;}}
  void play(String key){
   if(closed||bg||muted||volume==0)return;
   Integer id=cues.get(key);if(id==null||!ready.contains(id))return;
   long now=SystemClock.uptimeMillis();
   if(now-lastPlayed<(fast?143:73)&&!"finish".equals(key))return;
   lastPlayed=now;float v=volume/100f;
   stop();stream=pool.play(id,v,v,1,0,1f);
  }
  void settings(){
   LinearLayout col=a.row(true);pad(col,25,10);
   CheckBox silent=new CheckBox(a);silent.setText("静音");silent.setChecked(muted);col.addView(silent);
   silent.setOnCheckedChangeListener((v,b)->{muted=b;prefs.edit().putBoolean("muted",b).apply();if(b)stop();else play("turn");});
   TextView label=a.txt("音量  "+volume+"%",15,INK,true);pad(label,4,10);col.addView(label);
   SeekBar bar=new SeekBar(a);bar.setMax(100);bar.setProgress(volume);col.addView(bar,MATCH_PARENT,a.dp(45));
   bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar b,int x,boolean user){volume=x;label.setText("音量  "+x+"%");if(x==0)stop();}
    public void onStartTrackingTouch(SeekBar b){}
    public void onStopTrackingTouch(SeekBar b){prefs.edit().putInt("volume",volume).apply();play("cancel");}
   });
   CheckBox touch=new CheckBox(a);touch.setText("拾牌轻触反馈 · 遵循系统设置");touch.setChecked(haptics);col.addView(touch);
   touch.setOnCheckedChangeListener((v,b)->{haptics=b;prefs.edit().putBoolean("haptic",b).apply();});
   sheet("音效与触感",scroll(col));
  }
 }
 private final Audio audio;
 private long began;
 private int duration,respond=-1,points;
 private List<Map<String,Object>> previous;
 private final List<String> exposed=new ArrayList<>();
 private boolean transport;
 private String variant="";
 private final Set<String> shown=new HashSet<>();
 private final Table table;
 private final FrameLayout hud;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Set<String> pending=new HashSet<>();
 private final Map<String,Duel.Card> catalog=new HashMap<>();
 private int w,h,generation,drop=-1,moving=-1,focus=-1,serial;
 private volatile boolean closed;
 private boolean busy,computing,bg,fast,reduced,advice;
 private Option selected;
 private BattleChoices model;
 private final ArrayDeque<Map<String,Object>> queue=new ArrayDeque<>();
 private List<Map<String,Object>> board;
 private Map<String,Object> step;
 private int player,round;
 private String phase="",last="";
 private final Runnable advance=this::advance;
 static void open(MainActivity a,Duel d,Map<String,JSONObject> rows){
  if(!a.isFinishing()&&!a.isDestroyed())new DuelScreen(a,d,rows).show();
 }
 private DuelScreen(MainActivity activity,Duel duel,Map<String,JSONObject> data){
  a=activity;d=duel;rows=data;
  for(Duel.Card c:d.human)catalog.put(c.id,c);
  for(Duel.Card c:d.bot)catalog.put(c.id,c);
  prefs=a.getSharedPreferences("duelReader",MainActivity.MODE_PRIVATE);
  fast=prefs.getBoolean("fast",false);reduced=prefs.getBoolean("reduce",false);advice=prefs.getBoolean("guide",false);
  audio=new Audio();dialog=new ComponentDialog(a,R.style.ThemeScan);
  root=new FrameLayout(a);root.setBackgroundColor(0xff11122c);
  table=new Table();hud=new FrameLayout(a);
  root.addView(table,MATCH_PARENT,MATCH_PARENT);root.addView(hud,MATCH_PARENT,MATCH_PARENT);
  inspector=new FrameLayout(a);inspector.setBackgroundColor(PAPER);
  inspector.setClickable(true);inspector.setElevation(a.dp(10));inspector.setVisibility(View.GONE);
  root.addView(inspector,new FrameLayout.LayoutParams(WRAP_CONTENT,MATCH_PARENT,Gravity.START));
  dialog.getOnBackPressedDispatcher().addCallback(new OnBackPressedCallback(true){
   @Override public void handleOnBackPressed(){
    if(inspector.getVisibility()==View.VISIBLE)hideDetail();
    else if(busy){if(!computing)align();else dialog.dismiss();}
    else if(selected!=null||focus>=0)reset();
    else leave();
   }
  });
  table.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   if(r<=l||b<=t||r-l==w&&b-t==h)return;
   boolean initial=w==0;
   w=r-l;h=b-t;
   inspector.getLayoutParams().width=Math.min(Math.round(w*.72f),Math.max(a.dp(325),Math.round(w*.41f)));
   if(initial){if(d.simulation&&!d.events.isEmpty()){busy=true;queue.addAll(d.events);advance();}else align();}
   else controls();
   hud.post(()->{if(!closed){hud.requestLayout();table.invalidate();}});
  });
  WindowCompat.setDecorFitsSystemWindows(dialog.getWindow(),false);
  ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
   androidx.core.graphics.Insets i=insets.getInsets(WindowInsetsCompat.Type.displayCutout()|WindowInsetsCompat.Type.mandatorySystemGestures());
   v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
  });
  dialog.setContentView(root);
 }
 private void show(){
  int previous=a.getRequestedOrientation();
  LifecycleEventObserver closer=(owner,event)->{
   if(event==Lifecycle.Event.ON_STOP){bg=true;table.stop();audio.stop();if(busy&&!computing)align();}
   if(event==Lifecycle.Event.ON_START)bg=false;
   if(event==Lifecycle.Event.ON_DESTROY){
    for(AlertDialog s:new ArrayList<>(sheets))s.dismiss();
    dialog.dismiss();
   }
  };
  a.getLifecycle().addObserver(closer);
  dialog.setOnDismissListener(v->{
   closed=true;generation++;serial++;table.stop();root.removeCallbacks(advance);
   audio.pool.release();worker.shutdownNow();disk.shutdownNow();art.evictAll();a.getLifecycle().removeObserver(closer);
   if(!a.isFinishing()&&!a.isDestroyed())a.setRequestedOrientation(previous);
  });
  dialog.show();dialog.getWindow().setLayout(MATCH_PARENT,MATCH_PARENT);
  WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(dialog.getWindow(),root);
  bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
  bars.hide(WindowInsetsCompat.Type.systemBars());
  a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
 }
 private static int num(Map<String,Object> m,String k){Object v=m.get(k);return v instanceof Number?((Number)v).intValue():-1;}
 private static String str(Map<String,Object> m,String k){return m!=null&&m.get(k) instanceof String?(String)m.get(k):"";}
 @SuppressWarnings("unchecked") private static <T> List<T> list(Map<String,Object> m,String k){return (List<T>)m.get(k);}
 private void reset(){
  selected=null;drop=moving=focus=-1;table.stop();controls();
 }
 private void align(){
  root.removeCallbacks(advance);queue.clear();step=null;previous=null;exposed.clear();transport=false;audio.stop();
  busy=computing=false;model=new BattleChoices(d);board=d.publicSides();round=d.turn;player=d.active;phase=d.phase;
  generation++;reset();
 }
 private void advance(){
  root.removeCallbacks(advance);
  if(closed)return;
  if(queue.isEmpty()||bg){align();return;}
  step=queue.remove();String k=str(step,"kind");
  if(k.equals("decision")){align();return;}
  player=num(step,"active");round=num(step,"turn");phase=str(step,"phase");
  previous=board;
  board=list(step,"sides");last=str(step,"label");if(previous==null)previous=board;
  if(k.equals("damage")){exposed.clear();points=num(step,"n");}
  if(k.equals("reveal"))exposed.add(str(step,"id"));
  if(k.equals("counter")&&Boolean.TRUE.equals(step.get("window")))respond=num(step,"lane");
  transport=!reduced&&(k.equals("draw")||k.equals("play")||k.equals("move")||k.equals("stock")||k.equals("climax"))
    &&!str(step,"from").isEmpty()&&!str(step,"to").isEmpty();
  int ms;
  switch(k){
   case "attack":case "battle":case "turn":case "level":case "reverse":case "counter":ms=720;break;
   case "reveal":case "trigger":ms=820;break;
   case "cancel":case "hit":case "finish":ms=1030;break;
   case "sync":ms=130;break;
   case "play":case "climax":ms=635;break;
   case "draw":case "stock":ms=285;break;
   default:ms=480;
  }
  variant=table.variant(step);
  if(!variant.isEmpty()){
   boolean first=shown.add(variant+str(step,"id")+str(step,"op"));
   ms=reduced||!first?930:variant.equals("combo")?1440:1980;
  }else if(k.equals("climax"))ms=960;
  duration=fast?Math.max(112,ms/3):ms;began=SystemClock.uptimeMillis();
  String cue=k.equals("reveal")||k.equals("trigger")?"flip":k.equals("move")||k.equals("play")||k.equals("climax")?"place":k;
  if(!variant.isEmpty())cue=variant.equals("rescue")?"rescue":"aurora";
  if(transport&&cue.equals("place")){
   Map<String,Object> frame=step;
   root.postDelayed(()->{if(step==frame&&!closed)audio.play("place");},duration*2/3);
  }else audio.play(cue);
  if(hud.getChildCount()!=(d.simulation?3:2))controls();else table.invalidate();
  root.postDelayed(advance,duration);
 }
 // Explicit demo-only navigation. Drop only already committed playback, and
 // never scan beyond a decision boundary or reveal a future cue in the HUD.
 private void spotlight(){
  if(!busy||computing||!d.simulation)return;
  audio.stop();root.removeCallbacks(advance);exposed.clear();
  while(!queue.isEmpty()){
   Map<String,Object> e=queue.peek();
   if("decision".equals(e.get("kind"))||"finish".equals(e.get("kind"))||!table.variant(e).isEmpty())break;
   board=list(queue.remove(),"sides");
  }
  advance();
 }
 private void fresh(){submit(null,-1,-1,false);}
 private void submit(Option option,int lane,int origin,boolean auto){
  if(busy||closed)return;
  if(option==null&&!auto)shown.clear();
  busy=computing=true;last="";respond=-1;reset();int token=++generation;
  worker.execute(()->{
   try{
    ArrayList<Map<String,Object>> frames=new ArrayList<>();
    if(auto)d.delegate();else if(option==null)d=d.restart();else{
     d.choose(option.index);
     if(option.play&&BattleChoices.DROP_PROMPT.equals(d.prompt)){
      Option dest=new BattleChoices(d).destinations[lane];
      if(dest!=null){collect(frames);d.choose(dest.index);}
     }else if(origin>=0&&"选要移动的角色".equals(d.prompt)){
      List<Option> opts=new BattleChoices(d).on(0,origin);
      if(!opts.isEmpty()){collect(frames);d.choose(opts.get(0).index);}
     }
    }
    frames.addAll(d.events);
    a.runOnUiThread(()->{
     if(closed||token!=generation)return;
     computing=false;queue.addAll(frames);advance();
    });
   }catch(RuntimeException ex){a.runOnUiThread(()->{
    if(!closed&&token==generation){dialog.dismiss();a.say("规则计算中断，请重开本局");}
   });}
  });
 }
 private void collect(List<Map<String,Object>> frames){
  for(Map<String,Object> f:d.events)if(!"decision".equals(f.get("kind")))frames.add(f);
 }
 private void add(View v,float x,float y,float width,float height){
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.round(width*w/1000),Math.round(height*h/480));
  lp.leftMargin=Math.round(x*w/1000);lp.topMargin=Math.round(y*h/480);hud.addView(v,lp);
 }
 private TextView chip(String title,float x,float y,float width,float height,int fill,int color,Runnable fn){
  int nonce=serial;
  TextView v=button(title,fill,color,()->{if(nonce==serial&&!closed)fn.run();});
  v.setIncludeFontPadding(false);v.setMinHeight(0);v.setMinWidth(0);pad(v,2,0);
  v.setTextSize(0,Math.min(height*h/480*.47f,Math.min(17*h/480f,width*w/1000/(title.length()+.6f))));
  add(v,x,y,width,height);return v;
 }
 private Option primary(){
  if(model.options.isEmpty())return null;
  if(model.main||model.swap||model.attack)return model.options.get(0);
  if(model.climax||model.clock||model.placing)for(Option o:model.options)if(o.hand<0&&!o.position)return o;
  return null;
 }
 private Option move(){
  if(model.main)for(Option o:model.options)if(o.label.equals("移动 / 交换角色"))return o;
  return null;
 }
 private String caption(Option o){
  if(model.attack&&o.slot>=0){
   boolean side=o.label.contains("侧击");Duel.Card other=d.sides[1].stage[o.slot];
   int delta=other==null?1:side?-other.level():0;
   return SLOT[o.slot]+(side?" 侧击":other==null?" 直击":" 正面")+"  魂 "+d.soul(0,o.slot)+(delta>0?" +1":delta<0?" −"+(-delta):"");
  }
  if(model.main&&o.index==0)return "进入高潮";
  if(model.clock&&o.hand<0)return "跳过时计";
  if(model.climax&&o.hand<0)return "进入攻击";
  if(model.swap&&o.hand>=0)return "换掉手牌 "+(o.hand+1);
  if(model.swap)return "结束换牌";
  if(o.position)return SIDE[o.side]+" · "+SLOT[o.slot];
  if(o.card!=null&&d.sides[0].clock.contains(o.card))return "时计 "+(d.sides[0].clock.indexOf(o.card)+1)+" · "+o.label;
  return model.caption(o);
 }
 private void pick(Option o,int target,int origin){
  selected=o;drop=target;moving=origin;focus=o!=null?o.slot:-1;controls();
 }
 private void pressStage(int side,int slot){
  if(busy)return;
  if(model.placing&&side==model.board&&model.destinations[slot]!=null){pick(model.destinations[slot],slot,-1);return;}
  if(selected!=null&&selected.play&&side==0){pick(selected,slot,-1);return;}
  List<Option> opts=model.on(side,slot);
  if(model.main&&side==0&&d.sides[0].stage[slot]!=null&&move()!=null&&!d.sides[0].stage[slot].fixedSlot())opts.add(move());
  if(!opts.isEmpty()&&!model.placing){
   if(opts.size()==1&&!model.attack){Option o=opts.get(0);pick(o,-1,o==move()?slot:-1);}
   else{selected=null;focus=slot;drop=moving=-1;controls();}
  }else if(d.sides[side].stage[slot]!=null)detail(d.sides[side].stage[slot],SIDE[side]+" · "+SLOT[slot],side,slot);
  else reset();
 }
 private void controls(){
  serial++;hud.removeAllViews();table.invalidate();
  if(busy){
   if(!computing&&d.simulation)chip("下个演出",625,15,111,40,PANEL,AQUA,this::spotlight);
   if(!computing)chip("跳过本段",859,15,123,40,PANEL,GOLD,this::align);
   chip(fast?"快速 ×3":"正常 ×1",747,15,102,40,PANEL,WHITE,()->{fast=!fast;prefs.edit().putBoolean("fast",fast).apply();controls();});
   return;
  }
  chip("区域",752,12,70,38,PANEL,FAINT,()->zones(0));
  chip("菜单",831,12,71,38,PANEL,WHITE,this::more);
  chip("离开",911,12,70,38,PANEL,FAINT,this::leave);
  if(d.winner>=0){chip("再来一局",768,412,207,48,GOLD,BG,this::fresh);return;}
  if(selected!=null){
   chip("取消",748,416,71,46,PANEL,WHITE,this::reset);
   if(!selected.play||drop>=0){
    Option o=selected;int lane=drop,origin=moving;
    String ok=lane>=0?model.origin>=0?"确认移动":"确认登场":model.confirm(o);
    chip(ok,827,416,155,46,GOLD,BG,()->submit(o,lane,origin,false));
   }
  }else{
   Option o=primary();
   if(o!=null)chip(caption(o)+"  ›",756,414,225,48,GOLD,BG,()->pick(o,-1,-1));
   else if(!model.placing)chip("查看选项  ·  "+model.options.size(),756,414,225,48,AQUA,BG,this::choices);
   if(focus>=0){
    List<Option> options=model.on(0,focus);if(model.main&&move()!=null&&!d.sides[0].stage[focus].fixedSlot())options.add(move());
    int j=0;for(Option opt:options){
     String title=opt==move()?"移动 / 交换":model.attack?caption(opt):"启动能力";
     chip(title,694,187+45*j++,202,41,PANEL,GOLD,()->pick(opt,-1,opt==move()?focus:-1));
    }
   }
  }
  if(!model.options.isEmpty()&&(model.main||model.attack||model.placing||model.swap||model.clock||model.climax||selected!=null))
   chip("全部操作",23,423,111,36,PANEL,FAINT,this::choices);
  if(!model.options.isEmpty())chip(advice?"AI · 讲解":"AI · 关",144,423,92,36,PANEL,advice?GOLD:FAINT,this::guide);
 }
 private List<Option> ordered(){
  List<Option> result=new ArrayList<>(model.options);
  if(d.prompt.contains("检索")||d.prompt.contains("从牌库选择")||d.prompt.contains("展示牌库中的高潮"))
   result.sort(Comparator.comparing(o->o.card==null?"\uffff":o.label));
  return result;
 }
 private int ordinal(Option o){return ordered().indexOf(o)+1;}
 private void choices(){
  if(busy)return;
  LinearLayout body=a.row(true);pad(body,12,3);
  int count=0;for(Option o:ordered()){
   LinearLayout tile=a.row(false);pad(tile,8,5);
   if(o.card!=null)tile.addView(face(o.card),a.dp(38),a.dp(52));
   String label=caption(o);
   if(o.play)label="手牌 "+(o.hand+1)+" · "+name(o.card)+" · 选择落点";
   if(advice&&o.index==d.advice)label+="   ◆ 建议";
   a.add(tile,a.txt((++count)+"   "+label,14,INK,true),1,6);
   tile.setMinimumHeight(a.dp(43));tile.setGravity(Gravity.CENTER_VERTICAL);tile.setBackground(ripple(a.rounded(PAPER,6)));
   tile.setOnClickListener(v->{for(AlertDialog sheet:new ArrayList<>(sheets))sheet.dismiss();pick(o,o.position?o.slot:-1,-1);});
   if(o.card!=null)tile.setOnLongClickListener(v->{inspectCard(o.card,"候选 "+ordinal(o));return true;});
   body.addView(tile,MATCH_PARENT,WRAP_CONTENT);
  }
  sheet(d.prompt,scroll(body));
 }
 private void guide(){
  if(!advice){advice=true;prefs.edit().putBoolean("guide",true).apply();controls();}
  Option o=model.options.get(d.advice);
  String why=model.attack?"比较对位力量与魂修正；触发和取消仍未确定。":model.main?"结合费用、战力与站位考虑登场，留出防守资源。":
   model.swap?"起手以能尽快登场的低等级角色为主。":model.clock?"时计换牌可以补充手牌，但也会增加受伤压力。":"依据当前合法选择给出参考，不会代替你行动。";
  showSheet(new AlertDialog.Builder(a).setTitle("本地 AI 建议 · "+ordinal(o))
   .setMessage((o.card==null?"":name(o.card)+"\n")+caption(o)+"\n\n"+why)
   .setPositiveButton("知道了",null).setNegativeButton("关闭建议",(x,i)->{advice=false;prefs.edit().putBoolean("guide",false).apply();controls();}));
 }
 private void more(){
  showSheet(new AlertDialog.Builder(a).setTitle("星幕剧场  /  本局设置")
   .setItems(new String[]{"对战日志",fast?"播放 · 快速 ×3":"播放 · 正常 ×1",reduced?"减少动态 · 开":"减少动态 · 关","重新开局","托管至终局","音效与触感","操作说明"},(v,i)->{
    switch(i){
     case 0:log();break;
     case 1:fast=!fast;prefs.edit().putBoolean("fast",fast).apply();break;
     case 2:reduced=!reduced;prefs.edit().putBoolean("reduce",reduced).apply();break;
     case 3:restart();break;
     case 4:if(d.winner<0)showSheet(new AlertDialog.Builder(a).setTitle("托管至终局？").setMessage("保留已有选择，之后由双方 AI 完成本局，不能中途接管。")
      .setPositiveButton("确认托管",(s,j)->submit(null,-1,-1,true)).setNegativeButton("返回",null));else a.say("本局已结束");break;
     case 5:audio.settings();break;
     default:showSheet(new AlertDialog.Builder(a).setTitle("操作说明").setMessage("点亮起的手牌或角色，再选操作和位置；也可拖到目标格。金边为选择，红边提醒替换。长按查看卡文。\n\n点牌堆查看顺序。AI 建议不代替选择；演示和托管不可接管，跳过只结束本段播放。").setPositiveButton("返回",null));
    }
   }).setNegativeButton("返回",null));
 }
 private Bitmap picture(String id){
  JSONObject row=rows.get(id);
  if(row==null)return null;
  String code=Library.text(row,"img");
  if(code==null||!Artwork.valid(code)||missing.contains(code))return null;
  String key="420:"+code;Bitmap b=art.get(key);
  if(b==null&&!closed&&pending.add(code))disk.execute(()->{
   Bitmap raw=Artwork.local(a,code);
   if(raw==null)missing.add(code);
   else if(!closed)art.put(key,raw.getHeight()<=420?raw:Bitmap.createScaledBitmap(raw,Math.max(1,raw.getWidth()*420/raw.getHeight()),420,true));
   a.runOnUiThread(()->{pending.remove(code);if(!closed)table.invalidate();});
  });
  return b;
 }
 private final class Table extends View {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  final Matrix inverse=new Matrix();
  final List<Hit> hits=new ArrayList<>();
  Canvas canvas;
  float ratio;
  int held=-1,hover=-1;
  Hit down;
  boolean dragging,consumed;
  float startX,startY,dx,dy;
  final Runnable hold=()->{
   if(down!=null&&!busy&&!dragging&&down.look!=null){
    Runnable action=down.look;consumed=true;held=-1;invalidate();action.run();
   }
  };
  final class Hit {
   RectF box;float angle;int index=-1;String id="";boolean canDrag;
   Runnable tap,look;
   Hit(RectF box,Runnable tap,Runnable look){this.box=box;this.tap=tap;this.look=look;hits.add(this);}
   boolean contains(float x,float y){
    if(angle==0)return box.contains(x,y);
    inverse.setRotate(-angle,box.centerX(),box.centerY());float[] pt={x,y};inverse.mapPoints(pt);return box.contains(pt[0],pt[1]);
   }
  }
  final Bitmap mat,back;
  Table(){super(a);setClickable(true);setFocusable(true);
   mat=BitmapFactory.decodeResource(a.getResources(),R.drawable.star_mat);
   back=BitmapFactory.decodeResource(a.getResources(),R.drawable.star_back);
  }
  void stop(){removeCallbacks(hold);down=null;hover=held=-1;dragging=consumed=false;invalidate();}
  float sx(int slot){return slot<3?500+136*(slot-1):432+(slot-3)*136;}
  float sy(int side,int slot){return 187+(side==1?-1:1)*(slot<3?51:139);}
  RectF box(float x,float y,float width,float height){return new RectF(x-width/2,y-height/2,x+width/2,y+height/2);}
  void fill(int c){p.setStyle(Paint.Style.FILL);p.setColor(c);}
  void line(float x,float y,float X,float Y,float size,int c){
   fill(c);p.setStrokeWidth(size);canvas.drawLine(x,y,X,Y,p);
  }
  void rect(RectF r,int bg,int stroke,float thickness){
   if(bg!=0){fill(bg);canvas.drawRoundRect(r,5,5,p);}
   if(stroke!=0){fill(stroke);p.setStrokeWidth(thickness);p.setStyle(Paint.Style.STROKE);canvas.drawRoundRect(r,5,5,p);}
  }
  void text(String s,float x,float y,float sz,int color,float limit){
   if(s==null||s.isEmpty())return;
   p.setTextAlign(Paint.Align.CENTER);p.setFakeBoldText(sz>=14);p.setTextSize(sz);
   float span=p.measureText(s);
   if(span>limit){
    p.setTextSize(Math.max(sz*.82f,sz*limit/span));
    if(p.measureText(s)>limit)s=s.substring(0,p.breakText(s,true,limit-p.measureText("…"),null))+"…";
   }
   fill(color);canvas.drawText(s,x,y-(p.ascent()+p.descent())*.5f,p);
  }
  void star(float x,float y,float size,int ink){
   fill(ink);
   Path path=new Path();
   for(int i=0;i<8;i++){
    double t=Math.PI*i/4;float radius=i%2==0?size:size*.245f;
    float X=x+(float)Math.cos(t)*radius,Y=y+(float)Math.sin(t)*radius;
    if(i==0)path.moveTo(X,Y);else path.lineTo(X,Y);
   }path.close();canvas.drawPath(path,p);
  }
  void glow(float x,float y,float size,int ink){
   fill(WHITE);p.setShader(new RadialGradient(x,y,size,ink,ink&0xffffff,Shader.TileMode.CLAMP));
   canvas.drawCircle(x,y,size,p);p.setShader(null);
  }
  void stageFloor(){
   canvas.drawColor(BG);
   fill(WHITE);canvas.drawBitmap(mat,null,new RectF(0,0,1000,374),p);
   glow(500,player==1?35:352,274,player==1?0x55f77677:0x4843c4fd);
   rect(box(133,87,251,165),0x76060b21,0,0);
   rect(box(133,283,251,165),0x77060b21,0,0);
   for(int x:new int[]{364,500,636}){
    star(x,187,6,GOLD);
    line(x-35,183,x+35,183,.75f,0x6affbca0);line(x-35,191,x+35,191,.75f,0x6a83edff);
   }
   fill(WHITE);p.setShader(new LinearGradient(0,351,0,480,0x000a1026,0xff05091c,Shader.TileMode.CLAMP));
   canvas.drawRect(0,351,1000,480,p);p.setShader(null);
  }
  void card(String id,RectF r,int rim,float angle,float thickness){
   canvas.save();canvas.rotate(angle,r.centerX(),r.centerY());
   RectF shadow=new RectF(r);shadow.offset(1.8f,3);rect(shadow,0x85020510,0,0);
   rect(r,PANEL,rim,thickness);
   Bitmap b=id.isEmpty()?back:picture(id);
   if(b!=null){
    fill(WHITE);canvas.drawBitmap(b,null,r,p);
   }else{
    float x=r.centerX(),y=r.centerY(),q=r.width();
    RectF a=new RectF(r);a.inset(q*.085f,q*.085f);rect(a,0,0x87f1cd93,1);
    if(id.isEmpty()){
     canvas.save();canvas.rotate(45,x,y);rect(box(x,y,q*.55f,q*.55f),0x534777aa,0xffd6ad84,.75f);
     rect(box(x,y,q*.41f,q*.41f),0,0x995beaff,.7f);canvas.restore();star(x,y,q*.2f,GOLD);
    }else{
     String code=id.substring(id.lastIndexOf('-')+1);
     text(code,x,y-q*.26f,q*.26f,GOLD,q*.92f);
     text(catalog.containsKey(id)?name(catalog.get(id)):id,x,y+q*.04f,q*.18f,WHITE,q*.94f);
     text("缺图",x,y+q*.33f,q*.16f,FAINT,q);
    }
   }
   rect(r,0,rim,thickness);canvas.restore();
  }
  void plaque(String s,float x,float y,float width,int color){
   rect(box(x,y,width,18),0xf00a1026,0x697083ae,.6f);text(s,x,y,13,color,width-3);
  }
  void piles(int side){
   Map<String,Object> m=board.get(side);
   int ink=side==0?AQUA:CORAL;
   float top=side==1?0:195;
   boolean current=side==player;
   String who=side==1?"对手":"我方";
   glow(58,top+34,86,(ink&0xffffff)|(current?0x49000000:0x22000000));
   canvas.save();canvas.rotate(45,45,top+33);rect(box(45,top+33,36,36),0xbd0d1632,ink,1.5f);
   rect(box(45,top+33,29,29),0,ink,.6f);canvas.restore();star(45,top+33,14,ink);
   text((current?"▶ ":"")+who,112,top+25,20,ink,78);
   text(side==0?"PLAYER":d.quick!=null?"QUICK AI":"CPU",112,top+47,11,FAINT,81);
   text("Lv. "+list(m,"level").size(),190,top+25,21,WHITE,71);
   text("库存 "+num(m,"stock"),190,top+49,14,GOLD,82);
   for(int j=0;j<2;j++){
    String key=j==0?"level":"clock",title=j==0?"等级":"时计";
    List<String> cards=list(m,key);int count=cards.size();float y=top+88+j*56;
    text(title,49,y-9,13,FAINT,50);
    text(j==0?String.valueOf(count):count+"/7",49,y+10,16,count>=6?GOLD:ink,50);
    float width=33*ratio,gap=Math.min(width+4,(175-width)/Math.max((j==0?4:7)-1,count-1));
    RectF band=box(139,y,242,54);
    for(int i=0;i<Math.max(j==0?4:7,count);i++){
     float x=80+width/2+i*gap;RectF b=box(x,y,width,46);
     if(i<count)card(cards.get(i),b,ink,0,.8f);
     else rect(b,0x44080f23,0x566679a7,.75f);
    }
    if(!busy){
     List<Duel.Card> zone=j==0?d.sides[side].level:d.sides[side].clock;
     new Hit(band,()->cards(who+" · "+title,zone),null);
     for(int i=0;i<count;i++){
      Duel.Card f=zone.get(i);String label=who+" · "+title+" "+(i+1);
      new Hit(box(80+width/2+i*gap,y,width,46),()->cards(who+" · "+title,zone),()->detail(f,label,-1,-1));
     }
    }
   }
   int hand=num(m,"handCount");
   if(side==1){
    for(int i=0;i<Math.min(8,hand);i++)card("",305+i*9,31,35,0);
    plaque("手牌 "+hand,344,56,69,ink);
   }else{
    plaque("手牌 "+hand,322,333,72,ink);
    if(!busy)new Hit(box(322,333,88,45),()->cards("我方手牌",d.sides[0].hand),null);
   }
   String[] keys={"deck","waiting","memory","cx"},names={"牌库","休息室","回忆","高潮"};
   for(int i=0;i<4;i++){
    float x=side==1?775+i*59:775+i*59,y=side==1?103:258;
    String key=keys[i];List<String> cards=i==0?null:list(m,key);
    int count=i==0?num(m,key):cards.size();
    RectF r=box(x,y,45*ratio,64);
    if(count==0){rect(r,0x5009132c,0x8b978db2,1);star(x,y,8,0x777487b9);}
    else{
     for(int j=Math.min(3,count-1);j>0;j--){RectF f=new RectF(r);f.offset(j*1.5f,-j*1.5f);rect(f,PANEL,0xada4b2ce,.8f);}
     card(i==0?"":cards.get(count-1),r,i==3?GOLD:ink,0,1);
    }
    text(names[i],x,y+43,12,FAINT,57);text(String.valueOf(count),x,y+60,15,WHITE,55);
    if(!busy){
     List<Duel.Card> zone=i==0?null:i==1?d.sides[side].waiting:i==2?d.sides[side].memory:d.sides[side].cx;
     String title=who+" · "+names[i];
     new Hit(box(x,y+16,58,106),()->{if(zone!=null)cards(title,zone);else a.say(title+" "+count);},
       count==0||zone==null?null:()->detail(zone.get(count-1),title,-1,-1));
    }
   }
  }
  void card(String id,float x,float y,float height,float angle){card(id,box(x,y,height*.716f*ratio,height),0xffbaa37d,angle,1);}
  boolean target(int side,int slot){
   if(busy)return false;
   if(model.placing)return model.board==side&&model.destinations[slot]!=null;
   return side==0&&(selected!=null&&selected.play||dragging&&down.index>=0);
  }
  void lane(int side,int i){
   float x=sx(i),y=sy(side,i);int ink=side==0?AQUA:CORAL;
   Map<String,Object> unit=DuelScreen.<Map<String,Object>>list(board.get(side),"stage").get(i);
   boolean open=target(side,i),danger=open&&unit!=null&&model.origin<0;
   boolean picked=!busy&&(side==0&&(selected==null&&i==focus||moving==i)||selected!=null&&selected.side==side&&selected.slot==i);
   boolean pointed=open&&(hover==i||drop==i);
   boolean live=!busy&&(!model.on(side,i).isEmpty()||side==0&&model.main&&unit!=null&&!d.sides[side].stage[i].fixedSlot());
   boolean route=!busy&&model.attack&&focus==i||busy&&step!=null&&num(step,"lane")==i;
   int edge=pointed||picked||route?GOLD:danger?CORAL:open||live?ink:0x8cbbc0dd;
   if(route||open||live)glow(x,y,74,(edge&0xffffff)|0x53000000);
   int state=unit==null?0:num(unit,"state");
   float height=i<3?77:71;
   RectF frame=box(x,y,Math.min(109,(state==1?height:height*.716f)*ratio+10),state==1?height*.716f+7:height+6);
   rect(frame,open?danger?0x9a823033:0x66237a82:0x47091129,edge,open||picked||route?2:1);
   if(unit!=null){
    String id=str(unit,"id");
    if(!outgoing(side,i)&&!(dragging&&model.placing&&model.origin==i&&model.board==side)){
     float angle=90*state;
     boolean animated=step!=null&&side==num(step,"side")&&i==num(step,"lane")&&!reduced;
     if(animated&&"attack".equals(step.get("kind"))){
      angle*=ease(progress*2.8f);
      y+=(side==1?1:-1)*20*(float)Math.sin(Math.PI*ease((progress-.21f)*1.7f));
     }else if(animated&&"reverse".equals(step.get("kind"))){
      Map<String,Object> before=DuelScreen.<Map<String,Object>>list(previous.get(side),"stage").get(i);
      if(before!=null)angle=mix(num(before,"state")*90,180,ease(progress*2));
     }
     card(id,box(x,y,height*.716f*ratio,height),edge,angle,live||picked?2:1);
     int power=num(unit,"power"),soul=num(unit,"soul");
     Duel.Card base=catalog.get(id);
     String mod=base==null||power==base.power?"":power>base.power?"↑":"↓";
     plaque(mod+power+"  魂"+soul,x,y+height*.43f,91,mod.isEmpty()?WHITE:GOLD);
     boolean frozen=Boolean.TRUE.equals(unit.get("frozen"));
     if(state>0||frozen||num(unit,"markers")>0)plaque((state==2?"倒置":state==1?"横置":"竖置")+(frozen?" 锁":"")+(num(unit,"markers")>0?" +"+num(unit,"markers"):""),x,y-height*.42f,59,state==2?CORAL:ink);
     if(live)star(frame.right+5,y-19,6,GOLD);
    }
   }else{
    star(x,y-9,open?10:6,open?edge:0x859296bd);text(SLOT[i],x,y+11,13,open?WHITE:FAINT,60);
   }
   if(open&&unit!=null)plaque(danger?"替换":unit!=null?"交换":SLOT[i],x,y,58,edge);
   if(!busy){
    Duel.Card c=d.sides[side].stage[i];
    Hit hit=new Hit(box(x,y,open?125:Math.max(84,frame.width()),i<3?87:81),()->pressStage(side,i),c==null?null:()->detail(c,SIDE[side]+" · "+SLOT[i],side,i));
    if(model.placing&&model.origin==i&&model.board==side){hit.canDrag=true;hit.id=model.source.id;}
   }
  }
  void fan(){
   List<String> hand=list(board.get(0),"hand");int n=hand.size();
   float height=99,width=height*.716f*ratio,gap=Math.min(width*1.035f,(460-width)/Math.max(1,n-1));
   int top=held>=0?held:selected!=null?selected.hand:-1;
   for(int k=0;k<=n;k++){
    int i=k==n?top:k;if(i<0||k<n&&i==top||i>=n)continue;
    if(departure&&num(step,"side")==0&&"hand".equals(step.get("from"))&&str(step,"uid").equals(list(board.get(0),"handUids").get(i)))continue;
    String id=hand.get(i);Duel.Card base=catalog.get(id);
    Option o=busy?null:model.hand.get(i);
    float pos=i-(n-1)*.5f,t=pos/Math.max(2,(n-1)*.5f);
    boolean lift=i==top,lit=o!=null;
    float x=500+gap*pos+(top<0?0:Math.signum(i-top)*Math.min(15,width*.2f)),y=420+t*t*8-(lift?25:0);
    float angle=lift||reduced?0:t*7;
    if(lift&&dragging)continue;
    RectF r=box(x,y,width,height);
    if(lit)glow(x,y,77,lift?0x97ffc26b:0x804bc5ff);
    card(id,r,lift?GOLD:lit?AQUA:0x887483a9,angle,lit?2.2f:1);
    if(!lit&&!busy){canvas.save();canvas.rotate(angle,x,y);rect(r,0x52060c20,0,0);canvas.restore();}
    if(base!=null)plaque((i+1)+" · "+(base.cx()?"CX":"L"+base.level+"/"+base.cost),x,y+40,width,lit?AQUA:FAINT);
    if(lit)star(x,y-50,6,advice&&o.index==d.advice?GOLD:AQUA);
    if(!busy){
     Duel.Card c=d.sides[0].hand.get(i);
     String label="手牌 "+(i+1);
     Runnable look=()->detail(c,label,-1,-1);
     Hit hit=new Hit(r,o==null?look:()->pick(o,-1,-1),look);
     hit.index=i;hit.angle=angle;hit.id=id;hit.canDrag=o!=null&&o.play;
    }
   }
  }
  float mix(float a,float b,float t){return a+(b-a)*t;}
  float ease(float f){float t=Math.min(1,Math.max(0,f));return t*t*(3-2*t);}
  int tintSide(int side){return side==0?AQUA:CORAL;}
  void focus(float x,float y,float r,int color){
   glow(x,y,r*1.5f,(color&0xffffff)|0x50000000);
   fill(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);
   canvas.drawCircle(x,y,r,p);
   star(x+r,y,6,color);star(x-r,y,6,color);
  }
  void banner(String title,String sub,int ink,float cy){
   rect(box(500,cy,353,61),0xf2090e26,ink,.9f);
   for(int x:new int[]{324,676})star(x,cy,12,GOLD);
   text(title,500,cy-9,22,ink,323);text(sub,500,cy+14,14,WHITE,333);
  }
  PointF at(String zone,int side,int slot,String uid,List<Map<String,Object>> view){
   float y=side==1?103:258;
   switch(zone){
    case "hand":
     if(side==1)return new PointF(326,29);
     List<String> hand=list(view.get(0),"handUids");int index=hand.indexOf(uid);
     float width=99*.716f*ratio,gap=Math.min(width*1.035f,(460-width)/Math.max(1,hand.size()-1));
     return new PointF(index<0?500:500+gap*(index-(hand.size()-1)*.5f),423);
    case "stage":if(slot>=0)return new PointF(sx(slot),sy(side,slot));break;
    case "deck":return new PointF(775,y);
    case "waiting":return new PointF(834,y);
    case "memory":return new PointF(893,y);
    case "cx":return new PointF(952,y);
    case "clock":return new PointF(142,side==1?144:339);
    case "level":return new PointF(138,side==1?88:283);
    case "stock":return new PointF(190,side==1?49:244);
   }
   return new PointF(500,187);
  }
  void fly(String id,float x,float y,float X,float Y,float u,float endHeight,boolean flip){
   float t=ease(u),arc=(float)Math.sin(t*Math.PI);
   float xx=mix(x,X,t),yy=mix(y,Y,t)-arc*25;
   canvas.save();canvas.scale(flip?Math.max(.025f,Math.abs(t*2-1)):1,1,xx,yy);
   card(flip&&t<.5f?"":id,xx,yy,mix(71,endHeight,t)+arc*14,arc*9);
   canvas.restore();
  }
  void route(int lane,int side,boolean flank,boolean direct,float t){
   float x=sx(lane),y=sy(side,lane),Y=direct?(side==0?64:309):sy(1-side,lane);
   float bend=flank?54:0,sign=side==0?-1:1;
   int ink=tintSide(side);
   Path road=new Path();road.moveTo(x,y);road.quadTo(x+bend*2,187,x,Y);
   fill((ink&0xffffff)|0x66000000);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);canvas.drawPath(road,p);
   p.setColor(GOLD);p.setStrokeWidth(1.5f);canvas.drawPath(road,p);
   float ax=x+4*t*(1-t)*bend,ay=mix(y,Y,t);
   line(ax-10,ay-sign*10,ax,ay,3,WHITE);line(ax+10,ay-sign*10,ax,ay,3,WHITE);
   glow(ax,ay,31,0x99fff1be);star(ax,ay,8,GOLD);
  }
  float progress;
  boolean departure;
  boolean outgoing(int side,int slot){
   if(!departure||num(step,"side")!=side||!"stage".equals(str(step,"from")))return false;
   return slot==num(step,"fromLane")||"stage".equals(str(step,"to"))&&slot==num(step,"toLane");
  }
  // A cue is selected from a committed branch, never from the card name or log.
  String variant(Map<String,Object> e){
   if(e==null)return "";
   String id=str(e,"id"),k=str(e,"kind"),op=str(e,"op"),cx=str(e,"cxId");
   if(k.equals("combo")){
    if("aurora".equals(e.get("fx"))&&
     (id.equals("RZ/S46-059")&&op.equals("CX4")&&cx.equals("RZ/S46-096")||
      id.equals("RZ/S55-059")&&op.equals("SHIELD")&&cx.equals("RZ/S55-096")))return "aurora";
    return "combo";
   }
   if(k.equals("ability")&&id.equals("RZ/SE35-02")&&"rescue".equals(e.get("fx"))&&op.equals("RESCUE"))return "rescue";
   return "";
  }
  void portrait(String id,RectF frame,float t){
   Bitmap b=picture(id);
   if(b==null){card(id,frame.centerX(),frame.centerY(),frame.height()*.92f,-6);return;}
   int width=b.getWidth(),height=b.getHeight();
   int crop=Math.min(height,Math.max(1,(int)(width*frame.height()/frame.width()/ratio)));
   int start=Math.min(height-crop,(int)(height*(.075+.06*t)));
   canvas.drawBitmap(b,new Rect(0,start,width,start+crop),frame,p);
  }
  void flourish(String effect,float t,int side,int lane,String id){
   boolean book=effect.equals("aurora"),rescue=effect.equals("rescue");
   String cx=str(step,"cxId"),op=str(step,"op");
   int target=num(step,"targetLane"),accent=book?0xff95edff:rescue?0xffffd38d:GOLD;
   String title=book?op.equals("SHIELD")?"极光之书  ·  守护":"极光之书  ·  寻迹":rescue?"命运抵抗  ·  救援":"高潮联动";
   float open=reduced?1:ease(t*4),exit=reduced?0:ease((t-.74f)*4);
   if(lane>=0)focus(sx(lane),sy(side,lane),48,accent);
   if(target>=0)focus(sx(target),sy(side,target),42,AQUA);
   if(!cx.isEmpty())focus(952,side==1?103:258,40,GOLD);
   if(exit<1){
    fill((Math.round(125*open*(1-exit))<<24)|0x050718);
    canvas.drawRect(0,0,1000,480,p);
    glow(500,183,380,(accent&0xffffff)|0x75000000);
    canvas.save();
    float spread=Math.max(1,open*(1-exit)*324);
    canvas.clipRect(500-spread,55,500+spread,319);
    canvas.skew(-.082f,0);canvas.translate(15,0);
    RectF base=box(500,187,612,176);
    rect(base,0xfa0c1330,accent,1.5f);
    canvas.save();canvas.clipRect(base);
    for(int i=0;i<11;i++){
     float start=215+i*61+(reduced?0:t*28);
     line(start-58,275,start+58,96,17,0x112774ce);
    }
    RectF artBox=new RectF(rescue?531:194,101,rescue?805:468,273);
    fill(WHITE);portrait(id,artBox,reduced?.4f:t);
    int dir=rescue?-1:1;
    int tx=rescue?355:642;
    p.setShader(new LinearGradient(artBox.centerX(),0,artBox.centerX()+dir*139,0,0x000b1229,0xff0b1229,Shader.TileMode.CLAMP));
    canvas.drawRect(artBox,p);p.setShader(null);
    for(int i=0;i<7;i++){
     float x=tx-148+i*48;
     star(x,128+(i%2)*6,reduced?4:3+3*(float)Math.sin(t*6+i),accent);
    }
    if(book){
     for(int i=0;i<4;i++){
      float y=263-i*4;
      Path ribbon=new Path();ribbon.moveTo(199,y);ribbon.cubicTo(342,y-70*t,512,y+35*t,813,y-13);
      p.setStyle(Paint.Style.STROKE);p.setColor(i==0?0xb9a0ffff:0x525fdcff);p.setStrokeWidth(2);canvas.drawPath(ribbon,p);
     }
    }else if(rescue){
     for(int i=0;i<5;i++){
      float x=491+i*9;
      line(x-50,268,x+30,96,2.6f,i%2==0?0xafffd786:0x94affbff);
     }
    }
    text(SIDE[side]+"   /   "+(rescue?"SPECIAL":book?"AURORA   LINK":"CLIMAX   LINK"),tx,149,14,accent,264);
    text(title,tx,182,27,WHITE,303);
    text(last,tx,216,16,accent,286);
    text(id+(cx.isEmpty()?"":"  ×  "+cx),tx,242,13,FAINT,280);
    canvas.restore();canvas.restore();
    if(!cx.isEmpty()&&open>.5f&&exit<.5f){
     canvas.save();canvas.rotate(-90,320,265);card(cx,320,265,114,0);canvas.restore();
    }
   }
   if(exit>.15f&&lane>=0){
    int other=target>=0?target:lane;
    float X=target>=0?sx(lane):952,Y=target>=0?sy(side,lane):side==1?103:258;
    float x=sx(other),y=sy(side,other);
    line(X,Y,x,y,2,accent);star(mix(X,x,exit),mix(Y,y,exit),12,accent);focus(x,y,48,GOLD);
   }
  }
  void overlay(){
   if(!busy){
    if(model.attack&&focus>=0)route(focus,0,selected!=null&&selected.label.contains("侧击"),d.sides[1].stage[focus]==null,.54f);
    if("反击".equals(phase)&&respond>=0){
     focus(sx(respond),sy(0,respond),48,AQUA);
     plaque("我方反击 · "+SLOT[respond],500,187,150,AQUA);
    }
    return;
   }
   if(step==null)return;
   String k=str(step,"kind"),id=str(step,"id"),uid=str(step,"uid"),from=str(step,"from"),to=str(step,"to");
   int side=num(step,"side"),lane=num(step,"lane"),n=num(step,"n"),ink=tintSide(side);
   float f=progress,t=reduced?1:f;
   PointF src=at(from,side,num(step,"fromLane"),uid,previous),dest=at(to,side,num(step,"toLane"),uid,board);
   if(!variant.isEmpty()){flourish(variant,t,side,lane,id);return;}
   switch(k){
    case "attack":
     route(lane,side,"side".equals(step.get("style")),"direct".equals(step.get("style")),ease(t*1.36f));
     plaque(last+"  魂 "+n,500,187,169,GOLD);
     break;
    case "turn":
     banner(last,"TURN   /   "+round,ink,187);break;
    case "finish":banner(n==2?"平局":SIDE[n]+"获胜",last,GOLD,187);break;
    case "damage":
     if(n>0)banner(last,SIDE[side]+"   /   逐张判定",ink,187);break;
    case "trigger":
     glow(500,187,127,0x88ffe49c);
     fly(id,src.x,src.y,500,187,t*2.15f,161,true);
     plaque(t<.24f?"触发判定":last,500,283,217,GOLD);
     break;
    case "reveal":case "cancel":case "hit":
     boolean reveal=k.equals("reveal"),cancel=k.equals("cancel");
     int count=exposed.size();
     float span=Math.min(76,288f/Math.max(1,count-1));
     for(int i=0;i<count;i++){
      float x=500+(i-(count-1)*.5f)*span;
      float q=reveal?0:reduced?(f>.72f?1:0):ease((f-.51f)*2.75f);
      if(q>=1)break;
      if(i==count-1&&reveal){
       glow(x,181,101,0x8876bcff);
       fly(id,src.x,src.y,x,181,t*2.35f,144,true);
      }else{
       if(i==count-1&&cancel)focus(x,181,85,GOLD);
       card(exposed.get(i),mix(x,dest.x,q),mix(181,dest.y,q),mix(144,52,q),0);
      }
     }
     if(reveal)plaque("伤害判定   "+n+"  /  "+points,500,268,161,ink);
     else{
      banner(cancel?"伤害取消":SIDE[side]+"受伤  +"+n,n+" 张 → "+(cancel?"休息室":"时计"),cancel?GOLD:CORAL,282);
      if(f>.72f)focus(dest.x,dest.y,41,cancel?GOLD:CORAL);
     }
     break;
    case "battle":plaque("力量战斗  ·  "+last,500,187,254,GOLD);break;
    case "level":case "refresh":case "counter":case "reverse":case "encore":
     if(lane>=0)focus(sx(lane),sy(side,lane),48,ink);
     plaque(SIDE[side]+" · "+last,500,187,228,ink);
     if(k.equals("level"))focus(140,side==1?88:283,49,GOLD);
     if(k.equals("refresh"))focus(775,side==1?103:258,43,GOLD);
     break;
    case "climax":
     if(departure){
      float v=ease((f-.54f)*4.2f),u=ease(f*4.2f);
      float x=mix(mix(src.x,500,u),dest.x,v),y=mix(mix(src.y,187,u),dest.y,v);
      glow(x,y,130,0x90f0b578);card(id,x,y,74+(u-v)*75,(v-u)*90);
     }else focus(952,side==1?103:258,42,GOLD);
     plaque(SIDE[side]+" · 高潮登场",500,267,152,GOLD);
     break;
    case "draw":case "play":case "move":case "stock":
     if(departure){
      int dst=num(step,"toLane");
      if("stage".equals(from)&&"stage".equals(to)&&dst>=0){
       Map<String,Object> other=DuelScreen.<Map<String,Object>>list(previous.get(side),"stage").get(dst);
       if(other!=null)fly(str(other,"id"),dest.x,dest.y,src.x,src.y,t/.78f,77,false);
      }
      fly(id,src.x,src.y,dest.x,dest.y,t/.78f,"hand".equals(to)&&side==0?99:"stage".equals(to)?77:56,"deck".equals(from)||side==1&&"hand".equals(from));
     }else if(!"hand".equals(to))focus(dest.x,dest.y,37,ink);
     break;
    case "ability":case "combo":
     if(lane>=0)focus(sx(lane),sy(side,lane),45,GOLD);
     if("resolving".equals(to)&&!id.isEmpty())fly(id,src.x,src.y,500,187,t*2,129,true);
     plaque(last,500,260,238,GOLD);break;
   }
  }
  void ticker(){
   text("TURN  "+round+"   /   "+SIDE[player],121,378,16,player==0?AQUA:CORAL,220);
   text(phase+"阶段"+(busy?computing?" · 思考中":" · 播放中":d.winner<0?" · 请行动":" · 已结束"),121,401,17,WHITE,223);
   if(busy){
    text(computing?"正在计算…":SIDE[num(step,"side")],864,375,17,GOLD,230);
    text(!reduced&&"trigger".equals(str(step,"kind"))&&progress<.24f?"触发判定":last,864,405,17,WHITE,232);
    text(computing?"":d.simulation?"AI 演示 · 不可接管":d.delegated?"托管 · 不可接管":"结算中",864,437,14,FAINT,220);
    return;
   }
   String title="",hint="";
   if(d.winner>=0){title=d.winner==2?"平局":SIDE[d.winner]+"获胜";hint=d.prompt;}
   else if(selected!=null&&drop>=0){
    Duel.Card old=d.sides[model.board].stage[drop];
    title=SIDE[model.board]+" · "+SLOT[drop];hint=old!=null?(model.origin<0?"将替换 ":"将交换 ")+name(old):(selected.play?selected.card:model.source).id;
   }else if(selected!=null){
    title=selected.play?"点亮格 · 选择落点":moving>=0?SLOT[moving]+" · 移动 / 交换":caption(selected);
    hint=selected.card!=null?selected.card.id:d.prompt;
   }else if(model.placing){
    title="拖入"+SIDE[model.board]+" · 或点格";hint=model.source.id;
   }else if(model.main){title="登场 · 移动 · 启动";hint=model.hand.isEmpty()?"点角色或推进阶段":"点亮牌或拖动手牌";}
   else if(model.swap){title="点选要换掉的手牌";hint="长按查看卡文";}
   else if(model.attack){title=focus>=0?SLOT[focus]+" · 选择方式":"点选前列发起攻击";hint=d.prompt;}
   else if(model.clock){title="手牌 1 张换抽 2 张";hint="点选要放入时计的牌";}
   else if(model.climax){title="点选高潮卡";hint="或进入攻击阶段";}
   else{title=d.prompt;hint=respond>=0&&"反击".equals(phase)?"我方 · "+SLOT[respond]+" 受到攻击":"请选择 · "+model.options.size()+" 项";}
   if(model.placing&&model.origin<0){
    RectF r=box(708,366,52*ratio,73);
    if(!dragging)card(model.source.id,r,GOLD,0,2);
    Runnable look=()->detail(model.source,"效果选位",-1,-1);
    Hit hit=new Hit(r,look,look);hit.canDrag=true;hit.id=model.source.id;
   }
   text(title,865,367,17,GOLD,237);
   text(hint,865,393,14,FAINT,237);
   if(advice&&d.winner<0)text("建议 "+ordinal(model.options.get(d.advice))+" · "+caption(model.options.get(d.advice)),855,343,13,AQUA,244);
  }
  @Override protected void onDraw(Canvas c){
   if(w<=0||h<=0||board==null)return;
   canvas=c;hits.clear();canvas.save();canvas.scale(w/1000f,h/480f);ratio=Math.min(1.21f,h*1000f/(480*w));
   progress=step==null?1:Math.min(1f,(SystemClock.uptimeMillis()-began)/(float)duration);
   List<Map<String,Object>> after=board;
   departure=transport&&progress<.78f;
   boolean resolving=step!=null&&("cancel".equals(step.get("kind"))||"hit".equals(step.get("kind")));
   if(departure||resolving&&progress<(reduced?.72f:.875f))board=previous;
   stageFloor();piles(1);piles(0);
   for(int side=1;side>=0;side--)for(int i=0;i<5;i++)lane(side,i);
   fan();board=after;ticker();overlay();
   if(step!=null&&progress<1){
    String k=str(step,"kind");
    if(resolving||!reduced&&(!variant.isEmpty()||transport&&progress<.8f||k.equals("attack")||k.equals("trigger")&&progress<.5f||k.equals("reveal")&&progress<.5f||
     k.equals("reverse")&&progress<.5f||k.equals("ability")&&"resolving".equals(step.get("to"))&&progress<.5f))
     postInvalidateDelayed(18);
   }
   if(dragging&&down!=null)card(down.id,dx,dy-20,102,-3);
   canvas.restore();canvas=null;
  }
  @Override public boolean performClick(){super.performClick();return true;}
  @Override public boolean onTouchEvent(MotionEvent e){
   if(busy||closed||w==0||h==0)return true;
   float x=e.getX()*1000/w,y=e.getY()*480/h;
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     stop();startX=x;startY=y;
     for(int i=hits.size()-1;i>=0;i--)if(hits.get(i).contains(x,y)){down=hits.get(i);break;}
     if(down!=null){
      if(down.index>=0||down.canDrag){audio.play("pick");if(audio.haptics)performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);}
      held=down.index;postDelayed(hold,ViewConfiguration.getLongPressTimeout());invalidate();}
     break;
    case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL:stop();break;
    case MotionEvent.ACTION_MOVE:
     if(consumed||down==null)break;
     if(Math.hypot(x-startX,y-startY)>8){removeCallbacks(hold);if(down.canDrag)dragging=true;else consumed=true;}
     if(dragging){dx=x;dy=y;hover=landing(x,y);invalidate();}
     break;
    case MotionEvent.ACTION_UP:
     Hit saved=down;boolean drag=dragging,ignore=consumed;int dest=landing(x,y);stop();
     if(!ignore&&saved!=null){
      if(drag){
       if(dest>=0)pick(saved.index>=0?model.hand.get(saved.index):model.destinations[dest],dest,-1);
       else if(!reduced)bounce(saved,x,y);
      }else{performClick();saved.tap.run();}
     }else if(saved==null&&!ignore)reset();
     break;
   }
   return true;
  }
  int landing(float x,float y){
   for(int i=0;i<5;i++)if(Math.abs(x-sx(i))<=62&&Math.abs(y-sy(model.board,i))<=42&&(model.placing?model.destinations[i]!=null:true))return i;
   return -1;
  }
  void bounce(Hit hit,float x,float y){
   View ghost=face(catalog.get(hit.id));ghost.setClickable(false);
   int width=Math.round(hit.box.width()*w/1000),height=Math.round(hit.box.height()*h/480);
   hud.addView(ghost,width,height);ghost.setX(x*w/1000-width/2f);ghost.setY(y*h/480-height/2f);
   ghost.animate().x(hit.box.left*w/1000).y(hit.box.top*h/480).alpha(.2f).setDuration(170).withEndAction(()->hud.removeView(ghost));
  }
 }
 private void openZone(View v,int player,String label,List<Duel.Card> cards){
  String title=SIDE[player]+" · "+label;
  v.setContentDescription(title+(cards.isEmpty()?" · 空":" · "+cards.size()+" 张"));
  v.setFocusable(true);v.setOnClickListener(x->cards(title,cards));
 }
 // Keep the actual zone order. Fit the row by overlapping only when necessary,
 // leaving the top (last) card fully visible, including when a level-up is pending.
 private View stack(int player,String label,List<Duel.Card> cards,int limit){
  if(cards.isEmpty()){
   TextView t=single("空",11,FAINT,false);t.setGravity(Gravity.CENTER);return t;
  }
  ViewGroup pile=new ViewGroup(a){
   int step,width;
   @Override protected void onMeasure(int ws,int hs){
    int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs),n=getChildCount();
    width=Math.min(w,Math.round(h*.73f));
    step=n==1?0:Math.min(width+a.dp(2),(w-width)/(n-1));
    for(int i=0;i<n;i++)getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY));
    setMeasuredDimension(w,h);
   }
   @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
    int x=(r-l-width-(getChildCount()-1)*step)/2;
    for(int i=0;i<getChildCount();i++,x+=step)getChildAt(i).layout(x,0,x+width,b-t);
   }
  };
  for(int i=Math.max(0,cards.size()-limit);i<cards.size();i++){
   Duel.Card c=cards.get(i);View tile=face(c,"");String title=SIDE[player]+" · "+label+" "+(i+1);
   pad(tile,1,1);tile.setBackground(surface(BG,tint(c)));
   tile.setContentDescription(title+" "+c.id);
   tile.setOnClickListener(v->cards(SIDE[player]+" · "+label,cards));
   tile.setOnLongClickListener(v->{inspectCard(c,title);return true;});
   pile.addView(tile);
  }
  return pile;
 }
 private View face(Duel.Card c){return face(c,name(c),300);}
 private View face(Duel.Card c,String caption){return face(c,caption,caption.isEmpty()?180:680);}
 private View face(Duel.Card c,String caption,int height){
  FrameLayout frame=new FrameLayout(a);frame.setBackground(a.rounded(PANEL,4));
  TextView fallback=a.txt(caption.isEmpty()?"缺图":"缺图\n"+c.id+"\n"+caption,10,WHITE,true);fallback.setGravity(Gravity.CENTER);
  frame.addView(fallback,MATCH_PARENT,MATCH_PARENT);
  JSONObject row=rows.get(c.id);
  String code=row==null?null:Library.text(row,"img");
  if(code==null||!Artwork.valid(code)||missing.contains(code))return frame;
  String key=height+":"+code;
  fallback.setBackgroundColor(BG);
  ImageView artView=new ImageView(a);artView.setScaleType(ImageView.ScaleType.FIT_CENTER);
  frame.addView(artView,MATCH_PARENT,MATCH_PARENT);
  Bitmap cached=art.get(key);
  if(cached!=null){fallback.setVisibility(View.GONE);artView.setImageBitmap(cached);}
  else disk.execute(()->{
   if(closed||missing.contains(code))return;
   Bitmap b=art.get(key);
   if(b==null){
    b=Artwork.local(a,code); // offline packs and existing cache only
    if(b==null){missing.add(code);return;}
    if(b.getHeight()>height)b=Bitmap.createScaledBitmap(b,Math.max(1,b.getWidth()*height/b.getHeight()),height,true);
    art.put(key,b);
   }
   Bitmap image=b;
   a.runOnUiThread(()->{if(!closed&&frame.isAttachedToWindow()){fallback.setVisibility(View.GONE);artView.setImageBitmap(image);}});
  });
  return frame;
 }
 private void zones(int first){
  LinearLayout body=a.row(true);pad(body,14,2);
  for(int player:new int[]{first,1-first}){
   Duel.Side s=d.sides[player];
   TextView heading=a.txt(SIDE[player]+"    ·    牌库 "+s.deck.size()+"    能量 "+s.stock.size()+
           (player==1?"    手牌 "+s.hand.size():""),14,INK,true);
   pad(heading,0,5);body.addView(heading);
   LinearLayout row=a.row(false);row.setBaselineAligned(false);
   zone(row,player,"等级",s.level);zone(row,player,"伤害 / 时计",s.clock);zone(row,player,"高潮",s.cx);
   zone(row,player,"休息室",s.waiting);zone(row,player,"回忆",s.memory);
   if(player==0)zone(row,0,"手牌",s.hand);
   body.addView(row,MATCH_PARENT,Math.max(a.dp(75),Math.min(a.dp(135),Math.round(h*.235f))));
  }
  TextView hint=a.txt("点区域查看全部卡图 · 长按看卡文。牌库、能量和对手手牌只显示数量。",12,GRAY,false);
  pad(hint,0,7);body.addView(hint);
  sheet("双方区域",scroll(body));
 }
 private void zone(LinearLayout row,int player,String label,List<Duel.Card> cards){
  LinearLayout box=a.row(true);box.setBackground(a.rounded(PANEL,7));pad(box,3,4);
  TextView t=single(label+" "+cards.size(),w<a.dp(850)?10:12,WHITE,true);t.setGravity(Gravity.CENTER);
  box.addView(stack(player,label,cards,4),new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
  box.addView(t,MATCH_PARENT,WRAP_CONTENT);openZone(box,player,label,cards);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,MATCH_PARENT,1);
  if(row.getChildCount()>0)p.leftMargin=a.dp(4);row.addView(box,p);
 }
 private void inspectCard(Duel.Card c,String title){
  for(AlertDialog s:new ArrayList<>(sheets))s.dismiss();
  detail(c,title,-1,-1);
 }
 private void cards(String title,List<Duel.Card> list){
  if(list.isEmpty()){a.say(title+" · 空");return;}
  GridView grid=new GridView(a);pad(grid,12,6);
  grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(a.dp(92));
  grid.setHorizontalSpacing(a.dp(6));grid.setVerticalSpacing(a.dp(6));
  grid.setAdapter(new BaseAdapter(){
   @Override public int getCount(){return list.size();}
   @Override public Duel.Card getItem(int i){return list.get(i);}
   @Override public long getItemId(int i){return i;}
   @Override public View getView(int i,View reused,ViewGroup parent){
    Duel.Card c=list.get(i);
    LinearLayout tile=a.row(true);tile.setBackground(surface(BG,tint(c)));pad(tile,4,4);
    tile.setContentDescription(title+" "+(i+1)+" "+name(c)+" "+c.id);
    tile.addView(face(c),MATCH_PARENT,Math.min(a.dp(156),Math.round(h*.35f)));
    TextView label=single((i+1)+"  ·  "+c.id,11,WHITE,true);label.setGravity(Gravity.CENTER);
    tile.addView(label,MATCH_PARENT,WRAP_CONTENT);
    return tile;
   }
  });
  java.util.function.IntConsumer open=i->inspectCard(list.get(i),title+" · "+(i+1));
  grid.setOnItemClickListener((v,t,i,id)->open.accept(i));
  grid.setOnItemLongClickListener((v,t,i,id)->{open.accept(i);return true;});
  sheet(title+"  /  "+list.size()+" 张 · 按区域顺序",grid);
 }
 private void hideDetail(){
  inspector.removeAllViews();inspector.setVisibility(View.GONE);
 }
 private BattleText copy(Duel.Card c,boolean ja){
  JSONObject row=rows.get(c.id);
  if(row==null)return new BattleText(ja,name(c),c.text);
  return new BattleText(ja,c.id,Library.text(row,"name"),Library.text(row,"tw"),Library.text(row,"title"),
     Library.text(row,"zh"),Library.text(row,"ai"),Library.text(row,"jp"));
 }
 private TextView language(String label,boolean active,Runnable change){
  TextView t=button(label,active?TEAL:PALE,active?WHITE:TEAL,change);
  t.setSelected(active);t.setMinWidth(a.dp(59));pad(t,8,6);
  return t;
 }
 private void detail(Duel.Card c,String label,int player,int slot){
  boolean ja=prefs.getBoolean(DETAIL_JA,false);
  BattleText copy=copy(c,ja);
  // Rebuild this pane only: never render the table, reset the selection or submit a decision.
  Runnable toggle=()->{
   prefs.edit().putBoolean(DETAIL_JA,!ja).apply();
   detail(c,label,player,slot);
  };
  hideDetail();
  LinearLayout column=a.row(true);pad(column,12,6);
  inspector.addView(column,MATCH_PARENT,MATCH_PARENT);
  LinearLayout header=a.row(false);a.add(header,single(label,14,TEAL,true),1,0);
  LinearLayout tabs=a.row(false);tabs.setBackground(a.rounded(PALE,10));pad(tabs,2,2);
  a.add(tabs,language("中文",!ja,()->{if(ja)toggle.run();}),0,0);
  a.add(tabs,language("日本語",ja,()->{if(!ja)toggle.run();}),0,1);
  a.add(header,tabs,0,4);
  TextView close=button("收起",WHITE,TEAL,this::hideDetail);pad(close,8,5);
  a.add(header,close,0,8);column.addView(header,MATCH_PARENT,WRAP_CONTENT);
  LinearLayout body=a.row(true);pad(body,0,7);
  LinearLayout card=a.row(false);card.setGravity(Gravity.TOP);
  int height=Math.min(a.dp(215),Math.round(h*.36f));
  card.addView(face(c,copy.name),Math.round(height*.72f),height);
  LinearLayout desc=a.row(true);a.add(card,desc,1,10);
  desc.addView(a.txt(copy.name,16,INK,true));
  if(!copy.note.isEmpty())desc.addView(a.txt(copy.note,12,TEAL,true));
  TextView id=a.txt(c.id,12,GRAY,false);pad(id,0,5);desc.addView(id);
  String info=ja?jpColor(c)+" · "+(c.ch()?"キャラ":c.cx()?"クライマックス":"イベント")+"   Lv."+c.level+"   コスト "+c.cost
        :color(c)+" · "+kind(c)+"   等级 "+c.level+"   费用 "+c.cost;
  if(c.ch()){
   info+=(ja?"\nパワー ":"\n力量 ")+c.power+(ja?"   ソウル ":"   灵魂 ")+c.soul;
   if(slot>=0)info+=(ja?"\n舞台 ":"\n场上 ")+d.power(player,slot)+(ja?"   ソウル ":"   魂 ")+d.soul(player,slot)+"   "+
     (ja?(c.state==2?"リバース":c.state==1?"レスト":"スタンド"):state(c));
  }
  if(!c.markers.isEmpty()){
   Duel.Card marker=c.markers.get(0);
   info+=(ja?"\nマーカー：":"\n标记：")+marker.id+" "+copy(marker,ja).name;
  }
  if(!TextUtils.isEmpty(c.trigger))info+=ja?"\nトリガー "+jpTrigger(c.trigger):"\n触发 "+trigger(c.trigger);
  desc.addView(a.txt(info,13,INK,false));body.addView(card,MATCH_PARENT,WRAP_CONTENT);
  TextView effects=a.txt(copy.heading,14,TEAL,true);pad(effects,0,8);body.addView(effects);
  TextView text=a.txt(copy.effect,15,INK,false);
  text.setTextIsSelectable(true);text.setLineSpacing(a.dp(4),1.1f);
  body.addView(text,MATCH_PARENT,WRAP_CONTENT);
  column.addView(scroll(body),new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
  inspector.setVisibility(View.VISIBLE);
 }
 private void log(){
  List<String> entries=new ArrayList<>();
  List<String> safe=d.safeLog();for(int i=safe.size()-1;i>=0;i--)entries.add((i+1)+"   "+safe.get(i));
  if(entries.isEmpty())entries.add("暂无对战记录");
  sheet("对战日志 · 最新在前",lines(entries));
 }

 private ListView lines(List<String> values){
  ListView list=new ListView(a);
  list.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,values){
   @Override public View getView(int i,View reused,ViewGroup parent){
    TextView t=(TextView)super.getView(i,reused,parent);
    t.setSingleLine(false);t.setTextSize(14);t.setTextColor(INK);pad(t,20,11);return t;
   }
  });
  return list;
 }

 private void sheet(String name,View view){
  showSheet(new AlertDialog.Builder(a).setTitle(name).setView(view).setNegativeButton("返回",null));
 }
 private void showSheet(AlertDialog.Builder builder){
  AlertDialog sheet=builder.create();sheets.add(sheet);
  sheet.setOnDismissListener(v->sheets.remove(sheet));sheet.show();
 }
 private void restart(){if(d.winner<0)confirm("重开",this::fresh);else fresh();}
 private void leave(){if(d.winner<0)confirm("离开",()->{dialog.dismiss();});else dialog.dismiss();}
 private void confirm(String action,Runnable yes){
  showSheet(new AlertDialog.Builder(a).setTitle(action+"本局练习？").setMessage("本局进度不会保存。")
      .setNegativeButton("继续练习",null).setPositiveButton(action,(v,i)->yes.run()));
 }

 private static String name(Duel.Card c){return TextUtils.isEmpty(c.title)?c.id:c.title;}
 private static String state(Duel.Card c){return c.state==2?"倒置":c.state==1?"横置":"竖置";}
 private static String kind(Duel.Card c){
  if("cx".equals(c.kind))return "高潮";
  return "event".equals(c.kind)||"ev".equals(c.kind)?"事件":"角色";
 }
 private static String jpColor(Duel.Card c){
  switch(color(c)){
   case "红":return "赤";
   case "绿":return "緑";
   case "蓝":return "青";
   case "无色":return "無色";
   default:return color(c);
  }
 }
 private static String jpTrigger(String icon){
  switch(icon){
   case "none":return "なし";
   case "double":return "ソウル +2";
   case "soul":return "ソウル +1";
   case "door":return "扉 · キャラ回収";
   case "gate0":return "門 · CX回収";
   case "gate":return "門 · ソウル +1、CX回収";
   case "book":return "本 · ドロー";
   case "choice":return "チョイス · ソウルアイコン付きキャラを手札かストックへ";
   case "treasure":return "宝 · 手札に戻し山札の上をストックに置いてよい";
   case "stock":case "stock1":return "袋 · 山札の上をストックに置いてよい"+(icon.endsWith("1")?"、ソウル +1":"");
   case "bounce":case "bounce1":return "風 · 相手のキャラを手札に戻してよい"+(icon.endsWith("1")?"、ソウル +1":"");
   case "unknown":return "未確認";
   default:return icon;
  }
 }
 private static String trigger(String icon){
  switch(icon){
   case "none":return "无";
   case "double":return "灵魂 +2";
   case "soul":return "灵魂 +1";
   case "door":return "扉 · 回收角色";
   case "gate0":return "门 · 回收高潮";
   case "gate":return "门 · 灵魂 +1，回收高潮";
   case "book":return "书 · 抽牌";
   case "choice":return "选 · 回收带魂图标角色或送入库存";
   case "treasure":return "宝 · 回手并可将牌顶放入库存";
   case "stock":case "stock1":return "袋 · 牌顶可放入库存"+(icon.endsWith("1")?"、魂 +1":"");
   case "bounce":case "bounce1":return "风 · 对方角色可回手"+(icon.endsWith("1")?"、魂 +1":"");
   case "unknown":return "未核验";
   default:return icon;
  }
 }
 private static String color(Duel.Card c){
  if(TextUtils.isEmpty(c.color))return "无色";
  switch(c.color.toLowerCase(Locale.ROOT)){
   case "red":case "r":case "赤":case "紅":case "红色":return "红";
   case "green":case "g":case "緑":case "綠":case "绿色":return "绿";
   case "blue":case "b":case "青":case "藍":case "蓝色":return "蓝";
   case "yellow":case "y":case "黄色":return "黄";
   default:return c.color;
  }
 }
 private static int tint(Duel.Card c){
  switch(color(c)){
   case "红":return 0xffff8582;
   case "绿":return 0xff59d49a;
   case "蓝":return 0xff75baff;
   case "黄":return 0xffffcd58;
   default:return FAINT;
  }
 }
 private TextView single(String text,int size,int color,boolean bold){
  TextView t=a.txt(text,size,color,bold);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);return t;
 }
 private TextView button(String text,int bg,int fg,Runnable go){
  TextView t=a.btn(text,bg,fg,go);t.setBackground(ripple(a.rounded(bg,9)));return t;
 }
 private GradientDrawable surface(int bg,int edge){
  GradientDrawable shape=a.rounded(bg,9);shape.setStroke(a.dp(1),edge);return shape;
 }
 private RippleDrawable ripple(GradientDrawable surface){
  return new RippleDrawable(ColorStateList.valueOf(0x332fbc91),surface,null);
 }
 private ScrollView scroll(View content){
  ScrollView v=new ScrollView(a);v.addView(content,MATCH_PARENT,WRAP_CONTENT);return v;
 }
 private void pad(View v,int x,int y){v.setPadding(a.dp(x),a.dp(y),a.dp(x),a.dp(y));}
}
