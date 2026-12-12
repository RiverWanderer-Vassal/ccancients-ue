# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Convert the scenarios of the Commands & Colors: Ancients VASSAL module (v4.3.34) into CCA UE scenario text files.

python3 -I cca_to_ue.py [--dec DIR] [--build buildFile.xml] [--out DIR] [code ...]

Reads the decoded saves (<dec>/<code>.txt: decoded savedGame text; <dec>/<code>.jsonl: one JSON line per piece,
traits outermost first, BasicPiece last) and writes <out>/<code>.txt, <out>/<code>.notes.txt and <out>/catalogue.tsv.
The standard 13 x 9 board and the EPIC 26 x 9 board are converted; empty templates are listed as skipped.
Anything the converter cannot encode is written as a '# TODO' line for a human to finish.

Conventions worked out from the module (see the report that came with this tool):
- hexes: row r (1 = top) at y = 141 + 116 (r-1); odd rows 13 hexes from x = 109, even rows 12 hexes from x = 175, 132.5 apart.
  Hexes are pointy-topped, so the six sides are NE E SE SW W NW.
- a 'rotate;6;...' trait's state k turns the tile k x 60 degrees CLOCKWISE on screen (checked: river tiles join up
  across all saves with this sense, 2275 joins against 1517 for the other sense).
- 'river: c,r <image> <k>' keeps that VASSAL k (clockwise steps) as is.
- ramparts: the fortified (front) sides are the ones on the crenellated side of the wall drawn on the tile; at k = 0
  rampart.png fronts NW NE, rampart_corner.png W NW NE (its convex side) and 'Rampart Inner.png' NE (the side
  its L shape encloses).
"""
import sys, os, re, json, html, math
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict, OrderedDict

DEC = '/home/claude/work/cca/dec'
BUILD = '/home/claude/dl/vmod/x/buildFile.xml'
OUT = '/home/claude/work/cca/scen'

COLS, ROWS = 13, 9
Y0, DY, XO, XE, DX = 141, 116, 109, 175, 132.5
OFFBOARD_X = 2200
OFF_HEX = 45          # further than this from every hex centre = parked beside the board
SIDES = ['NE', 'E', 'SE', 'SW', 'W', 'NW']   # clockwise
SIDE_ORDER = {'TOP': 0, 'BOTTOM': 1}

def hex_centre(c, r):
    return ((XO if r % 2 else XE) + DX * (c - 1), Y0 + DY * (r - 1))

def on_board(c, r):
    return 1 <= r <= ROWS and 1 <= c <= (COLS if r % 2 else COLS - 1)

def nearest_hex(x, y):
    best = None
    for r in range(1, ROWS + 1):
        for c in range(1, (COLS if r % 2 else COLS - 1) + 1):
            hx, hy = hex_centre(c, r)
            d = math.hypot(hx - x, hy - y)
            if best is None or d < best[0]:
                best = (d, c, r)
    return best[1], best[2], best[0]

def turn(side, k):
    return SIDES[(SIDES.index(side) + k) % 6]

# ---------------------------------------------------------------- piece names
NATIONS = ['Imperial Roman', 'Marian Roman', 'Carthaginian', 'Cathaginian', 'Roman', 'Greek', 'Eastern', 'Barbarian',
           'Spartan', 'Allied', 'Argive', 'Pompeian', 'Caesarian']
UNIT = OrderedDict([   # piece name without nation -> (type code, flags)
    ('Light Infantry NR', ('LI', ['nr'])), ('Light Infantry', ('LI', [])),
    ('Light Bow Cavalry', ('LBC', [])), ('Light Bows', ('LB', [])), ('Light Slings', ('LS', [])),
    ('Auxilia Infantry NR', ('AX', ['nr'])), ('Auxilia Infantry Bow', ('AX', ['bow'])), ('Auxilia Infantry', ('AX', [])),
    ('Warrior Infantry', ('WR', [])), ('Medium Infantry', ('MI', [])), ('Medium Hoplites', ('MI', ['hoplite'])),
    ('Heavy Infantry', ('HI', [])), ('Light War Machine', ('LWM', [])), ('War Machine', ('WM', [])),
    ('Light Cavalry', ('LC', [])), ('Light Chariot', ('LCH', [])), ('Medium Cavalry', ('MC', [])),
    ('Cataphract Camels', ('CCM', [])), ('Camels', ('CM', [])), ('Heavy Cavalry', ('HC', [])),
    ('Heavy Cataphracts', ('HCC', [])), ('Heavy Chariot', ('HCH', [])), ('Elephant', ('EL', [])),
])
NORMAL = {'LI': 4, 'LB': 4, 'LS': 4, 'AX': 4, 'WR': 4, 'MI': 4, 'HI': 4, 'WM': 2, 'LWM': 2,
          'LC': 3, 'LBC': 3, 'MC': 3, 'HC': 3, 'HCC': 3, 'CM': 3, 'CCM': 3, 'EL': 2, 'HCH': 2, 'LCH': 3}
TERRAIN = {'Hill': 'HILL', 'Woods': 'FOREST', 'Broken Ground': 'BROKEN', 'Marsh': 'MARSH', 'Water': 'WATER',
           'Seacoast 1': 'SEACOAST', 'Seacoast 2': 'SEACOAST', 'Seacoast 3': 'SEACOAST', 'Seacoast 4': 'SEACOAST',
           'Camp': 'CAMP', 'City Wall 1': 'CITY_WALL', 'City Wall 2': 'CITY_WALL', 'City Gate 1': 'CITY_GATE',
           'City Gate 2': 'CITY_GATE', 'Buildings': 'BUILDINGS', 'Wagon Laager': 'LAAGER', 'Baggage Wagon': 'BAGGAGE',
           'River': 'RIVER', 'River Bend': 'RIVER', 'River End': 'RIVER',
           'Fordable River': 'FORDABLE_RIVER', 'Fordable River Bend': 'FORDABLE_RIVER'}
RIVER_TILES = {'River', 'River Bend', 'River End', 'Fordable River', 'Fordable River Bend',
               'Seacoast 1', 'Seacoast 2', 'Seacoast 3', 'Seacoast 4'}
OTHER_TILES = {'City Wall 1', 'City Wall 2', 'City Gate 1', 'City Gate 2', 'Rampart', 'Rampart Corner', 'Rampart Inner Corner'}
RAMPART_FRONT = {'Rampart': ['NW', 'NE'], 'Rampart Corner': ['W', 'NW', 'NE'], 'Rampart Inner Corner': ['NE']}
IGNORE = {'', '585', 'Banner Space', 'dicecache', 'Scenario', 'FGen Initiative', 'Player 1_TurnWidget',
          'Player 2_TurnWidget', 'P1 Hand Count Epic', 'P2 Hand Count Epic', 'Double Time', 'Mounted Charge',
          'Order Light Troops'}
# SpecialName values that are only the module's way of marking a variant, not a special unit
NOT_SPECIAL = {'no ranged', 'bow armed', 'champion', 'barbarian light chariot', 'custom', ''}
KNOWN_SPECIAL = {'sacred band', 'companions', 'immortals', 'silver shields', 'legio x', 'praetorian guard', 'skiritae',
                 'veterans', 'argive 1000'}
FOOT = {'LI', 'LB', 'LS', 'AX', 'WR', 'MI', 'HI'}

def clean_text(s):
    s = re.sub(r'<br\s*/?>', ' ', s, flags=re.I)
    s = re.sub(r'<[^>]*>', '', s)
    s = html.unescape(s).replace('\xa0', ' ')
    return re.sub(r'\s+', ' ', s).strip()

def token(s):
    return re.sub(r'\s+', '_', s.strip())

# ---------------------------------------------------------------- chooser
def chooser(build):
    """file code -> (collection, chooser entry name)"""
    out = {}
    root = ET.parse(build).getroot()
    def walk(e, path):
        for ch in e:
            if ch.tag.endswith('PredefinedSetup'):
                if ch.get('isMenu') == 'true':
                    walk(ch, path + [(ch.get('name') or '', ch.get('description') or '')])
                elif ch.get('file'):
                    code = ch.get('file')[:-5].replace(' ', '_') if ch.get('file').endswith('.vsav') else ch.get('file')
                    out[code] = (collection_name(path), ch.get('name') or '')
            else:
                walk(ch, path)
    walk(root, [])
    return out

def collection_name(path):
    names = [n for n, d in path]
    if names and names[0] == 'Official Scenarios':
        return names[-1] if len(names) > 1 else 'Official Scenarios'
    if names and names[0] == 'New Setup':
        return 'New Setup'
    # the hidden (unnamed) folder of community scenarios: one sub-menu per designer, description = designer's name
    for n, d in path:
        if n and d:
            return 'Community scenarios (commandsandcolors.net): %s (%s)' % (d, n)
    pre = next((n for n, d in path if n), '')
    return 'Community scenarios (commandsandcolors.net): %s' % pre if pre else 'Community scenarios (commandsandcolors.net)'

# ---------------------------------------------------------------- notes
BULLET = re.compile(r'^\s*(?:[•·>\*\-–]\s*)+')
HEADER_RULES = re.compile(r'^\s*(special (scenario )?rules?)\s*:?\s*(.*)$', re.I)
HEADER_VICTORY = re.compile(r'^\s*victory( conditions)?\s*(?::\s*(.*)|\s+(\d.*))?$', re.I)
HEADER_STOP = re.compile(r'^\s*(historical background|vassal notes?:?)\s*$', re.I)
CARDS = re.compile(r'(\d+)\s*\*?\s*(?:\(\d+\)\s*)?(?:command\s+)?cards|command(?:\s+cards)?\s*:?\s*(\d+)', re.I)
LEADER = re.compile(r'^(?:leader[sy]?|commanders?)\s*(?::\s*(.*)|\s+(.*))$', re.I)
DROP_LINE = re.compile(r'^\s*page link\s*:', re.I)

def notes_lines(raw):
    raw = raw.replace('\u2028', '|').replace('\r', '').replace('|\n', '|').replace('\n', '|')
    raw = raw.rstrip('\\').rstrip()
    lines = [l.rstrip('\\').strip() for l in raw.split('|')]
    return [l for l in lines if not DROP_LINE.match(l)]

def blocks_of(lines):
    bl, cur = [], []
    for l in lines:
        if l.strip() == '':
            if cur: bl.append(cur); cur = []
        else:
            cur.append(l)
    if cur: bl.append(cur)
    return bl

def parse_notes(raw):
    lines = notes_lines(raw)
    # locate the main sections
    i_vic = next((i for i, l in enumerate(lines) if HEADER_VICTORY.match(BULLET.sub('', l)) and len(l) < 40), None)
    i_rules = next((i for i, l in enumerate(lines) if HEADER_RULES.match(BULLET.sub('', l)) and len(l) < 60), None)
    end_wc = i_vic if i_vic is not None else (i_rules if i_rules is not None else len(lines))
    i_wc = max((i for i, l in enumerate(lines[:end_wc]) if re.match(r'^\s*war council\s*:?\s*$', l, re.I)), default=None)
    start_wc = i_wc + 1 if i_wc is not None else 0
    armies = []
    cur = None
    def info_line(l, a):
        m = LEADER.match(l)
        if m: a['leader'] = (m.group(1) or m.group(2) or '').strip().rstrip('.'); a['has_leader'] = True; return True
        m = CARDS.search(l) or re.search(r'take\s+(\d+)', l, re.I)
        if m:
            if a['cards'] is None: a['cards'] = int(m.group(1) or m.group(2))
            if re.search(r'move[sd]?\s+first', l, re.I): a['first'] = True
            return True
        if re.search(r'move[sd]?\s+first', l, re.I): a['first'] = True; return True
        return False
    for raw_l in lines[start_wc:end_wc]:
        l = BULLET.sub('', raw_l).strip()
        if not l: continue
        if HEADER_STOP.match(l): cur = None; continue
        mh = re.match(r'^([^:]{2,40}):\s*(.*\b(cards?|first)\b.*)$', l, re.I)
        inline_header = mh and not re.match(r'^\s*(leader[sy]?|commanders?|command( cards)?|take|cards?)\s*$', mh.group(1), re.I)
        if cur is not None and not inline_header and info_line(l, cur): continue
        if cur is not None and (l.startswith('(') or (l.endswith(')') and '(' not in l)):
            continue   # '(Use Persian light tan blocks)' or the wrapped end of one: part of the header
        # a header line: 'Army: X', 'X Army', 'X Army (use Y blocks)', or 'ROMAN: 6 cards, move first'
        m = mh if inline_header else None
        new = {'header': '', 'leader': '', 'cards': None, 'first': False}
        if m:
            new['header'] = m.group(1).strip(); info_line(m.group(2), new)
        else:
            if cur is not None and not cur['leader'] and cur['cards'] is None:
                cur['header'] = re.sub(r'^army\s*:\s*', '', l, flags=re.I); continue   # still in a header / preamble
            new['header'] = re.sub(r'^army\s*:\s*', '', l, flags=re.I)
        cur = new; armies.append(cur)
    armies = [a for a in armies if a['leader'] or a['cards'] is not None]
    # blank-line separated army blocks (the usual layout): header first, a plain second line is the leader
    good = []
    for b in blocks_of(lines[start_wc:end_wc]):
        bb = [BULLET.sub('', l).strip() for l in b]
        bb = [l for l in bb if l and not HEADER_STOP.match(l)]
        a = {'header': '', 'leader': '', 'cards': None, 'first': False}
        seen_info = False
        for l in bb:
            mh = re.match(r'^([^:]{2,40}):\s*(.*\b(cards?|first)\b.*)$', l, re.I)
            if not a['header'] and mh and not LEADER.match(l) and not re.match(r'^\s*(command( cards)?|take|cards?)\s*$', mh.group(1), re.I):
                a['header'] = mh.group(1).strip(); info_line(mh.group(2), a); seen_info = True; continue
            if info_line(l, a): seen_info = True; continue
            if l.startswith('(') or (l.endswith(')') and '(' not in l): continue
            if not a['header']: a['header'] = re.sub(r'^army\s*:\s*', '', l, flags=re.I); continue
            if not seen_info and not a.get('has_leader') and re.search(r'\b(army|tribes?|force)\b|^[A-Z][a-z]+s$', a['header'], re.I):
                a['leader'] = l.rstrip('.'); a['has_leader'] = True; continue
            # anything else is a wrapped continuation of the previous line
        if a['leader'] or a['cards'] is not None: good.append(a)
    if len(good) >= 2 and all(a['header'] for a in good): armies = good
    banners = None; vic_extra = []; banner_counts = []
    if i_vic is not None:
        mv = HEADER_VICTORY.match(BULLET.sub('', lines[i_vic]))
        rest = mv.group(2) or mv.group(3) or ''
        stop = i_rules if i_rules is not None and i_rules > i_vic else len(lines)
        seg = [rest] + lines[i_vic + 1:stop]
        for l in seg:
            l2 = BULLET.sub('', l).strip()
            if not l2: continue
            if HEADER_STOP.match(l2): break
            for mb in re.finditer(r'(\d+)\s*\*?\s*(?:\(\d+\)\s*)?(?:victory\s+)?banners?\b', l2, re.I):
                banner_counts.append(int(mb.group(1)))
            m = re.match(r'^(\d+)\s*\*?\s*(?:\(\d+\)\s*)?(victory\s+)?banners?\b\.?\s*(.*)$', l2, re.I)
            if m and banners is None:
                banners = int(m.group(1))
                if m.group(3): vic_extra.append(l2)
            else:
                vic_extra.append(l2)
        if len(set(banner_counts)) > 1:
            banners = None   # different counts per side, or a conditional count: left to a human
        if vic_extra and len(seg) > 6 and i_rules is None:
            vic_extra = vic_extra[:6]
    rules_lines = []
    if i_rules is not None:
        first = HEADER_RULES.match(BULLET.sub('', lines[i_rules])).group(3)
        seg = ([first] if first else []) + lines[i_rules + 1:]
        for l in seg:
            if HEADER_STOP.match(BULLET.sub('', l)): break
            rules_lines.append(l)
    rules = paragraphs(rules_lines)
    rules = [r for r in rules if r.lower().rstrip('.') not in ('none', 'no special rules')]
    vic_rules = paragraphs(vic_extra) if vic_extra else []
    victory = ''
    if i_vic is not None:
        victory = ' / '.join(BULLET.sub('', l).strip() for l in seg if BULLET.sub('', l).strip())
    return dict(armies=armies, banners=banners, rules=vic_rules + rules, lines=lines, victory=victory)

def paragraphs(lines):
    """one item per paragraph or per bullet; wrapped lines are joined"""
    items, cur = [], []
    def flush():
        if cur:
            t = re.sub(r'\s+', ' ', ' '.join(cur)).strip()
            if t: items.append(t)
            cur.clear()
    for l in lines:
        if not l.strip():
            flush(); continue
        if BULLET.match(l) and BULLET.sub('', l).strip():
            flush(); cur.append(BULLET.sub('', l).strip())
        else:
            cur.append(l.strip())
    flush()
    return items

# ---------------------------------------------------------------- one save
def load_save(code, dec):
    txt = open(os.path.join(dec, code + '.txt'), encoding='utf-8', errors='replace').read()
    notes = re.findall(r'\x1bNOTES\t(.*?)\x1b', txt, re.S)
    gp = dict(re.findall(r'GlobalProperty\t;([^;]*);([^;]*);', txt))
    pieces = []
    for line in open(os.path.join(dec, code + '.jsonl'), encoding='utf-8'):
        p = json.loads(line); tr = p['traits']
        base_t = tr[-1][0].split(';'); st = tr[-1][1].split(';')
        if not tr[-1][0].startswith('piece;') or len(base_t) < 5 or not st or st[0] != 'Main Map': continue
        try: x, y = int(st[1]), int(st[2])
        except (ValueError, IndexError): continue
        img = base_t[3].strip(); name = base_t[4].split('/')[0]
        d = dict(name=name, img=img, x=x, y=y, rot=0, marks={}, props={}, labels={}, layers=[], ps=None)
        for t, s in tr:
            f = t.split(';')
            if f[0] == 'rotate':
                try: d['rot'] = int(s or 0) % 6
                except ValueError: pass
            elif f[0] == 'mark' and len(f) > 1: d['marks'][f[1]] = s
            elif f[0] == 'PROP' and len(f) > 1: d['props'][f[1]] = s
            elif f[0] == 'label' and len(f) > 17: d['labels'][f[-3] or '_'] = s
            elif f[0] == 'emb2' and len(f) > 16:
                d['layers'].append((f[1], f[16].split(','), s))
            elif f[0] == 'propertysheet': d['ps'] = s
        pieces.append(d)
    return notes[0] if notes else '', gp, pieces

def layer_image(p):
    """image shown by a terrain piece whose own image is blank (picked by an emb2 layer)"""
    for nm, imgs, st in p['layers']:
        try: lv = int(st)
        except ValueError: continue
        if lv > 0 and lv <= len(imgs) and imgs[lv - 1]: return imgs[lv - 1]
    return ''

def bridge_on(p):
    return any(nm == 'Bridge' and (st.lstrip('-').isdigit() and int(st) > 0) for nm, imgs, st in p['layers'])

def geometry(pieces):
    """'standard', 'epic' or 'unknown' from where the units and terrain sit"""
    ys = [p['y'] for p in pieces if p['marks'].get('Type') in ('unit', 'leader', 'terrain') and p['x'] < OFFBOARD_X]
    allys = [p['y'] for p in pieces if p['marks'].get('Type') in ('unit', 'leader', 'terrain')]
    if not ys and not allys: return 'empty', 0
    def fit(vals, y0, dy, tol):
        return sum(1 for y in vals if abs((y - y0) - dy * round((y - y0) / dy)) <= tol and y >= y0 - tol) / max(1, len(vals))
    std = fit(ys, Y0, DY, 3) if ys else 0
    epic = fit(allys, 299, 116.5, 4)
    if epic >= 0.6 and epic > std: return 'epic', epic
    if std >= 0.6: return 'standard', std
    return 'unknown', std

def unit_kind(name):
    """piece name -> ('unit', code, flags) | ('leader',) | ('champion', flags) | ('ship',) | ('banner',) | None"""
    if name in ('Alexander', 'Caesar'): return ('leader',)
    nat = next((n for n in NATIONS if name.startswith(n + ' ')), None)
    if nat is None: return None
    rest = name[len(nat) + 1:]
    if rest == 'Leader': return ('leader',)
    if rest == 'Champion': return ('champion',)
    if rest == 'Ship': return ('ship',)
    if rest == 'Banner': return ('banner',)
    if rest in UNIT: return ('unit',) + UNIT[rest]
    return None

STANDARD_GRID = (13, 9, 141, 116, 109, 175, 2200)
EPIC_GRID = (26, 9, 299, 116.5, 111, 177, 3500)   # the v4 module's EPIC map: 26 x 9, the same hex size

def set_grid(g):
    global COLS, ROWS, Y0, DY, XO, XE, OFFBOARD_X
    COLS, ROWS, Y0, DY, XO, XE, OFFBOARD_X = g

def convert(code, dec, menus):
    """Standard and EPIC boards (the EPIC grid is switched in for EPIC saves)."""
    notes_raw, gp, pieces = load_save(code, dec)
    geo, frac = geometry(pieces)
    if geo == 'epic' and any(p['marks'].get('Type') == 'unit' for p in pieces):
        set_grid(EPIC_GRID)
        try: return convert_on_grid(code, dec, menus, 'standard')
        finally: set_grid(STANDARD_GRID)
    return convert_on_grid(code, dec, menus, None)

def convert_on_grid(code, dec, menus, force_geo):
    notes_raw, gp, pieces = load_save(code, dec)
    coll, chooser_name = menus.get(code, ('', ''))
    rep = dict(code=code, collection=coll, warn=[], unmapped=Counter(), skipped='')
    geo, frac = geometry(pieces)
    if force_geo: geo = force_geo
    if geo != 'standard':
        units = sum(1 for p in pieces if p['marks'].get('Type') == 'unit')
        rep['skipped'] = {'epic': 'EPIC board', 'empty': 'no units or terrain (template)',
                          'unknown': 'board geometry not standard (%.0f%% on grid)' % (frac * 100)}[geo]
        if geo == 'epic' and units == 0: rep['skipped'] = 'EPIC template (no units)'
        if geo == 'empty' or (units == 0 and geo != 'epic'): rep['skipped'] = 'no units (template/placeholder)'
        return None, None, rep
    if not any(p['marks'].get('Type') == 'unit' for p in pieces):
        rep['skipped'] = 'no units (template/placeholder)'
        return None, None, rep
    notes = parse_notes(notes_raw)

    # ---- title
    scen = next((p for p in pieces if p['name'] == 'Scenario'), None)
    title = clean_text(next(iter(scen['labels'].values()), '')) if scen and scen['labels'] else ''
    if not title or 'click here' in title.lower():
        title = chooser_name
    name, date = split_title(title, code)
    if not name:
        name, date2 = split_title(chooser_name, code); date = date or date2
    if not date:   # e.g. 'MARATHON - 490 BC' as the notes' first line
        for l in notes['lines'][:3]:
            n2, d2 = split_title(l, code)
            if d2: date = d2; break
    if name.isupper(): name = smart_title(name)
    ps = scen['ps'] if scen else None
    ps_cards = None
    if ps:
        m = re.match(r'\s*(\d+)/\d+~(\d+)/\d+', ps)
        if m: ps_cards = (int(m.group(1)), int(m.group(2)))

    # ---- sides from P1Army / P2Army (the module's Top / Bottom army)
    p1 = [c for c in gp.get('P1Army', '').split('|') if c]
    p2 = [c for c in gp.get('P2Army', '').split('|') if c]
    if not p1 or not p2:
        arm = [c for c in gp.get('armies', '').split('|') if c]
        p1, p2 = arm[:1], arm[1:]
        rep['warn'].append('no P1Army/P2Army, sides from "armies" %s' % gp.get('armies'))
    colour_side = {c: 'TOP' for c in p1}; colour_side.update({c: 'BOTTOM' for c in p2})

    terrain = defaultdict(list); river = []; tiles = []; ramparts = []; labels = []; units = []; leaders = []
    todo = []; far = []; offboard = []; ships = []
    # sides: P1Army / P2Army unless the units' colours say they are stale
    ucols = Counter(p['marks'].get('army', '') for p in pieces
                    if p['marks'].get('Type') == 'unit' and p['x'] < OFFBOARD_X and nearest_hex(p['x'], p['y'])[2] <= OFF_HEX)
    if not set(ucols) <= set(p1 + p2) or not (set(ucols) & set(p1)) or not (set(ucols) & set(p2)):
        rowsum = defaultdict(list)
        for p in pieces:
            if p['marks'].get('Type') == 'unit' and p['x'] < OFFBOARD_X:
                c_, r_, d_ = nearest_hex(p['x'], p['y'])
                if d_ <= OFF_HEX: rowsum[p['marks'].get('army', '')].append(r_)
        mean = {c: sum(v) / len(v) for c, v in rowsum.items()}
        arm = [c for c in gp.get('armies', '').split('|') if c]
        if set(ucols) <= set(arm) and len(arm) == 2 and len(ucols) == 2:
            np1, np2 = arm[:1], arm[1:]
        else:
            order = sorted(mean, key=lambda c: mean[c])
            np1 = [c for c in order if mean[c] < (ROWS + 1) / 2] or order[:1]
            np2 = [c for c in order if c not in np1] or order[-1:]
        rep['warn'].append('P1Army/P2Army (%s / %s) do not match the unit colours %s: sides taken as %s / %s' % (
            '|'.join(p1), '|'.join(p2), dict(ucols), '|'.join(np1), '|'.join(np2)))
        p1, p2 = np1, np2
        colour_side = {c: 'TOP' for c in p1}; colour_side.update({c: 'BOTTOM' for c in p2})
    for p in pieces:
        n = p['name']
        if p['x'] >= OFFBOARD_X: continue
        if n in IGNORE or n.endswith(' Side') or n.endswith(' Side Tournament'): continue
        c, r, dist = nearest_hex(p['x'], p['y'])
        typ = p['marks'].get('Type', '')
        if n == 'Label':
            t = clean_text(next((v for v in p['labels'].values() if v and not v.startswith('{')), ''))
            if t: labels.append(((c, r), t, dist))
            continue
        if dist > OFF_HEX:
            # parked beside the board (reserves, reinforcements, spare blocks): not part of the set-up on the map
            k = unit_kind(n)
            if k is None and n not in TERRAIN and n not in RAMPART_FRONT and n not in ('Green Marker', 'Red Marker'):
                rep['unmapped'][n] += 1
            offboard.append((p, k))
            continue
        if dist > 20:
            far.append('%s at (%d,%d) %.0f px from %d,%d' % (n, p['x'], p['y'], dist, c, r))
        if n in TERRAIN or n in RAMPART_FRONT:
            img = p['img'] or layer_image(p)
            if n in TERRAIN: terrain[TERRAIN[n]].append((c, r))
            if n in RIVER_TILES: river.append(((c, r), img.rsplit('.', 1)[0], p['rot'], n))
            if n in OTHER_TILES: tiles.append(((c, r), img.rsplit('.', 1)[0], p['rot']))
            if n in RAMPART_FRONT: ramparts.append(((c, r), [turn(s, p['rot']) for s in RAMPART_FRONT[n]]))
            if n.startswith('River') and bridge_on(p):
                terrain['BRIDGE'].append((c, r))
            t = clean_text(p['labels'].get('TextLabel', '')) if not p['labels'].get('TextLabel', '').startswith('{') else ''
            if t: labels.append(((c, r), t, 0))
            continue
        if n in ('Green Marker', 'Red Marker'):
            t = clean_text(p['labels'].get('TextLabel', ''))
            todo.append('# TODO marker: %s at %d,%d "%s"' % (n, c, r, t))
            continue
        k = unit_kind(n)
        if k is None:
            rep['unmapped'][n] += 1
            continue
        colour = p['marks'].get('army', '')
        side = colour_side.get(colour)
        art = p['img'].rsplit('.', 1)[0]
        if k[0] == 'banner':
            todo.append('# TODO banner block %s at %d,%d (a Victory Banner block on the map, e.g. marking a special unit)' % (n, c, r))
            continue
        if k[0] == 'ship':
            ships.append((n, c, r, art, side))
            continue
        if k[0] == 'leader':
            nm = p['labels'].get('LeaderName', '').strip() or (n if n in ('Alexander', 'Caesar') else n)
            leaders.append(dict(hex=(c, r), name=nm, colour=colour, side=side, art=art))
            continue
        if side is None:
            rep['warn'].append('unit %s colour %r at %d,%d not in P1Army/P2Army' % (n, colour, c, r))
        special = p['marks'].get('SpecialName', '').strip()
        unitname = p['labels'].get('UnitName', '').strip()
        if k[0] == 'champion':
            # Battle of Champions figures: medium hoplite blocks (the figure art is the hoplite image)
            code_, flags = 'MI', ['hoplite', 'champion']
        else:
            code_, flags = k[1], list(k[2])
        if special.lower() == 'no ranged' and 'nr' not in flags: flags.append('nr')
        if (special.lower() == 'bow armed' or unitname.lower() == 'bow armed') and 'bow' not in flags: flags.append('bow')
        figs = p['props'].get('Figures')
        try: figs = int(figs) if figs not in (None, '') else None
        except ValueError: figs = None
        if not (special and special.lower() not in NOT_SPECIAL) and unitname.lower() in KNOWN_SPECIAL:
            special, unitname = unitname, ''   # a free-text unit label naming one of the module's special units
        u = dict(hex=(c, r), side=side, colour=colour, code=code_, flags=flags, art=art, figs=figs, name=n,
                 special=special if special.lower() not in NOT_SPECIAL else '',
                 unitname=unitname if unitname.lower() not in ('bow armed',) and unitname.lower() != special.lower() else '')
        units.append(u)

    # ---- which side is really at the top?
    rows = defaultdict(list)
    for u in units:
        if u['side']: rows[u['side']].append(u['hex'][1])
    flip = False
    if rows['TOP'] and rows['BOTTOM']:
        mt, mb = sum(rows['TOP']) / len(rows['TOP']), sum(rows['BOTTOM']) / len(rows['BOTTOM'])
        if abs(mt - mb) < 1.0:
            rep['warn'].append('doubtful TOP/BOTTOM: mean unit rows %s %.1f, %s %.1f - kept the module\'s P1Army as TOP' % ('|'.join(p1), mt, '|'.join(p2), mb))
        elif mt > mb:
            flip = True
            rep['warn'].append('P1Army (%s) units sit below P2Army (%s) units (mean rows %.1f / %.1f): sides swapped' % ('|'.join(p1), '|'.join(p2), mt, mb))
    if flip:
        sw = {'TOP': 'BOTTOM', 'BOTTOM': 'TOP', None: None}
        for u in units: u['side'] = sw[u['side']]
        colour_side = {c: sw[s] for c, s in colour_side.items()}
        p1, p2 = p2, p1
        if ps_cards: ps_cards = (ps_cards[1], ps_cards[0])
    # leaders: the side of the unit in the same hex, else the leader's colour
    for l in leaders:
        u = next((u for u in units if u['hex'] == l['hex']), None)
        side = u['side'] if u else colour_side.get(l['colour'])
        if u and colour_side.get(l['colour']) and colour_side.get(l['colour']) != u['side']:
            rep['warn'].append('leader %s (%s) stands with a %s unit at %d,%d: side %s' % (l['name'], l['colour'], u['colour'], l['hex'][0], l['hex'][1], side))
        l['side'] = side
        if side is None: rep['warn'].append('leader %s colour %r has no side' % (l['name'], l['colour']))

    # ---- War Council blocks -> sides
    side_info = assign_armies(notes['armies'], leaders, ps_cards, flip, rep)

    # ---- rivers and the notes
    alltext = ' '.join(notes['rules'])
    river_todo, river_kind = river_rules(notes['rules'], terrain)
    if river_kind == 'FORDABLE_RIVER' and terrain['RIVER']:
        terrain['FORDABLE_RIVER'] += terrain['RIVER']; terrain['RIVER'] = []

    # ---- write
    out = []
    out.append('code: ' + code)
    out.append('collection: ' + coll)
    out.append('name: ' + name)
    out.append('date: ' + date)
    out.append('board: %d %d' % (COLS, ROWS))
    nunits = {}
    for sd, cols in (('TOP', p1), ('BOTTOM', p2)):
        si = side_info[sd]
        arts = []
        for col in cols:
            a = Counter(u['art'].split('_')[0] for u in units if u['colour'] == col and u['side'] == sd).most_common(1)
            if a: arts.append(a[0][0])
        cards = si.get('cards')
        if cards is None and ps_cards: cards = ps_cards[0 if sd == 'TOP' else 1]
        line = 'side: %s %s cards=%s%s commander=%s colour=%s art=%s' % (
            sd, token(si.get('name') or '?'), cards if cards is not None else '?', ' first' if si.get('first') else '',
            '/'.join(token(x) for x in si.get('commanders', [])) or '?', '+'.join(c.lower() for c in cols), '+'.join(arts) or '?')
        out.append(line)
        nunits[sd] = sum(1 for u in units if u['side'] == sd)
    out.append('banners: %s' % (notes['banners'] if notes['banners'] is not None else '?'))
    if notes['banners'] is None:
        rep['warn'].append('banners not a single number: %r' % notes['victory'][:80])
        todo.append('# TODO banners: ' + (notes['victory'] or 'no Victory section in the notes'))
    if not any(si.get('first') for si in side_info.values()): rep['warn'].append('no "Move First" in notes')
    for k in ('HILL', 'FOREST', 'BROKEN', 'MARSH', 'SEACOAST', 'WATER', 'RIVER', 'FORDABLE_RIVER', 'BRIDGE', 'CAMP',
              'CITY_WALL', 'CITY_GATE', 'BUILDINGS', 'LAAGER', 'BAGGAGE'):
        if terrain[k]:
            out.append('terrain: %s %s' % (k, ' '.join('%d,%d' % h for h in sorted(set(terrain[k]), key=lambda h: (h[1], h[0])))))
    for (c, r), img, rot, n in sorted(river, key=lambda t: (t[0][1], t[0][0])):
        out.append('river: %d,%d %s %d' % (c, r, img or '?', rot))
    for (c, r), img, rot in sorted(tiles, key=lambda t: (t[0][1], t[0][0])):
        out.append('tile: %d,%d %s %d' % (c, r, token(img) or '?', rot))
    for (c, r), sides in sorted(ramparts, key=lambda t: (t[0][1], t[0][0])):
        out.append('rampart: %d,%d %s' % (c, r, ' '.join(s for s in SIDES if s in sides)))
    seen = set()
    for (c, r), t, d in sorted(labels, key=lambda t: (t[0][1], t[0][0])):
        if ((c, r), t) in seen: continue
        seen.add(((c, r), t))
        out.append('label: %d,%d %s' % (c, r, t))
        if re.search(r'impass|ford|exit|steep|cliff', t, re.I):
            todo.append('# TODO label at %d,%d says "%s" - encode its effect' % (c, r, t))
    stacked = Counter(u['hex'] for u in units)
    for u in sorted(units, key=lambda u: (SIDE_ORDER.get(u['side'], 2), u['hex'][1], u['hex'][0])):
        extra = ''
        if 'champion' in u['flags']:
            extra += ' blocks=1'   # one champion piece = one block (602: 'each side takes 8 ... blocks' for its 8 champions)
        elif u['figs'] is not None and u['figs'] != NORMAL[u['code']]:
            extra += ' blocks=%d' % u['figs']
        for f in ('nr', 'bow', 'hoplite', 'champion'):
            if f in u['flags']: extra += ' ' + f
        if u['special']: extra += ' special=' + token(u['special'])
        if u['unitname']: extra += ' name=' + token(u['unitname'])
        code = 'LTC' if u['code'] == 'LCH' and re.match(r'(cath|est|grk|car)_char_lt', u['art'] or '') else u['code']   # plain light chariots (Exp 1/2 reference sheets), not barbarian
        out.append('unit: %s %s %d,%d art=%s%s' % (u['side'] or '?' + u['colour'], code, u['hex'][0], u['hex'][1], u['art'], extra))
        if 'champion' in u['flags']:
            todo.append('# TODO champion at %d,%d: Battle of Champions figure (one MH block; the module gives it no strength) - see the rules' % u['hex'])
    for l in sorted(leaders, key=lambda l: (SIDE_ORDER.get(l['side'], 2), l['hex'][1], l['hex'][0])):
        out.append('leader: %s %s %d,%d art=%s' % (l['side'] or '?', token(l['name']), l['hex'][0], l['hex'][1], l['art']))
    for t in notes['rules']:
        out.append('rule: ' + t)
    out.extend(river_todo)
    nrule_todo = 0
    for i, t in enumerate(notes['rules'], 1):
        if is_handled(t, river_kind): continue
        if '# TODO river: ' + t.strip() in river_todo: continue   # already listed as a river TODO
        out.append('# TODO rule %d: %s' % (i, t[:110] + ('...' if len(t) > 110 else '')))
        nrule_todo += 1
    for n, c, r, art, side in ships:   # ships carry no army colour: match the piece name's nation with a side name
        nat = n.rsplit(' ', 1)[0].lower()
        side = side or next((sd for sd in ('TOP', 'BOTTOM') if (side_info[sd].get('name') or '').lower().startswith(nat[:6])), '?')
        todo.append('# TODO ship %s %s at %d,%d art=%s' % (side, n, c, r, art))
    for p, k in offboard:
        side = colour_side.get(p['marks'].get('army', ''), p['marks'].get('army', '') or '-')
        what = p['name']
        if k and k[0] == 'unit':
            what = '%s %s%s' % (k[1], ' '.join(k[2]), (' blocks=%s' % p['props'].get('Figures')) if p['props'].get('Figures') not in (None, '', str(NORMAL[k[1]])) else '')
        elif k and k[0] == 'leader':
            what = 'leader ' + token(p['labels'].get('LeaderName', '') or p['name'])
        if k is None and p['name'] in ('Green Marker', 'Red Marker', 'Label'):
            what += ' "%s"' % clean_text(p['labels'].get('TextLabel', ''))
        c, r, d = nearest_hex(p['x'], p['y'])
        todo.append('# TODO off-board: %s %s art=%s at (%d,%d), %.0f px from %d,%d (reserve/reinforcement? see the rules)' % (
            side, what, (p['img'] or layer_image(p)).rsplit('.', 1)[0], p['x'], p['y'], d, c, r))
    for h, n in sorted(stacked.items(), key=lambda t: (t[0][1], t[0][0])):
        if n > 1 and not all('champion' in u['flags'] for u in units if u['hex'] == h):
            todo.append('# TODO stacked: %d units in %d,%d (a free set-up pool or staged group? see the notes)' % (n, h[0], h[1]))
    out.extend(todo)

    # ---- checks
    for h, n in stacked.items():
        if n > 1 and not all('champion' in u['flags'] for u in units if u['hex'] == h):
            rep['warn'].append('%d units in hex %d,%d' % (n, h[0], h[1]))
    lc = Counter(l['hex'] for l in leaders)
    for h, n in lc.items():
        if n > 1: rep['warn'].append('%d leaders in hex %d,%d' % (n, h[0], h[1]))
    for u in units + leaders:
        if not on_board(*u['hex']): rep['warn'].append('piece off the board at %d,%d' % u['hex'])
    if not nunits.get('TOP') or not nunits.get('BOTTOM'): rep['warn'].append('a side has no units: %s' % nunits)
    if far: rep['warn'].append('off-centre pieces: ' + '; '.join(far[:6]) + (' ...' if len(far) > 6 else ''))
    for sd in ('TOP', 'BOTTOM'):
        si = side_info[sd]
        if ps_cards and si.get('cards') is not None and si['cards'] != ps_cards[0 if sd == 'TOP' else 1]:
            rep['warn'].append('%s cards: notes %s, module start draw %s' % (sd, si['cards'], ps_cards[0 if sd == 'TOP' else 1]))
    rep.update(name=name, date=date, top=side_info['TOP'].get('name', ''), bottom=side_info['BOTTOM'].get('name', ''),
               banners=notes['banners'], n_top=nunits.get('TOP', 0), n_bottom=nunits.get('BOTTOM', 0),
               todo=sum(1 for l in out if l.startswith('# TODO')))
    notes_txt = '\n'.join(l for l in notes['lines']).strip() + '\n'
    notes_txt = re.sub(r'\n{3,}', '\n\n', notes_txt)
    return '\n'.join(out) + '\n', notes_txt, rep

def smart_title(s):
    return re.sub(r"[A-Za-z]+('[A-Za-z]+)?", lambda m: m.group(0)[0].upper() + m.group(0)[1:].lower(), s)

def split_title(t, code):
    t = clean_text(t or '')
    t = re.sub(r'^\s*\|?\s*', '', t)
    if not t: return '', ''
    m = re.match(r'^\s*([A-Za-z]*\d+\w*)\s+(.*)$', t)
    if m and (m.group(1).lower() == code.lower().split('_')[0] or re.match(r'^\d{3}$', m.group(1)) or re.match(r'^[A-Z]{2,4}\d+$', m.group(1))):
        t = m.group(2)
    date = ''
    m = re.search(r'\(([^()]*?\d[^()]*?(?:BCE?|AD|CE|B\.C\.|A\.D\.)[^()]*)\)\s*$', t)
    if m:
        date = m.group(1).strip(); t = t[:m.start()].strip()
    else:
        m = re.search(r'\s+[-–]\s+(\d[\d\s]*(?:BCE?|AD|CE|B\.C\.|A\.D\.)?)\s*$', t)
        if m: date = m.group(1).strip(); t = t[:m.start()].strip()
    return t.strip(' -:'), date

def assign_armies(armies, leaders, ps_cards, flip, rep):
    """War Council blocks -> {'TOP': info, 'BOTTOM': info}"""
    info = {'TOP': {}, 'BOTTOM': {}}
    blocks = armies[:]
    if len(blocks) > 2:
        rep['warn'].append('%d army blocks in War Council (%s): using the first two' % (len(blocks), ', '.join(b['header'] for b in blocks)))
        blocks = blocks[:2]
    if len(blocks) < 2:
        rep['warn'].append('War Council has %d army block(s)' % len(blocks))
    lnames = {sd: [l['name'].lower() for l in leaders if l['side'] == sd] for sd in ('TOP', 'BOTTOM')}
    def score(b, sd):
        s = 0
        txt = (b['leader'] + ' ' + b['header']).lower()
        for ln in lnames[sd]:
            for w in re.findall(r'[a-z]{4,}', ln):
                if w in txt and w not in ('leader', 'unknown'): s += 3; break
        for ln in lnames['BOTTOM' if sd == 'TOP' else 'TOP']:
            for w in re.findall(r'[a-z]{4,}', ln):
                if w in txt and w not in ('leader', 'unknown'): s -= 3; break
        if ps_cards and b['cards'] is not None:
            if b['cards'] == ps_cards[0 if sd == 'TOP' else 1]: s += 1
            if b['cards'] == ps_cards[1 if sd == 'TOP' else 0]: s -= 1
        return s
    order = ['TOP', 'BOTTOM']
    if len(blocks) == 2:
        keep = score(blocks[0], 'TOP') + score(blocks[1], 'BOTTOM')
        swap = score(blocks[0], 'BOTTOM') + score(blocks[1], 'TOP')
        if swap > keep: order = ['BOTTOM', 'TOP']
        elif swap == keep and flip: order = ['BOTTOM', 'TOP']
        if swap == keep:
            rep['warn'].append('War Council order could not be matched to sides by leaders/cards: listed order taken (first = %s)' % order[0])
    for sd, b in zip(order, blocks):
        nm = b['header']
        nm = re.sub(r'\(.*?\)', '', nm)
        nm = re.sub(r'^\s*army of\s+', '', nm, flags=re.I)
        nm = re.sub(r'\b(army|force)\b\s*:?', '', nm, flags=re.I).strip(' :-.')
        nm = nm.replace('Carthagian', 'Carthaginian')
        nm = re.sub(r'\s*-\s*', '-', nm)
        if nm.isupper(): nm = smart_title(nm)
        cm = [x.strip() for x in re.split(r',|\band\b|&|/', b['leader']) if x.strip()]
        info[sd] = dict(name=nm, cards=b['cards'], first=b['first'], commanders=cm)
    return info

FORD_QUAL = re.compile(r'\bonly\b|except|\bbends?\b|ford hexes|\bat the\b|\bby light\b|\blight (and|&)|mounted|partial|some of|one hex|two hexes|hexes marked|\bwhere\b|crossing', re.I)

def river_rules(rules, terrain):
    """(TODO lines, kind for the 'River' pieces: 'RIVER' or 'FORDABLE_RIVER')"""
    todo = []; kind = 'RIVER'
    has_river = bool(terrain['RIVER'] or terrain['FORDABLE_RIVER'])
    sents = []
    for r in rules:
        for s in re.split(r'(?<=[.!])\s+', r):
            if re.search(r'river|stream|ford|brook|creek|\bwadi\b', s, re.I): sents.append(s.strip())
    fordable = [s for s in sents if re.search(r'\bfordable\b|\bford\b', s, re.I) and not re.search(r'not fordable|unfordable|impassable', s, re.I)]
    imp = [s for s in sents if re.search(r'impassable|not fordable|unfordable', s, re.I)]
    if fordable and not imp and not any(FORD_QUAL.search(s) for s in fordable) and len(fordable) == 1 \
            and re.search(r'\b(river|stream|rivers|streams|brook|creek)\b', fordable[0], re.I):
        kind = 'FORDABLE_RIVER'
    else:
        for s in fordable + [s for s in imp if fordable]:
            todo.append('# TODO river: ' + s)
    if has_river and not sents and terrain['RIVER']:
        pass   # a River piece and no word about it: impassable by default
    if not has_river and fordable:
        todo.append('# TODO river: notes mention fording but no river tiles: ' + fordable[0])
    return todo, kind

def is_handled(rule, river_kind):
    """a rule fully encoded by the converter (a plain 'the river is fordable/impassable' line)"""
    t = rule.strip().lower()
    if re.fullmatch(r"(the )?([\w' ]+ )?(river|stream|rivers|streams)( is| are)( fordable| impassable)\.?", t):
        if 'fordable' in t and river_kind == 'FORDABLE_RIVER': return True
        if 'impassable' in t and river_kind == 'RIVER': return True
    return False

def main(argv):
    dec, build, out = DEC, BUILD, OUT
    codes = []
    it = iter(argv)
    for a in it:
        if a == '--dec': dec = next(it)
        elif a == '--build': build = next(it)
        elif a == '--out': out = next(it)
        else: codes.append(a)
    menus = chooser(build)
    if not codes:
        codes = sorted(f[:-6] for f in os.listdir(dec) if f.endswith('.jsonl'))
    os.makedirs(out, exist_ok=True)
    reps = []
    unmapped = Counter()
    for code in codes:
        txt, notes, rep = convert(code, dec, menus)
        reps.append(rep); unmapped.update(rep['unmapped'])
        if txt is None: continue
        with open(os.path.join(out, code + '.txt'), 'w', encoding='utf-8') as f: f.write(txt)
        np = os.path.join(out, code + '.notes.txt')   # the notes are the historical background (ccanet_history.py); never overwritten here
        if not os.path.exists(np): open(np, 'w', encoding='utf-8').close()
    with open(os.path.join(out, 'catalogue.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(['code', 'collection', 'name', 'date', 'top', 'bottom', 'banners', 'units_top', 'units_bottom', 'todo', 'skipped', 'warnings']) + '\n')
        for r in reps:
            f.write('\t'.join(str(x) for x in [r['code'], r['collection'], r.get('name', ''), r.get('date', ''), r.get('top', ''),
                                                r.get('bottom', ''), r.get('banners', '') if r.get('banners') is not None else '',
                                                r.get('n_top', ''), r.get('n_bottom', ''), r.get('todo', ''), r['skipped'],
                                                ' | '.join(r['warn']).replace('\t', ' ')]) + '\n')
    done = [r for r in reps if not r['skipped']]
    print('written %d scenarios, skipped %d' % (len(done), len(reps) - len(done)))
    for r in reps:
        if r['skipped']: print('SKIP', r['code'], r['skipped'])
    for r in done:
        for w in r['warn']: print('WARN', r['code'], w)
    for n, k in unmapped.most_common(): print('UNMAPPED', n, k)

if __name__ == '__main__':
    main(sys.argv[1:])
