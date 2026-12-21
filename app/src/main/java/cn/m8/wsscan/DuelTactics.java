package cn.m8.wsscan;

import java.util.*;
import static cn.m8.wsscan.Duel.*;

/** Local, bounded projections. Never run the real deck/RNG forward to score a branch. */
final class DuelTactics {
 enum Mode { BASIC, SEARCH }
 enum Plan {
  BALANCED("均衡"), PRESS("抢血"), CONTROL("控场"), SAVE("留资源");
  final String label;
  Plan(String label){this.label=label;}
  static Plan parse(String s){
   for(Plan p:values())if(p.name().equals(s))return p;
   return null;
  }
 }
 static Plan local(Side p,Side o){
  if(o.level.size()==3&&o.clock.size()>=2)return Plan.PRESS;
  if(p.hand.size()<=3&&p.front().size()>=2)return Plan.SAVE;
  if(o.front().size()>=2)return Plan.CONTROL;
  return Plan.BALANCED;
 }
 // Numeric aggregate only. In particular no card names, hidden player hand, deck order, seed or log.
 static String snapshot(Duel d){
  StringBuilder out=new StringBuilder("turn=").append(d.turn);
  for(int n:new int[]{1,0}){
   Side s=d.sides[n];
   out.append(n==1?" AI":" opponent").append(" level=").append(s.level.size())
     .append(" clock=").append(s.clock.size()).append(" stock=").append(s.stock.size())
     .append(" hand=").append(s.hand.size()).append(" deck=").append(s.deck.size())
     .append(" lanes(power/soul/level)=");
   for(int i=0;i<3;i++){
    Card c=s.stage[i];
    if(c==null)out.append("- ");
    else out.append(d.power(n,i)).append('/').append(d.soul(n,i)).append('/').append(c.level()).append(' ');
   }
   if(n==1)out.append("playableChars=").append(count(s.hand,x->x.ch()&&s.can(x)))
      .append(" playableCX=").append(count(s.hand,x->x.cx()&&s.can(x)));
  }
  return out.toString();
 }
 static final class Drop {
  int play=-1,slot=-1,score;
 }
 // Two-ply assignment of hand characters to empty lanes with shared stock and hand budget.
 static Drop deploy(Duel d,Side p,Side o,List<Card> plays,Plan plan){
  int free=0;int[] enemy=new int[3];
  for(int i=0;i<5;i++)if(p.stage[i]==null)free|=1<<i;
  for(int i=0;i<3;i++)enemy[i]=d.power(o.n,i);
  int limit=Math.max(0,(d.turn==1?1:3)-p.front().size());
  return branch(plays,enemy,plan,free,limit,p.stock.size(),p.hand.size(),-1,2);
 }
 private static Drop branch(List<Card> cards,int[] enemy,Plan plan,int free,int limit,int stock,int hand,int used,int depth){
  Drop best=new Drop();
  if(free==0||hand<1)return best;
  for(int k=0;k<cards.size();k++){
   Card c=cards.get(k);
   if(k==used||!c.ch()||c.cost>stock)continue;
   boolean support=backer(c)||c.is("18")||c.is("24")||c.is("41")||c.is("47")||c.is("54")||c.hasOp("ASSIST:500")||c.hasOp("ASSIST_LEVEL");
   for(int i=0;i<5;i++){
    if((free&(1<<i))==0||(i>=3?!support:limit<=0))continue;
    int score;
    if(i>=3)score=10+(c.hasOp("ASSIST:500")||c.hasOp("ASSIST_LEVEL")?6:0);
    else{
     int force=c.power+c.opAmount("POWER_TURN:")+c.opAmount("POWER_PLAY:");
     int fight=enemy[i]==0?0:force>enemy[i]?7:force==enemy[i]?2:-4;
     score=12+Math.min(8,force/1500)+(c.soul+(enemy[i]==0?1:0))*(plan==Plan.PRESS?9:4)
           +fight*(plan==Plan.CONTROL?3:1)-(support?6:0);
    }
    score-=c.cost*(plan==Plan.SAVE?7:2);
    if(plan==Plan.SAVE&&hand<=2)score-=16;
    if(depth>1)score+=branch(cards,enemy,plan,free^(1<<i),limit-(i<3?1:0),stock-c.cost,hand-1,k,depth-1).score*3/4;
    if(score>best.score){best.score=score;best.play=k;best.slot=i;}
   }
  }
  return best;
 }
 // Up to three distinct attackers. Compare legal attack permutations and front/side branches.
 // Replan after each real attack: counters, triggers and restands are not presumed known.
 static int attack(Duel d,Side p,Side o,List<Integer> picks,Plan plan){
  int[] value=new int[6];int mask=0;
  int need=28-o.level.size()*7-o.clock.size();
  for(int j=1;j<picks.size();j++){
   int pick=picks.get(j),i=pick%3;mask|=1<<i;
   Card c=p.stage[i],v=o.stage[i];
   int soul=Math.max(0,d.soul(p.n,i)+(v==null?1:pick>=3?-v.level():0));
   int score=7+Math.min(soul,need)*(plan==Plan.PRESS?13:7);
   if(soul>=need)score+=14;
   if(v!=null&&pick<3){
    int diff=d.power(p.n,i)-d.power(o.n,i);
    if(diff>=0)score+=plan==Plan.CONTROL?14:7;
    if(diff<=0)score-=plan==Plan.SAVE?14:plan==Plan.PRESS?3:8;
   }
   if(c.is("07")||c.is("13")&&p.marks()>0)score+=8;
   value[pick]=score;
  }
  return order(picks,value,mask,d.turn==1?1:3)[0];
 }
 private static int[] order(List<Integer> picks,int[] value,int mask,int depth){
  int best=0,score=0;
  for(int j=1;j<picks.size();j++){
   int pick=picks.get(j),bit=1<<(pick%3);
   if((mask&bit)==0)continue;
   int next=value[pick]*16;
   if(depth>1)next+=order(picks,value,mask^bit,depth-1)[1]*7/8;
   if(next>score){best=j;score=next;}
  }
  return new int[]{best,score};
 }
}