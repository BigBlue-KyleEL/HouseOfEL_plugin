"""miriyoku's scythe V2: the baker. An effect is a function of time (ticks) that lists boxes and panels; this turns it into
one Bedrock entity (a bone per box, keyframes, a small texture per tick) and into Java item models (one per tick).

Space = the toolkit's: 16 units a block, -z ahead of her, +x her right, feet at y 0. Bedrock's files mirror x: positions
(-x, y, z), angles (-x, -y, z)."""
import io
import json

import numpy as np
from PIL import Image

PAL = {'n': [(255, 236, 232), (255, 44, 56), (206, 12, 34), (112, 0, 16), (54, 0, 10), (150, 4, 22)],
       'e': [(246, 214, 236), (204, 22, 74), (132, 6, 50), (66, 0, 40), (26, 0, 22), (92, 18, 112)]}
PIX = 8                                    # texels a ring panel is wide
GID = 'geometry.hel_weapons.v2.'
AID = 'animation.hel_weapons.v2.'
RID = 'controller.render.hel_weapons.v2.'


def C1(x):
    return np.clip(x, 0, 1)


def ss(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def noise(x, y, seed):
    g = np.random.default_rng(seed).random((97, 97))
    x, y = np.asarray(x, float), np.asarray(y, float)
    x0, y0 = np.floor(x).astype(int), np.floor(y).astype(int)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = lambda i, j: g[(y0 + j) % 97, (x0 + i) % 97]
    return (a(0, 0) * (1 - fx) + a(1, 0) * fx) * (1 - fy) + (a(0, 1) * (1 - fx) + a(1, 1) * fx) * fy


def pchip(xk, yk):
    """Monotone cubic through the keys (what scipy's PchipInterpolator draws; no scipy on this PC)."""
    x, y = np.asarray(xk, float), np.asarray(yk, float)
    y = y.reshape(len(x), -1)
    h, d = np.diff(x)[:, None], np.diff(y, axis=0) / np.diff(x)[:, None]
    m = np.zeros_like(y)
    for i in range(1, len(x) - 1):
        w1, w2 = 2 * h[i] + h[i - 1], h[i] + 2 * h[i - 1]
        ok = d[i - 1] * d[i] > 0
        with np.errstate(divide='ignore', invalid='ignore'):
            m[i] = np.where(ok, (w1 + w2) / (w1 / d[i - 1] + w2 / d[i]), 0)

    def end(h0, h1, d0, d1):
        v = ((2 * h0 + h1) * d0 - h0 * d1) / (h0 + h1)
        v = np.where(np.sign(v) != np.sign(d0), 0, v)
        return np.where((np.sign(d0) != np.sign(d1)) & (np.abs(v) > 3 * np.abs(d0)), 3 * d0, v)
    m[0], m[-1] = end(h[0], h[1], d[0], d[1]), end(h[-1], h[-2], d[-1], d[-2])

    def f(t):
        i = int(np.clip(np.searchsorted(x, t) - 1, 0, len(x) - 2))
        s = (t - x[i]) / h[i]
        return (y[i] * (1 + 2 * s) * (1 - s) ** 2 + h[i] * m[i] * s * (1 - s) ** 2
                + y[i + 1] * s * s * (3 - 2 * s) + h[i] * m[i + 1] * s * s * (s - 1))
    return f


# ---------------------------------------------------------------- rotations: R = Rz @ Ry @ Rx, degrees

def rot(a):
    x, y, z = np.radians(np.asarray(a, float))
    cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
    return (np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
            @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]))


def euler(m):
    return np.degrees([np.arctan2(m[2, 1], m[2, 2]), np.arcsin(np.clip(-m[2, 0], -1, 1)), np.arctan2(m[1, 0], m[0, 0])])


def near(e, prev):
    """The same turn written so that it follows on from the last key."""
    e = np.asarray(e, float)
    if prev is None:
        return e
    best = None
    for v in (e, np.array([e[0] + 180, 180 - e[1], e[2] + 180])):
        v = prev + ((v - prev + 180) % 360 - 180)
        if best is None or np.abs(v - prev).sum() < np.abs(best - prev).sum():
            best = v
    return best


def frame(d, spin=0.):
    d = np.asarray(d, float) / np.linalg.norm(d)
    a = np.cross(d, [0, 1., 0]) if abs(d[1]) < .95 else np.cross(d, [1., 0, 0])
    a /= np.linalg.norm(a)
    b = np.cross(a, d)
    c, s = np.cos(np.radians(spin)), np.sin(np.radians(spin))
    return np.stack([a * c + b * s, d, np.cross(a * c + b * s, d)], 1)


# ---------------------------------------------------------------- what an effect returns

class Boxes:
    """n boxes of one part. ang: their angles (n, 3) or None. ids: which box is which from tick to tick."""

    def __init__(self, part, ids, c, size, col, ang=None, bar=False):
        self.part, self.bar = part, bar
        self.ids = [int(i) for i in ids]
        self.c = np.asarray(c, float).reshape(-1, 3)
        n = len(self.c)
        size = np.asarray(size, float)
        self.size = (np.broadcast_to(size, (n, 3)) if size.shape == (3,) else np.repeat(size.reshape(-1, 1), 3, 1)
                     if size.ndim == 1 else size).astype(float)
        self.col = np.broadcast_to(np.asarray(col, int), (n,))
        self.ang = np.zeros((n, 3)) if ang is None else np.asarray(ang, float).reshape(-1, 3)
        assert len(self.ids) == n == len(self.size) == len(self.ang), part


def bars(part, ids, a, b, w, col):
    """Long thin pixels from a to b: the long side is the box's own y."""
    a, b = np.asarray(a, float).reshape(-1, 3), np.asarray(b, float).reshape(-1, 3)
    d = b - a
    n = np.linalg.norm(d, axis=1)
    w = np.broadcast_to(np.asarray(w, float), (len(a),))
    ang = np.stack([np.degrees(np.arccos(np.clip(d[:, 1] / np.maximum(n, 1e-9), -1, 1))), np.degrees(np.arctan2(d[:, 0], d[:, 2])),
                    0 * n], 1)
    return Boxes(part, ids, (a + b) / 2, np.stack([w, n, w], 1), col, ang, True)


class Panels:
    """n flat panels of one part: corners (top left, top right, bottom left, bottom right) and where each lies in the
    texture (x, y, w, h in texels). img: the texture as it is now."""

    def __init__(self, part, q, uv, img, ids=None):
        self.part, self.q, self.uv, self.img = part, np.asarray(q, float), [tuple(map(float, u)) for u in uv], img
        self.ids = list(range(len(self.q))) if ids is None else [int(i) for i in ids]


class Shape:
    """A fixed little model (a soul, the claw): its cubes round 0 and its texture."""

    def __init__(self, cubes, tex, faces, quads):
        self.cubes, self.tex, self.faces, self.quads = cubes, tex, faces, quads


class Rigid:
    """n copies of one shape, each with a place, angles and a size."""

    def __init__(self, part, ids, c, ang, scale, shape, tex=None):
        self.tex = tex                            # its picture now, when that changes
        self.part, self.ids, self.shape = part, [int(i) for i in ids], shape
        self.c, self.ang = np.asarray(c, float).reshape(-1, 3), np.asarray(ang, float).reshape(-1, 3)
        self.scale = np.asarray(scale, float).reshape(-1)


def fit(q):
    """A panel's corners as middle, angles, width, height."""
    c = q.mean(0)
    x = (q[1] - q[0] + q[3] - q[2]) / 2
    y = (q[0] - q[2] + q[1] - q[3]) / 2
    w, h = np.linalg.norm(x), np.linalg.norm(y)
    y = y / max(h, 1e-9)
    x = x - y * (x @ y)
    x /= max(np.linalg.norm(x), 1e-9)
    z = np.cross(x, y)
    return c, np.stack([x, y, z], 1), w, h


# ---------------------------------------------------------------- baking

def png(a):
    b = io.BytesIO()
    (a if isinstance(a, Image.Image) else Image.fromarray(np.asarray(a, np.uint8))).save(b, 'PNG', optimize=True)
    return b.getvalue()


def dumps(d):
    return json.dumps(d, separators=(',', ':')).encode('utf-8')


def r3(v, n=3):
    v = round(float(v), n) + 0.
    return int(v) if v == int(v) else v


def thin(keys, tol):
    """Drop every key a straight line between its neighbours already gives."""
    out, a = [0], 0
    v = np.array([k[1] for k in keys])
    t = np.array([k[0] for k in keys])
    while a < len(keys) - 1:
        b = a + 1
        while b + 1 < len(keys):
            u = (t[a + 1:b + 1] - t[a]) / (t[b + 1] - t[a])
            if np.abs(v[a] + (v[b + 1] - v[a]) * u[:, None] - v[a + 1:b + 1]).max() > tol:
                break
            b += 1
        out.append(b)
        a = b
    return [keys[i] for i in out]


def tkey(ticks):
    return f'{max(0., ticks) / 20:.4f}'


class Part:
    """How one part is drawn. lit: shaded by the world's light. cross: a small glowing pixel as three crossing planes and a bar
    as two (every plane shows from both sides), instead of six faces."""

    def __init__(self, pal=None, lit=False, step=.5, tol=(.12, 1.2, .03), cross=None, groups=4, fps=1):
        self.pal, self.lit, self.step, self.tol, self.groups, self.fps = pal, lit, step, tol, groups, fps
        self.cross = (not lit) if cross is None else cross


def cube(c, size, faces):
    """One Bedrock cube round the point c (toolkit space). faces: {name: (u, v, w, h)}"""
    s = [r3(v) for v in size]
    uv = {}
    for f, (u, v, w, h) in faces.items():
        uv[f] = {'uv': [r3(u + w), r3(v + h)], 'uv_size': [r3(-w), r3(-h)]} if f in ('up', 'down') else {'uv': [r3(u), r3(v)], 'uv_size': [r3(w), r3(h)]}
    return {'origin': [r3(-c[0] - size[0] / 2), r3(c[1] - size[1] / 2), r3(c[2] - size[2] / 2)], 'size': s, 'uv': uv}


ALL = ('north', 'south', 'east', 'west', 'up', 'down')


def box_cubes(size, cell, cross, bar):
    """The cubes that draw one box of this size round 0, painted with one texture cell."""
    x, y, z = size
    if cross and bar:
        return [cube((0, 0, 0), (x, y, 0), {'south': cell}), cube((0, 0, 0), (0, y, z), {'west': cell})]
    if cross:
        return [cube((0, 0, 0), (x, y, 0), {'south': cell}), cube((0, 0, 0), (0, y, z), {'west': cell}), cube((0, 0, 0), (x, 0, z), {'up': cell})]
    return [cube((0, 0, 0), size, {f: cell for f in ALL})]


class Entity:
    """One effect as one Bedrock entity. fn(t) lists Boxes and Panels; parts says how each part is drawn."""

    def __init__(self, name, fn, t0, t1, parts, bounds=(24, 16), root=None, hide=None):
        # root: an animation for one bone that carries everything (its values are formulas). hide: {part: {id: formula while it shows}}
        self.root, self.hide = root, hide or {}
        self.name, self.fn, self.t0, self.t1, self.parts, self.bounds = name, fn, t0, t1, parts, bounds
        self.data, self.faces, self.bones = {}, {}, 0
        self.sample()

    def sample(self):
        dt = .5
        self.ts = [round(self.t0 + i * dt, 3) for i in range(int(round((self.t1 - self.t0) / dt)) + 1)]
        for t in self.ts:
            for g in self.fn(t):
                d = self.data.setdefault(g.part, {'box': isinstance(g, Boxes), 'items': {}, 'tex': {}, 'uv': {}})
                if isinstance(g, Boxes):
                    for i, c, s, k, a in zip(g.ids, g.c, g.size, g.col, g.ang):
                        d['items'].setdefault(i, []).append((t, c, a, s, int(k)))
                    d['bar'] = g.bar
                elif isinstance(g, Rigid):
                    d['shape'] = g.shape
                    if g.tex is not None:
                        d['tex'][t] = g.tex
                    for i, c, a, k in zip(g.ids, g.c, g.ang, g.scale):
                        d['items'].setdefault(i, []).append((t, c, a, np.full(3, k), 0))
                else:
                    for i, q, uv in zip(g.ids, g.q, g.uv):
                        c, m, w, h = fit(q)
                        d['items'].setdefault(i, []).append((t, c, m, np.array([w, h, 1.]), 0))
                        d['uv'][i] = uv
                    d['tex'][t] = g.img
        missing = {p for p in self.data if p not in self.parts}
        assert not missing, (self.name, missing)

    def root_of(self, p):
        return self.root

    # ---- Bedrock
    def write(self, out, folder='v2'):
        n = self.name
        ent = {'identifier': f'hel_weapons:{n}', 'materials': {'default': 'entity_alphatest'}, 'textures': {}, 'geometry': {}, 'animations': {},
               'scripts': {'animate': []}, 'render_controllers': []}
        rcs, anims = {}, {}
        for p, d in self.data.items():
            cfg = self.parts[p]
            bones, an, vis = self.part_bones(p, d, cfg)
            root = self.root_of(p)
            if root:
                bones = [{'name': f'{p}_root', 'pivot': [0, 0, 0]}] + [{**x, 'parent': f'{p}_root'} for x in bones]
                an[f'{p}_root'] = root
            for i, when in self.hide.get(p, {}).items():
                vis += [{x['name']: when} for x in bones if x['name'].endswith(f'_{i}')]
            ticks = [t for v in d['items'].values() for t in (v[0][0], v[-1][0])]
            a, b = min(ticks), max(ticks) + .5
            frames = self.textures(p, d, cfg, a, b)
            ent['geometry'][p] = f'{GID}{n}.{p}'
            w, h = frames[0].shape[1], frames[0].shape[0]
            out[f'models/entity/hel_weapons/{folder}/{n}.{p}.geo.json'] = dumps({'format_version': '1.12.0', 'minecraft:geometry': [{
                'description': {'identifier': f'{GID}{n}.{p}', 'texture_width': w, 'texture_height': h, 'visible_bounds_width': self.bounds[0],
                                'visible_bounds_height': self.bounds[1], 'visible_bounds_offset': [0, 2, 0]}, 'bones': bones}]})
            names, seen = [], {}
            for k, f in enumerate(frames):
                blob = png(f)
                if blob not in seen:
                    seen[blob] = f'{p}{len(seen)}'
                    path = f'textures/entity/hel_weapons/{folder}/{n}/{seen[blob]}'
                    out[path + '.png'] = blob
                    ent['textures'][seen[blob]] = path
                names.append('Texture.' + seen[blob])
            fps = 20 * cfg.fps
            pick = names[0] if len(set(names)) == 1 else f"Array.{p}[math.clamp(math.floor(q.life_time * {fps} - {r3((a - self.t0) * cfg.fps)}), 0, {len(names) - 1})]"
            rc = {'geometry': f'Geometry.{p}', 'materials': [{'*': 'Material.default'}], 'textures': [pick], 'part_visibility': vis}
            if len(set(names)) > 1:
                rc['arrays'] = {'textures': {f'Array.{p}': names}}
            if not cfg.lit:
                rc['ignore_lighting'] = True
            rcs[f'{RID}{n}.{p}'] = rc
            ent['render_controllers'].append({f'{RID}{n}.{p}': f'q.life_time >= {r3((a - self.t0) / 20)} && q.life_time < {r3((b - self.t0) / 20)}'})
            if an:
                anims[f'{AID}{n}.{p}'] = {'loop': 'hold_on_last_frame', 'animation_length': r3((self.t1 - self.t0) / 20, 4), 'bones': an}
                ent['animations'][p] = f'{AID}{n}.{p}'
                ent['scripts']['animate'].append({p: f'q.life_time < {r3((b - self.t0) / 20 + .05)}'})
        if not ent['scripts']['animate']:
            del ent['scripts'], ent['animations']
        out[f'render_controllers/hel_weapons_{n}.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': rcs})
        if anims:
            out[f'animations/hel_weapons_{n}.animation.json'] = dumps({'format_version': '1.8.0', 'animations': anims})
        out[f'entity/hel_weapons/{n}.entity.json'] = dumps({'format_version': '1.10.0', 'minecraft:client_entity': {'description': ent}})
        return self

    def cells(self, d, cfg, a, b):
        """Boxes that always wear the same colour share one texture cell."""
        ks = np.arange(a, b, 1. / cfg.fps)
        seq, cell = {}, {}
        for i, v in d['items'].items():
            ts = np.array([x[0] for x in v])
            s = tuple(v[int(np.argmin(np.abs(ts - (k + .5 / cfg.fps))))][4] for k in ks)
            cell[i] = seq.setdefault(s, len(seq))
        return ks, list(seq), cell

    def textures(self, p, d, cfg, a, b):
        if 'shape' in d and not d['tex']:
            return [d['shape'].tex]
        if not d['box']:
            ts = np.array(sorted(d['tex']))
            return [d['tex'][ts[int(np.argmin(np.abs(ts - k)))]] for k in np.arange(a, b, 1. / cfg.fps)]
        ks, seq, _ = self.cells(d, cfg, a, b)
        side = 4
        while (side // 2) ** 2 < len(seq):
            side *= 2
        frames = []
        pal = np.array([(*c, 255)[:4] for c in cfg.pal], np.uint8)
        for k in range(len(ks)):
            im = np.zeros((side, side, 4), np.uint8)
            for j, s in enumerate(seq):
                y, x = divmod(j, side // 2)
                im[y * 2:y * 2 + 2, x * 2:x * 2 + 2] = pal[s[k]]
            frames.append(im)
        if all((f == frames[0]).all() for f in frames):
            frames = frames[:1]
        return frames

    def part_bones(self, p, d, cfg):
        ticks = [t for v in d['items'].values() for t in (v[0][0], v[-1][0])]
        a, b = min(ticks), max(ticks) + .5
        side = 4
        if d['box']:
            _, seq, cell = self.cells(d, cfg, a, b)
            while (side // 2) ** 2 < len(seq):
                side *= 2
        # boxes that live at the same time share a group, and a group is only drawn while one of them is there
        lives = sorted((v[0][0], v[-1][0], i) for i, v in d['items'].items())
        n = max(1, min(cfg.groups, len(lives) if cfg.groups > 20 else len(lives) // 6 or 1))
        cut = [lives[k * len(lives) // n:(k + 1) * len(lives) // n] for k in range(n)]
        whole = len({(x[0], x[1]) for x in lives}) == 1
        cut = [lives] if whole else cut
        vis, group = [{'*': False}], {}
        still, static = [], []
        for g, m in enumerate(cut):
            lo, hi = min(x[0] for x in m), max(x[1] for x in m) + .5
            for x in m:
                group[x[2]] = g
            vis.append({f'{p}_g{g}_*': True if whole or n == 1 else f'q.life_time >= {r3((lo - self.t0) / 20)} && q.life_time < {r3((hi - self.t0) / 20)}'})
            self.faces.setdefault(p, []).append((lo, hi, len(m)))
        bones, an = [], {}
        per = 0
        for i, v in d['items'].items():
            name = f'{p}_g{group[i]}_{i}'          # own names: the game moves every bone of that name in the whole entity
            if d['box']:
                top = np.max([x[3] for x in v], 0)
                y, x = divmod(cell[i], side // 2)
                cubes = box_cubes(top, (x * 2 + .5, y * 2 + .5, 1, 1), cfg.cross, d['bar'])
                prev, ang = None, []
                for t, _, r, _, _ in v:
                    if prev is not None:
                        r = near(r, prev) if not d['bar'] else np.array([r[0], prev[1] + ((r[1] - prev[1] + 180) % 360 - 180), 0])
                    prev = r
                    ang.append(r)
            elif 'shape' in d:
                top = np.ones(3)
                cubes = d['shape'].cubes
                prev, ang = None, []
                for t, _, r, _, _ in v:
                    prev = near(r, prev)
                    ang.append(prev)
            else:
                top = np.max([x[3] for x in v], 0)
                cubes = [cube((0, 0, 0), (top[0], top[1], 0), {'south': d['uv'][i]})]
                prev, ang = None, []
                for t, _, m, _, _ in v:
                    prev = near(euler(m), prev)
                    ang.append(prev)
            top = np.maximum(top, 1e-6)
            per = d['shape'].faces if 'shape' in d else len(cubes) if cfg.cross or not d['box'] else 6
            pos = [(x[0], x[1]) for x in v]
            rt = [(x[0], g) for x, g in zip(v, ang)]
            sc = [(x[0], x[3] / top) for x in v]
            e = {}
            bone = {'name': name, 'pivot': [0, 0, 0], 'cubes': cubes}
            if all(np.abs(q[1] - pos[0][1]).max() < .02 for q in pos):
                move = pos[0][1]
            else:
                move = None
            turn = rt[0][1] if all(np.abs(q[1] - rt[0][1]).max() < .3 for q in rt) else None
            if move is not None and turn is not None and not np.allclose(turn, 0, atol=.01) or (move is not None and turn is not None):
                # it stays where it is: the bone itself stands there
                bone['pivot'] = [r3(-move[0]), r3(move[1]), r3(move[2])]
                bone['rotation'] = [r3(-turn[0]), r3(-turn[1]), r3(turn[2])]
                bone['cubes'] = [{**c, 'origin': [r3(c['origin'][k] + bone['pivot'][k]) for k in range(3)]} for c in cubes]
                if bone['rotation'] == [0, 0, 0]:
                    del bone['rotation']
            else:
                f = lambda q: [r3(-q[0], 2), r3(q[1], 2), r3(q[2], 2)]
                g = lambda q: [r3(-q[0], 1), r3(-q[1], 1), r3(q[2], 1)]
                e['position'] = self.keys(pos, cfg.tol[0], f)
                if turn is not None:
                    if np.abs(turn).max() > .05:
                        e['rotation'] = g(turn)
                else:
                    e['rotation'] = self.keys(rt, cfg.tol[1], g)
            s = self.scale_keys(sc, cfg.tol[2], a, b, whole)
            if s is not None:
                e['scale'] = s
            if e:
                an[name] = e
            bones.append(bone)
        self.bones += len(bones)
        self.faces[p] = [(lo, hi, k * per) for lo, hi, k in self.faces[p]]
        return bones, an, vis

    def keys(self, k, tol, f):
        k = thin(k, tol)
        if len(k) == 1:
            return f(k[0][1])
        return {tkey(t - self.t0): f(v) for t, v in k}

    def scale_keys(self, k, tol, a, b, whole):
        f = lambda q: [r3(q[0]), r3(q[1]), r3(q[2])]
        runs = [[k[0]]]                            # a box may be there, gone, and there again
        for x in k[1:]:
            if x[0] - runs[-1][-1][0] > .51:
                runs.append([])
            runs[-1].append(x)
        first, last = k[0][0], k[-1][0]
        if len(runs) == 1 and all(np.abs(x[1] - 1).max() < .004 for x in k) and (whole or (first == a and last + .5 >= b)):
            return None
        o = {}
        for r in runs:
            q = thin(r, tol)
            for t, v in q:
                o[tkey(t - self.t0)] = f(v)
            if r[0][0] > self.t0:                  # not there yet: a step, not a growing speck
                key = tkey(r[0][0] - self.t0)
                o[key] = {'pre': [0, 0, 0], 'post': f(q[0][1])}
            if r[-1][0] < self.t1:
                o[tkey(r[-1][0] + .5 - self.t0)] = {'pre': f(q[-1][1]), 'post': [0, 0, 0]}
        return dict(sorted(o.items(), key=lambda x: float(x[0])))

    # ---- counting
    def drawn(self, t):
        """Faces the game draws at tick t."""
        return sum(n for p in self.faces.values() for lo, hi, n in p if lo <= t < hi)


# ---------------------------------------------------------------- Java: one item model per tick

def java_uv(face, u0, v0, u1, v1):
    return {'south': [u0, v0, u1, v1], 'north': [u1, v0, u0, v1], 'west': [u0, v0, u1, v1], 'east': [u1, v0, u0, v1],
            'up': [u0, v0, u1, v1], 'down': [u0, v1, u1, v0]}[face]
