"""Create private fixtures for the installed local 157 base; exports no licensed text."""
import json,zipfile,re,sys,struct,base64,zlib
from pathlib import Path
dest=Path("build/gcr");dest.mkdir(exist_ok=True,parents=True)
with zipfile.ZipFile(sys.argv[1]) as z: cards=json.loads(z.read('catalog/157.json'))
with zipfile.ZipFile('build/effects/ws-effects-157.zip') as z: programs=json.loads(z.read('effects/157.json'))['cards']
assert len(programs)==len(cards)==211
titles={c['title']:c['id'].split('-')[-1] for c in reversed(cards)}
byid={c['id']:c for c in cards}
with (dest/'fixture.tsv').open('w',encoding='utf8') as f,(dest/'pairs.jsonl').open('w',encoding='utf8') as g,(dest/'ref.txt').open('w',encoding='utf8') as m:
 for c in cards:
  k=c['id'];sig,op,n=programs[k];t=c['type'];fs=c['features']
  kind={'キャラ':'char','イベント':'event','クライマックス':'cx'}[t]
  tr='double' if n==2 else op[3:] if op.startswith('CX:') else 'soul' if n==1 else 'none'
  v=[k,c['title'],c['jp'].replace('\n',' '),c['color'],kind,tr,*[c[a] for a in ('level','cost','power','soul')],int('音楽' in fs),int('トゲナシトゲアリ' in fs),op]
  print(*v,sep='\t',file=f);print(json.dumps([c,programs[k]],ensure_ascii=False),file=g)
  ns=re.findall('「([^」]+)」',c['jp'])
  if ns and (re.fullmatch('T?[0-9]{2}',k.split('-')[-1]) or any(j not in titles for j in ns)):print(k,op,[(titles.get(j,'?'),j) for j in ns],file=m)
def string(t):
 b=t.encode();return struct.pack('>H',len(b))+b
def deck(name,file,a):
 counts={'GCR/SE48-'+k:int(n) for k,n in ((x.split(':') if ':' in x else (x,4)) for x in a.split())}
 assert sum(counts.values())==50 and len({byid[k]['title'] for k in counts})==len(counts)
 assert sum(n for k,n in counts.items() if programs[k][1].startswith('CX:'))==8
 data=string(name)+struct.pack('>H',len(counts))+b''.join(string(k)+struct.pack('>ii',n,157) for k,n in counts.items())
 b=zlib.compress(data);code="WSD1:"+base64.urlsafe_b64encode(b+struct.pack('>I',zlib.crc32(b))).decode().rstrip('=')
 (dest/file).write_text(code+'\n','utf8')
deck("GCR · 扉联动",'red.txt','11 12 13 16 17 25 27 30 40 42 46:2 48 51')
deck("GCR · 经验蓝门",'blue.txt','52 53 54 56 57 58 59 62 63 64:2 66 68 69')
old=Path('build/before-beta4/effects')
print('changed zips:',[x.name for x in old.glob('*.zip') if x.read_bytes()!=(Path('build/effects')/x.name).read_bytes()])
print('terms',len(json.load(open('build/effects/effects-v1.json',encoding='utf8'))['terms']),'distinct ops',len(set(t for _,op,_ in programs.values() for t in op.split(';'))))
