#!/usr/bin/env python3
"""Makes helper/assets/words.bin, which wording/Wording.java uses to tell Spanish from English.

Built only from Debian's public word lists (packages wspanish, wbritish, wamerican), never from
anyone's cards:  apt install wspanish wbritish wamerican && python3 tools/make_words.py

Format, big endian: count + sorted 32-bit hashes of Spanish words, the same for English, then
16384 signed bytes: how Spanish (+) or English (-) each hashed letter triple is.
"""
import collections, math, struct, unicodedata, pathlib

BUCKETS = 16384


def fnv(s):
    h = 0x811C9DC5
    for b in s.encode("utf-8"):
        h = ((h ^ b) * 0x01000193) & 0xFFFFFFFF
    return h


def words(*names):
    out = set()
    for n in names:
        for w in open("/usr/share/dict/" + n, encoding="utf-8"):
            w = unicodedata.normalize("NFC", w.strip())
            if w.isalpha():
                out.add(w.lower())
    return out


def triples(w):
    w = "^" + w + "$"
    return [fnv(w[i:i + 3]) % BUCKETS for i in range(len(w) - 2)]


es, en = words("spanish"), words("british-english", "american-english")
# The Spanish list has few verb forms and plurals: add regular ones so their endings are known.
forms = set()
for w in es:
    if w.endswith("ar"):
        forms |= {w[:-2] + e for e in "o as a amos áis an é aste ó aron aba ando ado e es en aba abas ábamos aban ara aras aran asteis "
                                   "arais aseis ase aré ará arás aremos aréis arán aría arías arían éis emos".split()}
    elif w.endswith(("er", "ir")):
        forms |= {w[:-2] + e for e in "o es e emos imos en í iste ió ieron ía iendo ido a as an ías ían íamos iera ieras "
                                   "ieran iese isteis ierais ieseis éis ís áis amos".split()}
    elif w[-1] in "aeo":
        forms.add(w + "s")
    elif w[-1] in "dlnr":
        forms.add(w + "es")

# English names that are also Spanish words (Domingo) would only blur the difference.
caps = {w.strip().lower() for n in ("british-english", "american-english")
        for w in open("/usr/share/dict/" + n, encoding="utf-8") if w[0].isupper()}
small = {w.strip() for n in ("british-english", "american-english")
         for w in open("/usr/share/dict/" + n, encoding="utf-8") if w[0].islower()}
en -= (caps - small) & (es | forms)

count = [collections.Counter(), collections.Counter()]
for i, ws in enumerate((es | forms, en)):
    for w in ws:
        count[i].update(triples(w))
tot = [sum(c.values()) for c in count]
table = bytearray()
for b in range(BUCKETS):
    r = math.log((count[0][b] + 1) / (tot[0] + BUCKETS)) - math.log((count[1][b] + 1) / (tot[1] + BUCKETS))
    table += struct.pack("b", max(-127, min(127, round(r * 20))))

out = pathlib.Path(__file__).resolve().parent.parent / "helper/assets/words.bin"
# The verb forms are only for the letter triples: listing them all would double the file.
plurals = {w for w in forms if w.endswith("s") and w[:-1] in es or w.endswith("es") and w[:-2] in es}
with open(out, "wb") as f:
    for ws in (es | plurals, en):
        h = sorted({fnv(w) - (1 << 32 if fnv(w) >> 31 else 0) for w in ws})
        f.write(struct.pack(">i", len(h)) + struct.pack(">%di" % len(h), *h))
    f.write(table)
print(len(es), len(forms), len(en), out.stat().st_size)
