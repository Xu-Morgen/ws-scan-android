package cn.m8.wsscan;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;

/** Read-only view. Only the LAN web editor changes personal translations. */
final class Glossary {
 private final MainActivity a;
 private final Endpoint endpoint;
 private final EditText search;
 private final TextView note;
 private final ArrayAdapter<String> adapter;
 private final AlertDialog dialog;
 private List<String> lines=Collections.emptyList();
 private String source="正在读取…";
 static void show(MainActivity a){new Glossary(a).open();}
 private Glossary(MainActivity a){
  this.a=a;endpoint=a.api;
  LinearLayout box=a.row(true);
  box.setPadding(a.dp(20),a.dp(6),a.dp(20),0);
  search=new EditText(a);search.setHint("搜日文、译法、分类或「自定义」");search.setSingleLine();
  box.addView(search,-1,-2);
  note=a.txt(source,13,MainActivity.TEAL,false);note.setPadding(0,a.dp(6),0,a.dp(8));box.addView(note,-1,-2);
  ListView list=new ListView(a);
  adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,new ArrayList<>());
  list.setAdapter(adapter);box.addView(list,-1,a.dp(350));
  dialog=new AlertDialog.Builder(a).setTitle("WS 术语词典").setView(box).setPositiveButton("返回",null).create();
  search.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){}
   public void afterTextChanged(Editable s){filter();}
  });
 }
 private void filter(){
  String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
  List<String> rows=new ArrayList<>();
  for(String line:lines)if(line.toLowerCase(Locale.ROOT).contains(q))rows.add(line);
  adapter.setNotifyOnChange(false);adapter.clear();adapter.addAll(rows);adapter.notifyDataSetChanged();
  note.setText(source+"  ·  "+rows.size()+" / "+lines.size()+" 条");
 }
 private void display(String raw,String label)throws Exception{
  JSONArray terms=new JSONArray(raw);
  if(terms.length()==0||terms.length()>2000)throw new IOException();
  ArrayList<String> rows=new ArrayList<>();
  for(int i=0;i<terms.length();i++){
   JSONObject t=terms.getJSONObject(i);
   String zh=t.getString("value");
   rows.add(t.getString("jp")+"  →  "+zh+"\n"+t.getString("group")+(zh.equals(t.getString("zh"))?"":"  ·  自定义"));
  }
  a.runOnUiThread(()->{
   if(!a.isDestroyed()&&dialog.isShowing()&&endpoint==a.api){lines=rows;source=label;filter();}
  });
 }
 // An older server can update known translations but cannot drop new bundled entries.
 private String merge(String base,String update)throws Exception{
  LinkedHashMap<String,JSONObject> map=new LinkedHashMap<>();
  for(String json:"[]".equals(base)?new String[]{update}:new String[]{base,update}){
   JSONArray items=new JSONArray(json);
   if(items.length()==0||items.length()>2000)throw new IOException();
   for(int i=0;i<items.length();i++){
    JSONObject term=items.getJSONObject(i);
    map.put(term.getString("jp"),term);
   }
  }
  return new JSONArray(map.values()).toString();
 }
 private void open(){
  dialog.show();
  a.diagnostics.execute(()->{
   String local="[]";
   File cache=new File(a.getFilesDir(),"glossary-v2.json");
   try{
    try{
     local=Endpoint.string(a.getAssets().open("terms.json"),1024000);
     display(local,"随包词典");
    }catch(FileNotFoundException absent){/* The public version has no starter glossary. */}
    File terms=new File(a.getFilesDir(),"terms.json");
    if(terms.isFile()){
     local=merge(local,Endpoint.string(new FileInputStream(terms),1500000));
     display(local,"离线资源包");
    }
    if(!endpoint.base.isEmpty()&&cache.isFile()&&(!terms.isFile()||cache.lastModified()>terms.lastModified())){
     JSONObject saved=new JSONObject(Endpoint.string(new FileInputStream(cache),1500000));
     if(endpoint.base.equals(saved.optString("base"))){
      String merged=merge(local,saved.getString("data"));
      display(merged,"本机缓存");local=merged;
     }
    }
    if("[]".equals(local))a.runOnUiThread(()->{
     if(dialog.isShowing()&&lines.isEmpty()){source="尚无词典 · 请安装含术语的基础包";filter();}
    });
   }catch(Exception e){
    a.runOnUiThread(()->{if(dialog.isShowing()&&lines.isEmpty())note.setText("本地词典暂不可读");});
   }
   if(!endpoint.offline&&!endpoint.base.isEmpty()&&a.api==endpoint)try{
    String remote=endpoint.request("terms",false,true);
    String result=merge(local,remote);
    display(result,new JSONArray(remote).length()<new JSONArray(result).length()?"内网 + 随包词典":"译卡簿 · 已核对");
    Library.atomic(cache,new JSONObject().put("base",endpoint.base).put("data",result).toString());
   }catch(Exception e){a.runOnUiThread(()->{if(dialog.isShowing()){source+=" · 未同步";filter();}});}
  });
 }
}
