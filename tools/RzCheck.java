package cn.m8.wsscan;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import static cn.m8.wsscan.Duel.*;
import static cn.m8.wsscan.DuelTactics.*;
public class RzCheck {
 static final int SEED=260000;
 static Map<String,Card> map=new HashMap<>();static List<Card> deck=new ArrayList<>();
 static QuickStrategy q;static Duel d;static Side p,o;static int checks=0;static PrintWriter report;
 static void ok(boolean v,String label){if(!v)throw new AssertionError(label);checks++;report.println(label+",PASS");}
 static Card get(String op){return map.get(op).copy();}
 static void add(List<Card> a,int n){for(int j=0;j<n;j++)a.add(get("GLOBAL5"));}
 static Card put(Side s,int i,String op){Card c=get(op);s.stage[i]=c;c.owner=s;return c;}
 static void reset(int lv){
  d.sides=new Side[]{new Side(0),new Side(1)};p=d.sides[1];o=d.sides[0];p.mine=true;
  d.turn=5;d.active=1;d.winner=-1;d.phase="主要";d.log.clear();
  add(p.level,lv);if(lv>=2)p.level.set(1,get("GROW2"));add(p.deck,15);add(o.deck,15);add(o.level,1);
 }
 static Card cx(String prefix){return deck.stream().filter(a->a.cx()&&a.id.startsWith(prefix)).findFirst().get().copy();}
 static void tests(){
  reset(0);p.hand.addAll(Arrays.asList(get("GLOBAL5"),get("SPIRIT4"),get("SHIELD"),cx("RZ/S46"),get("PAIR40")));d.mulligan(p);ok(p.waiting.size()==3&&p.hand.size()==5&&!any(p.waiting,"GLOBAL5")&&!any(p.waiting,"SPIRIT4"),"01 留零级角色且不留单高潮");
  reset(1);add(p.hand,5);ok(!q.wantClock(p),"02 一级能铺满且手牌充裕停钟");p.hand.remove(0);ok(q.wantClock(p),"03 一级手少补牌");
  reset(2);add(p.hand,4);Card key=get("ALARM2");p.hand.add(key);Card fin=get("SHIELD");p.hand.add(fin);add(p.stock,2);ok(!p.can(fin)&&q.wantClock(p)&&d.select(p,"可将 1 张手牌放入时计区，再抽 2 张",p.hand,true,true)==key,"04 二级指定角色入钟");p.hand.remove(key);p.clock.add(key);ok(p.can(fin)&&!q.wantClock(p),"05 已有指定钟卡可早出");add(p.clock,5);p.clock.clear();add(p.clock,6);p.hand.add(key);ok(!q.wantClock(p),"06 二级六钟不强行早出");
  reset(3);add(p.stock,2);add(p.clock,6);p.deck.clear();add(p.deck,5);Card h=get("SCALE5");p.hand.add(h);p.hand.add(get("SHIELD"));p.hand.add(get("PAIR40"));ok(p.can(h)&&q.needHeal(p)&&!q.wantClock(p)&&q.decide(d,p,o,p.hand,List.of()).play==0,"07 三级六钟五库先救命");add(p.deck,1);ok(!q.needHeal(p),"08 六库不标记紧急");p.deck.remove(0);p.stock.remove(0);ok(!q.needHeal(p),"09 费用不足不标紧急");add(p.stock,1);p.clock.remove(0);ok(!q.needHeal(p),"10 五钟不标紧急");Card old=top(p.clock);payTest(h);ok(top(p.stock)==old&&p.clock.size()==4&&p.hand.size()==1,"11 治疗需弃手且钟顶入库存");
  reset(2);add(p.stock,2);p.waiting.add(cx("RZ/S46"));p.waiting.add(cx("RZ/S55"));ok(p.can(get("SCALE5")),"12 两高潮可早出");p.waiting.add(cx("RZ/S55"));ok(!p.can(get("SCALE5")),"13 三高潮不可早出");
  reset(1);Card a=put(p,0,"CX4");p.cx.add(cx("RZ/S46"));put(p,3,"GLOBAL5");put(p,4,"SPIRIT4");d.attacking(p,o,a,0);ok(a.buff==0&&p.hand.isEmpty(),"14 其他两人不联动");put(p,1,"PAIR40");d.attacking(p,o,a,0);ok(a.buff==1000&&p.hand.size()==1&&p.waiting.size()==3,"15 一级看四取一");ok(d.power(1,1)==8000,"16 指定搭档及全体加成");p.stage[4]=null;ok(d.power(1,1)==4000,"17 失去搭档动态减力");
  reset(2);Card t=put(p,0,"SHIELD");p.cx.add(cx("RZ/S55"));put(p,1,"GROW1");put(p,2,"GLOBAL5");put(p,3,"SUP3");d.attacking(p,o,t,0);ok(t.longPower==0&&d.power(1,0)==13000,"18 未满场无跨回合");put(p,4,"SPIRIT4");d.attacking(p,o,t,0);ok(t.longPower==1000&&t.longEnd==6,"19 满场防御联动");d.end(p);d.turn=6;for(int i=0;i<3;i++)put(o,i,"PAIR40");d.beforeAttack(o,p);ok(count(o.front(),x->x.extra==-1)==2,"20 次回合仅两人减魂");d.end(o);ok(t.longPower==0&&count(o.on(),x->x.extra!=0)==0,"21 到期清理");
  reset(1);Card dbl=put(p,0,"ATK_DOUBLE");put(p,1,"CX4");Card book=cx("RZ/S55");p.stock.add(book);List<Integer> picks=List.of(-1,0,1);
  ok(!q.topBook(p)&&q.order(d,p,o,picks,2)==2,"22 未知库存不偷看");p.known.add(book);ok(q.topBook(p)&&q.order(d,p,o,picks,2)==1,"23 已知库存顶书优先双判");ok(d.attacking(p,o,dbl,0)==2&&p.waiting.contains(book)&&d.attacking(p,o,dbl,0)==1,"24 双判支付及不足");
  reset(3);Card caller=put(p,0,"CALL");caller.justPlayed=true;Card b=put(o,0,"GLOBAL5");Card ally=put(p,1,"SHIELD");put(p,3,"SPIRIT4");put(p,4,"GLOBAL5");add(p.stock,2);add(p.hand,1);p.waiting.add(get("SELFLOW"));p.deck.clear();add(p.deck,3);ok(q.order(d,p,o,picks,2)==1,"25 三库有回收对象抢先攻击");add(p.deck,1);ok(q.order(d,p,o,picks,2)==2,"26 四库不抢先");p.waiting.clear();p.deck.remove(0);ok(!hit(p,caller)&&q.order(d,p,o,picks,2)==2,"27 无目标不抢先");p.waiting.add(get("SELFLOW"));ally.state=1;d.wonBattle(p,caller,o,b);ok(o.memory.contains(b)&&p.stage[1].hasOp("SELFLOW")&&p.stock.isEmpty()&&caller.used,"28 倒置后移出和再展开");add(p.stock,2);add(p.hand,1);p.waiting.add(get("SELFLOW"));ok(!hit(p,caller),"29 同回合不重复");
  reset(1);a=put(p,0,"CLOCKBOMB");b=put(o,0,"CALL");d.reversed(p,a,o,b);ok(o.stage[0]==b,"30 对方空钟不可交换");add(o.clock,1);d.reversed(p,a,o,b);ok(top(o.clock)==b&&o.clock.size()==1&&o.waiting.size()==1,"31 超等级对手换钟");a=put(p,0,"SELFLOW");d.phase="战斗";d.reversed(p,a,o,b);ok(p.deck.get(0)==a&&p.stage[0]==null,"32 倒置自身入底");
  reset(1);a=put(p,0,"CX4");b=put(o,0,"PAIR40");put(o,3,"SPIRIT4");p.hand.add(get("B1000"));d.counter(p,o,a);ok(a.buff==2000&&p.stock.isEmpty(),"33 零费助太刀追加");
  reset(2);a=put(p,0,"CX4");b=put(o,0,"SHIELD");put(p,3,"SPIRIT4");p.hand.add(get("B2500"));add(p.hand,1);add(p.stock,2);d.counter(p,o,a);ok(o.deck.get(0)==b&&p.stock.isEmpty()&&p.hand.isEmpty()&&p.on().size()==1,"34 反早出含额外牺牲");
  reset(1);a=put(p,3,"SPIRIT4");add(p.stock,1);p.deck.add(cx("RZ/S55"));d.act(p,a);ok(a.state==1&&p.hand.size()==1&&p.stock.isEmpty()&&p.waiting.size()==5,"35 全精灵集中");add(p.stock,1);a.state=0;put(p,1,"GROW2").features(List.of("魔法"));ok(!d.rzCan(p,a),"36 混入非精灵禁集中");
  reset(2);a=put(p,4,"FREEZE");b=put(o,0,"PAIR40");b.state=1;add(p.stock,1);p.deck.add(cx("RZ/S46"));d.act(p,a);ok(b.freeze&&a.state==1,"37 冻结已横置目标");
  reset(1);a=put(p,0,"CX4");b=put(p,3,"SAVE");d.leave(p,a,true);ok(p.stage[0]==a&&a.state==1&&p.waiting.contains(b),"38 后排牺牲救援");
  reset(1);a=put(p,0,"RESCUE");b=put(p,1,"CX4");put(p,2,"PAIR40");ok(a.level()==1&&d.power(1,0)==3500,"39 己回合满足两同伴");d.winRz(p,a,o,get("GLOBAL5"));ok(p.stage[3]==b&&b.state==1,"40 横置后撤");p.mine=false;ok(a.level()==0,"41 对方回合不加级");
  reset(1);p.hand.add(cx("RZ/S46"));put(p,3,"SPIRIT4");ok(d.select(p,"检索加入手牌",List.of(get("PAIR40"),get("CX4")),true,false).hasOp("CX4"),"42 有书优先补一级联动");p.hand.clear();ok(d.select(p,"检索加入手牌",List.of(get("PAIR40"),get("CX4")),true,false).hasOp("PAIR40"),"43 无书转取搭档");
  reset(3);put(p,0,"CX4");put(p,1,"SHIELD");put(p,2,"GLOBAL5");put(p,3,"SPIRIT4");put(p,4,"SUP3");p.hand.add(cx("RZ/S46"));p.hand.add(cx("RZ/S55"));d.climax(p);ok(top(p.cx).id.startsWith("RZ/S55"),"44 双联动同时满足优先防御书");
 }
 static void extra(){
  reset(0);Card solo=put(p,0,"LONE");solo.state=1;ok(!d.readyRz(p,solo),"61 独处不能竖置");put(p,3,"SAVE");ok(d.readyRz(p,solo),"62 指定同伴恢复竖置");
  reset(1);Card target=put(p,0,"CX4");Card door=put(o,0,"SHIELD");add(o.clock,1);d.reversed(p,target,o,door);ok(o.stage[0]==door&&o.clock.size()==1,"63 普通倒置不触发换钟");
  reset(3);Card late=put(p,0,"CALL");put(p,1,"GROW1");add(p.hand,1);add(p.stock,2);p.waiting.add(get("SELFLOW"));ok(!hit(p,late),"64 非登场回合不能追加登场");
  reset(2);put(p,0,"ATK_DOUBLE");put(p,1,"CX4");add(p.stock,1);p.known.add(top(p.stock));ok(!q.topBook(p),"65 已知普通库存不触发高潮优先");
  reset(3);p.hand.add(cx("RZ/S46"));put(p,0,"GROW2");add(o.level,2);add(o.clock,6);d.climax(p);ok(p.cx.isEmpty(),"66 终局一伤避免额外加魂");
  reset(2);add(p.stock,2);p.hand.add(get("SHIELD"));put(p,0,"SPIRIT4");put(p,1,"GROW2");put(p,2,"PAIR40");p.clock.add(get("ALARM2"));p.clock.add(get("GROW2"));ok(p.can(p.hand.get(0)),"67 条件卡被盖仍可早出");
  reset(3);Card finisher=put(p,0,"SHIELD");put(p,1,"CX4");put(p,2,"PAIR40");put(p,3,"GROW2");put(p,4,"GLOBAL5");p.cx.add(cx("RZ/S46"));d.attacking(p,o,finisher,0);ok(finisher.longPower==0,"68 同为书但错名不联动");
  reset(2);add(p.stock,2);p.clock.add(cx("RZ/S55"));ok(!p.can(get("SHIELD")),"45 同段高潮名不能代替早出指定卡");p.clock.add(get("ALARM2"));add(p.clock,1);ok(p.can(get("SHIELD")),"46 早出只要求在钟不要求钟顶");
  reset(1);auraSetup();p.clock.add(get("ALARM2"));add(p.clock,1);d.climax(p);ok(count(p.on(),a->a.buff!=0)==0,"47 非钟顶不触发闹钟");pop(p.clock);d.climax(p);ok(count(p.on(),a->a.buff==2000)==1,"48 顶钟且三精灵加力");
  reset(1);put(p,0,"CX4");Card t=put(p,3,"REST15");d.act(p,t);ok(t.state==1&&p.stage[0].buff==1500,"49 后排横置加力");
  reset(1);t=put(p,0,"MEM4");add(p.stock,1);d.act(p,t);ok(p.memory.contains(t)&&p.stock.isEmpty()&&p.hand.size()==1&&p.waiting.size()==4,"50 起动自身进回忆看四");
  reset(1);t=get("CLOCKFIND");add(p.stock,1);d.place(p,t,0,"hand");ok(p.stock.isEmpty()&&p.clock.size()==1&&p.hand.size()==1,"51 顶钟检索支付");reset(3);add(p.clock,6);add(p.stock,1);d.place(p,get("CLOCKFIND"),0,"hand");ok(p.stock.size()==1&&p.clock.size()==6,"52 致死自伤拒绝");
  reset(1);t=put(p,0,"GLOBAL5");p.deck.add(cx("RZ/S55"));d.trigger(p,t);ok(p.stock.size()==1&&p.hand.size()==1&&p.waiting.size()==1,"53 书触发抽牌后额外抽弃");
  reset(2);d.place(p,get("SHIELD"),0,"hand");ok(p.deck.size()==12&&p.hand.size()==1&&p.waiting.size()==2,"54 登场看三无附加费用");d.place(p,get("LOOT"),4,"hand");ok(p.deck.size()==11&&p.hand.size()==1&&p.waiting.size()==3,"55 登场强制抽弃");
  reset(1);t=put(p,0,"CX4");d.place(p,get("GIVE10"),3,"hand");ok(t.buff==1000&&p.stage[3].buff==0,"56 登场给其他指定名加力");
  reset(1);t=put(p,0,"SELFLOW");ok(t.level()==1,"57 无搭档不加级");put(p,3,"GLOBAL5");ok(t.level()==2&&d.power(1,0)==7000,"58 有搭档加级加力");
  reset(3);add(p.stock,2);add(p.clock,6);add(p.hand,1);p.hand.add(get("SCALE5"));auraSetup();Drop drop=q.decide(d,p,o,p.hand,List.of());ok(drop.play==1&&drop.slot<3,"59 满前排有条件撤换治疗");
  reset(2);add(p.stock,2);add(p.hand,1);p.hand.add(get("SHIELD"));put(p,0,"PAIR40");put(p,1,"ATK_DOUBLE");List<Integer> opts=List.of(-1,0,1);int pick=q.order(d,p,o,opts,1);int place=q.decide(d,p,o,p.hand,List.of()).play;int chosen=q.choose(d,p,"检索加入手牌",p.hand,false,0);
  p.deck.set(0,cx("RZ/S55"));p.deck.set(14,get("CALL"));o.deck.set(14,cx("RZ/S46"));o.hand.add(get("B2500"));p.stock.set(1,cx("RZ/S55"));
  ok(pick==q.order(d,p,o,opts,1)&&place==q.decide(d,p,o,p.hand,List.of()).play&&chosen==q.choose(d,p,"检索加入手牌",p.hand,false,0),"60 未知库存与牌库置换不改选择");
 }
 static void auraSetup(){put(p,0,"CX4");put(p,1,"PAIR40");put(p,2,"GROW2");}
 static void payTest(Card c){payTest2(p,c);d.place(p,c,0,"hand");}
 static void payTest2(Side p,Card c){d.pay(p,c.cost);p.hand.remove(c);}
 public static void main(String[] args)throws Exception{
  DeckCode dc=DeckCode.decode(Files.readString(Path.of("RZ-deck.txt")));
  for(String l:Files.readAllLines(Path.of("fixture.tsv"))){
   String[] a=l.split("\t",-1);
   Card c=new Card(a[0],a[2],"",a[3],a[4],a[5],a[6],Integer.parseInt(a[7]),Integer.parseInt(a[8]),Integer.parseInt(a[9]),Integer.parseInt(a[10]),false,false);
   c.features(Arrays.asList(a[11].split(",")));if(!a[12].isEmpty())c.names.addAll(Arrays.asList(a[12].split(",")));
   for(String op:c.ops)map.put(op,c);if(dc.sids.get(c.id)!=72||dc.counts.get(c.id)!=Integer.parseInt(a[1]))throw new AssertionError(c.id);
   for(int i=0;i<dc.counts.get(c.id);i++)deck.add(c);
  }
  if(dc.counts.size()!=18||map.size()!=34)throw new AssertionError();validate(deck);
  q=QuickStrategy.parse(Files.readString(Path.of("strategy.tsv")));q.validate(deck);
  d=new Duel(deck,deck,1,0,true,Mode.SEARCH,q);
  try(PrintWriter w=new PrintWriter("checks.csv","UTF-8")){
   report=w;w.println("场景,结果");tests();extra();fields();
  }
  System.out.println("checks="+checks);
  int n=Integer.parseInt(args.length>0?args[0]:"600"), replay=0,handoff=0;
  try(PrintWriter w=new PrintWriter("games.csv","UTF-8")){
   w.println("seed,first,winner,turns");
   for(int i=0;i<n;i++){
    Duel g=new Duel(deck,deck,SEED+i,i%2,true,Mode.SEARCH,q);
    verify(g);w.println((SEED+i)+","+i%2+","+g.winner+","+g.turn);
    if(i<10){
     Duel h=new Duel(deck,deck,SEED+i,i%2,false,Mode.SEARCH,q);
     for(int j=0;j<1000&&h.winner<0;j++) h.choose(h.advice);
     verify(h);
     if(!h.log.equals(g.log)||h.winner!=g.winner)throw new AssertionError("replay "+i);
     replay++;
    }
    if(i%10==0){
     Duel h=new Duel(deck,deck,SEED+i,i%2,false,Mode.SEARCH,q);
     for(int j=0;j<9&&h.winner<0;j++)h.choose(h.advice);
     if(h.winner<0){h.delegate();handoff++;}
     verify(h);
    }
   }
  }
  System.out.println("games="+n+" full advice replays="+replay+" handoffs="+handoff);
 }
 static void verify(Duel g){
  if(g.winner<0||g.winner>1||g.quick!=q)throw new AssertionError("offline termination");
  for(Side s:g.sides)if(DuelCheck.census(s).size()!=50)throw new AssertionError("card conservation "+s.n);
 }
 static Card testCard(String name,String rule,String... tags){
  return new Card("RZ/test",name,"","blue","char","none",rule,0,0,1000,1,false,false).features(Arrays.asList(tags));
 }
 static void fields()throws Exception{
  reset(1);
  StageCondition all=StageCondition.bind(new String[]{"ALL_MINE_2"});
  ok(!all.test(p,null),"69 最低一人时空场不成立");
  Card a=p.stage[0]=testCard("ラムA","ALL_MINE_2","魔法");a.owner=p;
  ok(all.test(p,a)&&d.power(p.n,0)==3000,"70 单人即全员不要求满场");
  Card b=p.stage[4]=testCard("レムB","VANILLA","武器");b.owner=p;
  ok(all.test(p,a)&&d.power(p.n,0)==3000,"71 每人可分别符合一个特征");
  p.stage[3]=testCard("ラムC","VANILLA","音楽");
  ok(!all.test(p,a)&&d.power(p.n,0)==1000,"72 后排异质即失效");
  p.stage[3]=null;d.active=0;p.mine=false;
  ok(all.test(p,a)&&d.power(p.n,0)==1000,"73 全员成立不覆盖回合条件");
  StageCondition names=StageCondition.bind(new String[]{"ALL_POWER_2"});
  ok(names.test(p,a),"74 名称片段按人匹配");
  ok(!new StageCondition(StageCondition.Scope.STAGE,false,1,StageCondition.Kind.NAME,"ラム","レム").test(p,a),"75 全名不等于片段");
  StageCondition up=StageCondition.bind(new String[]{"ALL_ATK_UP"});
  a.state=b.state=1;
  ok(up.test(p,a),"76 排除来源与后排且最低人数为零");
  put(p,2,"GROW2").state=2;
  ok(!up.test(p,a),"77 其他前排倒置则失败");
  p.stage[2].state=0;
  ok(up.test(p,a),"78 其他前排竖置则恢复");
  ok(!new StageCondition(StageCondition.Scope.BACK,false,2,StageCondition.Kind.COLOR,"blue").test(p,a),"79 后排人数不足");
  p.stage[3]=b.copy();
  ok(new StageCondition(StageCondition.Scope.BACK,false,2,StageCondition.Kind.COLOR,"blue").test(p,a),"80 两名蓝色后排");
  try{StageCondition.traits("");throw new AssertionError();}catch(IllegalArgumentException expected){ok(true,"81 空匹配词被拒");}
  try{q.validate(deck.subList(1,50));throw new AssertionError();}catch(IOException expected){ok(true,"82 策略禁止错配牌表");}
  ok(d.restart().quick==q,"83 重开沿用当前助手");
  reset(1);p.stage[0]=testCard("A","ALL_ATK_UP");p.stage[0].state=1;
  d.attacking(p,o,p.stage[0],0);ok(p.stage[0].buff==2000,"84 攻击已横置不影响排除自身");
  put(p,1,"GLOBAL5").state=1;
  d.attacking(p,o,p.stage[0],0);ok(p.stage[0].buff==2000,"85 其他前排横置阻止追加");
  reset(1);Card snow=testCard("A","ALL_POWER_1;BOOST_MATCH_15","Memory Snow");d.place(p,snow,0,"hand");
  ok(d.power(p.n,0)==3500&&snow.buff==1500,"86 登场与持续加力分开");
  put(p,4,"GLOBAL5");ok(d.power(p.n,0)==2500,"87 失去全员不撤销已结算强化");
  reset(1);a=p.stage[0]=testCard("ラム","ALL_POWER_2;PARTNER_OTHER_2");a.names.add("他のレム");
  b=p.stage[1]=testCard("レム","VANILLA");d.attacking(p,o,a,0);
  ok(d.power(p.n,0)==3000&&b.buff==0,"88 片段足以全员但不能代替指定全名");
  b=p.stage[1]=testCard("他のレム","VANILLA");d.attacking(p,o,a,0);
  ok(b.buff==2000&&a.buff==0,"89 指定搭档在场强化其他角色");
  for(boolean match:new boolean[]{true,false}){
   reset(2);a=p.stage[0]=testCard("ラム","VANILLA");p.stage[3]=testCard(match?"ロズワール":"失配","VANILLA");
   o.stage[0]=testCard("攻方","VANILLA");o.stage[0].buff=1000;add(p.stock,1);
   p.hand.add(new Card("RZ/test","レム","","blue","char","soul","ALL_BACK_STOCK;B2500",2,1,2000,1,false,false));
   d.counter(p,o,a);
   ok(a.buff==2500&&p.stock.size()==(match?1:0),match?"90 符合全员助太刀回费":"91 不符合仍可助太刀但不回费");
  }
  reset(3);a=put(p,0,"SHIELD");a.shieldUntil=d.turn;put(o,0,"GLOBAL5");put(o,1,"PAIR40");put(o,4,"CALL");
  d.beforeAttack(o,p);ok(o.stage[4].extra==0&&o.stage[0].extra==-1&&o.stage[1].extra==-1,"92 两名前排可攻时不对后排减魂");
 }
}
