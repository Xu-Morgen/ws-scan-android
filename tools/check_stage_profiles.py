"""Compile #72 with exact Java client and stage results separately from signed beta5."""
import sys,json,collections,zipfile
from pathlib import Path
import effects,stage_profiles as profiles

def check(ok,what):
    if not ok:raise ValueError(what)

def main(catalog,base,facts):
    rows,old=profiles.inputs(catalog,base)
    out=effects.OUT=effects.ROOT/'build/v3-fields'
    out.mkdir(exist_ok=True,parents=True)
    source=json.loads(Path(__file__).with_name('v3-fields.json').read_text('utf8'))
    check(effects.encode(source)==effects.encode(json.loads(json.dumps(profiles.build(rows,old),sort_keys=True))),'template drift')
    lookup=effects.facts(facts)
    check(bool(lookup),'missing facts')
    new=source['prints']
    cards={}
    tests=[]
    for r,result in zip(rows,effects.compile_rows(rows)):
        key=r['id']
        if key in old:
            check(result.split('\t')==old[key][:2],('beta5 drift',key))
            cards[key]=old[key]
        elif key in new:
            h,op,sig=new[key]
            check(result==sig+'\t'+op and h==profiles.sha(r['jp'].encode()),('invalid program',key))
            cards[key]=[sig,op,effects.resolve(lookup[key],r,op)]
            for k,v in dict(jp=r['jp']+'!',title=r['title']+'X',color='green' if r['color']!='green' else 'red',
                            level=r['level']+1,cost=r['cost']+1,power=r['power']+500,soul=3-r['soul'],
                            features=r['features']+['extra'],type='イベント').items():
                tests.append(dict(r,**{k:v}))
            tests.append(dict(r,jp=r['jp'].split('\n')[0] if '\n' in r['jp'] else ''))
        else:check(result=='-',('unexpected',key))
    check(set(cards)==set(old)|set(new),'inventory')
    check(all(x=='-' for x in effects.compile_rows(tests)),'mutations')
    raw=effects.encode(dict(version=1,sid=72,cards=dict(sorted(cards.items()))))
    info=effects.archive({72:raw},72)
    with zipfile.ZipFile(out/info['name']) as z:check(raw==z.read('effects/72.json'),'zip mismatch')
    (out/'72.json').write_bytes(raw)
    (out/'fields.json').write_bytes(effects.encode(source['fields']))
    (out/'ops.txt').write_text('\n'.join(source['fields'])+'\n','utf8')
    (out/'programs.txt').write_text('\n'.join(v[1] for v in new.values())+'\n','utf8')
    ready=sum(n>=0 for _,_,n in cards.values())
    summary=dict(total=len(rows),count=len(cards),ready=ready,pending=len(cards)-ready,missing=len(rows)-len(cards),
                 new=len(new),fields=len(source['fields']),actions=len(set(v[0][0] for v in source['fields'].values())),
                 programs=len(set(v[1] for v in new.values())),mutations=len(tests),hash=effects.sha(raw),**info)
    (out/'summary.json').write_bytes(effects.encode(summary))
    print(summary)
if __name__=='__main__':main(*map(Path,sys.argv[1:]))
