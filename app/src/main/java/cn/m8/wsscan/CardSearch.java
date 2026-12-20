package cn.m8.wsscan;

import android.app.AlertDialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** A shelf of card text is independent of the camera's currently loaded visual library. */
final class CardSearch {
 private final MainActivity a;
 private final ArrayList<String> results=new ArrayList<>();
 private final ListView list;
 private final EditText search;
 private final TextView summary;
 private final AlertDialog dialog;
 private Library shelf;
 private boolean opening=false;
 private final java.util.function.BiConsumer<Library,JSONObject> pick;


 CardSearch(MainActivity activity,Library initial,Runnable cancel){
  this(activity,initial,cancel,null);
 }
 CardSearch(MainActivity activity,Library initial,Runnable cancel,java.util.function.BiConsumer<Library,JSONObject> pick){
  this.pick=pick;a=activity;shelf=initial;
  LinearLayout box=a.row(true);box.setPadding(a.dp(16),a.dp(14),a.dp(16),0);
  LinearLayout bar=a.row(false);summary=a.txt("",16,MainActivity.INK,true);a.add(bar,summary,1,0);
  a.add(bar,a.btn("全系列 ▾",MainActivity.TEAL,MainActivity.WHITE,this::choose),0,6);
  a.add(bar,a.btn("术语",0xffdfefe8,MainActivity.TEAL,()->Glossary.show(a)),0,6);
  box.addView(bar,-1,-2);
  search=new EditText(a);search.setHint("卡号、卡名或效果");search.setSingleLine();box.addView(search,-1,-2);
  if(pick!=null)box.addView(a.txt("点一行加 1 张，可连续添加 · 长按查看效果",13,MainActivity.TEAL,true));
  list=new ListView(a);box.addView(list,-1,a.dp(350));
  dialog=new AlertDialog.Builder(a).setView(box).setNegativeButton(pick==null?"关闭":"完成",null).create();
  dialog.setOnDismissListener(d->{if(!opening)cancel.run();});
  list.setOnItemClickListener((p,v,i,id)->{
   if(i<0||i>=results.size())return;
   String selected=results.get(i);
   if(pick!=null){
    pick.accept(shelf,shelf.cards.get(selected));
    ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();return;
   }
   opening=true;dialog.dismiss();
   a.open(shelf,selected,"本地查卡");
  });
  if(pick!=null)list.setOnItemLongClickListener((p,v,i,id)->{
   String selected=results.get(i);opening=true;dialog.dismiss();a.open(shelf,selected,"查卡加牌");return true;
  });
  watch(search,this::render);render();dialog.show();
 }
 private static void watch(EditText input,Runnable changed){
  input.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence a,int b,int c,int d){}
   public void onTextChanged(CharSequence a,int b,int c,int d){}
   public void afterTextChanged(Editable a){changed.run();}
  });
 }
 private static String lower(String t){return t.toLowerCase(Locale.ROOT);}
 private void render(){
  String q=lower(search.getText().toString().trim());results.clear();List<String> labels=new ArrayList<>();
  for(JSONObject c:shelf.cards.values()){
   String id=c.optString("id"),label=id+"  "+Library.display(c);
   if(!q.isEmpty()&&!lower(label).contains(q)&&!lower(c.optString("title")).contains(q)&&!lower(c.optString("tw")).contains(q)
      &&!lower(c.optString("ai")).contains(q)&&!lower(c.optString("zh")).contains(q)&&!lower(c.optString("jp")).contains(q))continue;
   results.add(id);labels.add(label);
  }
  summary.setText(shelf.name+" · "+results.size()+" 张");
  list.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,labels){
   @Override public View getView(int i,View reuse,ViewGroup parent){
    TextView row=(TextView)super.getView(i,reuse,parent);
    if(pick!=null){
     int count=a.room.count(results.get(i));
     row.setText((count>0?"＋  已有 "+count+" 张   ":"＋  ")+labels.get(i));
     row.setTextColor(count>0?MainActivity.TEAL:MainActivity.INK);
     row.setBackgroundColor(count>0?0xffe6f6ed:MainActivity.WHITE);
     row.setTextSize(15);
    }
    return row;
   }
  });
 }
 private void choose(){
  JSONArray catalog=a.catalog;
  if(catalog.length()==0){a.say("请先到「资源」安装基础卡文包");return;}
  ArrayList<JSONObject> available=new ArrayList<>();
  int count=0;
  for(int i=0;i<catalog.length();i++){
   JSONObject item=catalog.optJSONObject(i);
   if(item==null||item.optInt("count")<=0)continue;
   count+=item.optInt("count");available.add(item);
  }
  LinearLayout box=a.row(true);box.setPadding(a.dp(16),0,a.dp(16),0);
  TextView note=a.txt(available.size()+" 个系列 · "+count+" 张卡\n切换查卡范围，不改变相机识别库。",13,MainActivity.GRAY,false);
  box.addView(note,-1,-2);
  EditText input=new EditText(a);input.setSingleLine();input.setHint("系列代码或中日文名称");box.addView(input,-1,-2);
  ListView choices=new ListView(a);box.addView(choices,-1,a.dp(350));
  AlertDialog picker=new AlertDialog.Builder(a).setTitle("全系列 · 离线查卡").setView(box).setNegativeButton("返回",null).create();
  List<Integer> ids=new ArrayList<>();
  Runnable filter=()->{
   String q=lower(input.getText().toString().trim());ids.clear();List<String> labels=new ArrayList<>();
   for(JSONObject s:available){
    int sid=s.optInt("id");String cn=Library.text(s,"zh");
    if(cn.isEmpty()&&sid==Library.CPK&&"CPK".equals(Library.text(s,"code")))cn="超辉夜姬！";
    String label=Library.text(s,"code")+" · "+(cn.isEmpty()?"":cn+" · ")+Library.text(s,"name")+"  ("+s.optInt("count")+")";
    if(!lower(label+" "+Library.text(s,"tw")).contains(q))continue;
    labels.add(label);ids.add(sid);
   }
   choices.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,labels));
  };
  watch(input,filter);filter.run();
  choices.setOnItemClickListener((p,v,i,k)->{
   int sid=ids.get(i);
   if(sid==shelf.sid||sid==a.lib.sid){if(sid==a.lib.sid)shelf=a.lib;picker.dismiss();search.setText("");return;}
   input.setEnabled(false);choices.setEnabled(false);note.setText("正在读取本机卡库…");
   a.net.execute(()->{
    try{
     Library loaded=Library.reference(a,sid);
     a.runOnUiThread(()->{
      if(a.isDestroyed()||!picker.isShowing()||!dialog.isShowing())return;
      shelf=loaded;picker.dismiss();search.setText("");list.setSelection(0);
     });
    }catch(Exception ex){
     a.runOnUiThread(()->{
      if(a.isDestroyed()||!picker.isShowing())return;
      note.setText("无法打开这个系列："+Endpoint.message(ex));input.setEnabled(true);choices.setEnabled(true);
     });
    }
   });
  });
  picker.show();
 }
}
