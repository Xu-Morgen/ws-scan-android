package cn.m8.wsscan;

import java.util.*;
import static cn.m8.wsscan.Duel.*;

/** V3: quantify over occupied friendly slots, not a required number of slots.
 * Alternatives are evaluated per character. Its current state is never cached. */
final class StageCondition {
 enum Scope { STAGE, FRONT, BACK }
 enum Kind { TRAIT, NAME_PART, NAME, STANDING, COLOR }
 final Scope scope;
 final boolean other;
 final int minimum;
 final Kind kind;
 private final String[] alternatives;
 StageCondition(Scope scope,boolean other,int minimum,Kind kind,String... alternatives){
  this.scope=Objects.requireNonNull(scope);this.other=other;this.minimum=minimum;
  this.kind=Objects.requireNonNull(kind);
  this.alternatives=alternatives.clone();
  if(minimum<0||minimum>(scope==Scope.STAGE?5:scope==Scope.FRONT?3:2)
      ||(kind==Kind.STANDING)!=(alternatives.length==0))throw new IllegalArgumentException("全员条件参数错误");
  for(String s:alternatives)if(s==null||s.trim().isEmpty())throw new IllegalArgumentException("全员条件不能为空");
 }
 static StageCondition bind(String[] ops){
  StageCondition field=null;
  for(String op:ops){
   String raw=SharedLibrary.allField(op);if(raw==null)continue;
   if(field!=null)throw new IllegalArgumentException("不同全员条件须分开绑定");
   String[] f=raw.split("\\t",-1);
   field=new StageCondition(Scope.valueOf(f[0]),"OTHER".equals(f[1]),Integer.parseInt(f[2]),Kind.valueOf(f[3]),Arrays.copyOfRange(f,4,f.length));
  }
  return field;
 }
 static StageCondition traits(String... terms){return new StageCondition(Scope.STAGE,false,1,Kind.TRAIT,terms);}
 boolean accepts(Card c){
  if(!c.ch())return false;
  if(this==REAL_OR_VR&&c.trait)return true;
  if(kind==Kind.STANDING)return c.state==0;
  for(String term:alternatives)switch(kind){
   case TRAIT:if(c.tags.contains(term)||term.equals("音楽")&&c.music||term.equals("トゲナシトゲアリ")&&c.band)return true;break;
   case NAME_PART:if(c.title.contains(term))return true;break;
   case NAME:if(c.title.equals(term))return true;break;
   case COLOR:if(c.color.equals(term))return true;break;
   default:throw new AssertionError();
  }
  return false;
 }
 boolean test(Side p,Card source){
  if(other&&source==null)throw new IllegalArgumentException("其他角色须指定来源");
  int matches=0;
  for(int i=scope==Scope.BACK?3:0;i<(scope==Scope.FRONT?3:5);i++){
   Card c=p.stage[i];if(c==null||other&&source==c)continue;
   if(!accepts(c))return false;
   matches++;
  }
  return matches>=minimum;
 }
 // Independent field per clause. Only generated definitions have semantics;
 // arbitrary wire values cannot supply parameters or overwrite a prior predicate.
 static final class Field {
  enum Action { MIN,EACH,REST,AURA,BOND,SUPPORT,ALLY_ATTACK,ENTER_GIVE,REC,
   COUNTER_REVEAL,ENTER_OTHER,SEARCH,BOTH_SEARCH,EARLY,SELF,CLOCK_BOTTOM,
   BOTH_GIVE,LOOK_DROP,BAN_BACKUP,REST_HEAL,BURN2,CX_SWAP,STOCK,REVERSE_LV,
   SAC_REC,ATTACK_OTHER,ATTACK_REVEAL,CX_LOOT,ATK_EACH,REC_CX,ENTER_SELF,ATTACK_GIVE }
  final Action action;
  final String turn;
  final int limit,value;
  final StageCondition selector;
  Field(String data){
   String[] f=data.split("\t",-1);
   action=Action.valueOf(f[0]);turn=f[1];limit=Integer.parseInt(f[3]);value=Integer.parseInt(f[4]);
   selector="ANY".equals(f[2])?null:new StageCondition(Scope.STAGE,false,0,Kind.valueOf(f[2]),Arrays.copyOfRange(f,5,f.length));
  }
  boolean accepts(Card c){
   // Printed exact names can designate a non-character in a non-stage zone.
   if(selector==null)return c.ch();
   if(selector.kind==Kind.NAME)return Arrays.asList(selector.alternatives).contains(c.title);
   return selector.accepts(c);
  }
  int count(Side p,Card omit){
   int n=0;
   for(Card x:p.stage)if(x!=null&&x!=omit&&accepts(x))n++;
   return n;
  }
  boolean active(boolean mine){return turn.equals("ANY")||turn.equals(mine?"OWN":"FOE");}
  int power(Side p,Card source,Card target,int i,boolean mine){
   if(!active(mine))return 0;
   if(source==target)switch(action){
    case SELF:return value;
    case MIN:return count(p,source)>=limit?value:0;
    case EACH:return count(p,source)*value;
    default:return 0;
   }
   if(action==Action.AURA&&accepts(target))return value;
   if(action==Action.SUPPORT&&i<3&&target.level()>=limit&&accepts(target)){
    int j=p.pos(source);
    if(j>=3&&i>=j-3&&i<=j-2)return value;
   }
   return 0;
  }
  boolean enabled(Side p,Card c){
   switch(action){
    case REST:return c.state==0;
    case REST_HEAL:return c.state==0&&p.stock.size()>=2;
    case SAC_REC:return !p.hand.isEmpty();
    default:return false;
   }
  }
  private static final Field[] EMPTY=new Field[0];
  static Field[] bind(String[] ops){
   List<Field> found=null;
   for(String op:ops)if(op.startsWith("V3_")){
    String raw=SharedLibrary.params(op);
    if(raw==null)throw new IllegalArgumentException("未知字段");
    if(found==null)found=new ArrayList<>();
    found.add(new Field(raw));
   }
   return found==null?EMPTY:found.toArray(EMPTY);
  }
 }
 static final StageCondition REAL_OR_VR=traits("VR","現実"),SPIRITS=traits("精霊"),MAGIC_OR_WEAPON=traits("魔法","武器"),
  MUSICIANS=traits("音楽"),BAND_MEMBERS=traits("トゲナシトゲアリ"),
  BLUE=new StageCondition(Scope.STAGE,false,1,Kind.COLOR,"blue"),
  OTHER_FRONT_UP=new StageCondition(Scope.FRONT,true,0,Kind.STANDING);
}
