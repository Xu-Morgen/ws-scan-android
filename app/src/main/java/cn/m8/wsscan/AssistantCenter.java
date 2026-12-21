package cn.m8.wsscan;

import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import static cn.m8.wsscan.MainActivity.*;

/** Local opponents are separate from the card-effect editor and the user's deck book. */
final class AssistantCenter {
 private static final int PALE=0xffdeefe7;
 private final MainActivity a;
 private final boolean manage;
 private AssistantCenter(MainActivity a,boolean manage){this.a=a;this.manage=manage;}
 static void open(MainActivity a){new AssistantCenter(a,false).list();}
 static void resources(MainActivity a){new AssistantCenter(a,true).list();}

 private void work(String progress,Callable<Runnable> task){
  if(a.busy){a.say("请等当前任务完成");return;}
  a.busy=true;
  AlertDialog wait=new AlertDialog.Builder(a).setMessage(progress).setCancelable(false).show();
  a.net.execute(()->{
   Runnable next;
   try{next=task.call();}
   catch(Exception ex){
    String message=ex.getMessage()==null?"请检查助手 ZIP 和本机基础卡文。":ex.getMessage();
    next=()->{
     AlertDialog.Builder alert=new AlertDialog.Builder(a);
     alert.setTitle("操作未完成").setMessage(message).setPositiveButton("返回",null).show();
    };
   }
   Runnable done=next;
   a.runOnUiThread(()->{
    a.busy=false;
    if(a.isDestroyed()||a.isFinishing())return;
    wait.dismiss();done.run();
   });
  });
 }
 private AlertDialog panel(String title,LinearLayout box,boolean inside){
  box.setPadding(a.dp(20),a.dp(6),a.dp(20),a.dp(12));
  ScrollView scroll=new ScrollView(a);scroll.addView(box);
  AlertDialog.Builder builder=new AlertDialog.Builder(a).setTitle(title).setView(scroll);
  if(inside)builder.setNegativeButton("助手列表",(d,i)->list()).setOnCancelListener(d->list());
  else builder.setNegativeButton("关闭",null);
  return builder.create();
 }
 private void note(LinearLayout box,String text){
  TextView label=a.txt(text,14,GRAY,false);
  label.setPadding(0,a.dp(9),0,a.dp(3));box.addView(label,-1,-2);
 }
 private void button(LinearLayout box,String label,boolean primary,Runnable click){
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.dp(8);
  box.addView(a.btn(label,primary?TEAL:PALE,primary?WHITE:TEAL,click),lp);
 }
 private void list(){
  work("正在读取离线助手…",()->{
   try{
    List<OfflineAssistant> installed=OfflineAssistant.list(a);
    return ()->show(installed,null);
   }catch(Exception ex){
    // Keep the picker accessible for a repair even when the inventory cannot be read.
    String reason=ex.getMessage()==null?"请重新导入可信的助手包。":ex.getMessage();
    return ()->show(java.util.Collections.emptyList(),"助手列表读取失败："+reason);
   }
  });
 }
 private void show(List<OfflineAssistant> installed,String error){
  LinearLayout box=a.row(true);
  AlertDialog dlg=panel(manage?"AI 对战策略":"离线 AI 助手",box,false);
  if(manage){
   note(box,"#72  RE0 · 艾米利亚蓝书  1.0.0\n策略自带预组卡效果，镜像挑战只需卡文和策略。普通对战另装卡效果。");
   button(box,"安装蓝书 · 卡文 + AI 策略",true,()->new ResourceCenter(a,a.packs).browse(dlg,InstallMenu.BLUE));
   button(box,"自动识别导入 ZIP",false,()->ResourceCenter.pick(a,dlg));
  }else button(box,"前往资源 · 获取或管理策略",false,()->{dlg.dismiss();a.packs.chooser();});
  if(!Library.file(a,72,".json").isFile()&&!installed.isEmpty())note(box,"还缺 #72 基础卡文，请在资源中心选择蓝书镜像包补齐。");
  note(box,error!=null?error:installed.isEmpty()?"尚未安装助手":"已安装 "+installed.size()+" 个 · 点选查看详情");
  for(OfflineAssistant assistant:installed)
   button(box,assistant.name+"  ·  "+assistant.version+"  ›",false,()->{dlg.dismiss();detail(assistant);});
  dlg.show();
 }
 private void detail(OfflineAssistant assistant){
  LinearLayout box=a.row(true);
  AlertDialog dlg=panel(assistant.name,box,true);
  if(assistant.policy==null){
   note(box,assistant.info+"。请在「资源 → AI 对战策略」移除后重新导入，不影响卡组副本。");
   if(manage)button(box,"删除失效助手",false,()->work("移除中…",()->{assistant.remove(a);return ()->{dlg.dismiss();list();};}));
   dlg.show();return;
  }
  JSONObject mine=a.room.current,cards=assistant.deck.optJSONObject("cards");
  note(box,"版本 "+assistant.version+"  ·  系列 #"+assistant.sid+"\n"+assistant.deck.optString("name")
    +"  ·  "+cards.length()+" 种 / "+CollectionBook.total(cards)+" 张");
  if(mine!=null)button(box,"用当前卡组挑战 · "+mine.optString("name"),true,()->{
   dlg.dismiss();DuelLobby.challenge(a,mine,assistant);
  });
  button(box,"快速挑战 / 演示 · 镜像",mine==null,()->{
   dlg.dismiss();DuelLobby.challenge(a,null,assistant);
  });
  note(box,"镜像时双方都用助手预组。"+(mine==null?"从自己的卡组打开「离线 AI 助手」，可用该卡组挑战。":""));
  button(box,"加入我的卡组",false,()->add(assistant,dlg));
  button(box,"复制卡组码",false,()->a.room.copyCode(assistant.code));
  note(box,"卡组码只含牌表，不含助手策略或卡效。\n\n"+assistant.info+"\n\n对战策略\n"+assistant.strategy+"\n\nID · "+assistant.id);
  if(manage)button(box,"删除助手",false,()->new AlertDialog.Builder(a).setTitle("删除「"+assistant.name+"」？")
    .setMessage("移除助手和随附卡效，不删除已加入的卡组或基础卡文。")
    .setNegativeButton("取消",null).setPositiveButton("删除",(d,i)->work("正在删除助手…",()->{
     assistant.remove(a);
     return ()->{dlg.dismiss();a.say("已删除助手");list();};
    })).show());
  dlg.show();
 }
 private void add(OfflineAssistant assistant,AlertDialog dlg){
  if(a.collection.decks().length()>=100){a.say("已达到本机卡组数量上限");return;}
  work("正在核对本机基础卡文…",()->{
   DeckCode code=DeckCode.decode(assistant.code);
   JSONArray rows;
   try{rows=Library.rows(a,assistant.sid);}
   catch(Exception missing){throw new IOException("请先在「资源」安装或更新 #"+assistant.sid+" 基础卡文");}
   Map<String,JSONObject> found=new HashMap<>();
   Map<String,Integer> sids=new HashMap<>();
   for(int i=0;i<rows.length();i++){
    JSONObject row=rows.getJSONObject(i);String id=row.getString("id");
    if(!code.counts.containsKey(id))continue;
    if(found.put(id,row)!=null)throw new IOException("本机基础卡文含重复卡号："+id);
    sids.put(id,assistant.sid);
   }
   if(found.size()!=code.counts.size())throw new IOException("部分卡号未收录，请更新 #"+assistant.sid+" 基础卡文");
   return ()->{dlg.dismiss();a.room.preview(code,sids,found);};
  });
 }
}
