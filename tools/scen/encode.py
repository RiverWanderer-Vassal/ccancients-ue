# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Ancients game code, not LGPL.
"""Encode a scenario's special rules by hand-checked edits (CCA UE, 6 Nov 2026): add rule keys and clear the
converter's TODO lines once the engine enforces the rule.
  python3 -I tools/scen/encode.py <scenario dir> <code> [op ...]
ops:  opt=KEY        add KEY to the scenario's option: line (created if missing)
      optional=KEY   add KEY to its optional: line (rules in force only when the players choose optional rules)
      line=TEXT      add a scenario line as it is (e.g. "capture: TOP CAMP 1", "impassable: 3,4 5,6")
      done=N         remove "# TODO rule N:" (the rule is enforced); done=label:X,Y removes the label TODO at X,Y;
                     done=river|off-board|banners|ship removes those TODO lines; done=* removes every TODO line
      drop=N         remove rule N's text and its TODO (a note for the old module, not a rule of play)
"""
import re, sys

def main(d, code, ops):
    p = '%s/%s.txt' % (d, code)
    lines = open(p, encoding='utf-8').read().split('\n')
    rules = [i for i, l in enumerate(lines) if l.startswith('rule:')]
    for op in ops:
        k, v = op.split('=', 1)
        if k in ('opt', 'optional'):
            key = 'option:' if k == 'opt' else 'optional:'
            at = [i for i, l in enumerate(lines) if l.startswith(key)]
            if at:
                if v not in lines[at[0]].split():
                    lines[at[0]] += ' ' + v
            else:
                pos = rules[0] if rules else len(lines)
                lines.insert(pos, key + ' ' + v)
                rules = [i for i, l in enumerate(lines) if l.startswith('rule:')]
        elif k == 'line':
            pos = rules[0] if rules else len(lines)
            lines.insert(pos, v)
            rules = [i for i, l in enumerate(lines) if l.startswith('rule:')]
        elif k == 'done':
            if v == '*':
                lines = [l for l in lines if not l.startswith('# TODO')]
            elif v in ('river', 'off-board', 'banners', 'ship'):
                pre = '# TODO %s' % v
                n = len(lines); lines = [l for l in lines if not l.startswith(pre)]
                assert len(lines) < n, (code, op)
            elif v.startswith('label:'):
                pre = '# TODO label at %s ' % v[6:]
                n = len(lines); lines = [l for l in lines if not l.startswith(pre)]
                assert len(lines) < n, (code, op)
            else:
                pre = '# TODO rule %s:' % v
                n = len(lines); lines = [l for l in lines if not l.startswith(pre)]
                assert len(lines) < n, (code, op)
        elif k == 'drop':
            rl = [i for i, l in enumerate(lines) if l.startswith('rule:')]
            del lines[rl[int(v) - 1]]
            pre = '# TODO rule %s:' % v
            lines = [l for l in lines if not l.startswith(pre)]
            rules = [i for i, l in enumerate(lines) if l.startswith('rule:')]
        else:
            raise SystemExit('unknown op ' + op)
    open(p, 'w', encoding='utf-8').write('\n'.join(lines))

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2], sys.argv[3:])
