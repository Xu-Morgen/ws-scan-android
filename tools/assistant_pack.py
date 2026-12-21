"""Offline BLUE_BOOK agent: WSD1 + reviewed catalog/effects -> role analysis, WSQS and WS-AI/1."""
import argparse, csv, hashlib, json, re, tempfile, zipfile
from pathlib import Path
from collections import Counter
from quick_strategy import decode, compile_strategy, ROLES, require
from effects import ASSETS, compile_rows

def sha(b):
    return hashlib.sha256(b).hexdigest()

def build(deck, base, effects, dest, test_fixture=False):
    counts = decode(deck)
    with zipfile.ZipFile(base) as z:
        data = json.loads(z.read('catalog/72.json'))
    with zipfile.ZipFile(effects) as z:
        raw = z.read('effects/72.json')
    pinned = next(e for e in json.loads((ASSETS/'effects-v1.json').read_text('utf8'))['series'] if e['id']==72)
    require(sha(raw)==pinned['hash'], 'incompatible effects')
    entries = json.loads(raw)['cards']
    cards = {r['id']:r for r in data}
    require(len(cards)==len(data) and counts.keys()<=cards.keys(), 'missing or duplicate ids')
    result = compile_rows([cards[k] for k in counts])
    rows, analysis = [], []
    stages, colors, names = Counter(), Counter(), Counter()
    for (k,n), compiled in zip(counts.items(),result,strict=True):
        c=cards[k]
        require(k in entries and compiled.split('\t')==entries[k][:2] and entries[k][2] in (0,1), 'unverified '+k)
        _,rule,icon=entries[k]
        require(rule in ROLES, 'unsupported strategy role '+k)
        kind='cx' if rule=='CX:book' else 'char'
        trigger='book' if kind=='cx' else 'soul' if icon else 'none'
        stages['CX' if kind=='cx' else 'L'+str(c['level'])]+=n
        names[c['title']]+=n
        colors[c['color']]+=n
        refs=re.findall('「([^」]+)」',c['jp'])
        rows.append([k,n,c['title'],c['color'],kind,trigger,rule,c['level'],c['cost'],c['power'],c['soul'],','.join(c['features']),','.join(refs)])
        analysis.append([k,n,ROLES[rule],rule,','.join(other for other in counts if cards[other]['title'] in refs)])
    require(max(names.values())<=4,'too many copies')
    dest.mkdir(exist_ok=True,parents=True)
    with tempfile.TemporaryDirectory() as tmp:
        fixture=Path(tmp)/'input.tsv'
        fixture.write_text(''.join('\t'.join(map(str,r))+'\n' for r in rows),'utf8')
        strategy=compile_strategy(deck,fixture)
        if test_fixture:
            (dest/'fixture.tsv').write_bytes(fixture.read_bytes())
            (dest/'RZ-deck.txt').write_bytes(deck.read_bytes())
    (dest/'strategy.tsv').write_bytes(strategy)
    with (dest/'analysis.csv').open('w',encoding='utf-8-sig',newline='') as out:
        w=csv.writer(out);w.writerow(['卡号','张数','策略角色','卡效程序','牌组内精确名称关联']);w.writerows(analysis)
    files={'deck.txt':(deck.read_text('utf-8-sig').strip()+'\n').encode('ascii'),'strategy.tsv':strategy,'effects.json':raw}
    meta=dict(format='WS-AI/1',sid=72,id='rz-emilia-blue-book',name='艾米利亚 · 蓝书',version='1.0.0',
              info='蓝 '+str(colors['blue'])+' / 绿 '+str(colors['green'])+'。'+' · '.join(f'{s} × {stages[s]}' for s in ('L0','L1','L2','L3','CX'))+'。全员精灵集中，双书分别对应手牌补充与减魂防守。',
              strategy='起手留零级角色，优先建立集中后排。一级凑齐联动与对应的书；二级考虑把指定帕克置入时计并预留早出费用。后期优先治疗，结合已知库存、对位与剩余伤害安排攻击。',
              sha256={k:sha(v) for k,v in files.items()})
    files['assistant.json']=(json.dumps(meta,ensure_ascii=False,separators=(',',':'))+'\n').encode()
    path=dest/'RZ-Emilia-AI.zip'
    with zipfile.ZipFile(path,'w') as z:
        for key,blob in files.items():
            z.writestr(zipfile.ZipInfo(key),blob,compress_type=zipfile.ZIP_DEFLATED,compresslevel=9)
    print(path,sha(path.read_bytes()),stages,colors)
    return path

if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    for arg in ('deck','base','effects','dest'):cli.add_argument(arg,type=Path)
    cli.add_argument('--test-fixture',action='store_true',help='write local-only RzCheck inputs, not part of the assistant')
    a=cli.parse_args()
    build(a.deck,a.base,a.effects,a.dest,a.test_fixture)
