#!/usr/bin/env python3
"""R209: counts the design numbers typed into the app's code, so untidiness can be measured and can only go down.
Run from the project folder: python3 tools/design_audit.py
It prints how many different corner roundings, text sizes, timings, easings and hand-typed colours the app uses,
and how much of its spacing sits on the 4 dp grid. Baseline (lab 318, 15 Nov 2026) is at the bottom."""
import re, glob, collections
C = collections.Counter
D = 'app/src/main/java/io/github/dakingeman/browserlab/'
skip = {'Tune.kt', 'Logo.kt', 'SvgPath.kt', 'Badges.kt', 'Design.kt'}          # the lab panel, generated shapes, Inlay's badges
src = {f.split('/')[-1]: open(f).read() for f in glob.glob(D + '*.kt') if f.split('/')[-1] not in skip}
allsrc = '\n'.join(src.values())

def dist(pats):
    c = C()
    for s in src.values():
        for p in pats:
            for m in re.finditer(p, s):
                try: c[float(m.group(1))] += 1
                except ValueError: pass
    return c

def show(name, c): print('%-22s %3d different, %4d uses:  %s' % (name, len(c), sum(c.values()), '  '.join('%g' % k for k in sorted(c))))

look = {t.upper() for t in re.findall(r'0x([0-9A-Fa-f]{8})', src['MenuLook.kt'])}
cols = C(m.group(1).upper() for m in re.finditer(r'0x([0-9A-Fa-f]{8})\b', allsrc))
loose = [k for k in cols if k not in look]
print('colours: %d named in Look, %d typed in by hand (%d of them white at some strength)' % (len(look), len(loose), sum(1 for k in loose if k.endswith('FFFFFF') and k[:2] not in ('FF', '00'))))
show('corner roundings (dp)', dist([r'cornerRadius\s*=\s*(\d+(?:\.\d+)?)f?\s*\*\s*dp', r'drawRoundRect\([^;]*?,\s*(\d+(?:\.\d+)?)f\s*\*\s*dp,\s*\d', r'rad\s*=\s*(\d+(?:\.\d+)?)f\s*\*\s*dp', r'radius\s*=\s*(\d+(?:\.\d+)?)f?\s*\*\s*dp']))
show('text sizes (sp)', dist([r'textSize\s*=\s*(\d+(?:\.\d+)?)f\b', r'\btext\([^,\n]*,\s*(\d+(?:\.\d+)?)f', r'(\d{2}(?:\.\d+)?)f\s*\*\s*sp\b', r'(\d{2}(?:\.\d+)?)f\s*\*\s*resources\.displayMetrics\.scaledDensity']))
show('timings (ms)', dist([r'setDuration\((\d+)L?\)', r'duration\s*=\s*(\d+)L?\b']))
ease = C(m.group(0) for m in re.finditer(r'(DecelerateInterpolator\([^)]*\)|AccelerateInterpolator\([^)]*\)|AccelerateDecelerateInterpolator\(\)|PathInterpolator\([^)]*\)|OvershootInterpolator\([^)]*\)|LinearInterpolator\(\))', allsrc))
print('%-22s %3d different: %s' % ('easings', len(ease), ', '.join('%s x%d' % kv for kv in ease.most_common())))
dp = dist([r'(?<![\w.])(\d+(?:\.\d+)?)f?\s*\*\s*dp\b', r'\bdp\((\d+(?:\.\d+)?)f?\)'])
on4 = sum(v for k, v in dp.items() if k % 4 == 0); tot = sum(dp.values())
print('%-22s %d of %d on the 4 dp grid (%d %%)' % ('sizes and gaps (dp)', on4, tot, round(100 * on4 / tot)))
alphas = C(m.group(1) for m in re.finditer(r'alpha = (?:if \([^)]*\) [\d.f]+ else )?(0\.\d+)f', allsrc))
print('%-22s %3d different: %s' % ('dim strengths', len(alphas), '  '.join(sorted(alphas))))
# Baseline, lab 318: colours 26 named + 25 by hand (11 white strengths) · corners 19 · text sizes 8 · timings 12 · easings 6 · grid 49 %
