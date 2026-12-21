package cn.m8.wsscan;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.util.HashSet;
import org.json.*;

/** Only allowlisted fields leave the device. Parse the envelope, not arbitrary model JSON. */
final class EffectAgentJson {
 private static final String[] CHECKS={"按原文顺序核对全部效果。","先确认费用、目标和触发时点，再按原文顺序输出。","检查否定、限定条件和数值，有遗漏就拒绝。"};
 static String request(String model,EffectAgentRule r,boolean managed)throws JSONException{return request(model,r,managed,0);}
 static String request(String model,EffectAgentRule r,boolean managed,int pass)throws JSONException{
  // One conversation/request per pass. The caller keeps card identity, never the model.
  JSONObject card=new JSONObject().put("panel",r.panel).put("jp",r.jp);
  String system="你是日文WS卡效分类器。"+CHECKS[pass]+"只返回一行机器指令，不写卡号、解释、额外空格或代码。多条指令用英文分号连接。不确定或无法完整表示则只答 UNKNOWN。"+EffectFunctions.prompt();
  if((r.id.startsWith("GCR/")||SharedLibrary.reviewedRz(r.id))&&!r.rule.startsWith("CX:")&&!r.rule.equals("VANILLA")){
   system="你是WS日文能力分类器。"+CHECKS[pass]+"逐段选择完全匹配的函数。逐个核对支付者、时点、自己或对方回合、等级上下限、特征与区域。不准用近似函数代替。只返回一行指令，英文分号连接，无卡号、解释或空格。任一段不能完整匹配只答 UNKNOWN。\n"+SharedLibrary.prompt(r.rule,pass);
  }
  JSONArray messages=new JSONArray().put(new JSONObject().put("role","system").put("content",system))
    .put(new JSONObject().put("role","user").put("content",card.toString()));
  return new JSONObject().put("model",model).put("temperature",0).put("stream",false)
    .put("max_tokens",128).put("messages",messages).toString();
 }
 private static String string(JsonReader in)throws IOException{
  if(in.peek()!=JsonToken.STRING)throw new IOException();
  return in.nextString();
 }
 private static String field(JsonReader in,HashSet<String> names)throws IOException{
  String key=in.nextName();if(!names.add(key))throw new IOException();
  return key;
 }
 private static String message(JsonReader in)throws IOException{
  HashSet<String> names=new HashSet<>();
  String role=null,content=null;
  in.beginObject();
  while(in.hasNext()){
   switch(field(in,names)){
    case "role":role=string(in);break;
    case "content":content=string(in);break;
    case "tool_calls":
     if(in.peek()==JsonToken.BEGIN_ARRAY){in.beginArray();in.endArray();}else in.nextNull();
     break;
    case "function_call":case "refusal":in.nextNull();break;
    default:in.skipValue();
   }
  }
  in.endObject();
  if(!"assistant".equals(role)||content==null)throw new IOException();
  return content;
 }
 private static String singleChoice(JsonReader in)throws IOException{
  HashSet<String> names=new HashSet<>();
  String result=null,finish=null;
  in.beginArray();in.beginObject();
  while(in.hasNext()){
   switch(field(in,names)){
    case "message":result=message(in);break;
    case "finish_reason":finish=string(in);break;
    default:in.skipValue();
   }
  }
  in.endObject();in.endArray();
  if(!"stop".equals(finish)||result==null)throw new IOException();
  return result;
 }
 static boolean verifies(String raw,EffectAgentRule r){
  return r.acceptsManaged(content(raw));
 }
 static String content(String raw){
  try(JsonReader in=new JsonReader(new StringReader(raw))){
   in.setLenient(false);
   HashSet<String> names=new HashSet<>();
   String reply=null;
   in.beginObject();
   while(in.hasNext()){
    if("choices".equals(field(in,names)))reply=singleChoice(in);
    else in.skipValue();
   }
   in.endObject();
   return in.peek()==JsonToken.END_DOCUMENT?reply:null;
  }catch(IOException|RuntimeException invalid){return null;}
 }
}
