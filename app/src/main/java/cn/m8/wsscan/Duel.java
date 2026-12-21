package cn.m8.wsscan;

import java.util.*;
import static cn.m8.wsscan.DuelTactics.*;
import java.util.function.Predicate;
import cn.m8.wsscan.StageCondition.Field;
import cn.m8.wsscan.StageCondition.Field.Action;

/**
 * Offline practice. Decisions are replayed from a fixed shuffle seed, including
 * choices inside a nested ability. No network/model, coroutine, or UI dependency.
 * Last element is the top of any ordered zone. A physical copy has one identity.
 */
final class Duel {
 final QuickStrategy quick;
 boolean pilot(Side p){return quick!=null&&p.n==1;}
 static boolean any(Collection<Card> cards,String op){return count(cards,x->x.hasOp(op))>0;}
 static boolean substring(Card s,Card a){return a.ch()&&s.names.stream().anyMatch(n->a.title.contains(n));}
 static boolean raised(Side p,Card c){return c.hasOp("GROW1")&&count(p.on(),a->a!=c&&substring(c,a))>=1||c.hasOp("GROW2")&&p.mine&&count(p.on(),a->a!=c&&substring(c,a))>=2;}
 static int allies(Side p,Card c){return count(p.on(),x->x!=c&&StageCondition.MAGIC_OR_WEAPON.accepts(x));}
 static boolean earlyClock(Side p,Card c){return c.hasOp("EARLY_CLOCK")&&!c.names.isEmpty()&&count(p.clock,a->a.title.equals(c.names.get(0)))>0;}
 static int freeBack(Side p){return p.stage[3]==null?3:p.stage[4]==null?4:-1;}
 static boolean hit(Side p,Card c){return c.hasOp("CALL")&&c.justPlayed&&!c.used&&p.stock.size()>=2&&p.hand.size()>=1&&p.on().size()>1&&(count(p.waiting,a->named(c,a))>0||count(p.hand,a->named(c,a))>0);}
 boolean rzCan(Side p,Card c){
  if(c.hasOp("MEM4"))return !c.locked&&!p.stock.isEmpty();
  return c.state==0&&(c.hasOp("REST15")||!p.stock.isEmpty()&&(c.hasOp("FREEZE")||c.hasOp("SPIRIT4")&&c.allMembers.test(p,c)));
 }
 void brainstorm(Side p,Card c){
  pay(p,1);c.state=1;
  List<Card> seen=new ArrayList<>();
  for(int i=0;i<4;i++)seen.add(transfer(p,false,p.resolving));
  p.resolving.removeAll(seen);p.waiting.addAll(seen);
  int n=count(seen,Card::cx);
  note("集中 · "+n+" 张高潮");
  frame("ability",p,p.pos(c),c,"resolving","waiting",n,"集中 · "+n+" 张高潮");
  if(c.hasOp("SPIRIT4")){while(n-->0)search(p,c.allMembers::accepts,1,false);}
  else {
   List<Card> targets=filter(foe(p).on(),x->!x.immune);
   targets.sort(Comparator.comparingInt(a->-(a.state==1?20000:0)-a.power));
   while(n-->0&&!targets.isEmpty()){
    Card t=select(p,"冻结 · 对方下次重置不竖置",targets,false,false);
    targets.remove(t);t.freeze=true;note("冻结 "+t.label());
    effect(foe(p),t,1,"冻结 · 下次不重置");
   }
  }
 }
 void enterRz(Side p,Card c){
  c.justPlayed=c.hasOp("CALL");
  if(c.hasOp("BOOST_MATCH_15"))boost(p,c.allMembers::accepts,1500);
  if(c.hasOp("LOOK3"))look(p,3,ANY,false);
  if(c.hasOp("LOOT")){draw(p,1);millHand(p);}
  if(c.hasOp("GIVE10"))boost(p,x->x!=c&&substring(c,x),1000);
  if(c.hasOp("CLOCKFIND")&&cost(p,c,1,null,"顶入钟检索",!(p.level.size()==3&&p.clock.size()>=6)&&(!pilot(p)||p.level.size()<3&&p.hand.size()<7))){transfer(p,false,p.clock);level(p);search(p,x->substring(c,x),1,false);}
 }
 boolean usefulCounter(Side o,Side p,Card defending,Card c){
  int i=o.pos(defending);
  int gap=power(p.n,i)-power(o.n,i);
  int bonus=c.hasOp("B1000")?(count(o.on(),x->substring(c,x))>0?2000:1000):2500;
  return gap>=0&&gap<=bonus||c.hasOp("ANTIHIGH")&&o.stock.size()>=2&&
   count(o.hand,x->x!=c&&StageCondition.MAGIC_OR_WEAPON.accepts(x))>0&&count(p.on(),x->!x.immune&&x.level()>p.level.size())>0;
 }
 void winRz(Side p,Card c,Side o,Card b){
  if(c.hasOp("RESCUE")){
   List<Card> pool=filter(p.on(),x->x!=c&&StageCondition.MAGIC_OR_WEAPON.accepts(x));
   pool.sort(Comparator.comparingInt(x->-x.state));
   Card v=select(p,"横置另一名魔法或武器角色并移到空后列",pool,false,false);
   if(v!=null){
    v.state=1;
    rescue(p,c,v);
    int j=v.fixedSlot()?-1:slot(p,v,"选择空后列",3,4,i->p.stage[i]==null,false);
    if(j>=0){int origin=p.pos(v);p.stage[origin]=null;p.stage[j]=v;shift(p,v,origin);}
   }
  }
  if(c.hasOp("EXILE3")&&allies(p,c)>=3&&o.pos(b)>=0&&yes(p,"将倒置的战斗对手送入回忆？",true))off(o,b,o.memory,false);
  if(c.hasOp("CALL")&&c.justPlayed&&!c.used&&p.pos(c)>=0){
   boolean recommend=hit(p,c);
   c.used=true;
   if(p.stock.size()<2||p.hand.isEmpty()||p.on().size()<2||!yes(p,"支付 2 费、弃 1 手、牺牲其他角色，指定角色登场？",recommend))return;
   pay(p,2);
   List<Card> discard=new ArrayList<>(p.hand);
   discard.sort(Comparator.comparingInt(x->named(c,x)?0:1));
   Card drop=select(p,"支付手牌 · 可弃即将登场的指定角色",discard,false,true);
   p.hand.remove(drop);p.waiting.add(drop);
   List<Card> allies=filter(p.on(),x->x!=c);
   allies.sort(Comparator.comparingInt(x->p.pos(x)<3&&x.state!=0?0:1));
   Card v=select(p,"牺牲其他己方角色",allies,false,true);
   leave(p,v,false);
   Card t=select(p,"指定角色从休息室登场",filter(p.waiting,x->named(c,x)),false,false);
   if(t!=null){
    int j=slot(p,t,"指定角色登场位置",0,4,k->true,false);
    p.waiting.remove(t);place(p,t,j,"waiting");
   }
  }
 }
 static final class Card {
  private int copyIndex=-1;
  final String id,title,text,color,kind,trigger,rule;
  final int level,cost,power,soul;
  final boolean vr,trait;
  final String[] ops;
  final StageCondition allMembers;
  final Field[] fields;
  boolean early(Side p){
   for(Field f:fields)if(f.action==Action.EARLY&&f.count(p,null)>=f.limit)return true;
   return false;
  }
  boolean justPlayed;
  int shieldUntil;
  Set<String> tags=Collections.emptySet();
  Card features(Collection<String> values){
   tags=Collections.unmodifiableSet(new HashSet<>(values));return this;
  }
  boolean music,band,freeze,revOver,burnAll,forceDouble,resDouble,refund,pair,hitUsed,cancelUsed;
  int entries,topChecks,longPower,longEnd,lockUntil,escapeEnd,wallEnd,backupEnd;
  Side owner;
  final List<String> names=new ArrayList<>();
  Card bind(boolean music,boolean band,String jp){
   this.music=ch()&&music;this.band=ch()&&band;
   java.util.regex.Matcher m=java.util.regex.Pattern.compile("「([^」]+)」").matcher(jp);
   while(m.find())names.add(m.group(1));return this;
  }
  int state,buff,extra,lv,noAct,returnAt,doubleChecks,stockOnCX;
  boolean banishWin,locked,noCounter,immune,restand,delayed,combo,expire,changed,used;
  final List<Card> markers=new ArrayList<>();
  Card(String id,String title,String text,String color,String kind,String trigger,String rule,
       int level,int cost,int power,int soul,boolean vr,boolean trait){
   this.id=id;this.title=title;this.text=text;this.color=color;this.kind=kind;
   this.trigger=trigger;this.rule=rule;ops=rule.split(";");allMembers=StageCondition.bind(ops);fields=Field.bind(ops);this.level=level;this.cost=cost;this.power=power;this.soul=soul;
   this.vr=vr;this.trait=trait;
  }
  Card copy(){Card x=new Card(id,title,text,color,kind,trigger,rule,level,cost,power,soul,vr,trait);
   x.music=music;x.band=band;
  x.tags=tags;x.names.addAll(names);return x;}
  boolean is(String r){return rule.equals(r);}
  boolean hasOp(String op){for(String x:ops)if(x.equals(op))return true;return false;}
  int opAmount(String prefix){
   int at=rule.startsWith(prefix)?0:rule.indexOf(";"+prefix)+1;
   if(!rule.startsWith(prefix,at))return 0;
   int end=rule.indexOf(';',at);
   return Integer.parseInt(rule.substring(at+prefix.length(),end<0?rule.length():end));
  }
  boolean fixedSlot(){return locked||lockUntil>0;}
  boolean ch(){return kind.equals("char");}
  boolean cx(){return kind.equals("cx");}
  boolean good(){return ch()&&trait;}
  int level(){return Math.max(0,level+lv+(owner!=null&&raised(owner,this)?1:0)+(hasOp("FEW_LV25")&&owner!=null&&owner.pos(this)>=0&&owner.on().size()<=2?1:0));}
  void clearTurn(){
  justPlayed=false;buff=extra=lv=doubleChecks=stockOnCX=0;
   entries=topChecks=0;revOver=burnAll=forceDouble=resDouble=refund=pair=hitUsed=cancelUsed=false;
   banishWin=locked=noCounter=immune=restand=delayed=combo=expire=used=false;}
  void reset(){clearTurn();state=noAct=returnAt=longPower=longEnd=lockUntil=escapeEnd=wallEnd=backupEnd=0;shieldUntil=0;changed=freeze=false;owner=null;}
  String label(){return id.substring(id.lastIndexOf('-')+1)+" "+title;}
  String brief(){return label()+" · "+(cx()?"CX":"L"+level+"/"+cost+(ch()?" · "+power:" 事件"));}
 }
 static final class Side {
  boolean mine; final Set<Card> known=new HashSet<>();
  final int n;
  final List<Card> deck=new ArrayList<>(),hand=new ArrayList<>(),clock=new ArrayList<>(),
   level=new ArrayList<>(),stock=new ArrayList<>(),waiting=new ArrayList<>(),memory=new ArrayList<>(),cx=new ArrayList<>();
  final List<Card> resolving=new ArrayList<>();
  final Card[] stage=new Card[5];
  Side(int n){this.n=n;}
  String name(){return n==0?"你":"AI";}
  int pos(Card c){for(int i=0;i<5;i++)if(stage[i]==c)return i;return -1;}
  List<Card> on(){return filter(Arrays.asList(stage),x->true);}
  List<Card> front(){return filter(Arrays.asList(stage).subList(0,3),x->true);}
  int others(Card c){return count(on(),x->x!=c&&x.good());}
  boolean all(){return StageCondition.REAL_OR_VR.test(this,null);}
  int marks(){int m=0;for(Card c:front())m+=c.markers.size();return m;}
  int exp(){int n=0;for(Card c:level)n+=c.level;
   return n+(has(level,"08")&&has(memory,"08")?8000*count(level,x->x.is("37")):0);}
  boolean boost(){return !cx.isEmpty()&&!has(cx,"69")&&!has(cx,"CX:soul2")&&!has(cx,"CX:draw2k")&&!has(cx,"CX:standby");}
  boolean blocksHand(){return count(on(),x->x.hasOp("BLOCK_COUNTER_EVENT"))>0;}
  boolean book(){return has(cx,"69")||has(cx,"CX:book");}
  boolean can(Card c){
   if(c.kind.equals("event")&&blocksHand())return false;
   int l=c.level-((c.early(this)||earlyClock(this,c)||c.is("24")&&others(c)>=4||c.is("64")&&exp()>=8000||c.hasOp("EARLY_M4")&&music(this,null)>=4||c.hasOp("EARLY_BAND4")&&count(on(),BAND)>=4||c.hasOp("EARLY_CX2")&&count(waiting,Card::cx)<=2)?1:0);
   return l<=level.size()&&stock.size()>=c.cost&&(!c.cx()&&l<=0||
    count(level,x->x.color.equals(c.color))>0||count(clock,x->x.color.equals(c.color))>0);
  }
 }
 static List<Card> filter(Collection<Card> list,Predicate<Card> f){
  List<Card> a=new ArrayList<>();for(Card x:list)if(x!=null&&f.test(x))a.add(x);return a;
 }
 static int count(Collection<Card> list,Predicate<Card> f){
  int n=0;for(Card x:list)if(x!=null&&f.test(x))n++;return n;
 }
 static boolean has(Collection<Card> list,String rule){return count(list,x->x.is(rule))>0;}
 static Card top(List<Card> list){return list.get(list.size()-1);}
 static Card pop(List<Card> list){return list.remove(list.size()-1);}
 static int amt(Card c){return Integer.parseInt(c.rule.substring(c.rule.indexOf(':')+1));}
 static final String[] SLOT={"前左","前中","前右","后左","后右"};
 static final Predicate<Card> ANY=x->true,STORY=x->x.is("28")||x.is("64"),SONG=x->x.is("16")||x.is("64");
 final List<String> log=new ArrayList<>(),actions=new ArrayList<>();
 final List<Integer> history=new ArrayList<>();
 final List<Card> human,bot;
 final long seed;
 final int first;
 Side[] sides;
 String phase="",prompt="";
 // Presentation only. Bind public choices at the pause, never by card name,
 // zone delta or last selection. None of these fields participate in replay.
 List<Card> offered=Collections.emptyList();
 Card placement;
 int board=-1;
 List<Integer> positions=Collections.emptyList();
 int turn,active,winner=-1,cursor,advice;
 Random rng;
 boolean simulation,delegated;
 final Mode mode;
 Plan tactic=Plan.BALANCED;
 boolean smart(Side p){return p.n==1&&mode!=Mode.BASIC;}
 void strategy(Side p,Side o){
  if(!smart(p))return;
  tactic=local(p,o);
  note(pilot(p)?"AI 快速策略 · 已安装的离线方案":"AI 策略 · "+tactic.label+" · 本地搜索");
 }

 // Presentation tape. Reconstructing a duel rewinds the rules, not the reader.
 // Arm only when the previously unanswered ask() actually consumes an answer.
 // The two AI scorers read the board directly; simulations are silent by default.
 final List<Map<String,Object>> events=new ArrayList<>();
 private final boolean captureDemo;
 private boolean recording,armed;
 private int boundary,sequence,attackNumber,group,route=-1;
 private final List<String> visibleLog=new ArrayList<>();
 List<String> safeLog(){return Collections.unmodifiableList(visibleLog);}
 private void note(String raw,String safe){log.add(raw);visibleLog.add(safe);}

 // Bind across deterministic replay by the private, pre-shuffle copy index.
 // A public token is minted *only* on exposure, never from a seed or deck
 // position. Retire it on crossing into a concealed pile. Do not serialize
 // cards, markers, "known", resolving, hints, or raw history into the tape.
 private final String[] aliases=new String[100];
 private String token(Card c){
  if(c==null)return "";
  int k=c.copyIndex;
  if(k<0)return ""; // detached test cards outside a replay
  if(aliases[k]==null)aliases[k]=Long.toHexString(UUID.randomUUID().getLeastSignificantBits());
  return aliases[k];
 }
 private void conceal(Card c){if(c.copyIndex>=0)aliases[c.copyIndex]=null;}
 private void pile(Map<String,Object> m,String key,List<Card> pile){
  List<String> ids=new ArrayList<>(pile.size()),uids=new ArrayList<>(pile.size());
  for(Card c:pile){ids.add(c.id);uids.add(token(c));}
  m.put(key,ids);m.put(key+"Uids",uids);
 }
 private Map<String,Object> publicSide(Side p){
  Map<String,Object> m=new LinkedHashMap<>();
  m.put("deck",p.deck.size());m.put("stock",p.stock.size());m.put("handCount",p.hand.size());
  if(p.n==0)pile(m,"hand",p.hand);
  pile(m,"level",p.level);pile(m,"clock",p.clock);pile(m,"memory",p.memory);
  pile(m,"waiting",p.waiting);pile(m,"cx",p.cx);
  List<Object> stage=new ArrayList<>(5);
  for(int i=0;i<5;i++){
   Card c=p.stage[i];
   if(c==null){stage.add(null);continue;}
   Map<String,Object> face=new LinkedHashMap<>();
   face.put("id",c.id);face.put("uid",token(c));face.put("state",c.state);
   face.put("power",power(p.n,i));face.put("soul",soul(p.n,i));face.put("level",c.level());
   face.put("markers",c.markers.size());face.put("frozen",c.freeze);
   stage.add(face);
  }
  m.put("stage",stage);return m;
 }
 List<Map<String,Object>> publicSides(){return Arrays.asList(publicSide(sides[0]),publicSide(sides[1]));}
 private void frame(String kind,Side p,int lane,Card face,String from,String to,int n,String label,Object... details){
  if(!recording)return;
  Map<String,Object> m=new LinkedHashMap<>();
  m.put("kind",kind);m.put("seq",++sequence);m.put("turn",turn);m.put("active",active);
  m.put("side",p.n);m.put("phase",phase);m.put("lane",lane);m.put("group",group);
  m.put("id",face==null?"":face.id);m.put("uid",token(face));m.put("from",from);m.put("to",to);
  m.put("fromLane",from.equals("stage")?lane:-1);m.put("toLane",to.equals("stage")?lane:-1);
  m.put("n",n);m.put("actor",p.n);m.put("label",label);m.put("fx","");
  for(int i=0;i<details.length;i+=2)m.put((String)details[i],details[i+1]);
  m.put("sides",publicSides());events.add(m);
  for(Side s:sides){
   for(Card c:s.deck)conceal(c);
   for(Card c:s.stock)conceal(c);
   if(s.n==1)for(Card c:s.hand)conceal(c);
  }
 }
 private static String zone(Side p,List<Card> list){
  if(list==p.deck)return "deck";
  if(list==p.hand)return "hand";
  if(list==p.waiting)return "waiting";
  if(list==p.clock)return "clock";
  if(list==p.level)return "level";
  if(list==p.stock)return "stock";
  if(list==p.memory)return "memory";
  if(list==p.cx)return "cx";
  return "resolving";
 }
 private static boolean open(Side p,List<Card> list){
  return list==p.hand&&p.n==0||list==p.waiting||list==p.clock||list==p.memory||list==p.level||list==p.cx;
 }
 private void shift(Side p,Card c,int origin){shift(p,c,origin,p);}
 private void shift(Side p,Card c,int origin,Side actor){
  if(!recording)return;
  int dest=p.pos(c);
  frame("move",p,dest,c,"stage","stage",1,SLOT[origin]+" → "+SLOT[dest],"fromLane",origin,"actor",actor.n);
 }
 private void effect(Side p,Card c,int n,String label){
  if(recording)frame("ability",p,p.pos(c),c,"stage","stage",n,label);
 }
 private void combo(Side p,Card c,String op,String label){
  if(!recording||p.cx.isEmpty())return;
  String cx=top(p.cx).id;
  boolean book=op.equals("CX4")&&c.id.equals("RZ/S46-059")&&cx.equals("RZ/S46-096")
      ||op.equals("SHIELD")&&c.id.equals("RZ/S55-059")&&cx.equals("RZ/S55-096");
  frame("combo",p,p.pos(c),c,"cx","stage",1,"高潮联动 · "+label,
    "cxId",cx,"cxUid",token(top(p.cx)),"op",op,"fx",book?"aurora":"");
 }
 private void rescue(Side p,Card c,Card v){
  if(recording)frame("ability",p,p.pos(c),c,"stage","stage",1,"救援 · 横置"+SLOT[p.pos(v)],
    "op","RESCUE","fx",c.id.equals("RZ/SE35-02")?"rescue":"","targetLane",p.pos(v),"targetUid",token(v));
 }
 private static int triggerSoul(Card x){
  if(x.trigger.equals("double"))return 2;
  return x.trigger.equals("soul")||x.trigger.equals("gate")||x.trigger.equals("bounce1")||x.trigger.equals("stock1")?1:0;
 }
 private static String icon(Card x){
  switch(x.trigger){
   case "standby":return "待机 · 可横置登场";
   case "treasure":return "宝 · 回手，可加库存";
   case "stock":case "stock1":return "袋 · 可加库存";
   case "choice":return "选 · 回手或库存";
   case "bounce":case "bounce1":return "风 · 可弹回角色";
   case "book":return "书 · 可抽 1 张";
   case "door":return "扉 · 可回收角色";
   case "gate0":case "gate":return "门 · 可回收高潮";
   case "soul":case "double":return "魂";
   default:return "无图标";
  }
 }
 private void turned(Side p,Card c){
  if(recording&&p.pos(c)>=0)frame("reverse",p,p.pos(c),c,"stage","stage",2,SLOT[p.pos(c)]+" · 倒置");
 }
 private void backup(Side p,Card c,Card defending,int before){
  if(recording){
   int n=defending.buff-before;
   frame("counter",p,p.pos(defending),c,"hand","waiting",n,"助太刀 · 力量 +"+n,"targetUid",token(defending));
  }
 }

 void delegate(){events.clear();if(winner<0){delegated=true;advance(history.size());}}
 static final class Stop extends RuntimeException {Stop(){super(null,null,false,false);}}
 static final Stop STOP=new Stop();
 Duel(List<Card> a,List<Card> b,long seed,int first){this(a,b,seed,first,false);}
 Duel(List<Card> a,List<Card> b,long seed,int first,boolean simulation){
  this(a,b,seed,first,simulation,Mode.BASIC);
 }
 Duel(List<Card> a,List<Card> b,long seed,int first,boolean simulation,Mode mode){
  this(a,b,seed,first,simulation,mode,null);
 }
 Duel(List<Card> a,List<Card> b,long seed,int first,boolean simulation,Mode mode,QuickStrategy quick){
  this(a,b,seed,first,simulation,mode,quick,false);
 }
 Duel(List<Card> a,List<Card> b,long seed,int first,boolean simulation,Mode mode,QuickStrategy quick,boolean captureDemo){
  this.captureDemo=captureDemo&&simulation;
  if(quick!=null&&mode!=Mode.SEARCH)throw new IllegalArgumentException("专属策略只允许离线模式");
  this.mode=mode;this.quick=quick;
  validate(a);validate(b);human=new ArrayList<>(a);bot=new ArrayList<>(b);this.seed=seed;this.first=first;
  this.simulation=simulation;if(this.captureDemo)advance(-1);else replay();
 }
 static void validate(List<Card> list){
  if(list.size()!=50)throw new IllegalArgumentException("对战需要正好 50 张，当前 "+list.size()+" 张");
  int cx=0;Map<String,Integer> copies=new HashMap<>();
  for(Card c:list){
   if(c.cx())cx++;
   if(copies.merge(c.title,1,Integer::sum)>(c.is("11")?50:c.is("69")?8:4))
    throw new IllegalArgumentException("同名卡超限（含异画）："+c.title);
   if(c.trigger.equals("unknown"))throw new IllegalArgumentException(c.id+" 的触发图标未核实");
  }
  if(cx>8)throw new IllegalArgumentException("高潮卡最多 8 张，当前 "+cx+" 张");
 }
 Duel restart(){return new Duel(human,bot,new Random().nextLong(),first,simulation,mode,quick,captureDemo);}
 void choose(int index){
  events.clear();
  if(winner!=-1||index<0||index>=actions.size())return;
  history.add(index);advance(history.size()-1);
 }
 void replay(){advance(-2);}
 private void advance(int after){
  events.clear();visibleLog.clear();attackNumber=group=0;route=-1;
  armed=after>=0&&!simulation;boundary=after;recording=false;
  offered=Collections.emptyList();placement=null;board=-1;positions=Collections.emptyList();
  tactic=Plan.BALANCED;
  rng=new Random(seed);sides=new Side[]{new Side(0),new Side(1)};
  turn=1;active=first;cursor=0;winner=-1;actions.clear();log.clear();prompt="";
  try{
   for(Side p:sides){
    for(Card c:(p.n==0?human:bot)){Card copy=c.copy();copy.copyIndex=p.n*50+p.deck.size();p.deck.add(copy);}
    Collections.shuffle(p.deck,rng);draw(p,5);
   }
   phase="起手";note(sides[first].name()+"先攻 · 起手各 5 张");
   if(after==-1&&captureDemo){recording=true;frame("sync",sides[first],-1,null,"","",0,"起手");}
   mulligan(sides[first]);mulligan(sides[1-first]);
   for(;turn<=200;turn++,active=1-active)round(sides[active],sides[1-active]);
   finish(2,"练习回合上限");
  }catch(Stop pause){/* Waiting for a human decision or finished. */}
  finally{recording=armed=false;}
 }
 void note(String s){note(s,s);}
 Side foe(Side p){return sides[1-p.n];}
 void finish(int win,String reason){
  winner=win;phase="终局";prompt=(win==2?"平局":sides[win].name()+"获胜")+" · "+reason;
  frame("finish",sides[win==2?active:win],route,null,"","",win,prompt);
  note(prompt);actions.clear();throw STOP;
 }
 int ask(Side p,String q,List<String> choices,int best){
  return ask(p,q,choices,best,Collections.emptyList(),null,-1,Collections.emptyList());
 }
 int ask(Side p,String q,List<String> choices,int best,List<Card> pool,Card source,int side,List<Integer> slots){
  if(choices.isEmpty())throw new IllegalStateException(q);
  best=Math.max(0,Math.min(best,choices.size()-1));
  if(p.n==1)return best;
  if(armed&&cursor==boundary){recording=true;armed=false;}
  if(cursor<history.size())return history.get(cursor++);
  if(simulation||delegated)return best;
  offered=Collections.unmodifiableList(new ArrayList<>(pool));
  placement=source;board=side;positions=Collections.unmodifiableList(slots);
  prompt=q;actions.addAll(choices);advice=best;
  if(recording)frame("decision",p,route,null,"","",choices.size(),phase+" · 等待选择");
  throw STOP;
 }
 boolean yes(Side p,String q,boolean ai){return ask(p,q,Arrays.asList("发动","跳过"),ai?0:1)==0;}
 int number(Side p,String q,int max,int best){
  List<String> l=new ArrayList<>();for(int i=0;i<=max;i++)l.add(i+" 张");return ask(p,q,l,best);
 }
 int value(Side p,Card c){
  if(c.cx())return count(p.hand,Card::cx)>1?2:8;
  if(c.kind.equals("event"))return 4;
  return c.level>p.level.size()+1?3:6+c.power/2000+(c.level==0&&turn<4?5:0);
 }
 Card select(Side p,String q,List<Card> pool,boolean optional,boolean low){
  if(pool.isEmpty())return null;
  List<String> l=new ArrayList<>();int best=0;
  for(int i=0;i<pool.size();i++){
   Card c=pool.get(i);int a=p.pos(c),b=foe(p).pos(c);
   l.add((a>=0?SLOT[a]+" · ":b>=0?"对方"+SLOT[b]+" · ":"")+c.brief());
   int diff=value(p,c)-value(p,pool.get(best));if(low?diff<0:diff>0)best=i;
  }
  if(pilot(p))best=quick.choose(this,p,q,pool,low,best);
  if(optional){
   if(!pilot(p)&&pool==p.hand&&low&&(p.level.size()>=3&&p.clock.size()>=3||p.hand.size()>=8))best=l.size();
   l.add("不选");
  }
  int i=ask(p,q,l,best,pool,null,-1,Collections.emptyList());return i<pool.size()?pool.get(i):null;
 }
 Card target(Side p,String q,Predicate<Card> f,boolean opp,boolean opt){
  return select(p,q,filter((opp?foe(p):p).on(),x->(!opp||!x.immune)&&f.test(x)),opt,false);
 }
 int slot(Side p,Card source,String q,int lo,int hi,Predicate<Integer> allowed,boolean opt){
  return slotFor(p,p,source,q,lo,hi,allowed,opt);
 }
 int slotFor(Side controller,Side p,Card source,String q,int lo,int hi,Predicate<Integer> allowed,boolean opt){
  List<String> l=new ArrayList<>();List<Integer> slots=new ArrayList<>();int best=-1;
  for(int i=lo;i<=hi;i++)if(allowed.test(i)){
   if(best<0&&p.stage[i]==null)best=l.size();
   slots.add(i);l.add(SLOT[i]+(p.stage[i]==null?" · 空":" · "+p.stage[i].label()));
  }
  if(slots.isEmpty())return -1;
  if(opt)l.add("取消");int i=ask(controller,q,l,Math.max(0,best),Collections.emptyList(),source,p.n,slots);return i<slots.size()?slots.get(i):-1;
 }
 Card move(Side p,String q,List<Card> from,List<Card> to,Predicate<Card> f,boolean opt){
  Card c=select(p,q,filter(from,f),opt,to==p.waiting||to==p.clock);
  if(c!=null){
   from.remove(c);to.add(c);
   Side owner=from==foe(p).waiting?foe(p):p;
   boolean publicFace=open(owner,from)||open(owner,to);
   if(from!=p.hand||to!=p.clock){
    String line=p.name()+" · "+q;
    note(line+"："+c.label(),publicFace?line+"："+c.label():line);
   }
   if(recording)frame(to==owner.stock?"stock":"move",owner,-1,publicFace?c:null,zone(owner,from),zone(owner,to),1,q,"actor",p.n);
  }
  return c;
 }
 void millHand(Side p){move(p,"弃 1 张手牌",p.hand,p.waiting,ANY,false);}
 void pay(Side p,int n){
  int amount=n;
  while(n-->0){Card t=pop(p.stock);p.known.remove(t);p.waiting.add(t);}
  if(recording&&amount>0)frame("stock",p,-1,top(p.waiting),"stock","waiting",-amount,"支付 "+amount+" 库存");
 }
 boolean cost(Side p,Card c,int n,Predicate<Card> discard,String desc,boolean ai){
  if(p.stock.size()<n||discard!=null&&count(p.hand,discard)==0)return false;
  if(!yes(p,c.label()+" · "+desc+"（"+n+" 费"+(discard!=null?"、弃 1":"")+"）",ai))return false;
  pay(p,n);if(discard!=null)move(p,"支付手牌",p.hand,p.waiting,discard,false);if(recording)frame("ability",p,p.pos(c),c,"","",n,desc);return true;
 }
 void mulligan(Side p){
  List<Card> out=new ArrayList<>();
  while(!p.hand.isEmpty()){
   List<String> l=new ArrayList<>();l.add("换牌结束 · 补 "+out.size()+" 张");int best=0;
   for(Card c:p.hand){l.add("换掉 "+c.brief());if(c.level>0||c.cx()&&(pilot(p)||count(p.hand,Card::cx)>1))best=l.size()-1;}
   int i=ask(p,"选择要换掉的手牌，或保留剩余手牌",l,best);
   if(i==0)break;out.add(p.hand.remove(i-1));
  }
  p.waiting.addAll(out);if(recording&&!out.isEmpty())frame("move",p,-1,null,"hand","waiting",out.size(),"换牌 · "+out.size()+" 张");
  draw(p,out.size());note(p.name()+"换了 "+out.size()+" 张");
 }
 void level(Side p){
  while(p.clock.size()>=7){
   Card c=select(p,"升级 · 从最下面 7 张中选择一张留在等级区",new ArrayList<>(p.clock.subList(0,7)),false,false);
   for(int i=0;i<7;i++){Card x=p.clock.remove(0);(x==c?p.level:p.waiting).add(x);}
   note(p.name()+"升到 L"+p.level.size()+" · "+c.label());
   if(recording)frame("level",p,-1,c,"clock","level",p.level.size(),"升至 L"+p.level.size());
   if(p.level.size()>=4)finish(1-p.n,p.name()+"达到等级 4");
  }
 }
 void recycle(Side p){p.deck.addAll(p.waiting);p.waiting.clear();Collections.shuffle(p.deck,rng);
  if(recording)frame("refresh",p,-1,null,"waiting","deck",p.deck.size(),"休息室洗回牌库");}
 void refresh(Side p){
  while(p.deck.isEmpty()){
   if(p.waiting.isEmpty())finish(1-p.n,p.name()+"牌库与休息室均为空");
   recycle(p);Card penalty=pop(p.deck);p.clock.add(penalty);
   frame("move",p,-1,penalty,"deck","clock",1,"刷新点 · 时计 +1");
   note(p.name()+"重洗 · 刷新点 "+penalty.label());level(p);
  }
 }
 // A moved card reaches its destination before refresh. Damage, triggers and
 // brainstorm reveals are held outside the shuffle until they actually resolve.
 Card transfer(Side p,boolean bottom,List<Card> to){
  return transfer(p,bottom,to,0);
 }
 // Keep the original refresh boundary: expose the card when it leaves the deck,
 // even if refresh immediately interrupts for a level decision or ends the game.
 private Card transfer(Side p,boolean bottom,List<Card> to,int exposure){
  refresh(p);Card c=bottom?p.deck.remove(0):pop(p.deck);to.add(c);
  if(recording){
   if(exposure>0)frame("reveal",p,route,c,"deck","resolving",exposure,"伤害翻开 · "+exposure,"isCx",c.cx());
   else if(exposure<0){
    int bonus=triggerSoul(c);
    frame("trigger",p,route,c,"deck","resolving",bonus,"触发 · "+icon(c)+(bonus==0?"":(c.trigger.equals("double")||c.trigger.equals("soul")?" +":" · 魂 +")+bonus),
     "icon",c.trigger,"isCx",c.cx());
   }else if(to==p.hand)frame("draw",p,-1,p.n==0?c:null,"deck","hand",1,"抽牌");
   else if(to==p.stock)frame("stock",p,-1,null,"deck","stock",1,"库存 +1");
   else if(to==p.clock)frame("move",p,-1,c,"deck","clock",1,"牌顶入时计");
   else if(to==p.waiting)frame("move",p,-1,c,"deck","waiting",1,bottom?"牌底送休息室":"牌顶送休息室");
   else if(to==p.resolving)frame("ability",p,-1,c,"deck","resolving",1,"集中 · 翻开");
  }
  refresh(p);return c;
 }
 Card reveal(Side p){refresh(p);Card c=top(p.deck);note(p.name()+"公开 "+c.brief());frame("ability",p,-1,c,"deck","deck",1,"公开牌顶");return c;}
 void draw(Side p,int n){while(n-->0)transfer(p,false,p.hand);}
 List<Card> mill(Side p,int n,boolean bottom){
  List<Card> l=new ArrayList<>();while(n-->0)l.add(transfer(p,bottom,p.waiting));
  note(p.name()+"送休息室 "+l.size()+" 张 · CX "+count(l,Card::cx));return l;
 }
 boolean damage(Side p,int n){
  if(recording)frame("damage",p,route,null,"deck","resolving",Math.max(0,n),n>0?"伤害判定 · "+n+" 点":"伤害为 0");
  if(n<=0){note("伤害为 0");return false;}
  List<Card> l=new ArrayList<>();
  for(int i=0;i<n;i++){
   Card c=transfer(p,false,p.resolving,i+1);l.add(c);
   if(c.cx()){p.resolving.removeAll(l);p.waiting.addAll(l);if(recording)frame("cancel",p,route,c,"resolving","waiting",l.size(),"伤害取消 · "+l.size()+" 张送休息室","points",n);
    note(p.name()+"取消 "+n+" 点 · "+c.label());return true;}
  }
  p.resolving.removeAll(l);p.clock.addAll(l);if(recording)frame("hit",p,route,top(l),"resolving","clock",n,"受到 "+n+" 点伤害");
  note(p.name()+"受到 "+n+" 点伤害");level(p);return false;
 }
 void heal(Side p){if(!p.clock.isEmpty()&&yes(p,"将时计区最下方 1 张送入休息室",true))p.waiting.add(p.clock.remove(0));}
 void boost(Side p,Predicate<Card> f,int n){
  Card x=target(p,"选择角色 · 力量 +"+n,f,false,false);if(x!=null){x.buff+=n;if(recording)effect(p,x,n,"力量 +"+n);note(x.label()+" 力量 +"+n);}
 }
 // Shared functions. Only signed, whole-program-verified packs may reach these hooks.
 static final Predicate<Card> MUSIC=x->x.ch()&&x.music,BAND=x->x.ch()&&x.band;
 static boolean named(Card source,Card target){return source.names.contains(target.title);}
 static boolean comboOn(Side p,Card c){return !p.cx.isEmpty()&&named(c,top(p.cx));}
 static boolean allBand(Side p){return StageCondition.BAND_MEMBERS.test(p,null);}
 static int music(Side p,Card except){return count(p.on(),x->x!=except&&MUSIC.test(x));}
 static boolean backer(Card c){for(Field f:c.fields)if(f.action==Action.AURA||f.action==Action.SUPPORT||f.action==Action.REST)return true;return c.rule.contains("BS4_")||c.hasOp("BS5_DRAW")||c.hasOp("ASSIST_M_LV")||c.hasOp("ASSIST_BAND15")||c.hasOp("AURA_M500")||c.hasOp("AURA_M1")||c.hasOp("TURN_AURA_M1")||c.hasOp("AURA_NAME");}
 int extraPower(Side p,Card c,int i,boolean mine){
  int n=c.longPower;
  for(Field f:c.fields)n+=f.power(p,c,c,i,mine);
  if(c.allMembers!=null&&(c.hasOp("ALL_POWER_1")||c.hasOp("ALL_POWER_2")||mine&&c.hasOp("ALL_MINE_2"))&&c.allMembers.test(p,c))
   n+=c.hasOp("ALL_POWER_1")?1000:2000;
  if(c.hasOp("HAND5:2000")&&p.hand.size()>=5)n+=2000;
  if(c.hasOp("FEW_LV25")&&p.on().size()<=2)n+=2500;
  if(c.hasOp("CENTER_CX_STOCK")&&i==1)n+=2500;
  if(c.hasOp("BACK_M25"))n+=2500*count(p.on(),a->a!=c&&p.pos(a)>=3&&MUSIC.test(a));
  if(p.exp()>=2){
   if(c.hasOp("EXP2_ENCORE"))n+=3500;
   if(c.hasOp("EXP2_2")||mine&&c.hasOp("EXP2_TOP"))n+=2000;
  }
  if(p.exp()>=4){
   if(c.hasOp("EXP4_M_ENCORE"))n+=500;
   if(mine&&c.hasOp("EXP4_TURN5"))n+=5000;
  }
  if(mine){
   if(c.hasOp("TURN_ALL_M2")&&c.allMembers.test(p,c))n+=2000;
   if(c.hasOp("ALL_BAND_ENCORE")&&c.allMembers.test(p,c))n+=3000;
   if(c.hasOp("TURN_OTHER_M15")&&music(p,c)>0)n+=1500;
   if(c.hasOp("TURN_OTHER_M3")&&music(p,c)>0)n+=3000;
   if(c.hasOp("TURN_M2_BATTLE")&&music(p,c)>=2)n+=3500;
  }
  for(Card a:p.on())if(a!=c){
   for(Field f:a.fields)n+=f.power(p,a,c,i,mine);
   if(c.music){
    if(a.hasOp("AURA_M500"))n+=500;
    if(a.hasOp("AURA_M1")||mine&&a.hasOp("TURN_AURA_M1"))n+=1000;
   }
   if(a.hasOp("AURA_NAME")&&named(a,c))n+=1500;
   int j=p.pos(a);
   if(i<3&&j>=3&&i>=j-3&&i<=j-2){
    if(a.hasOp("ASSIST_M_LV")&&c.music)n+=500*c.level();
    if(a.hasOp("ASSIST_BAND15")&&c.band)n+=1500;
   }
  }
  return n;
 }
 void twoTargets(Side p,Predicate<Card> f,boolean reverse){
  List<Card> pool=filter(p.on(),f);
  for(int j=0;j<2;j++){
   Card t=select(p,reverse?"至多 2 个角色 · 倒置时可倒置超等级对手":"至多 2 个音乐角色 · +1500",pool,true,false);
   if(t==null)break;pool.remove(t);if(reverse)t.revOver=true;else t.buff+=1500;
  }
 }
 void revealLoot(Side p,boolean event){
  Card v=reveal(p);if(v.music||event&&v.kind.equals("event")){draw(p,1);millHand(p);}
 }
 void swapLevel(Side p,Predicate<Card> f,boolean optional){
  if(p.level.isEmpty()||count(p.waiting,f)==0)return;
  Card a=select(p,"交换 · 选等级区的卡",p.level,optional,true);
  if(a==null)return;
  Card b=select(p,"交换 · 选休息室的卡",filter(p.waiting,f),false,false);
  p.level.set(p.level.indexOf(a),b);p.waiting.remove(b);p.waiting.add(a);note("等级交换 "+a.label()+" ↔ "+b.label());
 }
 void splitLook(Side p,int n,Predicate<Card> f,boolean show){
  int m=number(p,"查看牌顶几张？",Math.min(n,p.deck.size()),n);
  if(m==0)return;
  List<Card> pool=new ArrayList<>(p.deck.subList(p.deck.size()-m,p.deck.size()));Collections.reverse(pool);
  if(p.n==0)for(Card t:pool)note("查看 "+t.label(),"查看牌顶");
  List<Card> valid=filter(pool,f);
  Card h=select(p,"至多 1 张加入手牌",valid,true,false);
  valid.remove(h);
  Card s=show&&h==null?null:select(p,"至多 1 张放入能量区",valid,true,false);
  for(Card x:pool){p.deck.remove(x);if(show&&(x==h||x==s))note(p.name()+"展示 "+x.label());
   (x==h?p.hand:x==s?p.stock:p.waiting).add(x);}
  if(recording)frame("move",p,-1,null,"deck","",pool.size(),"分配牌顶 · 余牌送休息室");
  refresh(p);
 }
 void chooseTop(Side p){
  int m=number(p,"查看至多 2 张，选 1 张留顶，其余送休息室",Math.min(2,p.deck.size()),2);
  if(m==0)return;
  List<Card> look=new ArrayList<>(p.deck.subList(p.deck.size()-m,p.deck.size()));
  Card keep=select(p,"留在牌顶",look,false,false);
  for(Card t:look)if(t!=keep){p.deck.remove(t);p.waiting.add(t);}
 }
 void onExit(Side p,Card c){
  if(c.hasOp("EXIT_STOCK"))move(p,"手牌 1 张入库存",p.hand,p.stock,ANY,true);
  if(c.hasOp("BOTH_SALVAGE")&&cost(p,c,1,ANY,"回收角色",true))recover(p,Card::ch,false);
  if(c.hasOp("EXIT_LOOK4_L1")&&cost(p,c,0,ANY,"看至多 4 取等级≥1",true))look(p,4,x->x.level>=1,true);
  if(c.hasOp("EXIT_REVEAL3")){
   int m=number(p,"公开牌顶至多 3 张？",Math.min(3,p.deck.size()),p.hand.size()<6?3:0);
   if(m==0)return;
   List<Card> l=new ArrayList<>();while(m-->0){Card v=pop(p.deck);note("公开 "+v.label());l.add(v);}
   move(p,"至多 1 张音乐角色加入手牌",l,p.hand,MUSIC,true);p.waiting.addAll(l);refresh(p);millHand(p);
  }
 }
 // Fields are bound independently at construction; no card IDs or downloaded
 // expressions are interpreted here. Re-evaluate targets at resolution time.
 void fieldReveal(Side p,Field f){
  if(f.accepts(reveal(p))){draw(p,1);millHand(p);}
 }
 void fieldEntry(Side p,Card c,boolean played){
  for(Field f:c.fields)switch(f.action){
   case ENTER_SELF:c.buff+=f.value;break;
   case BOTH_GIVE:case ENTER_GIVE:boost(p,f::accepts,f.value);break;
   case ENTER_OTHER:boost(p,x->x!=c&&f.accepts(x),f.value);break;
   case BOND:case REC:case REC_CX:
    if(f.action==Action.BOND&&!played)break;
    if(cost(p,c,0,f.action==Action.REC_CX?Card::cx:ANY,"回收指定卡",count(p.waiting,f::accepts)>0))recover(p,f::accepts,false);
    break;
   case CX_SWAP:
    if(cost(p,c,1,Card::cx,"回收高潮",count(p.waiting,Card::cx)>0))recover(p,Card::cx,false);
    break;
   case STOCK:
    Card v=move(p,"指定卡入库存",p.waiting,p.stock,f::accepts,true);
    if(v!=null)p.known.add(v);
    break;
   case CLOCK_BOTTOM:
    Card h=select(p,"时计区指定角色送牌库底",filter(p.clock,f::accepts),true,false);
    if(h!=null){p.clock.remove(h);p.deck.add(0,h);}
    break;
   case BAN_BACKUP:
    Card t=target(p,"本回合战斗中对方不能打出助太刀",ANY,false,false);
    if(t!=null)t.backupEnd=turn;
    break;
   case LOOK_DROP:look(p,f.value,ANY,false);millHand(p);break;
   case SEARCH:case BOTH_SEARCH:
    if(cost(p,c,f.action==Action.SEARCH?0:1,ANY,"检索指定卡",true))search(p,f::accepts,1,false);
    break;
   default:break;
  }
 }
 void fieldAttack(Side p,Side o,Card c){
  for(Card a:p.on())if(a!=c)for(Field f:a.fields)
   if(f.action==Action.ALLY_ATTACK&&f.accepts(c))a.buff+=f.value;
  for(Field f:c.fields)switch(f.action){
   case BOTH_GIVE:case ATTACK_GIVE:boost(p,f::accepts,f.value);break;
   case ATTACK_OTHER:boost(p,x->x!=c&&f.accepts(x),f.value);break;
   case ATK_EACH:c.buff+=f.value*f.count(p,c);break;
   case ATTACK_REVEAL:fieldReveal(p,f);break;
   case BOTH_SEARCH:if(cost(p,c,1,ANY,"检索指定卡",true))search(p,f::accepts,1,false);break;
   case CX_LOOT:
    if(!p.cx.isEmpty()&&top(p.cx).color.equals(new String[]{"red","blue","yellow","green"}[f.value])){draw(p,1);millHand(p);}
    break;
   case BURN2:
    if(p.hand.size()>=2&&p.stock.size()>=f.limit&&yes(p,"支付 "+f.limit+" 费弃2，造成 "+f.value+" 点伤害",true)){
     pay(p,f.limit);millHand(p);millHand(p);damage(o,f.value);
    }
    break;
   default:break;
  }
 }
 void entryEffects(Side p,Card c,boolean played){
  fieldEntry(p,c,played);
  Side o=foe(p);
  if(c.music)for(Card x:p.on())if(x!=c&&x.hasOp("ALLY_ENTRY")&&x.entries<2){x.buff+=1000;x.entries++;}
  List<String> ops=new ArrayList<>();
  for(String op:c.ops)if(op.startsWith("PLAY_")&&!op.equals("PLAY_RECYCLE_2")||op.equals("BOTH_SALVAGE")||played&&op.startsWith("BOND_"))ops.add(op);
  while(!ops.isEmpty()){
   int k=0;
   if(ops.size()>1){List<String> l=new ArrayList<>();for(String op:ops)l.add(EffectFunctions.explain(op));k=ask(p,"选择先结算的登场能力",l,0);}
   String op=ops.remove(k);Card t;
   switch(op){
    case "PLAY_SAC_DRAW":case "PLAY_SAC_REVEAL":case "PLAY_SAC_SPLIT":
     if(music(p,c)>0&&yes(p,"牺牲其他音乐角色 1 张 · "+EffectFunctions.explain(op),op.equals("PLAY_SAC_SPLIT"))){
      t=target(p,"选择其他音乐角色",x->x!=c&&MUSIC.test(x),false,false);
      off(p,t,p.waiting,false);
      if(op.equals("PLAY_SAC_DRAW"))draw(p,1);
      else if(op.equals("PLAY_SAC_SPLIT"))splitLook(p,3,ANY,false);
      else{int lv=reveal(p).level;recover(p,x->x.music&&x.level<=lv,false);}
      onExit(p,t);
     }break;
    case "PLAY_PAIR":c.pair=cost(p,c,1,null,"赋予伤害取消和未取消的能力",true);break;
    case "PLAY_NO_BACKUP":c.longPower+=4500;c.longEnd=c.backupEnd=turn+1;break;
    case "PLAY_DRAW_BUFF":if(yes(p,"抽 1",true))draw(p,1);c.buff+=2000;break;
    case "PLAY_BOUNCE_TWO":
     t=target(p,"对手至多 1 个角色回手",ANY,true,true);if(t!=null)off(o,t,o.hand,false);
     if(move(p,"可弃 1 再弹回对手角色",p.hand,p.waiting,ANY,true)!=null){t=target(p,"对手角色回手",ANY,true,false);if(t!=null)off(o,t,o.hand,false);}break;
    case "PLAY_DOWNGRADE":if(cost(p,c,0,ANY,"对手降级交换",false))downgrade(p);break;
    case "PLAY_DEPLOY":
     t=select(p,"手牌等级不高于自身等级的角色登场",filter(p.hand,x->x.ch()&&x.level<=p.level.size()),true,false);
     if(t!=null){int slot=slot(p,t,"登场位置",0,4,x->true,false);p.hand.remove(t);place(p,t,slot,"effectHand");}
     if(p.pos(c)>=0)c.buff+=2000;break;
    case "PLAY_CLOCK_LOOK":
     if(!p.hand.isEmpty()&&yes(p,"手牌 1 张入时计，按其他音乐数看牌",music(p,c)>=2&&p.level.size()<3)){
      move(p,"放入时计",p.hand,p.clock,ANY,false);level(p);look(p,music(p,c),ANY,false);
     }break;
    case "PLAY_ORDER2":inspect(p,p,2,false);break;
    case "PLAY_MUSIC_15":boost(p,MUSIC,1500);break;
    case "PLAY_TOP_WAIT":
     if(ask(p,"查看牌顶 "+top(p.deck).brief(),Arrays.asList("留在顶部","送休息室"),0)==1)transfer(p,false,p.waiting);
     break;
    case "PLAY_M2_LOOT":if(music(p,c)>=2&&yes(p,"抽 1 弃 1",true)){draw(p,1);millHand(p);}break;
    case "PLAY_DROP_CX_M":if(cost(p,c,0,Card::cx,"回收音乐角色",count(p.waiting,MUSIC)>0))recover(p,MUSIC,false);break;
    case "PLAY_SEARCH_M":if(cost(p,c,1,ANY,"检索音乐角色",true))search(p,MUSIC,1,false);break;
    case "PLAY_BOUNCE0":
     t=target(p,"对手前列 L0 回手",x->o.pos(x)<3&&x.level()==0,true,true);if(t!=null)off(o,t,o.hand,false);break;
    case "BOTH_SALVAGE":if(cost(p,c,1,ANY,"回收角色",true))recover(p,Card::ch,false);break;
    case "PLAY_MILL3":if(yes(p,"牌顶 3 张送休息室",true))mill(p,3,false);break;
    case "PLAY_SWAP_CX":if(cost(p,c,1,Card::cx,"回收高潮",count(p.waiting,Card::cx)>0))recover(p,Card::cx,false);break;
    case "PLAY_FRONT_MINUS":t=target(p,"对方前列力量 -1000",x->o.pos(x)<3,true,false);if(t!=null)t.buff-=1000;break;
    case "PLAY_GRANT_REV":twoTargets(p,ANY,true);break;
    case "PLAY_HEAL_3":case "PLAY_HEAL_15":
     if(!p.clock.isEmpty()&&yes(p,"时计顶 1 张送休息室",true))p.waiting.add(pop(p.clock));
     c.buff+=op.equals("PLAY_HEAL_3")?3000:1500;break;
    case "PLAY_DRAW2_DROP":draw(p,number(p,"抽至多 2 张，随后弃 1",2,2));millHand(p);break;
    case "PLAY_RESTOCK":if(cost(p,c,1,null,"重置对方全部库存",o.stock.size()>2)){
     int n=o.stock.size();pay(o,n);while(n-->0)transfer(o,false,o.stock);
    }break;
    case "PLAY_SWAP_LEVEL":swapLevel(p,ANY,true);break;
    case "PLAY_M4_STOCK":if(music(p,c)>=4)move(p,"音乐角色入库存",p.waiting,p.stock,MUSIC,true);break;
    case "PLAY_OR_ACT_REC":if(cost(p,c,0,ANY,"回收音乐角色",true))recover(p,MUSIC,false);break;
    case "PLAY_DROP_HEAL_STOCK":if(cost(p,c,0,ANY,"时计顶入库存",!p.clock.isEmpty())&&!p.clock.isEmpty()){p.stock.add(pop(p.clock));frame("stock",p,-1,top(p.stock),"clock","stock",1,"时计顶入库存");}break;
    case "PLAY_HAND_STOCK":move(p,"手牌 1 张入库存",p.hand,p.stock,ANY,true);break;
    case "PLAY_PAY_LOOK3":if(cost(p,c,1,ANY,"看 3 取 1",true))look(p,3,ANY,false);break;
    case "PLAY_DROP_M_DRAW":if(cost(p,c,0,MUSIC,"抽 1",true))draw(p,1);break;
    case "PLAY_SOUL":t=target(p,"魂 +1",ANY,false,false);if(t!=null)t.extra++;break;
    case "PLAY_REVEAL_ME":revealLoot(p,true);break;
    case "PLAY_REC_M_BUFF":if(cost(p,c,1,ANY,"回收音乐并强化其他音乐",true)){
     recover(p,MUSIC,false);boost(p,x->x!=c&&x.music,1000);
    }break;
    case "PLAY_LOOK_M":look(p,music(p,null),ANY,false);break;
    case "BOND_ONE":case "BOND_DROP":
     boolean one=op.equals("BOND_ONE");
     if(cost(p,c,one?1:0,one?null:ANY,"绊 · 回收指定角色",count(p.waiting,x->named(c,x))>0))recover(p,x->named(c,x),false);break;
    case "PLAY_CALL_NAME":if(cost(p,c,0,MUSIC,"检索指定角色登场",p.on().size()<5)){
     t=select(p,"检索指定角色",filter(p.deck,x->named(c,x)),true,false);
     if(t!=null){p.deck.remove(t);p.resolving.add(t);}
     Collections.shuffle(p.deck,rng);refresh(p);
     if(t!=null){int at=slot(p,t,"选择登场位置",0,4,x->true,false);p.resolving.remove(t);place(p,t,at,"deck");t.buff+=1000;}
    }break;
    case "PLAY_FREEZE_BACK":t=target(p,"对方后列超等级角色下次不重置",x->o.pos(x)>=3&&x.level()>o.level.size(),true,false);if(t!=null)t.freeze=true;break;
    case "PLAY_BAND_REVEAL":t=reveal(p);if(t.band||named(c,t))boost(p,ANY,2000);break;
    case "PLAY_LOCK":t=target(p,"禁止移位至下个对方回合结束",ANY,true,false);if(t!=null){t.lockUntil=turn+1;}break;
    case "PLAY_BLINK":
     t=target(p,"对方 1 个角色入回忆后重登",ANY,true,true);
     if(t!=null){off(o,t,o.memory,false);int at=slot(o,t,"选择重登位置",0,4,x->true,false);o.memory.remove(t);place(o,t,at,"memory");}break;
    case "PLAY_MOVE_FOE":if(music(p,c)>=4&&cost(p,c,0,ANY,"重置并移动或交换对手",false))moveEnemy(p,true);break;
    default:throw new IllegalStateException(op);
   }
  }
 }
 void moveEnemy(Side p,boolean swap){
  Side o=foe(p);Card t=target(p,"选对方角色",x->!x.fixedSlot(),true,false);if(t==null)return;
  int k=slotFor(p,o,t,"选另一个位置",0,4,i->o.stage[i]==null||swap&&o.stage[i]!=t&&!o.stage[i].immune&&!o.stage[i].fixedSlot(),false);
  if(k<0)return;Card v=o.stage[k];int origin=o.pos(t);o.stage[origin]=v;o.stage[k]=t;
  if(swap){t.state=0;if(v!=null)v.state=0;}
  shift(o,t,origin,p);
 }
 boolean enable(Side p,Card c,String op){
  switch(op){
   case "ACT_SAC_NAMES":case "ACT_SAC_SUM":case "ACT_SAC_LOOK4":case "ACT_EXP_CALL":case "BS4_FILTER":return !p.stock.isEmpty();
   case "ACT_SAC_REC_M":case "ACT_SAC_REC_B":return !p.hand.isEmpty();
   case "ACT_SAC_BOUNCE":case "ACT_SAC_SOUL":case "ACT_BOTTOM_MOVE":return true;
   case "ACT_REST_2":case "ACT_REST_M15":case "ACT_SWAP_M":return c.state==0;
   case "BS4_RECOVER":case "BS4_SEARCH_M":case "BS5_DRAW":return c.state==0&&!p.stock.isEmpty();
   default:return false;
  }
 }
 boolean sharedAct(Side p,Card c){
  List<String> options=new ArrayList<>(),desc=new ArrayList<>();
  for(String op:c.ops)if(enable(p,c,op)){options.add(op);desc.add(EffectFunctions.explain(op));}
  if(options.isEmpty())return false;
  int pick=options.indexOf("ACT_EXP_CALL");
  String op=options.get(options.size()==1?0:ask(p,"选择启动能力",desc,pick>=0&&p.level.size()>=2&&p.exp()>=3&&count(p.waiting,x->named(c,x))>0?pick:0));
  int at=p.pos(c);Card t;
  switch(op){
   case "ACT_REST_2":case "ACT_REST_M15":c.state=1;boolean m=op.endsWith("M15");boost(p,m?MUSIC:ANY,m?1500:2000);break;
   case "ACT_SWAP_M":c.state=1;swapLevel(p,MUSIC,false);break;
   case "ACT_BOTTOM_MOVE":off(p,c,p.deck,true);moveEnemy(p,false);break;
   case "ACT_SAC_BOUNCE":off(p,c,p.waiting,false);t=target(p,"对方角色回手",ANY,true,false);if(t!=null)off(foe(p),t,foe(p).hand,false);break;
   case "ACT_SAC_SOUL":off(p,c,p.waiting,false);t=target(p,"音乐角色魂 +1",MUSIC,false,false);if(t!=null)t.extra++;break;
   case "ACT_SAC_NAMES":pay(p,1);off(p,c,p.waiting,false);recover(p,x->named(c,x),false);break;
   case "ACT_SAC_REC_M":case "ACT_SAC_REC_B":millHand(p);off(p,c,p.waiting,false);recover(p,op.endsWith("_M")?MUSIC:BAND,false);break;
   case "ACT_SAC_LOOK4":pay(p,1);off(p,c,p.waiting,false);look(p,4,MUSIC,true);break;
   case "ACT_SAC_SUM":pay(p,1);off(p,c,p.waiting,false);List<Card> pile=mill(p,2,false);
    recover(p,x->x.ch()&&x.level<=pile.get(0).level+pile.get(1).level,false);break;
   case "ACT_EXP_CALL":pay(p,1);off(p,c,p.waiting,false);
    if(p.level.size()>=2&&p.exp()>=3){
     t=select(p,"指定角色原位登场",filter(p.waiting,x->named(c,x)),false,false);
     if(t!=null){p.waiting.remove(t);place(p,t,at,"ability");if(t.hasOp("PLAY_OR_ACT_REC")&&named(t,c)&&cost(p,t,0,ANY,"回收音乐角色",true))recover(p,MUSIC,false);}
    }break;
   default:
    pay(p,1);if(!op.equals("BS4_FILTER"))c.state=1;
    List<Card> l=new ArrayList<>();for(int j=0;j<(op.equals("BS5_DRAW")?5:4);j++)l.add(transfer(p,false,p.resolving));
    p.resolving.removeAll(l);p.waiting.addAll(l);int hits=count(l,Card::cx);note("集中 · "+hits+" 张高潮");
    frame("ability",p,p.pos(c),c,"resolving","waiting",hits,"集中 · "+hits+" 张高潮");
    while(hits-->0){
     if(op.equals("BS4_SEARCH_M"))search(p,MUSIC,1,false);
     else if(op.equals("BS4_RECOVER"))recover(p,Card::ch,true);
     else if(op.equals("BS5_DRAW")){if(yes(p,"抽 1 张",true))draw(p,1);}
     else{look(p,3,ANY,false);millHand(p);}
    }
  }
  return true;
 }
 void downgrade(Side p){
  Side o=foe(p);Card b=target(p,"对手等级≥1的角色",x->x.level()>=1,true,false);if(b==null)return;
  Card v=select(o,"选择等级更低的角色交换",filter(o.waiting,x->x.ch()&&x.level<b.level()),false,false);
  if(v==null)return;
  int at=o.pos(b);o.waiting.remove(v);off(o,b,o.waiting,false);place(o,v,at,"waiting");onExit(o,b);
 }
 void cxStart(Side p){
  List<Card> queue=filter(p.on(),x->x.hasOp("CX_START_500")||x.hasOp("RES_DOUBLE")||x.hasOp("RES_TOP"));
  queue.addAll(filter(p.memory,x->x.hasOp("MEMORY_DOOR")));
  if(!p.clock.isEmpty()&&top(p.clock).hasOp("ALARM_DOWN"))queue.add(top(p.clock));
  while(!queue.isEmpty()){
   Card c=next(p,"高潮阶段开始",queue);
   if(c.hasOp("CX_START_500"))boost(p,ANY,500);
   else if(c.hasOp("ALARM_DOWN")){if(cost(p,c,0,ANY,"闹钟 · 对手降级交换",false))downgrade(p);}
   else if(c.hasOp("MEMORY_DOOR")){
    Predicate<Card> door=x->x.trigger.equals("door");
    if(cost(p,c,1,ANY,"记忆 · 交换扉",count(p.hand,door)>0&&count(p.waiting,door)>0)){
     Card h=select(p,"展示手牌中的扉",filter(p.hand,door),true,false);
     if(h!=null){
      note(p.name()+"展示 "+h.label());
      Card w=select(p,"选择休息室中的扉",filter(p.waiting,door),false,false);
      if(w!=null){p.hand.remove(h);p.waiting.remove(w);p.hand.add(w);p.waiting.add(h);}
     }
    }
   }else{
    Card t=select(p,"共鸣 · 展示指定手牌？",filter(p.hand,x->named(c,x)),true,false);
    if(t!=null){note(p.name()+"共鸣 · 展示 "+t.label());if(c.hasOp("RES_DOUBLE")){c.buff+=3500;c.resDouble=true;}else{c.buff+=3000;c.topChecks++;}}
   }
  }
 }
 boolean onCX(Card c){return c.hasOp("CX_REVEAL_M")||c.hasOp("CX_GRANT_TOP2")||c.hasOp("CX_RETURN_DOUBLE")||c.hasOp("CX_DOOR_DOUBLE")||c.hasOp("CX_BURN_ALL")||c.hasOp("CX_CANCEL_PAIR");}
 void cxAbility(Side p,Card c,Card cx){
  if(c.hasOp("CX_REVEAL_M"))revealLoot(p,false);
  if(c.hasOp("CX_GRANT_TOP2")){Card t=target(p,"赋予攻击时看顶 2 留 1",ANY,false,false);if(t!=null)t.topChecks++;}
  if(c.hasOp("CX_RETURN_DOUBLE")&&!c.locked&&named(c,cx)&&music(p,c)>0&&p.pos(c)>=0&&yes(p,"自身回手，赋予双判",p.pos(c)>=3)){
   combo(p,c,"CX_RETURN_DOUBLE","回手 · 赋予双判");
   off(p,c,p.hand,false);Card t=target(p,"赋予攻击时双判",ANY,false,false);if(t!=null)t.forceDouble=true;
  }
  if(c.hasOp("CX_DOOR_DOUBLE")&&cx.trigger.equals("door")){c.buff+=1000;c.doubleChecks++;}
  if(c.hasOp("CX_BURN_ALL")&&named(c,cx)&&p.pos(c)>=0&&p.pos(c)<3&&music(p,c)>0){combo(p,c,"CX_BURN_ALL","追加 1 点伤害");damage(foe(p),1);c.burnAll=true;}
  if(c.hasOp("CX_CANCEL_PAIR")&&named(c,cx)&&p.hand.size()<=5&&c.allMembers.test(p,c)){c.pair=true;combo(p,c,"CX_CANCEL_PAIR","获得两项伤害能力");}
 }
 void opponentCX(Side o){
  List<Card> q=filter(o.on(),x->x.hasOp("OPP_CX_STOCK"));
  while(!q.isEmpty()){Card c=next(o,"对方高潮登场",q);if(yes(o,"自身进入库存？",o.pos(c)<3))off(o,c,o.stock,false);}
 }
 void iconEffects(Side p,Card x){
  boolean door=x.trigger.equals("door"),gate=x.trigger.equals("gate")||x.trigger.equals("gate0");
  if(!door&&!gate)return;
  List<Card> q=filter(p.on(),c->door&&(c.hasOp("DOOR_LONG1")||c.hasOp("DOOR_DROP_BOUNCE")||c.hasOp("DOOR_PAY_TWO"))||gate&&c.hasOp("GATE_STOCK"));
  while(!q.isEmpty()){
   Card c=next(p,"图标触发后",q);
   if(c.hasOp("DOOR_LONG1")){Card t=target(p,"下个对手回合末前 +1000",ANY,false,false);if(t!=null){t.longPower+=1000;t.longEnd=turn+1;}}
   if(c.hasOp("DOOR_DROP_BOUNCE")&&cost(p,c,0,ANY,"弹回对手角色",!foe(p).on().isEmpty())){
    Card t=target(p,"对手角色回手",ANY,true,false);if(t!=null)off(foe(p),t,foe(p).hand,false);
   }
   if(c.hasOp("DOOR_PAY_TWO")&&cost(p,c,1,t->named(c,t),"公开至多 2，1 入库存余入手",true)){
    int m=number(p,"公开几张？",Math.min(2,p.deck.size()),2);
    List<Card> l=new ArrayList<>();while(m-->0){Card t=pop(p.deck);note("公开 "+t.label());l.add(t);}
    move(p,"放入库存",l,p.stock,ANY,false);p.hand.addAll(l);refresh(p);
   }
   if(c.hasOp("GATE_STOCK")&&cost(p,c,1,null,"牌顶入库存，可抽 1 弃 1",true)){
    transfer(p,false,p.stock);if(yes(p,"抽 1 弃 1",true)){draw(p,1);millHand(p);}
   }
  }
 }
 int sharedAttack(Side p,Side o,Card c,int i){
  Card b=o.stage[i];int others=music(p,c);
  if(c.music)for(Card x:p.on())if(x!=c&&x.hasOp("ALLY_ATTACK"))x.buff+=music(p,x)*500;
  if(c.hasOp("ATK_MUSIC_15"))boost(p,MUSIC,1500);
  if(c.hasOp("ATK_OTHER_M2"))boost(p,x->x!=c&&x.music,2000);
  if(c.hasOp("ATK_SCALE_M"))boost(p,x->x!=c&&x.music,500*others);
  if(c.hasOp("ATK_TWO_M15"))twoTargets(p,MUSIC,false);
  if(c.hasOp("ATK_ALL_FOES")&&c.allMembers.test(p,c))c.buff+=o.on().size()*1000;
  if(c.hasOp("ATK_OTHER_2_6")&&others>=2)c.buff+=6000;
  if(c.hasOp("ATK_EXACT2")&&b!=null&&b.level()==2)c.buff+=6000;
  if(p.n==active&&c.hasOp("TURN_M2_BATTLE")&&others>=2&&b!=null&&b.cost>=2)c.buff+=4000;
  if(c.hasOp("ATK_EMPTY_BACK")&&p.stage[3]==null&&p.stage[4]==null&&yes(p,"牌顶 1 张送休息室，L0 角色置后列",true)){
   Card v=transfer(p,false,p.waiting);
   if(v.ch()&&v.level==0&&p.waiting.remove(v))place(p,v,slot(p,v,"选择后列",3,4,k->true,false),"waiting");
  }
  if(c.hasOp("ATK_CLOCK_SEARCH")&&cost(p,c,1,null,"牌顶入时计，检索 L1 以下角色",p.level.size()<3)){
   transfer(p,false,p.clock);level(p);search(p,x->x.ch()&&x.level<=1,1,false);
  }
  if(c.hasOp("ATK_CX_REC2")&&comboOn(p,c)&&others>0&&cost(p,c,0,ANY,"回收至多 2 个音乐角色",true)){
   combo(p,c,"ATK_CX_REC2","回收至多 2 名音乐角色");
   for(int j=0;j<2;j++)if(recover(p,MUSIC,true)==null)break;
  }
  if(c.hasOp("ATK_CX_EXP")&&comboOn(p,c)&&p.exp()>=6&&cost(p,c,1,ANY,"造成 2 点并强化",true)){
   combo(p,c,"ATK_CX_EXP","追加 2 点伤害 · 强化");
   damage(o,2);c.longPower+=2000;c.longEnd=turn+1;
  }
  if(c.hasOp("ATK_DROP2_BURN")&&p.hand.size()>=2&&yes(p,"弃 2，磨 7，按高潮数造成伤害",true)){
   millHand(p);millHand(p);damage(o,count(mill(p,7,false),Card::cx));
  }
  if(c.hasOp("ATK_SET_CX")&&p.hand.size()>=2&&yes(p,"弃 2，休息室指定高潮置入",count(p.waiting,x->named(c,x))>0)){
   millHand(p);millHand(p);Card cx=select(p,"置入指定高潮",filter(p.waiting,x->x.cx()&&named(c,x)),false,false);
   if(cx!=null){
    p.waiting.remove(cx);p.waiting.addAll(p.cx);p.cx.clear();p.cx.add(cx);note("置入高潮 "+cx.label());
    frame("climax",p,-1,cx,"waiting","cx",1,"置入高潮");
    List<Card> q=filter(p.on(),x->onCX(x)||x.hasOp("CX_BOOST:1000"));
    while(!q.isEmpty()){Card a=next(p,"高潮置入",q);cxAbility(p,a,cx);if(a.hasOp("CX_BOOST:1000"))boost(p,ANY,1000);}
    opponentCX(o);
   }
  }
  int n=c.topChecks+(c.hasOp("EXP2_TOP")&&p.n==active&&p.exp()>=2?1:0);
  while(n-->0)chooseTop(p);
  if(c.resDouble){note("共鸣 · 双判后弃能量区顶 1 张");c.refund=true;return 2;}
  return c.forceDouble||c.hasOp("ATK_DOUBLE")&&cost(p,c,1,null,"追加触发",true)?2:1;
 }
 void sharedWin(Side p,Card c,Side o,Card b){
  if(c.hasOp("WIN_STOCK4_BOTTOM")&&p.stock.size()<=4&&o.pos(b)>=0&&yes(p,"将战斗对手放至牌库底",true))off(o,b,o.deck,true);
  if(c.hasOp("CENTER_CX_STOCK")&&p.pos(c)==1&&!p.cx.isEmpty()&&yes(p,"牌顶 1 张入库存",true))transfer(p,false,p.stock);
  if(c.hasOp("TURN_M2_BATTLE")&&p.n==active&&music(p,c)>=2)move(p,"音乐角色入库存",p.waiting,p.stock,MUSIC,true);
  if(c.hasOp("WIN_CX_SPLIT")&&comboOn(p,c)){combo(p,c,"WIN_CX_SPLIT","查看至多 4 张");splitLook(p,4,x->x.level>=1,true);}
  if(c.hasOp("WIN_CX_CLOCK")&&comboOn(p,c)&&cost(p,c,1,null,"战斗对手入时计，看对方顶",true)){
   combo(p,c,"WIN_CX_CLOCK","战斗对手入时计 · 看顶");
   if(o.pos(b)>=0){off(o,b,o.clock,false);level(o);}
   if(ask(p,"对方牌顶 "+top(o.deck).brief(),Arrays.asList("留顶","放底"),top(o.deck).cx()?0:1)==1)o.deck.add(0,pop(o.deck));
  }
  if(c.hasOp("WIN_CHOICE")){
   if(ask(p,"战斗对手倒置",Arrays.asList("其他音乐横置移后列","可付 1 牌顶入时计回收角色"),p.stock.isEmpty()?0:1)==0){
    Card t=target(p,"横置其他音乐角色",x->x!=c&&x.music,false,false);
    if(t!=null){t.state=1;int at=slot(p,t,"移至后列空位",3,4,k->p.stage[k]==null,false);
     if(at>=0&&!t.fixedSlot()){int origin=p.pos(t);p.stage[origin]=null;p.stage[at]=t;shift(p,t,origin);}}
   }else if(cost(p,c,1,null,"牌顶入时计回收角色",p.level.size()<3)){transfer(p,false,p.clock);level(p);recover(p,Card::ch,false);}
  }
  if(p.n!=active)return;
  if(c.hasOp("WIN_EXP_CLOCK")&&p.exp()>=4&&cost(p,c,1,ANY,"战斗对手入时计",true)&&o.pos(b)>=0){off(o,b,o.clock,false);level(o);}
  if(c.hasOp("WIN_EXP_WALL")&&p.exp()>=6&&cost(p,c,0,ANY,"正面角色魂 -2 至下个对方回合末",true))c.wallEnd=turn+1;
  if(c.hasOp("WIN_ESCAPE")){
   Card t=target(p,"赋予正面受击可回手",MUSIC,false,false);if(t!=null)t.escapeEnd=turn+1;
  }
  if(c.hasOp("WIN_FREEZE")&&cost(p,c,1,null,"冻结对方 L3 以下角色",true)){
   Card t=target(p,"下次不重置",x->x.level()<=3,true,false);if(t!=null)t.freeze=true;
  }
 }
 void endAttack(Side p,Card c){
  if(c.hasOp("END_SEARCH_M")&&cost(p,c,1,ANY,"检索音乐角色",true))search(p,MUSIC,1,false);
  if(c.hasOp("END_CX_SPLIT")&&comboOn(p,c)&&cost(p,c,1,null,"看 4 分配音乐角色",true)){combo(p,c,"END_CX_SPLIT","查看至多 4 张");splitLook(p,4,MUSIC,true);}
  if(c.hasOp("END_RES_CALL")&&p.pos(c)>=0&&comboOn(p,c)&&music(p,c)>=2&&p.stock.size()>=2&&p.hand.size()>=3){
   Card h=select(p,"共鸣 · 预留要展示的手牌（2 费弃 2 自身回手）",filter(p.hand,x->x.title.equals(c.names.get(0))),true,false);
   if(h!=null){
    pay(p,2);for(int j=0;j<2;j++)move(p,"支付手牌",p.hand,p.waiting,x->x!=h,false);
    combo(p,c,"END_RES_CALL","共鸣 · 自身回手");
    note("展示 "+h.label());int at=p.pos(c);off(p,c,p.hand,false);
    Card t=select(p,"原格登场并 +4000",filter(p.hand,x->x.title.equals(c.names.get(2))),true,false);
    if(t!=null){p.hand.remove(t);place(p,t,at,"effectHand");if(p.pos(t)>=0)t.buff+=4000;}
   }
  }
 }
 void damagePair(Side p,Side o,Card c,boolean cancel){
  if(!c.pair||(cancel?c.cancelUsed:c.hitUsed))return;
  if(cancel)c.cancelUsed=true;else c.hitUsed=true;
  if(c.hasOp("CX_CANCEL_PAIR")){
   if(cancel){Card t=target(p,"对手后列 L2 以下退场",x->o.pos(x)>=3&&x.level()<=2,true,true);if(t!=null)leave(o,t,true);}
   else{search(p,x->x.music||x.kind.equals("event")&&named(c,x),1,false);c.buff+=3000;}
  }else if(!cancel){transfer(o,false,o.clock);level(o);}
  else{
   List<Card> l=new ArrayList<>();
   while(l.size()<3){Card t=select(p,"检索至多 3 张音乐角色",filter(p.deck,x->x.music&&!l.contains(x)),true,false);if(t==null)break;l.add(t);note("公开 "+t.label());}
   p.deck.removeAll(l);move(p,"加入手牌",l,p.hand,ANY,false);move(p,"入库存",l,p.stock,ANY,false);p.waiting.addAll(l);Collections.shuffle(p.deck,rng);refresh(p);
  }
 }
 void encoreAbility(Side p,Card c){
  if(c.burnAll&&yes(p,"弃全部手牌与库存，每 5 张分别烧 2",p.hand.size()+p.stock.size()>=5)){
   int n=(p.hand.size()+p.stock.size())/5;pay(p,p.stock.size());p.waiting.addAll(p.hand);p.hand.clear();
   while(n-->0)damage(foe(p),2);
  }
  if(c.hasOp("ENCORE_CX_REC")&&comboOn(p,c)&&p.pos(c)>=0&&p.pos(c)<3&&c.allMembers.test(p,c)&&yes(p,"弃指定高潮，回收至多 3 名乐队角色",true)){
   combo(p,c,"ENCORE_CX_REC","弃高潮 · 回收");
   p.waiting.add(pop(p.cx));if(recover(p,BAND,true)!=null)for(int j=0;j<2;j++)if(move(p,"选择入库存（后选在上）",p.waiting,p.stock,BAND,true)==null)break;
  }
 }

 int power(int side,int i){
  Side p=sides[side];Card c=p.stage[i];if(c==null)return 0;
  boolean mine=side==active;int n=c.power+c.buff+(p.boost()?1000:0),other=p.others(c);
  n+=c.opAmount(mine?"POWER_TURN:":"POWER_OPP:");
  n+=extraPower(p,c,i,mine);
  if(raised(p,c))n+=c.hasOp("GROW1")?2500:1500;
  if(c.hasOp("PAIR40")&&count(p.on(),x->x!=c&&named(c,x))>0)n+=4000;
  if(c.hasOp("SCALE5"))n+=500*allies(p,c);
  if(c.hasOp("EXILE3")&&allies(p,c)>=3)n+=1500;
  for(Card a:p.on())if(a!=c){
   if(a.hasOp("GLOBAL5")&&StageCondition.MAGIC_OR_WEAPON.accepts(c))n+=500;
   if(a.hasOp("SUP3")&&p.pos(a)>=3&&i<3&&i>=p.pos(a)-3&&i<=p.pos(a)-2&&c.level()>=3)n+=2000;
  }
  if(i==1)n+=c.opAmount("CENTER:");
  if(p.hand.size()>=6)n+=c.opAmount("HAND6:");
  if(c.hasOp("FEW:1500")&&p.on().size()<=2)n+=1500;
  if(c.hasOp("LOW_STOCK:1500")&&p.stock.size()<=2)n+=1500;
  switch(c.rule){
   case "01":if(mine)n+=3000;break;
   case "11":n+=1500*(count(p.on(),x->x.is("11"))-1);break;
   case "13":if(other>=2)n+=5500;break;
   case "16":if(mine&&other>=2)n+=4000;break;
   case "23":if(mine&&has(p.front(),"61"))n+=6000;break;
   case "25":case "56":if(mine)n+=5000;break;
   case "46":if(p.hand.size()>=5)n+=1500;break;
   case "50":if(mine&&other>0)n+=4000;break;
   case "52":if(mine&&other>=2)n+=2000;break;
   case "53":if(mine&&other>0)n+=3000;break;
   case "55":if(other>=2)n+=3500;break;
   case "61":if(has(p.front(),"23"))n+=4000;break;
   case "62":if(mine)n+=1500*other;break;
   case "64":if(p.all())n+=2000;break;
  }
  if(i<3)for(int j=3;j<5;j++)if(p.stage[j]!=null&&i>=j-3&&i<=j-2){
   if(p.stage[j].hasOp("ASSIST:500"))n+=500;
   if(p.stage[j].hasOp("ASSIST_LEVEL"))n+=500*c.level();
  }
  if(c.good())for(Card a:p.on())if(a!=c){
   if(mine&&a.is("24"))n+=2000;
   if(mine&&a.is("54"))n+=1000;
   if(a.is("18")&&i<3&&(p.pos(a)==3&&i<=1||p.pos(a)==4&&i>=1))n+=500*c.level();
  }
  return n;
 }
 int soul(int side,int i){Side p=sides[side];Card c=p.stage[i];return c==null?0:c.soul+c.extra-(foe(p).stage[i]!=null&&foe(p).stage[i].wallEnd>=turn&&turn>0?2:0)+(p.boost()?1:has(p.cx,"CX:soul2")?2:0);}

 void inspect(Side p,Side owner,int max,boolean discard){
  int n=number(p,"查看"+(owner==p?"己方":"对手")+"牌库顶几张？",Math.min(max,owner.deck.size()),max);
  List<Card> l=new ArrayList<>();while(n-->0)l.add(pop(owner.deck));
  List<Card> keep=new ArrayList<>();
  while(!l.isEmpty()){
   Card c=select(p,"依次选新牌顶 → 下方"+(discard?"，不选则剩余送休息室":""),l,discard,owner!=p);
   if(c==null)break;l.remove(c);keep.add(c);
  }
  while(!keep.isEmpty())owner.deck.add(pop(keep));owner.waiting.addAll(l);refresh(owner);
 }
 void peek(Side p,boolean drop){
  refresh(p);Card c=top(p.deck);
  int i=ask(p,"看牌顶 · "+c.brief(),drop?Arrays.asList("留在顶部","放到底部","送休息室"):Arrays.asList("留在顶部","放到底部"),c.cx()?1:0);
  if(i==1)p.deck.add(0,pop(p.deck));if(i==2){p.waiting.add(pop(p.deck));refresh(p);}
 }
 boolean look(Side p,int n,Predicate<Card> f,boolean show){
  int m=number(p,"查看牌库顶几张？其余送休息室",Math.min(n,p.deck.size()),n);
  List<Card> l=new ArrayList<>();while(m-->0)l.add(pop(p.deck));
  if(p.n==0&&!l.isEmpty()){StringBuilder b=new StringBuilder("查看：");for(Card c:l)b.append(c.label()).append("  ");note(b.toString(),"查看 "+l.size()+" 张牌");}
  Card c=select(p,"选至多 1 张加入手牌",filter(l,f),true,false);
  if(c!=null){
   l.remove(c);if(show)frame("ability",p,-1,c,"deck","resolving",1,"展示并取得");
   p.hand.add(c);frame("move",p,-1,p.n==0?c:null,show?"resolving":"deck","hand",1,"加入手牌");
   if(show)note(p.name()+"展示并取得 "+c.label());
  }
  p.waiting.addAll(l);if(recording&&!l.isEmpty())frame("move",p,-1,top(l),"deck","waiting",l.size(),"余牌送休息室");refresh(p);return c!=null;
 }
 void search(Side p,Predicate<Card> f,int n,boolean field){
  List<Card> selected=new ArrayList<>();
  while(n-->0){
   Card c=select(p,field?"从牌库选择登场角色":"检索加入手牌",filter(p.deck,f),true,false);
   if(c==null)break;p.deck.remove(c);selected.add(c);String msg=p.name()+"检索 "+c.label();note(msg,p.n==0?msg:"AI 检索 1 张");
  }
  p.resolving.addAll(selected);Collections.shuffle(p.deck,rng);refresh(p);
  for(Card c:selected){p.resolving.remove(c);if(field)place(p,c,slot(p,c,"选择登场位置",0,4,i->true,false),"deck");else{p.hand.add(c);frame("move",p,-1,p.n==0?c:null,"deck","hand",1,"检索加入手牌");}}
 }
 Card recover(Side p,Predicate<Card> f,boolean opt){return move(p,"从休息室回收",p.waiting,p.hand,f,opt);}
 void off(Side p,Card c,List<Card> where,boolean bottom){
  int i=p.pos(c);if(i<0)return;
  p.stage[i]=null;p.waiting.addAll(c.markers);c.markers.clear();c.reset();
  if(bottom)where.add(0,c);else where.add(c);
  if(recording)frame("move",p,i,c,"stage",zone(p,where),1,where==p.hand?"返回手牌":where==p.memory?"移至回忆":where==p.stock?"送入库存":where==p.deck?(bottom?"回牌库底":"回牌库顶"):where==p.clock?"送入时计":"退场");
 }
 void leave(Side p,Card c,boolean encore){
  int i=p.pos(c);if(i<0)return;
  boolean hand=c.hasOp("ENCORE_HAND")||(c.is("13")||c.is("55"))&&p.others(c)>=2||c.is("23")&&has(p.front(),"61");
  hand|=c.hasOp("EXP2_ENCORE")&&p.exp()>=2||c.hasOp("ALL_BAND_ENCORE")&&c.allMembers.test(p,c)||count(p.on(),a->a!=c&&a.hasOp("AURA_NAME")&&named(a,c))>0;
  boolean musicEncore=c.hasOp("EXP4_M_ENCORE")&&p.exp()>=4;
  int n=has(foe(p).on(),"11")||has(foe(p).on(),"P01")||count(foe(p).on(),x->x.hasOp("FOE_ENCORE_2"))>0?2:3;
  off(p,c,p.waiting,false);note(p.name()+" · "+c.label()+" 退场");
  if(c.is("04")&&cost(p,c,1,null,"牌顶入时计，回收角色",p.level.size()<3)){
   transfer(p,false,p.clock);level(p);recover(p,Card::good,false);
  }
  if(c.is("15")||c.is("43"))salvage(p,c);
  onExit(p,c);
  if(!p.waiting.contains(c)||p.stage[i]!=null)return;
  for(Card a:p.on())if(p.pos(a)>=3&&a.hasOp("SAVE")&&substring(a,c)&&yes(p,"牺牲后列 "+a.label()+"，让 "+c.label()+" 原位横置登场？",c.level>=1)){
   off(p,a,p.waiting,false);p.waiting.remove(c);place(p,c,i,"waiting");c.state=1;effect(p,c,1,"救援 · 原位横置");return;
  }
  List<String> l=new ArrayList<>();l.add("不再演");
  if(!encore)return;
  if(hand&&count(p.hand,Card::ch)>0)l.add("弃 1 张角色再演");
  if(musicEncore&&count(p.hand,MUSIC)>0)l.add("弃 1 张音乐角色再演");
  if(p.stock.size()>=n)l.add("支付 "+n+" 费再演");
  if(l.size()<2)return;
  int k=ask(p,c.label()+" · 原位置横置再演？",l,c.level>=2&&p.hand.size()<4&&(!pilot(p)||p.stock.size()>=5||p.hand.size()<=1)?1:0);
  if(k==0)return;
  if(l.get(k).startsWith("弃"))move(p,"再演费用",p.hand,p.waiting,l.get(k).contains("音乐")?MUSIC:Card::ch,false);else pay(p,n);
  p.waiting.remove(c);p.stage[i]=c;c.owner=p;c.state=1;note(c.label()+" 再演");
  frame("encore",p,i,c,"waiting","stage",1,"再演 · 原位横置");
 }
 void clean(){
  for(Side p:sides)for(Card c:p.on())if(p.pos(c)>=0&&power(p.n,p.pos(c))<=0)leave(p,c,true);
 }
 void salvage(Side p,Card c){
  boolean all=c.is("43");if(cost(p,c,all?1:0,all?ANY:x->x.level>=3,"回收角色",false))
   recover(p,all?Card::ch:Card::good,false);
 }
 void place(Side p,Card c,int i,String from){
  if(i<0)throw new IllegalStateException("slot");
  Card old=p.stage[i];if(old!=null){off(p,old,p.waiting,false);note(old.label()+" 退场");}
  c.reset();p.stage[i]=c;c.owner=p;frame("play",p,i,c,from.equals("effectHand")?"hand":from.equals("ability")?"waiting":from,"stage",1,SLOT[i]+" · 登场");
  if(old!=null){
   if(old.is("04")&&cost(p,old,1,null,"牌顶入时计，回收角色",p.level.size()<3)){
    transfer(p,false,p.clock);level(p);recover(p,Card::good,false);
   }
   if(old.is("15")||old.is("43"))salvage(p,old);
   onExit(p,old);
  }note(p.name()+" · "+SLOT[i]+" 登场 "+c.label());
  if(c.is("27")&&(from.equals("hand")||from.equals("deck"))&&phase.equals("主要")&&cost(p,c,1,null,"检索同名角色登场",p.front().size()<3))search(p,x->x.is("27"),1,true);
  if(!from.equals("hand")&&!from.equals("effectHand"))return;
  entryEffects(p,c,from.equals("hand"));
  enterRz(p,c);
  Side o=foe(p);Card t,v;
  c.buff+=c.opAmount("POWER_PLAY:");
  if(c.hasOp("MILL2_REST_CX")&&count(mill(p,2,false),Card::cx)>0)c.state=1;
  if(c.hasOp("PLAY_RECYCLE_2")&&cost(p,c,2,null,"休息室全部洗回牌库",p.deck.size()<6))recycle(p);
  if(c.hasOp("HEAL_TOP")&&!p.clock.isEmpty()&&yes(p,"将时计区最上方 1 张送入休息室",true))p.waiting.add(pop(p.clock));
  switch(c.rule){
   case "02":
    if(move(p,"将时计区 1 张换回手牌",p.clock,p.hand,ANY,true)!=null)move(p,"换入时计",p.hand,p.clock,ANY,false);break;
   case "03":case "40":
    if(cost(p,c,0,ANY,"呼叫搭档",p.front().size()<3&&p.hand.size()>2))search(p,x->x.is(c.is("03")?"40":"03"),1,true);break;
   case "04":case "12":
    v=reveal(p);if(v.good()||v.kind.equals("event")){
     t=target(p,c.is("04")?"让对方前列 L0 退场":"对方前列 −4500",x->o.pos(x)<3&&(c.is("12")||x.level()==0),true,c.is("04"));
     if(t!=null){if(c.is("04"))leave(o,t,true);else t.buff-=4500;}
    }break;
   case "05":if(cost(p,c,0,Card::good,"检索 67",false))search(p,x->x.is("67"),1,false);break;
   case "06":case "60":
    boolean six=c.is("06");
    if(count(p.on(),x->x!=c&&(six||x.good()))>0&&cost(p,c,0,six?Card::good:null,"牺牲另一个角色",false)){
     t=target(p,"选择牺牲的角色",x->x!=c&&(six||x.good()),false,false);leave(p,t,false);
     if(six)look(p,3,ANY,false);else recover(p,Card::good,false);
    }break;
   case "09":case "14":
    Predicate<Card> pair=c.is("09")?x->x.is("68")||x.is("32"):x->x.is("70")||x.is("30");
    if(cost(p,c,0,pair,"交换对应的高潮卡",false))recover(p,pair,false);break;
   case "15":c.buff+=1000*o.on().size();salvage(p,c);break;
   case "21":case "44":
    t=target(p,c.is("21")?"禁止战斗中反击":"禁止回手、移动与进入回忆",ANY,true,false);
    if(t!=null){if(c.is("21"))t.noCounter=true;else t.locked=true;}
    if(c.is("44")&&cost(p,c,1,null,"交换牌库与手牌中的高潮",false)){
     t=select(p,"展示牌库中的高潮",filter(p.deck,Card::cx),true,false);
     v=select(p,"展示手牌中的高潮",filter(p.hand,Card::cx),true,false);
     if(t!=null&&v!=null){p.deck.remove(t);p.hand.remove(v);p.hand.add(t);p.deck.add(v);note("交换 "+t.label()+" / "+v.label());}
     Collections.shuffle(p.deck,rng);
    }break;
   case "22":
    if(cost(p,c,1,ANY,"重置对方库存",o.stock.size()>=6)){
     int n=o.stock.size();o.deck.addAll(o.stock);o.stock.clear();o.known.clear();Collections.shuffle(o.deck,rng);
     while(n-->0)transfer(o,false,o.stock);
    }break;
   case "24":heal(p);if(look(p,3,x->!x.ch(),true))millHand(p);break;
   case "25":heal(p);break;
   case "26":draw(p,number(p,"抽牌，然后弃 1 张",2,2));millHand(p);break;
   case "34":inspect(p,p,2,true);break;
   case "35":
    if(cost(p,c,0,ANY,"公开牌顶，回收角色",p.hand.size()>=3)){
     int l=reveal(p).level;recover(p,x->x.ch()&&x.level<=l,false);
     if(l>=3)target(p,"赋予下个对方再演阶段回手",ANY,false,false).returnAt=turn+1;
    }break;
   case "36":
    if(cost(p,c,0,Card::cx,"回收角色",count(p.hand,Card::cx)>=2))recover(p,Card::good,false);
    if(cost(p,c,0,ANY,"羁绊：回收 25 或 26",false))recover(p,x->x.is("25")||x.is("26"),false);break;
   case "37":if(look(p,4,SONG,true))millHand(p);c.buff+=3000;break;
   case "38":
    if(!p.level.isEmpty()&&!p.waiting.isEmpty()&&yes(p,"交换等级区与休息室的各 1 张卡",false)){
     t=select(p,"移出等级区",p.level,false,false);v=select(p,"换入等级区",p.waiting,false,false);
     p.level.set(p.level.indexOf(t),v);p.waiting.set(p.waiting.indexOf(v),t);
    }break;
   case "39":
    if((count(p.waiting,Card::good)>0||!p.stock.isEmpty()&&top(p.stock).good())&&cost(p,c,1,null,"休息室角色入时计底，检索 L1 以下角色",p.level.size()<2)){
     clockBottom(p);search(p,x->x.ch()&&x.level<=1,1,false);
    }break;
   case "42":if(cost(p,c,0,ANY,"回收 50、41 或 52",false))recover(p,x->x.is("50")||x.is("41")||x.is("52"),false);break;
   case "43":if(reveal(p).good())boost(p,ANY,2000);salvage(p,c);break;
   case "45":if(p.others(c)>=2&&yes(p,"抽 1 张再弃 1 张",true)){draw(p,1);millHand(p);}break;
   case "51":
    int n=number(p,"弃几张手牌？每张回收 1 张 65",Math.min(3,p.hand.size()),Math.min(count(p.waiting,x->x.is("65")),1));
    for(int j=0;j<n;j++)millHand(p);while(n-->0)recover(p,x->x.is("65"),false);break;
   case "61":if(cost(p,c,0,Card::good,"从休息室呼叫 23",has(p.waiting,"23"))){
    t=select(p,"选择 23",filter(p.waiting,x->x.is("23")),false,false);
    if(t!=null){p.waiting.remove(t);place(p,t,slot(p,t,"选择角色的位置",0,4,x->true,false),"waiting");}
   }break;
   case "63":if(p.deck.size()<=6&&yes(p,"将休息室洗回牌库（无刷新点）",true))recycle(p);break;
   case "65":heal(p);c.buff+=1500;break;
   case "66":
    v=reveal(p);if(v.ch()&&v.level==0)transfer(p,false,p.stock);
    if(ask(p,"选择登场效果",Arrays.asList("时计区角色回牌库底","对方保留 1 张高潮，其余休息室洗回"),count(p.clock,Card::good)>0?0:1)==0){
     t=select(p,"选择时计区角色",filter(p.clock,Card::good),true,false);
     if(t!=null){p.clock.remove(t);p.deck.add(0,t);}
    }else{
     t=select(o,"选择留在休息室的高潮",filter(o.waiting,Card::cx),false,false);
     if(t!=null)o.waiting.remove(t);recycle(o);if(t!=null)o.waiting.add(t);
    }break;
   case "P01":if(cost(p,c,1,ANY,"检索角色",p.hand.size()>2))search(p,Card::good,1,false);break;
  }
 }
 void clockBottom(Side p){
  Card t=select(p,"休息室角色放入时计底",filter(p.waiting,Card::good),false,true);
  if(t!=null){p.waiting.remove(t);p.clock.add(0,t);level(p);}
 }
 void event(Side p,Card c){
  Side o=foe(p);note(p.name()+"使用事件 "+c.label());
  if(!phase.equals("反击"))frame("play",p,-1,c,"hand","resolving",1,"使用事件");
  if(c.hasOp("EVENT_SEARCH_CX")||c.hasOp("EVENT_MEMORY")){
   p.resolving.add(c);
   if(c.hasOp("EVENT_SEARCH_CX"))search(p,Card::cx,1,false);
   else look(p,3,x->x.music||x.kind.equals("event")&&named(c,x),true);
   p.resolving.remove(c);(c.hasOp("EVENT_MEMORY")?p.memory:p.waiting).add(c);
   frame("move",p,-1,c,"resolving",c.hasOp("EVENT_MEMORY")?"memory":"waiting",1,"事件结算");return;
  }
  if(c.is("29")){
   if(p.level.size()==2){if(!p.clock.isEmpty())p.waiting.add(p.clock.remove(0));p.memory.add(c);frame("move",p,-1,c,"resolving","memory",1,"事件入回忆");return;}
   if(p.level.size()>=3&&cost(p,c,1,STORY,"横置对方角色",true)){
    Card t=target(p,"横置对方 1 个角色",ANY,true,false);if(t!=null)t.state=1;
   }
  }else if(c.is("67")){
   recover(p,Card::good,false);
   if(yes(p,"把事件放入等级区，再选 1 张送休息室",!has(p.level,"67"))){
    p.level.add(c);frame("move",p,-1,c,"resolving","level",1,"事件入等级区");move(p,"从等级区移除",p.level,p.waiting,ANY,false);return;
   }
  }
  p.waiting.add(c);
  frame("move",p,-1,c,"resolving","waiting",1,"事件送休息室");
 }
 boolean usable(Side p,Card c){
  if(c.noAct>=turn)return false;
  for(Field f:c.fields)if(f.enabled(p,c))return true;
  if(rzCan(p,c))return true;
  for(String op:c.ops)if(enable(p,c,op))return true;
  if(c.hasOp("ACT_POWER:2000"))return !p.stock.isEmpty();
  switch(c.rule){
   case "01":case "08":case "41":case "47":return c.state==0&&!p.stock.isEmpty()&&!(c.is("08")&&c.locked);
   case "06":case "18":case "21":case "45":return !p.stock.isEmpty();
   case "10":case "48":return !p.hand.isEmpty();
   case "38":return count(p.waiting,Card::good)>0;
   case "51":case "60":return true;
   default:return false;
  }
 }
 void act(Side p,Card c){
  Side o=foe(p);int i=p.pos(c);Card t,v;note(p.name()+"启动 "+c.label());
  effect(p,c,0,"启动能力");
  if(rzCan(p,c)){
   if(c.hasOp("MEM4")){pay(p,1);off(p,c,p.memory,false);look(p,4,x->substring(c,x),true);}
   else if(c.hasOp("REST15")){c.state=1;boost(p,x->substring(c,x),1500);}
   else brainstorm(p,c);return;
  }
  for(Field f:c.fields)if(f.enabled(p,c))switch(f.action){
   case REST:c.state=1;boost(p,f::accepts,f.value);return;
   case REST_HEAL:pay(p,2);c.state=1;if(!p.clock.isEmpty())p.waiting.add(pop(p.clock));return;
   case SAC_REC:millHand(p);off(p,c,p.waiting,false);recover(p,f::accepts,false);return;
   default:throw new AssertionError(f.action);
  }
  if(sharedAct(p,c))return;
  if(c.hasOp("ACT_POWER:2000")){pay(p,1);c.buff+=2000;return;}
  switch(c.rule){
   case "41":case "47":
    pay(p,1);c.state=1;
    List<Card> revealed=new ArrayList<>();for(int j=0;j<4;j++)revealed.add(transfer(p,false,p.resolving));
    p.resolving.removeAll(revealed);p.waiting.addAll(revealed);int hits=count(revealed,Card::cx);note("集中 · "+hits+" 张高潮");
    frame("ability",p,p.pos(c),c,"resolving","waiting",hits,"集中 · "+hits+" 张高潮");
    if(hits==0&&c.is("41")&&reveal(p).level==0)c.state=0;
    while(hits-->0)recover(p,Card::ch,true);return;
   case "10":case "48":
    millHand(p);off(p,c,p.deck,true);
    if(c.is("10"))search(p,Card::good,1,false);
    else{
     t=target(p,"移动对方角色",x->!x.fixedSlot(),true,false);
     if(t==null)return;
     int j=slotFor(p,o,t,"移动或交换到对方的格子",0,4,k->o.stage[k]!=t&&(o.stage[k]==null||!o.stage[k].immune&&!o.stage[k].fixedSlot()),false);
     if(j>=0){v=o.stage[j];int origin=o.pos(t);o.stage[origin]=v;o.stage[j]=t;t.state=0;if(v!=null)v.state=0;shift(o,t,origin,p);}
    }return;
   case "38":clockBottom(p);leave(p,c,false);look(p,3,x->x.good()||x.kind.equals("event"),true);return;
   case "51":leave(p,c,false);t=target(p,"65 · +3500 且不能被对方选择",x->x.is("65"),false,false);if(t!=null){t.buff+=3500;t.immune=true;}return;
   case "60":leave(p,c,false);t=target(p,"选择对方角色回手",x->!x.locked,true,false);if(t!=null)off(o,t,o.hand,false);return;
  }
  pay(p,1);
  if(c.is("08")){off(p,c,p.memory,false);recover(p,SONG,false);return;}
  leave(p,c,false);
  switch(c.rule){
   case "01":case "06":case "18":
    if(c.is("06")&&p.level.isEmpty()||c.is("18")&&p.level.size()<2)return;
    List<Card> src=c.is("06")?p.waiting:p.hand;
    t=select(p,"在原位置登场",filter(src,x->c.is("01")?x.good()&&x.level<=p.level.size():x.is(c.is("06")?"18":"24")),!c.is("06"),false);
    if(t!=null){src.remove(t);place(p,t,i,src==p.hand?"hand":"waiting");}break;
   case "21":
    t=target(p,"选择对手 L1 以上角色",x->x.level()>=1,true,true);
    if(t!=null){
     int l=t.level(),k=o.pos(t);v=select(o,"从时计区选更低等级角色",filter(o.clock,x->x.ch()&&x.level<l),false,false);
     if(v!=null){int pos=o.clock.indexOf(v);o.clock.remove(v);off(o,t,o.clock,false);o.clock.add(pos,pop(o.clock));place(o,v,k,"clock");}
    }break;
   case "45":
    int sum=0;for(Card a:mill(p,2,false))sum+=a.level;int max=sum;recover(p,x->x.good()&&x.level<=max,false);break;
  }
 }

 // Snapshot eligible sources once. The controller chooses again after each resolution.
 Card next(Side p,String window,List<Card> pending){
  Card c=pending.size()==1?pending.get(0):select(p,window+" · 先处理哪张卡？",pending,false,false);
  pending.remove(c);return c;
 }
 static String partner(Card c){
  switch(c.rule){case "22":return "20";case "26":return "25";case "52":return "50";case "57":return "56";default:return "";}
 }
 void change(Side p,Card c){
  String r=partner(c);
  if(r.isEmpty()||c.state!=0||p.pos(c)<0)return;
  List<Card> pool=filter(c.markers,x->x.is(r));pool.addAll(filter(p.waiting,x->x.is(r)));
  if(pool.isEmpty()||!yes(p,c.label()+" · 横置，交换成 "+r,true))return;
  Card v=select(p,"选择交换角色",pool,false,false);int i=p.pos(c);
  c.state=1;c.markers.remove(v);p.waiting.remove(v);
  p.waiting.addAll(c.markers);c.markers.clear();p.stage[i]=v;v.reset();c.reset();v.changed=true;v.markers.add(c);
  frame("move",p,i,v,"","stage",1,"交换登场");
  note("交换 · "+c.label()+" → "+v.label());if(v.is("25"))heal(p);
 }
 void upToTwo(Side p,boolean power){
  Card first=null;
  for(int j=0;j<2;j++){
   Card prev=first;
   Card c=target(p,"选择第 "+(j+1)+" 张 · "+(power?"力量 +3000":"魂 +1"),x->x!=prev&&(power||x.good()),false,true);
   if(c==null)return;if(power)c.buff+=3000;else c.extra++;first=c;
  }
 }
 void standby(Side p){
  Card x=select(p,"待机 · 从休息室选角色横置登场",filter(p.waiting,t->t.ch()&&t.level<=p.level.size()+1),true,false);
  if(x==null)return;
  int pos=slot(p,x,"待机 · 选择位置",0,4,i->true,false);
  p.waiting.remove(x);place(p,x,pos,"waiting");x.state=1;
  effect(p,x,1,"待机 · 横置");
 }
 void climax(Side p){
  cxStart(p);
  if(!p.clock.isEmpty()&&top(p.clock).hasOp("ALARM2")&&count(p.on(),StageCondition.SPIRITS::accepts)>=3)boost(p,ANY,2000);
  List<Card> pending=filter(p.on(),x->x.state==0&&!partner(x).isEmpty()&&(has(x.markers,partner(x))||has(p.waiting,partner(x))));
  while(!pending.isEmpty())change(p,next(p,"高潮阶段开始 · 交换",pending));
  List<Card> pool=filter(p.hand,x->x.cx()&&p.can(x));
  if(pool.isEmpty()||p.n==1&&p.front().isEmpty())return;
  // Prefer a printed combo already on stage; only publicly visible names are consulted.
  pool.sort((x,y)->Integer.compare(count(p.on(),t->named(t,y)),count(p.on(),t->named(t,x))));
  Card cx=select(p,"选择高潮卡，或直接进攻",pool,true,false);
  if(cx==null)return;
  p.hand.remove(cx);p.cx.add(cx);note(p.name()+"打出高潮 "+cx.label());
  frame("climax",p,-1,cx,"hand","cx",1,"高潮登场");
  if(cx.is("69")||cx.is("CX:draw2k")||cx.is("CX:standby"))pending.add(cx);
  pending.addAll(filter(p.on(),x->onCX(x)||x.hasOp("CX_BOOST:1000")||x.is("02")&&!x.locked||x.is("55")||p.book()&&(x.is("47")||x.is("58"))||
   x.is("50")&&cx.is("68")||x.is("64")&&cx.is("70")&&p.exp()>=8000&&p.pos(x)<3&&p.front().size()<=2));
  while(!pending.isEmpty()){
   Card c=next(p,"高潮登场",pending);
   if(c==cx&&cx.is("CX:standby")){standby(p);continue;}
   if(c==cx&&cx.is("CX:draw2k")){
    draw(p,1);Card t=target(p,"选择角色 · +2000 / 魂 +1",ANY,false,false);
    if(t!=null){t.buff+=2000;t.extra++;}continue;
   }
   if(onCX(c))cxAbility(p,c,cx);
   if(c.hasOp("CX_BOOST:1000"))boost(p,ANY,1000);
   if(c==cx){if(yes(p,"抽 1 张",true))draw(p,1);upToTwo(p,false);continue;}
   int i=p.pos(c);if(i<0)continue;
   if(c.is("02")&&!c.locked&&yes(p,"02 回手，调整牌顶并加力量",i>=3)){
    off(p,c,p.hand,false);inspect(p,p,2,false);boost(p,ANY,1000);
   }
   if(c.is("55")){c.buff+=4000;c.extra++;}
   if(c.is("47")&&p.book()){
    Card t=target(p,"选蓝色角色 · +1000，获得付费追加触发",x->x.color.equals("blue"),false,false);
    if(t!=null){t.buff+=1000;t.doubleChecks++;}
   }
   if(c.is("58")&&p.book())upToTwo(p,true);
   if(c.is("50")&&cx.is("68")){c.combo=true;combo(p,c,"50","获得攻击及倒置联动");}
   if(c.is("64")&&cx.is("70")&&p.exp()>=8000&&i<3&&p.front().size()<=2){
    combo(p,c,"64","时计底入库存 · 呼叫搭档");
    if(!p.clock.isEmpty()&&yes(p,"时计底 1 张放入库存",true))p.stock.add(p.clock.remove(0));
    Card t=select(p,"选择 28 登场",filter(p.waiting,x->x.is("28")),false,false);
    if(t!=null){p.waiting.remove(t);place(p,t,slot(p,t,"前列空位",0,2,k->p.stage[k]==null,false),"waiting");}
   }
  }
  opponentCX(foe(p));
 }
 void beforeAttack(Side p,Side o){
  for(Card a:o.on())if(a.hasOp("SHIELD")&&a.shieldUntil==turn){
   List<Card> targets=filter(p.on(),x->!x.immune);
   targets.sort(Comparator.comparingInt(x->(p.pos(x)<3&&x.state==0?0:100)-x.soul-x.extra));
   for(int j=0;j<2&&!targets.isEmpty();j++){
    Card t=select(o,"减魂 · 选择至多 2 名不同对手（第 "+(j+1)+" 名）",targets,true,false);
    if(t==null)break;
    targets.remove(t);t.extra--;note(t.label()+" 本回合魂 -1");
    effect(p,t,-1,"本回合魂 −1");
   }
  }
  List<Card> pending=filter(p.on(),x->x.is("05")||x.is("41"));
  while(!pending.isEmpty()){
   Card c=next(p,"攻击阶段开始",pending);boost(p,Card::good,c.is("05")?1500:500);
  }
  pending=filter(o.on(),x->!x.fixedSlot()&&(x.hasOp("MOVE_FRONT")||x.hasOp("MOVE_OPPOSED")&&o.pos(x)<3&&p.stage[o.pos(x)]!=null||x.is("46")||x.is("61")&&has(o.on(),"23")));
  while(!pending.isEmpty()){
   Card c=next(o,"对方攻击阶段开始",pending);
   if((c.hasOp("MOVE_FRONT")||c.hasOp("MOVE_OPPOSED")&&o.pos(c)<3&&p.stage[o.pos(c)]!=null)&&o.pos(c)>=0){
    int k=slot(o,c,"移至前列空格？",0,2,i->o.stage[i]==null,true);
    if(k>=0){int origin=o.pos(c);o.stage[origin]=null;o.stage[k]=c;shift(o,c,origin);}
   }
   if(c.is("46")){
    int k=slot(o,c,"46 · 移至有对手的前列空位？",0,2,i->o.stage[i]==null&&p.stage[i]!=null,true);
    if(k>=0){int origin=o.pos(c);o.stage[origin]=null;o.stage[k]=c;shift(o,c,origin);}
   }
   if(c.is("61")){
    Card t=target(o,"与 23 交换并重置？",x->x.is("23")&&!x.fixedSlot(),false,true);
    if(t!=null){int i=o.pos(c),j=o.pos(t);o.stage[i]=t;o.stage[j]=c;t.state=c.state=0;shift(o,c,i);}
   }
  }
 }
 int attacking(Side p,Side o,Card c,int i){
  if(c.hasOp("ATTACK_BOOST:2500"))boost(p,ANY,2500);
  if(o.stage[i]!=null&&o.stage[i].level()>=3){
   c.buff+=c.opAmount("ATTACK_L3:");
   if(c.hasOp("ATTACK_L3_SOUL")){c.buff+=6000;c.extra+=2;}
  }
  if(c.hasOp("ALL_ATK_UP")&&c.allMembers.test(p,c))c.buff+=2000;
  if(c.hasOp("PARTNER_OTHER_2")&&count(p.on(),x->x!=c&&x.title.equals(c.names.get(c.names.size()-1)))>0)boost(p,x->x!=c,2000);
  fieldAttack(p,o,c);
  int checks=sharedAttack(p,o,c,i);
  if(comboOn(p,c)&&c.hasOp("CX4")&&allies(p,c)>=3){
   combo(p,c,"CX4","查看至多 4 张");look(p,4,x->StageCondition.MAGIC_OR_WEAPON.accepts(x),true);c.buff+=1000;effect(p,c,1000,"联动 · 力量 +1000");
  }
  if(comboOn(p,c)&&c.hasOp("SHIELD")&&allies(p,c)>=4){
   c.shieldUntil=c.longEnd=turn+1;c.longPower+=1000;combo(p,c,"SHIELD","力量 +1000 · 下回合减魂");
  }
  for(int j=0;j<c.doubleChecks;j++)if(cost(p,c,1,null,"追加触发",checks==1))checks=2;
  boolean combo=has(p.cx,"69")&&has(p.level,"65");
  switch(c.rule){
   case "03":if(has(p.on(),"40")){c.buff+=4000;c.extra++;}break;
   case "07":
    boolean firstLook=!p.hand.isEmpty()&&ask(p,"07 · 先处理哪一项？",Arrays.asList("先计算扉与 68 的加力","先弃牌查看至多 4 张"),1)==1;
    if(firstLook&&cost(p,c,0,ANY,"查看至多 4 张",true))look(p,4,x->x.good()||x.is("67"),true);
    Predicate<Card> f=x->x.trigger.equals("door")||x.is("68");
    boost(p,ANY,500*(count(p.cx,f)+count(p.waiting,f)));
    if(!firstLook&&cost(p,c,0,ANY,"查看至多 4 张",true))look(p,4,x->x.good()||x.is("67"),true);break;
   case "13":if(p.marks()>0)boost(p,x->x!=c,p.marks()*3000);break;
   case "16":if(has(p.cx,"30")){combo(p,c,"16","查看至多 4 张");look(p,4,x->x.good()||x.kind.equals("event"),true);c.combo=true;}break;
   case "20":c.buff+=o.on().size()*2000;break;
   case "25":if(has(p.cx,"32")){combo(p,c,"25","追加 1 点伤害");damage(o,1);c.delayed=true;}break;
   case "27":if(has(p.cx,"33")&&cost(p,c,1,ANY,"调整对方牌库顶",true)){combo(p,c,"27","调整对方牌库顶");inspect(p,o,3,true);c.buff+=1000;}break;
   case "28":if(has(p.cx,"70")&&has(p.front(),"64")){combo(p,c,"28","公开牌顶 · 追加伤害");damage(o,reveal(p).level+1);c.buff+=1000;}break;
   case "34":
    if(p.stage[3]==null&&p.stage[4]==null&&yes(p,"将牌顶送休息室，L0 角色登场于后列",true)){
     Card x=mill(p,1,false).get(0);if(x.ch()&&x.level==0&&p.waiting.remove(x)){place(p,x,slot(p,x,"后列位置",3,4,j->true,false),"waiting");}
    }break;
   case "39":peek(p,false);c.buff+=2000;break;
   case "40":if(has(p.on(),"03")){c.buff+=4000;if(cost(p,c,1,null,"追加触发",true))checks=2;}break;
   case "49":boost(p,Card::good,3000);for(Card x:p.on())x.stockOnCX++;break;
   case "50":if(c.combo){
    int n=count(mill(p,number(p,"从牌顶送几张到休息室？",3,3),false),x->x.ch()||x.is("67"));
    recover(p,x->x.ch()&&x.level<=n,true);
   }break;
   case "52":if(p.others(c)>=2&&o.stage[i]!=null&&o.stage[i].level()==2)c.buff+=6000;break;
   case "62":if(combo){combo(p,c,"62","看顶 · 回收");peek(p,false);recover(p,Card::ch,true);c.combo=true;}break;
   case "65":if(combo){combo(p,c,"65","选择洗回或伤害");
    if(ask(p,"65 · 选择高潮联动",Arrays.asList("对方至多 4 张休息室卡洗回","造成 4 点，回合末自身退场"),1)==1){damage(o,4);c.expire=true;}
    else{for(int n=0;n<4;n++)if(move(p,"洗回对方卡牌",o.waiting,o.deck,ANY,true)==null)break;Collections.shuffle(o.deck,rng);}
   }break;
  }
  return checks;
 }
 int trigger(Side p,Card c){
  Card x=transfer(p,false,p.resolving,-1);note(p.name()+"触发 "+x.label()+" · "+x.trigger);
  switch(x.trigger){
   case "standby":standby(p);break;
   case "treasure":p.resolving.remove(x);p.hand.add(x);frame("move",p,route,x,"resolving","hand",1,"宝 · 回手");
    if(yes(p,"宝 · 牌库顶 1 张放入库存",true))transfer(p,false,p.stock);break;
   case "stock":case "stock1":
    if(yes(p,"袋 · 牌库顶 1 张放入库存",true))transfer(p,false,p.stock);break;
   case "choice":{
    Card t=select(p,"选 · 休息室带魂触发的角色",filter(p.waiting,a->a.ch()&&a.trigger.equals("soul")),true,false);
    if(t!=null){
     p.waiting.remove(t);(ask(p,"选 · 选择去向",Arrays.asList("回到手牌","放入库存"),0)==0?p.hand:p.stock).add(t);
     frame("move",p,-1,t,"waiting",p.hand.contains(t)?"hand":"stock",1,p.hand.contains(t)?"选 · 回手":"选 · 入库存");
     note(p.name()+"选择 "+t.label());
    }break;
   }
   case "bounce":case "bounce1":{
    Card t=target(p,"风 · 选对手角色回手",a->!a.locked,true,true);
    if(t!=null){note("返回手牌 · "+t.label());off(foe(p),t,foe(p).hand,false);}break;
   }
   case "book":if(yes(p,"书 · 抽 1 张",true))draw(p,1);break;
   case "door":recover(p,Card::ch,true);break;
   case "gate0":case "gate":recover(p,Card::cx,true);break;
  }
  if(p.resolving.remove(x)){p.stock.add(x);frame("stock",p,route,x,"resolving","stock",1,"触发牌入库存");}
  if(x.cx())for(int j=0;j<c.stockOnCX;j++)if(cost(p,c,1,null,"牌顶入库存并 +2000",true)){
   transfer(p,false,p.stock);boost(p,ANY,2000);
  }
  iconEffects(p,x);
  if(p.stock.contains(x))p.known.add(x);
  if(x.trigger.equals("book"))for(Card a:p.on())if(a.hasOp("BOOKLOOT")&&yes(p,"书触发 · 额外抽 1 再弃 1？",p.deck.size()>1)){draw(p,1);millHand(p);}
  return triggerSoul(x);

 }
 void counter(Side o,Side p,Card defending){
  if(o.blocksHand()||defending==null||defending.noCounter||o.pos(defending)<0)return;
  
  boolean block=defending.backupEnd>=turn||p.stage[o.pos(defending)]!=null&&p.stage[o.pos(defending)].backupEnd>=turn;
  List<Card> pool=filter(o.hand,x->x.is("29")||x.hasOp("EVENT_MEMORY")?o.can(x):!block&&
   (x.hasOp("B1000")||x.hasOp("B2500")||x.is("17")||x.is("19")||x.is("59")||x.hasOp("BACKUP_MUSIC")||x.rule.startsWith("BACKUP:"))&&o.level.size()>=x.level&&(x.hasOp("B1000")||x.is("BACKUP:1500")||x.hasOp("BACKUP_MUSIC")||!o.stock.isEmpty()));
  if(pilot(o))pool.removeIf(x->!usefulCounter(o,p,defending,x));
  if(recording&&o.n==0&&!pool.isEmpty())frame("counter",o,route,defending,"stage","stage",0,"反击窗口 · "+SLOT[o.pos(defending)],"window",true);
  Card c=select(o,"反击窗口 · 只能使用 1 张",pool,true,false);if(c==null){if(o.n==0&&!pool.isEmpty())frame("counter",o,route,defending,"stage","stage",0,"放弃反击");return;}
  o.hand.remove(c);pay(o,c.hasOp("B1000")||c.is("BACKUP:1500")||c.hasOp("BACKUP_MUSIC")?0:1);
  if(c.is("29")||c.hasOp("EVENT_MEMORY")){frame("counter",o,route,c,"hand","resolving",0,"事件反击");event(o,c);return;}
  note(o.name()+"使用助太刀 "+c.label());o.waiting.add(c);
  for(Field f:c.fields)if(f.action==Action.COUNTER_REVEAL)fieldReveal(o,f);
  int before=defending.buff;
  if(c.hasOp("B1000")){
   defending.buff+=1000;
   if(c.hasOp("BACKPLUS")&&count(o.on(),x->substring(c,x))>0)defending.buff+=1000;
   backup(o,c,defending,before);
   return;
  }
  if(c.hasOp("B2500")){
   defending.buff+=2500;
   backup(o,c,defending,before);
   if(c.hasOp("ALL_BACK_STOCK")&&c.allMembers.test(o,c)&&yes(o,"满足全员卡名条件，牌顶放入库存？",true))transfer(o,false,o.stock);
   if(c.hasOp("ANTIHIGH")&&cost(o,c,1,StageCondition.MAGIC_OR_WEAPON::accepts,"牺牲己方角色，将超等级对手送库底",count(p.on(),x->!x.immune&&x.level()>p.level.size())>0)){
    Card sac=select(o,"牺牲角色",o.on(),false,true);leave(o,sac,false);
    Card t=target(o,"选择超等级对手",x->x.level()>p.level.size(),true,false);if(t!=null)off(p,t,p.deck,true);
   }
   return;
  }
  defending.buff+=c.hasOp("BACKUP_MUSIC")?music(o,null)*500:c.rule.startsWith("BACKUP:")?c.opAmount("BACKUP:"):c.is("17")?2000:2500;
  backup(o,c,defending,before);
  if(c.hasOp("COUNTER_REVEAL_M"))revealLoot(o,false);
  if(c.hasOp("COUNTER_BOUNCE")&&cost(o,c,1,ANY,"对方超等级角色回手",count(p.on(),x->x.level()>p.level.size())>0)){
   Card t=target(o,"超等级角色",x->x.level()>p.level.size(),true,false);if(t!=null)off(p,t,p.hand,false);
  }
  if(c.hasOp("MILL3"))mill(o,3,false);
  if(c.hasOp("MEMORY_ON_WIN"))defending.banishWin=true;
  if(c.hasOp("RECYCLE_2")&&cost(o,c,2,null,"休息室全部洗回牌库",o.deck.size()<6))recycle(o);
  if(c.is("17")&&count(o.on(),Card::good)>0)mill(ask(o,"选择要送 3 张的牌库",Arrays.asList("自己","对方"),1)==0?o:p,3,false);
  if(c.is("19")&&o.exp()>=8000){
   target(o,"等级 −1",ANY,false,false).lv--;
   Card v=select(o,"将 19 放入库存底",filter(o.waiting,x->x.is("19")),true,false);
   if(v!=null){o.waiting.remove(v);o.stock.add(0,v);}
  }
  if(c.is("59")&&!o.on().isEmpty()&&cost(o,c,1,ANY,"牺牲角色，超等级对手回牌库底",count(p.on(),x->x.level()>p.level.size())>0)){
   Card t=target(o,"选择己方角色退场",ANY,false,false);if(t!=null)leave(o,t,false);
   t=target(o,"选择超等级对手",x->x.level()>p.level.size(),true,false);if(t!=null)off(p,t,p.deck,true);
  }
 }
 void wonBattle(Side p,Card c,Side o,Card b){
  sharedWin(p,c,o,b);
  winRz(p,c,o,b);
  if(c.banishWin&&o.pos(b)>=0)off(o,b,o.memory,false);
  if(c.is("01")){
   Card v=target(p,"横置其他角色并移至后列空位",x->x!=c&&x.good(),false,false);
   if(v!=null){v.state=1;if(!v.fixedSlot()){int k=slot(p,v,"移到后列",3,4,j->p.stage[j]==null,false);
    if(k>=0){int origin=p.pos(v);p.stage[origin]=null;p.stage[k]=v;shift(p,v,origin);}}}
  }
  if(c.is("20")&&!p.cx.isEmpty()&&o.pos(b)>=0&&yes(p,"将对手放到牌顶",true))off(o,b,o.deck,false);
  if(c.is("28")&&!c.restand&&p.pos(c)>=0&&cost(p,c,4,STORY,"重置此卡（每回合一次）",true)){c.state=0;c.restand=true;}
  if(c.is("46")&&p.hand.size()>=5){recover(p,Card::good,false);millHand(p);}
  if(c.is("50")&&c.combo)peek(p,true);
  if(c.is("53")&&p.book()){
   Card v=target(p,"横置其他角色，查看至多 5 张？",x->x!=c&&x.state==0,false,true);
   if(v!=null){v.state=1;look(p,5,Card::good,true);}
  }
  if(c.is("56")&&cost(p,c,1,ANY,"对方牌库底 4 张送休息室，每张高潮造成 1 点（合计）",true))
   damage(o,count(mill(o,4,true),Card::cx));
  if(c.is("62")&&c.combo&&o.pos(b)>=0&&yes(p,"对手回牌库底",true))off(o,b,o.deck,true);
  if(p.n==active&&c.vr&&!c.markers.isEmpty()&&count(p.level,x->x.is("67"))==1){
   Card a=filter(p.level,x->x.is("67")).get(0);
   if(!a.used){a.used=true;Card v=reveal(p);if(v.is("67")||v.level>=2){
    int k=ask(p,"67 · 处理公开牌",Arrays.asList("加入手牌","放入库存"),0);transfer(p,false,k==0?p.hand:p.stock);
   }}
  }
 }
 void reversed(Side p,Card c,Side o,Card b){
  if(c.hasOp("SELFLOW")&&p.pos(c)>=0&&phase.equals("战斗"))off(p,c,p.deck,true);
  if(c.hasOp("CLOCKBOMB")&&o.pos(b)>=0&&b.level()>o.level.size()&&!o.clock.isEmpty()&&yes(p,"将对手时计顶送休息室，再把超等级战斗对手放入时计？",true)){o.waiting.add(pop(o.clock));off(o,b,o.clock,false);}
  for(Card a:p.on())if(a!=c&&a.hasOp("SAVE_NAMED")&&!a.used&&named(a,c)){
   a.used=true;if(cost(p,a,1,null,"将倒置的指定同伴横置",true)&&p.pos(c)>=0)c.state=1;
  }
  if(c.is("08")&&p.all()&&reveal(p).level>=1&&!c.locked&&yes(p,"08 回到手牌？",true))off(p,c,p.hand,false);
  if(o.pos(b)<0)return;
  boolean byField=false;
  for(Field f:c.fields)if(f.action==Action.REVERSE_LV&&b.level()<=f.limit)byField=true;
  if((byField||(c.is("14")||c.hasOp("REVERSE_L1"))&&b.level()<=1||c.hasOp("REV_ZERO")&&b.level()==0||c.hasOp("REV_TWO")&&b.level()<=2||c.revOver&&b.level()>o.level.size())&&b.state!=2&&yes(p,"让战斗对手倒置",true)){
   b.state=2;turned(o,b);wonBattle(p,c,o,b);reversed(o,b,p,c);
  }
  if((c.is("48")&&b.cost==0||(c.is("57")||c.hasOp("BOTTOM_OVER"))&&b.level()>o.level.size())&&yes(p,"让战斗对手回牌库底",true))
   off(o,b,o.deck,true);
 }
 void attack(Side p,Side o,int i,boolean side){
  Card c=p.stage[i],b=o.stage[i];boolean direct=b==null,front=!direct&&!side;
  int mod=direct?1:side?-b.level():0;c.state=1;
  note(p.name()+" · "+SLOT[i]+" "+c.label()+(direct?" 直击":side?" 侧击":" 正面攻击"));
  phase="攻击宣言";group=++attackNumber;route=i;
  if(recording)frame("attack",p,i,c,"stage","stage",Math.max(0,soul(p.n,i)+mod),SLOT[i]+(direct?" · 直击":side?" · 侧击":" · 正面攻击"),
   "style",direct?"direct":side?"side":"front","delta",mod,"targetUid",token(b));
  int checks=attacking(p,o,c,i);
  if(front&&!b.locked&&b.escapeEnd>=turn&&yes(o,"被正面攻击，回手？",true))off(o,b,o.hand,false);
  if(front&&b.music&&!b.locked)for(Card a:o.on())if(a!=b&&a.hasOp("DEFEND_SAC")&&o.pos(b)>=0&&cost(o,a,1,null,"牺牲自身让被攻击角色回手",b.level>=1)){off(o,a,o.waiting,false);off(o,b,o.hand,false);}
  if(front)for(Card a:o.on())if(a!=b&&a.is("12")&&o.pos(b)>=0&&b.good()&&!b.locked&&cost(o,a,1,null,"牺牲自身，使受到正面攻击的角色回手",b.level>=2)){
   leave(o,a,false);off(o,b,o.hand,false);
  }
  phase="触发";while(checks-->0)mod+=trigger(p,c);
  if(c.refund){c.refund=false;if(!p.stock.isEmpty())pay(p,1);}
  if(p.pos(c)<0)return;
  phase="反击";if(front)counter(o,p,b);
  if(p.pos(c)<0)return;
  phase="伤害";int points=soul(p.n,i)+mod;boolean cancel=damage(o,points);if(points>0)damagePair(p,o,c,cancel);
  if(cancel&&c.is("16")&&c.combo&&!c.used){c.used=true;move(p,"取消后将角色放入库存",p.waiting,p.stock,Card::good,true);}
  if(cancel&&front&&b.is("42")&&o.pos(b)>=0&&yes(o,"42 进入库存",true))off(o,b,o.stock,false);
  if(front&&o.stage[i]==b&&p.stage[i]==c){
   phase="战斗";int x=power(p.n,i),y=power(o.n,i);
   if(recording)frame("battle",p,i,c,"stage","stage",x,"力量 "+x+" : "+y,"defense",y,"targetUid",token(b));
   note("力量 "+x+" : "+y+" · "+(x==y?"双方倒置":x>y?"防守倒置":"进攻倒置"));
   boolean ar=x<=y&&c.state!=2,br=y<=x&&b.state!=2;
   if(ar){c.state=2;turned(p,c);}if(br){b.state=2;turned(o,b);}
   if(br)wonBattle(p,c,o,b);if(ar)reversed(p,c,o,b);
   if(ar)wonBattle(o,b,p,c);if(br)reversed(o,b,p,c);
  }
  if(p.pos(c)>=0)endAttack(p,c);
  if(p.pos(c)>=0&&c.is("23")&&has(p.front(),"61")&&has(p.cx,"31")&&yes(p,"弃 31，回收至多 2 张，再选 1 张入库存底",true)){
   combo(p,c,"23","回收至多 2 张");
   p.waiting.add(pop(p.cx));for(int j=0;j<2;j++)if(recover(p,Card::good,true)==null)return;
   Card v=select(p,"选择角色放入库存底",filter(p.waiting,Card::good),true,false);
   if(v!=null){p.waiting.remove(v);p.stock.add(0,v);}
  }
 }

 void encore(Side p,Side o){
  phase="再演";
  List<Card> pending=filter(p.on(),x->x.burnAll||x.hasOp("ENCORE_CX_REC")||x.is("18")||x.delayed||x.is("54")&&has(p.cx,"69")&&has(p.level,"65")||x.is("58"));
  while(!pending.isEmpty()){
   Card c=next(p,"再演步骤开始",pending);
   encoreAbility(p,c);
   int i=p.pos(c);if(i<0)continue;
   if(c.is("18")&&p.hand.size()<=5&&count(o.front(),x->x.state!=2)==0)recover(p,Card::good,true);
   if(c.delayed&&(o.stage[i]==null||o.stage[i].state==2)&&cost(p,c,2,ANY,"造成前列标记总数的伤害",p.marks()>0))damage(o,p.marks());
   if(c.is("54")&&has(p.level,"65")&&p.on().size()>1&&has(p.cx,"69")&&count(p.hand,x->x.color.equals("blue"))>=2
     &&yes(p,"弃 2 张蓝卡及 69，检索至多 3 个角色",true)){
    combo(p,c,"54","检索至多 3 名角色");
    for(int j=0;j<2;j++)move(p,"弃蓝卡",p.hand,p.waiting,x->x.color.equals("blue"),false);
    p.waiting.add(pop(p.cx));search(p,Card::good,3,false);
   }
   if(c.is("58")&&StageCondition.BLUE.test(p,null)&&p.stock.size()>=2&&p.hand.size()>=3&&yes(p,"支付 2 费、弃 3 张，造成 3 点并封锁后列启动",true)){
    pay(p,2);for(int j=0;j<3;j++)millHand(p);damage(o,3);
    for(Card t:o.on())if(o.pos(t)>=3)t.noAct=turn+1;
   }
  }
  pending=filter(o.on(),x->x.returnAt==turn&&!x.locked);
  while(!pending.isEmpty()){
   Card c=next(o,"对方再演步骤开始",pending);
   if(yes(o,"再演前回手 "+c.label(),c.state==2))off(o,c,o.hand,false);
  }
  for(Side s:new Side[]{p,o})while(true){
   List<Card> down=filter(s.on(),x->x.state==2);if(down.isEmpty())break;
   Card t=down.size()==1?down.get(0):select(s,"选择先处理的倒置角色",down,false,true);leave(s,t,true);
  }
 }
 void end(Side p){
  phase="结束";
  List<Card> pending=filter(p.on(),x->x.expire||x.changed);
  while(!pending.isEmpty()){
   Card c=next(p,"回合结束",pending);
   if(c.expire){leave(p,c,true);continue;}
   if(c.changed&&!c.markers.isEmpty()){
    Card t=pop(c.markers);t.reset();p.stage[p.pos(c)]=t;c.reset();t.markers.add(c);note("交换结束 · "+t.label()+" 返回舞台");
    frame("move",p,p.pos(t),t,"","stage",1,"交换结束 · 返回舞台");
   }
  }
  if(!p.cx.isEmpty()){p.waiting.add(pop(p.cx));frame("move",p,-1,top(p.waiting),"cx","waiting",1,"高潮送休息室");}
  while(p.hand.size()>7)millHand(p);
  for(Side s:sides){for(Card c:s.on()){c.clearTurn();if(c.longEnd<=turn)c.longPower=0;if(c.lockUntil<=turn)c.lockUntil=0;}for(Card c:s.level)c.used=false;}
  clean();
 }
 void mainPhase(Side p,Side o){
  phase="主要";if(!p.clock.isEmpty()&&top(p.clock).is("63"))peek(p,true);
  int steps=0;
  while(true){
   clean();
   List<String> opts=new ArrayList<>();opts.add("进入高潮阶段");
   List<Card> plays=filter(p.hand,c->!c.cx()&&p.can(c));
   List<Card> acts=filter(p.on(),c->usable(p,c));
   int best=0,score=0;
   for(Card c:plays){
    opts.add((c.ch()?"登场 ":"使用 ")+c.brief());
    int s=c.ch()?(p.front().size()<(turn==1?1:3)?10+c.power/500+c.soul*4:
     p.on().size()<5&&(backer(c)||c.is("18")||c.is("41")||c.is("47")||c.is("54")||c.is("24"))?8:0):c.hasOp("EVENT_SEARCH_CX")&&count(p.hand,Card::cx)==0?6:c.is("29")&&p.level.size()==2&&!p.clock.isEmpty()?11:c.is("67")&&count(p.waiting,Card::good)>0?7:0;
    if(s>score){best=opts.size()-1;score=s;}
   }
   for(Card c:acts){
    StringJoiner help=new StringJoiner(" / ");for(String op:c.ops)if(enable(p,c,op))help.add(EffectFunctions.explain(op));
    for(String op:c.ops)if(op.startsWith("V3_")){
     Field f=new Field(SharedLibrary.params(op));if(f.enabled(p,c))help.add(EffectFunctions.explain(op));
    }
    opts.add("启动 · "+SLOT[p.pos(c)]+" "+c.label()+(help.length()==0?"":"\n"+help));
    if(best==0){
     boolean fieldUtility=false;
     for(Field f:c.fields)if(f.enabled(p,c)&&(f.action==Action.REST_HEAL&&!p.clock.isEmpty()||
       f.action==Action.REST&&p.pos(c)>=3&&count(p.front(),f::accepts)>0))fieldUtility=true;
     boolean utility=fieldUtility||c.hasOp("ACT_EXP_CALL")&&p.level.size()>=2&&p.exp()>=3&&!p.stock.isEmpty()&&count(p.waiting,x->named(c,x))>0||
       c.hasOp("ACT_REST_M15")&&p.pos(c)>=3&&!p.front().isEmpty()||
       (c.rule.contains("BS4_")||c.hasOp("BS5_DRAW"))&&p.pos(c)>=3&&p.stock.size()>1||c.hasOp("ACT_REST_2")&&p.pos(c)>=3||c.hasOp("ACT_POWER:2000")&&p.pos(c)<3&&o.stage[p.pos(c)]!=null&&power(p.n,p.pos(c))<=power(o.n,p.pos(c))||p.pos(c)>=3&&(c.is("41")||c.is("47"))&&p.stock.size()>2
       ||c.is("60")&&count(o.front(),t->!t.immune&&!t.locked&&t.level()>=2)>0
       ||c.is("51")&&has(p.front(),"65")||c.is("08")&&count(p.waiting,SONG)>0&&p.stock.size()>1
       ||c.is("18")&&p.level.size()>=2&&has(p.hand,"24")||c.is("06")&&!p.level.isEmpty()&&has(p.waiting,"18")
       ||c.is("45")&&p.stock.size()>2&&p.hand.size()<3&&p.pos(c)>=3;
     if(utility)best=opts.size()-1;
    }
   }
   if(!p.on().isEmpty())opts.add("移动 / 交换角色");
   Drop drop=null;
   if(smart(p)&&!pilot(p)&&steps<=15){
    drop=deploy(this,p,o,plays,tactic);
    if(drop.play>=0)best=drop.play+1;
    else if(best>0&&best<=plays.size()&&plays.get(best-1).ch())best=0;
   }
   if(pilot(p)&&steps<=15){drop=quick.decide(this,p,o,plays,acts);best=drop.play+1;}
  if(pilot(p)&&best==0&&turn>1&&steps<=15&&p.front().size()<3){
    Card rear=null;for(int j=3;j<5;j++)if(p.stage[j]!=null&&p.stage[j].state==0&&!p.stage[j].fixedSlot()&&(rear==null||rear.power<p.stage[j].power))rear=p.stage[j];
    if(rear!=null){
     int to=-1;
     for(int lane=0;lane<3;lane++)if(p.stage[lane]==null&&(to<0||power(o.n,lane)<power(o.n,to)))to=lane;
     int origin=p.pos(rear);p.stage[origin]=null;p.stage[to]=rear;shift(p,rear,origin);note("后列补前排 "+rear.label());steps++;continue;
    }
   }
   if(steps++>15)best=0;
   int k=ask(p,"主要阶段 · 登场、使用事件或调整站位",opts,best,plays,null,-1,Collections.emptyList());
   if(k==0)return;
   if(k<=plays.size()){
    Card c=plays.get(k-1);
    int i=drop!=null&&drop.play==k-1?drop.slot:c.ch()?slot(p,c,"选择位置 · 已有角色会退场",0,4,j->true,true):0;
    if(i<0)continue;
    pay(p,c.cost);p.hand.remove(c);
    if(c.ch())place(p,c,i,"hand");else event(p,c);
   }else if(k<=plays.size()+acts.size()){
    Card a=acts.get(k-plays.size()-1);if(yes(p,"确认发动 "+a.label()+" 的启动能力？",true))act(p,a);
   }else{
    Card x=target(p,"选要移动的角色",c->!c.fixedSlot(),false,true);if(x==null)continue;
    int i=p.pos(x),j=slot(p,x,"选择目标位置",0,4,n->n!=i&&(p.stage[n]==null||!p.stage[n].fixedSlot()),true);
    if(j>=0){p.stage[i]=p.stage[j];p.stage[j]=x;shift(p,x,i);}
   }
  }
 }
 boolean readyRz(Side p,Card c){return c.state==1&&!c.freeze&&(!c.hasOp("LONE")||count(p.on(),x->x!=c&&substring(c,x))>0);}
  void round(Side p,Side o){
  p.mine=true;o.mine=false;
  phase="重置";note("第 "+turn+" 回合 · "+p.name());
  frame("turn",p,-1,null,"","",turn,p.n==0?"我方回合":"对手回合");
  if(turn<=2)for(Card c:new ArrayList<>(p.waiting))if(c.is("10")&&yes(p,"首回合回收 "+c.label(),true)){p.waiting.remove(c);p.hand.add(c);}
  for(Card c:p.on()){if(readyRz(p,c))c.state=0;c.freeze=false;}
  phase="抽牌";draw(p,1);
  phase="时计";
  {
   Card t=select(p,"可将 1 张手牌放入时计区，再抽 2 张",p.hand,true,true);
   if(t!=null){p.hand.remove(t);p.clock.add(t);frame("move",p,-1,t,"hand","clock",1,"时计换牌");level(p);draw(p,2);}
  }
  strategy(p,o);
  mainPhase(p,o);phase="高潮";climax(p);clean();phase="攻击";beforeAttack(p,o);
  int attacks=0;
  while(turn>1||attacks==0){
   phase="攻击";clean();
   List<String> opts=new ArrayList<>();List<Integer> picks=new ArrayList<>();opts.add("结束攻击");picks.add(-1);
   int best=0,score=-999;
   for(int i=0;i<3;i++){
    Card c=p.stage[i],v=o.stage[i];if(c==null||c.state!=0)continue;
    int n=power(p.n,i),m=v==null?0:power(o.n,i);
    int s=v==null?6:n>=m?4:1;
    if(s>score){best=opts.size();score=s;}
    opts.add(SLOT[i]+(v==null?" · 直击 ":" · 正面 ")+c.label());picks.add(i);
    if(v!=null&&!c.hasOp("NO_SIDE")){
     if(n<m&&v.level()==0&&score<=1&&!c.is("48")&&!c.is("14")){best=opts.size();score=2;}
     opts.add(SLOT[i]+" · 侧击（魂 −"+v.level()+"）"+c.label());picks.add(i+3);
    }
   }
   if(picks.size()==1)break;
   if(smart(p))best=DuelTactics.attack(this,p,o,picks,tactic);
  if(pilot(p))best=quick.order(this,p,o,picks,best);
   int i=picks.get(ask(p,turn==1?"先攻首回合 · 限 1 次攻击":"选择攻击角色和方式",opts,best));
   if(i<0)break;
   attack(p,o,i%3,i>=3);attacks++;
   group=0;route=-1;
  }
  encore(p,o);end(p);
 }
}
