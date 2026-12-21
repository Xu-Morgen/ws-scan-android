"""Offline #72 pack verification after effects.py; run with <rz-study> <72.zip> [old-effects-dir].
The 059S local scan is the 059SP scan (identical bytes and printed SP ID).
The text matches but the trigger stays -1. Never inherit a different print's trigger.
"""
import argparse,collections,json,re,zipfile
from pathlib import Path
import effects

def check(ok,msg):
    if not ok:raise ValueError(msg)

def read(p):
    return json.loads(p.read_text('utf8'))

def audit(st):
    units=read(st/'units.json')
    seen=set()
    def votes(name,answers):
        jobs={j['idx']:j for j in read(st/(name+'.json'))}
        found=collections.defaultdict(list)
        for line in (st/(answers+'.jsonl')).read_text('utf8').splitlines():
            v=json.loads(line)
            j=jobs.pop(v['idx'])
            raw=json.loads(v['raw'])
            check(raw['id'] and raw['id'] not in seen,'duplicate ID')
            seen.add(raw['id'])
            [ch]=raw['choices']
            m=ch['message']
            check(v['prompt']==effects.sha(json.dumps(j['req']).encode()) and raw['model']==j['req']['model']=='atomicchat-qwen4-35b-iq3-s','prompt/model')
            check(m['role']=='assistant' and m['content']==v['reply'] and not m.get('tool_calls') and ch['finish_reason']=='stop','response')
            question='\n'.join(str(n)+' '+units[i]['text'].replace('\n',' ') for n,i in enumerate(j['ids'],1))
            check(j['req']['messages'][1]['content']==question,'question')
            check(re.fullmatch(' '.join(str(i+1)+r':\d+' for i in range(len(j['ids']))),v['reply']),'grammar')
            for i,token in zip(j['ids'],v['reply'].split()):
                found[i].append(j['menu'][token.split(':')[1]])
        check(not jobs and all(len(v)==3 for v in found.values()),'coverage')
        return found
    initial=votes('nominations','votes')
    # Exclude retry entirely: a prose answer was rejected; audit has three clean rounds.
    final=votes('audit','audit')
    check(len(initial)==34 and set(final)=={i for i,v in initial.items() if len(set(v))!=1}=={439,750},'disputes')
    for i,v in final.items():
        check(len(set(v))==1 and v[0] in initial[i],'dispute')
    initial.update(final)
    return {units[i]['text']:v[0] for i,v in initial.items()}

def main():
    cli=argparse.ArgumentParser(description=__doc__)
    for name in ('study','catalog'):cli.add_argument(name,type=Path)
    cli.add_argument('old',type=Path,nargs='?')
    a=cli.parse_args()
    approved=audit(a.study)
    review=read(a.study/'review.json')
    metadata=read(a.study/'metadata.json')
    tools=Path(__file__).parent
    verified=read(tools/'verified-72.json')
    out=effects.OUT
    idx=read(out/'effects-v1.json')
    check((out/'effects-v1.json').read_bytes()==(effects.ASSETS/'effects-v1.json').read_bytes(),'APK manifest')
    with zipfile.ZipFile(a.catalog) as z:
        cards={c['id']:c for c in json.loads(z.read('catalog/72.json'))}
    with zipfile.ZipFile(out/idx['full']['name']) as full:
        check(effects.sha((out/idx['full']['name']).read_bytes())==idx['full']['sha256'],'full')
        for entry in idx['series']:
            path=out/entry['name']
            check(effects.sha(path.read_bytes())==entry['sha256'],path)
            f='effects/'+str(entry['id'])+'.json'
            with zipfile.ZipFile(path) as z:
                raw=z.read(f)
            check(raw==full.read(f) and effects.sha(raw)==entry['hash'],f)
            if entry['id']==72:pack=json.loads(raw)['cards']
    if a.old:
        old=read(a.old/'effects-v1.json')
        check([x for x in idx['series'] if x not in old['series']]==[next(x for x in idx['series'] if x['id']==72)],'other series changed')
        with zipfile.ZipFile(a.old/'ws-effects-72.zip') as z:
            oldcards=json.loads(z.read('effects/72.json'))['cards']
        check(all(pack[k]==v for k,v in oldcards.items()) and set(pack)==set(oldcards)|set(verified),'legacy entries')
    check(len(review)==18 and len(verified)==34 and len(cards)==1026,'inventory')
    # Positive checks exercise the current Java code, not just the prebuilt ZIP.
    for k,result in zip(verified,effects.compile_rows([cards[k] for k in verified])):
        check(result.split('\t')==pack[k][:2],k)
    bad=[]
    for k,(h,op,n,sig) in verified.items():
        c=cards[k]
        jp=c['jp']
        for edit in (dict(jp=jp+'!'),dict(jp=jp[:-1]),dict(title=c['title']+'X'),dict(features=[] if c['features'] else ['X']),
                     dict(id='TEST/W01-001'),dict(power=c['power']+500),dict(cost=c['cost']+1),dict(color='red' if c['color']!='red' else 'blue')):
            bad.append((dict(c,**edit),sig))
        if 'ALL_' in op:
            check(h==effects.sha(jp.encode()) and pack[k]==[sig,op,n] and n in (0,1),k)
            continue
        [base]=[x for x in review if cards[x]['title']==c['title']]
        check(all(c[x]==cards[base][x] for x in 'jp features type color level cost power soul'.split()),k)
        clauses=[jp] if op=='CX:book' else jp.split('\n')
        check(';'.join(approved[l] for l in clauses)==review[base]==op and h==effects.sha(jp.encode()),k)
        check(pack[k]==[sig,op,n] and (n==-1 if k=='RZ/S46-059S' else n==metadata[base][1]),k)
    for (row,sig),result in zip(bad,effects.compile_rows([row for row,_ in bad])):
        if row['id'] in verified and row['jp']!=cards[row['id']]['jp']:
            check(result=='-','modified text accepted')
        check(result.split('\t')[0]!=sig,'mutated input matched original pack')
    print('PASS: 34 units, 18 base prints, 11 variants, 5 deterministic all-member profiles,',len(bad),'mutations,',len(idx['series']),'series + full')
if __name__=='__main__':main()
