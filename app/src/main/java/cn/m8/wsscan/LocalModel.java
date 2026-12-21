package cn.m8.wsscan;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.function.BooleanSupplier;
import org.json.*;

/** Application-created session only. Never borrow a browser key or send it to a different origin. */
final class LocalModel {
 static final String AI_MODEL="atomicchat-qwen4-35b-iq3-s-ai211";
 private static String lastOrigin,key;
 private static synchronized String session(String origin){
  if(!origin.equals(lastOrigin)){
   byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
   StringBuilder s=new StringBuilder();
   for(byte b:bytes)s.append(Integer.toHexString(256+(b&255)).substring(1));
   key=s.toString();lastOrigin=origin;
  }
  return key;
 }
 static EffectAgentClient copy(EffectAgentClient c){return new EffectAgentClient(c.origin,c.path,c.model);}
 static String complete(EffectAgentClient c,String request,BooleanSupplier enabled)throws Exception{
  if(!c.homepage)return EffectAgentJson.content(c.exchange("",request,null,200,45000,enabled));
  String token=session(c.origin);
  JSONArray msgs=new JSONObject(request).getJSONArray("messages");
  String prompt=msgs.getJSONObject(0).getString("content")+"\n"+msgs.getJSONObject(1).getString("content");
  JSONArray messages=new JSONArray();
  // A short format example is optional context, not part of the card. The last turn is self-contained.
  if(c.model.equals("qwen2.5-14b-q4-k-m")){
   messages.put(new JSONObject().put("role","user").put("content","只返回卡效指令。对手回合自身加力量 1000。"));
   messages.put(new JSONObject().put("role","assistant").put("content","POWER_OPP:1000"));
  }
  messages.put(new JSONObject().put("role","user").put("content",prompt.replace("\\/","/")));
  JSONObject body=new JSONObject().put("model",c.model).put("max_tokens",1024).put("messages",messages);
  long until=System.nanoTime()+(120000L)*1000000L;
  int timeout=12000;
  String id=new JSONObject(c.exchange("",body.toString(),token,202,timeout,enabled)).getString("id");
  if(!id.matches("[a-f0-9-]{36}"))throw new IOException("id");
  boolean finished=false;
  try{
   while(enabled.getAsBoolean()&&System.nanoTime()<until){
    Thread.sleep(500);
    JSONObject response=new JSONObject(c.exchange("/"+id,null,token,200,timeout,enabled));
    String status=response.getString("state");
    if(status.equals("processing"))continue;
    finished=true;
    if(!status.equals("done"))throw new IOException("model");
    Object output=response.get("text");
    return output instanceof String?(String)output:null;
   }
   throw new IOException("deadline");
  }finally{
   // Only cancel our own unfinished request. No release of other sessions or global stop.
   if(!finished){
    try{copy(c).exchange("/"+id+"/stop","{}",token,202,1500,()->true);}catch(Exception ignored){}
   }
  }
 }
}