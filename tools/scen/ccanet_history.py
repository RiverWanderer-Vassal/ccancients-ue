# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Historical background for each scenario, from its page on commandsandcolors.net (as CCN UE; Mark, 4 Nov 2026).

  python3 -I tools/scen/ccanet_history.py <pages dir> engine/src/ccaue/scenarios

<pages dir> holds <code>.html: for lettered codes fetched from https://www.commandsandcolors.net/ancients/maps/<code>.html
(it redirects to the scenario's page); numbered codes (base game and expansions) must be fetched from their real
addresses, listed in engine/src/ccaue/scenarios/pages.tsv (maps/<number>.html is a different page). A code with no
page in the folder keeps its notes file as it is. The pages are not kept in git (they carry forum posts). For every scenario the
text under "Historical Background", up to the War Council, becomes <code>.notes.txt, shown in the Battle Notes. A page
with no background leaves an empty notes file (the War Council and special rules are in the Battle Notes already).
"""
import html, os, re, sys

def history(page):
    t = re.sub(r'<script.*?</script>|<style.*?</style>', '', page, flags=re.S)
    i = t.find('Historical Background')
    if i < 0:
        return ''
    t = t[i + len('Historical Background'):]
    t = re.sub(r'<br\s*/?>', '\n', t)
    t = re.sub(r'</p\s*>|</div\s*>|</h\d\s*>', '\n\n', t)
    t = re.sub(r'<[^>]+>', '', t)
    t = html.unescape(t).replace('\xa0', ' ')
    out = []
    for line in t.split('\n'):
        s = line.strip()
        if s.startswith('War Council') or s.startswith('Victory') or re.fullmatch(r'\d+', s or 'x'):
            break
        out.append(s)
    text = '\n'.join(out)
    text = re.sub(r'[ \t]+', ' ', text)
    text = re.sub(r'\n{2,}', '\n\n', text).strip()
    # one paragraph per line break on the page
    paras = [p.strip() for p in re.split(r'\n+', text) if p.strip()]
    return '\n\n'.join(paras)

def main(pages, scen):
    n = empty = 0
    for f in sorted(os.listdir(scen)):
        if not f.endswith('.notes.txt'):
            continue
        code = f[:-len('.notes.txt')]
        p = os.path.join(pages, code + '.html')
        if not os.path.exists(p):
            continue
        h = history(open(p, encoding='utf-8', errors='replace').read())
        with open(os.path.join(scen, f), 'w', encoding='utf-8') as o:
            o.write(h + ('\n' if h else ''))
        n += 1
        if not h:
            empty += 1
            print('no background:', code)
    print(n, 'notes written,', empty, 'without a background')

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
