package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.*;
import android.content.ClipboardManager;
import android.graphics.*;
import android.net.Uri;
import android.text.*;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;
import static cn.m8.wsscan.MainActivity.*;

/** Native detail reader; the camera and live analyzer are detached while it is visible. */
final class CardPage {
 private final MainActivity a;
 final LinearLayout page;
 final TextView network;
 private final TextView previous,title,exit;
 private final LinearLayout panel;
 private final ScrollView scroll;
 private static final int PALE=0xffdeefe7;
 private static final class Visit {
  String id,reason;int y;
  Visit(String id,String reason,int y){this.id=id;this.reason=reason;this.y=y;}
 }
 private final Deque<Visit> trail=new ArrayDeque<>();
 private String reason;
 String shown="";
 private volatile int generation;

 CardPage(MainActivity activity){
  a=activity;
  page=a.row(true);page.setBackgroundColor(BG);page.setVisibility(View.GONE);
  LinearLayout bar=a.row(false);bar.setPadding(a.dp(10),a.dp(7),a.dp(10),a.dp(6));
  exit=a.btn("返回相机",MINT,BG,a::resumeCamera);a.add(bar,exit,0,0);
  previous=a.btn("上一张",0xff214a44,WHITE,this::back);a.add(bar,previous,0,6);
  title=a.txt("卡牌详情",16,WHITE,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
  title.setGravity(Gravity.CENTER);a.add(bar,title,1,4);
  a.add(bar,a.btn("查卡",0xff214a44,MINT,a::manual),0,4);page.addView(bar,-1,-2);
  network=a.txt("",12,MINT,false);network.setSingleLine();network.setEllipsize(TextUtils.TruncateAt.END);
  network.setPadding(a.dp(15),0,a.dp(12),a.dp(9));network.setOnClickListener(v->a.settings());page.addView(network,-1,-2);
  scroll=new ScrollView(a);scroll.setBackgroundColor(0xfff5faf7);
  panel=a.row(true);panel.setPadding(a.dp(17),a.dp(15),a.dp(17),a.dp(32));scroll.addView(panel,-1,-2);
  page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
 }
 void open(String id,String note){trail.clear();page.setVisibility(View.VISIBLE);show(id,note,0);}
 void close(){generation++;trail.clear();shown="";page.setVisibility(View.GONE);panel.removeAllViews();}
 void refresh(){if(!shown.isEmpty())show(shown,reason,scroll.getScrollY());}
 void back(){
  if(trail.isEmpty()){a.resumeCamera();return;}
  Visit visit=trail.removeLast();show(visit.id,visit.reason,visit.y);
 }
 private void jump(String target,String note){
  if(a.reader==null||target.equals(shown)||!a.reader.cards.containsKey(target))return;
  if(trail.size()>=48)trail.removeFirst();
  trail.addLast(new Visit(shown,reason,scroll.getScrollY()));show(target,note,0);
 }
 private void choices(List<String> ids,String label){
  if(ids.isEmpty())return;
  if(ids.size()==1){jump(ids.get(0),label);return;}
  String[] names=new String[ids.size()];
  for(int i=0;i<names.length;i++){
   String id=ids.get(i);JSONObject row=a.reader.cards.get(id);
   names[i]=Library.display(row)+"\n"+id+" · "+Library.text(row,"rare");
  }
  new AlertDialog.Builder(a).setTitle(label).setItems(names,(d,i)->jump(ids.get(i),label)).setNegativeButton("取消",null).show();
 }
 private void selectTitle(String title){if(a.reader!=null)choices(a.reader.links.choices(title),"关联卡牌");}
 private void heading(String label){
  TextView t=a.txt(label,13,TEAL,true);t.setPadding(0,a.dp(16),0,a.dp(6));panel.addView(t);
 }
 private void section(String label,String value,JSONObject card){
  if(value.isEmpty())return;
  heading(label);
  TextView body=a.txt(value,16,INK,false);body.setLineSpacing(a.dp(4),1.12f);body.setTextIsSelectable(true);
  if(card!=null){
   List<CardLinks.Quote> links=a.reader.links.links(shown,Library.text(card,"jp"),value);
   if(!links.isEmpty()){
    SpannableString text=new SpannableString(value);
    for(CardLinks.Quote q:links)text.setSpan(new ClickableSpan(){
     @Override public void onClick(View widget){selectTitle(q.title);}
     @Override public void updateDrawState(TextPaint p){p.setColor(TEAL);p.setUnderlineText(true);p.bgColor=0xffdcf3e8;}
    },q.start,q.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    body.setTextIsSelectable(false);body.setText(text);body.setMovementMethod(LinkMovementMethod.getInstance());
    body.setOnLongClickListener(v->{
     ClipboardManager clipboard=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
     clipboard.setPrimaryClip(ClipData.newPlainText(label,value));a.say("已复制卡文");return true;
    });
   }
  }
  panel.addView(body,-1,-2);
 }
 private void link(String label,Runnable go){
  TextView button=a.btn(label,PALE,TEAL,go);button.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=a.dp(5);panel.addView(button,p);
 }
 private void show(String id,String note,int y){
  JSONObject c=a.reader.cards.get(id);if(c==null)return;
  int token=++generation;shown=id;reason=note;panel.removeAllViews();
  exit.setText(a.room.active()?"返回卡组":"返回相机");
  previous.setVisibility(trail.isEmpty()?View.GONE:View.VISIBLE);title.setText(trail.isEmpty()?"卡牌详情":note);
  CardLinks index=a.reader.links;
  panel.addView(a.txt(id+"   ·   "+Library.text(c,"rare")+"   ·   "+note,13,TEAL,true));
  LinearLayout hero=a.row(false);hero.setPadding(0,a.dp(10),0,0);
  LinearLayout meta=a.row(true);
  art(hero,c,token);
  a.add(hero,meta,1,12);panel.addView(hero,-1,-2);
  TextView name=a.txt(Library.display(c),19,INK,true);name.setPadding(0,a.dp(6),0,a.dp(4));meta.addView(name);
  String jpName=Library.secondary(c);if(!jpName.isEmpty())meta.addView(a.txt(jpName,14,GRAY,false));
  String type=Library.text(c,"type"),color=Library.text(c,"color");
  String stats=type.equals("キャラ")?"角色    Lv."+c.optInt("level")+"    费用 "+c.optInt("cost")+"    攻击力 "+c.optInt("power")+"    魂伤 "+c.optInt("soul"):
               type.equals("イベント")?"事件    Lv."+c.optInt("level")+"    费用 "+c.optInt("cost"):
               type.equals("クライマックス")?"高潮（CX）":type;
  TextView stat=a.txt(stats,14,GRAY,true);stat.setPadding(0,a.dp(6),0,a.dp(3));meta.addView(stat);
  List<String> traits=new ArrayList<>();
  switch(color){
   case "red":traits.add("红色");break;case "green":traits.add("绿色");break;
   case "blue":traits.add("蓝色");break;case "yellow":traits.add("黄色");break;
  }
  JSONArray features=c.optJSONArray("features");
  if(features!=null)for(int i=0;i<features.length();i++){String f=features.optString(i);if(!f.isEmpty())traits.add("《"+f+"》");}
  if(!traits.isEmpty())meta.addView(a.txt(TextUtils.join("  ",traits),13,GRAY,false));
  List<String> arts=index.versions(id);
  LinearLayout options=a.row(false);options.setPadding(0,a.dp(10),0,0);
  a.add(options,a.btn(a.collection.favorite(id)?"★ 已收藏":"☆ 收藏",PALE,TEAL,()->{a.collection.toggle(a.reader,c);refresh();}),1,0);
  if(arts.size()>1)a.add(options,a.btn("切换异画 · "+arts.size(),PALE,TEAL,()->choices(arts,"异画版本")),1.2f,6);
  a.add(options,a.btn("术语",PALE,TEAL,()->Glossary.show(a)),.8f,6);
  panel.addView(options,-1,-2);
  LinearLayout deck=a.row(false);deck.setPadding(0,a.dp(6),0,0);
  TextView add=a.btn(a.collection.quickLabel(),TEAL,WHITE,()->a.collection.quickAdd(a.reader,c));
  add.setSingleLine();add.setEllipsize(TextUtils.TruncateAt.END);a.add(deck,add,1,0);
  if(a.collection.decks().length()>0)a.add(deck,a.btn("选组",PALE,TEAL,()->a.collection.add(a.reader,c)),0,6);
  a.add(deck,a.btn("我的卡组",PALE,TEAL,a.collection::show),0,6);panel.addView(deck,-1,-2);
  String zh=Library.text(c,"zh"),ai=Library.text(c,"ai"),jp=Library.text(c,"jp"),author=Library.text(c,"author");
  section("原站译文"+(author.isEmpty()?"":"  ·  "+author),zh,c);
  section("模型译文  ·  请以原文为准",ai,c);
  if(ai.isEmpty()&&zh.isEmpty()){
   if(c.optBoolean("factsOnly",false))section("公开卡号索引","仅供核对编号和组卡。未收录卡图、卡名或效果文本。",null);
   else if(jp.isEmpty())section("效果","暂无效果文本",null);
   else if(a.api.base.isEmpty()||a.api.offline)section("中文效果","本机卡文未收录译文。",null);
   else{section("中文效果","尚无译文，可向译卡簿请求翻译。",null);link("请求翻译此卡",()->a.translate(c));}
  }
  section("日文原文",jp,c);
  List<String> outgoing=index.from(id);
  if(!outgoing.isEmpty()){
   heading("关联卡牌 · "+outgoing.size());
   for(String k:outgoing){
    List<String> targets=index.choices(k);if(targets.isEmpty())continue;
    String first=targets.get(0);
    link(Library.display(a.reader.cards.get(first))+"  ·  "+(targets.size()==1?first:targets.size()+" 个卡号")+"  ›",()->selectTitle(k));
   }
  }
  Collection<String> incoming=index.to(id);
  if(!incoming.isEmpty()){
   heading("点名这张卡的卡牌 · "+incoming.size());
   if(incoming.size()>10)link("查看全部 "+incoming.size()+" 张  ›",()->choices(new ArrayList<>(incoming),"点名这张卡的卡牌"));
   else for(String source:incoming)link(Library.display(a.reader.cards.get(source))+"  ·  "+source+"  ›",()->jump(source,"关联卡牌"));
  }
  String source=Library.text(c,"source");
  section("收录来源",(source.isEmpty()?"BottleNeko":source)+" · "+Library.text(c,"pack"),null);
  if(!a.api.base.isEmpty()&&!a.api.offline)link("在译卡簿中打开  ↗",()->{
   if(!a.online())return;
   try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(a.api.web(id))));}catch(Exception e){a.say("未找到浏览器");}
  });
  scroll.scrollTo(0,0);scroll.post(()->{if(generation==token)scroll.scrollTo(0,y);});
 }

 private void art(LinearLayout row,JSONObject card,int token){
  String code=Library.text(card,"img");
  FrameLayout tile=new FrameLayout(a);tile.setBackground(a.rounded(0xffdeebe6,9));
  ImageView art=new ImageView(a);art.setScaleType(ImageView.ScaleType.FIT_CENTER);
  TextView message=a.txt("读取卡图…",12,GRAY,false);message.setGravity(Gravity.CENTER);
  message.setPadding(a.dp(6),a.dp(6),a.dp(6),a.dp(6));
  tile.addView(art,-1,-1);tile.addView(message,-1,-1);
  boolean wide="クライマックス".equals(Library.text(card,"type"));
  row.addView(tile,a.dp(wide?142:112),a.dp(wide?104:157));
  Endpoint e=a.api;String id=shown;
  a.diagnostics.execute(()->{
   try{
    if(token!=generation||a.isDestroyed()||e!=a.api)return;
    Bitmap bitmap=Artwork.get(a,e,code);
    a.runOnUiThread(()->{
     if(a.isDestroyed()||token!=generation)return;
     message.setVisibility(View.GONE);art.setImageBitmap(bitmap);
     art.setContentDescription(id+" 卡图 · 点击放大");
     art.setOnClickListener(v->{
      ImageView expanded=new ImageView(a);expanded.setAdjustViewBounds(true);
      expanded.setScaleType(ImageView.ScaleType.FIT_CENTER);expanded.setImageBitmap(bitmap);
      new AlertDialog.Builder(a).setTitle(id).setView(expanded).setNegativeButton("关闭",null).show();
     });
    });
   }catch(Exception ex){
    a.runOnUiThread(()->{
     if(a.isDestroyed()||token!=generation)return;
     message.setText((e.offline||e.base.isEmpty())?"本机未收录卡图\n可导入离线图包":"暂时没有卡图\n"+Endpoint.message(ex));
    });
   }
  });
 }
}
