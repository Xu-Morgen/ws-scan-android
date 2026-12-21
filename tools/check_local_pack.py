"""Offline audit of the GCR local model nominations. No network, no inference and no writes.
Run from checkout: python tools/check_local_pack.py <review directory> <157.zip>
Only explicitly reviewed hashes and the compiled program table are authoritative.
"""
import argparse,base64,collections,hashlib,json,re,zipfile
from pathlib import Path
def require(cond,msg):
    if not cond:raise ValueError(msg)
def sha(s):return hashlib.sha256(s.encode('utf8')).hexdigest()
def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('review',type=Path);cli.add_argument('base',type=Path);args=cli.parse_args()
    tools=Path(__file__).parent
    with zipfile.ZipFile(args.base) as z:cards=json.loads(z.read('catalog/157.json'))
    def split(c):return [c['jp']] if c['type']=='クライマックス' else c['jp'].split('\n')
    clauses=list(dict.fromkeys(line for c in cards for line in split(c)))
    authority=json.loads((tools/'verified-157.json').read_text('utf8'))
    def read(p):return (args.review/p).read_text('utf8')
    bindings={}
    for row in (tools/'functions.tsv').read_text('utf8').splitlines():
        h,op,desc=row.split('\t');require(h not in bindings,'duplicate clause');bindings[h]=op
    require(set(bindings)==set(map(sha,clauses)),'incomplete dictionary')
    approved=[bindings[sha(l)] for l in clauses]
    request_ids=set()
    def votes(name,answers,model,expected):
        jobs=json.loads(read(name+'.json'));tasks={j['idx']:j for j in jobs}
        require(len(tasks)==len(jobs),'duplicate batch index')
        found=collections.defaultdict(list)
        for line in read(answers+'.jsonl').splitlines():
            r=json.loads(line);j=tasks.pop(r['idx'])
            if 'raw' in r:
                raw=json.loads(r['raw']);item=raw['choices'][0];m=item['message'];rid=raw['id']
                require(raw['model']==model and r['prompt']==sha(json.dumps(j['req'])),'wrong prompt or model')
                require(len(raw['choices'])==1 and item['finish_reason']=='stop' and m['role']=='assistant' and m['content']==r['reply'] and not m.get('tool_calls') and not m.get('refusal'),'incomplete')
            else:
                rid=r['id'];require(r['model']==model,'wrong local model')
            require(rid and rid not in request_ids,'duplicate response ID');request_ids.add(rid)
            a=j['lines'];menus=j['menus'];user=j['req']['messages'][1]['content']
            require(len(a)==len(set(a))==len(menus),'malformed question')
            require(re.fullmatch(' '.join(str(i+1)+'[ABCDX]' for i in range(len(a))),r['reply']),'reply grammar')
            for i,(n,m,k) in enumerate(zip(a,menus,r['reply'].split())):
                require(0<=n<len(clauses) and set(m)==set('ABCD') and len(set(m.values()))==4,'invalid menu')
                require(str(i+1)+' '+(clauses[n].replace('\n',' ') or '能力なし')+'\n' in user,'stale question')
                found[n].append(m.get(k[-1],'UNKNOWN'))
        require(not tasks and all(len(v)==expected for v in found.values()),'missing decisions')
        return found
    cpu='atomicchat-qwen4-35b-strata-q4-k-m-256k-ai211'
    a=votes('requests','votes','atomicchat-qwen4-35b-iq3-s',3);b=votes('cross','cross',cpu,1)
    require(set(a)==set(b)==set(range(len(clauses))),'missing first round')
    affected={n for n,op in enumerate(approved) if set(a[n]+b[n])!={op}}
    final=votes('refine','refine',cpu,3)
    require(set(final)==affected and all(set(final[n])=={approved[n]} for n in affected),'unresolved conflict')
    require(len(cards)==len(authority) and set(authority)=={c['id'] for c in cards},'print inventory')
    icons=json.loads(read('icons.json'));icons['GCR/SE48-28']=1 # supplementary manual image review
    for c in cards:
        k=c['id'];ops=[bindings[sha(s)] for s in split(c)]
        if len(ops)==2 and ops[1].startswith('BACKUP:'):ops.reverse()
        require(authority[k]==[sha(c['jp']),';'.join(ops),icons[k]],k)
    print('PASS',len(request_ids),'local batches;',len(clauses),'clauses;',len(affected),'rechecked;',len(cards),'print bindings')
if __name__=='__main__':main()
