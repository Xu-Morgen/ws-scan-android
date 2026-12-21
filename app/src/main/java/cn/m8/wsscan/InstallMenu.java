package cn.m8.wsscan;

import android.app.AlertDialog;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static cn.m8.wsscan.MainActivity.*;

/** Both scopes use the same five slots and the same verified, resumable download queue. */
final class InstallMenu {
 static final int ALL=3,SINGLE=4,BLUE=5;
 private static final String[] LABEL={"卡文","特征","卡图","卡效果","AI 对战策略"};
 private static final String[] PRESET={"查卡包","识别包","图鉴包","对战包","全功能包","轻量对战","蓝书镜像"};
 private static final int[] MASK={1,3,7,15,31,25,17};
 private static final String BLUE_ID="rz-emilia-blue-book";
 private static final String BLUE_HASH="573b3fdc9bed487366cdde70153a79f83692575626a45c024c0e07276d854716";
 private final MainActivity a;
 private final String repo;
 private final EffectPacks effects;
 private final boolean battle;
 private final List<Row> rows=new ArrayList<>();
 private boolean blueInstalled,blueConflict;
 private static final class Row {
  final int sid;
  final String title,code,aliases;
  final long added;
  final JSONObject[] packs=new JSONObject[5];
  final boolean[] same=new boolean[5];
  boolean protectedText;
  Row(JSONObject s,long date)throws Exception{
   sid=s.getInt("id");code=s.optString("code");added=date;
   String name=sid==175&&code.equals("CPK")?"超辉夜姬":Library.text(s,"zh");
   title=code+" · "+(name.isEmpty()?s.optString("name"):name)+"  #"+sid;
   aliases=s.optString("name")+" "+s.optString("tw")+(sid==72?" RE0 ReZero 蓝书 艾米利亚":"");
  }
  boolean has(int i){return packs[i]!=null||same[i];}
  int mask(){int mask=0;for(int i=0;i<5;i++)if(has(i))mask|=1<<i;return mask;}
  String detail(){
   StringJoiner line=new StringJoiner("  ·  ");
   for(int i=0;i<5;i++)if(has(i))line.add((same[i]?"✓":"")+(i==4?"AI":LABEL[i]));
   return line.length()==0?"暂无可安装资源":line.toString();
  }
 }
 InstallMenu(MainActivity a,String repo)throws Exception{
  this.a=a;this.repo=repo;effects=new EffectPacks(a);battle=ResourceCenter.publishedBattle(a);
  for(OfflineAssistant ai:OfflineAssistant.list(a))if(BLUE_ID.equals(ai.id)){
   blueInstalled=ai.policy!=null&&BLUE_HASH.equals(OfflinePacks.digest(new FileInputStream(new File(a.getFilesDir(),"ai-assistants/"+BLUE_ID+".zip"))));
   blueConflict=!blueInstalled;
  }
 }
 private static JSONObject blue()throws JSONException{
  return new JSONObject().put("sid",72).put("kind","strategy").put("name","RZ-Emilia-AI.zip")
   .put("url","practice/RZ-Emilia-AI.zip").put("tag","strategy-v1").put("asset",BLUE_HASH+".zip")
   .put("bytes",9765).put("sha256",BLUE_HASH);
 }
 // Runs on the resource worker, not the UI thread. Do not inspect other series' images for a single install.
 void read(JSONObject manifest,int mode)throws Exception{
  Map<String,JSONObject> files=ResourceCenter.validatedFiles(manifest,repo);
  JSONArray items=manifest.getJSONArray("series");
  Set<Integer> seen=new HashSet<>();
  SeriesPicker.Seen dates=new SeriesPicker.Seen(a,repo.isEmpty()?ResourceCenter.endpoint(a).base:repo,"base");
  for(int i=0;i<items.length();i++){
   JSONObject s=items.getJSONObject(i);int sid=s.getInt("id"),total=s.getInt("count");
   if(total<1||mode==BLUE&&sid!=72)continue;
   if(!seen.add(sid)||!Integer.toString(sid).matches("-?[0-9]{1,8}")||total>12000)throw new IOException("系列目录无效或重复");
   JSONObject base=files.get(sid+".zip"),index=files.get(sid+"-index.zip"),art=files.get(sid+"-images.zip");
   Row r=new Row(s,dates.get(sid,base==null?0:base.optLong("addedAt",s.optLong("addedAt"))));
   if(base!=null){
    if(!s.optString("hash").matches("(?i)[0-9a-f]{64}"))throw new IOException("卡文目录校验码无效");
    base.remove("_indexMeta");base.put("_series",new JSONObject(s,new String[]{"id","count","code","name","zh","tw","hash","factsOnly"}));
    File f=Library.file(a,sid,".json");
    r.protectedText=s.optBoolean("factsOnly")&&f.isFile()&&!a.packs.isPublicIndex(f);
    if(!r.protectedText)r.packs[0]=base;
    r.same[0]=r.protectedText||a.packs.same(s,base,0);
   }
   if(mode!=BLUE){
    if(index!=null&&index.optInt("refs")>0&&index.optInt("refs")<=total){
     index.remove("_series");index.put("_indexMeta",new JSONObject(s,new String[]{"code","name","zh","tw"}));
     r.packs[1]=index;r.same[1]=a.packs.same(s,index,1);
    }
    if(art!=null&&art.optInt("images")>0&&art.optInt("images")<=total){
     art.remove("_series");art.remove("_indexMeta");r.packs[2]=art;
     if(mode==ALL){
      if(i%5==0)a.packs.status("核验卡图 · "+(i+1)+" / "+items.length());
      r.same[2]=a.packs.same(s,art,2);
     }
    }
    JSONObject rule=effects.entries.get(sid);
    if(rule!=null&&battle){
     r.packs[3]=rule;
     try{effects.check(sid,effects.local(sid));r.same[3]=true;}catch(IOException missing){/* pending */}
    }
   }
   if(sid==72&&battle&&!blueConflict){r.packs[4]=blue();r.same[4]=blueInstalled;}
   if(r.mask()!=0)rows.add(r);
   a.packs.checkStop();
  }
  dates.save();
  if(rows.isEmpty())throw new IOException("这个来源没有匹配的安装包，请更换来源或导入 ZIP");
  if(mode==BLUE&&(!rows.get(0).has(0)||!rows.get(0).has(4)))throw new IOException(blueConflict?"同编号的策略版本不同，请先在资源中移除旧策略":"这个来源缺少蓝书所需的卡文或策略");
  a.runOnUiThread(()->{
   if(!a.packs.endCheck())return;
   if(mode==SINGLE)series();else options(rows,mode==BLUE?6:1,null);
  });
 }
 private void series(){
  TextView hint=a.txt("选择一个系列，再选安装包或勾选需要的资源。\n✓ 已核验 · 卡图在选中后核验",13,GRAY,false);
  SeriesPicker picker=new SeriesPicker(a,"单系列安装包",true,hint,a.packs::chooser,null);
  rows.sort(Comparator.comparingInt(r->r.has(4)?0:r.has(3)?1:2));
  for(Row r:rows)picker.add(new SeriesPicker.Entry(r.sid,r.code,r.title,r.detail(),r.aliases,r.added,r.has(4),()->{
   if(a.busy)return;
   if(r.packs[2]==null){options(Collections.singletonList(r),r.has(1)?1:0,picker.dialog());return;}
   a.packs.beginCheck("核验 "+r.code+" 卡图…");
   a.net.execute(()->{
    try{
     r.same[2]=a.packs.same(r.packs[0]==null?new JSONObject().put("id",r.sid):r.packs[0].getJSONObject("_series"),r.packs[2],2);
     a.packs.checkStop();
     a.runOnUiThread(()->{if(a.packs.endCheck()&&picker.dialog().isShowing())options(Collections.singletonList(r),r.has(1)?1:0,picker.dialog());});
    }catch(Exception e){a.packs.checkFailed(e);}
   });
  }));
  picker.show();
 }
 private void options(List<Row> scope,int initial,AlertDialog parent){
  boolean all=scope==rows&&initial!=6;
  Row first=scope.get(0);
  LinearLayout box=a.row(true);box.setPadding(a.dp(20),a.dp(6),a.dp(20),a.dp(8));
  ScrollView scroll=new ScrollView(a);scroll.addView(box);
  AlertDialog d=new AlertDialog.Builder(a).setTitle(all?"一键安装包 · 全系列":first.title).setView(scroll)
    .setNegativeButton("返回",(q,w)->{if(parent==null)a.packs.chooser();}).setPositiveButton("下载安装",null).create();
  TextView source=a.txt(ResourceCenter.label(a)+"\n只下载缺少或不同的分片。不同版本将覆盖本机同名资源。",13,GRAY,false);
  box.addView(source);
  int[] available=new int[5],current=new int[5];long[] bytes=new long[5];
  for(Row r:scope)for(int i=0;i<5;i++)if(r.has(i)){
   available[i]++;if(r.same[i])current[i]++;else bytes[i]+=r.packs[i].optLong("bytes");
  }
  boolean full=all&&available[3]==effects.entries.size()&&current[3]==0;
  if(full)bytes[3]=effects.full.optLong("bytes");
  CheckBox[] slots=new CheckBox[5];TextView[] presets=new TextView[7];
  TextView summary=a.txt("",15,TEAL,true);summary.setPadding(0,a.dp(10),0,a.dp(5));
  List<JSONObject> queue=new ArrayList<>();
  class Choice {
   boolean changing;
   void apply(int choice){
    changing=true;
    for(int i=0;i<5;i++)slots[i].setChecked(available[i]>0&&(MASK[choice]&(1<<i))!=0);
    changing=false;refresh();
   }
   void refresh(){
    if(changing)return;
    queue.clear();long sum=0;int mask=0;
    for(int i=0;i<5;i++)if(slots[i].isChecked()){
     mask|=1<<i;sum+=bytes[i];
     if(i==3&&full)queue.add(effects.full);
     else for(Row r:scope)if(r.packs[i]!=null&&!r.same[i])queue.add(r.packs[i]);
    }
    for(int i=0;i<presets.length;i++)if(presets[i]!=null){
     boolean on=mask==(i==5&&available[4]==0?9:MASK[i]);presets[i].setBackground(a.rounded(on?TEAL:0xffe4f4ed,10));presets[i].setTextColor(on?WHITE:TEAL);
    }
    summary.setText(mask==0?"请勾选资源":queue.isEmpty()?"所选资源已就绪":"待下载 "+queue.size()+" 份 · "+ResourceCenter.size(sum));
    d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!queue.isEmpty());
   }
  }
  Choice choice=new Choice();
  int shown=0;LinearLayout bar=null;
  for(int k=0;k<MASK.length;k++){
   if(k==6&&(all||first.sid!=72))continue;
   int mask=MASK[k];
   if(k==5&&available[4]==0)mask=9;
   boolean ok=true;for(int i=0;i<5;i++)if((mask&(1<<i))!=0&&available[i]==0)ok=false;
   if(!ok)continue;
   if(shown++%3==0){bar=a.row(false);bar.setPadding(0,a.dp(6),0,0);box.addView(bar,-1,-2);}
   int pos=k;
   TextView v=a.btn(PRESET[k],0xffe4f4ed,TEAL,()->choice.apply(pos));presets[k]=v;
   v.setPadding(a.dp(3),a.dp(5),a.dp(3),a.dp(5));a.add(bar,v,1,bar.getChildCount()==0?0:5);
  }
  for(int i=0;i<5;i++){
   CheckBox c=new CheckBox(a);slots[i]=c;c.setTextSize(14);c.setMinHeight(a.dp(42));c.setEnabled(available[i]>0);
   String state=available[i]==0?(i==4&&blueConflict&&(all||first.sid==72)?"同编号冲突，请先移除":i>=3&&!battle?"请设置来源或导入":"暂无配套包"):
    (!all&&i==0&&first.protectedText?"保留本机卡文":(all?current[i]+"/"+available[i]+" 已装 · ":"")+(bytes[i]==0?"已就绪":ResourceCenter.size(bytes[i])));
   c.setText(LABEL[i]+"  ·  "+state);box.addView(c,-1,-2);
   c.setOnCheckedChangeListener((v,on)->choice.refresh());
  }
  box.addView(summary);
  JSONObject rule=effects.entries.get(first.sid);
  String extra=all?"按已发布范围安装，并非每张卡都有图片或可对战。":rule==null?"":"已收录卡效果 "+rule.optInt("count")+"/"+rule.optInt("total")+"，其中 "+rule.optInt("ready")+" 张可直接练习。";
  if(available[4]>0)extra+="\nAI 策略仅含 #72 艾米利亚蓝书。";
  if(available[0]>0&&scope.stream().anyMatch(r->r.packs[0]!=null&&r.packs[0].optJSONObject("_series").optBoolean("factsOnly")))extra+="\n部分系列仅含卡号索引。";
  box.addView(a.txt("可单独勾选。扫描和对战需同系列卡文，卡图可选。\n"+extra,13,GRAY,false));
  if(!battle&&ResourceCenter.hasMirror())box.addView(a.btn("切换内网获取五类资源",0xffe4f4ed,TEAL,()->ResourceCenter.useMirror(a,d,()->{
   if(parent!=null)parent.dismiss();a.packs.check(all?ALL:SINGLE,"");
  })),-1,-2);
  d.show();choice.apply(initial);
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(queue.isEmpty()||a.busy)return;
   d.dismiss();if(parent!=null)parent.dismiss();a.packs.downloadAll(new ArrayList<>(queue),repo);
  });
 }
}
