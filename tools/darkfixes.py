import re
# R141: turns Dark Reader's per-site fixes (src/config/dynamic-theme-fixes.config, MIT) into a small JSON Thimble can look up
# by site. Run when updating the fixes: python3 tools/darkfixes.py <path to dynamic-theme-fixes.config>
import sys, json, re, os
src = open(sys.argv[1], encoding='utf-8').read()
blocks = re.split(r'\n=+\n', src)
CMDS = {'INVERT': 'i', 'CSS': 'c', 'IGNORE INLINE STYLE': 's', 'IGNORE IMAGE ANALYSIS': 'm', 'IGNORE CSS URL': 'x'}
out = []
for b in blocks:
    lines = b.strip('\n').split('\n')
    urls, cur, e = [], None, {}
    for ln in lines:
        t = ln.strip()
        if t in CMDS: cur = CMDS[t]; e.setdefault(cur, [] if cur != 'c' else ''); continue
        if cur is None:
            if t: urls.append(t)
            continue
        if cur == 'c': e['c'] += ln + '\n'
        elif t: e[cur].append(t)
    if not urls: continue
    e['u'] = urls
    if 'c' in e: e['c'] = e['c'].strip()
    out.append(e)
assert out[0]['u'] == ['*'], 'first block must be the common fixes'
# R144: the common fixes make every placeholder half visible (opacity 0.5). Sites that hide a placeholder on purpose
# (GitHub shows a label in its place) then show both on top of each other. Thimble leaves placeholders as the site made them.
out[0]['c'] = re.sub(r'::placeholder\s*\{\s*opacity:\s*0\.5\s*!important;\s*\}\s*', '', out[0].get('c', ''))
# index: the site's last two labels (three for co.uk-style names) -> entries
def key(p):
    p = re.sub(r'^[a-z]+://', '', p).split('/')[0].lstrip('*.').removeprefix('www.')
    parts = [x for x in p.split('.') if x and x != '*']
    if len(parts) >= 3 and parts[-2] in ('co', 'com', 'org', 'net', 'ac', 'gov', 'or', 'ne') and len(parts[-1]) == 2: return '.'.join(parts[-3:])
    return '.'.join(parts[-2:])
idx = {}
for n, e in enumerate(out[1:], 1):
    for u in e['u']:
        if u.startswith('/'): continue          # the few regular-expression patterns are left out
        idx.setdefault(key(u), []).append(n)
dst = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/assets/darkfixes.json')
json.dump({'e': out, 'k': {k: sorted(set(v)) for k, v in idx.items()}}, open(dst, 'w', encoding='utf-8'), separators=(',', ':'))
print(len(out), 'blocks,', len(idx), 'sites,', os.path.getsize(dst), 'bytes')
