package cn.m8.wsscan;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Per-series exact title index. Never link a substring (for example a trait or a character's first name). */
final class CardLinks {
 private static final Pattern SPACE=Pattern.compile("[\\s\\p{Z}]+");
 private static final Pattern ART=Pattern.compile("(-[A-Za-z]*[0-9]+)[A-Za-z+★☆_]*$");
 static String key(String s){return SPACE.matcher(Normalizer.normalize(s,Normalizer.Form.NFKC)).replaceAll(" ").trim();}
 static String base(String id){return ART.matcher(key(id)).replaceFirst("$1");}

 private final Map<String,List<String>> titles=new LinkedHashMap<>();
 private final Map<String,String> aliases=new HashMap<>();
 private final Map<String,String> names=new HashMap<>();
 private final Map<String,LinkedHashMap<String,String>> incoming=new HashMap<>();
 private final Map<String,List<String>> outgoing=new HashMap<>();

 void add(String id,String title,String zh,String tw){
  String k=key(title);if(k.isEmpty())return;
  names.put(id,k);titles.computeIfAbsent(k,x->new ArrayList<>()).add(id);
  for(String label:new String[]{zh,tw}){
   String alias=key(label);if(alias.isEmpty())continue;
   aliases.merge(alias,k,(a,b)->a.equals(b)?a:"");
  }
 }
 private String titleFor(String label){
  String k=key(label);return titles.containsKey(k)?k:aliases.getOrDefault(k,"");
 }
 List<String> versions(String id){
  String b=base(id);List<String> result=new ArrayList<>();
  for(String other:titles.getOrDefault(names.get(id),Collections.emptyList()))if(b.equals(base(other)))result.add(other);
  return result;
 }
 /** One entry per actual card number, preferring the unsuffixed version when available. */
 List<String> choices(String title){
  Map<String,String> ids=new LinkedHashMap<>();
  for(String id:titles.getOrDefault(title,Collections.emptyList())){
   String b=base(id);if(id.equals(b)||!ids.containsKey(b))ids.put(b,id);
  }
  return new ArrayList<>(ids.values());
 }
 void index(String id,String jp){
  Set<String> seen=new LinkedHashSet<>();
  for(Quote q:quotes(jp,false)){
   String name=titleFor(q.label);
   if(name.isEmpty()||name.equals(names.get(id))||!seen.add(name))continue;
   LinkedHashMap<String,String> cards=incoming.computeIfAbsent(name,x->new LinkedHashMap<>());
   String b=base(id);if(b.equals(id)||!cards.containsKey(b))cards.put(b,id);
  }
  if(!seen.isEmpty())outgoing.put(id,new ArrayList<>(seen));
 }
 List<String> from(String id){return outgoing.getOrDefault(id,Collections.emptyList());}
 Collection<String> to(String id){
  Map<String,String> cards=incoming.get(names.get(id));
  return cards==null?Collections.emptyList():cards.values();
 }

 static final class Quote {
  final int start,end;
  final String label;
  String title="";
  Quote(String text,int s,int e){start=s;end=e;label=text.substring(s+1,e-1);}
 }
 private static List<Quote> quotes(String text,boolean withTraits){
  List<Quote> result=new ArrayList<>();int start=0,depth=0;char open=0,close=0;
  for(int i=0;i<text.length();i++){
   char ch=text.charAt(i);
   if(depth==0){
    if(ch=='「'||withTraits&&ch=='《'){
     open=ch;close=ch=='「'?'」':'》';start=i;depth=1;
    }
   }else if(ch==open)depth++;
   else if(ch==close&&--depth==0)result.add(new Quote(text,start,i+1));
  }
  return result;
 }
 List<Quote> links(String id,String jp,String text){
  List<Quote> source=quotes(jp,false),dest=quotes(text,false),hits=new ArrayList<>();
  // Some translations change the quote glyph for card names. Only align these when
  // the source has no 《traits》 and the complete number of references still agrees.
  if(dest.size()!=source.size()&&jp.indexOf('《')<0){
   List<Quote> alt=quotes(text,true);
   if(alt.size()==source.size())dest=alt;
  }
  for(int i=0;i<dest.size();i++){
   Quote q=dest.get(i);String k=titleFor(q.label);
   if(k.isEmpty()&&source.size()==dest.size())k=titleFor(source.get(i).label);
   if(!k.isEmpty()&&!k.equals(names.get(id))){q.title=k;hits.add(q);}
  }
  return hits;
 }
}
