# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Decode VASSAL .vsav saves into the input cca_to_ue.py reads.

python3 -I vsav_decode.py OUT_DIR save.vsav [save.vsav ...]

Writes OUT_DIR/<code>.txt (the deobfuscated savedGame text) and OUT_DIR/<code>.jsonl (one JSON line per AddPiece
command: {"id": ..., "traits": [[type, state], ...]}, outermost trait first, BasicPiece last). <code> is the file name
without .vsav.
"""
import sys, os, json, zipfile

def deobfuscate(raw):
    t = raw.decode('utf-8', errors='replace') if isinstance(raw, bytes) else raw
    if not t.startswith('!VCSK'): return t
    key = int(t[5:7], 16)
    b = bytes(int(t[i:i + 2], 16) ^ key for i in range(7, len(t) - 1, 2))
    return b.decode('utf-8', errors='replace')

def tokens(s, delim, limit=0):
    """VASSAL SequenceDecoder: split on unescaped delim; '\\'+delim inside a token stands for delim.
    With limit=n, at most n tokens (the last keeps the rest, still escaped content unescaped once)."""
    out, cur, i, n = [], [], 0, len(s)
    while i < n:
        ch = s[i]
        if ch == '\\' and i + 1 < n and s[i + 1] == delim:
            cur.append(delim); i += 2; continue
        if ch == delim and (not limit or len(out) < limit - 1):
            out.append(''.join(cur)); cur = []; i += 1; continue
        cur.append(ch); i += 1
    out.append(''.join(cur))
    return out

def traits(typ, state):
    res = []
    while True:
        t = tokens(typ, '\t', 2)
        s = tokens(state, '\t', 2)
        if len(t) < 2:
            res.append([typ, state]); return res
        res.append([t[0], s[0]])
        typ, state = t[1], (s[1] if len(s) > 1 else '')

def commands(text):
    return text.split('\x1b')

def add_pieces(text):
    for c in commands(text):
        if not c.startswith('+/'): continue
        tk = tokens(c[2:], '/')
        if len(tk) < 3: continue
        yield tk[0], traits(tk[1], tk[2])

def main():
    out = sys.argv[1]; os.makedirs(out, exist_ok=True)
    for f in sys.argv[2:]:
        code = os.path.basename(f)[:-5]
        with zipfile.ZipFile(f) as z:
            text = deobfuscate(z.read('savedGame'))
        open(os.path.join(out, code + '.txt'), 'w', encoding='utf-8').write(text)
        n = 0
        with open(os.path.join(out, code + '.jsonl'), 'w', encoding='utf-8') as j:
            for pid, tr in add_pieces(text):
                j.write(json.dumps({'id': pid, 'traits': tr}) + '\n'); n += 1
        print(code, n, 'pieces')

if __name__ == '__main__':
    main()
