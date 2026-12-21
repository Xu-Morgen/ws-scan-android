"""Build pinned data-only packs. Run in the checkout with JDK 17 on PATH.
python tools/effects.py <directory containing report.json and packs> <terms.json> [--facts path/to/Cards]
No card art/text, game scripts or mutable translations are distributed.
"""
import argparse, base64, collections, csv, hashlib, io, json, re, subprocess, zipfile
from pathlib import Path
import cpk_battle
ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'app/src/main/assets'
SRC=ROOT/'app/src/main/java/cn/m8/wsscan'
OUT=ROOT/'build/effects'
CPK=175
def encode(o):return (json.dumps(o,ensure_ascii=False,separators=(',',':'))+'\n').encode()
def sha(raw):return hashlib.sha256(raw).hexdigest()
def facts(folder):
    # Read print metadata only, never execute scripts, never inherit an alternate print's icons.
    result=collections.defaultdict(set)
    if not folder:return result
    for p in sorted(folder.rglob('*.txt')):
        if p.stat().st_size>5000000:continue
        try:t=p.read_text('utf-8-sig')
        except UnicodeError:continue
        for m in re.finditer(r'(?ms)^(Character|Climax):[ \t]+(\S+)[ \t]*\n((?:(?!^(?:Character|Event|Climax):).)*?)^EndCard[ \t]*$',t):
            kind,key,body=m.groups()
            if kind=='Climax':
                aliases={'Gate':('gate',1),'Wind':('bounce',1),'Bag':('stock',1),'2Soul':('soul2',2),'Draw':('draw2k',2),
                  'Book':('book',0),'Door':('door',0),'Choice':('choice',0),'Bar':('treasure',0),'Standby':('standby',0)}
                icons=re.findall(r'(?m)^\*(\w+)Climax[ \t]*$',body)
                if len(icons)==1 and icons[0] in aliases and not re.search(r'(?im)^[ \t]*trigger',body):
                    result[key].add(aliases[icons[0]])
                continue
            lines=[x.strip() for x in body.splitlines() if x.strip()]
            def field(name):
                vals=[x.split()[1:] for x in lines if x.split()[0].lower()==name.lower()]
                return vals[0][0] if len(vals)==1 and len(vals[0])==1 else None
            trig=[x for x in lines if x.lower().startswith('trigger')]
            if trig not in ([],['Trigger Soul']):result[key].add(('unknown',));continue
            if len([x for x in lines if x.startswith('Soul ')])>1:continue
            panel=(field('Color'),field('Level'),field('Cost'),field('Power'),field('Soul') or '1')
            plain=all(x.split()[0] in ('Name','Color','Level','Cost','Power','Soul','Trigger','Trait1','Trait2','Trait3','Trait4') for x in lines)
            result[key].add((panel,int(bool(trig)),plain))
    return result
def resolve(f,r,op):
    # Only these four original CX types and Standby have a fixed non-soul icon in this profile.
    if op in ('CX:door','CX:book','CX:choice','CX:treasure','CX:standby'):return 0
    if len(f)!=1:return -1
    data=next(iter(f))
    if op.startswith('CX:'):return data[1] if len(data)==2 and data[0]==op[3:] else -1
    panel=(r['color'][0].upper(),*(str(r[x]) for x in ('level','cost','power','soul')))
    if len(data)==3 and panel==data[0] and (op!='VANILLA' or data[2]):return data[1]
    return -1
def compile_rows(rows):
    classes=OUT/'jdk'
    subprocess.run(['javac','-encoding','UTF-8','-d',str(classes),str(SRC/'SharedLibrary.java'),str(SRC/'EffectFunctions.java'),str(SRC/'EffectAgentRule.java'),str(ROOT/'tools/CompileEffects.java')],check=True)
    def line(r):
        data=[r[k] for k in ('id','title','jp','type','color','level','cost','power','soul')]+r['features']
        return b'\t'.join(base64.b64encode(str(v).encode()) for v in data)+b'\n'
    payload=b''.join(map(line,rows))
    out=subprocess.run(['java','-cp',str(classes),'cn.m8.wsscan.CompileEffects'],input=payload,stdout=subprocess.PIPE,check=True)
    results=out.stdout.decode().splitlines()
    assert len(rows)==len(results)
    return results
def archive(blobs,sid):
    buf=io.BytesIO()
    with zipfile.ZipFile(buf,'w') as z:
        for k,v in blobs.items():
            info=zipfile.ZipInfo(f'effects/{k}.json')
            z.writestr(info,v,compress_type=zipfile.ZIP_DEFLATED,compresslevel=9)
    raw=buf.getvalue()
    name=f'ws-effects-{sid}.zip'
    (OUT/name).write_bytes(raw)
    return dict(name=name,sha256=sha(raw),bytes=len(raw),asset=sha(raw)+'.zip',tag='effects-v1',url='effects/'+name,kind='effects',sid=sid)
def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('root',type=Path);cli.add_argument('terms',type=Path);cli.add_argument('--facts',type=Path)
    args=cli.parse_args()
    reviewed=json.loads((ROOT/'tools/verified-157.json').read_text('utf8'))
    rz=json.loads((ROOT/'tools/verified-72.json').read_text('utf8'))
    OUT.mkdir(exist_ok=True,parents=True)
    terms={t['jp']:t['zh'] for t in json.loads(args.terms.read_text('utf8'))}
    keys='応援 助太刀 アンコール トリガーアイコン 前列 控え室 舞台 手札 ストック クロック アタック サイドアタック パワー シャッフル 山札 レベル置場 後列 キャラ イベント クライマックス レベル コスト ソウル 集中 絆 経験 共鳴 公開 トリガーチェック 入れ替える 記憶 思い出 【CXコンボ】 【カウンター】 アラーム'.split()
    links={k:terms[k] for k in keys}
    src=json.loads((args.root/'report.json').read_text('utf8'))['series']
    todo=[];series={};ids=set()
    for s in src:
        if not s['count']:continue
        sid=s['id']
        with zipfile.ZipFile(args.root/'packs'/f'{sid}.zip') as z:raw=z.read(f'catalog/{sid}.json')
        assert sha(raw)==s['baseSha256']
        rows=json.loads(raw)
        assert len(rows)==s['count']==len({r['id'] for r in rows})
        ids.update(r['id'] for r in rows)
        series[sid]=(s,{})
        if sid==CPK:
            cpk=cpk_battle.generate(rows)
            assert cpk==json.loads(cpk_battle.ASSET.read_text('utf8'))
            continue
        for r in rows:
            if r.get('factsOnly') or not isinstance(r.get('jp'),str) or not isinstance(r.get('features'),list):continue
            if not all(type(r.get(k)) is int for k in ('level','cost','power','soul')):continue
            if not r['jp'] and (not re.fullmatch("[A-Za-z0-9%_.!~*'()+-]{1,190}",r.get('img') or '') or '..' in r['img'] or
                 any((r.get(k) or '').strip() not in ('','-','无','(无效果)') for k in ('zh','ai','offlineTranslation'))):continue
            todo.append((sid,r))
    lookup=facts(args.facts)
    stats=collections.Counter()
    seen={};ready=set();audit=[]
    for (sid,r),v in zip(todo,compile_rows([r for _,r in todo])):
        if v=='-':continue
        sig,op=v.split('\t')
        key=r['id'];n=resolve(lookup[key],r,op)
        if sid==72 and key in rz:
            h,want,n,expected=rz[key]
            if h!=sha(r['jp'].encode()) or op!=want or sig!=expected or type(n)!=int or n not in (-1,0,1):
                raise ValueError(('RZ print drift',key,want,op,n))
        if sid==157:
            if key not in reviewed:continue
            h,want,n=reviewed[key]
            if h!=sha(r['jp'].encode()) or op!=want or n not in (0,1,2):raise ValueError((key,want,op,n))
        if key in seen and seen[key]!=(sig,op,n):raise ValueError('conflicting print '+key)
        seen[key]=(sig,op,n)
        if n>=0:ready.add(key)
        series[sid][1][key]=[sig,op,n]
        stats[op]+=1
        audit.append((sid,key,op,n))
    missing=set(rz)-set(series[72][1])
    if missing:raise ValueError(('uncompiled RZ',sorted(missing)))
    missing=set(reviewed)-set(series[157][1])
    if missing:raise ValueError(('uncompiled GCR',len(missing),sorted(missing)[:10]))
    practice={**cpk,'cards':{k:{f:v[f] for f in ('rule','level','cost','power','soul','color','type')} for k,v in cpk['cards'].items()}}
    (ASSETS/'cpk-practice.json').write_bytes(encode(practice))
    idx=[];blobs={}
    for sid,(s,cards) in series.items():
        pack=cpk if sid==CPK else dict(version=1,sid=sid,cards=dict(sorted(cards.items())))
        cnt=len(pack['cards']);ok=cnt if sid==CPK else sum(row[2]>=0 for row in cards.values())
        entry=dict(id=sid,code=s['code'],title='超辉夜姬' if sid==CPK else s.get('zh') or s['name'],jp=s['name'],total=s['count'],count=cnt,ready=ok)
        if cnt:
            blobs[sid]=encode(pack)
            entry.update(hash=sha(blobs[sid]),**archive({sid:blobs[sid]},sid))
        idx.append(entry)
    full=archive(blobs,0)
    manifest=dict(version=1,terms=links,series=idx,full=full)
    (ASSETS/'effects-v1.json').write_bytes(encode(manifest))
    (OUT/'effects-v1.json').write_bytes(encode(manifest))
    with (OUT/'series.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.writer(f);w.writerow(['系列','代码','名称','总卡号','收录','直接可用','需核对','未收录','文件'])
        for x in idx:w.writerow([x['id'],x['code'],x['title'],x['total'],x['count'],x['ready'],x['count']-x['ready'],x['total']-x['count'],x.get('name','')])
    with (OUT/'cards.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.writer(f);w.writerow(['系列','卡号','规则','额外魂触发（-1待核）'])
        w.writerows(audit+[(175,k,'CPK:'+v['rule'],v['soulTrigger']) for k,v in cpk['cards'].items()])
    print('files',len(blobs),'zero:',[x['code'] for x in idx if not x['count']],'total',len(ids),'generic',len(seen),'direct',len(ready),'CPK',len(cpk['cards']),'full',full['bytes'])
    print('entries',len(audit)+168,'ready entries',sum(x['ready'] for x in idx))
    print({key:seen.get(key) for key in ['NJ/WE11-07','DC/W23-058','DC/W09-016']})
    print(stats.most_common(42))
if __name__=='__main__':main()
