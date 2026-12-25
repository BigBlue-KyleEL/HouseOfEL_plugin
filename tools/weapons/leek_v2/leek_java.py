"""Java's half of the leek's effects: the rich files of leek_build.py played tick by tick, one item model a tick (the scythe's baker).
Its own process, for its helper modules are the scythe's: leek_java.py <leek_build pickle> <out pickle>"""
import hashlib
import pickle
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / 'scythe_v2'))
import numpy as np  # noqa: E402

import java_bake  # noqa: E402
import view  # noqa: E402
from java_bake import Sheet, dispatch, model  # noqa: E402
from core import dumps, png  # noqa: E402
from view_rig import play  # noqa: E402


def euler(m, real=java_bake.euler):
    """The scythe's, also for what points exactly along its own second axis (record.py)."""
    if abs(m[2, 0]) > .99999:
        return np.array([np.degrees(np.arctan2(-m[1, 2], m[1, 1])), -90. * np.sign(m[2, 0]), 0.])
    return real(m)


java_bake.euler = euler
LOOPS = {'leek_ring0': 1, 'leek_ring1': 1, 'leek_sparks': 22}
_pk = None


def start(files):
    global _pk
    _pk = view.Pack(files)


def pieces(sheet, drawn, bad):
    """Closed shapes (cubes, notes, feathers) need only their outside; ribbons, bars and marks on the ground show from both."""
    both = [x for x in drawn if x[5].rsplit('.', 1)[-1].startswith(('rib', 'eq', 'ground'))]
    o = java_bake.pieces(sheet, both, bad)
    opp, java_bake.OPP = java_bake.OPP, {k: k for k in java_bake.OPP}
    try:
        return o + java_bake.pieces(sheet, [x for x in drawn if not any(x is y for y in both)], bad)
    finally:
        java_bake.OPP = opp


def moments(name, life):
    """[(name of the picture, variant, tick)]"""
    if name == 'leek_note':                                       # ScytheFrames.look: born (4 places), then flying (the plugin moves it)
        v = lambda n, still: (1 + n) * 1000000 + 450 * 1000 + still
        return [(f'w{w}k{k}t{t}', v(k + 10 * w, 0), t + .5) for w in range(4) for k in range(5) for t in (0, 1)] + \
            [(f'k{k}f{i}', v(k, 1), t + .5) for k in range(5) for i, t in ((0, 3), (1, 4), (2, 5))]
    if name == 'leek_tail':                                      # sixteen pixels long, level; the plugin stretches and tilts it
        return [(f'n{n}t{t}', (1 + n) * 1000000 + 450 * 1000 + 16, t + .5) for n in range(6) for t in range((5, 8, 12)[n % 3])]
    if name == 'leek_rush':
        return [(f'l{l}t{t}', l * 1000000 + 450 * 1000, t + .5) for l in (1, 2) for t in range(12)]
    if name == 'leek_echo':                                       # five copies running, and him standing still (fx_return.py)
        return [(f'n{n}t{t}', (1 + n) * 1000000 + 450 * 1000, t + .5) for n in range(6) for t in range(0 if n % 5 == 0 else 4, 39)]
    if name == 'leek_pearl':                                      # level; the plugin tilts it
        return [(f't{t}', 1000000 + 450 * 1000, t + .5) for t in range(16)]
    if name in ('leek_giant', 'leek_rider'):                     # standing still in every pose; engine/ChopPath moves them
        return [(f's{t}', 20000000 + 450 * 1000, t + .5) for t in range(0, 78, 2)] + \
            [(f'w{t}', 21000000 + 450 * 1000, t + .5) for t in range(36 if name == 'leek_giant' else 39)]
    if name.startswith('leek_fed'):                               # up the leek, then the plugin turns them round it
        return [(f'r{t}', 20000000 + 450 * 1000, t + .5) for t in range(10)]
    return [(f't{t}', 0, t + (.5 if life > 1 else 0)) for t in range(int(np.ceil(life)))]


def one(job):
    name, life = job
    sheet, bad = Sheet(), []
    shots = [(k, pieces(sheet, play(_pk, 'v2_' + name, lambda _: v, t, fps=4), bad)) for k, v, t in moments(name, life)]
    reach = max((float((np.abs(c) + np.linalg.norm(s) * .5).max()) for _, ps in shots for c, s, *_ in ps), default=1.)
    scale = round(max(reach / 23.9, .5), 3)
    im, at = sheet.pack() if sheet.crops else (np.zeros((16, 16, 4), np.uint8), {})
    tex, out, same, models, frames, faces = f'hel_weapons:item/fx/v2/{name}', {}, {}, [], {}, []
    out[f'assets/hel_weapons/textures/item/fx/v2/{name}.png'] = png(im)
    for key, ps in shots:
        body = dumps(model(ps, at, (im.shape[1], im.shape[0]), scale, tex))
        faces.append(sum(len(p[4]) for p in ps))
        if body not in same:
            same[body] = len(models)
            out[f'assets/hel_weapons/models/item/fx/v2/{name}/{len(models)}.json'] = body
            models.append(f'hel_weapons:item/fx/v2/{name}/{len(models)}')
        frames[key] = same[body]
    out[f'assets/hel_weapons/items/fx/v2/{name}.json'] = dumps(dispatch(models))
    return name, out, {'scale': scale, 'frames': frames}, faces, (len(bad), max(bad, default=0.)), im.shape[:2]


def mine(files, name):
    return {p: b for p, b in files.items() if f'v2_{name}.' in p or f'v2/v2_{name}/' in p or f'v2/{name}/' in p or f'v2_{name}/' in p}


if __name__ == '__main__':
    import leek_hand
    r = pickle.load(open(sys.argv[1], 'rb'))
    here = Path(__file__).resolve()
    tools = b''.join(p.read_bytes() for p in (here, *(here.parent.parent / 'scythe_v2' / f for f in ('java_bake.py', 'view.py', 'view_rig.py', 'molang.py', 'core.py'))))
    try:
        old = pickle.load(open(sys.argv[2], 'rb'))[2]
    except (OSError, EOFError, IndexError, pickle.UnpicklingError):
        old = {}
    jobs = [*{n: t for n, t in r['life'].items() if t}.items(), *LOOPS.items()]
    jobs.sort(key=lambda j: -len(r['full'].get(f'animations/hel_weapons_v2_{j[0]}.animation.json', b'')))
    keys = {n: hashlib.sha1(tools + b''.join(p.encode() + b for p, b in sorted(mine(r['full'], n).items()))).hexdigest() for n, _ in jobs}
    out, table, kept = {}, {}, {}
    with ProcessPoolExecutor(5, initializer=start, initargs=(r['full'],)) as pool:
        hand = pool.submit(leek_hand.in_hand, r['bedrock'])
        todo = {n: old[keys[n]] if keys[n] in old else pool.submit(one, (n, t)) for n, t in jobs}
        for n, v in todo.items():
            v = kept[keys[n]] = v if isinstance(v, tuple) else v.result()
            name, f, t, faces, bad, size = v
            out.update(f)
            table[name] = t
            print(f'{name}: {len(faces)} ticks, at most {max(faces)} faces, {sum(map(len, f.values())) // 1000} KB, sheet {size}, skewed {bad}')
        items, sizes = hand.result()
    out.update(items)
    print('items', sum(map(len, items.values())) // 1000, 'KB', sizes)
    pickle.dump((out, table, kept), open(sys.argv[2], 'wb'))
