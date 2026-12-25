"""The effects for Java, from the finished Bedrock pack. What plays once is written as one item model per tick (like the scythe's,
scythe_v2/java_bake.py) and an item display flips through them: "hel_weapons:fx/nara/<name>", frame = custom_model_data. The little
signs (hearts, stars) are an item of their own, "<name>_sign" (never "_s" or "_n": Iris takes those for shine maps of <name>), on a display that turns to its viewer. What stays is written in parts
that the plugin moves (fx/NaraDisplays.java has the same formulas as the rigs in fx.py). nara_java.json tells it scales and frames."""
import json
from concurrent.futures import ProcessPoolExecutor

import numpy as np

import clips  # noqa: F401  (the toolkit's path)
import core as S
import fx
import java_bake as J
import jballs
import tape as T
import view as V
from view_rig import play

A = 'assets/hel_weapons/'
TALL = (20, 35, 50, 70, 100, 140, 190)                          # how tall a mob is for its width, percent: the soap is made for each
_pk = None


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


def is_glass(pk, rc):
    return pk.rc[rc]['materials'][0]['*'].endswith('glass')


def pieces(sheet, drawn, pk):
    out = []
    for _, _, uv, tex, _, rc, boxes in drawn:
        glass = is_glass(pk, rc)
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


def bake(name, shots, pk, faces2=None):
    """shots: a list of what is drawn, one per frame. -> (files, {'scale', 'frames'})"""
    sheet = J.Sheet()
    P = [pieces(sheet, d, pk) for d in shots]
    reach = max((float((np.abs(c) + np.linalg.norm(s) * .5).max()) for ps in P for c, s, *_ in ps), default=1.)
    scale = round(max(reach / 23.9, .05), 3)
    im, at = sheet.pack() if sheet.crops else (np.zeros((16, 16, 4), np.uint8), {})
    h, w = im.shape[:2]
    tex, out, same, frames = f'hel_weapons:item/fx/nara/{name}', {}, {}, []
    r = lambda v, k=3: [round(float(x), k) for x in v]
    for ps in P:
        els = []
        for c, s, a, f in ps:
            c, s = c / scale + 8, s / scale / 2
            e = {'from': r(c - s), 'to': r(c + s), 'shade_direction_override': 'up', 'light_emission': 15, 'faces': {n: {'uv': r(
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
            out[f'{A}models/item/fx/nara/{name}/{same[body]}.json'] = body
        frames.append(same[body])
    if not same:
        return {}, None, 0
    out[f'{A}textures/item/fx/nara/{name}.png'] = S.png(im)
    out[f'{A}items/fx/nara/{name}.json'] = S.dumps(J.dispatch([f'hel_weapons:item/fx/nara/{name}/{i}' for i in range(len(same))]))
    return out, {'scale': scale, 'frames': frames}, max(sum(len(p[3]) for p in ps) for ps in P)


def film(name, el, frames, scale):
    """One model whose picture moves by itself (the soap film)."""
    out = {}
    jballs.item(out, 'nara/' + name, el, frames)
    return out, {'scale': scale, 'frames': [0]}, sum(len(e['faces']) for e in el)


def _start(files):
    global _pk
    _pk = V.Pack(files)


def drawn(name, t, variant=0):
    return play(_pk, 'nara_' + name, lambda _: variant, max(t, .02), fps=10, env={'camera_rotation': lambda i: 0.})


def only(faces, *part):
    return [x for x in faces if x[5].rsplit('.', 1)[1].rstrip('0123456789') in part]


def frames_of(ident, part='b'):
    d = _pk.ent['hel_weapons:' + ident]
    k = sorted((t for t in d['textures'] if t.startswith(part) and t[len(part):].isdigit()), key=lambda t: int(t[len(part):]))
    return [_pk.texture(d['textures'][t]) for t in k]


def crop(tex, h):
    return [t[:h] for t in tex]


def lasting():
    """name -> how it is made"""
    d = {}
    for p in 'nsg':
        for k in range(9):
            d[f'big_{p}_{k}'] = lambda p=p, k=k: film(f'big_{p}_{k}', jballs.elements(drawn('big_' + p, 40, 100 + 1000 * k), scale=1.), frames_of('nara_big_' + p), 1.)
        d[f'bigown_{p}'] = lambda p=p: film(f'bigown_{p}', jballs.elements(jballs.still(_pk, 'nara_bigown_' + p, 'b')[0]), frames_of('nara_bigown_' + p), 1.)
    for p in 'ns':
        for n in range(1, 15):
            d[f'shield_{p}_{n}'] = lambda p=p, n=n: film(f'shield_{p}_{n}', jballs.elements(jballs.still(_pk, 'nara_shield_' + p, 'b')[0]), frames_of('nara_shield_' + p)[n * 4 - 4:n * 4], 1.)
        for o in ('hold_', 'holdown_'):
            d[o + p] = lambda o=o + p: film(o, jballs.elements(jballs.still(_pk, 'nara_' + o, 'b')[0]), frames_of('nara_' + o), 1.)
    d['helmet'] = lambda: film('helmet', jballs.elements(jballs.still(_pk, 'nara_helmet', 'b')[0]), frames_of('nara_helmet'), 1.)
    d['air'] = lambda: film('air', jballs.elements(jballs.still(_pk, 'nara_air', 'b')[0]), frames_of('nara_air'), 1.)

    def sun(part):
        g = _pk.geo[_pk.ent['hel_weapons:nara_sun']['geometry']['b']]
        tex = frames_of('nara_sun') or [_pk.texture(_pk.ent['hel_weapons:nara_sun']['textures']['b0'])]
        q, n, uv, pv, r0, par, boxes = g[f'b_{part}' if f'b_{part}' in g else part]
        rc = next(iter(_pk.ent['hel_weapons:nara_sun']['render_controllers'][0])) if isinstance(_pk.ent['hel_weapons:nara_sun']['render_controllers'][0], dict) else _pk.ent['hel_weapons:nara_sun']['render_controllers'][0]
        return bake('sun_' + part, [[(q, n, uv, tex[0], True, rc, boxes)]], _pk)
    for part in ('ring', 'rays', 'moon'):
        d['sun_' + part] = lambda part=part: sun(part)
    d['rain_floor'] = lambda: bake('rain_floor', [only(drawn('rain', 200, 160), 'floor')], _pk)
    d['rain_beam'] = lambda: bake('rain_beam', [only(drawn('rain', 200, 160), 'beam')], _pk)
    d['rain_thread'] = lambda: bake('rain_thread', [only(drawn('rain', 200 + t, 160), 'thread') for t in range(14)], _pk)
    d['lift_rib'] = lambda: bake('lift_rib', [only(drawn('lift', 100, 192), 'rib')], _pk)
    d['lift_base'] = lambda: bake('lift_base', [only(drawn('lift', 100, 192), 'foam', 'floor')], _pk)

    def hoop():
        f = only(drawn('lift', 100, 192), 'hoop')[0]
        k = len(f[6]) // 4                                        # the hoops stand one after the other: the first whole one, round its own middle
        for i in range(4):
            b = f[6][i * k:i * k + k]
            y = np.mean([c[:, 1].mean() for c, _ in b])
            r = max(float(np.abs(c[:, [0, 2]]).max()) for c, _ in b)
            if r > fx.ride.CR * .8:
                return bake('lift_hoop', [[(*f[:6], [(c - [0, y, 0], fs) for c, fs in b])]], _pk)
        raise ValueError('no hoop')
    d['lift_hoop'] = hoop
    d['raft'] = lambda: bake('raft', [drawn('raft', 40)], _pk)
    d['soap'] = lambda: bake('soap', [drawn('soap', 60, lv + 100 * y) for lv in (1, 2, 3) for y in TALL], _pk)
    return d


def _one(n):
    if n in lasting():
        return [(n, *lasting()[n]())]
    life = fx.shots()[n][1]
    level = 450000 if len(fx.shots()[n]) > 3 else 0                # aimed: made looking straight ahead, the plugin turns it (NaraNumbers.aim(0))
    F = [drawn(n, t + .5, level) for t in range(int(np.ceil(life)))]
    sign = lambda x: x[5].rsplit('.', 1)[1] in T.FLAT
    out = [(n, *bake(n, [[x for x in f if not sign(x)] for f in F], _pk))]
    if any(sign(x) for f in F for x in f):
        out.append((n + '_sign', *bake(n + '_sign', [[x for x in f if sign(x)] for f in F], _pk)))
    return [x for x in out if x[2]]


def build(bedrock, java, workers=7):
    """-> (table for the plugin, {name: (peak faces, bytes)})"""
    files = {p: b for p, b in bedrock.items() if 'narashi/' in p or 'nara_' in p}
    names = [*fx.shots(), *lasting()]
    slow = ('boom', 'finale', 'blown', 'gather', 'hiccup', 'chain', 'cat', 'burst')
    names.sort(key=lambda n: (not n.startswith(slow), n))
    table, rep = {}, {}
    with ProcessPoolExecutor(workers, initializer=_start, initargs=(files,)) as ex:
        for rows in ex.map(_one, names):
            for n, out, t, f in rows:
                java.update(out)
                table[n] = t
                rep[n] = f, sum(map(len, out.values()))
    return table, rep


if __name__ == '__main__':
    import io
    import sys
    import time
    import zipfile
    import look
    a = time.time()
    java = {}
    table, rep = build(look.load(sys.argv[1]), java)
    for n, (f, b) in sorted(rep.items(), key=lambda x: -x[1][1])[:16]:
        print(n, f, b)
    z = io.BytesIO()
    with zipfile.ZipFile(z, 'w', zipfile.ZIP_DEFLATED) as o:
        for p, b in java.items():
            o.writestr(p, b)
    print(len(java), 'files', sum(map(len, java.values())) / 1e6, 'MB, zipped', len(z.getvalue()) / 1e6, round(time.time() - a), 's')
    if len(sys.argv) > 2:
        open(sys.argv[2], 'wb').write(z.getvalue())
        open(sys.argv[2] + '.json', 'wb').write(S.dumps(table))
