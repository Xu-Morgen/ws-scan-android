package cn.m8.wsscan;

import java.util.*;
import static cn.m8.wsscan.Duel.*;

/**
 * A read-only projection of one paused Duel. The cross-platform engine exposes
 * labels and indices; never reorder choices or use a title to decide legality.
 */
final class BattleChoices {
 static final String DROP_PROMPT="选择位置 · 已有角色会退场";
 static final class Option {
  final int index;
  final String label;
  Card card;
  int hand=-1,side=-1,slot=-1;
  boolean play,position;
  Option(int index,String label){this.index=index;this.label=label;}
 }
 final List<Option> options=new ArrayList<>();
 final Map<Integer,Option> hand=new HashMap<>();
 final Option[] destinations=new Option[5];
 final boolean main,swap,clock,climax,attack,placing;
 final String phase;
 final Card source;
 final int board,origin;
 BattleChoices(Duel d){
  phase=d.phase;
  main=d.prompt.equals("主要阶段 · 登场、使用事件或调整站位");
  swap=d.prompt.equals("选择要换掉的手牌，或保留剩余手牌");
  clock=d.prompt.equals("可将 1 张手牌放入时计区，再抽 2 张");
  climax=d.prompt.equals("选择高潮卡，或直接进攻");
  attack=d.prompt.equals("选择攻击角色和方式")||d.prompt.equals("先攻首回合 · 限 1 次攻击");
  // One physical card per action, even for duplicates and same-name parallel prints.
  source=d.placement;placing=source!=null;board=placing?d.board:0;
  origin=placing?d.sides[board].pos(source):-1;
  List<Card> mine=d.sides[0].hand;
  for(String label:d.actions){
   Option o=new Option(options.size(),label);options.add(o);
   if(placing){
    if(o.index<d.positions.size()){
     o.position=true;o.side=board;o.slot=d.positions.get(o.index);
     o.card=d.sides[board].stage[o.slot];destinations[o.slot]=o;
    }
    continue; // optional cancel is not a slot
   }
   int n=main||swap?o.index-1:o.index;
   List<Card> pool=swap?mine:d.offered;
   if(n>=0&&n<pool.size()){
    o.card=pool.get(n);
    o.hand=mine.indexOf(o.card);
    if(o.hand>=0){
     o.play=main&&o.card.ch();hand.put(o.hand,o);
    }else for(int p=0;p<2;p++){
     int slot=d.sides[p].pos(o.card);
     if(slot>=0){o.side=p;o.slot=slot;break;}
    }
   }else if(main||attack){
    for(int i=0;i<5;i++){
     Card c=d.sides[0].stage[i];
     if(c!=null&&(main&&label.startsWith("启动 · "+SLOT[i]+" ")||
        attack&&label.startsWith(SLOT[i]+" · "))){
      o.card=c;o.side=0;o.slot=i;break;
     }
    }
   }
  }
 }
 List<Option> on(int side,int slot){
  List<Option> result=new ArrayList<>();
  for(Option o:options)if(o.side==side&&o.slot==slot)result.add(o);
  return result;
 }
 String caption(Option o){
  if(swap&&o.hand>=0)return "换掉手牌 "+(o.hand+1);
  if(clock)return o.hand<0?"跳过时计，进入主要阶段":"手牌 "+(o.hand+1)+" 放入时计，抽 2 张";
  if(climax)return o.hand<0?"跳过高潮，进入攻击阶段":"使用高潮，准备攻击";
  if(o.play)return "拖至我方舞台";
  if(attack&&o.slot>=0){
   String prefix=o.label.substring(0,o.label.length()-o.card.label().length()).trim();
   return prefix.replace("魂 ?","魂 −");
  }
  if(o.label.startsWith("换牌结束"))return o.label;
  return o.label;
 }
 String confirm(Option o){
  if(main&&o.index==0)return "确认进入高潮阶段";
  if(swap&&o.index==0)return "确认结束换牌";
  if(clock)return o.hand<0?"确认跳过时计":"确认放入时计";
  if(climax)return o.hand<0?"确认进入攻击阶段":"确认使用高潮";
  if(attack)return o.index==0?"确认结束攻击":"确认攻击";
  if(swap)return "确认换掉";
  return o.card!=null||o.slot>=0?"确认目标":"确认选择";
 }
}
