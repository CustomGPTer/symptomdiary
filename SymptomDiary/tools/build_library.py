import re, sys, pathlib
here = pathlib.Path(__file__).parent
KINDS = "head eye ear nose throat mouth cough breath heart stomach bowel urine pain back nerve weak swell move skin energy temp sleep mood think period sexual preg bleed dizzy general".split()
PARTS = "scalp forehead temple eye ear nose cheek mouth jaw throat neck shoulder upperarm armpit elbow forearm wrist hand finger chest upperbelly belly lowerbelly side groin genitals hip thigh knee shin calf ankle foot toe heel upperback midback lowerback buttock whole".split()
rows, seen, order = [], {}, []
def slug(s): return re.sub(r'[^a-z0-9]+', '_', s.lower().replace("’", "").replace("'", "").replace("é", "e").replace("è", "e")).strip('_')
def add(cat, kind, name, syn, parts):
    k = slug(name)
    if k in seen: print("DUPLICATE", name, "in", cat, "already in", seen[k]); return
    assert kind in KINDS, (kind, name)
    for p in parts: assert p in PARTS, (p, name)
    seen[k] = cat
    if cat not in order: order.append(cat)
    rows.append((k, cat, kind, name, syn, parts))
cat = kind = None
for line in (here / 'library.txt').read_text(encoding='utf-8').splitlines():
    line = line.strip()
    if line.startswith('## '):
        cat, kind = [x.strip() for x in line[3:].split(' : ')]; continue
    if not line or line.startswith('#'): continue
    m = re.search(r'\s*\{(\w+)\}', line); k = kind
    if m: k = m.group(1); line = line.replace(m.group(0), '')
    name, syn, parts = [x.strip() for x in line.split(';')]
    add(cat, k, name, syn, parts.split())

# The same feeling in different places: these follow a pattern, so they are made here rather than typed out.
JM, BN, NS, SK = "Joints and muscles", "Back and neck", "Nerves and senses", "Skin"
def many(cat, kind, items):
    for it in items:
        n, s, p = [x.strip() for x in it.split(';')]
        add(cat, kind, n, s, p.split())
many(BN, 'pain', ["Neck pain;sore neck, neck hurts;neck", "Upper back pain;sore upper back;upperback", "Middle back pain;sore mid back;midback", "Lower back pain;sore back, bad back, lumbar;lowerback", "Pain in the side;flank pain;side", "Shoulder blade pain;sore shoulder blade;upperback", "Breastbone pain;sternum pain;chest", "Collarbone pain;clavicle;shoulder"])
many(JM, 'pain', [f"{n} pain;{s};{p}" for n, s, p in [
 ("Shoulder", "sore shoulder", "shoulder"), ("Armpit", "sore armpit", "armpit"), ("Upper arm", "sore arm, arm hurts", "upperarm"), ("Elbow", "sore elbow", "elbow"), ("Forearm", "sore forearm", "forearm"), ("Wrist", "sore wrist", "wrist"), ("Hand", "sore hand", "hand"), ("Thumb", "sore thumb", "finger"), ("Finger", "sore finger", "finger"), ("Hip", "sore hip", "hip"), ("Groin", "sore groin", "groin"), ("Buttock", "sore bum cheek", "buttock"), ("Thigh", "sore thigh", "thigh"), ("Knee", "sore knee, bad knee", "knee"), ("Back of knee", "sore behind knee", "knee"), ("Shin", "sore shin", "shin"), ("Calf", "sore calf", "calf"), ("Ankle", "sore ankle", "ankle"), ("Achilles", "sore back of ankle", "heel"), ("Heel", "sore heel", "heel"), ("Foot", "sore foot", "foot"), ("Foot arch", "sore arch", "foot"), ("Ball of foot", "sore front of foot, metatarsalgia", "foot"), ("Toe", "sore toe", "toe"), ("Leg", "sore leg", "thigh calf"), ("Arm", "sore arm", "upperarm forearm")]])
many(JM, 'move', [f"{n} stiffness;stiff {n.lower()};{p}" for n, p in [("Neck", "neck"), ("Shoulder", "shoulder"), ("Elbow", "elbow"), ("Wrist", "wrist"), ("Hand", "hand"), ("Finger", "finger"), ("Hip", "hip"), ("Knee", "knee"), ("Ankle", "ankle"), ("Foot", "foot"), ("Toe", "toe")]])
many(JM, 'swell', [f"Swollen {n};puffy {n}, {n} swelling;{p}" for n, p in [("shoulder", "shoulder"), ("elbow", "elbow"), ("wrist", "wrist"), ("hands", "hand"), ("fingers", "finger"), ("knee", "knee"), ("calf", "calf"), ("feet", "foot"), ("toes", "toe"), ("arm", "upperarm forearm"), ("legs", "thigh calf")]])
many(JM, 'weak', [f"{n} weakness;weak {n.lower()};{p}" for n, p in [("Shoulder", "shoulder"), ("Wrist", "wrist"), ("Hand", "hand"), ("Finger", "finger"), ("Hip", "hip"), ("Knee", "knee"), ("Ankle", "ankle"), ("Neck", "neck")]] + ["Foot drop;foot drags, can't lift foot;foot"])
many(JM, 'pain', [f"{n} cramp;{s};{p}" for n, s, p in [("Calf", "charley horse, leg cramp at night", "calf"), ("Thigh", "cramp in thigh", "thigh"), ("Foot", "cramp in foot", "foot"), ("Toe", "toes curl", "toe"), ("Hand", "writer's cramp", "hand"), ("Arm", "cramp in arm", "upperarm forearm"), ("Buttock", "cramp in bum", "buttock"), ("Rib", "stitch", "side")]])
many(JM, 'move', [f"{n} twitching;{n.lower()} twitch, {n.lower()} jumping;{p}" for n, p in [("Calf", "calf"), ("Thigh", "thigh"), ("Arm", "upperarm"), ("Hand", "hand"), ("Thumb", "finger"), ("Foot", "foot")]])
many(JM, 'move', [f"Clicking {n};{n} cracks, popping {n};{p}" for n, p in [("shoulder", "shoulder"), ("hip", "hip"), ("knee", "knee"), ("ankle", "ankle"), ("wrist", "wrist"), ("elbow", "elbow")]])
P2 = [("arm", "upperarm forearm"), ("shoulder", "shoulder"), ("hands", "hand"), ("fingers", "finger"), ("thigh", "thigh"), ("lower leg", "shin calf"), ("feet", "foot"), ("toes", "toe"), ("back", "upperback lowerback"), ("scalp", "scalp")]
many(NS, 'nerve', [f"Numbness in the {n};numb {n}, dead {n};{p}" for n, p in P2] + [f"Tingling in the {n};pins and needles {n};{p}" for n, p in P2])
many(NS, 'nerve', [f"Burning in the {n};burning {n};{p}" for n, p in [("hands", "hand"), ("feet", "foot"), ("thigh", "thigh"), ("back", "upperback lowerback"), ("shoulder", "shoulder"), ("arm", "upperarm forearm"), ("lower leg", "shin calf"), ("toes", "toe")]])
S2 = [("face", "cheek forehead"), ("neck", "neck"), ("chest", "chest"), ("stomach", "belly"), ("back", "upperback lowerback"), ("arms", "upperarm forearm"), ("hands", "hand"), ("legs", "thigh shin calf"), ("feet", "foot"), ("groin", "groin"), ("armpits", "armpit")]
many(SK, 'skin', [f"Itchy {n};{n} itching;{p}" for n, p in S2] + [f"Rash on the {n};spots on {n};{p}" for n, p in S2])
many(SK, 'skin', [f"Dry skin on the {n};flaky {n};{p}" for n, p in [("face", "cheek forehead"), ("hands", "hand"), ("legs", "shin calf"), ("feet", "foot heel"), ("elbows", "elbow")]])
many(SK, 'temp', [f"Sweaty {n};{n} sweating;{p}" for n, p in [("hands", "hand"), ("feet", "foot"), ("armpits", "armpit"), ("face", "forehead cheek")]])
many(SK, 'swell', [f"Lump on the {n};bump on {n};{p}" for n, p in [("back", "upperback lowerback"), ("arm", "upperarm forearm"), ("leg", "thigh calf"), ("wrist", "wrist"), ("hand", "hand"), ("foot", "foot"), ("shoulder", "shoulder")]])
out = here.parent / 'app/src/main/assets/symptoms.tsv'
with open(out, 'w', encoding='utf-8') as f:
    for r in rows: f.write('\t'.join([r[0], str(order.index(r[1])), r[2], r[3], r[4], ' '.join(r[5])]) + '\n')
(here.parent / 'app/src/main/assets/categories.txt').write_text('\n'.join(order) + '\n', encoding='utf-8')
print(len(rows), 'symptoms in', len(order), 'categories')
import collections
c = collections.Counter(r[1] for r in rows); print(', '.join(f'{k} {v}' for k, v in c.items()))
