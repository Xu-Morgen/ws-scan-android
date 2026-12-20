package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;

final class ConnectionSheet {
 static Endpoint restore(SharedPreferences p){
  try{return new Endpoint(p.getString("base",Endpoint.HOME),p.getInt("timeout",15),p.getBoolean("offline",false),p.getBoolean("automatic",true),MobileKey.read(p));}
  catch(Exception ignored){return new Endpoint(Endpoint.HOME,6,true,true);}
 }
 static void show(MainActivity a){
  Endpoint saved=a.api;
  LinearLayout box=a.row(true);box.setPadding(a.dp(20),a.dp(6),a.dp(20),a.dp(8));
  ScrollView scroll=new ScrollView(a);scroll.addView(box,-1,-2);
  box.addView(a.txt("译卡簿地址"+(Endpoint.HOME.isEmpty()?"（可选，GitHub 请在资源页设置）":""),14,a.INK,true));
  EditText url=new EditText(a);url.setText(saved.base);url.setSingleLine(true);url.setSelectAllOnFocus(true);url.setTextSize(15);
  url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  box.addView(url,-1,-2);
  box.addView(a.txt("仅填内网 IP 会自动补 /ws-cards/。可指定端口和路径；域名请用 HTTPS。",12,a.GRAY,false));
  EditText tokenField=new EditText(a);
  tokenField.setSingleLine();tokenField.setHint(saved.bearer.isEmpty()?"NAS 移动令牌（可选）":"已保存移动令牌，留空沿用");
  tokenField.setTextSize(14);tokenField.setSaveEnabled(false);
  tokenField.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
  tokenField.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  box.addView(tokenField,-1,-2);
  CheckBox forget=new CheckBox(a);forget.setText("移除已保存的移动令牌");forget.setVisibility(saved.bearer.isEmpty()?View.GONE:View.VISIBLE);box.addView(forget);
  box.addView(a.txt("仅填应用签发的令牌，不填 NAS 登录密码。更换地址不会沿用旧令牌；公网仅限 HTTPS。",12,a.GRAY,false));
  LinearLayout timeout=a.row(false);a.add(timeout,a.txt("连接超时（秒，2–30）",14,a.INK,true),1,0);
  EditText secs=new EditText(a);secs.setText(String.valueOf(saved.seconds));secs.setSelectAllOnFocus(true);secs.setEms(3);
  secs.setInputType(InputType.TYPE_CLASS_NUMBER);secs.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});a.add(timeout,secs,0,4);box.addView(timeout,-1,-2);
  CheckBox auto=new CheckBox(a);auto.setText("识别后自动核对译文");auto.setChecked(saved.automatic);box.addView(auto);
  CheckBox off=new CheckBox(a);off.setText("仅离线使用");off.setChecked(saved.offline);box.addView(off);
  box.addView(a.txt("先显示本机结果，再按系列和卡号查询。离线时不请求网络。照片始终留在手机上。",13,a.GRAY,false));
  TextView state=a.txt("测试会读取系列和卡片，不会启动翻译模型。仅在本地缺图时访问卡图服务。",13,a.GRAY,false);state.setPadding(0,a.dp(12),0,a.dp(8));
  LinearLayout actions=a.row(false);actions.setPadding(0,a.dp(10),0,0);box.addView(actions,-1,-2);box.addView(state,-1,-2);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("连接设置").setView(scroll).setNeutralButton("恢复默认",null).setPositiveButton("保存",null).setNegativeButton("取消",null).create();
  AtomicInteger seq=new AtomicInteger();
  class Form {
   Endpoint read(){
    String num=secs.getText().toString();int n=num.isEmpty()?0:Integer.parseInt(num);
    if(n<2||n>30)throw new IllegalArgumentException("超时请输入 2 到 30 秒");
    Endpoint test=new Endpoint(url.getText().toString(),n,off.isChecked(),auto.isChecked());
    String key=tokenField.getText().toString().trim();
    if(key.isEmpty()&&!forget.isChecked()&&saved.base.equals(test.base))key=saved.bearer;
    return new Endpoint(test.base,n,test.offline,test.automatic,key);
   }
   void result(int token,String msg,int color){
    a.runOnUiThread(()->{if(seq.get()==token&&!a.isDestroyed()&&dialog.isShowing()){state.setTextColor(color);state.setText(msg);}});
   }
   void changed(){
    seq.incrementAndGet();state.setTextColor(a.GRAY);
    state.setText(off.isChecked()?"离线模式已选，保存后不联网。":"设置已修改，请重新测试或保存。");
   }
   void test(boolean art){
    int token=seq.incrementAndGet();Endpoint e;
    try{e=read();}catch(Exception ex){result(token,Endpoint.message(ex),0xffa44225);return;}
    if(e.offline){result(token,"请先取消「仅离线使用」再测试。",0xffa44225);return;}
    if(e.base.isEmpty()){result(token,"请填写译卡簿地址；GitHub 下载请在资源页测试。",0xffa44225);return;}
    int sid=a.lib==null||a.lib.cards.isEmpty()?Library.CPK:a.lib.sid;
    result(token,art?"正在检查译卡簿卡图服务…":"正在检查系列目录…",a.GRAY);
    a.diagnostics.execute(()->{
     long start=android.os.SystemClock.elapsedRealtime();String partial="";
     try{
      if(seq.get()!=token)return;
      if(art){
       Bitmap bitmap=Artwork.decode(Artwork.fetch(e,"CPK_WE53_14"));
       result(token,"图源可用 · "+bitmap.getWidth()+" × "+bitmap.getHeight()+" · "+(android.os.SystemClock.elapsedRealtime()-start)+" ms",a.TEAL);
       bitmap.recycle();
       return;
      }
      JSONArray series=new JSONArray(e.request("series",false,true));
      boolean found=false;
      for(int i=0;i<series.length();i++){JSONObject item=series.getJSONObject(i);if(item.getInt("id")==sid&&item.has("code"))found=true;}
      if(!found)throw new IOException("已连接，但目录中没有当前系列");
      long t=android.os.SystemClock.elapsedRealtime();
      partial="目录正常 · "+series.length()+" 个系列 · "+(t-start)+" ms\n";
      if(seq.get()!=token)return;result(token,partial+"正在检查卡片与译文…",a.GRAY);
      JSONArray rows=Library.validate(e.request(e.cards(sid,null),false,true));int n=0;
      for(int i=0;i<rows.length();i++){
       JSONObject c=rows.getJSONObject(i);
       if(!Library.text(c,"zh").isEmpty()||!Library.text(c,"ai").isEmpty())n++;
      }
      result(token,partial+"查卡正常 · "+rows.length()+" 张卡，"+n+" 张有译文 · "+(android.os.SystemClock.elapsedRealtime()-t)+" ms",a.TEAL);
     }catch(Exception ex){result(token,partial+"测试失败 · "+Endpoint.message(ex),0xffa44225);}
    });
   }
  }
  Form form=new Form();auto.setEnabled(!off.isChecked());
  a.add(actions,a.btn("测试连接",a.TEAL,Color.WHITE,()->form.test(false)),1,0);
  a.add(actions,a.btn("测试图源",0xffddf1e6,a.TEAL,()->form.test(true)),1,8);
  TextWatcher watch=new TextWatcher(){public void beforeTextChanged(CharSequence s,int i,int c,int n){}public void onTextChanged(CharSequence s,int i,int c,int n){}public void afterTextChanged(Editable s){form.changed();}};
  tokenField.addTextChangedListener(watch);forget.setOnCheckedChangeListener((v,c)->form.changed());url.addTextChangedListener(watch);secs.addTextChangedListener(watch);
  off.setOnCheckedChangeListener((v,b)->{auto.setEnabled(!b);form.changed();});
  dialog.setOnDismissListener(d->seq.incrementAndGet());dialog.show();
  dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{url.setText(Endpoint.HOME);tokenField.setText("");forget.setChecked(true);secs.setText("6");off.setChecked(false);auto.setChecked(true);});
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{
    Endpoint e=form.read();
    SharedPreferences.Editor editor=a.getPreferences(0).edit();MobileKey.save(editor,e);editor.putString("base",e.base).putInt("timeout",e.seconds).putBoolean("offline",e.offline).putBoolean("automatic",e.automatic).apply();
    dialog.dismiss();a.configure(e);
   }catch(Exception ex){form.result(seq.incrementAndGet(),Endpoint.message(ex),0xffa44225);}
  });
 }
}
