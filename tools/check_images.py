#!/usr/bin/env python3
"""Checks that every library fact's picture article ("w") exists on English Wikipedia and has a photo.

The app looks the photo up at run time, and falls back to a Wikipedia search on the fact's
title, so a miss isn't fatal, but a miss means a weaker picture. Lists them so they can be fixed.
Exits 1 if any are missing (network trouble exits 0).
"""
import json
import sys
import urllib.parse
import urllib.request

UA = "DeepReel-build-check/1.0 (https://github.com/kokortino123456-sudo/DeepReel)"
API = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&prop=pageimages&piprop=thumbnail&pithumbsize=640&titles="

path = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/facts.json"
facts = json.load(open(path, encoding="utf-8"))
titles = sorted({x["w"] for x in facts if x.get("w")})
have, missing = set(), []
try:
    for i in range(0, len(titles), 40):
        chunk = titles[i:i + 40]
        req = urllib.request.Request(API + urllib.parse.quote("|".join(chunk)), headers={"User-Agent": UA})
        q = json.load(urllib.request.urlopen(req, timeout=30)).get("query", {})
        norm = {n["from"]: n["to"] for n in q.get("normalized", [])}
        redir = {r["from"]: r["to"] for r in q.get("redirects", [])}
        pages = {p["title"]: p for p in q.get("pages", [])}
        for t in chunk:
            x = norm.get(t, t)
            x = redir.get(x, x)
            p = pages.get(x)
            if p and not p.get("missing") and p.get("thumbnail"):
                have.add(t)
            else:
                why = "no such article" if not p or p.get("missing") else "article has no photo"
                missing.append(f"  {t!r}: {why}")
except Exception as e:
    print("could not reach Wikipedia:", e)
    sys.exit(0)

print(f"{len(have)}/{len(titles)} picture articles have a photo")
if missing:
    print("MISSING:\n" + "\n".join(missing))
    sys.exit(1)
