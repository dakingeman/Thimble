#!/usr/bin/env python3
"""
R225: lists every hand-typed design number in Thimble's Kotlin, grouped by function, so a screen can be put on the
rulebook in one pass instead of reading code by eye. Same patterns as NotesRulebookTest / DesignAuditTest.

  python3 tools/rulebook_scan.py                 # a summary: hand-typed sizes per function, worst first
  python3 tools/rulebook_scan.py quick dark      # every hit in functions whose name contains one of the words
  python3 tools/rulebook_scan.py --text          # every text size that is not 12, 14, 16, 20 or 24, with its line
"""
import re, sys, os, collections

SRC = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "java", "io", "github", "dakingeman", "browserlab")
SKIP = {"Tune.kt", "Logo.kt", "SvgPath.kt", "Badges.kt", "Design.kt"}
SIZE = re.compile(r"\b\d+(?:\.\d+)?f? \* (?:dp|sp)\b|\* dp\.toInt\(\)")
TEXT = re.compile(r"textSize\s*=\s*(\d+(?:\.\d+)?)f\b|\btext\([^,\n]*,\s*(\d+(?:\.\d+)?)f|(\d{2}(?:\.\d+)?)f\s*\*\s*(?:sp|resources\.displayMetrics\.scaledDensity)\b|font\((\d+(?:\.\d+)?)f")
COLOUR = re.compile(r"0x[0-9A-Fa-f]{8}")
FUN = re.compile(r"^\s*(?:private |internal |override |inline )*(?:fun|class|object|inner class)\s+([A-Za-z0-9_<>.]+)")
SCALE = {12.0, 14.0, 16.0, 20.0, 24.0}

def walk():
    for name in sorted(os.listdir(SRC)):
        if not name.endswith(".kt") or name in SKIP: continue
        where = name[:-3]
        for n, line in enumerate(open(os.path.join(SRC, name), encoding="utf-8"), 1):
            m = FUN.match(line)
            if m: where = f"{name[:-3]}.{m.group(1)}"
            yield name, n, where, line.rstrip()

def main(args):
    if "--text" in args:
        for name, n, where, line in walk():
            for m in TEXT.finditer(line):
                v = float(next(g for g in m.groups() if g))
                if v not in SCALE: print(f"{name}:{n}  {where}  {v:g}  |  {line.strip()[:140]}")
        return
    words = [a.lower() for a in args if not a.startswith("--")]
    hits = collections.defaultdict(list)
    for name, n, where, line in walk():
        if "Log." in line: continue
        found = SIZE.findall(line) + [m.group(0) for m in TEXT.finditer(line) if float(next(g for g in m.groups() if g)) not in SCALE] + COLOUR.findall(line)
        if found: hits[where].append((name, n, found, line.strip()))
    if words:
        for where, lst in hits.items():
            if any(w in where.lower() for w in words):
                print(f"== {where}")
                for name, n, found, line in lst: print(f"  {name}:{n}  {found}  |  {line[:150]}")
        return
    for where, lst in sorted(hits.items(), key=lambda kv: -sum(len(f) for _, _, f, _ in kv[1]))[:60]:
        print(f"{sum(len(f) for _, _, f, _ in lst):4d}  {where}")

if __name__ == "__main__":
    main(sys.argv[1:])
