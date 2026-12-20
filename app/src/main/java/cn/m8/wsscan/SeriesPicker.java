package cn.m8.wsscan;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.text.Normalizer;
import java.util.*;
import org.json.JSONObject;

/** Shared by the scanner, text shelves and the three remote catalog views. */
final class SeriesPicker {
 private static final String[] MODES={"新增时间 · 新到旧","新增时间 · 旧到新","系列代码 · A-Z","系列代码 · Z-A","按安装状态"};
 private static String norm(String s){
  return Normalizer.normalize(s,Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT);
 }
 static final class Entry {
  final int sid;
  final String code,title,detail,search;
  final long added;
  final Runnable choose;
  final boolean highlight;
  Entry(int id,String prefix,String name,String desc,String aliases,long time,boolean accent,Runnable action){
   sid=id;code=norm(prefix);title=name;detail=desc;added=time;choose=action;highlight=accent;
   search=norm(prefix+" "+name+" "+aliases+" "+id);
  }
  boolean matches(String[] words){
   for(String word:words)if(!search.contains(word))return false;
   return true;
  }
 }
 // Snapshot the pre-upgrade timestamps once. Updating a file must not bump
 // the original install time, including when an entire ZIP is reimported.
 static void remember(MainActivity a,Collection<String> paths,long time){
  SharedPreferences p=a.getSharedPreferences("series-added",0);
  SharedPreferences.Editor edit=p.edit();
  for(String path:paths){
   if(!(path.startsWith("indexes/")||path.startsWith("series-"))||p.contains(path))continue;
   File f=new File(a.getFilesDir(),path);
   long t=time==0?f.lastModified():time;
   if(t>0)edit.putLong(path,t);
  }
  edit.apply();
 }
 static void migrate(MainActivity a){
  ArrayList<String> paths=new ArrayList<>();
  String[] local=a.getFilesDir().list();
  if(local!=null)for(String f:local)if(f.matches("series--?[0-9]{1,8}\\.(json|bin)"))paths.add(f);
  for(File f:a.packs.indexes())paths.add("indexes/"+f.getName());
  remember(a,paths,0);
 }
 static final class Seen {
  final SharedPreferences prefs;
  final SharedPreferences.Editor editor;
  final String prefix;
  final long now=System.currentTimeMillis();
  Seen(MainActivity a,String source,String kind){
   prefs=a.getSharedPreferences("series-seen",0);editor=prefs.edit();
   prefix=source+":"+kind+":";
  }
  long get(int sid,long declared){
   if(declared>0)return declared;
   String key=prefix+sid;
   if(prefs.contains(key))return prefs.getLong(key,now);
   editor.putLong(key,now);return now;
  }
  void save(){editor.apply();}
 }
 private final MainActivity a;
 private final AlertDialog dlg;
 private final String pref;
 private final List<Entry> all=new ArrayList<>(),shown=new ArrayList<>();
 private final ListView list;
 private final TextView count,clear,empty;
 private final EditText input;
 private final BaseAdapter adapter;
 private final Spinner sort;
 private final boolean remote;
 private final SharedPreferences installed;
 private final Map<Integer,JSONObject> meta=new HashMap<>();
 SeriesPicker(MainActivity owner,String caption,boolean online,View header,Runnable manage,Runnable scanAll){
  a=owner;remote=online;pref=remote?"series.remote.sort":"series.local.sort";
  installed=a.getSharedPreferences("series-added",0);
  for(int i=0;i<a.catalog.length();i++){
   JSONObject s=a.catalog.optJSONObject(i);if(s!=null)meta.put(s.optInt("id"),s);
  }
  LinearLayout box=a.row(true);box.setPadding(a.dp(16),a.dp(6),a.dp(16),0);
  LinearLayout bar=a.row(false);box.addView(bar,-1,-2);
  input=new EditText(a);input.setSingleLine();input.setTextSize(15);input.setHint("系列代码、中日文名或编号");
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
  a.add(bar,input,1,0);
  clear=a.btn("清空",0xffe4f4ed,MainActivity.TEAL,()->input.setText(""));a.add(bar,clear,0,4);
  LinearLayout controls=a.row(false);box.addView(controls,-1,-2);
  sort=new Spinner(a);sort.setContentDescription("排列方式");sort.setMinimumHeight(a.dp(44));
  String[] modes=Arrays.copyOf(MODES,remote?5:4);
  ArrayAdapter<String> options=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,modes);
  options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);sort.setAdapter(options);
  int prev=a.getPreferences(0).getInt(pref,remote?4:0);
  sort.setSelection(prev>=0&&prev<modes.length?prev:0);a.add(controls,sort,1,0);
  count=a.txt("",13,MainActivity.TEAL,true);a.add(controls,count,0,6);
  empty=a.txt("",15,MainActivity.GRAY,false);empty.setPadding(0,a.dp(12),0,a.dp(12));box.addView(empty,-1,-2);
  list=new ListView(a);
  if(header!=null)list.addHeaderView(header,null,false);
  adapter=new BaseAdapter(){
   public int getCount(){return shown.size();}
   public Entry getItem(int i){return shown.get(i);}
   public long getItemId(int i){return i;}
   public boolean areAllItemsEnabled(){return false;}
   public boolean isEnabled(int i){return getItem(i).choose!=null;}
   public View getView(int i,View recycled,ViewGroup parent){
    LinearLayout r=(LinearLayout)recycled;
    if(r==null){
     r=a.row(true);r.setPadding(a.dp(4),a.dp(10),a.dp(4),a.dp(10));
     TextView head=a.txt("",15,MainActivity.INK,true);
     head.setMaxLines(2);head.setEllipsize(TextUtils.TruncateAt.END);r.addView(head);
     r.addView(a.txt("",13,MainActivity.GRAY,false));
    }
    Entry e=getItem(i);
    ((TextView)r.getChildAt(0)).setText(e.title);
    TextView sub=(TextView)r.getChildAt(1);sub.setText(e.detail);
    sub.setTextColor(e.highlight?MainActivity.TEAL:MainActivity.GRAY);r.setAlpha(e.choose==null?.58f:1f);
    return r;
   }
  };
  list.setAdapter(adapter);
  box.addView(list,new LinearLayout.LayoutParams(-1,Math.min(a.dp(470),a.getResources().getDisplayMetrics().heightPixels*3/5),1));
  AlertDialog.Builder builder=new AlertDialog.Builder(a).setTitle(caption).setView(box).setNegativeButton("返回",null);
  if(manage!=null)builder.setNeutralButton("资源管理",(d,w)->manage.run());
  if(scanAll!=null)builder.setPositiveButton("全库扫描",(d,w)->scanAll.run());
  dlg=builder.create();
  list.setOnItemClickListener((v,row,i,id)->{
   Entry e=(Entry)v.getItemAtPosition(i);if(e==null||e.choose==null)return;
   if(!remote)dlg.dismiss();
   e.choose.run();
  });
 }
 AlertDialog dialog(){return dlg;}
 void add(Entry e){all.add(e);}
 void local(int id,String fallback,String path,String suffix,Runnable action){
  JSONObject s=meta.get(id);
  if(s==null&&path.startsWith("indexes/"))try{
   s=new JSONObject(a.getSharedPreferences("index-meta",0).getString(String.valueOf(id),"{}"));
  }catch(org.json.JSONException ignored){}
  String code=s==null?"":Library.text(s,"code"),jp=s==null?"":Library.text(s,"name");
  String zh=s==null?"":Library.text(s,"zh"),tw=s==null?"":Library.text(s,"tw");
  if(code.isEmpty())code=fallback;
  if(id==Library.CPK&&code.equals("CPK")&&zh.isEmpty())zh="超辉夜姬";
  String label=zh.isEmpty()?jp:zh;
  String title=code+(label.isEmpty()||label.equals(code)?"":" · "+label);
  long added=installed.getLong(path,0);
  String date=added>0?android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",added)+" · ":"";
  add(new Entry(id,code,title,date+suffix,jp+" "+tw+" "+fallback,added,false,action));
 }
 private void refresh(){
  int mode=sort.getSelectedItemPosition();
  String q=norm(input.getText().toString());String[] words=q.split("\\s+");
  shown.clear();for(Entry e:all)if(e.matches(words))shown.add(e);
  Comparator<Entry> alpha=Comparator.comparing((Entry e)->e.code).thenComparingInt(e->e.sid);
  Comparator<Entry> date=Comparator.comparingLong((Entry e)->e.added).thenComparingInt(e->e.sid);
  if(mode==0||mode==1)shown.sort(Comparator.comparingInt((Entry e)->e.added<=0?2:remote&&e.sid==990001?1:0)
    .thenComparing(mode==0?date.reversed():date));
  if(mode==2||mode==3)shown.sort(mode==2?alpha:alpha.reversed());
  clear.setEnabled(input.length()>0);clear.setAlpha(input.length()>0?1f:.5f);
  count.setText(shown.size()+" / "+all.size());
  empty.setText(all.isEmpty()?"尚未安装，点「资源管理」下载或导入。":"没有匹配的系列，请更换关键词或清空筛选。");
  empty.setVisibility(shown.isEmpty()?View.VISIBLE:View.GONE);
  adapter.notifyDataSetChanged();list.setSelection(q.isEmpty()||shown.isEmpty()?0:list.getHeaderViewsCount());
 }
 void show(){
  sort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   public void onItemSelected(AdapterView<?> v,View row,int pos,long id){
    a.getPreferences(0).edit().putInt(pref,pos).apply();refresh();
   }
   public void onNothingSelected(AdapterView<?> v){}
  });
  input.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int st,int c,int af){}
   public void onTextChanged(CharSequence s,int st,int b,int c){}
   public void afterTextChanged(Editable s){refresh();}
  });
  refresh();dlg.show();
  Window w=dlg.getWindow();if(w!=null)w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
 }
}
