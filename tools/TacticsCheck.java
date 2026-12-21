package cn.m8.wsscan;
import java.util.*;
import java.nio.file.*;
import static cn.m8.wsscan.Duel.*;
import static cn.m8.wsscan.DuelTactics.*;

final class TacticsCheck extends DuelCheck {
 static EffectAgentRule compile(String jp){
  return EffectAgentRule.match("TEST/W01-001","A",jp,"キャラ","red",1,0,2500,1,"[]");
 }
 static void programs(){
  String assist="【永】 応援 このカードの前のあなたのキャラすべてに、パワーを＋Ｘ。Ｘはそのキャラのレベル×500に等しい。";
  String heal="【自】 このカードが手札から舞台に置かれた時、あなたは自分のクロックの上から1枚を、控え室に置いてよい。";
  String power="【永】 あなたのターン中、このカードのパワーを＋1000。";
  String play="【自】 このカードが手札から舞台に置かれた時、そのターン中、このカードのパワーを＋1500。";
  EffectAgentRule r=compile(assist+"\n"+heal);
  check(r.rule.equals("ASSIST_LEVEL;HEAL_TOP")&&r.description().contains("\n"),"composite");
  check(r.accepts(r.prefix()+r.rule)&&!r.accepts(r.prefix()+"ASSIST_LEVEL")&&!r.accepts(r.prefix()+"HEAL_TOP;ASSIST_LEVEL"),"exact");
  check(r.acceptsManaged(r.rule)&&!r.acceptsManaged("ASSIST_LEVEL")&&!r.acceptsManaged("HEAL_TOP;ASSIST_LEVEL")&&!r.acceptsManaged(null)&&!r.acceptsManaged(r.rule+" "),"managed program");
  for(String bad:new String[]{heal+"\n"+play,heal+"\n"+heal,assist+"\n"+heal+"\n"+power,assist+"\nPASS",assist+"\n",assist+"\n"+assist})
   check(compile(bad)==null,"reject "+bad);
  Duel d=new Duel(starters.get(0),starters.get(1),45,0,true);
  d.sides=new Side[]{new Side(0),new Side(1)};d.active=0;d.winner=-1;
  Side s=d.sides[0];s.clock.add(card("01"));
  Card aura=new Card("test","A","","red","char","none",r.rule,1,0,2500,1,false,false);
  Card fighter=new Card("test2","B","","red","char","none",compile(power+"\n"+play).rule,2,0,2000,1,false,false);
  d.place(s,fighter,1,"hand");d.place(s,aura,3,"hand");
  check(s.clock.isEmpty()&&s.waiting.size()==1&&d.power(0,1)==5500,"heal + assist + timed");
  fighter.clearTurn();d.active=1;check(d.power(0,1)==3000,"clear temporal power");
  check(Plan.parse("PRESS")==Plan.PRESS&&Plan.parse("PRESS\n")==null&&Plan.parse("CONTROL;WIN")==null&&Plan.parse(null)==null,"format");
  String prior=snapshot(d);s.hand.add(card("11"));s.deck.add(card("42"));String after=snapshot(d);
  s.hand.set(0,card("60"));s.deck.set(0,card("68"));
  check(!prior.equals(after)&&after.equals(snapshot(d)),"hidden hand/deck");
 }
 static void checkCorpus(String file)throws Exception{
  Set<String> one=new HashSet<>(),two=new HashSet<>();
  for(String row:Files.readAllLines(Paths.get(file))){
   String[] t=row.split("\t",-1);if(t.length!=9)continue;
   EffectAgentRule r=EffectAgentRule.match(t[0],t[1],t[2].replace("\\n","\n"),t[3],t[4],Integer.valueOf(t[5]),Integer.valueOf(t[6]),Integer.valueOf(t[7]),Integer.valueOf(t[8]),"[]");
   if(r!=null){(r.rule.contains(";")?two:one).add(r.id);check(r.accepts(r.prefix()+r.rule)&&!r.description().isEmpty(),"invalid");}
  }
  System.out.println("Nonblank character text only, prefilter IDs single="+one.size()+" double="+two.size());
 }
 public static void main(String[] args)throws Exception{
  for(String line:Files.readAllLines(Paths.get(args[0]))){
   String[] a=line.split("\\|");
   if(a[0].equals("deck")){
    List<Card> l=new ArrayList<>();for(int i=1;i<a.length;i++)l.add(card(a[i]));starters.add(l);
   }else all.put(a[0],new Card(a[0],a[0],"",a[1],a[2],a[3],a[0],Integer.parseInt(a[4]),Integer.parseInt(a[5]),Integer.parseInt(a[6]),Integer.parseInt(a[7]),a[8].equals("1"),true));
  }
  programs();if(args.length>1)checkCorpus(args[1]);
  int diverged=0;
  for(int i=0;i<300;i++){
   Random rng=new Random(i);
   List<Card> a=i<100?starters.get(0):mixed(rng),b=i<100?starters.get(1):mixed(rng);
   Duel search=new Duel(a,b,i,i%2,true,Mode.SEARCH);
   check(search.winner==0||search.winner==1,"search no win "+i);
   for(Side s:search.sides)check(census(s).size()==50,"search census "+i);
   Duel h=new Duel(a,b,i,i%2,i>=25,Mode.BASIC);
   int steps=0;
   while(h.winner<0&&steps++<1000){
    check(!h.actions.isEmpty(),"stuck");h.choose(h.advice);
   }
   check(h.winner==0||h.winner==1,"basic no win "+i);
   for(Side s:h.sides)check(census(s).size()==50,"basic census "+i);
   List<String> previous=new ArrayList<>(h.log);h.replay();
   check(previous.equals(h.log),"replay");
   previous=new ArrayList<>(search.log);search.replay();
   check(previous.equals(search.log),"search replay");
   if(search.winner!=h.winner||search.turn!=h.turn)diverged++;
  }
  check(diverged>0,"strategy inert");
  System.out.println("PASS double effects, privacy, strict parser; 300 search + 300 basic offline replays; divergent outcomes/lengths="+diverged);
 }
}
