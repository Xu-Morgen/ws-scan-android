package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import java.util.*;
import org.json.*;
import static cn.m8.wsscan.MainActivity.*;

/** Explicit, card-scoped compilation and review. A battle never requests effect changes. */
final class EffectAgent {
 private static final String STORE="effect-agent-v1";
 private static SharedPreferences prefs(Context ctx){return ctx.getSharedPreferences(STORE,Context.MODE_PRIVATE);}
 private static String text(JSONObject c,String key){
  Object value=c.opt(key);return value instanceof String?(String)value:null;
 }
 private static EffectAgentRule match(JSONObject c){
  if(c==null||c.has("factsOnly")&&!Boolean.FALSE.equals(c.opt("factsOnly")))return null;
  String jp=text(c,"jp");
  if("".equals(jp)){
   // Some legacy resources ship blank JP for every card. Never infer vanilla from missing data.
   String image=text(c,"img");if(image==null||!Artwork.valid(image))return null;
   for(String k:new String[]{"zh","ai","offlineTranslation"})
    if(!Library.text(c,k).matches("(?:-|无|\\(无效果\\))?"))return null;
  }
  JSONArray extra=new JSONArray();
  for(String key:new String[]{"features","rare","img","trigger","triggers","triggerIcons"}){
   extra.put(c.has(key));extra.put(c.opt(key));
  }
  return EffectAgentRule.match(text(c,"id"),text(c,"title"),jp,text(c,"type"),text(c,"color"),
   c.opt("level"),c.opt("cost"),c.opt("power"),c.opt("soul"),extra.toString());
 }
 private static int checked(Context ctx,EffectAgentRule rule){
  if(rule==null)return -1;
  try{return rule.reviewed(prefs(ctx).getString("ok."+rule.id,null));}
  catch(ClassCastException malformed){return -1;}
 }
 static String approved(Context ctx,JSONObject card){
  EffectAgentRule r=match(card);
  return checked(ctx,r)<0?null:r.rule;
 }
 static int trigger(Context ctx,JSONObject card){return checked(ctx,match(card));}

 private static EditText field(MainActivity a,LinearLayout box,String label,String hint,String value){
  box.addView(a.txt(label,14,INK,true));
  EditText input=new EditText(a);input.setSingleLine();
  input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  input.setHint(hint);input.setText(value);input.setTextSize(15);box.addView(input,-1,-2);
  return input;
 }
 static EffectAgentClient configured(Context a){
  SharedPreferences p=prefs(a);
  return new EffectAgentClient(p.getString("host",""),p.getString("path","/v1/chat/completions"),p.getString("model",""));
 }
 static void single(MainActivity a){
  LinearLayout box=a.row(true);box.setPadding(a.dp(20),a.dp(10),a.dp(20),0);
  EditText id=field(a,box,"卡号 · 不必先建卡组","NJ/WE11-07","");
  box.addView(a.txt("从本机已安装的基础卡文读取日文和数值。超辉夜姬使用 #175 效果包。没有基础卡文时可用草稿试编，不能直接入库。",14,GRAY,false));
  AlertDialog form=new AlertDialog.Builder(a).setTitle("单卡编译").setView(box)
   .setPositiveButton("读取卡号",null).setNeutralButton("手输草稿",null).setNegativeButton("取消",null).show();
  form.getButton(-3).setOnClickListener(v->draft(a,id.getText().toString().trim()));
  form.getButton(-1).setOnClickListener(v->{
   String code=id.getText().toString().trim();
   if(code.regionMatches(true,0,"CPK/",0,4)){a.say("CPK 请下载 #175 效果包");return;}
   if(!EffectAgentRule.eligibleId(code)){a.say("请输入完整卡号，注意大小写");return;}
   try{
    JSONObject cards=new JSONObject().put(code,1);
    form.dismiss();open(a,new JSONObject().put("name",code).put("cards",cards));
   }catch(JSONException invalid){a.say("卡号无效");}
  });
 }
 static void draft(MainActivity a,String code){
  LinearLayout box=a.row(true);ScrollView scroll=new ScrollView(a);scroll.addView(box);
  box.setPadding(a.dp(20),a.dp(10),a.dp(20),0);
  box.addView(a.txt("角色草稿 · 只供预览，不替换已装卡文，不写入对战库。",14,TEAL,true));
  EditText id=field(a,box,"卡号","例 TEST/W01-001",code);
  EditText title=field(a,box,"卡名","原名","");
  EditText color=field(a,box,"颜色","red / green / blue / yellow","");
  EditText panel=field(a,box,"等级  费用  力量  魂（空格分隔）","0 0 1000 1","");
  EditText jp=field(a,box,"日文原文 · 每条能力一行","请粘贴完整原文","");
  jp.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);jp.setSingleLine(false);jp.setMinLines(3);
  AlertDialog form=new AlertDialog.Builder(a).setTitle("试编手输卡牌").setView(scroll)
    .setPositiveButton("预览并配置模型",null).setNegativeButton("取消",null).show();
  form.getButton(-1).setOnClickListener(v->{
   EffectAgentRule r;
   try{
    String[] n=panel.getText().toString().trim().split("\\s+");
    if(n.length!=4||jp.getText().length()==0)throw new IllegalArgumentException();
    r=EffectAgentRule.match(id.getText().toString().trim(),title.getText().toString().trim(),jp.getText().toString(),
      "キャラ",color.getText().toString().trim(),Integer.valueOf(n[0]),Integer.valueOf(n[1]),Integer.valueOf(n[2]),Integer.valueOf(n[3]),"draft");
    if(r==null)throw new IllegalArgumentException();
   }catch(IllegalArgumentException invalid){a.say("卡号、面板或完整日文不符合支持范围，未发送");return;}
   try{open(a,new JSONObject().put("name","草稿 · "+r.id).put("cards",new JSONObject().put(r.id,1)),r);}
   catch(JSONException invalid){a.say("草稿无效");}
  });
 }
 static void open(MainActivity a,JSONObject deck){open(a,deck,null);}
 private static void open(MainActivity a,JSONObject deck,EffectAgentRule draft){
  if(a.busy){a.say("请等待当前操作完成");return;}
  JSONObject cards=deck==null?null:deck.optJSONObject("cards");
  if(cards==null||cards.length()==0||cards.length()>50){a.say("请选择 1–50 种卡号的卡组");return;}
  SharedPreferences p=prefs(a);
  ScrollView scroll=new ScrollView(a);LinearLayout box=a.row(true);
  box.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(8));scroll.addView(box,-1,-2);
  box.addView(a.txt(deck.optString("name")+" · "+cards.length()+" 种\n仅连接可信本机或内网。支持 OpenAI 兼容接口或 Homepage。请勿填写密钥。",14,INK,false));
  EditText host=field(a,box,"服务地址（不含路径）","http://127.0.0.1:8080",p.getString("host",""));
  EditText path=field(a,box,"接口路径","/v1/chat/completions",p.getString("path","/v1/chat/completions"));
  EditText model=field(a,box,"模型 ID","本地模型名称",p.getString("model",""));
  box.addView(a.btn("填入 Homepage · AI 机 IQ3 路径和模型",0xffdeefe7,TEAL,()->{
   path.setText(EffectAgentClient.HOME_PATH);model.setText(LocalModel.AI_MODEL);host.requestFocus();
   a.say("填写 Homepage 内网地址，不是 AI 机回环端口");
  }),-1,-2);
  box.addView(a.txt("先匹配通用函数。核对只补全效果包里的待核对卡，不代替下载，也不能解锁未收录卡。卡文不完整、CPK 和不支持的组合不发。先保存设置供混合对战用。",13,GRAY,false));
  if(draft!=null)box.addView(a.txt("草稿 · "+draft.panel+"\n"+draft.jp,14,INK,false));
  if(a.api.offline)box.addView(a.txt("仅离线模式：可查看、撤销，不可调用模型。",14,TEAL,true));
  box.addView(a.btn("本地编译 · 不调用模型",0xffdeefe7,TEAL,()->{
   Job job=new Job(a,cards,null);job.draft=draft;job.compileLocal=true;job.start();
  }),-1,-2);
  if(draft==null)box.addView(a.btn("查看 / 撤销本组已核对规则",0xffdeefe7,TEAL,()->new Job(a,cards,null).start()),-1,-2);
  AlertDialog form=new AlertDialog.Builder(a).setTitle("卡效助手 · 本地模型").setView(scroll)
    .setPositiveButton("AI 三次复核",null).setNeutralButton("保存设置",null).setNegativeButton("关闭",null).show();
  form.getButton(-1).setEnabled(!a.api.offline);
  View.OnClickListener submit=v->{
   EffectAgentClient config;
   try{config=new EffectAgentClient(host.getText().toString().trim(),path.getText().toString().trim(),model.getText().toString().trim());}
   catch(IllegalArgumentException bad){a.say(bad.getMessage());return;}
   if(v==form.getButton(-3)){
    p.edit().putString("host",config.origin).putString("path",config.path).putString("model",config.model).apply();
    a.say("设置已保存至本机 · 未联网");return;
   }
   new AlertDialog.Builder(a).setTitle("AI 复核 · 最多 "+(cards.length()*3)+" 次请求")
    .setMessage(config.origin+config.path+"\n"+config.model+"\n\n仅对可完整编译且未人工核对的卡发送面板和日文效果，不发送卡号。相同面板和原文仅复核一组；可能暴露卡组构成。三次回复都必须与本地编译完全一致。HTTP 为明文。不发送照片、卡图、卡组名或账号信息。"+(config.homepage?"Homepage 会记录请求和回复，按需加载模型。":"仅使用可信服务。"))
    .setPositiveButton("确认运行",(d,i)->{Job job=new Job(a,cards,config);job.draft=draft;job.start();}).setNegativeButton("取消",null).show();
  };
  form.getButton(-1).setOnClickListener(submit);form.getButton(-3).setOnClickListener(submit);
 }
 private static final class Entry {
  final String id;
  EffectAgentRule rule;
  int sid;
  String image;
  boolean candidate,found;
  String status="未收录 · 请安装卡文";
  Entry(String id){this.id=id;}
 }
 private static final class Job {
  final MainActivity a;
  final Endpoint policy;
  final EffectAgentClient client;
  final Map<String,Entry> entries=new LinkedHashMap<>();
  final Set<Integer> shelves=new LinkedHashSet<>();
  EffectAgentRule draft;
  boolean compileLocal;
  volatile boolean cancelled;
  AlertDialog progress;
  final LifecycleEventObserver lifecycle=(owner,event)->{
   if(event==Lifecycle.Event.ON_PAUSE)cancel();
  };
  Job(MainActivity a,JSONObject cards,EffectAgentClient client){
   this.a=a;this.client=client;policy=a.api;
   Set<Integer> known=new LinkedHashSet<>();
   for(int i=0;i<a.catalog.length();i++){
    JSONObject row=a.catalog.optJSONObject(i);
    if(row!=null&&row.optInt("count")>0)known.add(row.optInt("id"));
   }
   for(Iterator<String> it=cards.keys();it.hasNext();){
    String id=it.next();Entry e=new Entry(id);entries.put(id,e);
    int sid=a.collection.sid(id);
    if(sid==Library.CPK||id.regionMatches(true,0,"CPK/",0,4)){e.found=true;e.status="CPK · 请安装 #175 效果包";}
    else if(!EffectAgentRule.eligibleId(id)){e.found=true;e.status="不支持此卡号";}
    else if(known.contains(sid))shelves.add(sid);
   }
   shelves.addAll(known);shelves.remove(Library.CPK);
  }
  boolean enabled(){return !cancelled&&!a.isDestroyed()&&!a.isFinishing()&&
    (client==null||a.onScreen&&a.api==policy&&!policy.offline);}
  void cancel(){
   if(cancelled)return;
   cancelled=true;
   if(client!=null&&!a.diagnostics.isShutdown())a.diagnostics.execute(client::stop);
  }
  void start(){
   if(!enabled()||a.busy){a.say("离线或当前操作未完成");return;}
   a.busy=true;
   progress=new AlertDialog.Builder(a).setTitle("卡效助手").setMessage("读取本机卡文…")
    .setNegativeButton("停止",(d,i)->cancel()).setOnCancelListener(d->cancel()).show();
   a.getLifecycle().addObserver(lifecycle);
   a.net.execute(()->{
    boolean success=false;
    try{
     resolve();
     if(compileLocal){
      for(Entry e:entries.values())if(e.rule!=null&&checked(a,e.rule)<0){
       e.candidate=true;e.status=draft==null?"本地编译 · 待人工核对":"本地草稿 · 仅预览";
      }
     }else if(client!=null)nominate();
     success=true;
    }
    catch(Exception invalid){/* Fail closed, never print untrusted server text. */}
    finally{
     boolean finished=success;
     a.runOnUiThread(()->{
      a.busy=false;a.getLifecycle().removeObserver(lifecycle);
      if(a.isDestroyed()||a.isFinishing())return;
      progress.dismiss();
      if(!enabled())a.say("已停止 · 未保存候选");
      else if(!finished)a.say("读取失败 · 未保存候选");
      else results();
     });
    }
   });
  }
  void resolve(){
   if(draft!=null){Entry e=entries.get(draft.id);e.rule=draft;e.found=true;e.status="草稿";return;}
   // Resolve installed rows like DeckRoom; never use imported deck metadata as card text.
   for(int sid:shelves){
    if(!enabled())return;
    boolean done=true;for(Entry e:entries.values())if(!e.found){done=false;break;}
    if(done)break;
    JSONArray rows;
    try{rows=Library.rows(a,sid);}catch(Exception unavailable){continue;}
    Set<String> seen=new HashSet<>();
    for(int i=0;i<rows.length();i++){
     JSONObject c=rows.optJSONObject(i);if(c==null)continue;
     Entry e=entries.get(text(c,"id"));if(e==null)continue;
     if(e.found){
      if(seen.contains(e.id)){e.rule=null;e.status="同系列卡号重复";}
      continue;
     }
     seen.add(e.id);e.found=true;e.rule=match(c);e.sid=sid;e.image=text(c,"img");
     e.status=e.rule==null?"资料不足或白名单外":"未核对";
    }
   }
  }
  void nominate()throws Exception{
   int index=0;
   boolean failed=false;
   Map<String,Boolean> cache=new HashMap<>();
   for(Entry e:entries.values()){
    if(!enabled())return;
    index++;
    EffectAgentRule r=e.rule;
    if(r==null||checked(a,r)>=0)continue;
    if(failed){e.status="服务不可用 · 未发送";continue;}
    String line=index+" / "+entries.size()+" · "+r.id;
    String key=r.panel+"\n"+r.jp;
    try{
     if(!cache.containsKey(key)){
      boolean agree=true;
      for(int i=0;i<3;i++){
       if(!enabled())return;
       String label=line+" · 复核 "+(i+1)+"/3";
       a.runOnUiThread(()->{if(enabled())progress.setMessage(label);});
       String raw=LocalModel.complete(client,EffectAgentJson.request(client.model,r,client.homepage,i),this::enabled);
       agree&=r.acceptsManaged(raw);
      }
      cache.put(key,agree);
     }
     e.candidate=Boolean.TRUE.equals(cache.get(key));
     e.status=e.candidate?(draft==null?"三次一致 · 待人工核对":"三次一致 · 仅预览"):"复核不一致或指令不符 · 已拦截";
    }catch(java.io.IOException failure){
     failed=true;e.status=client.homepage?"请求失败 · 请确认 Homepage 中模型在线且空闲":"请求失败 · 检查地址、路径及模型";
    }
   }
  }
  void results(){
   Entry[] items=entries.values().toArray(new Entry[0]);
   ArrayAdapter<String> labels=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1);
   Runnable refresh=()->{
    labels.clear();
    for(Entry e:items){
     int n=checked(a,e.rule);
     labels.add((e.id.matches("[A-Za-z0-9]+/[A-Za-z0-9]+-[A-Za-z0-9_@+]+")?e.id:"—")+"   "+
       (n<0?e.status:"已核对 · 魂触发 "+n));
    }
   };
   refresh.run();
   AlertDialog list=new AlertDialog.Builder(a).setTitle(compileLocal?"本地编译 · 未调用模型":client==null?"本组规则 · 点按查看":"本组结果 · 逐张点按核对")
    .setAdapter(labels,null).setNegativeButton("关闭",null).show();
   list.getListView().setOnItemClickListener((parent,v,pos,id)->{
    Entry e=items[pos];
    int n=checked(a,e.rule);
    if(n<0&&!e.candidate){a.say(e.status);return;}
    review(e,n,refresh);
   });
  }
  boolean current(Entry e,int n){
   try{
    JSONArray rows=Library.rows(a,e.sid);boolean found=false;
    for(int i=0;i<rows.length();i++){
     JSONObject card=rows.getJSONObject(i);
     if(!e.id.equals(text(card,"id")))continue;
     EffectAgentRule latest=match(card);
     if(found||latest==null||latest.reviewed(e.rule.approval(n))!=n)return false;
     found=true;
    }
    return found;
   }catch(Exception unavailable){return false;}
  }
  void showImage(String code){
   a.net.execute(()->{
    android.graphics.Bitmap bmp=Artwork.local(a,code);
    a.runOnUiThread(()->{
     if(a.isDestroyed()||a.isFinishing()||!a.onScreen)return;
     if(bmp==null){a.say("未缓存卡图，请对照实体卡核实");return;}
     ImageView image=new ImageView(a);image.setAdjustViewBounds(true);
     image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageBitmap(bmp);
     new AlertDialog.Builder(a).setView(image).setPositiveButton("返回",null).show();
    });
   });
  }
  void review(Entry e,int old,Runnable refresh){
   EffectAgentRule r=e.rule;
   LinearLayout box=a.row(true);ScrollView scroll=new ScrollView(a);scroll.addView(box,-1,-2);
   box.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(8));
   box.addView(a.txt(r.title+"\n"+r.panel+"\n\n日文原文\n"+(r.jp.isEmpty()?"（空白，请核实卡面确实无效果）":r.jp),15,INK,false));
   TextView code=a.txt("\n"+(compileLocal?"本地编译":"规则指令")+" · 长按复制\n"+r.rule+"\n"+r.description(),16,TEAL,true);
   code.setTextIsSelectable(true);box.addView(code);
   if(draft!=null){
    new AlertDialog.Builder(a).setTitle("草稿已验证 · 不入库").setView(scroll).setPositiveButton("返回",null).show();return;
   }
   if(e.image!=null&&Artwork.valid(e.image))
    box.addView(a.btn("查看本机卡图（不联网）",0xffdeefe7,TEAL,()->showImage(e.image)),-1,-2);
   AlertDialog.Builder detail=new AlertDialog.Builder(a).setTitle(r.id).setView(scroll).setNegativeButton("返回",null);
   if(old>=0){
    box.addView(a.txt("已核对魂触发："+old,14,INK,true));
    detail.setPositiveButton("撤销核对",(d,i)->{
     prefs(a).edit().remove("ok."+r.id).apply();e.candidate=false;e.status="已撤销";refresh.run();
    }).show();return;
   }
   box.addView(a.txt("\n请对照实体卡或卡图核实卡号、面板、完整效果与右上角的魂触发数（不是基础魂伤）。有其他图标、条件或任何疑问请返回。仅用于已装效果包内待核对的同版卡。不能代替下载或覆盖包内规则。",14,INK,false));
   RadioGroup icons=new RadioGroup(a);box.addView(icons);
   for(int i=r.doubleSoul()?2:0;i<=(r.doubleSoul()?2:r.canSoul()?1:0);i++){
    RadioButton b=new RadioButton(a);b.setId(View.generateViewId());b.setText("魂触发 "+i+" 个");icons.addView(b);
   }
   AlertDialog confirm=detail.setPositiveButton("核对无误并保存",null).show();
   confirm.getButton(-1).setEnabled(false);
   icons.setOnCheckedChangeListener((group,id)->confirm.getButton(-1).setEnabled(id!=View.NO_ID));
   confirm.getButton(-1).setOnClickListener(v->{
    int pos=icons.indexOfChild(icons.findViewById(icons.getCheckedRadioButtonId()));final int n=pos>=0&&r.doubleSoul()?2:pos;
    if(n<0||!e.candidate||checked(a,r)>=0)return;
    confirm.getButton(-1).setEnabled(false);
    for(int i=0;i<icons.getChildCount();i++)icons.getChildAt(i).setEnabled(false);
    a.net.execute(()->{
     boolean valid=current(e,n);
     a.runOnUiThread(()->{
      if(a.isDestroyed()||a.isFinishing()||!confirm.isShowing())return;
      confirm.dismiss();
      if(!valid||!a.onScreen||!e.candidate||checked(a,r)>=0){a.say("资料已变动或核对中断 · 未保存");return;}
      prefs(a).edit().putString("ok."+r.id,r.approval(n)).apply();
      e.candidate=false;refresh.run();a.say("已保存 · "+r.id);
     });
    });
   });
  }
 }
}
