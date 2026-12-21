package cn.m8.wsscan;
import java.nio.file.*;
import java.util.*;
import static cn.m8.wsscan.Duel.*;
import cn.m8.wsscan.StageCondition.Field;
import cn.m8.wsscan.StageCondition.Field.Action;

/** Synthetic state checks from generated selectors. No unverified print is promoted. */
public class StageProfilesCheck {
 static int checks,serial;
 static Duel d;
 static Side p,o;
 static String op;
 static void check(boolean b,String s){if(!b)throw new AssertionError(op+" "+s);checks++;}
 static Card make(String op,String title,int lv,String...tags){
  boolean cx=op.startsWith("CX:");
  return new Card("test-"+(++serial),title,"","red",cx?"cx":"char",cx?"book":"none",op,lv,0,1000,1,false,false).features(Arrays.asList(tags));
 }
 static Card plain(){return make("VANILLA","plain"+serial,0);}
 static void fill(List<Card> l,int n){while(l.size()<n)l.add(plain());}
 static Card climax(){return make("CX:book","book",0);}
 static void test(String opcode){
  op=opcode;
  d.sides[0]=p=new Side(0);d.sides[1]=o=new Side(1);
  d.turn=5;d.active=0;p.mine=true;d.winner=-1;d.simulation=true;d.log.clear();
  fill(p.deck,10);fill(o.deck,10);
  String[] raw=SharedLibrary.params(op).split("\t");
  Card c=make(op,"source",1);
  p.stage[0]=c;
  Field f=c.fields[0];
  String name=raw[2].startsWith("NAME")?raw[5]:"match";
  String tag=raw[2].equals("TRAIT")?raw[5]:"other";
  Card a=make("VANILLA",name,0,tag);
  check(f.accepts(a)&&!EffectFunctions.explain(op).contains(op),"positive selector and description");
  if(!raw[2].equals("ANY"))check(!f.accepts(plain()),"wrong selector");
  if(raw[2].startsWith("NAME"))check(f.accepts(make("VANILLA","x"+name,0))==raw[2].equals("NAME_PART"),"exact vs substring");
  if(raw[2].equals("TRAIT")){
   for(int i=5;i<raw.length;i++)check(f.accepts(make("VANILLA","x",0,raw[i])),"trait alternative");
   check(!f.accepts(make("VANILLA",tag,0,"not"+tag)),"title or partial trait");
  }
  int v=f.value;
  switch(f.action){
   case MIN:case EACH:
    check(d.power(0,0)==1000,"exclude self");
    for(int i=1;i<=4;i++){
     p.stage[i]=a.copy();
     check(d.power(0,0)==1000+(f.action==Action.EACH?i*v:i>=f.limit?v:0),"count "+i);
    }
    d.active=1;check(d.power(0,0)==1000+(f.turn.equals("OWN")?0:f.action==Action.EACH?4*v:v),"opponent turn");
    p.stage[4]=null;check(f.count(p,c)==3,"recount");
    break;
   case SELF:check(d.power(0,0)==1000+v,"own");d.active=1;check(d.power(0,0)==1000,"other turn");break;
   case AURA:
    p.stage[3]=a;check(d.power(0,0)==1000&&d.power(0,3)==1000+v,"aura excludes self");
    d.active=1;check(d.power(0,3)==1000+(f.turn.equals("OWN")?0:v),"aura turn");break;
   case SUPPORT:
    p.stage[3]=c;p.stage[0]=a;p.stage[2]=a.copy();
    if(f.limit>0)check(d.power(0,0)==1000,"support level too low");
    a.lv=f.limit;p.stage[2].lv=f.limit;check(d.power(0,0)==1000+v&&d.power(0,2)==1000,"support lane");break;
   case EARLY:
    p.stage[0]=null;for(int i=0;i<3;i++)p.stage[i]=a.copy();
    check(!p.can(c),"early short");p.stage[4]=a;check(p.can(c),"early exact");break;
   case REST:case REST_HEAL:
    p.stage[0]=a;p.stage[3]=c;
    if(f.action==Action.REST_HEAL){fill(p.stock,1);check(!d.usable(p,c),"partial stock");fill(p.stock,2);fill(p.clock,2);}
    check(d.usable(p,c),"rest ready");d.act(p,c);
    check(!d.usable(p,c)&&c.state==1&&a.buff==v&&p.stock.isEmpty()&&p.clock.size()==(v==0?1:0),"pay once");break;
   case ENTER_SELF:d.place(p,c,0,"waiting");check(c.buff==0,"non-hand");p.stage[0]=null;d.place(p,c,0,"hand");check(c.buff==v,"hand");break;
   case ENTER_OTHER:case ENTER_GIVE:case BOTH_GIVE:
    p.stage[0]=a;d.place(p,c,1,"hand");check(a.buff==v&&c.buff==0,"entry target");
    d.attacking(p,o,c,1);check(a.buff==(f.action==Action.BOTH_GIVE?2:1)*v,"both windows");break;
   case ATTACK_GIVE:case ATTACK_OTHER:
    p.stage[1]=a;d.attacking(p,o,c,0);check(c.buff==0&&a.buff==v,"attack grant");break;
   case ALLY_ATTACK:
    p.stage[1]=a;d.attacking(p,o,c,0);check(c.buff==0,"not own attack");d.attacking(p,o,a,1);check(c.buff==v,"ally attack");break;
   case ATK_EACH:
    p.stage[1]=a;p.stage[3]=a.copy();d.attacking(p,o,c,0);p.stage[1]=null;check(c.buff==2*v,"snapshot");break;
   case SEARCH:case BOTH_SEARCH:
    p.deck.add(a);p.hand.add(plain());d.fieldEntry(p,c,true);
    if(f.action==Action.BOTH_SEARCH){
     check(!p.hand.contains(a),"no search stock");fill(p.stock,2);d.fieldEntry(p,c,true);
     check(p.hand.contains(a),"paid entry");p.deck.add(a.copy());d.attacking(p,o,c,0);check(p.stock.isEmpty()&&p.waiting.size()==4,"paid attack");
    }else check(p.hand.contains(a)&&p.waiting.size()==1,"search");
    break;
   case BOND:case REC:case REC_CX:case SAC_REC:
    p.waiting.add(a);d.fieldEntry(p,c,true);check(p.hand.isEmpty()&&!d.usable(p,c),"missing cost");
    p.hand.add(plain());
    if(f.action==Action.SAC_REC){d.act(p,c);check(p.pos(c)<0,"sacrifice");}
    else{
     if(f.action==Action.REC_CX){d.fieldEntry(p,c,true);check(!p.hand.contains(a),"requires CX");p.hand.add(climax());}
     if(f.action==Action.BOND){d.fieldEntry(p,c,false);check(!p.hand.contains(a),"must play");}
     d.fieldEntry(p,c,true);
    }
    check(p.hand.contains(a)&&!p.waiting.contains(a),"recovered");break;
   case STOCK:p.waiting.add(a);d.fieldEntry(p,c,true);check(top(p.stock)==a&&p.known.contains(a),"public stock");break;
   case CLOCK_BOTTOM:p.clock.add(a);p.clock.add(plain());d.fieldEntry(p,c,true);check(p.deck.get(0)==a&&p.clock.size()==1,"selected clock");break;
   case LOOK_DROP:d.fieldEntry(p,c,true);check(p.deck.size()==10-v&&p.waiting.size()==v&&p.hand.isEmpty(),"look then discard");break;
   case REVERSE_LV:
    c.state=2;o.stage[0]=a;a.lv=1;d.reversed(p,c,o,a);check(a.state==0,"above threshold");a.lv=0;d.reversed(p,c,o,a);check(a.state==2,"at threshold");break;
   case BAN_BACKUP:
    d.fieldEntry(p,c,true);o.stage[0]=a;fill(o.level,1);o.hand.add(make("BACKUP:1500","backup",1));
    d.counter(o,p,a);check(a.buff==0,"backup blocked");d.turn++;d.counter(o,p,a);check(a.buff==1500,"backup unblocked");break;
   case BURN2:
    fill(p.stock,2);fill(p.hand,1);d.attacking(p,o,c,0);check(p.stock.size()==2&&o.clock.isEmpty(),"no partial burn");
    fill(p.hand,2);d.attacking(p,o,c,0);check(o.clock.size()==2&&p.waiting.size()==4,"paid burn");
    fill(p.stock,2);fill(p.hand,2);o.deck.add(climax());d.attacking(p,o,c,0);check(o.clock.size()==2&&o.waiting.size()==1,"cancel");break;
   case ATTACK_REVEAL:
    d.attacking(p,o,c,0);check(p.deck.size()==10,"mismatch");p.deck.add(a);d.attacking(p,o,c,0);check(p.deck.size()==10&&p.waiting.contains(a),"reveal loot");break;
   case COUNTER_REVEAL:
    fill(p.level,2);fill(p.stock,1);p.deck.add(a);p.hand.add(make("BACKUP:2000;"+op,"backup",1));
    o.stage[0]=plain();d.counter(p,o,c);check(c.buff==2000&&p.waiting.contains(a)&&p.stock.isEmpty(),"counter + reveal");break;
   case CX_SWAP:
    p.hand.add(climax());p.waiting.add(climax());d.fieldEntry(p,c,true);check(p.waiting.size()==1,"no stock");fill(p.stock,1);
    Card dest=top(p.waiting);d.fieldEntry(p,c,true);check(p.stock.isEmpty()&&top(p.hand)==dest,"swap");break;
   case CX_LOOT:
    p.cx.add(climax());d.attacking(p,o,c,0);check(p.deck.size()==10,"wrong color");
    p.cx.set(0,new Card("x","x","","blue","cx","book","CX:book",0,0,0,0,false,false));d.attacking(p,o,c,0);
    check(p.deck.size()==9&&p.waiting.size()==1,"CX loot");break;
   default:throw new AssertionError(op);
  }
 }
 public static void main(String[] args)throws Exception{
  List<Card> deck=new ArrayList<>();fill(deck,50);d=new Duel(deck,deck,312,0,true);
  List<String> ops=Files.readAllLines(Path.of(args[0])),programs=Files.readAllLines(Path.of(args[1]));
  for(String x:ops)test(x);
  for(String program:programs){
   Card card=make(program,"x",0);
   check(card.copy().fields.length==Arrays.stream(card.ops).filter(x->x.startsWith("V3_")).count(),"copy");
   check(!SharedLibrary.prompt(program,0).contains(" = null"),"description");
  }
  try{make("V3_FAKE","x",0);throw new AssertionError();}catch(IllegalArgumentException expected){checks++;}
  // Synthetic panels and blank triggers exercise combined scripts only.
  // Do not import these cards into a deck or count these games as print verification.
  List<Card> pool=new ArrayList<>();
  for(String program:programs){
   int lv=program.contains("B2500")?2:program.contains("BACKUP:2000")?1:0;
   pool.add(make(program,"sample"+serial,lv,"魔法","武器","Memory Snow"));
  }
  for(int seed=0;seed<120;seed++){
   Collections.shuffle(pool,new Random(9200+seed));
   List<Card> example=new ArrayList<>(pool.subList(0,42));
   for(int i=0;i<8;i++)example.add(make("CX:book","book"+serial,0));
   Duel game=new Duel(example,example,9200+seed,seed%2,true);
   check(game.winner==0||game.winner==1,"finish "+seed);
   for(Side side:game.sides)check(DuelCheck.census(side).size()==50,"conservation "+seed);
  }
  System.out.println("120 synthetic matches; PASS fields="+ops.size()+" prints="+programs.size()+" assertions="+checks);
 }
}
