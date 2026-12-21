"""Generate compact, non-text test inputs from the APK's original rule manifest."""
from pathlib import Path
import json
root = Path(__file__).resolve().parents[1]
data = json.loads((root/'tools/cpk-battle.json').read_text('utf8'))
out = root/'build/tests/fixture.txt'
out.parent.mkdir(parents=True,exist_ok=True)
cards = data['cards']
assert len(cards)==168 and all(c['trigger']!='unknown' for c in cards.values())
lines = {}
for key, c in cards.items():
    r = {'P02S':'40','P04EX':'38'}.get(c['rule'],c['rule'])
    kind = {'ch':'char','ev':'event','cx':'cx'}[c['type']]
    values = [r,c['color'],kind,c['trigger'],c['level'],c['cost'],c['power'],c['soul'],int(c['vr'])]
    assert lines.setdefault(r,values)==values
    assert c['soulTrigger']==int(c['trigger'] in ('gate','soul'))
    assert c['type']!='ch' or c['trait']
with out.open('w',encoding='utf8') as f:
    for row in lines.values():
        print(*row,sep='|',file=f)
    for deck in data['decks']:
        print('deck',*(cards[k]['rule'] for k,n in deck['cards'].items() for _ in range(n)),sep='|',file=f)
