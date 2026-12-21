package cn.m8.wsscan;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import org.json.*;

/** Android app_process regression harness; load this dex plus the actual release APK. */
public class EffectPackProbe {
 public static void main(String[] args)throws Exception{
  Class<?> packs=Class.forName("cn.m8.wsscan.EffectPacks"),rule=Class.forName("cn.m8.wsscan.EffectAgentRule");
  Method valid=packs.getDeclaredMethod("validate",JSONObject.class,JSONArray.class);
  Method match=packs.getDeclaredMethod("match",JSONObject.class);
  Method request=Class.forName("cn.m8.wsscan.EffectAgentJson").getDeclaredMethod("request",String.class,rule,boolean.class,int.class);
  Method verifies=Class.forName("cn.m8.wsscan.EffectAgentJson").getDeclaredMethod("verifies",String.class,rule);
  BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(args[0]),"UTF-8"));
  String line;int cnt=0,ready=0,checks=0;
  while((line=in.readLine())!=null){
   JSONArray pair=new JSONArray(line);JSONObject card=pair.getJSONObject(0);JSONArray entry=pair.getJSONArray(1);
   int n=(int)valid.invoke(null,card,entry);
   if(n>=0)ready++;
   cnt++;
   if(cnt%97==1){
    Object r=match.invoke(null,card);
    Set<String> bodies=new HashSet<>();
    for(int k=0;k<3;k++){
     String body=(String)request.invoke(null,"local",r,k%2==1,k);
     if(body.contains("prefix")||body.replace("\\/","/").contains(card.getString("id")))throw new AssertionError("identity leaked");
     bodies.add(body);
    }
    if(bodies.size()!=3)throw new AssertionError("passes");
    for(String op:new String[]{entry.getString(1),entry.getString(1)+";HEAL_TOP","UNKNOWN"}){
     String response="{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\""+op+"\"},\"finish_reason\":\"stop\"}]}";
     if((boolean)verifies.invoke(null,response,r)!=op.equals(entry.getString(1)))throw new AssertionError(op);
    }
    for(String field:new String[]{"jp","features","title","power","id","op"}){
     JSONObject c=new JSONObject(card.toString());JSONArray a=new JSONArray(entry.toString());
     if(field.equals("op"))a.put(1,"UNKNOWN");
     else if(field.equals("features"))c.getJSONArray(field).put("X");
     else c.put(field,c.getString(field)+"x");
     try{valid.invoke(null,c,a);throw new AssertionError("accepted "+field);}catch(InvocationTargetException ok){
      if(!(ok.getCause() instanceof IOException))throw ok;checks++;
     }
    }
   }
  }
  System.out.println("PASS non-CPK rows="+cnt+" ready="+ready+" rejected changes="+checks);
 }
}
