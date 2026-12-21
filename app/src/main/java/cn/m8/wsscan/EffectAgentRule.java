package cn.m8.wsscan;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fail closed. The model can nominate an exact literal, never define behavior.
 * Keep this verifier independent of Android, translations and the network. */
final class EffectAgentRule {
 private static final Pattern ID=Pattern.compile("[A-Za-z0-9]+/[A-Za-z0-9]+-[A-Za-z0-9_@+]+");
 final String id,title,jp,panel,rule;
 final String signature;
 static String featureKey(String[] values){
  StringBuilder key=new StringBuilder("pack-v1:");
  for(String s:values)key.append(s.length()).append(':').append(s);
  return key.toString();
 }
 private EffectAgentRule(String id,String title,String jp,String panel,String extra,String rule){
  this.id=id;this.title=title;this.jp=jp;this.panel=panel;this.rule=rule;
  // Raw JP (not the space-normalised matcher input); bind the rest of the panel too.
  try{
   MessageDigest digest=MessageDigest.getInstance("SHA-256");
   for(String s:new String[]{"effect-v1",id,title,jp,panel,extra,rule}){
    byte[] b=s.getBytes(StandardCharsets.UTF_8);
    digest.update((b.length+":").getBytes(StandardCharsets.US_ASCII));digest.update(b);
   }
   signature=Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest());
  }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
 }
 static boolean eligibleId(String id){
  return id!=null&&id.length()<=64&&ID.matcher(id).matches()&&!id.regionMatches(true,0,"CPK/",0,4);
 }
 private static int number(Object n){
  if(!(n instanceof Integer||n instanceof Long))return -1;
  long x=((Number)n).longValue();
  return x<0||x>20000?-1:(int)x;
 }
 static EffectAgentRule match(String id,String title,String jp,String type,String color,
                              Object lv,Object fee,Object pow,Object damage,String extra){
  if(!eligibleId(id)||title==null||title.trim().isEmpty()||title.equals(id)||title.length()>160||
     title.matches("(?s).*[\\p{Cc}\\p{Cf}].*")||jp==null||jp.length()>384||extra==null||extra.length()>2048||
     !StandardCharsets.UTF_8.newEncoder().canEncode(title+extra)||
     color==null||!color.matches("red|blue|yellow|green"))return null;
  int level=number(lv),cost=number(fee),power=number(pow),soul=number(damage);
  String effect=jp.replaceFirst("^(【[永自]】)[ 　]","$1").replace("\r\n","\n");
  String rule;
  // New compound profiles must be explicitly admitted by series. No fallback
  // to a partial legacy parse when one clause of such a program is missing.
  if(SharedLibrary.reviewedRz(id)){
   if(!"キャラ".equals(type)||level<0||level>3||cost<0||cost>3||power<500||power>15000||power%500!=0||soul<1||soul>2)return null;
   rule=SharedLibrary.matchRz(id,jp);
   if(rule==null)return null;
  }else if(id.startsWith("GCR/")&&!jp.isEmpty()&&!"クライマックス".equals(type)){
   rule=SharedLibrary.match(jp,type,level,cost);
   if(rule==null)return null;
   if("キャラ".equals(type)){
    if(level<0||level>3||cost<0||cost>3||power<500||power>15000||power%500!=0||soul<1||soul>2)return null;
   }else if(!"イベント".equals(type)||power!=0||soul!=0)return null;
  }else if("キャラ".equals(type)){
   if(level<0||level>3||cost<0||cost>3||power<500||power>15000||power%500!=0||soul<1||soul>2)return null;
   String special=EffectFunctions.counterPair(effect,level);
   if(special!=null)rule=special;
   else if(effect.contains("\n")){
    // Compile the entire printed text or nothing. No partial clauses or two colliding triggers.
    String[] lines=jp.replace("\r\n","\n").split("\\n",-1);
    if(lines.length!=2||lines[0].isEmpty()||lines[1].isEmpty())return null;
    String[] ops=new String[2];
    for(int i=0;i<2;i++){
     EffectAgentRule one=match(id,title,lines[i],type,color,lv,fee,pow,damage,extra);
     if(one==null||one.rule.startsWith("BACKUP:")||one.rule.equals("VANILLA"))return null;
     ops[i]=one.rule;
    }
    if(EffectFunctions.group(ops[0]).equals(EffectFunctions.group(ops[1])))return null;
    rule=String.join(";",ops);
   }else if(jp.isEmpty()){
    // Only ordinary, well-known blank stat lines. The user must still check the physical card.
    if(!(level==0&&cost==0&&power==3000&&soul==1||
         level==1&&cost==0&&power==5500&&soul==1||
         level==1&&cost==1&&power==7000&&soul==1||
         level==2&&cost==1&&power==8500&&soul==1||
         level==2&&cost==2&&power==9000&&soul==2))return null;
    rule="VANILLA";
   }else{
    rule=EffectFunctions.character(effect,level);
    if(rule==null)return null;
   }
  }else if("クライマックス".equals(type)&&level==0&&cost==0&&power==0&&soul==0){
   rule=EffectFunctions.climax(effect,color);
   if(rule==null)return null;
  }else return null;
  String panel=type+" "+color+" Lv."+level+" cost="+cost+" power="+power+" soul="+soul;
  EffectAgentRule result=new EffectAgentRule(id,title,jp,panel,extra,rule);
  return SharedLibrary.authentic(id,result.signature)?result:null;
 }
 String description(){
  StringJoiner out=new StringJoiner("\n");
  for(String op:rule.split(";"))out.add(EffectFunctions.explain(op));
  return out.toString();
 }
 // Exact wire format (one line). No JSON coercion, duplicate keys, tools or prose.
 String prefix(){return id+"|"+signature.substring(0,12)+"|";}
 boolean accepts(String reply){return (prefix()+rule).equals(reply);}
 // Managed replies arrive on a unique request ID, not a chat stream. Match the whole program.
 boolean acceptsManaged(String reply){return rule.equals(reply);}
 boolean doubleSoul(){return rule.equals("CX:soul2")||rule.equals("CX:draw2k");}
 boolean canSoul(){return !rule.startsWith("CX:")||rule.equals("CX:gate")||rule.equals("CX:bounce")||rule.equals("CX:stock");}
 String approval(int trigger){
  if(doubleSoul()?trigger!=2:trigger!=0&&(trigger!=1||!canSoul()))throw new IllegalArgumentException("请核对触发图标");
  return signature+"|"+rule+"|"+trigger;
 }
 int reviewed(String value){
  if(doubleSoul())return approval(2).equals(value)?2:-1;
  if(approval(0).equals(value))return 0;
  return canSoul()&&approval(1).equals(value)?1:-1;
 }
}
