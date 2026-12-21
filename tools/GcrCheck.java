package cn.m8.wsscan;
import java.nio.file.*;
import java.util.*;
import static cn.m8.wsscan.Duel.*;

public class GcrCheck extends DuelCheck {
 static Duel d;
 static Side p,o;
 static int cases;
 static Map<String,Card> prints=new LinkedHashMap<>();
 static Card g(String r){return prints.get("GCR/SE48-"+r).copy();}
 static Card put(Side s,int i,String r){Card c=g(r);s.stage[i]=c;c.owner=s;return c;}
 static void fill(List<Card> a,String id,int n){while(n-->0)a.add(g(id));}
 static void reset(){
  d.sides=new Side[]{p=new Side(0),o=new Side(1)};d.active=0;d.turn=5;d.winner=-1;d.phase="主要";d.history.clear();d.cursor=0;
  fill(p.deck,"17",16);fill(o.deck,"17",16);
 }
 static void ok(boolean a,String msg){check(a,msg);cases++;}
 static void rules(){
  reset();Card c=put(p,1,"17");put(p,0,"03");
  ok(c.level()==1&&d.power(0,1)==c.power+2500,"17 <=1 other");put(p,2,"05");ok(c.level()==0&&d.power(0,1)==c.power,"17 two others");
  reset();c=put(p,1,"01");Card t=put(p,0,"10");ok(d.power(0,1)==c.power+3000,"center");fill(p.stock,"17",2);Card b=put(o,0,"12");
  t.state=2;d.reversed(p,t,o,b);ok(t.state==1&&p.stock.size()==1,"save");t.state=2;d.reversed(p,t,o,b);ok(t.state==2&&p.stock.size()==1,"save only once");
  reset();c=put(p,0,"25");put(p,2,"03");ok(d.power(0,0)==c.power+2000,"25 music");d.active=1;ok(d.power(0,0)==c.power,"25 opp");d.active=0;
  fill(p.hand,"46",1);fill(p.waiting,"17",2);p.cx.add(g("47"));d.sharedAttack(p,o,c,0);ok(p.hand.size()==1&&p.waiting.size()==2,"wrong climax");
  p.cx.set(0,g("48"));d.sharedAttack(p,o,c,0);ok(p.hand.size()==2&&count(p.hand,MUSIC)==2&&p.waiting.size()==1,"combo pay discard 1 rec 2");
  reset();c=put(p,3,"28");t=put(p,1,"40");b=put(p,2,"40");ok(d.power(0,1)==t.power+1500&&d.power(0,2)==b.power,"assist level by lane");
  d.act(p,c);ok(c.state==1&&t.buff+b.buff+c.buff==2000,"tap 2000");
  reset();c=put(p,0,"30");put(p,3,"05");put(p,4,"05");put(o,0,"40");d.sharedAttack(p,o,c,0);ok(d.power(0,0)==c.power+7500,"cost2");
  reset();c=put(p,0,"27");put(o,0,"35");d.sharedAttack(p,o,c,0);ok(c.buff==6000,"exact2");put(o,0,"40");d.sharedAttack(p,o,c,0);ok(c.buff==6000,"not3");
  reset();c=put(p,0,"35");b=put(o,0,"35");c.state=2;d.reversed(p,c,o,b);ok(b.state==2,"reverse 2");b=put(o,0,"40");d.reversed(p,c,o,b);ok(b.state==0,"not 3");
  reset();c=put(p,3,"54");p.deck.add(g("48"));p.stock.add(g("16"));d.act(p,c);ok(c.state==1&&p.stock.isEmpty()&&p.waiting.size()==5&&p.hand.size()==1&&top(p.hand).music,"brainstorm search 4");
  reset();c=put(p,3,"11");p.deck.add(g("48"));p.deck.add(g("69"));p.stock.add(g("16"));d.act(p,c);ok(p.hand.size()==2&&p.deck.size()==14&&p.stock.isEmpty(),"recover per cx");
  reset();c=put(p,3,"T01");p.deck.add(g("48"));p.stock.add(g("16"));d.act(p,c);ok(c.state==1&&p.hand.size()==1&&p.deck.size()==11,"brainstorm draw 5");
  reset();c=put(p,3,"07");p.deck.add(g("48"));p.stock.add(g("16"));d.act(p,c);ok(c.state==0&&p.hand.isEmpty()&&p.deck.size()==10,"filter no rest");
  reset();c=put(p,0,"20");p.hand.add(g("24"));d.cxStart(p);ok(c.resDouble&&c.buff==3500&&p.hand.size()==1,"resonance");d.attack(p,o,0,false);ok(p.deck.size()==14&&p.stock.size()==1&&p.waiting.size()==1,"res double pays top");
  reset();c=put(p,0,"20");p.hand.add(g("25"));d.cxStart(p);ok(!c.resDouble&&c.buff==0,"wrong resonance");
  reset();p.waiting.add(g("24"));p.stock.add(g("17"));d.place(p,g("20"),0,"effectHand");ok(p.hand.isEmpty(),"bond only played");d.place(p,g("20"),1,"hand");ok(p.hand.size()==1&&p.stock.isEmpty(),"bond one");
  reset();c=put(p,0,"42");put(p,3,"17");d.cxAbility(p,c,g("51"));ok(c.burnAll&&o.clock.size()==1,"burn1");fill(p.stock,"17",7);fill(p.hand,"17",3);d.encoreAbility(p,c);ok(o.clock.size()==5&&p.stock.isEmpty()&&p.hand.isEmpty(),"burn chunks");
  reset();c=put(p,3,"42");put(p,0,"17");d.cxAbility(p,c,g("51"));ok(!c.burnAll&&o.clock.isEmpty(),"only front");
  reset();c=put(p,0,"41");c.pair=true;d.damagePair(p,o,c,true);d.damagePair(p,o,c,true);ok(p.hand.size()==1&&p.stock.size()==1&&p.waiting.size()==1&&p.deck.size()==13,"cancel once");d.damagePair(p,o,c,false);d.damagePair(p,o,c,false);ok(o.clock.size()==1,"uncancel once");
  reset();fill(p.level,"40",3);c=put(p,1,"44");put(p,0,"17");put(p,2,"17");p.cx.add(g("47"));fill(p.stock,"16",2);fill(p.hand,"46",2);p.hand.add(g("40"));p.hand.add(g("15"));d.endAttack(p,c);
  ok(p.stage[1].id.endsWith("-40")&&p.stage[1].buff==7000&&p.hand.contains(c)&&p.stock.isEmpty(),"44 shows 15, deploy 40 including own buff");
  reset();c=put(p,0,"53");c.state=1;p.level.add(g("58"));p.level.add(g("63"));p.stock.add(g("52"));p.waiting.add(g("62"));d.act(p,c);ok(p.stage[0].id.endsWith("-62")&&p.stock.isEmpty(),"exp call");
  reset();c=put(p,0,"53");c.state=1;p.level.add(g("58"));p.level.add(g("59"));p.stock.add(g("52"));p.waiting.add(g("62"));d.act(p,c);ok(p.stage[0]==null&&p.stock.isEmpty(),"exp too low, paid");
  reset();c=put(p,3,"53");p.level.add(g("52"));p.waiting.add(g("63"));d.act(p,c);ok(c.state==1&&p.exp()==2,"swap level");
  reset();c=put(p,0,"58");p.level.add(g("63"));ok(d.power(0,0)==c.power+2000,"exp attack");d.active=1;ok(d.power(0,0)==c.power,"exp defense");d.active=0;d.sharedAttack(p,o,c,0);ok(p.deck.size()==15&&p.waiting.size()==1,"look2 keep1");
  reset();c=put(p,0,"57");p.stock.add(g("54"));p.deck.add(g("63"));d.sharedAttack(p,o,c,0);ok(p.clock.size()==1&&p.hand.size()==1&&top(p.hand).level<=1&&p.stock.isEmpty(),"clock search");
  reset();c=put(p,0,"59");p.cx.add(g("68"));p.stock.add(g("54"));d.endAttack(p,c);ok(p.hand.size()==1&&p.stock.size()==1&&p.deck.size()==12,"split 4");
  reset();c=put(p,0,"60");p.level.add(g("63"));ok(d.power(0,0)==c.power+3500,"exp 2");
  reset();c=put(p,0,"63");p.level.add(g("63"));p.level.add(g("63"));ok(d.power(0,0)==c.power+5000,"exp4");d.active=1;ok(d.power(0,0)==c.power,"exp4 only own");
  reset();c=put(p,0,"66");p.cx.add(g("69"));p.stock.add(g("54"));p.hand.add(g("58"));p.level.add(g("66"));p.level.add(g("63"));d.sharedAttack(p,o,c,0);ok(o.clock.isEmpty()&&p.stock.size()==1,"need exp6");
  p.level.add(g("59"));d.sharedAttack(p,o,c,0);ok(o.clock.size()==2&&p.stock.isEmpty()&&c.longPower==2000,"exp6");d.end(p);ok(c.longPower==2000,"opponent turn");d.turn++;d.end(o);ok(c.longPower==0,"expire");
  reset();c=put(p,1,"67");b=put(o,1,"17");fill(p.level,"63",2);p.stock.add(g("54"));p.hand.add(g("54"));d.sharedWin(p,c,o,b);ok(o.stage[1]==null&&top(o.clock)==b,"clock win4");
  reset();c=put(p,0,"65");b=put(o,0,"17");fill(p.level,"65",2);p.hand.add(g("54"));d.sharedWin(p,c,o,b);ok(d.soul(1,0)==b.soul-2,"wall");
  reset();c=put(p,0,"32");put(o,3,"35");d.cxAbility(p,c,g("49"));d.damagePair(p,o,c,true);ok(o.stage[3]==null,"cancel level2 back");d.damagePair(p,o,c,false);ok(c.buff==3000&&p.hand.size()==1,"uncancel search");
  reset();d.event(p,g("46"));ok(p.memory.size()==1&&p.hand.size()==1&&p.deck.size()==13,"event memory");p.stock.add(g("11"));p.hand.add(g("48"));p.waiting.add(g("51"));d.cxStart(p);ok(p.stock.isEmpty()&&count(p.hand,x->x.id.endsWith("-51"))==1,"memory swap door");
  reset();p.deck.add(g("68"));d.event(p,g("T16"));ok(p.hand.size()==1&&top(p.hand).cx()&&p.waiting.size()==1,"search climax");
  reset();c=put(p,0,"17");p.deck.add(g("T19"));ok(d.trigger(p,c)==2,"two soul");p.waiting.add(g("47"));p.deck.add(g("68"));ok(d.trigger(p,c)==1&&top(p.hand).cx(),"gate");p.waiting.add(g("17"));p.deck.add(g("47"));ok(d.trigger(p,c)==0&&top(p.hand).ch(),"door");
  reset();c=put(p,1,"43");d.entryEffects(p,c,true);b=put(o,1,"05");o.level.add(g("05"));o.hand.add(g("21"));d.counter(o,p,b);ok(o.hand.size()==1&&b.buff==0,"block backup");c.backupEnd=0;d.counter(o,p,b);ok(o.hand.isEmpty()&&b.buff==500,"music backup");
 }
 static void more(){
  reset();Card c=put(p,0,"02"),t=put(p,1,"17"),b;d.act(p,c);ok(p.stage[0]==null&&t.extra==1,"02 sacrifice soul");
  reset();c=put(p,0,"03");t=put(p,1,"17");b=put(o,0,"12");d.sharedWin(p,c,o,b);ok(t.state==1&&p.pos(t)>=3,"03 move");
  reset();put(p,0,"01");put(p,2,"03");p.hand.add(g("07"));d.place(p,g("04"),1,"hand");ok(p.hand.size()==1&&p.clock.size()==1&&p.deck.size()==14,"04 look count");
  reset();c=put(p,0,"05");d.sharedAttack(p,o,c,0);ok(p.stage[3]!=null&&p.deck.size()==15,"05 back");d.sharedAttack(p,o,c,0);ok(p.deck.size()==15,"05 not empty");
  for(String no:new String[]{"06","52"}){
   reset();c=put(p,0,no);p.stock.add(g("03"));t=g(no.equals("06")?"25":"66");p.waiting.add(g("11"));p.waiting.add(t);d.act(p,c);ok(top(p.hand)==t&&p.stock.isEmpty()&&p.pos(c)<0,no+" name");
  }
  reset();put(p,0,"01");put(p,2,"03");p.hand.add(g("47"));p.waiting.add(g("16"));d.place(p,g("08"),1,"hand");ok(p.deck.size()==15&&p.hand.size()==1&&top(p.hand).music,"08 loot CX recover");
  reset();c=put(p,0,"09");b=put(o,0,"12");fill(p.hand,"12",5);fill(p.stock,"17",5);d.sharedWin(p,c,o,b);ok(o.stage[0]==b&&d.power(0,0)==c.power+2000,"09 stock5 hand5");pop(p.stock);d.sharedWin(p,c,o,b);ok(o.deck.get(0)==b,"09 stock4");
  reset();p.hand.add(g("17"));p.deck.add(g("01"));d.place(p,g("10"),1,"hand");ok(p.hand.isEmpty()&&p.stage[0].id.endsWith("-01")&&p.stage[0].buff==1000,"10 calls 01");
  reset();p.hand.add(g("11"));c=put(p,0,"11");p.stock.add(g("17"));d.iconEffects(p,g("47"));ok(p.stock.size()==1&&p.hand.size()==1&&p.deck.size()==14,"11 door stock");
  reset();p.hand.add(g("46"));p.stock.add(g("11"));d.place(p,g("12"),1,"hand");ok(p.stock.isEmpty()&&p.hand.size()==1&&top(p.hand).music,"12 music search");
  reset();d.place(p,g("13"),0,"hand");c=p.stage[0];ok(c.buff==1500,"13 play");d.leave(p,c,false);ok(p.deck.size()==13&&p.hand.isEmpty(),"13 exit");
  reset();b=put(o,0,"12");d.place(p,g("14"),1,"hand");ok(o.hand.contains(b),"14 front zero");p.hand.add(g("47"));p.stock.add(g("12"));d.leave(p,p.stage[1],false);ok(top(p.hand).ch()&&p.stock.isEmpty(),"14 exit");
  reset();c=put(p,3,"15");t=put(p,0,"17");d.cxAbility(p,c,g("47"));ok(p.hand.contains(c)&&d.sharedAttack(p,o,t,0)==2,"15 force double");
  reset();c=put(p,3,"16");t=put(p,0,"12");d.cxAbility(p,c,g("47"));ok(c.topChecks+t.topChecks==1&&d.power(0,0)==t.power+500,"16 aura/trigger");
  reset();p.stock.add(g("17"));p.hand.add(g("47"));p.waiting.add(g("48"));d.place(p,g("18"),1,"hand");ok(p.deck.size()==13&&p.hand.size()==1&&top(p.hand).cx()&&p.stock.isEmpty(),"18 mill and swap");
  reset();b=put(o,0,"12");b.state=1;for(int i=1;i<5;i++)put(p,i,"13");p.hand.add(g("11"));d.history.add(0);d.history.add(0);d.place(p,g("19"),0,"hand");ok(b.state==0&&o.pos(b)>0&&p.hand.isEmpty(),"19 stand & move");
  reset();t=put(p,0,"12");c=put(p,3,"22");ok(d.power(0,0)==t.power+1000,"22 own");d.active=1;ok(d.power(0,0)==t.power,"22 opp");d.active=0;p.stock.add(g("11"));p.waiting.add(g("40"));d.act(p,c);ok(top(p.hand).level==0,"22 sum zero");
  reset();c=put(p,0,"23");t=put(p,1,"17");d.sharedAttack(p,o,c,0);ok(c.buff==1500&&t.buff==1500,"23 two different");
  reset();c=put(p,0,"24");p.hand.add(g("20"));d.cxStart(p);ok(c.buff==3000&&c.topChecks==1,"24 resonance");
  reset();c=put(p,0,"26");p.hand.add(g("12"));p.deck.add(g("46"));d.leave(p,c,false);ok(top(p.hand).kind.equals("event")&&p.deck.size()==13,"26 L1 event");
  reset();b=put(o,0,"45");d.place(p,g("29"),0,"hand");ok(b.buff==-1000,"29 debuff");d.reversed(p,p.stage[0],o,b);ok(o.deck.get(0)==b,"29 overlevel bottom");
  reset();c=put(p,0,"31");d.cxAbility(p,c,g("48"));p.stock.add(g("17"));ok(d.power(0,0)==c.power+4000&&d.attacking(p,o,c,0)==2&&p.stock.isEmpty(),"31 double");put(p,1,"63");ok(d.power(0,0)==c.power+1000,"31 wrong band");
  reset();b=put(o,1,"42");c=put(p,1,"03");fill(p.level,"12",2);p.stock.add(g("17"));p.hand.add(g("33"));d.counter(p,o,c);ok(c.buff==3000&&c.banishWin,"33 backup");d.wonBattle(p,c,o,b);ok(o.memory.contains(b),"33 banish");
  reset();b=put(o,0,"42");c=put(p,0,"17");fill(p.level,"12",2);fill(p.stock,"17",2);p.hand.add(g("34"));p.hand.add(g("46"));d.counter(p,o,c);ok(o.hand.contains(b)&&p.hand.isEmpty()&&p.stock.isEmpty()&&c.buff==2500,"34 bonus cost");
  reset();c=put(p,1,"17");d.place(p,g("36"),0,"hand");ok(c.revOver&&p.stage[0].revOver,"36 two targets");
  reset();c=put(p,1,"37");put(p,0,"17");put(p,2,"17");b=put(o,1,"01");d.sharedAttack(p,o,c,1);d.sharedWin(p,c,o,b);ok(c.buff==6000&&count(p.on(),x->x.escapeEnd==6)==1,"37 ability");
  reset();for(int i=0;i<4;i++)put(p,i,"17");p.level.add(g("12"));p.stock.add(g("11"));c=g("38");ok(p.can(c),"38 early");p.stage[0]=c;c.owner=p;fill(p.waiting,"12",3);p.cx.add(g("50"));d.encoreAbility(p,c);ok(p.cx.isEmpty()&&p.stock.size()==3&&p.hand.size()==1,"38 rec + stock");
  reset();c=put(p,1,"39");t=put(p,2,"17");b=put(o,1,"40");p.stock.add(g("11"));d.sharedAttack(p,o,t,2);d.sharedWin(p,c,o,b);ok(c.buff==500&&b.freeze&&p.stock.isEmpty(),"39 scale and freeze");
  reset();fill(p.level,"12",2);fill(p.stock,"11",2);for(int i=0;i<3;i++)put(p,i,"17");ok(!p.can(g("40")),"40 need four");put(p,3,"11");ok(p.can(g("40")),"40 early");
  reset();c=put(p,0,"43");t=put(p,1,"42");p.waiting.add(g("51"));fill(p.hand,"12",2);d.sharedAttack(p,o,c,0);ok(p.hand.isEmpty()&&top(p.cx).id.endsWith("-51")&&t.burnAll&&o.clock.size()==1,"43 puts 51 triggers 42");
  reset();c=put(p,1,"44");put(p,0,"17");put(p,2,"17");p.cx.add(g("47"));fill(p.stock,"16",2);fill(p.hand,"46",2);p.hand.add(g("40"));p.hand.add(g("47"));d.endAttack(p,c);ok(p.stage[1]==c&&p.stock.size()==2,"44 wrong reveal");
  reset();p.stock.add(g("11"));fill(o.stock,"01",4);d.place(p,g("45"),0,"hand");ok(o.deck.size()==12&&o.waiting.size()==4&&o.stock.size()==4&&p.stock.isEmpty(),"45 restock");
  reset();b=put(o,0,"17");b.state=1;d.place(p,g("55"),0,"hand");ok(o.pos(b)>=0&&!b.fixedSlot()&&b.state==0&&o.memory.isEmpty(),"55 blink new object");
  reset();p.level.add(g("11"));p.waiting.add(g("66"));d.place(p,g("56"),0,"hand");ok(p.exp()==3&&top(p.waiting).level==0,"56 exchange");
  reset();c=put(p,0,"61");b=put(o,0,"40");p.deck.clear();fill(p.deck,"17",3);fill(p.stock,"01",3);fill(p.level,"01",2);p.hand.add(g("61"));d.counter(p,o,c);ok(c.buff==2500&&p.stock.isEmpty()&&p.waiting.isEmpty()&&p.deck.size()==7,"61 recycle");
  reset();c=put(p,3,"62");t=put(p,0,"12");d.active=1;ok(d.power(0,0)==t.power+1000,"62 opponents turn");
  reset();put(p,0,"63");p.stock.add(g("11"));d.iconEffects(p,g("47"));ok(p.deck.size()==16,"63 no door");d.iconEffects(p,g("68"));ok(p.stock.size()==1&&p.deck.size()==14&&p.hand.isEmpty(),"63 gate");
  reset();fill(p.level,"63",2);fill(p.stock,"11",2);fill(p.waiting,"68",3);ok(!p.can(g("64")),"64 too many cx");pop(p.waiting);ok(p.can(g("64")),"64 early cx");p.clock.add(g("68"));p.hand.add(g("11"));d.place(p,g("64"),0,"hand");ok(p.stock.size()==3&&p.clock.isEmpty()&&p.hand.isEmpty()&&d.power(0,0)==p.stage[0].power+500,"64 heal stock");
  reset();c=put(p,0,"T02");t=put(p,1,"T11");ok(d.power(0,1)==8500,"T02 named aura");put(p,1,"T03");ok(d.power(0,1)==4000,"T03 turn");
  reset();p.deck.add(g("46"));d.place(p,g("T04"),1,"hand");ok(p.deck.size()==16&&p.hand.isEmpty(),"T04 event hit");
  reset();put(p,3,"T05");d.iconEffects(p,g("47"));ok(p.stage[3].longPower==1000,"T05 door");
  reset();c=put(o,1,"T06");d.opponentCX(o);ok(o.stock.contains(c),"T06 opposing CX");
  reset();c=put(o,1,"T07");d.beforeAttack(p,o);ok(o.pos(c)==1,"T07 needs facing");put(p,1,"17");d.beforeAttack(p,o);ok(o.pos(c)!=1,"T07 transfer");
  reset();c=put(p,1,"T08");b=put(o,1,"17");p.cx.add(g("48"));d.sharedWin(p,c,o,b);ok(p.stock.size()==1&&d.power(0,1)==c.power+3500,"T08 center win");
  reset();c=put(p,0,"T09");p.cx.add(g("T17"));fill(p.deck,"46",2);b=put(o,0,"17");d.sharedWin(p,c,o,b);ok(top(p.hand).level==1&&top(p.stock).level==1,"T09 split");
  reset();c=put(p,0,"17");put(o,0,"03");p.stock.add(g("12"));p.level.add(g("11"));p.hand.add(g("T10"));d.counter(p,o,c);ok(c.buff==2000&&p.deck.size()==15&&p.hand.isEmpty(),"T10 reveal");
  reset();c=put(p,0,"T12");put(p,3,"11");put(p,4,"52");ok(d.power(0,0)==c.power+5000,"T12 other rear music");
  reset();c=put(p,3,"T13");t=put(p,0,"11");b=put(o,0,"17");ok(d.power(0,0)==t.power+1500,"T13 band");d.act(p,c);ok(p.deck.get(0)==c&&o.pos(b)!=0,"T13 bottom move");
  reset();c=put(p,0,"T14");b=put(o,0,"40");p.cx.add(g("T18"));p.stock.add(g("17"));d.sharedWin(p,c,o,b);ok(o.clock.contains(b)&&p.stock.isEmpty(),"T14 clock");
  reset();c=put(p,0,"T15");fill(p.hand,"11",2);fill(p.deck,"47",3);d.sharedAttack(p,o,c,0);ok(o.clock.size()==3&&p.hand.isEmpty()&&p.deck.size()==12,"T15 mill7 burn3");
  reset();c=put(p,3,"P01");p.stock.add(g("11"));d.act(p,c);ok(p.hand.size()==1&&p.deck.size()==12&&p.pos(c)<0,"PR look4");
  reset();c=put(p,3,"P03S");p.hand.add(g("11"));d.leave(p,c,false);ok(p.stock.size()==1,"PR exit");
  reset();p.stock.add(g("17"));p.hand.add(g("11"));d.place(p,g("P04S"),0,"hand");ok(p.deck.size()==12&&p.hand.size()==1&&p.stock.isEmpty(),"PR two effects");
  reset();c=put(p,3,"P05S");for(int i=0;i<3;i++)d.place(p,g("17"),i,"hand");ok(c.buff==2000,"PR entry cap");
  reset();p.clock.add(g("P06S"));p.hand.add(g("17"));b=put(o,1,"42");o.waiting.add(g("11"));d.history.add(0);d.cxStart(p);ok(o.waiting.contains(b)&&o.stage[1].id.endsWith("-11"),"PR alarm downgrade");
  reset();b=put(o,4,"42");d.place(p,g("P07S"),0,"hand");ok(b.freeze,"PR rear freeze");
  reset();b=put(o,0,"42");c=put(p,0,"P08");d.act(p,c);ok(o.hand.contains(b)&&p.waiting.contains(c),"PR bounce");
  reset();p.deck.add(g("46"));d.place(p,g("P13"),0,"hand");ok(p.stage[0].buff==2000&&top(p.deck).kind.equals("event"),"PR named event");
 }
 static List<Card> deck(String path)throws Exception{
  DeckCode dc=DeckCode.decode(Files.readString(Paths.get(path)));List<Card> a=new ArrayList<>();
  for(String k:dc.counts.keySet()){check(dc.sids.get(k)==157,"sid");for(int i=0;i<dc.counts.get(k);i++)a.add(prints.get(k));}
  validate(a);return a;
 }
 public static void main(String[] args)throws Exception{
  Set<String> titles=new HashSet<>();
  for(String line:Files.readAllLines(Paths.get(args[0]))){
   String[] a=line.split("\t",-1);Card c=new Card(a[0],a[1],"",a[3],a[4],a[5],a[12],Integer.parseInt(a[6]),Integer.parseInt(a[7]),Integer.parseInt(a[8]),Integer.parseInt(a[9]),false,false).bind(a[10].equals("1"),a[11].equals("1"),a[2]);
   prints.put(c.id,c);if(titles.add(c.title))all.put(c.id,c);
  }
  List<Card> red=deck(args[1]),blue=deck(args[2]);d=new Duel(red,blue,41,0,true);rules();more();
  System.out.println("GCR assertions="+cases+" prints="+prints.size()+" names="+all.size());
  Set<String> programs=new HashSet<>();int steps=0;int[] wins=new int[2];
  for(int i=0;i<1200;i++)try{
   Random rng=new Random(i);List<Card> a=i<200?red:mixed(rng),b=i<200?blue:mixed(rng);
   for(Card x:a)programs.add(x.rule);
   DuelTactics.Mode mode=i%2==0?DuelTactics.Mode.BASIC:DuelTactics.Mode.SEARCH;
   Duel auto=new Duel(a,b,i,i%2,true,mode);
   check(auto.winner==0||auto.winner==1,"no winner");wins[auto.winner]++;
   for(Side s:auto.sides)check(census(s).size()==50,"lost card "+s.n+" "+census(s).size()+" "+auto.log.subList(Math.max(0,auto.log.size()-10),auto.log.size()));
   if(i%6==0||i<20){
    Duel h=new Duel(a,b,i,i%2,false,mode);
    for(int j=0;j<(i<20?700:35)&&h.winner<0;j++){h.choose(i<20?h.advice:rng.nextInt(h.actions.size()));steps++;}
    if(i<20)check(h.log.equals(auto.log)&&h.winner==auto.winner,"replay");
    if(i%6==0&&i>=20){List<String> prev=new ArrayList<>(h.log);h.delegate();check(h.log.subList(0,prev.size()).equals(prev),"changed history");}
    check(h.winner==0||h.winner==1,"no result");for(Side s:h.sides)check(census(s).size()==50,"lost on takeover");
   }
  }catch(Throwable e){throw new AssertionError("seed "+i,e);}
  System.out.println("PASS 1200 GCR games; 20 exact replays; 196 random handoffs; "+steps+" interactive steps; wins "+Arrays.toString(wins)+"; programs in decks "+programs.size());
 }
}
