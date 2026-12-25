"""The bubbles for Java: the very same sheets as Bedrock's, read back from the finished pack and written as item models. Order counts
in both games (far wall, what is inside, near wall), and every see-through sheet shows from one side only."""
import json

import numpy as np

import clips  # noqa: F401  (the toolkit's path)
import core as S
import view as V
from java_bake import OPP

A = 'assets/hel_weapons/'


def elements(faces, size=(1., 1.), scale=1., mid=(0, 0, 0), glass=True, at=(0., 0.)):
    """view's faces -> item model pieces round 8,8,8. size, at = the picture's place in the texture, as parts of it."""
    out = []
    for _, _, uv, _, _, _, boxes in faces:
        for c, fs in boxes:
            e = c[1:] - c[0]
            n = np.linalg.norm(e, axis=1)
            flat = n < 1e-4
            if flat.sum() > 1:
                continue
            ax = [e[i] / n[i] if not flat[i] else None for i in range(3)]
            if flat.any():
                i = int(np.argmax(flat))
                ax[i] = np.cross(ax[(i + 1) % 3], ax[(i + 2) % 3])
            a = S.euler(np.stack(ax, 1))
            m, h = (c[0] + e.sum(0) / 2 - mid) / scale + 8, n / scale / 2
            r = lambda v: [round(float(x), 4) for x in v]
            f = {}
            for i, name in fs:
                u, v, du, dv = uv[i]
                f[name] = {'uv': r(np.array([at[0] + u * size[0], at[1] + v * size[1], at[0] + (u + du) * size[0], at[1] + (v + dv) * size[1]]) * 16), 'texture': '#0'}
            if flat.any() and not glass:
                for name, q in list(f.items()):
                    x0, y0, x1, y1 = q['uv']
                    f.setdefault(OPP[name], {**q, 'uv': [x0, y1, x1, y0] if name in ('up', 'down') else [x1, y0, x0, y1]})
            q = {'from': r(m - h), 'to': r(m + h), 'shade_direction_override': 'up', 'light_emission': 15, 'faces': f}
            if np.abs(a).max() > .01:
                q['rotation'] = {'origin': r(m), 'x': round(float(a[0]), 2), 'y': round(float(a[1]), 2), 'z': round(float(a[2]), 2)}
            out.append(q)
    return out


def item(java, name, els, frames, ticks=4, folder='fx', items=True):
    """frames: the pictures, one after the other."""
    tex = f'hel_weapons:item/{folder}/{name}'
    h, w = frames[0].shape[:2]
    java[f'{A}textures/item/{folder}/{name}.png'] = S.png(np.concatenate(frames))
    if len(frames) > 1:
        java[f'{A}textures/item/{folder}/{name}.png.mcmeta'] = S.dumps({'animation': {'frametime': ticks, 'width': w, 'height': h}})
    java[f'{A}models/item/{folder}/{name}.json'] = S.dumps({'textures': {'0': tex, 'particle': tex}, 'elements': els})
    if items:
        java[f'{A}items/fx/{name}.json'] = S.dumps({'model': {'type': 'minecraft:model', 'model': tex}})


def still(pk, ident, part):
    """One part of an entity as it is made (no movement). -> (faces, its textures in order)"""
    d = pk.ent['hel_weapons:' + ident]
    geo = pk.geo[d['geometry'][part]]
    W, o = {}, []
    for b, (q, n, uv, pv, r0, par, boxes) in geo.items():
        R = S.rot(r0)
        T = pv - R @ pv
        if par:
            Q, u = W[par]
            R, T = Q @ R, Q @ T + u
        W[b] = (R, T)
        if len(q):
            o.append((q @ R.T + T, n @ R.T, uv, None, True, None, [(c @ R.T + T, f) for c, f in boxes]))
    k = sorted((t for t in d['textures'] if t.startswith(part) and t[len(part):].isdigit()), key=lambda t: int(t[len(part):]))
    return o, [pk.texture(d['textures'][t]) for t in k]


def build(bedrock, java):
    pk = V.Pack({p: b for p, b in bedrock.items() if 'narashi/' in p or 'bubble3d_' in p or 'orb3d_' in p})
    for e, n in (('bubble3d', 'mote'), ('orb3d', 'orb')):
        for pal in 'nsgw':
            if f'hel_weapons:{e}_{pal}' in pk.ent:
                f, t = still(pk, f'{e}_{pal}', 'b')
                item(java, f'narashi_{n}_{pal}', elements(f), t)
    import fx
    # the ride bubble's three parts, each round the ball's own middle
    tex, view = fx.ride_bubble()[1], {}
    g = json.loads(S.dumps(fx.ride_bubble()[0]))
    pr = V.Pack({'models/entity/x.geo.json': S.dumps(g)}).geo['geometry.hel_weapons.ride_bubble']
    for b, (q, n, uv, pv, r0, par, boxes) in pr.items():
        view.setdefault(b.split('_')[0], []).append((q, n, uv, None, True, None, boxes))
    for part, name in (('film', 'ride_film'), ('foam', 'ride_foam'), ('beads', 'ride_beads')):
        java.pop(f'{A}textures/item/maw/{name}.png.mcmeta', None)
        item(java, name, elements(view[part], mid=(0, -10.5, 0)), [tex], folder='maw')
