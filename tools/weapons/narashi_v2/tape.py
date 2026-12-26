"""Records the approved film's own effect functions as moving PIECES (a ball, a shard, a heart, a hoop, a crumb), so the game shows
the same shapes at the same places and times. The film's drawing helpers are swapped for ones that write down what they would draw."""
import functools
import math
import sys

import numpy as np

import clips  # noqa: F401  (puts the film on the path)
import filmcore as FC
import nfx
import export_nara as X
import k1, k2, k3, k4, k5, k6, k7, k8, ride  # noqa: E401
import core as S

MODS = (nfx, k1, k2, k3, k4, k5, k6, k7, k8, ride)
REAL = {n: getattr(nfx, n) for n in ('bub', 'seethru', 'popball', 'inst', 'foam', 'softput', 'softfoam', 'signs', 'band', 'face', 'faceall', 'cubes', 'streak', 'light')
        if hasattr(nfx, n)}
PAL = list(nfx.PALC)                                            # colour names; a box's colour = its place here
COL = [(*nfx.PALC[k], 255) for k in PAL]


class Rigid(S.Rigid):
    """Copies of one shape, each with a size of its own along x, y and z."""

    def __init__(self, part, ids, c, ang, scale, shape, tex=None):
        super().__init__(part, ids, c, ang, np.ones(len(ids)), shape, tex)
        self.scale = np.asarray(scale, float).reshape(-1, 3)


def fade(tex, al):
    if al == 1:
        return tex
    t = tex.copy()
    t[..., 3] = np.clip(t[..., 3] * al, 0, 255)
    return t


@functools.lru_cache(None)
def shape(m, bone=None, sc=16., see=False, inside=True):
    """One bone of a film model as cubes round 0. see = drawn see-through: such a material hides the backs of things, so the far
    wall gets faces of its own, and they come first (the near wall is then mixed over them, from wherever one looks)."""
    bone = bone or m.bn[0]
    h, w = m.tex[0].shape[:2]
    get = lambda d: next(b for b in X.geo_json('x', [d], w, h)['minecraft:geometry'][0]['bones'] if b['name'] == bone)
    b = get(X.D(m, sc=sc))
    pv = b['pivot']

    def move(c):
        c = dict(c)
        for k in ('origin', 'pivot'):
            if k in c:
                c[k] = [S.r3(c[k][i] - pv[i], 4) for i in range(3)]
        return c
    out = [move(c) for c in b.get('cubes', [])]
    if see and inside:
        two = [move(c) for c in get(X.twosided(X.D(m, sc=sc)))['cubes']]
        back = [{**c, 'uv': {f: u for f, u in c['uv'].items() if f not in o['uv']}} for c, o in zip(two, out)]
        out = back + out
    n = sum(len(c['uv']) for c in out)
    return S.Shape(out, m.tex[0], n // (2 if see and inside else 1), None)


@functools.lru_cache(None)
def hoop(n, see=False):
    """A hoop of n flat panels, radius 16, height 8, a little wider at the top."""
    cubes, w = [], 2 * 16 * math.tan(math.pi / n)
    for i in range(n):
        a = 360 * (i + .5) / n
        cubes.append({'origin': [S.r3(-w / 2), -4, -16], 'size': [S.r3(w), 8, 0], 'pivot': [0, 0, 0], 'rotation': [0, S.r3(a), 0],
                      'uv': {'south': {'uv': [0, 0], 'uv_size': [48, 8]}}})
    return S.Shape(cubes, None, n, None)


def turn(M):
    """A matrix as (rotation, size along its own axes)"""
    M = np.asarray(M, float)
    z = np.linalg.norm(M, axis=0)
    R = M / np.maximum(z, 1e-9)
    if np.abs(R.T @ R - np.eye(3)).max() > .02:                 # stretched askew: the nearest honest turn
        u, s, v = np.linalg.svd(M)
        R = u @ v
        z = np.array([R[:, i] @ M[:, i] for i in range(3)])
    if np.linalg.det(R) < 0:
        R, z = R * [1, 1, -1], z
    return R, z


class Tape(FC.Scene):
    """What the film's functions get instead of a scene."""

    def __init__(self, floor=0, eye=(0, 30, -400.)):
        super().__init__((0, 0))
        self.eye, self.near, self.t = np.array(eye, float), 0., 0.
        self.floor, self.out, self.sites, self.num, self.glass = floor, {}, {}, {}, set()

    def start(self, t):
        self.t, self.out, self.cost, self.flat = t, {}, 0, 0
        self.map[:] = 0
        self.g, self.al, self.fp, self.fpal = [], [], [], []

    def key(self):
        """Which line of the film draws this, in which round of its loops: the same thing next tick has the same key."""
        f, k = sys._getframe(2), []
        while f and f.f_code.co_name != '_go':
            if 'tape.py' not in f.f_code.co_filename:
                L = f.f_locals
                k.append((f.f_code.co_name, f.f_lineno, *(int(L[v]) for v in 'ijk' if isinstance(L.get(v), (int, np.integer)))))
            f = f.f_back
        return tuple(k)

    def no(self, what, key):
        d = self.num.setdefault(what, {})
        return d.setdefault(key, len(d))

    def rigid(self, part, key, M, p, sh, tex=None, see=False):
        if see:
            self.glass.add(part)
        R, z = turn(M)
        if z.max() < 1e-3:
            return
        o = self.out.setdefault(part, dict(ids=[], c=[], a=[], z=[], sh=sh, tex=tex))
        o['ids'].append(self.no(part, key))
        o['c'].append(np.asarray(p, float))
        o['a'].append(S.euler(R))
        o['z'].append(np.maximum(np.abs(z), .001))

    def groups(self):
        out = []
        for part, o in self.out.items():
            if part == 'px':
                out.append(S.Boxes('px', o['ids'], np.array(o['c']), np.array(o['z']), np.array(o['k']), np.array(o['a'])))
            else:
                out.append(Rigid(part, o['ids'], o['c'], o['a'], o['z'], o['sh'], o['tex']))
        if self.floor and self.map[..., 3].any():
            r, m = int(self.floor), self.map.shape[0] // 2
            im = self.map[m - r:m + r, m - r:m + r].copy()
            y = .35
            out.append(S.Panels('floor', [[(-r, y, -r), (r, y, -r), (-r, y, r), (r, y, r)]], [(0, 0, 2 * r, 2 * r)], im))
        return out


# ---------------------------------------------------------------- the stand-ins

def bub(s, p, diam, pal='n', t=0., sq=(1, 1, 1), R=None, al=1., d=6, fp=False, win=0, glow=.55, near=0.):
    if diam < .3:
        return
    m0 = nfx.ball(d, pal, 0, 76, win)
    tex = fade(nfx.ball(d, pal, int(s.t / 4) % 4, 76, win).tex[0], al)
    M = (np.eye(3) if R is None else np.asarray(R)) @ np.diag(np.asarray(sq, float)) * diam / 16
    s.rigid(f'ball{d}{pal}{int(win * 100)}a{int(al * 100)}', s.key(), M, p, shape(m0, None, 16., True), tex, True)


def seethru(s, m, R, p, al=1., glow=.55, fp=False):
    s.rigid('glass_' + m.name, s.key(), np.asarray(R, float) / 16, p, shape(m, None, 16., True), fade(m.tex[0], al), True)


@functools.lru_cache(None)
def crumbled(d, pal, lv):
    """The film in pieces: the same pieces, with more and more of their pixels gone."""
    t = nfx.shell(d, pal, 0).tex[0].copy()
    t[..., 3][np.random.default_rng(lv).random(t.shape[:2]) < (0, .34, .66)[lv]] = 0
    return t


def popball(s, p, diam, pal='n', t=0., d=6, seed=0, sp=1., life=10., g=.22, push=(0, 0, 0), fp=False, swell=1.2, floor=True):
    if t < 0 or t > life + swell:
        return
    p = np.asarray(p, float)
    if t < swell:
        s.bub_at = True
        bub(s, p, diam * (1 + .38 * t / swell), pal, t, al=1.6, d=d)
        return
    u = t - swell
    q = u / life
    m = nfx.shell(d, pal, 0)
    r = nfx.rnd(seed, d, 7)
    k = .80
    dr = (1 - k ** u) / (1 - k)
    key = s.key()
    for i, b in enumerate(m.bn):
        o_ = np.asarray(m.bones[b][1], float)
        n = nfx.nrm(o_)
        v = n * r.uniform(.7, 1.25) * sp * diam * .19 + np.asarray(push, float)
        o = v * dr / diam - np.array([0, .5 * g * u * u / diam, 0])
        if floor:
            o[1] = max(o[1], (.6 - p[1]) / diam - o_[1])
        R = FC.Ry(u * r.uniform(-26, 26)) @ FC.Rx(u * r.uniform(-26, 26)) @ FC.Rz(u * r.uniform(-16, 16)) * (1 - .45 * q)
        s.rigid(f'shell{d}{pal}_{b}', key + ((i,),), R * diam * 1.05 / 16, (o_ + o) * diam * 1.05 + p, shape(m, b, 16.),
                crumbled(d, pal, 0 if q < .38 else 1 if q < .7 else 2))


def inst(s, m, ps, glow=0., fp=False):
    key = s.key()
    for i, (p, R, z) in enumerate(ps):
        s.rigid(m.name, key + ((i,),), np.asarray(R, float) * z / 16, p, shape(m, None, 16.))


def foam(s, L, fp=False):
    key = s.key()
    for i, (p, z) in enumerate(L):
        if z > .03:
            s.rigid('lump', key + ((i,),), FC.Ry(i * 77) * z / 16, p, shape(nfx.lump(0), None, 16.))


def softput(s, m, R, p, z, al=1., glow=.95):
    s.rigid('soft_' + m.name, s.key(), np.asarray(R, float) * z, p, shape(m, None, 1., True, False), fade(m.tex[0], al), True)


def signs(s, L, fp=False):
    key = s.key()
    for i, (k, p, R, z) in enumerate(L):
        s.rigid(k, key + ((i,),), np.asarray(R, float) * z, p, shape(nfx.sign(k), None, 1.))


def band(s, c, R, h, kind='n', keep=100, n=16, lean=.3, ang=0., tilt=None):
    if R < 1 or h < .4:
        return
    key = s.key()
    n = max(10, n)
    M = (np.eye(3) if tilt is None else np.asarray(tilt)) @ FC.Ry(-ang) @ np.diag([R / 16, h / 8, R / 16])
    s.rigid(f'hoop{s.no("hoops", key)}', key, M, c, hoop(n), nfx.bandtex(kind, int(np.clip(keep, 0, 100) // 5 * 5)))


def cubes(s, P, size, col, R=None, glow=1., stretch=None):
    P = np.asarray(P, float).reshape(-1, 3)
    n = len(P)
    if not n:
        return
    key = s.key()
    z = np.broadcast_to(np.asarray(size, float), (n,))
    c = [col] * n if isinstance(col, str) else list(col)
    R = None if R is None else np.asarray(R, float)
    o = s.out.setdefault('px', dict(ids=[], c=[], a=[], z=[], k=[]))
    for i in range(n):
        if z[i] <= .02:
            continue
        o['ids'].append(s.no('px', key + ((i,),)))
        o['c'].append(P[i])
        o['z'].append(np.full(3, z[i]))
        o['k'].append(PAL.index(c[i]))
        o['a'].append(np.zeros(3) if R is None else S.euler(R if R.ndim == 2 else R[i]))


face = faceall = lambda s, p: np.eye(3)
light = lambda *a, **k: None


class rolling:
    """with rolling(): the film's functions talk to a Tape."""

    def __enter__(self):
        self.old = []
        g = globals()
        for m in MODS:
            for n in ('bub', 'seethru', 'popball', 'inst', 'foam', 'softput', 'signs', 'band', 'face', 'faceall', 'cubes'):
                if hasattr(m, n):
                    self.old.append((m, n, getattr(m, n)))
                    setattr(m, n, g[n])
        self.ns = []
        return self

    def __exit__(self, *a):
        for m, n, f in self.old:
            setattr(m, n, f)


# ---------------------------------------------------------------- into a Bedrock entity

FLAT = ('heart', 'plus', 'star', 'gstar', 'wstar')          # little pictures that turn to whoever looks at them


class Effect(S.Entity):
    """fn(s, t): draws one moment with the film's functions, forward = -z. pitch: tilted by the number the server sends (rig.variant)."""

    def __init__(self, name, fn, life, floor=0, loop=False, pitch=False, bounds=(12, 10), start=0.):
        s = Tape(floor)
        self.loop = loop

        def _go(t):
            s.start(t)
            fn(s, t)
            return s.groups()
        parts = _Parts()
        with rolling():
            super().__init__('nara_' + name, _go, start, start + life, parts, bounds)
        self.glass = s.glass
        self.pitch = pitch

    def root_of(self, p):
        if p in FLAT:
            return {'rotation': [0, 'q.camera_rotation(1)', 0]}
        if self.pitch:
            return {'rotation': ['(math.floor(q.variant / 1000) - math.floor(q.variant / 1000000) * 1000) / 5 - 90', 0, 0]}
        return None

    def part_bones(self, p, d, cfg):
        bones, an, vis = super().part_bones(p, d, cfg)
        for b in bones:
            pv = b['pivot']
            if any(pv):                                           # a piece that never moves: its panels' own hinges go along
                b['cubes'] = [{**c, 'pivot': [S.r3(c['pivot'][i] + pv[i]) for i in range(3)]} if 'pivot' in c else c for c in b['cubes']]
        return bones, an, vis

    def write(self, out, folder='narashi'):
        import json
        super().write(out, folder)
        n = self.name
        f = f'entity/hel_weapons/{n}.entity.json'
        e = json.loads(out[f])
        d = e['minecraft:client_entity']['description']
        g = f'render_controllers/hel_weapons_{n}.render_controllers.json'
        rc = json.loads(out[g])
        # solid things first, see-through ones after them
        order = sorted(d['render_controllers'], key=lambda x: next(iter(x)).rsplit('.', 1)[1] in self.glass)
        d['render_controllers'] = order
        if self.glass & set(self.data):
            d['materials']['glass'] = 'entity_alphablend'
            for p in self.glass & set(self.data):
                rc['render_controllers'][f'{S.RID}{n}.{p}']['materials'] = [{'*': 'Material.glass'}]
        if self.loop:
            L = S.r3((self.t1 - self.t0) / 20)
            d['render_controllers'] = [next(iter(x)) for x in order]
            for c in rc['render_controllers'].values():
                c['textures'] = [t.replace('q.life_time', f'math.mod(q.life_time, {L})') for t in c['textures']]
                c['part_visibility'] = [{k: v.replace('q.life_time', f'math.mod(q.life_time, {L})') if isinstance(v, str) else v for k, v in x.items()} for x in c['part_visibility']]
            if 'scripts' in d:
                d['scripts']['animate'] = list(d['animations'])
                h = f'animations/hel_weapons_{n}.animation.json'
                a = json.loads(out[h])
                for x in a['animations'].values():
                    x['loop'] = True
                out[h] = S.dumps(a)
        out[g], out[f] = S.dumps(rc), S.dumps(e)
        return self


def not_in_her_eyes(out, name, near=2.2):
    """The one that is sent to her alone (q.variant 1) is not drawn while the camera is this close: then she looks through her own eyes."""
    import json
    f = f'entity/hel_weapons/{name}.entity.json'
    e = json.loads(out[f])
    d = e['minecraft:client_entity']['description']
    far = f'(q.variant != 1 || q.distance_from_camera > {near})'
    d['render_controllers'] = [{k: f'{far} && ({w})' for k, w in x.items()} if isinstance(x, dict) else {x: far} for x in d['render_controllers']]
    out[f] = S.dumps(e)


class _Parts(dict):
    def __missing__(self, p):
        self[p] = S.Part(COL, lit=False, tol=(.12, 1.5, .02), cross=False, groups=3)
        return self[p]

    def __contains__(self, k):
        return True

    def __iter__(self):
        return iter(dict.keys(self))
