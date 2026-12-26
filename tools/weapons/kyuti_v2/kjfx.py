"""The effects for Java, from the finished Bedrock files (kfx.py). What plays by itself is written as one item model per tick
(like the scythe's, scythe_v2/java_bake.py) and an item display flips through them: "hel_weapons:fx/kyuti/<name>", frame =
custom_model_data. Beside <name> there can be <name>_sign (curls round one middle, on a display that turns to its viewer) and
<name>_soft (healing, see-through). Curls anywhere else are two crossed pictures. What stays is written in parts that the plugin
moves (fx/KyutiDisplays.java, the same formulas as the rigs in kfx.py), and the pinwheel, the kite and the great wings as their
own limbs with a path for each: the game glides them from place to place, so they are smoother than twenty pictures a second.
kyuti_java.json tells the plugin scales, frames and paths."""
import json
from concurrent.futures import ProcessPoolExecutor

import numpy as np

import kclips  # noqa: F401  (the toolkit's path)
import core as S
import java_bake as J
import kfx
import ktape as T
import view as V
from view_rig import play

A = 'assets/hel_weapons/'
_pk = _px = None


def texel(sheet, tex, uv, glass):
    if not glass:
        return J.texel(sheet, tex, uv)
    h, w = tex.shape[:2]
    u0, v0, du, dv = uv[0] * w, uv[1] * h, uv[2] * w, uv[3] * h
    a, b, c, d = min(u0, u0 + du), max(u0, u0 + du), min(v0, v0 + dv), max(v0, v0 + dv)
    x0, x1, y0, y1 = int(np.floor(a + .01)), int(np.ceil(b - .01)), int(np.floor(c + .01)), int(np.ceil(d - .01))
    crop = tex[max(y0, 0):max(y1, y0 + 1), max(x0, 0):max(x1, x0 + 1)].copy()
    if not crop.size or crop[..., 3].max() < 3:
        return None
    crop[crop[..., 3] == 0] = 0
    if (crop == crop[0, 0]).all():
        return sheet.put(np.tile(crop[0, 0], (2, 2, 1))), .5, .5, 1.5, 1.5
    return sheet.put(crop), u0 - x0, v0 - y0, u0 + du - x0, v0 + dv - y0


def pieces(sheet, drawn, glass):
    out = []
    for _, _, uv, tex, _, rc, boxes in drawn:
        for c, faces in boxes:
            e = c[1:] - c[0]
            n = np.linalg.norm(e, axis=1)
            flat = n < 1e-3
            if n.max() < .05 or flat.sum() > 1:
                continue
            ax = [e[i] / n[i] if not flat[i] else None for i in range(3)]
            if flat.any():
                i = int(np.argmax(flat))
                ax[i] = np.cross(ax[(i + 1) % 3], ax[(i + 2) % 3])
            R = np.stack(ax, 1)
            if np.linalg.det(R) < 0:
                continue
            u_, _, v_ = np.linalg.svd(R)
            f = {name: q for i, name in faces if (q := texel(sheet, tex, uv[i], glass))}
            if flat.any() and not glass:
                for name, (k, a, b, x, y) in list(f.items()):
                    f.setdefault(J.OPP[name], (k, a, y, x, b) if name in ('up', 'down') else (k, x, b, a, y))
            if f:
                out.append((c[0] + e.sum(0) / 2, np.where(flat, 0, n), S.euler(u_ @ v_), f))
    return out


def bake(name, shots, glass=False, lit=False):
    """shots: a list of what is drawn, one per frame. -> (name, files, {'scale', 'frames'}, most faces)"""
    sheet = J.Sheet()
    P = [pieces(sheet, d, glass) for d in shots]
    reach = max((float((np.abs(c) + np.linalg.norm(s) * .5).max()) for ps in P for c, s, *_ in ps), default=1.)
    scale = round(max(reach / 23.9, .05), 3)
    im, at = sheet.pack() if sheet.crops else (np.zeros((16, 16, 4), np.uint8), {})
    h, w = im.shape[:2]
    tex, out, same, frames = f'hel_weapons:item/fx/kyuti{"_soft" if glass else ""}/{name}', {}, {}, []
    r = lambda v, k=3: [round(float(x), k) for x in v]
    for ps in P:
        els = []
        for c, s, a, f in ps:
            c, s = c / scale + 8, s / scale / 2
            e = {'from': r(c - s), 'to': r(c + s), **({} if lit else {'shade_direction_override': 'up', 'light_emission': 15}), 'faces': {n: {'uv': r(
                ((u0 + at[k][0]) * 16 / w, (v0 + at[k][1]) * 16 / h, (u1 + at[k][0]) * 16 / w, (v1 + at[k][1]) * 16 / h), 4), 'texture': '#0'}
                for n, (k, u0, v0, u1, v1) in f.items()}}
            a = r(a, 1)
            if any(a):
                e['rotation'] = {'origin': r(c), 'x': a[0], 'y': a[1], 'z': a[2]}
            els.append(e)
        if not els:
            frames.append(-1)
            continue
        body = S.dumps({'textures': {'0': tex, 'particle': tex}, 'elements': els})
        if body not in same:
            same[body] = len(same)
            out[f'{A}models/item/fx/kyuti/{name}/{same[body]}.json'] = body
        frames.append(same[body])
    if not same:
        return None
    out[f'{A}textures/{tex.split(":")[1]}.png'] = S.png(im)
    out[f'{A}items/fx/kyuti/{name}.json'] = S.dumps(J.dispatch([f'hel_weapons:item/fx/kyuti/{name}/{i}' for i in range(len(same))]))
    return name, out, {'scale': scale, 'frames': frames}, max(sum(len(p[3]) for p in ps) for ps in P)


def _start(files, crossed):
    global _pk, _px
    _pk, _px = V.Pack(files), V.Pack({**files, **crossed})


def drawn(pk, name, t, variant=450000):
    return play(pk, 'kyuti_' + name, lambda _: variant, max(t, .02), fps=.01, env={'camera_rotation': lambda i: 0.})


part = lambda x: x[5].rsplit('.', 1)[1]
soft = lambda pk, x: pk.rc[x[5]]['materials'][0]['*'].endswith('glass')
LIMBS = {'post': 3, 'kite': 3, 'wings': 2}                      # how many ticks the game glides at a time


def shot(n):
    fn, life, o = kfx.shots()[n]
    sign = o.get('sign', False)
    pk = _pk if sign else _px
    faces = lambda x: (part(x)[:-1] if soft(pk, x) else part(x)) in T.FLAT and sign
    F = [drawn(pk, n, t + .5) for t in range(int(np.ceil(life)))]
    out = []
    if n in LIMBS:
        F = [[x for x in f if not part(x).startswith({'post': 'p_', 'kite': 'k_', 'wings': 'g_'}[n])] for f in F]
        out += limbs(n, fn, life, LIMBS[n])
    for s in (0, 1):
        for g in (0, 1):
            k = [[x for x in f if bool(faces(x)) == bool(s) and soft(pk, x) == bool(g)] for f in F]
            b = any(k) and bake(n + ('', '_soft')[g] + ('', '_sign')[s], k, bool(g))
            if b:
                b[2].update({'aim': 1} if o.get('pitch') else {}, **({'loop': 1} if o.get('loop') else {}), **({'sign': 1} if s else {}))
                out.append(b)
    return out


def quat(R):
    w = np.linalg.eigh(np.array([
        [R[0, 0] - R[1, 1] - R[2, 2], 0, 0, 0], [R[0, 1] + R[1, 0], R[1, 1] - R[0, 0] - R[2, 2], 0, 0],
        [R[0, 2] + R[2, 0], R[1, 2] + R[2, 1], R[2, 2] - R[0, 0] - R[1, 1], 0],
        [R[2, 1] - R[1, 2], R[0, 2] - R[2, 0], R[1, 0] - R[0, 1], R.trace()]]) / 3)[1][:, -1]
    return w * (1 if w[3] >= 0 else -1)


def limbs(n, fn, life, every):
    """The limbs of a model, each one display with a path: [x y z (blocks), quaternion, size] every few ticks."""
    seen, rows = {}, {}

    class Watch(T.Tape):
        def rigid(self, p, key, Rk, at, sh):
            if p.startswith(('p_', 'k_', 'g_')) and p.split('_', 1)[0] == {'post': 'p', 'kite': 'k', 'wings': 'g'}[n]:
                seen[p] = sh
                k = np.cbrt(max(np.linalg.det(Rk), 1e-12))
                q = quat(Rk / k)
                rows.setdefault(p, {})[self.i] = [*(np.asarray(at) / 16), *q, k]
    ts = [*range(0, int(life), every), int(life) - .01]
    for i, t in enumerate(ts):
        s = Watch(kfx.shots()[n][2].get('floor', 0))
        s.start(t)
        s.i = i
        with T.rolling():
            fn(s, t)
    out = []
    for p, sh in seen.items():
        h, w = sh.tex.shape[:2]
        boxes, uvs = [], []
        geo = {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.x', 'texture_width': w, 'texture_height': h},
                                                                    'bones': [{'name': 'b', 'pivot': [0, 0, 0], 'cubes': sh.cubes}]}]}
        g = _pk.faces(geo['minecraft:geometry'][0])['b']
        b = bake(f'{n}_{p}', [[(g[0], g[1], g[2], sh.tex, True, '', g[6])]])
        last, path = None, []
        for i in range(len(ts)):
            r = rows[p].get(i)
            if r is None:                                          # it is not there (yet, or any more): in its place, too small to see
                r = [*(last or [0, 0, 0, 0, 0, 0, 1, 0])[:7], 0.]
            elif last and np.dot(r[3:7], last[3:7]) < 0:
                r[3:7] = [-x for x in r[3:7]]
            last = r
            path += [round(float(x), 4) for x in r]
        b[2].update(path=path, every=every)
        out.append(b)
    return out


# ---------------------------------------------------------------- what stays

def group(ident, p, keep=None, stop=(), t=60., texture=None, variant=0, name=None, ts=None):
    """Some bones of one part of a rig, with the turning of others taken away (the plugin does that)."""
    d = _pk.ent['hel_weapons:kyuti_' + ident]
    gid, aid = d['geometry'][p], d['animations']['go']
    G, A_ = _pk.geo[gid], _pk.anim[aid]
    bone = lambda b: b[len(p) + 1:]
    new = {b: v if keep is None or keep(bone(b)) else (v[0][:0], v[1][:0], v[2][:0], v[3], v[4], v[5], []) for b, v in G.items()}
    B = {b: {} if bone(b) in stop else v for b, v in A_['bones'].items()}
    _pk.geo[gid], _pk.anim[aid] = new, {**A_, 'bones': B}
    try:
        F = [[x for x in play(_pk, 'kyuti_' + ident, lambda _: variant, q, fps=.01, env={'camera_rotation': lambda i: 0.}) if part(x) == p] for q in (ts or [t])]
    finally:
        _pk.geo[gid], _pk.anim[aid] = G, A_
    if texture is not None:
        F = [[(*x[:3], tx, *x[4:]) for x in F[0]] for tx in texture]
    return F


def pictures(ident, p):
    d = _pk.ent['hel_weapons:kyuti_' + ident]
    arr = next(iter(_pk.rc[f'{S.RID}kyuti_{ident}.{p}']['arrays']['textures'].values()))
    return [_pk.texture(d['textures'][x.split('.')[1]]) for x in arr]


def lasting():
    """name -> its pictures; the crumbling ones have one for each of kfx.KEEP"""
    d = {'whirl': lambda: [drawn(_pk, 'whirl', t + .5) for t in range(72)]}
    crumble = lambda i, p, keep, stop: lambda: group(i, p, keep, stop, texture=pictures(i, p))
    d['storm_wheel'] = crumble('storm', 'wheel', None, ('c',))
    for own in ('', 'own'):
        i = 'storm' + own
        d[i + '_sail'] = crumble(i, 'sail', None, ('all',))
        for b in range(3 if own else 5):
            d[f'{i}_b{b}'] = crumble(i, 'band', lambda n, b=b: n == f'b{b}', (f'b{b}',))
        d[i + '_down'] = lambda i=i: group(i, 'l', lambda n: n[0] == 'd', ('da', 'la'))
        d[i + '_leaf'] = lambda i=i: group(i, 'l', lambda n: n[0] == 'l', ('da', 'la'), ts=[40 + t for t in range(0, 83)])
    d['storm_ring'] = crumble('storm', 'band', lambda n: n == 'ring', ('ring',))
    d['post_wind_swirl'] = lambda: group('post_wind', 'w', None, ('s',))
    d['post_wind_floor'] = lambda: group('post_wind', 'floor')
    d['post_wind_curl'] = lambda: [[y for x in group('post_wind', 'curl', lambda n: n[0] == 'c', t=t)[0] for y in both(x)] for t in (60,)]
    d['post_wind_bits'] = lambda: group('post_wind', 'l')
    d['breath_swirl'] = lambda: group('breath', 'w', None, ('s0', 's1'))
    d['breath_floor'] = lambda: group('breath', 'floor')
    d['breath_bits'] = lambda: group('breath', 'l')
    d['digwind_swirl'] = lambda: group('digwind', 'w', None, ('s',))
    d['digwind_floor'] = lambda: group('digwind', 'floor')
    d['digwind_bits'] = lambda: group('digwind', 'l')
    d['kite_line'] = lambda: group('kite_line', 'l', None, ('aim',))
    return d


def both(x):
    """A picture and the same once more, a quarter turn round its own middle."""
    q, n, uv, tex, br, rc, boxes = x
    R = S.rot([0, 90, 0])
    out = []
    for c, f in boxes:
        m = c[0] + (c[1:] - c[0]).sum(0) / 2
        out.append(((c - m) @ R.T + m, f))
    return x, (q, n, uv, tex, br, rc, out)


def _one(n):
    try:
        if n in kfx.shots():
            return shot(n)
        b = bake(n, lasting()[n](), lit=n == 'digwind_floor')
        return [b]
    except Exception as x:
        raise RuntimeError(f'{n}: {x!r}') from x


def build(bedrock, java, workers=7, crossed=None):
    """-> (table for the plugin, {name: (peak faces, bytes)})"""
    files = {p: b for p, b in bedrock.items() if '/kyuti/' in p or 'kyuti_' in p}
    if crossed is None:
        crossed, _ = kfx.made([n for n, (_, _, o) in kfx.shots().items() if not o.get('sign')], True, workers)
    names = [*kfx.shots(), *lasting()]
    slow = ('post', 'kite', 'whirl', 'clear', 'wings', 'herd', 'gust', 'breeze', 'idle')
    names.sort(key=lambda n: (not n.startswith(slow), n))
    table, rep = {}, {}
    with ProcessPoolExecutor(workers, initializer=_start, initargs=(files, crossed)) as ex:
        for rows in ex.map(_one, names):
            for n, out, t, f in filter(None, rows):
                java.update(out)
                table[n] = t
                rep[n] = f, sum(map(len, out.values()))
    return table, rep


if __name__ == '__main__':
    import io
    import pickle
    import sys
    import time
    import zipfile
    a = time.time()
    java = {}
    table, rep = build(pickle.load(open(sys.argv[1], 'rb')), java)
    for n, (f, b) in sorted(rep.items(), key=lambda x: -x[1][1])[:20]:
        print(n, f, b)
    z = io.BytesIO()
    with zipfile.ZipFile(z, 'w', zipfile.ZIP_DEFLATED) as o:
        for p, b in java.items():
            o.writestr(p, b)
    print(len(table), 'sheets', len(java), 'files', sum(map(len, java.values())) / 1e6, 'MB, zipped', len(z.getvalue()) / 1e6, round(time.time() - a), 's')
    open(sys.argv[2], 'wb').write(z.getvalue())
    open(sys.argv[2] + '.json', 'wb').write(json.dumps(table, separators=(',', ':')).encode())
