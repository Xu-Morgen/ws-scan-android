package cn.m8.wsscan;

import java.util.*;
import static cn.m8.wsscan.Duel.*;

/** Regression cases for shared operation semantics, independent of the card recognizer. */
public class EffectFunctionsCheck {
 static Duel d;static Side p,o;static int serial,n;
 static Card make(String op,int level){
  String id="check"+(++serial);boolean cx=op.startsWith("CX:");
  String icon=(op.equals("CX:soul2")||op.equals("CX:draw2k"))?"double":cx?op.substring(3):"none";
  return new Card(id,id,"","red",cx?"cx":"char",icon,op,level,0,cx?0:1000,cx?0:1,false,false);
 }
 static Card vanilla(){return make("VANILLA",0);}
 static void fill(List<Card> list,int size){while(list.size()<size)list.add(vanilla());}
 static void reset(){
  d.sides[0]=p=new Side(0);d.sides[1]=o=new Side(1);d.turn=3;d.winner=-1;d.active=0;
  d.simulation=true;d.history.clear();d.cursor=0;d.actions.clear();d.log.clear();
  fill(p.deck,8);fill(o.deck,8);
 }
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);n++;}
 public static void main(String[] args){
  List<Card> deck=new ArrayList<>();fill(deck,50);d=new Duel(deck,deck,891,0,true);
  reset();p.stage[1]=make("CENTER:1000;HAND6:1500",0);fill(p.hand,5);
  check(d.power(0,1)==2000,"5 cards");fill(p.hand,6);check(d.power(0,1)==3500,"6 cards");
  p.stage[2]=p.stage[1];p.stage[1]=null;check(d.power(0,2)==2500,"outside center");
  p.stage[3]=make("ASSIST:500;ENCORE_HAND",0);check(d.power(0,2)==2500,"wrong support lane");
  p.stage[4]=make("ASSIST:500",0);check(d.power(0,2)==3000,"correct support lane");
  reset();Card c=p.stage[0]=make("FEW:1500",0);p.stage[1]=vanilla();
  check(d.power(0,0)==2500,"one ally");p.stage[2]=vanilla();check(d.power(0,0)==1000,"two allies");
  reset();c=p.stage[0]=make("ACT_POWER:2000",0);check(!d.usable(p,c),"no stock");
  fill(p.stock,1);check(d.usable(p,c),"can activate");d.act(p,c);
  check(p.stock.isEmpty()&&p.waiting.size()==1&&d.power(0,0)==3000,"cost and power");
  reset();p.deck.add(make("CX:soul2",0));d.place(p,make("MILL2_REST_CX",0),0,"hand");
  check(p.waiting.size()==2&&p.stage[0].state==1,"mill2 cx rests");
  d.place(p,make("MILL2_REST_CX",0),1,"waiting");check(p.waiting.size()==2&&p.stage[1].state==0,"not hand");
  reset();p.deck.clear();fill(p.deck,4);fill(p.stock,2);fill(p.waiting,2);d.place(p,make("PLAY_RECYCLE_2",0),0,"hand");
  check(p.deck.size()==8&&p.waiting.isEmpty()&&p.stock.isEmpty(),"recycle cost");
  reset();c=p.stage[0]=make("ATTACK_L3_SOUL",0);o.stage[0]=make("VANILLA",2);d.attacking(p,o,c,0);
  check(d.soul(0,0)==1&&d.power(0,0)==1000,"level 2 not enough");
  o.stage[0]=make("VANILLA",3);d.attacking(p,o,c,0);check(d.soul(0,0)==3&&d.power(0,0)==7000,"level 3");
  reset();c=p.stage[0]=make("ATTACK_BOOST:2500",0);d.attacking(p,o,c,0);check(d.power(0,0)==3500,"target boost");
  reset();c=p.stage[0]=make("REVERSE_L1",0);c.state=2;Card b=o.stage[0]=make("VANILLA",1);
  d.reversed(p,c,o,b);check(b.state==2,"level 1 reverse");b=o.stage[0]=make("VANILLA",2);
  d.reversed(p,c,o,b);check(b.state==0,"level 2 immune");
  c=p.stage[0]=make("BOTTOM_OVER",0);d.reversed(p,c,o,b);check(o.stage[0]==null&&o.deck.get(0)==b,"bottom");
  reset();c=o.stage[3]=make("MOVE_FRONT",0);d.beforeAttack(p,o);check(o.pos(c)>=0&&o.pos(c)<3,"move");
  reset();fill(o.level,2);fill(o.stock,1);c=o.stage[0]=vanilla();o.hand.add(make("BACKUP:2000;MILL3",1));
  o.stage[2]=make("BLOCK_COUNTER_EVENT",0);d.counter(o,p,c);
  check(c.buff==0&&o.stock.size()==1&&o.hand.size()==1,"forbid counter");
  o.stage[2]=null;d.counter(o,p,c);check(c.buff==2000&&o.deck.size()==5&&o.waiting.size()==5&&o.stock.isEmpty(),"cost + backup + mill");
  reset();fill(o.level,2);fill(o.stock,1);c=o.stage[0]=vanilla();b=p.stage[0]=vanilla();o.hand.add(make("BACKUP:3000;MEMORY_ON_WIN",2));
  d.counter(o,p,c);check(c.buff==3000&&c.banishWin&&p.memory.isEmpty(),"defeat not yet");
  b.state=2;d.wonBattle(o,c,p,b);check(p.memory.contains(b)&&p.stage[0]==null,"defeat");
  reset();fill(o.level,2);fill(o.stock,3);o.deck.clear();fill(o.deck,4);c=o.stage[0]=vanilla();o.hand.add(make("BACKUP:2500;RECYCLE_2",2));
  d.counter(o,p,c);check(c.buff==2500&&o.stock.isEmpty()&&o.deck.size()==8&&o.waiting.isEmpty(),"backup cost plus 2");
  reset();fill(p.clock,1);c=p.stage[1]=make("CX_BOOST:1000",0);p.hand.add(make("CX:draw2k",0));d.climax(p);
  check(p.hand.size()==1&&d.soul(0,1)==2&&d.power(0,1)==4000,"draw and targeted boosts");
  reset();c=p.stage[0]=vanilla();p.cx.add(make("CX:soul2",0));check(d.soul(0,0)==3&&d.power(0,0)==1000,"soul2 continuous");
  p.deck.add(make("CX:soul2",0));check(d.trigger(p,c)==2&&p.stock.size()==1,"double soul");
  reset();c=p.stage[0]=vanilla();b=make("VANILLA",1);p.waiting.add(b);p.waiting.add(make("VANILLA",2));p.deck.add(make("CX:standby",0));
  check(d.trigger(p,c)==0&&p.pos(b)>=0&&b.state==1&&p.waiting.size()==1,"standby trigger level bound");
  reset();fill(p.clock,1);b=make("VANILLA",1);p.waiting.add(b);p.hand.add(make("CX:standby",0));d.climax(p);
  check(p.pos(b)>=0&&b.state==1&&d.soul(0,p.pos(b))==1,"standby from hand no blanket boost");
  System.out.println("PASS shared operations: "+n);
 }
}
