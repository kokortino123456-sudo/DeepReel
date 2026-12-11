#!/usr/bin/env python3
"""Checks DeepReel's built-in fact library before every build.

Every fact needs a known topic, a short title, a body that fits on a card,
a Wikipedia article title for its picture ("w"), and no two facts may share a title.
Usage: python3 tools/check_facts.py app/src/main/assets/facts.json
"""
import json
import sys
from collections import Counter

TOPICS = {"space", "nature", "history", "science", "earth", "body", "food", "culture", "math",
          "tech-mil", "tech-it", "tech-med", "tech-eng", "tech-other"}

path = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/facts.json"
with open(path, encoding="utf-8") as f:
    facts = json.load(f)

problems = []
titles = Counter(x.get("t", "").strip().lower() for x in facts)
for i, x in enumerate(facts):
    where = f"#{i + 1} ({x.get('t', '?')})"
    if x.get("c") not in TOPICS:
        problems.append(f"{where}: unknown topic {x.get('c')!r}")
    if not 3 <= len(x.get("t", "")) <= 60:
        problems.append(f"{where}: title should be 3-60 characters")
    if not 25 <= len(x.get("f", "")) <= 120:
        problems.append(f"{where}: fact should be 25-120 characters (keep it short)")
    if not x.get("w", "").strip():
        problems.append(f"{where}: needs a Wikipedia article title in \"w\" for its picture")
    if titles[x.get("t", "").strip().lower()] > 1:
        problems.append(f"{where}: duplicate title")

if problems:
    print("\n".join(problems))
    sys.exit(1)
print(f"{len(facts)} facts OK:", dict(sorted(Counter(x['c'] for x in facts).items())))
