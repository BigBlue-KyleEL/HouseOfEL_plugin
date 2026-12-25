"""Faces on a Bedrock screen, tick by tick, for a real run on the server (/hel weapon narashi-test nara-peak writes the list).
peak.py <pack.mcpack> <nara-peak.txt>   Counts what the pack's own files draw at that age, both sides of see-through things."""
import collections
import sys

import numpy as np

import fxlook
import look
import view as V

STAFF = 487
pk = V.Pack(look.load(sys.argv[1]))
seen = {}


def faces(name, age, variant):
    k = name, age, variant
    if k not in seen:
        n = 0
        for q, *_ in fxlook.faces(pk, 'nara_' + name, age, variant):
            q = np.asarray(q, float)
            n += int((np.linalg.norm(np.cross(q[:, 1] - q[:, 0], q[:, 2] - q[:, 0]), axis=1) > 1e-4).sum()) if len(q) else 0
        seen[k] = n
    return seen[k]


best = {}
for line in open(sys.argv[2], encoding='utf-8'):
    what, who, tick, rest = line.rstrip('\n').split('|')
    if int(tick) % 4:
        continue
    by = collections.Counter()
    many = collections.Counter()
    for e in filter(None, rest.split(',')):
        name, age, variant, _ = e.split(' ')
        by[name] += faces(name, int(age) // 4 * 4, int(variant))
        many[name] += 1
    n = STAFF + sum(by.values())
    if n > best.get((what, who), (0,))[0]:
        best[what, who] = n, tick, [f'{many[k]}x {k}: {v}' for k, v in by.most_common()]
for k, (n, tick, l) in best.items():
    print(*k, f'{n} faces at tick {tick} (staff {STAFF} included):', '; '.join(l))
