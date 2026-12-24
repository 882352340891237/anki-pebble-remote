#!/usr/bin/env python3
"""Makes helper/assets/letters.bin, which wording/Wording.java uses when the user's own language isn't English.

For each language in Latin letters: how typical each letter triple is of it, compared with the average
of them all. Built only from the public word frequencies of wordfreq (see docs/word-lists.md):
  pip install msgpack numpy; pip download --no-deps wordfreq; unzip wordfreq*.whl
  python3 tools/make_letters.py wordfreq/data

Format: per language 4 bytes with its code, then 16384 signed bytes (20 = e times as likely as usual).
"""
import gzip, pathlib, sys, unicodedata
import msgpack
import numpy as np

BUCKETS, WORDS = 16384, 30000
# Code in Android: code in wordfreq. "sh" stands for Bosnian, Croatian and Serbian in Latin letters.
LANGUAGES = {c: c for c in "ca cs da de en es fi fr hu id is it lt lv ms nb nl pl pt ro sh sk sl sv tr vi".split()} | {"tl": "fil"}


def fnv(s):
    h = 0x811C9DC5
    for b in s.encode("utf-8"):
        h = ((h ^ b) * 0x01000193) & 0xFFFFFFFF
    return h


def words(path):
    """The most common words with how often they are used, per million."""
    out = []
    for i, same in enumerate(msgpack.load(gzip.open(path), strict_map_key=False)[1:]):
        for w in same:  # each list is a hundredth of a power of ten rarer than the one before
            if w.isalpha() and all("LATIN" in unicodedata.name(c, "") for c in w):
                out.append((unicodedata.normalize("NFC", w), 1e6 * 10 ** (-i / 100)))
    return out[:WORDS]


tables = {}
for code, source in LANGUAGES.items():
    t = np.full(BUCKETS, .3)
    for w, often in words(f"{sys.argv[1]}/small_{source}.msgpack.gz"):
        w = "^" + w + "$"
        for i in range(len(w) - 2):
            t[fnv(w[i:i + 3]) % BUCKETS] += often ** .3  # common words count more, but not by all that much
    tables[code] = np.log(t / t.sum())
usual = np.log(np.mean([np.exp(t) for t in tables.values()], axis=0))
out = pathlib.Path(__file__).resolve().parent.parent / "helper/assets/letters.bin"
with open(out, "wb") as f:
    for code, t in tables.items():
        f.write(code.ljust(4).encode() + np.clip(np.round((t - usual) * 20), -127, 127).astype("int8").tobytes())
print(len(tables), "languages,", out.stat().st_size, "bytes")
