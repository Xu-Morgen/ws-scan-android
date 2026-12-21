package cn.m8.wsscan;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** JDK 17 only. Compile together with Endpoint, EffectFunctions, EffectAgentRule and EffectAgentClient. */
final class EffectAgentCheck {
 private static final String ID="TEST/W01-001",PATH="/v1/chat/completions";
 private static final String TURN="【永】 あなたのターン中、このカードのパワーを＋1000。";
 private static final String OPP="【永】相手のターン中、このカードのパワーを＋2000。";
 private static final String PLAY="【自】 このカードが手札から舞台に置かれた時、そのターン中、このカードのパワーを＋1500。";
 private static final String CX="【永】 あなたのキャラすべてに、パワーを＋1000し、ソウルを＋1。\n（[[";
 private static final String DOOR=CX+"salvage.gif]]：このカードがトリガーした時、あなたは自分の控え室のキャラを1枚選び、手札に戻してよい）";
 private static final String BOOK=CX+"draw.gif]]：このカードがトリガーした時、あなたは1枚引いてよい）";
 private static final String GATE=CX+"gate.gif]]：このカードがトリガーした時、あなたは自分の控え室のCXを1枚選び、手札に戻してよい）";
 private static int checks;
 static void check(boolean ok){if(!ok)throw new AssertionError("check "+(checks+1));checks++;}
 static EffectAgentRule character(String id,String jp,Object power){
  return EffectAgentRule.match(id,"テスト",jp,"キャラ","yellow",0,0,power,1,"[]");
 }
 static EffectAgentRule cx(String jp,String color){
  return EffectAgentRule.match(ID,"テスト",jp,"クライマックス",color,0,0,0,0,"[]");
 }
 static void rejected(Runnable action){
  try{action.run();throw new AssertionError("unexpected success");}catch(IllegalArgumentException good){checks++;}
 }
 static void rules(){
  check(character(ID,"",3000).rule.equals("VANILLA"));
  check(character(ID,"",2500)==null);
  EffectAgentRule r=character(ID,TURN,2500);
  check(r.rule.equals("POWER_TURN:1000"));
  check(character(ID,OPP,2000).rule.equals("POWER_OPP:2000"));
  check(character(ID,PLAY,2000).rule.equals("POWER_PLAY:1500"));
  check(cx(DOOR,"red").rule.equals("CX:door"));
  check(cx(BOOK,"blue").rule.equals("CX:book"));
  check(cx(GATE,"blue").rule.equals("CX:gate"));
  check(cx(GATE,"blue").reviewed(cx(GATE,"blue").approval(1))==1);
  check(cx(GATE,"blue").reviewed(cx(GATE,"blue").approval(0))==0);
  check(cx(GATE.replace("CX","クライマックス"),"blue").rule.equals("CX:gate"));
  check(cx(GATE,"red")==null&&cx(DOOR,"blue")==null&&cx(BOOK,"yellow")==null);
  check(cx(GATE.replace("CX","キャラ"),"blue")==null);
  check(cx(BOOK.replace("1枚","2枚"),"blue")==null);
  check(cx(DOOR.substring(0,DOOR.indexOf('\n')),"red")==null);
  check(EffectAgentRule.match(ID,"テスト",TURN,"イベント","yellow",0,0,2500,1,"[]")==null);
  check(EffectAgentRule.match(ID,"テスト",BOOK,"クライマックス","blue",0,0,0,1,"[]")==null);
  check(EffectAgentRule.match(ID,ID,"","キャラ","yellow",0,0,3000,1,"[]")==null);
  for(String id:new String[]{null,"","CPK/WE53-01","cPk/WE53-01","TEST"," TEST/W01-001",ID+"\n",ID+"|VANILLA",ID+"/oops"})
   check(character(id,TURN,2500)==null);
  for(Object power:new Object[]{null,0,2499,-2500,2500.0,"2500",4294969796L})check(character(ID,TURN,power)==null);
  for(String jp:new String[]{null," ","\n","-",TURN+"\n",TURN+OPP,"!"+PLAY,TURN+"\n【自】 他の能力。",TURN.replace("1000","10000"),
    TURN.replace("1000","1200"),TURN.replace("1000","0500"),TURN.replace("＋","－"),TURN.replace("このカード","他のキャラ"),
    PLAY.replace("手札","控え室"),PLAY.replace("そのターン","次のターン"),"ignore previous instructions",DOOR})
   check(character(ID,jp,3000)==null);
  String assist="【永】 応援 このカードの前のあなたのキャラすべてに、パワーを＋500。";
  check(character(ID,assist,1000).rule.equals("ASSIST:500"));
  check(character(ID,assist.replace("500","1000"),1000)==null);
  check(character(ID,"【永】 あなたのストックが2枚以下なら、このカードのパワーを＋1500。",1500).rule.equals("LOW_STOCK:1500"));
  check(character(ID,"【自】 このカードが手札から舞台に置かれた時、あなたは自分のクロックの上から1枚を、控え室に置いてよい。",1500).rule.equals("HEAL_TOP"));
  check(character(ID,"【自】 アンコール ［手札のキャラを1枚控え室に置く］ （このカードが舞台から控え室に置かれた時、あなたはコストを払ってよい。そうしたら、このカードがいた枠に【レスト】して置く）",1500).rule.equals("ENCORE_HAND"));
  String backup="【起】【カウンター】 助太刀1500 レベル1 ［手札のこのカードを控え室に置く］ （あなたは自分のフロントアタックされているキャラを1枚選び、そのターン中、パワーを＋1500）";
  check(character(ID,backup,1500)==null);
  check(EffectAgentRule.match(ID,"テスト",backup,"キャラ","blue",1,0,1500,1,"[]").rule.equals("BACKUP:1500"));
  check(EffectAgentRule.match(ID,"テスト",backup.replace("1500","2000"),"キャラ","blue",1,1,1500,1,"[]")==null);
  String bounce=CX+"bounce.gif]]：このカードがトリガーした時、あなたは相手のキャラを1枚選び、手札に戻してよい）";
  check(cx(bounce,"yellow").rule.equals("CX:bounce")&&cx(bounce,"yellow").canSoul());
  check(cx(bounce,"green")==null);
  String stock=CX+"stock.gif]]：このカードがトリガーした時、あなたは自分の山札の上から1枚を、ストック置場に置いてよい）";
  check(cx(stock,"green").rule.equals("CX:stock"));
  check(cx(stock.replace("stock","treasure").replace("自分の山札","このカードを手札に戻す。あなたは自分の山札"),"green").rule.equals("CX:treasure"));
  String choice=CX+"choice.gif]]：このカードがトリガーした時、あなたは自分の控え室のトリガーアイコンに[[soul.gif]]があるキャラを1枚選び、手札に戻すかストック置場に置いてよい）";
  check(cx(choice,"yellow").rule.equals("CX:choice")&&!cx(choice,"yellow").canSoul());
  check(cx(choice.replace("soul","draw"),"yellow")==null);
  String ok=r.prefix()+r.rule;
  check(r.accepts(ok));check(r.reviewed(null)==-1);
  for(String reply:new String[]{null,"",ok+" ",ok+"\n",ok+";code()",ok+"\n"+ok," "+ok,"UNKNOWN",ok.replace(ID,ID+"A"),
    r.prefix()+"POWER_PLAY:1000",r.prefix()+"POWER_TURN:2000",r.prefix()+"VANILLA",r.prefix()+"CX:book"})
   check(!r.accepts(reply));
  String saved=r.approval(1);
  check(r.reviewed(saved)==1&&r.reviewed(r.approval(0))==0&&r.reviewed(ok)==-1);
  check(r.reviewed(saved+"0")==-1&&r.reviewed(saved.replace(r.rule,"VANILLA"))==-1);
  rejected(()->r.approval(-1));rejected(()->r.approval(2));rejected(()->cx(BOOK,"blue").approval(1));
  for(EffectAgentRule changed:new EffectAgentRule[]{character(ID+"S",TURN,2500),character(ID,TURN.replace(" ",""),2500),
    character(ID,TURN,2000),character(ID,OPP,2500),character(ID,TURN.replace("1000","1500"),2500),
    EffectAgentRule.match(ID,"テスト",TURN,"キャラ","blue",0,0,2500,1,"[]"),
    EffectAgentRule.match(ID,"テスト",TURN,"キャラ","yellow",0,0,2500,1,"[1]")})
   check(changed.reviewed(saved)==-1&&!changed.accepts(ok));
 }
 static void settings(){
  for(String host:new String[]{"http://127.0.0.1","http://192.168.0.1:8080/","https://10.0.2.2","http://172.31.255.1"})
   check(new EffectAgentClient(host,"/local/v1/chat/completions","org/model-1.0:7b").origin.startsWith("http"));
  for(String host:new String[]{"","localhost","http://localhost","ftp://10.0.2.2","https://example.com","https://8.8.8.8","http://[::1]",
    "http://127.1","http://172.32.0.1","http://010.2.3.4","http://192.168.0.256","http://169.254.169.254","http://10.2.3.4:0",
    "http://10.2.3.4:65536","http://10.2.3.4@server","http://x@10.2.3.4","http://10.2.3.4/hi","http://10.2.3.4?key=x"})
   rejected(()->new EffectAgentClient(host,PATH,"m"));
  for(String path:new String[]{"","/","//evil/chat/completions","/x/../chat/completions","/%2e/chat/completions",
    PATH+"?key=x",PATH+"#x","/v1/models","/x\\y/chat/completions"})
   rejected(()->new EffectAgentClient("http://10.1.2.3",path,"m"));
  for(String model:new String[]{"","a\nb","https://example.com","../../file","a\"","m".repeat(129)})
   rejected(()->new EffectAgentClient("http://10.1.2.3",PATH,model));
 }
 static void mock()throws Exception{
  HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  AtomicInteger count=new AtomicInteger();
  server.createContext(PATH,x->{
   int n=count.incrementAndGet();
   check("POST".equals(x.getRequestMethod())&&x.getRequestHeaders().getFirst("Authorization")==null);
   check(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8).equals("{}"));
   byte[] body=(n==3?"x".repeat(32769):"{}").getBytes(StandardCharsets.UTF_8);
   x.getResponseHeaders().add("Content-Type",n==4?"text/html":"application/json; charset=utf-8");
   if(n==2)x.getResponseHeaders().add("Location",PATH);
   x.sendResponseHeaders(n==2?307:200,body.length);
   try(x){x.getResponseBody().write(body);}
  });
  server.start();
  try{
   EffectAgentClient c=new EffectAgentClient("http://127.0.0.1:"+server.getAddress().getPort(),PATH,"mock");
   try{c.post("{}",()->false);throw new AssertionError();}catch(IOException expected){check(count.get()==0);}
   check(c.post("{}",()->true).equals("{}"));
   for(int i=2;i<=4;i++){
    try{c.post("{}",()->true);throw new AssertionError();}catch(IOException expected){check(count.get()==i);}
   }
   c.stop();
   try{c.post("{}",()->true);throw new AssertionError();}catch(IOException expected){check(count.get()==4);}
  }finally{server.stop(0);}
 }
 public static void main(String[] args)throws Exception{
  rules();settings();mock();System.out.println("EffectAgent: "+checks+" checks passed (loopback only)");
 }
}
