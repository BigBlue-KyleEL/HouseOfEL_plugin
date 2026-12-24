"""miriyoku's scythe V2 for Java: the finished Bedrock effects, played tick by tick, each moment written as one item model
(26.3 lets a model piece turn freely on all three axes, in our own order: Rz Ry Rx). An item display then flips through them.

One item per effect, "hel_weapons:fx/v2/<effect>", frame = custom_model_data. Model units = art pixels / scale (a model may only
reach 24 from its middle); the plugin scales the display back up. The plugin reads scythe_java.json: scale, and which frame when."""
import json
from collections import OrderedDict
from concurrent.futures import ProcessPoolExecutor

import numpy as np

import held
import view
from core import dumps, euler, png, rot
from rig import variant
from view_rig import play

HOOK = 24.9 * 16
LENGTHS = [40, 51, 65, 82, 104, 133, 169, 215, 273, 347, 430]      # a quarter apart; between them it is stretched
SIDE = [16, 24, 34, 48, 66, 90]
OPP = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west', 'up': 'down', 'down': 'up'}


# ---------------------------------------------------------------- faces -> model pieces

class Sheet:
    """All texels an effect uses, in one small picture."""

    def __init__(self):
        self.at, self.crops = OrderedDict(), []

    def put(self, crop):
        k = (crop.shape, crop.tobytes())
        if k not in self.at:
            self.at[k] = len(self.crops)
            self.crops.append(crop)
        return self.at[k]

    def pack(self):
        """-> (picture, [(x, y)]); shelves, tallest first, sides a multiple of 16"""
        order = sorted(range(len(self.crops)), key=lambda i: (-self.crops[i].shape[0], -self.crops[i].shape[1]))
        area = sum(c.shape[0] * c.shape[1] for c in self.crops)
        w = 16
        while w * w < area * 1.1 or w < max(c.shape[1] for c in self.crops):
            w *= 2
        at, x, y, h = {}, 0, 0, 0
        for i in order:
            ch, cw = self.crops[i].shape[:2]
            if x + cw > w:
                x, y, h = 0, y + h, 0
            at[i], x, h = (x, y), x + cw, max(h, ch)
        im = np.zeros((-(-(y + h) // 16) * 16, w, 4), np.uint8)
        for i, (x, y) in at.items():
            c = self.crops[i]
            im[y:y + c.shape[0], x:x + c.shape[1]] = c
        return im, at


def texel(sheet, tex, uv):
    """The bit of texture a face shows. -> (crop number, u0, v0, u1, v1 in texels of the crop) or None = nothing to see"""
    h, w = tex.shape[:2]
    u0, v0, du, dv = uv[0] * w, uv[1] * h, uv[2] * w, uv[3] * h
    a, b, c, d = min(u0, u0 + du), max(u0, u0 + du), min(v0, v0 + dv), max(v0, v0 + dv)
    x0, x1, y0, y1 = int(np.floor(a + .01)), int(np.ceil(b - .01)), int(np.floor(c + .01)), int(np.ceil(d - .01))
    x1, y1 = max(x1, x0 + 1), max(y1, y0 + 1)
    crop = tex[max(y0, 0):y1, max(x0, 0):x1].copy()
    if not crop.size or not (crop[..., 3] > 127).any():
        return None
    crop[..., 3] = np.where(crop[..., 3] > 127, 255, 0)
    crop[crop[..., 3] == 0] = 0
    if (crop == crop[0, 0]).all():
        return sheet.put(np.tile(crop[0, 0], (2, 2, 1))), .5, .5, 1.5, 1.5
    return sheet.put(crop), u0 - x0, v0 - y0, u0 + du - x0, v0 + dv - y0


def pieces(sheet, drawn, bad):
    """What view.draw_list shows -> [(middle, size, angles, bright, {face: (crop, u0, v0, u1, v1)})]"""
    out = []
    for _, _, uv, tex, bright, _, boxes in drawn:
        for c, faces in boxes:
            e = c[1:] - c[0]
            n = np.linalg.norm(e, axis=1)
            if n.max() < .05:
                continue
            flat = n < 1e-4
            ax = [e[i] / n[i] if not flat[i] else None for i in range(3)]
            if flat.sum() == 1:
                i = int(np.argmax(flat))
                ax[i] = np.cross(ax[(i + 1) % 3], ax[(i + 2) % 3])
            elif flat.sum() > 1:
                continue
            R = np.stack(ax, 1)
            if np.linalg.det(R) < 0 or np.abs(R.T @ R - np.eye(3)).max() > .06:
                bad.append(float(np.abs(R.T @ R - np.eye(3)).max()))
                if np.linalg.det(R) < 0:
                    continue
            u_, _, v_ = np.linalg.svd(R)
            R = u_ @ v_
            f = {}
            for i, name in faces:
                q = texel(sheet, tex, uv[i])
                if q:
                    f[name] = q
            if flat.any():                                        # a plane shows from both sides, as it does on Bedrock
                for name, (k, a, b, x, y) in list(f.items()):
                    f.setdefault(OPP[name], (k, a, y, x, b) if name in ('up', 'down') else (k, x, b, a, y))
            if f:
                out.append((c[0] + e.sum(0) / 2, np.where(flat, 0, n), euler(R), bright, f))
    return out


def model(ps, at, size, scale, tex, mid=np.zeros(3), display=None):
    """One item model. size = the sheet's (w, h)"""
    w, h = size
    els = []
    for c, s, a, bright, faces in ps:
        c, s = (c - mid) / scale + 8, s / scale / 2
        r = lambda v: [round(float(x), 3) for x in v]
        e = {'from': r(c - s), 'to': r(c + s), 'faces': {f: {'uv': [round(float(x), 4) for x in ((u0 + at[k][0]) * 16 / w, (v0 + at[k][1]) * 16 / h, (u1 + at[k][0]) * 16 / w, (v1 + at[k][1]) * 16 / h)],
                                                            'texture': '#0'} for f, (k, u0, v0, u1, v1) in faces.items()}}
        a = [round(float(x), 2) for x in a]
        if any(a):
            e['rotation'] = {'origin': r(c), 'x': a[0], 'y': a[1], 'z': a[2]}
        if bright:
            e['light_emission'], e['shade_direction_override'] = 15, 'up'
        els.append(e)
    m = {'textures': {'0': tex, 'particle': tex}, 'elements': els}
    if display:
        m['display'] = display
    return m


def dispatch(models):
    """Frame number -> model."""
    return {'model': {'type': 'minecraft:range_dispatch', 'property': 'minecraft:custom_model_data', 'entries': [
        {'threshold': i, 'model': {'type': 'minecraft:model', 'model': m}} for i, m in enumerate(models)]}}


# ---------------------------------------------------------------- which moments

def ticks(name, life):
    """The ticks a plain effect gets its own model for: every one; the long quiet endings every second."""
    if name.startswith('eclipse'):
        return [*range(0, 60), *range(60, 90, 3)]
    if name.startswith('exhale_') and name != 'exhale_cut':
        return [*range(0, 30), *range(30, 66, 2)]
    return list(range(int(np.ceil(life))))


def swing(t, n):
    """There and back again: what only drifts never jumps when the loop starts over."""
    t = t % (2 * n)
    return t if t < n else 2 * n - t


def moments(name, life):
    """-> [(key, how to draw it)]: key = what the plugin looks up; draw(pk) -> faces"""
    P = lambda t, v, fps=20: (lambda pk: play(pk, 'v2_' + name, v, t, fps=fps))
    kind = name.rsplit('_', 1)[0] if name[-2:] in ('_n', '_e') else name
    if kind == 'crescent':
        # drawn with its middle at 0: the plugin flies the display along; five ticks to unfold, then four that repeat, then it crumbles
        def wave(t, v, d):
            def go(pk):
                o = play(pk, 'v2_' + name, v, t)
                return [(q + [0, 0, d], n, uv, tex, br, r, [(c + [0, 0, d], f) for c, f in B]) for q, n, uv, tex, br, r, B in o]
            return go
        far = lambda t: min(10 + 19.2 * t + 16 * max(0, 1 - t / 5), 900)
        out = [(f'fly{t}', wave(t + .5, lambda _: variant(0, 0, 900), far(t + .5))) for t in range(9)]
        return out + [(f'stop{u}', wave(8.02 + u, lambda t: variant(1 if t > 7.5 else 0, 0, 160), 160)) for u in range(4)]
    if kind == 'hook_out':
        n = lambda L: L / 48
        out = [(f'fly{i}', P(n(L), lambda _, L=L: variant(0, 0, L))) for i, L in enumerate(LENGTHS)]
        return out + [(f'back{u}_{i}', P(n(L) + 1.6 + u, lambda t, L=L: variant(3 if t > n(L) + 1 else 0, 0, L)))
                      for u in range(6) for i, L in enumerate(LENGTHS) if i % 2]
    if kind == 'hook_in':
        return [(f'on{i}', P(9, lambda _, L=L: variant(1, 0, L))) for i, L in enumerate(LENGTHS)] + [
            (f'off{u}_{i}', P(9.5 + u, lambda t, L=L: variant(4 if t > 9 else 1, 0, L))) for u in range(4) for i, L in enumerate(LENGTHS) if i % 2]
    if kind == 'hook_side':
        return [(f'on{i}', P(6, lambda _, L=L: variant(0, 0, L))) for i, L in enumerate(SIDE)]
    if kind.startswith('hook_wrap'):
        return [(f't{t}', P(t + .5, lambda _: 0)) for t in range(18)]
    if kind == 'rift':
        J, I = lambda t: variant(1, 0, 0), lambda t: variant(0, 0, 0)

        def calm(t, v, joined):                                  # the splinters drift to and fro, the rest goes round in 12 ticks
            def go(pk):
                a, b = play(pk, 'v2_' + name, v, 36 + t), play(pk, 'v2_' + name, v, 36 + swing(t, 24))
                return [x for x in a if 'splint' not in x[5]] + [x for x in b if 'splint' in x[5]]
            return go
        return ([(f'open{t}', P(t + .5, I)) for t in range(8)] + [(f'wait{k}', calm(k * 2, I, 0)) for k in range(24)]
                + [(f'join{t}', P(12.5 + t, lambda x: variant(1 if x > 12 else 0, 0, 0))) for t in range(7)] + [(f'both{k}', calm(k * 2, J, 1)) for k in range(24)]
                + [(f'flare{t}', P(36.5 + t, lambda x: variant(2 if x > 36 else 1, 0, 0))) for t in range(4)]
                + [(f'shut{j}{t}', P(36.5 + t, lambda x, j=j: variant(9 if x > 36 else j, 0, 0))) for j in (0, 1) for t in range(4)])
    if kind == 'rift_link':
        return [(f't{t}', P(t + .5, lambda _: variant(0, 0, 160))) for t in range(7)]
    if kind.startswith('line_'):                                  # how far she really came, in steps of a block
        return [(f'{L}_{t}', P(t + .5, lambda _, L=L: L, 6)) for L in range(16, 145, 16) for t in range(int(np.ceil(life)))]
    ts = ticks(name, life)
    return [(f't{t}', P(t + .5, lambda _: 0, 4)) for t in ts]


# ---------------------------------------------------------------- the scythe in her hand, as the others see it

def in_hand(sheet, bad):
    """Her scythe itself while a skill runs: the orb's glow, breaking up, forming anew. -> ([(what lies under it, pieces)], {form: {skill: frames}})"""
    shots, seen, table = [(None, [])], {}, {}
    for form in 'ne':
        d = _pk.att[f'hel_weapons:miriyoku_scythe_{held.FORMS[form]}_v']
        table[form] = {}
        for sk in (0, *held.SKILLS):
            last = 1 if not sk else held.SKILLS[sk][1]
            v, row = {}, []
            for t in range(-1, min(last, 96 if sk > 17 else 40)):
                own = {'q': {'life_time': 5 + (t + .5) / 20, 'mark_variant': 0., 'modified_move_speed': 0., 'is_sprinting': 0.},
                       'v': {'attack_time': 0., 'fp_melee_spear_use_attachable_rotation_z': float(sk) if t >= 0 else 0., 'fp_melee_spear_attack_attachable_rotation_z': 5.}}
                e = {'v': v, 'c': {'is_first_person': 0., 'owning_entity': own, 'item_slot': 'main_hand'}, 'q': {'delta_time': .05}}
                if t >= 0:
                    e['ready'] = 1
                o = [x for x in view.draw_list(_pk, d, e, 1 + t / 20) if not x[5].endswith('.aura')]
                if t < 0:
                    continue
                base = None
                if not sk:
                    continue
                if [x[5].split('.')[-1] for x in o if 'scythe_' in x[5] or 'flash' in x[5]] in (['scythe_n'], ['scythe_e']):
                    i = next(i for i, x in enumerate(o) if 'scythe_' in x[5])
                    f = o[i][5][-1]
                    if f in REST and REST[f].shape == o[i][0].shape and np.abs(REST[f] - o[i][0]).max() < .01:
                        base = f
                        o.pop(i)
                ps = pieces(sheet, o, bad)
                k = (base, repr([(c.round(2).tolist(), n.round(2).tolist(), a.round(1).tolist(), br, f) for c, n, a, br, f in ps]))
                if k not in seen:
                    seen[k] = len(shots)
                    shots.append((base, ps))
                row.append(seen[k])
            if sk:
                table[form][sk] = row
    return shots, table


REST = {}


def _hand():
    sheet, bad = Sheet(), []
    d = {f: _pk.att[f'hel_weapons:miriyoku_scythe_{held.FORMS[f]}_v'] for f in 'ne'}
    for f in 'ne':                                                # both forms at rest first: the change shows either
        v = {}
        for i in (0, 1):
            own = {'q': {'life_time': 5 + i / 20, 'mark_variant': 0., 'modified_move_speed': 0., 'is_sprinting': 0.}, 'v': {'attack_time': 0.}}
            e = {'v': v, 'c': {'is_first_person': 0., 'owning_entity': own, 'item_slot': 'main_hand'}, 'q': {'delta_time': .05}, **({'ready': 1} if i else {})}
            o = view.draw_list(_pk, d[f], e, 1 + i / 20)
        REST[f] = next(x[0] for x in o if x[5].endswith('scythe_' + f))
    shots, table = in_hand(sheet, bad)
    im, at = sheet.pack()
    tex, out, faces, entries = 'hel_weapons:item/fx/v2/hand', {}, 0, []
    out['assets/hel_weapons/textures/item/fx/v2/hand.png'] = png(im)
    for i, (base, ps) in enumerate(shots):
        parts = [f'hel_weapons:item/miriyoku/{held.FORMS[base]}_scythe_v'] if base else []
        if ps:
            lo, hi = np.min([c - np.linalg.norm(n) / 2 for c, n, *_ in ps], 0), np.max([c + np.linalg.norm(n) / 2 for c, n, *_ in ps], 0)
            mid, scale = ((lo + hi) / 2).round(2), max(round(float((hi - lo).max()) / 2 / 23.8, 3), .25)
            assert scale <= 4, scale                             # the game's own limit
            # her scythe's own place in the hand: turned 90 degrees, 24 pixels back
            show = {'rotation': [90, 0, 0], 'translation': [float(mid[0]), float(-mid[2]), float(mid[1]) - 24], 'scale': [scale] * 3}
            out[f'assets/hel_weapons/models/item/fx/v2/hand/{i}.json'] = dumps(model(ps, at, (im.shape[1], im.shape[0]), scale, tex, mid, {
                'thirdperson_righthand': show, 'thirdperson_lefthand': show}))
            parts.append(f'hel_weapons:item/fx/v2/hand/{i}')
            faces += sum(len(p[4]) for p in ps)
        ms = [{'type': 'minecraft:model', 'model': m} for m in parts]
        entries.append({'threshold': i, 'model': {'type': 'minecraft:empty'} if not ms else ms[0] if len(ms) == 1 else {'type': 'minecraft:composite', 'models': ms}})
    out['assets/hel_weapons/items/fx/v2/hand.json'] = dumps({'model': {'type': 'minecraft:range_dispatch', 'property': 'minecraft:custom_model_data', 'entries': entries}})
    return 'hand', out, table, faces, (len(bad), max(bad, default=0.)), im.shape[:2]


def _sun(name):
    """The flat eclipse: one picture a tick on a display that turns to its viewer."""
    n = 'v2_' + name
    d = _pk.ent['hel_weapons:' + n]
    pics = next(iter(_pk.rc[next(iter(d['render_controllers'][0]))]['arrays']['textures'].values()))
    an = _pk.anim[d['animations']['go']]['bones']
    big = float(np.ptp(next(x[0] for x in _pk.geo[d['geometry']['sun']].values() if len(x[0]))[..., 0]))
    sheet, shots = Sheet(), []
    for t, p in enumerate(pics):
        z = float(view.channel(an['sun_face']['scale'], (t + .5) / 20, {})[0])
        y = float(view.channel(an['sun_at']['position'], (t + .5) / 20, {})[1])
        f = texel(sheet, _pk.texture(d['textures'][p.split('.')[1]]), (0, 0, 1, 1))
        if f:
            k, a, b, x, w = f
            shots.append((t, [(np.array([0, y, 0]), np.array([big * z, big * z, 0]), np.zeros(3), True, {'south': f, 'north': (k, x, b, a, w)})]))
    return name, sheet, shots


_pk = None


def _start(files):
    global _pk
    _pk = view.Pack(files)


def _one(job):
    name, life = job
    if name == 'hand':
        return _hand()
    sheet, bad, shots = Sheet(), [], []
    if name.startswith('sun'):
        _, sheet, shots = _sun(name)
        shots = [(f't{t}', ps) for t, ps in shots]
    else:
        for key, draw in moments(name, life):
            shots.append((key, pieces(sheet, draw(_pk), bad)))
    reach = max((float((np.abs(c) + np.linalg.norm(s) * .5).max()) for _, ps in shots for c, s, *_ in ps), default=1.)
    scale = round(max(reach / 23.9, .5), 3)
    out, frames, models, same = {}, {}, [], {}
    im, at = sheet.pack() if sheet.crops else (np.zeros((16, 16, 4), np.uint8), {})
    tex, faces = f'hel_weapons:item/fx/v2/{name}', 0
    out[f'assets/hel_weapons/textures/item/fx/v2/{name}.png'] = png(im)
    for key, ps in shots:
        body = dumps(model(ps, at, (im.shape[1], im.shape[0]), scale, tex))
        if body not in same:
            same[body] = len(models)
            faces += sum(len(p[4]) for p in ps)
            m = f'fx/v2/{name}/{len(models)}'
            out[f'assets/hel_weapons/models/item/{m}.json'] = body
            models.append(f'hel_weapons:item/{m}')
        frames[key] = same[body]
    out[f'assets/hel_weapons/items/fx/v2/{name}.json'] = dumps(dispatch(models))
    return name, out, {'scale': scale, 'frames': frames}, faces, (len(bad), max(bad, default=0.)), im.shape[:2]


def build(bedrock, lives, workers=5):
    """bedrock: the finished pack's files. lives: {effect: ticks or None}. -> (Java files, table for the plugin, report)"""
    files = {p: b for p, b in bedrock.items() if '/v2' in p or '_v2' in p or 'miriyoku' in p}
    names = [n for n in lives if n[-2:] != '_h' or n.startswith('sun')] + ['hand']
    slow = ('hand', 'eclipse_o', 'exhale_o', 'hook_in', 'hook_out', 'rift_n', 'rift_e', 'cres_burst')
    names.sort(key=lambda n: (not n.startswith(slow), n))
    out, table, report = {}, {}, []
    with ProcessPoolExecutor(workers, initializer=_start, initargs=(files,)) as pool:
        for name, f, t, faces, bad, size in pool.map(_one, [(n, lives.get(n)) for n in names]):
            out.update(f)
            table[name] = t
            report.append((name, sum('/models/' in p for p in f), faces, bad, size))
    return out, table, report


if __name__ == '__main__':
    import sys
    import time
    import zipfile
    import scythe_build
    a = time.time()
    with zipfile.ZipFile(sys.argv[1]) as z:
        names = z.namelist()
        root = '' if any(x.startswith('entity/') for x in names) else next(x.split('/')[0] for x in names) + '/'
        files = {x[len(root):]: z.read(x) for x in names if not x.endswith('/')}
    lives = {}
    for line in open(sys.argv[2], encoding='utf-8'):
        n, t = line.split()
        lives[n] = None if t == '-' else float(t)
    out, table, rep = build(files, lives)
    for r in rep:
        print(*r)
    print('models', sum(r[1] for r in rep), 'faces', sum(r[2] for r in rep), 'MB', sum(map(len, out.values())) / 1e6, round(time.time() - a), 's')
    if len(sys.argv) > 3:
        import pickle
        pickle.dump((out, table), open(sys.argv[3], 'wb'))
