"""Export a local player catalogue; no publication or network access.
Usage: python tools/effect_catalog.py <signed apk> <output directory>
"""
import base64,csv,hashlib,html,io,json,re,shutil,sys,zipfile
from pathlib import Path

def check(cond,msg):
    if not cond:raise ValueError(msg)

def export(apk,dst):
    src=Path(__file__).resolve().parents[1]/'build/effects'
    spec=(src/'effects-v1.json').read_bytes()
    with zipfile.ZipFile(apk) as z:
        check(z.read('assets/effects-v1.json')==spec,'APK catalog mismatch')
        check('assets/cpk-battle.json' not in z.namelist(),'remove legacy mapping')
    data=json.loads(spec);entries=data['series'];full=data['full']
    dest=dst/'effects';dest.mkdir(parents=True,exist_ok=True)
    def read(x):
        name=x['name']
        check(name=='ws-effects-'+str(int(x['sid']))+'.zip','bad filename')
        b=(src/name).read_bytes()
        check(len(b)==x['bytes'] and hashlib.sha256(b).hexdigest()==x['sha256'],name)
        return b
    def link(x,raw,label):
        b64=base64.b64encode(raw).decode('ascii')
        return '<a download="'+x['name']+'" href="data:application/zip;base64,'+b64+'">'+label+'</a>'
    def mdlabel(s):return s.replace('|','／').replace('[','【').replace(']','】').replace('\n',' ')
    bundle=read(full)
    rows=[];audit={};lines=['# WS 识卡 · 系列效果包','',
        '[全量 ZIP](./effects/ws-effects-0.zip) · [可搜索的离线选包页](./packs.html) · [逐卡清单](./cards.csv)','',
        '点击系列编号取单包。ZIP 不用解压，在「资源 → 对战效果包 → 导入 ZIP」选择文件。除 CPK 外须另装同系列基础卡文。',
        '直接可用指无需再核对卡面；未收录的卡不能开局。跨系列同卡号会重复计数。','',
        '|单包|代码|系列|直接可用|待核对|收录 / 全系列|','|---|---|---|---:|---:|---:|']
    seen={}
    with zipfile.ZipFile(io.BytesIO(bundle)) as allzip:
        check(len(allzip.namelist())==len(entries),'full ZIP length')
        for e in entries:
            sid=e['id'];file='effects/'+str(sid)+'.json'
            check(sid==e['sid'] and sid!=0 and sid not in audit,'sid')
            part=read(e)
            with zipfile.ZipFile(io.BytesIO(part)) as one:
                check(one.namelist()==[file],file)
                content=one.read(file)
            check(content==allzip.read(file) and hashlib.sha256(content).hexdigest()==e['hash'],file)
            pack=json.loads(content);cards=pack['cards']
            check(pack['sid']==sid and pack['version']==data['version'] and len(cards)==e['count'],file)
            audit[sid]={}
            for key,v in cards.items():
                op,n=('CPK:'+v['rule'],v['soulTrigger']) if sid==175 else (v[1],v[2])
                check(key not in seen or seen[key]==(op,n),key)
                seen[key]=audit[sid][key]=(op,n)
            r=sum(n>=0 for _,n in audit[sid].values());u=len(cards)-r
            check(r==e['ready'],file)
            (dest/e['name']).write_bytes(part)
            title=html.escape(e['title']);code=html.escape(e['code'])
            label=f'#{sid} · '+code
            rows.append(f'<article data-sid="{sid}" data-jp="{html.escape(e["jp"],quote=True)}"><div><small>{label}</small><h3>{title}</h3><div class="sub"><b>{r}</b> 可用　{u} 待核对　{len(cards)} / {e["total"]} 收录</div><output></output></div>'+link(e,part,'取单包')+'</article>')
            lines.append(f'|[#{sid}](./effects/{e["name"]})|{mdlabel(e["code"])}|{mdlabel(e["title"])}|{r}|{u}|{len(cards)} / {e["total"]}|')
    records=list(csv.reader((src/'cards.csv').open(encoding='utf-8-sig')))[1:]
    check(len(records)==sum(len(v) for v in audit.values()),'csv count')
    for sid,key,op,n in records:check(audit[int(sid)][key]==(op,int(n)),key)
    for f in ['cards.csv','series.csv','effects-v1.json']:shutil.copyfile(src/f,dst/f)
    shutil.copyfile(apk,dst/apk.name)
    (dest/full['name']).write_bytes(bundle)
    (dst/'series.md').write_text('\n'.join(lines)+'\n','utf8')
    bycard={}
    for sid,items in audit.items():
        for key,(op,n) in items.items():
            bycard.setdefault(key,{})[sid]=('待核对' if n<0 else '无需再核对')+' · '+op
    count=len(entries);ready=sum(n>=0 for _,n in seen.values())
    page=r"""<!doctype html><html lang="zh-CN"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'none'">
<title>WS 识卡 · 对战效果包</title>
<style>
*{box-sizing:border-box}body{margin:0 auto;max-width:860px;padding:24px 16px;background:#f3f6f6;color:#153931;font:15px/1.55 system-ui,sans-serif}
header{background:#103c34;color:white;padding:24px;border-radius:18px}h1{font-size:26px;line-height:1.25;margin:6px 0 12px}
header small{color:#93e8c7;letter-spacing:1px}header a{background:#98efcf;color:#143d34}
a{display:inline-block;text-decoration:none;color:white;background:#10664f;padding:10px 14px;border-radius:10px;white-space:nowrap;font-weight:650}
a:hover{filter:brightness(1.12)}a:focus-visible,input:focus-visible{outline:3px solid #e3ac37}
aside{position:sticky;top:0;padding:16px 0 10px;background:#f3f6f6}input{font-size:16px;padding:12px 14px;width:100%;border:1px solid #b3cac3;border-radius:10px}
article{display:flex;align-items:center;justify-content:space-between;gap:6px;border:1px solid #dce8e4;background:white;border-radius:13px;padding:14px;margin-bottom:9px}
article[hidden]{display:none}small,b{font-weight:650;color:#08604c}h3{margin:3px 0;font-size:16px}p{margin:8px 0 15px}
.sub,#num{font-size:13px;color:#55706d}#num{padding:8px 4px 0}output{font-size:13px;color:#864b05;overflow-wrap:anywhere}
details{border:1px solid #c7d9d6;padding:12px;border-radius:10px}summary{cursor:pointer;color:#10664f;font-weight:600}
textarea{width:100%;margin:12px 0;padding:10px;border-radius:8px;border:1px solid #b3cac3;resize:vertical}
button{background:#10664f;color:#fff;border:none;border-radius:8px;padding:10px 14px;cursor:pointer;font-weight:bold}
#clearDeck{color:#10664f;background:white;margin-left:8px}#deckInfo{white-space:pre-wrap;overflow-wrap:anywhere;font-size:14px}
</style><header><small>WS 识卡　/　效果库 v1　·　离线选包</small><h1>本地 AI 对战效果包</h1>
<p>共 COUNT 个系列，收录 TOTAL 个不同卡号，其中 READY 个无需再核对。全量只包含已收录规则，不是全部卡牌。</p>
ALLLINK</header>
<p>用浏览器打开本文件，点击取包。在 APK 的「资源 → 对战效果包 → 导入 ZIP」选择下载的 ZIP，无需解压。除超辉夜姬外，还要安装对应基础卡文。对战双方均需通过检查。</p>
<details><summary>按 WSD1 卡组码找包</summary>
<textarea id="deck" maxlength="65536" rows="3" spellcheck="false" placeholder="粘贴 WSD1: 开头的卡组码；只在本地读取，不上传、不保存"></textarea>
<button id="scanDeck">列出相关系列</button><button id="clearDeck">清空</button>
<div id="deckInfo" role="status"></div></details>
<aside><input type="search" id="q" autocomplete="off" aria-label="选择系列或查卡号" placeholder="系列、编号或完整卡号，如 DC/W23-058"><div id="num" aria-live="polite"></div></aside>
<main>ROWS</main><script>
const cards=CARDS, all=[...document.querySelectorAll('article')], box=document.querySelector('#q');
const norm=s=>s.normalize('NFKC').trim().toUpperCase();
const cardKeys=new Map(Object.keys(cards).map(k=>[norm(k),k]));
let filterIds=null,seq=0;
const deck=document.querySelector('#deck'),info=document.querySelector('#deckInfo');
function resetDeck(){
 seq++;filterIds=null;info.textContent='';box.placeholder='系列、编号或完整卡号，如 DC/W23-058';
}
async function lookup(){
 resetDeck();box.value='';filter();
 const token=seq;
 if(!window.DecompressionStream){info.textContent='浏览器不支持本地解压，请改用新版 Chrome 或按卡号查找。';return;}
 const valid=ok=>{if(!ok)throw new Error('invalid')};
 try{
  const code=deck.value.replace(/\s/g,'');valid(/^WSD1:[\w-]+$/.test(code)&&code.length<65536);
  const str=code.slice(5).replace(/-/g,'+').replace(/_/g,'/');
  const binary=atob(str);valid(btoa(binary).replace(/=+$/,'')===str);
  const raw=Uint8Array.from(binary,c=>c.charCodeAt(0)),end=raw.length-4;valid(end>0);
  let crc=-1;
  for(let i=0;i<end;i++){crc^=raw[i];for(let j=0;j<8;j++)crc=(crc>>>1)^((crc&1)?0xedb88320:0);}
  valid(((~crc)>>>0)===new DataView(raw.buffer).getUint32(end));
  const reader=new Blob([raw.subarray(0,end)]).stream().pipeThrough(new DecompressionStream('deflate')).getReader();
  const bytes=new Uint8Array(65536);let size=0;
  for(;;){
   const {value,done}=await reader.read();if(done)break;
   if(token!==seq||size+value.length>bytes.length){await reader.cancel();throw new Error('limit');}
   bytes.set(value,size);size+=value.length;
  }
  if(seq!==token)return;
  const dv=new DataView(bytes.buffer,0,size),utf8=new TextDecoder('utf-8',{fatal:true,ignoreBOM:true});let pos=0;
  function u16(){const v=dv.getUint16(pos);pos+=2;return v;}
  function i32(){const v=dv.getInt32(pos);pos+=4;return v;}
  function txt(max){
   const len=u16();valid(len&&len<=3*max&&pos+len<=size);
   const v=utf8.decode(bytes.subarray(pos,pos+len));pos+=len;
   valid(v.length<=max&&v.trim()&&!/[\x00-\x1f\x7f-\x9f]/.test(v));return v;
  }
  txt(100);const total=u16();valid(total<=150&&total>0);
  let copies=0;const missing=[],pending=[],ambiguous=[],ids=new Set(),seen=new Set();
  for(let i=0;i<total;i++){
   const key=txt(120),n=i32(),sid=String(i32());valid(n>0&&!seen.has(key));seen.add(key);copies+=n;
   let opt=Object.hasOwnProperty.call(cards,key)?cards[key]:null;
   if(!opt){missing.push(key);continue;}
   const options=Object.keys(opt);
   const pick=options.includes(sid)?[sid]:options;
   if(pick.length>1)ambiguous.push(key);
   for(const k of pick)ids.add(k);
   if(opt[pick[0]].startsWith('待核对'))pending.push(key);
  }
  valid(pos===size);
  const msgs=[copies+' 张 / '+total+' 种 · 相关系列 '+ids.size+' 个。仅预查目录，实际开局以 APK 核验为准。'];
  if(copies!==50)msgs.push('对战需要正好 50 张。');
  if(missing.length)msgs.push('未收录，无法开局：'+missing.join('、'));
  if(pending.length)msgs.push('尚需核对卡面或图标：'+pending.join('、'));
  if(ambiguous.length)msgs.push('多个系列均有此卡，请根据所装卡文选包：'+ambiguous.join('、'));
  filterIds=ids;box.placeholder='正在按卡组筛选，输入内容返回全库搜索';info.textContent=msgs.join('\n');filter();
 }catch(err){if(token===seq)info.textContent='卡组码无效、不完整或超出选包页上限（150 种）。请从 APK 重新复制。';}
}
document.querySelector('#scanDeck').onclick=lookup;
document.querySelector('#clearDeck').onclick=()=>{deck.value='';box.value='';resetDeck();filter();};
deck.addEventListener('input',()=>{resetDeck();filter();});
function filter(){
 const t=norm(box.value), match=cardKeys.has(t)?cards[cardKeys.get(t)]:null;
 let n=0;
 for(const a of all){
  const id=a.dataset.sid;
  const yes=filterIds?filterIds.has(id):match?!!match[id]:/^[#]?-?\d+$/.test(t)?t.replace('#','')===id:norm(a.querySelector('small').textContent+' '+a.querySelector('h3').textContent+' '+a.dataset.jp).includes(t);
  a.hidden=!yes;if(yes)n++;
  a.querySelector('output').textContent=match&&match[id]?t+'：'+match[id]:'';
 }
 document.querySelector('#num').textContent=n?('显示 '+n+' / '+all.length+' 个系列'+(match?' · 卡号已收录':'')):'没有对应系列或已收录卡号。请核对完整卡号或改搜系列代码。';
}
box.addEventListener('input',()=>{resetDeck();filter();});filter();
</script></html>"""
    for key,val in [('COUNT',count),('TOTAL',f'{len(seen):,}'),('READY',f'{ready:,}'),('ALLLINK',link(full,bundle,'取全量包 · %.1f KiB'%(len(bundle)/1024))),('ROWS',''.join(rows)),('CARDS',json.dumps(bycard,ensure_ascii=False,separators=(',',':')).replace('<','\\u003c'))]:
        page=page.replace(key,str(val))
    (dst/'packs.html').write_text(page,'utf8')
    links=re.findall(r'<a download="([^"]+)" href="data:application/zip;base64,([^"]+)">',page)
    check(len(links)==count+1 and all(base64.b64decode(b,validate=True)==(dest/name).read_bytes() for name,b in links),'bad offline link')
    print('Validated:',len(links),'ZIPs,',len(records),'rows,',len(seen),'unique,',ready,'ready,',len(seen)-ready,'pending')
if __name__=='__main__':export(Path(sys.argv[1]),Path(sys.argv[2]))
