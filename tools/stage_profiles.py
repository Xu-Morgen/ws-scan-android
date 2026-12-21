"""Offline, deterministic full-clause grammar. No code or guesses from cards.
Input: exact pinned catalog and original beta5 pack. Outputs: locked profiles;
compile_library.py embeds these for Java without any runtime text parsing.
"""
import base64, hashlib, json, re, sys, zipfile
from pathlib import Path

CATALOG = '5539d07891d4bbf886bb8f4c004c743a394de85ee0e3f9ffc52e4506e512cab4'
BASE = '04f837a55ab53d169b5234af4d2958d0657c93a162c742d2f4dd1807a582b546'
sha = lambda raw: hashlib.sha256(raw).hexdigest()

def inputs(catalog, base):
    with zipfile.ZipFile(catalog) as z:
        raw = z.read('catalog/72.json')
    if sha(raw) != CATALOG or sha(base.read_bytes()) != BASE:
        raise ValueError('unexpected source catalog / beta5 snapshot')
    with zipfile.ZipFile(base) as z:
        old = json.loads(z.read('effects/72.json'))['cards']
    return json.loads(raw),old

def signature(r, program):
    panel = '{type} {color} Lv.{level} cost={cost} power={power} soul={soul}'.format(**r)
    features = 'pack-v1:' + ''.join(f'{len(x.encode("utf-16-le"))//2}:{x}' for x in r['features'])
    h = hashlib.sha256()
    for s in ('effect-v1',r['id'],r['title'],r['jp'],panel,features,program):
        b = s.encode()
        h.update(str(len(b)).encode()+b':'+b)
    return base64.urlsafe_b64encode(h.digest()).decode().rstrip('=')

# Any alternative applies to one character, including for ALL and EACH.
TRAIT = r'《[^《》\n]{1,30}》(?:か《[^《》\n]{1,30}》){0,2}'
NAME = r'「[^「」\n]{1,55}」(?:か「[^「」\n]{1,55}」){0,2}'
FILTER = rf'(?:、?{TRAIT}のキャラ|カード名に{NAME}を含むキャラ|{NAME}|キャラ)'
P = r'(500|[1-9][05]00|10000)'
HAND = 'このカードが手札から舞台に置かれた時、'
ATK = 'このカードがアタックした時、'
REV = 'このカードが【リバース】した時、このカードのバトル相手の'
PAY = 'あなたはコストを払ってよい。そうしたら、'
SELECT = 'を1枚選び、そのターン中、パワーを＋'
legacy = {
    '【永】 このカードはサイドアタックできない。':('SIDE','NO_SIDE'),
    '【永】 応援 このカードの前のあなたのキャラすべてに、パワーを＋500。':('AURA','ASSIST:500'),
    '【永】 応援 このカードの前のあなたのキャラすべてに、パワーを＋Ｘ。Ｘはそのキャラのレベル×500に等しい。':('AURA','ASSIST_LEVEL'),
    '【自】 '+HAND+'あなたは自分のクロックの上から1枚を、控え室に置いてよい。':('ENTER','HEAL_TOP'),
    '【自】 '+HAND+'あなたは自分の山札を上から3枚まで見て、カードを1枚まで選び、手札に加え、残りのカードを控え室に置く。':('ENTER','LOOK3'),
    '【自】 アンコール ［手札のキャラを1枚控え室に置く］ （このカードが舞台から控え室に置かれた時、あなたはコストを払ってよい。そうしたら、このカードがいた枠に【レスト】して置く）':('ENCORE','ENCORE_HAND'),
    '【自】 '+REV+'レベルが相手のレベルより高いなら、あなたはそのキャラを山札の下に置いてよい。':('REVERSE','BOTTOM_OVER'),
    '【起】［このカードを控え室に置く］ あなたは相手のキャラを1枚選び、手札に戻す。':('ACT','ACT_SAC_BOUNCE'),
}
for cx in ('CX','クライマックス'):
    legacy['【起】 集中 ［(1) このカードを【レスト】する］ あなたは自分の山札の上から4枚をめくり、控え室に置く。それらのカードの'+cx+'1枚につき、あなたは自分の控え室のキャラを1枚まで選び、手札に戻す。']=('ACT','BS4_RECOVER')

def field(group, action, desc, target='キャラ', minimum=0, value=0, turn='ANY'):
    if '《' in target:
        kind, terms = 'TRAIT',re.findall('《([^》]+)》',target)
    elif '「' in target:
        kind, terms = ('NAME_PART' if '含む' in target else 'NAME'),re.findall('「([^」]+)」',target)
    elif target=='キャラ':
        kind, terms = 'ANY',[]
    else:
        raise ValueError(target)
    if any(not x.strip() or re.search(r'[\x00-\x1f]',x) for x in terms):
        raise ValueError(target)
    values=[action,turn,kind,int(minimum),int(value),*terms]
    suffix=sha(json.dumps(values,ensure_ascii=False).encode())[:8].upper()
    name = 'V3_'+action+'_'+suffix
    label = {'TRAIT':'特征','NAME':'全名','NAME_PART':'名含','ANY':'角色'}[kind]+'/'.join(terms)
    return group,name,values,{'ANY':'','OWN':'己方回合，','FOE':'对手回合，'}[turn]+desc.replace('@',label)

def clause(s):
    if s in legacy:return legacy[s]
    if s.startswith('【永】 '):
        a=s[4:]
        turn='ANY'
        for prefix,mode in [('あなたのターン中、','OWN'),('相手のターン中、','FOE')]:
            if a.startswith(prefix):
                turn=mode
                a=a[len(prefix):]
                break
        def power(act,desc,n,target='キャラ',k=0):
            return field('POWER',act,desc+'自身力量 +'+n,target,k,n,turn)
        m=re.fullmatch('このカードのパワーを＋'+P+'。',a)
        if m and turn!='ANY':return power('SELF','',m[1])
        m=re.fullmatch(r'他のあなたの(後列の)?('+FILTER+r')(が([1-4])枚以上なら|がいるなら|1枚につき)、このカードのパワーを＋'+P+'。',a)
        if m:
            each=m[3]=='1枚につき'
            k=0 if each else int(m[4] or 1)
            return power(('BACK_' if m[1] else '')+('EACH' if each else 'MIN'),
                         '其他己方'+('后列' if m[1] else '')+'@'+('每个' if each else f'至少{k}个，'),m[5],m[2],k)
        m=re.fullmatch('あなたのキャラすべてが('+TRAIT+'|カード名に'+NAME+'を含む)なら、このカードのパワーを＋'+P+'。',a)
        if m:return power('ALL','己方全员@，',m[2],m[1],1)
        m=re.fullmatch('他のあなたの('+FILTER+')すべてに、パワーを＋'+P+'。',a)
        if m:return field('AURA','AURA','其他己方@全体力量 +'+m[2],m[1],value=m[2],turn=turn)
        m=re.fullmatch('応援 このカードの前のあなたの(レベル([1-3])以上の)?('+FILTER+')すべてに、パワーを＋'+P+'。',a)
        if m:return field('AURA','SUPPORT','应援前方'+('等级≥'+m[2] if m[2] else '')+'@力量 +'+m[4],m[3],m[2] or 0,m[4],turn)
        m=re.fullmatch('応援 このカードの前のあなたの('+FILTER+')すべてに、パワーを＋Ｘ。Ｘはそのキャラのレベル×500に等しい。',a)
        if m:return field('AURA','SUPPORT_LV','应援前方@力量 +其等级×500',m[1],value=500,turn=turn)
        if turn!='ANY':return
        m=re.fullmatch('前列の中央の枠にこのカードがいるなら、このカードのパワーを＋'+P+'。',a)
        if m:return 'POWER','CENTER:'+m[1]
        m=re.fullmatch('あなたの('+FILTER+')が([1-5])枚以上なら、あなたの手札のこのカードのレベルを－1。',a)
        if m:return field('EARLY','EARLY','己方场上至少'+m[2]+'个@，手牌自身等级 -1',m[1],m[2])
        m=re.fullmatch('あなたの控え室の(?:CX|クライマックス)が([1-3])枚以下なら、あなたの手札のこのカードのレベルを－1。',a)
        if m:return field('EARLY','LOW_CX','己方休息室高潮至多'+m[1]+'张，手牌自身等级 -1',minimum=m[1])
    for when,event in [(HAND,'ENTER'),(ATK,'ATTACK')]:
        m=re.fullmatch('【自】 '+when+'あなたは(他の)?自分の('+FILTER+')'+SELECT+P+'。',s)
        if m:return field(event,event+('_OTHER' if m[1] else '_GIVE'),('手牌登场' if when==HAND else '攻击时')+'，己方'+('其他' if m[1] else '')+'@一人本回合力量 +'+m[3],m[2],value=m[3])
        m=re.fullmatch('【自】 '+when+'そのターン中、このカードのパワーを＋'+P+'。',s)
        if m:return field(event,event+'_SELF',('手牌登场' if when==HAND else '攻击时')+'，自身本回合力量 +'+m[1],value=m[1])
    m=re.fullmatch('【自】 '+ATK+'そのターン中、このカードのパワーを＋Ｘ。Ｘは(他のあなた|相手)の('+FILTER+')の枚数×'+P+'に等しい。',s)
    if m:return field('ATTACK','ATK_FOE' if m[1]=='相手' else 'ATK_EACH','攻击时'+('对方' if m[1]=='相手' else '其他己方')+'@每个自身本回合力量 +'+m[3],m[2],value=m[3])
    m=re.fullmatch('【自】 他のあなたの('+FILTER+')がアタックした時、そのターン中、このカードのパワーを＋'+P+'。',s)
    if m:return field('ALLY','ALLY_ATTACK','其他己方@攻击时，自身本回合力量 +'+m[2],m[1],value=m[2])
    m=re.fullmatch('【自】 '+ATK+'このカードの正面のキャラのレベルが3以上なら、そのターン中、このカードのパワーを＋'+P+'。',s)
    if m:return 'ATTACK','ATTACK_L3:'+m[1]
    m=re.fullmatch('【起】［このカードを【レスト】する］ あなたは自分の('+FILTER+')'+SELECT+P+'。',s)
    if m:return field('ACT','REST','启动横置自身，己方@一人本回合力量 +'+m[2],m[1],value=m[2])
    if s=='【起】［(2) このカードを【レスト】する］ あなたは自分のクロックの上から1枚を、控え室に置く。':
        return field('ACT','REST_HEAL','启动横置自身并付2费，时计顶1张送休息室')
    m=re.fullmatch('【自】 絆／('+NAME+') ［手札を1枚控え室に置く］ （このカードがプレイされて舞台に置かれた時、'+PAY+'あなたは自分の控え室の('+NAME+')を1枚選び、手札に戻す）',s)
    if m and m[1]==m[2]:return field('ENTER','BOND','绊：打出登场可弃1手牌，回收休息室@一张',m[1])
    m=re.fullmatch('【自】［手札(の(?:クライマックス|CX))?を1枚控え室に置く］ '+HAND+PAY+'あなたは自分の控え室の('+FILTER+')を1枚選び、手札に戻す。',s)
    if m:return field('ENTER','REC_CX' if m[1] else 'REC','手牌登场可弃1'+('高潮' if m[1] else '手牌')+'，回收休息室@一张',m[2])
    m=re.fullmatch('【自】 '+HAND+'あなたは自分の控え室の('+NAME+')を1枚選び、ストック置場に置いてよい。',s)
    if m:return field('ENTER','STOCK','手牌登场可从休息室选@一张入库存',m[1])
    m=re.fullmatch('【自】 '+HAND+'あなたは([12])枚まで引き、自分の手札を1枚選び、控え室に置く。',s)
    if m:return field('ENTER','LOOT','手牌登场抽至多'+m[1]+'再弃一',value=m[1])
    if s=='【自】 '+HAND+'あなたは自分の山札を上から1枚見て、山札の上か下に置く。':
        return field('ENTER','PEEK','手牌登场看牌顶一张，放回顶部或底部')
    if s=='【自】 '+HAND+'あなたは自分の山札の上から3枚を、控え室に置いてよい。':
        return field('ENTER','MILL3','手牌登场可将牌顶3张送休息室')
    m=re.fullmatch('【自】 '+REV+'(レベル|コスト)が([012])以下なら、あなたはそのキャラを(山札の下に置いてよい。|【リバース】してよい。|ストック置場に置いてよい。そうしたら、あなたは相手のストックの下から1枚を、控え室に置く。)',s)
    if m:
        action,desc={'山札':('BOTTOM','送牌库底'),'【リ':('REVERSE','倒置'),'スト':('SWAP','入其库存，再将其库存底1张送休息室')}[m[3][:2]]
        return field('REVERSE',action+('_LV' if m[1]=='レベル' else '_COST'),'自身倒置时可将'+('等级' if m[1]=='レベル' else '费用')+'≤'+m[2]+'的战斗对手'+desc,minimum=m[2])

    use='あなたがこのカードの『助太刀』を使った時、'
    for event,when,label in [('ENTER',HAND,'手牌登场'),('ATTACK',ATK,'攻击时'),('COUNTER',use,'使用助太刀时')]:
        m=re.fullmatch('【自】 '+when+'あなたは自分の山札の上から1枚を公開する。そのカードが('+TRAIT+')のキャラなら手札に加え、あなたは自分の手札を1枚選び、控え室に置く。（そうでないなら元に戻す）',s)
        if m:return field(event,event+'_REVEAL',label+'公开牌顶1，若为@角色，加入手牌再弃1，否则放回原处',m[1])
    if s=='【自】 '+use+'あなたは自分の山札を上から1枚見て、山札の上か下に置く。':
        return field('COUNTER','COUNTER_PEEK','使用助太刀时看顶一，放回顶部或底部')
    for amount,level,op in [(1000,1,'B1000'),(2000,1,'BACKUP:2000'),(2500,2,'B2500'),(3000,2,'BACKUP:3000')]:
        fee='' if amount==1000 else '(1) '
        if s==f'【起】【カウンター】 助太刀{amount} レベル{level} ［{fee}手札のこのカードを控え室に置く］ （あなたは自分のフロントアタックされているキャラを1枚選び、そのターン中、パワーを＋{amount}）':
            return 'BACKUP',op
    m=re.fullmatch(r'【自】［\(([1-3])\) 手札を([12])枚控え室に置く］ '+ATK+PAY+'相手に([1-4])ダメージを与える。（ダメージキャンセルは発生する）',s)
    if m:return field('ATTACK','BURN'+m[2],'攻击时可付'+m[1]+'费弃'+m[2]+'手牌，给对方'+m[3]+'点可取消伤害',minimum=m[1],value=m[3])
    m=re.fullmatch('【自】 '+ATK+'(?:クライマックス|CX)置場に(赤|青|黄|緑)の(?:クライマックス|CX)があるなら、あなたは1枚引き、自分の手札を1枚選び、控え室に置く。',s)
    if m:return field('ATTACK','CX_LOOT','攻击时己方有'+m[1]+'色高潮，抽1弃1',value='赤青黄緑'.index(m[1]))
    m=re.fullmatch('【自】 '+HAND[:-1]+'かアタックした時、あなたは自分の('+FILTER+')'+SELECT+P+'。',s)
    if m:return field('BOTH','BOTH_GIVE','手牌登场或攻击时，己方@一人本回合力量 +'+m[2],m[1],value=m[2])
    m=re.fullmatch(r'【自】［\(1\) 手札を1枚控え室に置く］ このカードが手札から舞台に置かれた時かアタックした時、'+PAY+'あなたは自分の山札を見て('+FILTER+')を1枚まで選んで相手に見せ、手札に加え、その山札をシャッフルする。',s)
    if m:return field('BOTH','BOTH_SEARCH','手牌登场或攻击时，可付1费弃1检索@至多1张展示入手洗牌',m[1])
    m=re.fullmatch('【自】［手札を1枚控え室に置く］ '+HAND+PAY+'あなたは自分の山札を見て('+FILTER+')を1枚まで選んで相手に見せ、手札に加え、その山札をシャッフルする。',s)
    if m:return field('ENTER','SEARCH','手牌登场可弃1检索@至多1张展示入手洗牌',m[1])
    m=re.fullmatch(r'【自】［\(1\) 手札の(?:CX|クライマックス)を1枚控え室に置く］ '+HAND+PAY+'あなたは自分の控え室の(?:CX|クライマックス)を1枚選び、手札に戻す。',s)
    if m:return field('ENTER','CX_SWAP','手牌登场可付1费弃1高潮，回收休息室1高潮')
    m=re.fullmatch('【起】［手札を1枚控え室に置き、このカードを控え室に置く］ あなたは自分の控え室の('+FILTER+')を1枚選び、手札に戻す。',s)
    if m:return field('ACT','SAC_REC','启动弃1手牌自身入休息室，回收休息室@一张',m[1])
    m=re.fullmatch('【自】 '+HAND+'あなたは自分のクロック置場の('+FILTER+')を1枚選び、山札の下に置いてよい。',s)
    if m:return field('ENTER','CLOCK_BOTTOM','手牌登场可选己方时计@一张送牌库底',m[1])
    if s=='【自】 '+HAND+'あなたは自分のキャラを1枚選び、そのターン中、次の能力を与える。『【永】 このカードのバトル中、相手は『助太刀』を手札からプレイできない。』':
        return field('ENTER','BAN_BACKUP','手牌登场，己方一人本回合战斗中对方不可打出助太刀')
    if s=='【自】［手札を1枚控え室に置く］ '+HAND+PAY+'相手は自分の山札の上から8枚を、控え室に置く。':
        return field('ENTER','MILL_FOE','手牌登场可弃1，对方牌顶8张送休息室')
    m=re.fullmatch('【自】 '+HAND+'あなたは自分の山札を上から([1-4])枚まで見て、カードを1枚まで選び、手札に加え、残りのカードを控え室に置き、自分の手札を1枚選び、控え室に置く。',s)
    if m:return field('ENTER','LOOK_DROP','手牌登场看顶至多'+m[1]+'取任意至多1余弃，再弃1手牌',value=m[1])

# Some recognized clauses cannot yet form a complete executable program.
# Keep them out even if a new surrounding clause would start matching.
approved=set('MIN EACH REST AURA BOND SUPPORT ALLY_ATTACK ENTER_GIVE REC COUNTER_REVEAL ENTER_OTHER SEARCH BOTH_SEARCH EARLY SELF CLOCK_BOTTOM BOTH_GIVE LOOK_DROP BAN_BACKUP REST_HEAL BURN2 CX_SWAP STOCK REVERSE_LV SAC_REC ATTACK_OTHER ATTACK_REVEAL CX_LOOT ATK_EACH REC_CX ENTER_SELF ATTACK_GIVE'.split())
approved_legacy=set('ENCORE_HAND HEAL_TOP CENTER:3000 NO_SIDE ACT_SAC_BOUNCE BACKUP:2000 ASSIST:500 BOTTOM_OVER B2500'.split())

def build(cards, old):
    fields,prints={},{}
    for r in cards:
        if r['id'] in old or r['type']!='キャラ' or r.get('factsOnly'):continue
        lines=r['jp'].split('\n')
        if not 1<=len(lines)<=3 or any(type(r.get(k))!=int for k in ['level','cost','power','soul']):continue
        ops=[clause(x) for x in lines]
        if not all(ops) or len(set(x[0] for x in ops))!=len(lines):continue
        if any((x[2][0] not in approved if len(x)==4 else x[1] not in approved_legacy) for x in ops):continue
        groups={x[0] for x in ops}
        if 'BOTH' in groups and ('ENTER' in groups or 'ATTACK' in groups):continue
        if 'COUNTER' in groups or 'BACKUP' in groups:
            if groups!={'COUNTER','BACKUP'}:continue
            ops.sort(key=lambda op:op[0]!='BACKUP')
            if r['level']!=(1 if ops[0][1] in ('B1000','BACKUP:2000') else 2):continue
        program=';'.join(x[1] for x in ops)
        if not program or len(program)>120:raise ValueError(program)
        for x in ops:
            if len(x)==4 and fields.setdefault(x[1],x[2:])!=x[2:]:raise ValueError('collision')
        prints[r['id']]=[sha(r['jp'].encode()),program,signature(r,program)]
    return dict(fields=fields,prints=prints)

if __name__=='__main__':
    data=build(*inputs(Path(sys.argv[1]),Path(sys.argv[2])))
    print('prints',len(data['prints']),'ops',len(data['fields']))
    from collections import Counter
    print(Counter(v[0][0] for v in data['fields'].values()))
    if len(sys.argv)==4:
        Path(sys.argv[3]).write_text(json.dumps(data,ensure_ascii=False,indent=1,sort_keys=True)+'\n','utf8')
