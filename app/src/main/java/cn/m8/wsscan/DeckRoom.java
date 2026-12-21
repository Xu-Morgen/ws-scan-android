package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.*;
import android.content.ClipboardManager;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import static cn.m8.wsscan.MainActivity.*;

/** Local match reference. Keep the grid and its scroll/filters alive below the detail reader. */
final class DeckRoom extends LinearLayout {
 private static final int PAPER=0xfff3f8f5, PALE=0xffdeefe7, DARK=0xff214a44;
 private final MainActivity a;
 private final CollectionBook book;
 private final ExecutorService local=Executors.newSingleThreadExecutor();
 private final Map<String,JSONObject> rows=new HashMap<>();
 private final Map<String,Integer> series=new HashMap<>();
 private volatile int generation;
 private DeckGrid grid;
 private EditText query;
 private TextView note,mode,empty;
 private boolean editing,loading;
 private Library shelf;
 JSONObject current;
 private String filter="";
 private final ArrayList<TextView> chips=new ArrayList<>();

 DeckRoom(MainActivity app,CollectionBook book){
  super(app);a=app;this.book=book;
  setOrientation(VERTICAL);setBackgroundColor(PAPER);setVisibility(GONE);
 }
 boolean active(){return getVisibility()!=GONE;}
 boolean launchPinned(){
  int i=book.find(book.pinned());if(i<0)return false;
  display(book.decks().optJSONObject(i));return true;
 }
 private void hideKeyboard(){
  View v=a.getCurrentFocus();if(v==null)return;
  a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);v.clearFocus();
 }
 private void reset(){
  generation++;hideKeyboard();
  if(grid!=null)grid.dispose();
  removeAllViews();chips.clear();rows.clear();series.clear();shelf=null;current=null;grid=null;query=null;
  editing=false;loading=false;filter="";
 }
 void dispose(){reset();local.shutdownNow();artwork.shutdownNow();}
 void back(){
  if(current!=null){home();return;}
  reset();setVisibility(GONE);a.resumeCamera();
 }
 private LinearLayout bar(int color){
  LinearLayout b=a.row(false);b.setPadding(a.dp(10),a.dp(7),a.dp(10),a.dp(7));b.setBackgroundColor(color);
  addView(b,-1,-2);return b;
 }
 private void header(String name,boolean inside){
  a.leaveScanner();a.details.close();a.reader=null;setVisibility(VISIBLE);
  LinearLayout h=bar(BG);
  a.add(h,a.btn(inside?"卡组列表":"相机",DARK,MINT,this::back),0,0);
  TextView title=a.txt(name,18,WHITE,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
  title.setGravity(Gravity.CENTER);a.add(h,title,1,6);
  if(inside){
   a.add(h,a.btn("卡组码",MINT,BG,this::share),0,6);
   a.add(h,a.btn("更多",DARK,WHITE,this::more),0,5);
  }else a.add(h,a.btn("备份",DARK,WHITE,book::tools),0,6);
 }
 void home(){
  reset();header("我的卡组",false);
  LinearLayout buttons=bar(WHITE);
  a.add(buttons,a.btn("＋ 新建",TEAL,WHITE,()->book.create(null,null)),1,0);
  a.add(buttons,a.btn("导入卡组码",PALE,TEAL,this::paste),1.4f,6);
  a.add(buttons,a.btn("收藏夹",PALE,TEAL,book::favorites),1,6);
  LinearLayout battle=bar(PAPER);
  a.add(battle,a.btn("超辉夜姬  ·  预组与 AI 对战",DARK,MINT,()->DuelLobby.open(a,null)),1,0);
  a.add(battle,a.btn("单卡编译",PALE,TEAL,()->EffectAgent.single(a)),0,5);
  ScrollView scroll=new ScrollView(a);LinearLayout body=a.row(true);
  body.setPadding(a.dp(14),a.dp(15),a.dp(14),a.dp(18));scroll.addView(body,-1,-2);
  addView(scroll,new LayoutParams(-1,0,1));
  body.addView(a.btn("离线 AI 助手  ·  挑战与演示",PALE,TEAL,()->AssistantCenter.open(a)),-1,-2);
  JSONArray decks=book.decks();
  TextView hint=a.txt(decks.length()==0?"新建卡组后，点「查卡加牌」连续选牌。\n也可以从扫描详情加入，不限张数。":"点卡组按图查效果 · 长按可设为启动直达",14,GRAY,false);
  hint.setPadding(0,a.dp(12),0,a.dp(8));body.addView(hint,-1,-2);
  List<JSONObject> ordered=new ArrayList<>();
  for(int i=0;i<decks.length();i++)ordered.add(decks.optJSONObject(i));
  JSONObject recent=book.recent();
  ordered.sort(Comparator.comparingInt(d->book.pinned().equals(d.optString("name"))?0:d==recent?1:2));
  for(JSONObject d:ordered){
   String name=d.optString("name");JSONObject cards=d.optJSONObject("cards");
   LinearLayout item=a.row(false);item.setBackground(a.rounded(WHITE,14));
   item.setPadding(a.dp(15),a.dp(14),a.dp(12),a.dp(14));
   LinearLayout label=a.row(true);
   TextView t=a.txt(name,18,INK,true);t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);label.addView(t);
   String flag=book.pinned().equals(name)?"  ·  启动直达":d==recent?"  ·  最近使用":"";
   TextView sub=a.txt(summary(cards)+flag,13,GRAY,false);sub.setPadding(0,a.dp(5),0,0);label.addView(sub);
   a.add(item,label,1,0);a.add(item,a.txt(cards.length()==0?"去加牌  ›":"看图  ›",15,TEAL,true),0,8);
   item.setOnClickListener(v->display(d));
   item.setOnLongClickListener(v->{togglePin(name);home();return true;});
   LayoutParams lp=new LayoutParams(-1,-2);lp.topMargin=a.dp(8);body.addView(item,lp);
  }
 }
 private void togglePin(String name){
  boolean unpin=book.pinned().equals(name);book.pin(unpin?"":name);
  a.say(unpin?"启动时恢复相机":"下次启动直达「"+name+"」");
 }
 private void more(){
  JSONObject deck=current;String name=deck.optString("name");
  new AlertDialog.Builder(a).setTitle(name).setItems(new String[]{
    book.pinned().equals(name)?"取消启动直达":"设为启动直达","准备对局卡图","重命名","删除卡组"
  },(dlg,i)->{
   if(i==0)togglePin(name);
   if(i==1)prepareImages();
   if(i==2)rename(deck,name);
   if(i==3)new AlertDialog.Builder(a).setTitle("删除「"+name+"」？").setMessage("仅删除这副卡组，不影响收藏及其他卡组。")
      .setPositiveButton("删除",(w,k)->{book.remove(deck);home();}).setNegativeButton("取消",null).show();
  }).show();
 }
 private void rename(JSONObject deck,String old){
  EditText input=new EditText(a);input.setSingleLine();input.setText(old);input.selectAll();
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("重命名").setView(input).setPositiveButton("保存",null).setNegativeButton("取消",null).show();
  dlg.getButton(-1).setOnClickListener(v->{
   String name=input.getText().toString().trim();
   if(name.equals(old)){dlg.dismiss();return;}
   if(name.isEmpty()||name.length()>100||book.find(name)>=0){input.setError("请用未重复的名称，限 100 字");return;}
   try{
    deck.put("name",name);if(old.equals(book.pinned()))book.pin(name);
    book.save();dlg.dismiss();display(deck);
   }catch(JSONException ex){input.setError("重命名失败");}
  });
 }
 private JSONObject cards(){return current.optJSONObject("cards");}
 int count(String id){return current==null?0:cards().optInt(id);}
 private String summary(JSONObject cards){return cards.length()+" 种 · "+CollectionBook.total(cards)+" 张";}
 void display(JSONObject deck){
  reset();current=deck;book.select(deck);header(deck.optString("name"),true);
  LinearLayout actions=bar(WHITE);
  a.add(actions,a.btn("＋ 查卡加牌",TEAL,WHITE,this::choose),0,0);
  note=a.txt("",13,INK,true);note.setGravity(Gravity.CENTER);a.add(actions,note,1,3);
  mode=a.btn("编辑",PALE,TEAL,()->{editing=!editing;mode.setText(editing?"完成":"编辑");render();});a.add(actions,mode,0,3);
  LinearLayout match=bar(PAPER);
  a.add(match,a.btn("AI 对战",DARK,MINT,()->DuelLobby.open(a,current)),1,0);
  a.add(match,a.btn("离线 AI 助手",PALE,TEAL,()->{hideKeyboard();AssistantCenter.open(a);}),1.35f,5);
  a.add(match,a.btn("卡效助手",PALE,TEAL,()->EffectAgent.open(a,current)),1,5);
  LinearLayout search=bar(PAPER);search.setPadding(a.dp(10),a.dp(6),a.dp(10),0);
  query=new EditText(a);query.setHint("搜卡名、卡号或效果");query.setSingleLine();query.setTextSize(15);
  query.setBackground(a.rounded(WHITE,10));query.setPadding(a.dp(12),a.dp(10),a.dp(8),a.dp(10));
  query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  query.setOnEditorActionListener((v,key,e)->{hideKeyboard();return true;});
  a.add(search,query,1,0);a.add(search,a.btn("清除",PAPER,TEAL,()->{filter="";query.setText("");hideKeyboard();}),0,2);
  LinearLayout filters=bar(PAPER);
  for(String f:new String[]{"全部","0","1","2","3","事件","高潮"}){
   String key=f.equals("全部")?"":f;
   TextView chip=a.btn(f,PAPER,TEAL,()->{filter=key.equals(filter)?"":key;hideKeyboard();render();grid.setSelection(0);});
   chip.setTag(key);chip.setPadding(0,a.dp(5),0,a.dp(5));chip.setMinHeight(a.dp(34));
   if(f.length()==1)chip.setContentDescription("等级 "+f);
   a.add(filters,chip,f.length()==1?1:1.35f,chips.isEmpty()?0:4);chips.add(chip);
  }
  empty=a.txt("",15,GRAY,false);empty.setGravity(Gravity.CENTER);empty.setPadding(a.dp(12),a.dp(32),a.dp(12),0);addView(empty,-1,-2);
  grid=new DeckGrid(a,this::open,this::change);addView(grid,new LayoutParams(-1,0,1));
  query.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int st,int n,int t){}
   public void onTextChanged(CharSequence s,int st,int n,int t){}
   public void afterTextChanged(Editable s){if(grid!=null){render();grid.setSelection(0);}}
  });
  setFocusableInTouchMode(true);requestFocus();
  refreshRows();
 }
 private void choose(){
  hideKeyboard();Library initial=shelf!=null?shelf:a.lib;
  if(initial==null||initial.cards.isEmpty())try{initial=DuelLobby.practice(a);}catch(Exception e){a.say("请先安装基础卡文包");return;}
  new CardSearch(a,initial,()->{filter="";query.setText("");render();grid.setSelection(Math.max(0,cards().length()-1));},
    (lib,card)->{
     book.addTo(current,lib,card,false);
     String id=card.optString("id");rows.put(id,card);series.put(id,lib.sid);shelf=lib;
    });
 }
 private void change(String id,int delta){
  if(delta==0&&count(id)>1){
   new AlertDialog.Builder(a).setTitle("移出全部 "+count(id)+" 张？").setMessage(id+"\n"+Library.display(rows.getOrDefault(id,book.meta(id))))
     .setPositiveButton("移出",(d,i)->{book.change(current,id,0);render();}).setNegativeButton("取消",null).show();return;
  }
  if(book.change(current,id,delta))render();
 }
 private boolean matches(JSONObject card,String id,String q){
  String type=Library.text(card,"type");
  switch(filter){
   case "事件":if(!"イベント".equals(type))return false;break;
   case "高潮":if(!"クライマックス".equals(type))return false;break;
   case "":break;
   default:if("クライマックス".equals(type)||card.optInt("level",-1)!=Integer.parseInt(filter))return false;
  }
  if(q.isEmpty()||id.toLowerCase(Locale.ROOT).contains(q))return true;
  for(String field:new String[]{"name","title","tw","zh","ai","jp","features"})
   if(Library.text(card,field).toLowerCase(Locale.ROOT).contains(q))return true;
  return false;
 }
 private void render(){
  if(current==null)return;
  JSONObject counts=cards();List<String> visible=new ArrayList<>();
  String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);
  for(Iterator<String> it=counts.keys();it.hasNext();){
   String id=it.next();JSONObject card=rows.get(id);if(card==null)card=book.meta(id);
   if(matches(card,id,q))visible.add(id);
  }
  for(TextView t:chips){
   boolean on=filter.equals(t.getTag());t.setBackground(a.rounded(on?TEAL:PALE,9));t.setTextColor(on?WHITE:TEAL);
  }
  note.setText(visible.size()==counts.length()?summary(counts):"找到 "+visible.size()+" / "+counts.length()+" 种");
  empty.setVisibility(visible.isEmpty()?VISIBLE:GONE);
  empty.setText(counts.length()==0?"点「查卡加牌」连续添加卡牌\n也可以在卡牌详情一键加入":loading?"读取本机卡文…":"没有匹配的卡牌，试试清除筛选");
  grid.render(visible,rows,counts,editing);
 }

 /** Resolve only locally known ids. The sender's series numbers are lookup hints, never paths or URLs. */
 private static final class Resolved {
  final Map<String,JSONObject> cards=new HashMap<>();
  final Map<String,Integer> sids=new HashMap<>();
 }
 private Resolved resolve(Set<String> ids,Map<String,Integer> hints,int token){
  Resolved out=new Resolved();
  if(ids.isEmpty())return out;
  Set<Integer> known=new LinkedHashSet<>();JSONArray cat=a.catalog;
  for(int i=0;i<cat.length();i++){
   JSONObject s=cat.optJSONObject(i);if(s!=null&&s.optInt("count")>0)known.add(s.optInt("id"));
  }
  if(!Library.file(a,175,".json").isFile()&&ids.stream().anyMatch(id->id.startsWith("CPK/WE53-")))try{
   Library index=DuelLobby.practice(a);
   for(String id:ids)if(index.cards.containsKey(id)){out.cards.put(id,index.cards.get(id));out.sids.put(id,175);}
  }catch(Exception ignored){}
  Set<Integer> order=new LinkedHashSet<>(hints.values());order.retainAll(known);order.addAll(known);
  for(int sid:order){
   if(generation!=token||out.cards.size()==ids.size())break;
   try{
    JSONArray list=Library.rows(a,sid);
    for(int i=0;i<list.length();i++){
     JSONObject card=list.getJSONObject(i);String id=card.getString("id");
     if(ids.contains(id)&&!out.cards.containsKey(id)){out.cards.put(id,card);out.sids.put(id,sid);}
    }
   }catch(Exception ignored){/* keep card number even if the text package is missing */}
  }
  return out;
 }
 private void refreshRows(){
  int token=++generation;
  Set<String> ids=new LinkedHashSet<>();Map<String,Integer> hints=new LinkedHashMap<>();
  for(Iterator<String> it=cards().keys();it.hasNext();){
   String id=it.next();if(rows.containsKey(id)&&rows.get(id).has("jp"))continue;
   ids.add(id);rows.put(id,book.meta(id));int sid=book.sid(id);if(sid!=Integer.MIN_VALUE){hints.put(id,sid);series.put(id,sid);}
  }
  loading=!ids.isEmpty();render();if(!loading)return;
  local.execute(()->{
   Resolved found=resolve(ids,hints,token);
   a.runOnUiThread(()->{
    if(a.isDestroyed()||generation!=token)return;
    loading=false;rows.putAll(found.cards);series.putAll(found.sids);
    boolean changed=false;
    for(String id:found.cards.keySet()){
     if(count(id)>0&&(book.sid(id)!=series.get(id)||!book.meta(id).has("img"))){
      try{book.remember(series.get(id),rows.get(id));changed=true;}catch(JSONException ignored){}
     }
    }
    if(changed)book.save();render();
   });
  });
 }
 void returnFromCard(){
  setVisibility(VISIBLE);if(current!=null)refreshRows();else home();
 }
 private void open(String id){
  hideKeyboard();
  if(rows.containsKey(id)&&rows.get(id).optBoolean("practice")){
   new AlertDialog.Builder(a).setTitle(id).setMessage(Library.display(rows.get(id))+"\n练习索引 · 在资源中安装 CPK 基础卡文可查看正式卡名和卡效。").setPositiveButton("返回",null).show();return;
  }
  Integer sid=series.get(id);
  if(sid==null){a.say(loading?"正在读取本机卡文":"未收录 "+id+"，请更新基础卡文包");return;}
  if(shelf!=null&&shelf.sid==sid&&shelf.cards.containsKey(id)){a.open(shelf,id,"卡组查阅");return;}
  int token=generation;
  local.execute(()->{
   try{
    Library lib=Library.reference(a,sid);
    if(!lib.cards.containsKey(id))throw new java.io.IOException();
    a.runOnUiThread(()->{
     if(generation!=token||a.isDestroyed()||a.reader!=null)return;
     shelf=lib;a.open(lib,id,"卡组查阅");
    });
   }catch(Exception ex){a.runOnUiThread(()->{if(generation==token)a.say("请更新卡文包后重试");});}
  });
 }
 private void prepareImages(){
  if(loading){a.say("请等本机卡文加载完成");return;}
  if(cards().length()==0){a.say("先加入要查的卡牌");return;}
  Map<String,String> picture=new LinkedHashMap<>();
  for(Iterator<String> it=cards().keys();it.hasNext();){
   String id=it.next();JSONObject card=rows.get(id);
   picture.put(id,card==null?"":Library.text(card,"img"));
  }
  Endpoint endpoint=a.api;
  boolean localOnly=endpoint.offline||endpoint.base.isEmpty();
  String prompt=localOnly?"仅检查本机能否显示本组卡图，不连接网络。":"优先检查本地图片，再从已配置的译卡簿逐张补齐缺图。只请求卡图，不上传卡组名、数量或照片。";
  new AlertDialog.Builder(a).setTitle("准备对局卡图 · "+picture.size()+" 种")
   .setMessage(prompt+"\n\n已下载图片存入应用缓存，空间紧张时旧图可能被淘汰。长期离线使用可安装系列卡图包。")
   .setPositiveButton(localOnly?"检查":"开始",(w,k)->cache(picture,endpoint)).setNegativeButton("取消",null).show();
 }
 private final ExecutorService artwork=Executors.newSingleThreadExecutor();
 private void cache(Map<String,String> images,Endpoint endpoint){
  AlertDialog progress=new AlertDialog.Builder(a).setTitle("准备对局卡图").setMessage("正在检查本组卡图…")
    .setNegativeButton("停止",null).show();
  java.util.concurrent.atomic.AtomicBoolean stop=new java.util.concurrent.atomic.AtomicBoolean();
  progress.setOnDismissListener(d->stop.set(true));
  artwork.execute(()->{
   List<String> missing=new ArrayList<>();
   int n=0;
   for(Map.Entry<String,String> entry:images.entrySet()){
    if(stop.get()||a.isDestroyed()||endpoint!=a.api||Thread.currentThread().isInterrupted())return;
    String code=entry.getValue();
    try{
     if(Artwork.local(a,code)==null){
      if(!endpoint.offline&&!endpoint.base.isEmpty())Artwork.get(a,endpoint,code);
      if(Artwork.local(a,code)==null)missing.add(entry.getKey());
     }
    }catch(Exception ex){missing.add(entry.getKey());}
    int checked=++n;
    if(n<10||n%10==0)a.runOnUiThread(()->{
     if(progress.isShowing())progress.setMessage("已检查 "+checked+" / "+images.size()+" 种");
    });
   }
   a.runOnUiThread(()->{
    if(!progress.isShowing()||a.isDestroyed())return;
    String result="本机可显示 "+(images.size()-missing.size())+" / "+images.size()+" 种卡图。";
    if(!missing.isEmpty())result+="\n缺图仍可点卡名查效果。\n"+TextUtils.join("\n",missing.subList(0,Math.min(20,missing.size())))+(missing.size()>20?"\n…":"");
    progress.setMessage(result);progress.getButton(-2).setText("完成");
    if(grid!=null){grid.retryMissing();render();}
   });
  });
 }
 void copyCode(String code){
  try{a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("WS 卡组码",code));a.say("已复制卡组码");}
  catch(Exception e){a.say("复制失败，请稍后重试");}
 }
 private void share(){
  try{
   String code=book.code(current);
   if(code.length()>240000){a.say("卡组码过长，请使用卡册 JSON 备份");return;}
   TextView content=a.txt(code,13,INK,false);content.setTextIsSelectable(true);
   content.setPadding(a.dp(18),a.dp(8),a.dp(18),a.dp(10));content.setMaxLines(5);
   new AlertDialog.Builder(a).setTitle("卡组码 · "+summary(cards()))
    .setMessage("只分享这副卡组的名称、卡号、系列和数量，不含卡图。另一台 WS 识卡可离线导入。")
    .setView(content).setPositiveButton("复制卡组码",(d,i)->copyCode(code)).setNeutralButton("分享",(d,i)->{
     Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,code);
     try{a.startActivity(Intent.createChooser(send,"分享卡组码"));}catch(Exception ex){a.say("请改用复制卡组码");}
    }).setNegativeButton("关闭",null).show();
  }catch(Exception ex){a.say("生成失败，请检查卡组名称和卡号");}
 }
 private void paste(){
  if(book.decks().length()>=100){a.say("已达到本机卡组数量上限");return;}
  EditText input=new EditText(a);input.setMinLines(2);input.setMaxLines(5);input.setHint("在这里粘贴 WSD1: 开头的卡组码");
  input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("导入卡组码").setView(input)
   .setPositiveButton("预览",null).setNeutralButton("粘贴",null).setNegativeButton("取消",null).show();
  dlg.getButton(-3).setOnClickListener(v->{
   ClipData clip=a.getSystemService(ClipboardManager.class).getPrimaryClip();
   if(clip==null||clip.getItemCount()==0||clip.getItemAt(0).getText()==null){input.setError("剪贴板没有文字");return;}
   input.setText(clip.getItemAt(0).getText().toString());input.setError(null);
  });
  int token=++generation;dlg.setOnDismissListener(d->{if(generation==token)generation++;});
  dlg.getButton(-1).setOnClickListener(v->{
   String raw=input.getText().toString();
   input.setError(null);input.setEnabled(false);dlg.getButton(-3).setEnabled(false);v.setEnabled(false);dlg.getButton(-1).setText("读取中…");
   local.execute(()->{
    try{
     DeckCode code=DeckCode.decode(raw);
     Resolved found=resolve(code.counts.keySet(),code.sids,token);
     a.runOnUiThread(()->{
      if(generation!=token||!dlg.isShowing()||a.isDestroyed())return;
      dlg.dismiss();preview(code,found.sids,found.cards);
     });
    }catch(Exception ex){a.runOnUiThread(()->{
     if(!dlg.isShowing()||a.isDestroyed())return;
     input.setEnabled(true);dlg.getButton(-3).setEnabled(true);v.setEnabled(true);dlg.getButton(-1).setText("预览");
     input.setError("卡组码无效或不完整，请重新复制");input.requestFocus();
    });}
   });
  });
 }
 void preview(DeckCode code,Map<String,Integer> resolved,Map<String,JSONObject> localCards){
  String candidate=code.name;
  for(int i=2;book.find(candidate)>=0;i++){
   String suffix=" ("+i+")";int limit=Math.min(100-suffix.length(),code.name.length());
   if(Character.isHighSurrogate(code.name.charAt(limit-1)))limit--;
   candidate=code.name.substring(0,limit)+suffix;
  }
  String name=candidate;
  long total=0;StringBuilder lines=new StringBuilder();
  for(Map.Entry<String,Integer> item:code.counts.entrySet()){
   String id=item.getKey();total+=item.getValue();JSONObject card=localCards.get(id);
   lines.append("\n").append(item.getValue()).append(" × ").append(id).append("  ").append(card==null?"本机未收录":Library.display(card));
  }
  int missing=code.counts.size()-localCards.size();
  new AlertDialog.Builder(a).setTitle("导入为「"+name+"」？")
   .setMessage(code.counts.size()+" 种 · "+total+" 张。仅新增，不替换原卡组。"+(missing>0?"\n"+missing+" 种未收录，保留卡号及数量。":"")+"\n"+lines)
   .setPositiveButton("确认导入",(d,i)->{
    try{
     JSONObject added=book.append(name,code,resolved,localCards);
     display(added);a.say("已新增「"+name+"」");
    }catch(Exception ex){a.say("未能导入，请检查卡组数量");}
   }).setNegativeButton("取消",null).show();
 }
}
