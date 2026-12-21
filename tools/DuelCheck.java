package cn.m8.wsscan;

import java.nio.file.*;
import java.util.*;
import static cn.m8.wsscan.Duel.*;

public class DuelCheck {
 static Map<String,Card> all=new LinkedHashMap<>();
 static List<List<Card>> starters=new ArrayList<>();
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static Card card(String r){return all.get(r).copy();}
 static List<Card> mixed(Random rng){
  List<Card> a=new ArrayList<>(),low=new ArrayList<>(),high=new ArrayList<>(),cx=new ArrayList<>();
  for(Card x:all.values())if(!x.trigger.equals("unknown")){
   for(int i=0;i<4;i++)(x.cx()?cx:x.level==0?low:high).add(x);
  }
  for(List<Card> pool:Arrays.asList(low,high,cx))Collections.shuffle(pool,rng);
  a.addAll(low.subList(0,19));a.addAll(high.subList(0,23));a.addAll(cx.subList(0,8));return a;
 }
 static Set<Card> census(Side p){
  Set<Card> set=new HashSet<>();
  for(List<Card> zone:Arrays.asList(p.deck,p.stock,p.clock,p.hand,p.memory,p.level,p.waiting,p.cx,p.resolving,p.on())){
   for(Card c:zone){check(set.add(c),"duplicate");for(Card m:c.markers)check(set.add(m),"duplicate marker");}
  }
  return set;
 }
 static void rules(Duel d){
  Side p=d.sides[0]=new Side(0),o=d.sides[1]=new Side(1);d.turn=3;d.winner=-1;d.active=0;
  p.stage[0]=card("11");p.stage[1]=card("11");check(d.power(0,0)==3500,"11");
  p.stage[0]=card("16");p.stage[2]=card("11");check(d.power(0,0)==7500,"16");
  p.cx.add(card("30"));check(d.power(0,0)==8500&&d.soul(0,0)==2,"CX");
  p.stage[3]=card("18");check(d.power(0,0)==9000,"assist");
  p.stock.add(card("05"));p.stock.add(card("15"));p.level.add(card("37"));p.level.add(card("08"));check(p.exp()==0,"experience gate");p.memory.add(card("08"));check(p.exp()==8000&&p.can(card("64")),"8000");
  p.deck.add(card("10"));p.deck.add(card("30"));p.deck.add(card("20"));check(d.damage(p,3)&&p.clock.isEmpty()&&p.waiting.size()==2,"cancel");
  for(int i=0;i<5;i++)p.waiting.add(card("03"));d.draw(p,1);check(p.clock.size()==1&&p.deck.size()==6,"refresh point");
  p.stage[0]=card("26");p.waiting.add(card("25"));d.change(p,p.stage[0]);check(p.stage[0].is("25")&&p.marks()==1,"change");
  d.end(p);check(p.stage[0].is("26")&&p.stage[0].markers.get(0).is("25"),"restore marker");
  p.clock.clear();for(int i=0;i<8;i++)p.clock.add(card("45"));d.level(p);check(p.level.size()==3&&p.clock.size()==1,"level carry");
  p.level.clear();p.clock.clear();p.stock.clear();p.hand.clear();
  p.stage[3]=null;p.stage[0]=card("55");p.stage[1]=card("41");p.stage[2]=card("10");p.cx.clear();p.hand.add(card("69"));p.clock.add(card("41"));
  d.climax(p);check(d.power(0,0)==10500&&!p.boost(),"69 different CX");
  p.stage[4]=card("47");p.stock.add(card("10"));p.deck.add(card("31"));d.act(p,p.stage[4]);check(p.stage[4].state==1,"brainstorm");
  p.stage[0]=card("25");o.stage[0]=card("13");p.cx.clear();p.cx.add(card("32"));
  for(int j=0;j<20;j++)o.deck.add(card("11"));p.deck.add(card("01"));p.deck.add(card("56"));
  d.attack(p,o,0,false);check(o.clock.size()==5&&o.stage[0].state==2,"burn + trigger + front");
  p.stage[0]=card("20");o.stage[0]=card("65");p.deck.add(card("01"));int before=o.clock.size();d.attack(p,o,0,true);
  check(o.clock.size()==before&&o.stage[0].state==0,"side");
  o.stage[0]=null;p.stage[0]=card("11");p.cx.clear();p.deck.add(card("01"));o.clock.clear();d.attack(p,o,0,false);check(o.clock.size()==2,"direct");
 }
 static Card generic(String rule,String tr,int level){
  boolean cx=rule.startsWith("CX:");
  return new Card(rule,rule,"","blue",cx?"cx":"char",tr,rule,level,0,cx?0:1500,cx?0:1,false,false);
 }
 static void edgeCases(Duel d){
  Side p=d.sides[0]=new Side(0),o=d.sides[1]=new Side(1);d.turn=5;d.active=0;d.winner=-1;
  p.stage[0]=card("11");Card attacker=p.stage[0];
  for(int i=0;i<20;i++){p.deck.add(card("05"));o.deck.add(card("11"));}
  p.deck.add(card("68"));p.waiting.add(card("32"));p.waiting.add(card("05"));
  check(d.trigger(p,attacker)==1&&top(p.stock).is("68")&&top(p.hand).is("32")&&p.waiting.size()==1,"gate + soul");
  p.deck.add(card("31"));check(d.trigger(p,attacker)==0&&top(p.hand).is("05"),"door");
  p.deck.add(card("69"));check(d.trigger(p,attacker)==0&&p.hand.size()==3&&p.deck.size()==19,"book");
  p.deck.add(generic("CX:treasure","treasure",0));d.trigger(p,attacker);
  check(p.stock.size()==4&&top(p.stock).is("05")&&top(p.hand).is("CX:treasure"),"treasure replaces normal stock");
  p.deck.add(generic("CX:choice","choice",0));p.waiting.add(card("19"));p.waiting.add(card("11"));d.trigger(p,attacker);
  check(top(p.hand).is("19")&&top(p.waiting).is("11"),"choice soul only");
  p.deck.add(generic("CX:stock","stock1",0));check(d.trigger(p,attacker)==1&&p.stock.size()==7,"stock+soul");
  p.deck.add(generic("CX:bounce","bounce1",0));o.stage[1]=card("65");o.stage[1].immune=true;o.stage[0]=card("11");
  check(d.trigger(p,attacker)==1&&o.stage[1]!=null&&o.stage[0]==null&&top(o.hand).is("11"),"bounce immunity");
  o.hand.clear();o.level.add(card("11"));o.stage[0]=card("45");o.hand.add(generic("BACKUP:1500","none",1));
  o.stage[0].noCounter=true;d.counter(o,p,o.stage[0]);check(o.hand.size()==1,"counter lock");
  o.stage[0].noCounter=false;d.counter(o,p,o.stage[0]);check(o.hand.isEmpty()&&o.stage[0].buff==1500,"free backup");
  o.stock.add(card("40"));o.hand.add(card("17"));int left=p.deck.size();d.counter(o,p,o.stage[0]);
  check(o.stock.isEmpty()&&p.deck.size()==left-3&&o.stage[0].buff==3500,"17 backup");
  p.level.add(card("67"));p.stage[0].markers.add(card("26"));p.deck.add(card("28"));
  d.wonBattle(p,attacker,o,o.stage[0]);check(top(p.hand).is("28")&&p.level.get(0).used,"67 experience");
  p.deck.add(card("25"));d.wonBattle(p,attacker,o,o.stage[0]);check(top(p.deck).is("25"),"67 once");
  p.stage[0]=card("28");p.hand.clear();p.hand.add(card("64"));p.stage[0].state=1;
  d.wonBattle(p,p.stage[0],o,o.stage[0]);check(p.stage[0].restand&&p.stage[0].state==0&&p.hand.isEmpty()&&p.stock.size()==4,"28 re-stand");
  p.stage[0]=generic("LOW_STOCK:1500","none",0);p.stage[3]=generic("ASSIST:500","none",0);
  check(d.power(0,0)==2000,"assist generic");p.stock.clear();check(d.power(0,0)==3500,"low stock");
  p.clock.add(card("01"));p.clock.add(card("02"));d.place(p,generic("HEAL_TOP","none",3),1,"hand");
  check(top(p.clock).is("01")&&top(p.waiting).is("02"),"heal top not bottom");
  p.stage[0]=card("55");p.hand.add(card("05"));p.stage[1]=card("15");p.stage[2]=card("45");p.stage[0].state=2;
  d.simulation=false;d.history.clear();d.cursor=0;d.history.add(1);d.history.add(0);d.leave(p,p.stage[0],true);
  check(p.stage[0].state==1&&p.hand.isEmpty()&&top(p.waiting).is("05"),"hand encore");
  d.simulation=true;d.history.clear();d.cursor=0;
  o.stage[0]=card("14");p.stage[0]=card("14");p.stage[0].state=2;d.reversed(p,p.stage[0],o,o.stage[0]);check(o.stage[0].state==2,"14 no reverse loop");
  for(String[] pair:new String[][]{{"22","20"},{"26","25"},{"52","50"},{"57","56"}}){
   p.stage[0]=card(pair[0]);p.waiting.add(card(pair[1]));d.change(p,p.stage[0]);check(p.stage[0].is(pair[1]),"change "+pair[0]);
   d.end(p);check(p.stage[0].is(pair[0])&&p.stage[0].markers.get(0).is(pair[1]),"restore "+pair[0]);
   d.change(p,p.stage[0]);check(p.stage[0].is(pair[1]),"repeat marker "+pair[0]);
  }
 }
 // One independent witness for each distinct family, not exhaustive tournament conformance.
 static void familyChecks(Duel d){
  check(all.size()==71,"family count");int covered=0;
  for(String r:all.keySet()){
   Side p=d.sides[0]=new Side(0),o=d.sides[1]=new Side(1);
   d.simulation=true;d.cursor=0;d.history.clear();d.phase="主要";d.active=0;d.turn=4;d.winner=-1;
   for(int i=0;i<16;i++){p.deck.add(card("11"));o.deck.add(card("11"));}
   Card a=card(r);if(a.ch())p.stage[0]=a;
   boolean ok=false;
   switch(r){
    case "01":
     p.stage[1]=card("05");d.wonBattle(p,a,o,card("11"));ok=d.power(0,0)==3500&&p.stage[3].state==1&&p.stage[1]==null;break;
    case "02":
     p.clock.add(card("24"));p.hand.add(card("30"));p.stage[0]=null;d.history.addAll(Arrays.asList(0,0));d.place(p,a,0,"hand");
     ok=top(p.hand).is("24")&&top(p.clock).is("30");break;
    case "03":
     p.stage[1]=card("40");d.attacking(p,o,a,0);ok=a.buff==4000&&a.extra==1;break;
    case "04":
     o.stage[0]=card("05");p.stage[0]=null;d.place(p,a,0,"hand");ok=o.stage[0]==null&&top(o.waiting).is("05");break;
    case "05":case "41":
     d.beforeAttack(p,o);ok=a.buff==(r.equals("05")?1500:500);break;
    case "06":
     p.level.add(card("11"));p.waiting.add(card("18"));p.stock.add(card("11"));d.act(p,a);
     ok=p.stage[0].is("18")&&p.waiting.contains(a)&&p.stock.isEmpty();break;
    case "07":
     p.waiting.add(card("30"));p.waiting.add(card("68"));p.waiting.add(card("70"));d.attacking(p,o,a,0);ok=a.buff==1000;break;
    case "08":
     p.deck.add(card("15"));d.reversed(p,a,o,card("11"));ok=p.hand.contains(a)&&top(p.deck).is("15");break;
    case "09":
     p.hand.add(card("32"));p.waiting.add(card("68"));p.stage[0]=null;d.history.add(0);d.place(p,a,0,"hand");ok=has(p.hand,"68")&&has(p.waiting,"32");break;
    case "10":
     p.hand.add(card("30"));d.act(p,a);ok=p.pos(a)<0&&p.deck.size()==16&&p.hand.size()==1&&has(p.waiting,"30");break;
    case "11":
     p.stage[1]=card("11");p.stage[2]=card("11");ok=d.power(0,0)==5000;break;
    case "12":
     o.stage[0]=card("11");p.stage[0]=null;d.place(p,a,0,"hand");d.clean();ok=o.stage[0]==null&&o.waiting.size()==1;break;
    case "13":
     p.stage[1]=card("16");p.stage[2]=card("41");a.markers.add(card("22"));d.attacking(p,o,a,0);
     ok=d.power(0,0)==6000&&p.stage[1].buff+p.stage[2].buff==3000;break;
    case "14":
     o.stage[0]=card("16");a.state=2;d.reversed(p,a,o,o.stage[0]);ok=o.stage[0].state==2;break;
    case "15":
     o.stage[3]=card("01");o.stage[2]=card("24");p.stage[0]=null;d.place(p,a,0,"hand");ok=a.buff==2000;break;
    case "16":
     p.cx.add(card("30"));d.attacking(p,o,a,0);ok=a.combo&&p.hand.size()==1&&p.waiting.size()==3;break;
    case "17":case "19":case "59":{
     p.stage[0]=card("11");p.stock.add(card("05"));p.hand.add(a);p.level.add(card("37"));p.level.add(card("08"));p.memory.add(card("08"));
     if(r.equals("59")){p.stock.add(card("41"));p.hand.add(card("11"));o.stage[0]=card("64");}
     Card b=p.stage[0];d.counter(p,o,b);
     ok=r.equals("17")?b.buff==2000&&o.deck.size()==13:r.equals("19")?b.lv==-1&&p.stock.get(0)==a&&b.buff==2500:
       o.stage[0]==null&&o.deck.get(0).is("64")&&p.stock.isEmpty()&&p.stage[0]==null;break;
    }
    case "18":
     p.stage[3]=a;p.stage[0]=card("25");p.stage[2]=card("25");ok=d.power(0,0)-d.power(0,2)==1500;break;
    case "20":
     o.stage[0]=card("43");o.stage[3]=card("11");p.cx.add(card("33"));d.attacking(p,o,a,0);d.wonBattle(p,a,o,o.stage[0]);ok=a.buff==4000&&top(o.deck).is("43");break;
    case "21":
     p.stock.add(card("01"));o.stage[0]=card("25");o.clock.add(card("11"));d.act(p,a);ok=top(o.clock).is("25")&&o.stage[0].is("11");break;
    case "22":case "26":case "52":case "57":{
     String mate=r.equals("22")?"20":r.equals("26")?"25":r.equals("52")?"50":"56";
     p.waiting.add(card(mate));d.change(p,a);ok=p.stage[0].is(mate)&&top(p.stage[0].markers)==a;
     d.end(p);ok&=p.stage[0]==a&&top(a.markers).is(mate);break;
    }
    case "23":
     p.stage[1]=card("61");p.cx.add(card("31"));p.waiting.addAll(Arrays.asList(card("01"),card("03"),card("05")));
     ok=d.power(0,0)==14000;d.attack(p,o,0,false);ok&=p.cx.isEmpty()&&p.hand.size()==2&&p.stock.size()==2;break;
    case "24":
     p.stage[0]=card("01");p.stage[1]=card("02");p.stage[2]=card("03");p.stage[3]=card("04");
     p.stock.add(card("11"));p.stock.add(card("11"));p.level.add(card("01"));p.level.add(card("02"));ok=p.can(a);p.stage[3]=null;ok&=!p.can(a);break;
    case "25":
     p.cx.add(card("32"));a.markers.add(card("26"));p.stock.add(card("01"));p.stock.add(card("08"));p.hand.add(card("11"));
     d.attacking(p,o,a,0);d.encore(p,o);ok=o.clock.size()==2&&p.hand.isEmpty()&&p.stock.isEmpty();break;
    case "27":
     p.stage[0]=null;p.deck.add(card("27"));p.stock.add(card("11"));d.place(p,a,0,"hand");ok=count(p.on(),x->x.is("27"))==2&&p.stock.isEmpty();break;
    case "28":
     p.stage[1]=card("64");p.cx.add(card("70"));p.deck.add(card("65"));d.attacking(p,o,a,0);ok=a.buff==1000&&o.clock.size()==4;break;
    case "29":
     p.level.add(card("01"));p.level.add(card("02"));p.clock.add(card("10"));d.event(p,a);ok=p.memory.contains(a)&&p.clock.isEmpty();break;
    case "30":case "31":case "32":case "33":case "68":case "70":{
     boolean gate=r.equals("68")||r.equals("70");p.stage[0]=card("11");p.waiting.add(card(gate?"30":"05"));p.deck.add(a);
     ok=d.trigger(p,p.stage[0])==(gate?1:0)&&p.hand.size()==1&&top(p.stock)==a;break;
    }
    case "34":
     d.attacking(p,o,a,0);ok=p.stage[3].is("11")&&p.deck.size()==15;break;
    case "35":
     p.hand.addAll(Arrays.asList(card("30"),card("31"),card("32")));p.waiting.add(card("11"));p.deck.add(card("25"));
     p.stage[0]=null;d.place(p,a,0,"hand");ok=has(p.hand,"11")&&a.returnAt==5;break;
    case "36":
     p.hand.add(card("30"));p.hand.add(card("32"));p.waiting.add(card("25"));p.stage[0]=null;d.place(p,a,0,"hand");
     ok=has(p.hand,"25")&&p.hand.size()==2&&p.waiting.size()==1;break;
    case "37":
     p.stage[0]=null;p.level.add(a);p.level.add(card("08"));ok=p.exp()==0;p.memory.add(card("08"));ok&=p.exp()==8000;break;
    case "38":
     p.waiting.add(card("40"));d.act(p,a);ok=p.clock.get(0).is("40")&&p.hand.size()==1&&p.deck.size()==13&&p.waiting.contains(a);break;
    case "39":
     p.stage[0]=null;p.stock.add(card("08"));p.waiting.add(card("11"));p.clock.add(card("41"));d.place(p,a,0,"hand");ok=p.clock.size()==2&&top(p.clock).is("41")&&p.hand.size()==1&&p.stock.isEmpty();break;
    case "40":
     p.stock.add(card("11"));p.stage[1]=card("03");ok=d.attacking(p,o,a,0)==2&&a.buff==4000&&p.stock.isEmpty();break;
    case "42":
     o.stage[0]=card("11");p.deck.add(card("68"));d.active=1;d.attack(o,p,0,false);ok=p.stage[0]==null&&top(p.stock)==a&&p.clock.isEmpty();break;
    case "43":
     p.stage[0]=null;d.place(p,a,0,"hand");ok=a.buff==2000&&p.deck.size()==16;break;
    case "44":
     o.stage[0]=card("08");p.stage[0]=null;d.place(p,a,0,"hand");ok=o.stage[0].locked;break;
    case "45":
     p.stock.add(card("01"));p.waiting.add(card("25"));d.act(p,a);ok=p.deck.size()==14&&top(p.hand).level==0&&p.stage[0]==null;break;
    case "46":
     o.stage[2]=card("11");d.beforeAttack(o,p);ok=p.stage[2]==a&&p.stage[0]==null;break;
    case "47":
     p.hand.add(card("69"));p.clock.add(card("41"));p.stock.add(card("11"));d.climax(p);ok=a.doubleChecks==1&&a.buff==1000&&d.attacking(p,o,a,0)==2;break;
    case "48":
     o.stage[0]=card("11");a.state=2;d.reversed(p,a,o,o.stage[0]);ok=o.stage[0]==null&&o.deck.size()==17;break;
    case "49":
     d.attacking(p,o,a,0);p.deck.add(card("30"));d.trigger(p,a);ok=a.buff==5000&&p.stock.size()==1&&top(p.stock).is("11");break;
    case "50":
     p.hand.add(card("68"));p.clock.add(card("41"));d.climax(p);d.attacking(p,o,a,0);ok=a.combo&&p.hand.size()==1&&p.deck.size()==13;break;
    case "51":
     p.stage[1]=card("65");d.act(p,a);ok=p.stage[1].immune&&p.stage[1].buff==3500&&p.stage[0]==null;break;
    case "53":
     p.stage[1]=card("08");p.cx.add(card("69"));d.wonBattle(p,a,o,card("01"));ok=p.stage[1].state==1&&p.deck.size()==11&&p.hand.size()==1;break;
    case "54":
     p.level.add(card("65"));p.stage[1]=card("11");p.hand.add(card("41"));p.hand.add(card("46"));p.cx.add(card("69"));
     ok=d.power(0,1)==3000;d.encore(p,o);ok&=p.cx.isEmpty()&&p.hand.size()==3&&p.deck.size()==13;break;
    case "55":
     p.clock.add(card("41"));p.hand.add(card("69"));d.climax(p);ok=a.buff==4000&&a.extra==2&&!p.boost();break;
    case "56":
     p.stock.add(card("41"));p.hand.add(card("01"));o.deck.add(0,card("68"));o.deck.add(0,card("69"));d.wonBattle(p,a,o,card("11"));ok=o.clock.size()==2&&o.waiting.size()==4;break;
    case "58":
     p.stock.addAll(Arrays.asList(card("01"),card("02")));p.hand.addAll(Arrays.asList(card("01"),card("02"),card("03")));o.stage[3]=card("41");
     d.encore(p,o);ok=o.clock.size()==3&&o.stage[3].noAct==5&&p.stock.isEmpty()&&p.hand.isEmpty();break;
    case "60":
     o.stage[0]=card("11");d.act(p,a);ok=p.waiting.contains(a)&&o.stage[0]==null&&top(o.hand).is("11");break;
    case "61":
     p.stage[1]=card("23");a.state=1;d.beforeAttack(o,p);ok=p.stage[1]==a&&p.stage[0].is("23")&&a.state==0&&d.power(0,1)==10000;break;
    case "62":
     p.level.add(card("65"));p.cx.add(card("69"));p.waiting.add(card("01"));o.stage[0]=card("15");d.attacking(p,o,a,0);d.wonBattle(p,a,o,o.stage[0]);
     ok=a.combo&&top(p.hand).is("01")&&o.deck.get(0).is("15");break;
    case "63":
     p.stage[0]=null;p.deck.subList(0,10).clear();p.waiting.add(card("30"));d.place(p,a,0,"hand");ok=p.deck.size()==7&&p.clock.isEmpty()&&p.waiting.isEmpty();break;
    case "64":
     p.level.add(card("37"));p.level.add(card("08"));p.memory.add(card("08"));p.hand.add(card("70"));p.clock.add(card("41"));p.waiting.add(card("28"));
     d.climax(p);ok=has(p.front(),"28")&&p.clock.isEmpty()&&top(p.stock).is("41");break;
    case "65":
     p.cx.add(card("69"));p.level.add(card("65"));d.attacking(p,o,a,0);ok=a.expire&&o.clock.size()==4;d.end(p);ok&=p.waiting.contains(a)&&p.stage[0]==null;break;
    case "66":
     p.stage[0]=null;p.clock.add(card("08"));d.place(p,a,0,"hand");ok=p.clock.isEmpty()&&p.deck.get(0).is("08")&&p.stock.size()==1;break;
    case "67":
     p.waiting.add(card("25"));p.level.add(card("11"));d.history.addAll(Arrays.asList(0,0,0));d.event(p,a);ok=top(p.level)==a&&top(p.hand).is("25")&&top(p.waiting).is("11");break;
    case "69":
     p.stage[0]=card("41");p.stage[1]=card("45");p.hand.add(a);p.clock.add(card("41"));d.climax(p);ok=p.hand.size()==1&&!p.boost()&&d.soul(0,0)==2&&d.soul(0,1)==2;break;
    case "P01":
     o.stock.add(card("15"));o.stock.add(card("11"));o.stage[0]=card("25");d.leave(o,o.stage[0],true);ok=o.stage[0].state==1&&o.stock.isEmpty();break;
   }
   check(ok,"family "+r);covered++;
  }
  System.out.println("PASS "+covered+" CPK rule family scenarios");
 }
 public static void main(String[] args)throws Exception{
  for(String line:Files.readAllLines(Paths.get(args[0]))){
   String[] a=line.split("\\|");
   if(a[0].equals("deck")){
    List<Card> l=new ArrayList<>();for(int i=1;i<a.length;i++)l.add(card(a[i]));starters.add(l);
   }else all.put(a[0],new Card(a[0],a[0],"",a[1],a[2],a[3],a[0],Integer.parseInt(a[4]),Integer.parseInt(a[5]),Integer.parseInt(a[6]),Integer.parseInt(a[7]),a[8].equals("1"),true));
  }
  List<Card> red=starters.get(0),blue=starters.get(1);
  try{validate(red.subList(0,49));throw new AssertionError();}catch(IllegalArgumentException ok){}
  try{validate(Collections.nCopies(50,card("01")));throw new AssertionError();}catch(IllegalArgumentException ok){}
  validate(Collections.nCopies(50,card("11")));
  Duel d=new Duel(red,blue,55,0,true);
  rules(d);edgeCases(d);familyChecks(d);
  int[] wins=new int[3];int steps=0;
  for(int i=0;i<600;i++){
   Random rng=new Random(i);
   List<Card> a=i<100?red:mixed(rng),b=i<100?blue:mixed(rng);
   Duel auto=new Duel(a,b,i,i%2,true);
   check(auto.winner==0||auto.winner==1,"no result "+i);wins[auto.winner]++;
   for(Side s:auto.sides)check(census(s).size()==50,"card conservation "+i+" side "+s.n+" got "+census(s).size());
   if(i%3==0){
    Duel takeover=new Duel(a,b,i,i%2);
    for(int n=0;n<25&&takeover.winner<0;n++)takeover.choose(rng.nextInt(takeover.actions.size()));
    List<String> prefix=new ArrayList<>(takeover.log);takeover.delegate();
    check(takeover.winner==0||takeover.winner==1,"delegate result");
    check(takeover.log.subList(0,prefix.size()).equals(prefix),"delegate changed prior decisions");
    for(Side s:takeover.sides)check(census(s).size()==50,"delegated card conservation "+i+" side "+s.n+" got "+census(s).size()+" "+takeover.log.subList(Math.max(0,takeover.log.size()-10),takeover.log.size()));
   }
   if(i<20){
    Duel human=new Duel(a,b,i,i%2);int n=0;
    while(human.winner<0&&n++<500){check(!human.actions.isEmpty(),"stuck");human.choose(human.advice);steps++;}
    check(human.winner==auto.winner&&human.log.equals(auto.log),"replay "+i);
   }
  }
  System.out.println("PASS 600 matches "+Arrays.toString(wins)+"; 20 interactive replays / "+steps+" decisions; 200 random handoffs; rules + card conservation");
 }
}
