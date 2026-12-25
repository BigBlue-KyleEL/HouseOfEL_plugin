"""Bubbles in her own view that belong to a clip (Kyle: "running bubbles also show in her own view, small and faint, right of the
staff's ring"): while she runs one slips out of the lantern every fifth tick, and the one she blows for herself while she rests.
A second, see-through model on the staff she holds; the view's own axes, so it never covers the middle."""
import json
import math

import numpy as np

import clips as C
import k1, k2  # noqa: E401
import nfx

from core import AID, GID, RID, dumps, png, r3
from fx import FRAME, RAD, pw, wob
from tape import shape

SLOTS = 4


def places():
    """Where a running bubble starts and drifts, for the four footfalls of a run (units from her eye: x right, y up, z behind)."""
    H = C.X.fpsolve(C.X.FP['run'][0](), True)
    o = []
    for i in range(SLOTS):
        r = nfx.rnd(i, 17)
        life = 10 + r.uniform(0, 5)
        o.append((k2.lanfp(H, 5. * i), .10 + .34 * r.uniform(), .42 + .22 * r.uniform(), life, 1.25 + .75 * r.uniform()))
    return o


def blown():
    """The bubble she blows for herself while she rests (idle_blow): its ticks and where it is then."""
    H = C.X.fpsolve(C.X.FP['idle_blow'][0](), False)
    ts = [51, 58, 66, 74, 82, 90, 98, 106, 114, 118]
    P = []
    for t in ts:
        g = nfx.S1((t - 51) / 29.)
        if t < 82:
            P.append(k2.lanfp(H, t) + [-1.5 * g, .4 * g, -2 - 3 * g])
        else:
            q = nfx.S1((t - 82) / 34.)
            s = np.array([17.5, -9, -34.])
            P.append(s + (np.array([13, 11, -38.]) - s) * q)
    P = np.array(P)
    return ts, P


def build(out):
    f = 'attachables/hel_weapons/narashi/narashi_staff.json'
    a = json.loads(out[f])
    d = a['minecraft:attachable']['description']
    run, blow = C.ID['run'], C.ID['idle_blow']
    B = [nfx.ball(6, 'n', i, 76, 0) for i in range(4)], [nfx.ball(12, 'n', i, 76, 0) for i in range(4)]
    from fx import stack
    tex = [stack(x.tex[0], y.tex[0]) for x, y in zip(*B)]
    dy = B[0][0].tex[0].shape[0]
    # the model hangs on the hand bone like the staff; the view's middle is the staff's own origin there
    at = lambda p: [r3(p[0]), r3(p[1]), r3(-p[2])]
    bones = [{'name': 'held', 'pivot': [0, 24, 0], 'binding': "c.is_first_person ? 'body' : q.item_slot_to_bone_name(c.item_slot)"}]
    anim = {}
    eye = C.EYE

    def add(name, m, y0, size, pos, scale):
        cubes = [{**c, 'uv': {k: {**u, 'uv': [u['uv'][0], u['uv'][1] + y0]} for k, u in c['uv'].items()}} for c in shape(m, None, size, True).cubes]
        e = [float(v) for v in eye]
        put = lambda c: {**c, 'origin': [r3(c['origin'][i] + e[i], 4) for i in range(3)]}
        bones.append({'name': name, 'parent': 'held', 'pivot': [r3(v) for v in e], 'cubes': [put(c) for c in cubes]})
        anim[name] = {'position': pos, 'scale': scale}
    for i, (p, vx, vy, life, size) in enumerate(places()):
        u = f'v.r{i}'
        x, y, z = at(p)
        add(f'own_r{i}', B[0][0], 0, 1., [f'{x} + {r3(vx)} * {u} + 0.3 * math.sin({u} * 25.8 + {r3(i * RAD)})', f'{y} + {r3(vy)} * {u}', f'{z} - 0.1 * {u}'],
            f'{u} < {r3(life)} ? {r3(size)} * v.rg * math.min(1, {u} / 3 + 0.3) * math.min(1, ({r3(life)} - {u}) / 2) : 0')
    ts, P = blown()
    w = wob(1.)
    k = f'v.bt < 51 || v.bt > 119 ? 0 : {pw("v.bt", [51, 82, 117, 118.5, 119], [1.8, 10.8, 11.4, 14, 0])}'
    add('own_blow', B[1][0], dy, 1., [pw('v.bt', ts, list(P[:, 0])), pw('v.bt', ts, list(P[:, 1])), pw('v.bt', ts, list(-P[:, 2]))], [f'({k}) * {x}' for x in w])
    h, wd = tex[0].shape[:2]
    n = 'nara_own'
    out[f'models/entity/hel_weapons/narashi/{n}.geo.json'] = dumps({'format_version': '1.12.0', 'minecraft:geometry': [{'description': {
        'identifier': f'{GID}{n}', 'texture_width': wd, 'texture_height': h, 'visible_bounds_width': 8, 'visible_bounds_height': 8, 'visible_bounds_offset': [0, 2, 0]}, 'bones': bones}]})
    from tape import fade
    for i, t in enumerate(tex):
        t = t.copy()
        t[:dy] = fade(t[:dy], .8)                                 # the running ones: faint
        out[f'textures/entity/hel_weapons/narashi/{n}/{i}.png'] = png(t)
        d['textures'][f'own{i}'] = f'textures/entity/hel_weapons/narashi/{n}/{i}'
    out[f'animations/hel_weapons/narashi/{n}.animation.json'] = dumps({'format_version': '1.8.0', 'animations': {f'{AID}{n}': {'loop': True, 'bones': anim}}})
    out[f'render_controllers/hel_weapons_{n}.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': {f'{RID}{n}': {
        'arrays': {'textures': {'Array.own': [f'Texture.own{i}' for i in range(4)]}}, 'geometry': 'Geometry.own', 'materials': [{'*': 'Material.own'}],
        'textures': [f'Array.own[{FRAME.replace("v.t / 4", "v.now * 5")}]'], 'ignore_lighting': True}}})
    d['materials']['own'] = 'entity_alphablend'
    d['geometry']['own'] = f'{GID}{n}'
    d['animations']['own'] = f'{AID}{n}'
    s = d['scripts']
    s['initialize'].append('v.rg = 0; v.bt = 0;')
    c = 'v.now * 20'
    s['pre_animation'] += [f'v.rg = math.clamp(v.rg + (v.n == {run} ? 1 : -1) * q.delta_time * 4, 0, 1); v.bt = v.n == {blow} ? v.t * 20 : 0;',
                           *[f'v.r{i} = math.mod({c} - {5 * i} + 20, 20);' for i in range(SLOTS)]]
    s['animate'].append({'own': 'v.fp && (v.rg > 0 || v.bt > 50)'})
    d['render_controllers'].append({f'{RID}{n}': f'v.fp && (v.rg > 0 || (v.bt > 50 && v.bt < 119))'})
    out[f] = dumps(a)
