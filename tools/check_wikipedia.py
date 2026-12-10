#!/usr/bin/env python3
"""Smoke test for the Wikipedia queries DeepReel's app makes (WikipediaSource.kt).

For every topic it counts the Good/Featured articles the app's search finds and
pulls one sample batch, so a broken query shows up in the build log, not on the phone.
Exits non-zero only if every topic comes back empty.
"""
import json
import random
import sys
import urllib.parse
import urllib.request

UA = "DeepReel/1.0 (Android fact-reels app; https://github.com/kokortino123456-sudo/DeepReel) build-check"
API = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2"
# id -> (articletopic keywords, optional extra keywords the article must also have). Keep in step with Topics in Models.kt.
TOPICS = {
    "space": ("space", None),
    "nature": ("biology", None),
    "history": ("history", None),
    "science": ("physics|chemistry", None),
    "earth": ("earth-and-environment|geographical", None),
    "body": ("medicine-and-health", None),
    "food": ("food-and-drink", None),
    "culture": ("visual-arts|architecture|music|literature", None),
    "math": ("mathematics", None),
    "tech-mil": ("military-and-warfare", "technology|engineering|transportation"),
    "tech-it": ("computing|software", None),
    "tech-med": ("medicine-and-health", "technology|engineering"),
    "tech-eng": ("engineering", None),
    "tech-other": ("technology", None),
}


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Api-User-Agent": UA})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def count(q):
    d = get(API + "&list=search&srnamespace=0&srlimit=1&srinfo=totalhits&srprop=&srsearch=" + urllib.parse.quote(q))
    for w in (d.get("warnings") or {}).values():
        print("   warning:", w)
    return d.get("query", {}).get("searchinfo", {}).get("totalhits", 0)


def batch(q, offset):
    d = get(
        API + "&redirects=1&prop=extracts%7Cpageimages%7Cinfo&exintro=1&explaintext=1&exsentences=4&exlimit=max"
        "&piprop=thumbnail&pithumbsize=1280&inprop=url&generator=search&gsrnamespace=0&gsrlimit=8"
        f"&gsroffset={offset}&gsrsearch=" + urllib.parse.quote(q)
    )
    return d.get("query", {}).get("pages", [])


MIN_HITS = 30  # same rule as WikipediaSource.kt: a query with fewer hits is skipped for a wider one

ok = 0
for tid, (kw, also) in TOPICS.items():
    narrow = f"articletopic:{kw}" + (f" articletopic:{also}" if also else "")
    good = " incategory:Good_articles|Featured_articles"
    wide = f"articletopic:{kw}"
    queries = list(dict.fromkeys([narrow + good, narrow, wide + good, wide]))
    try:
        counts = []
        q, total = queries[-1], 0
        for i, cand in enumerate(queries):
            n = count(cand)
            counts.append(n)
            if n >= MIN_HITS or (n > 0 and i == len(queries) - 1):
                q, total = cand, n
                break
        offset = random.randint(0, max(0, min(total, 10000) - 8)) if total else 0
        pages = batch(q, offset) if total else []
        with_img = sum(1 for p in pages if p.get("thumbnail"))
        with_text = sum(1 for p in pages if len(p.get("extract", "")) >= 80)
        sample = "; ".join(p["title"] for p in pages[:4]) or "-"
        print(f"{tid:10} query#{queries.index(q) + 1} hits={total:6} (tried {counts})  batch={len(pages)} text={with_text} photos={with_img}  e.g. {sample}")
        if total and pages:
            ok += 1
    except Exception as e:  # network trouble shouldn't fail the build
        print(f"{tid:10} ERROR {e}")

try:
    d = get("https://en.wikipedia.org/api/rest_v1/feed/onthisday/selected/12/10")
    print("on this day: events =", len(d.get("selected", [])))
except Exception as e:
    print("on this day: ERROR", e)

print(f"{ok}/{len(TOPICS)} topics OK")
sys.exit(0 if ok else 1)
