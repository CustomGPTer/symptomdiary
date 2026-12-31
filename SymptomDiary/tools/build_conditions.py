#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
# Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
"""Turns conditions.txt into app/src/main/assets/conditions.tsv: page, name, what it is, symptom ids. Stops on anything the app doesn't have."""
import os, sys, unicodedata
here = os.path.dirname(os.path.abspath(__file__)); assets = os.path.join(here, "..", "app", "src", "main", "assets")
known = {l.split("\t")[0] for l in open(os.path.join(assets, "symptoms.tsv"), encoding="utf-8")}
groups, rows, bad = {}, [], []
def spread(words, where):
    """Each item is one symptom, or a few joined by + when one name stands for all of them."""
    out, seen = [], set(); named = {w for w in words.split() if not w.startswith("@")}   # a symptom named on its own keeps its own line
    for w in words.split():
        for x in (groups[w] if w.startswith("@") else [w]):
            ids = [i for i in x.split("+") if i not in seen and (i == w or i not in named)]; seen.update(ids); bad.extend(f"{where}: {i}" for i in ids if i not in known)
            if ids: out.append("+".join(ids))
    return out
for n, line in enumerate(open(os.path.join(here, "conditions.txt"), encoding="utf-8"), 1):
    line = line.strip()
    if not line or line.startswith("#"): continue
    if line.startswith("@"):
        k, v = line.split("=", 1); one = k.rstrip().endswith(":"); v = spread(v, f"line {n}"); groups[k.replace(":", "").strip()] = ["+".join(v)] if one else v; continue
    page, name, what, words = (x.strip() for x in line.split("|")); rows.append((page, name, what, spread(words, f"line {n}")))
if len({r[0] for r in rows}) != len(rows) or len({r[1] for r in rows}) != len(rows): bad.append("the same condition twice")
if bad: sys.exit("\n".join(bad))
plain = lambda s: "".join(c for c in unicodedata.normalize("NFD", s) if not unicodedata.combining(c)).lower()
rows.sort(key=lambda r: plain(r[1]))
with open(os.path.join(assets, "conditions.tsv"), "w", encoding="utf-8", newline="\n") as f:
    for r in rows: f.write("\t".join((r[0], r[1], r[2], " ".join(r[3]))) + "\n")
print(len(rows), "conditions,", len({i for r in rows for s in r[3] for i in s.split("+")}), "of", len(known), "symptoms used")
