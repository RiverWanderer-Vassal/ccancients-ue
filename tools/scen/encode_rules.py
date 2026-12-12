# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Encode recurring CCA expansion rules in the converted scenarios.

For each scenario, a "# TODO rule N: ..." (or label / river) line whose text this script recognises is replaced by the
engine option(s) that enforce it, and the TODO line is removed. The rule's published text stays in its "rule:" line.
Lines the script does not fully recognise are left as TODO.

python3 -I tools/scen/encode_rules.py engine/src/ccaue/scenarios [--dry]
"""
import os, re, sys

D = sys.argv[1]
DRY = '--dry' in sys.argv


def sides(text):
    """Side lines: {TOP: (name, art), BOTTOM: ...}"""
    out = {}
    for m in re.finditer(r'^side: (TOP|BOTTOM) (\S+).*?art=(\S+)', text, re.M):
        out[m.group(1)] = (m.group(2).replace('_', ' '), m.group(3))
    return out


def roman_sides(sd, both):
    if both:
        return ['TOP', 'BOTTOM']
    r = [s for s, (n, a) in sd.items() if a.startswith('rom') or 'Roman' in n]
    return r


LEGION = [
    (re.compile(r'(Marius|Marian) [Ll]egion', re.I), 'MARIUS'),
    (re.compile(r'Julian [Ll]egion', re.I), 'JULIAN'),
    (re.compile(r'Imperial [Ll]egion', re.I), 'IMPERIAL'),
]
NOT_IN_EFFECT = re.compile(r'not in effect|are not|is not in effect', re.I)
# whole sentences this script can account for
FORD_ALL = re.compile(r'^(the )?(entire )?([A-Z][\w\' ]* )?(river|stream|brook)?[\w\' ]*\b(is|are) (a )?fordable( river)?'
                      r'( along (its|their) (entire )?length| in its entire length)?\.?$', re.I)
FORD_FREE = re.compile(r'fordable with no battle dice reductions', re.I)
NOT_FORD = re.compile(r'\b(is|are) (not fordable|unfordable|impass[ia]ble)\.?$', re.I)


def handle_rule_text(t, sd):
    """Returns (options, fully_handled) for a rule sentence (the TODO text after 'rule N:')."""
    opts = set()
    rest = t
    # split into sentences; every sentence must be handled
    sentences = [x.strip() for x in re.split(r'(?<=\.)\s+', t.strip()) if x.strip()]
    ok = True
    for s in sentences:
        s0 = s.rstrip('.').strip()
        done = False
        for rx, name in LEGION:
            if rx.search(s):
                if NOT_IN_EFFECT.search(s):
                    done = True
                    break
                both = bool(re.search(r'both armies|both sides|for both', s, re.I))
                rs = roman_sides(sd, both)
                if rs and re.search(r'in effect|are used|apply', s, re.I):
                    for r in rs:
                        opts.add(name + ':' + r)
                    done = True
                break
        if done:
            continue
        if re.fullmatch(r'(The )?Julius Caesar [Rr]ule is in effect( for the Romans)?', s0):
            opts |= {'LEADER_DIE:Caesar', 'LEADER_MOVE2:Caesar'}; continue
        if re.fullmatch(r'(The )?Hoplite Infantry [Rr]ule is in effect', s0):
            opts.add('HOPLITE'); continue
        if FORD_FREE.search(s):
            opts |= {'FORDABLE_RIVERS', 'FORD_NO_CAP'}; continue
        positive_ford = re.search(r'(?<!un)fordable', s, re.I) and not re.search(r'not fordable', s, re.I)
        if NOT_FORD.search(s0 + '.') and not positive_ford and re.search(r'river|stream|brook', s, re.I) and not re.search(r'only|except|bends|straight|but', s, re.I):
            continue   # rivers are impassable by default
        if FORD_ALL.match(s0) and not re.search(r'only|except|bends|straight|light', s, re.I):
            opts.add('FORDABLE_RIVERS'); continue
        ok = False
    return opts, ok


def process(path):
    text = open(path, encoding='utf-8').read()
    sd = sides(text)
    lines = text.split('\n')
    new_opts = set()
    impass = []
    keep = []
    changed = False
    for ln in lines:
        m = re.match(r'# TODO rule \d+: (.*)$', ln)
        if m and not m.group(1).endswith('...'):
            opts, ok = handle_rule_text(m.group(1), sd)
            if ok:
                new_opts |= opts; changed = True; continue
        elif m and m.group(1).endswith('...'):
            # truncated: use the full text from the matching rule: line
            stem = m.group(1)[:-3]
            full = next((l[6:] for l in lines if l.startswith('rule: ') and l[6:].startswith(stem)), None)
            if full:
                opts, ok = handle_rule_text(full, sd)
                if ok:
                    new_opts |= opts; changed = True; continue
        m = re.match(r'# TODO label at (\d+,\d+) says "(Impassable|IMPASSABLE|Impassible|impassable)" - encode its effect$', ln)
        if m:
            impass.append(m.group(1)); changed = True; continue
        m = re.match(r'# TODO river: (.*)$', ln)
        if m:
            opts, ok = handle_rule_text(m.group(1), sd)
            if ok:
                new_opts |= opts; changed = True; continue
        keep.append(ln)
    if not changed:
        return None
    # insert option / impassable lines before the first rule:/TODO line
    at = next((i for i, l in enumerate(keep) if l.startswith('rule:') or l.startswith('# TODO')), len(keep))
    add = []
    if new_opts:
        add.append('option: ' + ' '.join(sorted(new_opts)))
    if impass:
        add.append('impassable: ' + ' '.join(impass))
    keep[at:at] = add
    out = '\n'.join(keep)
    if not DRY:
        open(path, 'w', encoding='utf-8').write(out)
    return new_opts, impass, out.count('# TODO')


n = ready = 0
for f in sorted(os.listdir(D)):
    if not f.endswith('.txt') or f.endswith('.notes.txt'):
        continue
    r = process(os.path.join(D, f))
    if r:
        n += 1
        if r[2] == 0:
            ready += 1
        print(f, sorted(r[0]), r[1], 'TODO left', r[2])
print('changed', n, 'now ready', ready)
