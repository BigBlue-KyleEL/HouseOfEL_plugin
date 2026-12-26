"""Records the approved film's own effect functions as moving PIECES (a stretch of ribbon, a curl, a feather, a crumb of soil), so the
game shows the same shapes at the same places and times. Made after narashi_v2/tape.py, which is on live. New here: ribbons and rings
of wind (flat panels with the film's hand-drawn pictures), and curls that turn to whoever looks at them wherever they fly."""
import functools
import math
import sys

import numpy as np

import kclips  # noqa: F401  (puts the film on the path)
import filmcore as FC
import fx as F
import film
import k1, k2, k3, k4, k5, k6, k7, k8, storm  # noqa: E401
import export_kyuti as X
import core as S

MODS = (F, k1, k2, k3, k4, k5, k6, k7, k8, storm)
PAL = list(F.PALC)
COL = [(*[int(v) for v in F.PALC[k]], 255) for k in PAL]
FLAT = ('curl', 'heart', 'plus')                               # little pictures that turn to the camera
STEP = 10                                                      # how finely a ribbon crumbles, percent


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


THIN = ('curl', 'leaf', 'petal')                               # one picture, seen from both sides


@functools.lru_cache(None)
def shape(kind, cross=False, both=False):
    """A film model as cubes round 0. cross: the picture twice, at right angles. both: with a back of its own (see-through things)."""
    m = kind if not isinstance(kind, str) else F.G(kind)
    h, w = m.tex[0].shape[:2]
    out = []
    for b in X.geo_json('x', [X.D(m)], w, h)['minecraft:geometry'][0]['bones']:
        out += b.get('cubes', [])
    if kind in THIN and not both:
        c = out[0]
        f = 'south' if 'south' in c['uv'] else 'north'
        z = [0, 0, 0]
        c = {**c, 'origin': [c['origin'][0], c['origin'][1], 0], 'size': [c['size'][0], c['size'][1], 0], 'uv': {'south': c['uv'][f]}}
        out = [c] + ([{**c, 'pivot': z, 'rotation': [0, 90, 0]}] if cross else [])
    return S.Shape(out, m.tex[0], sum(len(c['uv']) for c in out), None)


def turn(M):
    """A matrix as (rotation, size along its own axes)"""
    M = np.asarray(M, float)
    z = np.linalg.norm(M, axis=0)
    R = M / np.maximum(z, 1e-9)
    if np.abs(R.T @ R - np.eye(3)).max() > .02:
        u, _, v = np.linalg.svd(M)
        R = u @ v
        z = np.array([R[:, i] @ M[:, i] for i in range(3)])
    if np.linalg.det(R) < 0:
        R = R * [1, 1, -1]
    return R, z


class Tape(FC.Scene):
    """What the film's functions get instead of a scene. cross: off-centre curls as two crossed pictures (Java)."""

    def __init__(self, floor=0, flat=FLAT, cross=False, eye=(0, 30, -400.)):
        super().__init__((0, 0))
        self.eye, self.near = np.array(eye, float), 0.
        self.floor, self.flat, self.cross = floor, flat, cross
        self.out, self.num, self.glass, self.al = {}, {}, set(), 1.

    def start(self, t):
        self.t, self.out, self.floors, self.al = t, {}, {}, 1.
        self.map[:] = 0

    def key(self):
        """Which line of the film draws this, in which round of its loops: the same thing next tick has the same key."""
        f, k = sys._getframe(2), []
        while f and f.f_code.co_name != '_go':
            if 'ktape.py' not in f.f_code.co_filename:
                L = f.f_locals
                k.append((f.f_code.co_name, f.f_lineno, *((v, int(L[v])) for v in ('i', 'j', 'b', 'sd') if isinstance(L.get(v), (int, np.integer)))))
            f = f.f_back
        return tuple(k)

    def no(self, what, key):
        d = self.num.setdefault(what, {})
        return d.setdefault(key, len(d))

    def add(self, g):
        raise TypeError('drawn past the tape')

    def shadow(self, *a, **k):
        pass

    def see(self, part):
        if self.al < 1:
            part += 'g'
            self.glass.add(part)
        return part

    def rigid(self, part, key, M, p, sh, tex=None):
        part = self.see(part)
        R, z = turn(M)
        if z.max() < 1e-3:
            return
        o = self.out.setdefault(part, dict(ids=[], c=[], a=[], z=[], sh=sh, tex=fade(sh.tex if tex is None else tex, self.al)))
        o['ids'].append(self.no(part, key))
        o['c'].append(np.asarray(p, float))
        o['a'].append(S.euler(R))
        o['z'].append(np.maximum(np.abs(z), .001))

    def sheet(self, key, q, uv, img):
        """One ribbon or ring: its panels share a picture, which may crumble from tick to tick."""
        part = self.see(f'w{self.no("sheets", key)}')
        self.out[part] = dict(q=q, uv=uv, img=fade(img, self.al))

    def late(self, al, fn):
        old, self.al = self.al, al
        keep, self.map = self.map, np.zeros_like(self.map)
        fn()
        if self.map[..., 3].any():
            self.floors['floorg'] = fade(self.map, al)
            self.glass.add('floorg')
        self.map, self.al = keep, old

    def groups(self):
        out = []
        for part, o in self.out.items():
            if part == 'px':
                out.append(S.Boxes('px', o['ids'], np.array(o['c']), np.array(o['z']), np.array(o['k']), np.array(o['a'])))
            elif 'q' in o:
                out.append(S.Panels(part, o['q'], o['uv'], o['img']))
            else:
                out.append(Rigid(part, o['ids'], o['c'], o['a'], o['z'], o['sh'], o['tex']))
        if self.floor and self.map[..., 3].any():
            self.floors['floor'] = self.map
        for i, (part, M) in enumerate(self.floors.items() if self.floor else ()):
            r, m = int(self.floor), M.shape[0] // 2
            y = .35 + .1 * i
            out.append(S.Panels(part, [[(-r, y, -r), (r, y, -r), (-r, y, r), (r, y, r)]], [(0, 0, 2 * r, 2 * r)], M[m - r:m + r, m - r:m + r].copy()))
        return out

    def lift(self, d):
        """Everything of this moment moved by d."""
        d = np.asarray(d, float)
        for o in self.out.values():
            if 'q' in o:
                o['q'] = o['q'] + d
            else:
                o['c'] = [c + d for c in o['c']]


# ---------------------------------------------------------------- the stand-ins

@functools.lru_cache(None)
def _known():
    """picture -> (its own whole version) for the pictures of ribbons and rings"""
    return {}


def straight(q, more=1.03):
    """A stretch of ribbon as an upright rectangle ALONG its path (the game's panels cannot be skewed; squared up the other way,
    a ribbon that climbs becomes a staircase). A touch longer, so nothing gapes between two."""
    c = q.mean(1, keepdims=True)
    x = (q[:, 1] - q[:, 0] + q[:, 3] - q[:, 2]) / 2
    y = (q[:, 0] - q[:, 2] + q[:, 1] - q[:, 3]) / 2
    n = np.maximum((x * x).sum(1, keepdims=True), 1e-9)
    y = y - x * ((x * y).sum(1, keepdims=True) / n)
    x = x * more
    return c + np.stack([y - x, y + x, -y - x, x - y], 1) / 2


def rib(s, A, B, tex, u0=0., u1=1., glow=2., U=None):
    A, B = np.asarray(A, float), np.asarray(B, float)
    n = len(A) - 1
    if n < 1:
        return
    h, w = tex.shape[:2]
    u = (np.linspace(u0, u1, n + 1) if U is None else np.asarray(U)) * w
    q = np.stack([A[:-1], A[1:], B[:-1], B[1:]], 1)
    s.sheet(s.key(), straight(q), [(u[i], 0, u[i + 1] - u[i], h) for i in range(n)], tex)


def step(keep):
    return int(np.clip(round(keep / STEP) * STEP, 0, 100))


_wind, _crest = F.windtex, F.cresttex


def windtex(seed=0, w=96, h=12, keep=100):
    return _wind(seed, w, h, step(keep))


def ringwave(s, c, R, h, keep=100, a0=0., lean=.35, tiles=None):
    if R < 1 or h < .6 or step(keep) == 0:
        return
    m = tiles or int(np.clip(round(2 * np.pi * R / (h * 2.1)), 6, 22))
    a = np.radians(np.arange(m + 1) * 360 / m + a0)
    d = np.stack([np.sin(a), 0 * a, -np.cos(a)], 1)
    B = np.asarray(c, float) + d * R
    A = B + d * h * lean + [0, h, 0]
    t = _crest(0, keep=step(keep))
    s.sheet(s.key(), np.stack([A[:-1], A[1:], B[:-1], B[1:]], 1), [(0, 0, t.shape[1], t.shape[0])] * m, t)


def bits(s, L, glow=.35):
    key = s.key()
    for i, (k, p, R, z) in enumerate(L):
        if z <= .03:
            continue
        R = FC.Ry(R) if np.ndim(R) == 0 else np.asarray(R, float)
        face = k in FLAT and k in s.flat
        x = s.cross and face and k in THIN
        s.rigid(k + ('x' if x else ''), key + ((i,),), R * z, p, shape(k, x, s.al < 1 and k in THIN))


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


face = lambda s, p: np.eye(3)
light = lambda *a, **k: None


class rolling:
    """with rolling(): the film's functions talk to a Tape."""

    def __enter__(self):
        self.old = []
        g = globals()
        for m in MODS:
            for n in ('rib', 'windtex', 'ringwave', 'bits', 'cubes', 'face'):
                if hasattr(m, n):
                    self.old.append((m, n, getattr(m, n)))
                    setattr(m, n, g[n])
        self.old.append((film, 'late', film.late))
        film.late = lambda s, al, fn: s.late(al, fn)
        return self

    def __exit__(self, *a):
        for m, n, f in self.old:
            setattr(m, n, f)


# ---------------------------------------------------------------- into a Bedrock entity

# The number the server sends to anything it aims: (pitch + 90) * 5 * 1000 + yaw (0-359). Both are whole-number-safe.
PITCH = '(math.floor(q.variant / 1000) / 5 - 90)'
YAW = '(q.variant - math.floor(q.variant / 1000) * 1000)'
CAM = f'q.camera_rotation(1) - {YAW}'


class Effect(S.Entity):
    """fn(s, t): draws one moment with the film's functions, forward = -z. pitch: tilted by the number the server sends. sign: the
    curls and hearts turn as ONE picture round the middle (they belong to somebody), not each by itself. flat: which kinds turn."""

    def __init__(self, name, fn, life, floor=0, loop=False, pitch=False, sign=False, flat=FLAT, cross=False, bounds=(12, 10), start=0.):
        s = Tape(floor, flat, cross and not sign)
        self.loop, self.pitch, self.sign, self.tape = loop, pitch, sign, s

        def _go(t):
            s.start(t)
            fn(s, t)
            return s.groups()
        with rolling():
            super().__init__('kyuti_' + name, _go, start, start + life, _Parts(), bounds)
        self.glass = s.glass

    def turns(self, p):
        """This part looks at the camera."""
        k = p[:-1] if p in self.glass else p
        return k in FLAT and k in self.tape.flat

    def root_of(self, p):
        if self.sign and self.turns(p):
            return {'rotation': [0, CAM, 0]}
        if self.pitch and not self.turns(p):                      # (those bring their own, see part_bones)
            return {'rotation': [PITCH, 0, 0]}
        return None

    def part_bones(self, p, d, cfg):
        bones, an, vis = super().part_bones(p, d, cfg)
        for b in bones:
            pv = b['pivot']
            if any(pv):                                           # a piece that never moves: its panels' own hinges go along
                b['cubes'] = [{**c, 'pivot': [S.r3(c['pivot'][i] + pv[i]) for i in range(3)]} if 'pivot' in c else c for c in b['cubes']]
        if self.turns(p) and not self.sign:                       # its place, then the turn to the camera, then its own spin
            out = [{'name': f'r_{p}', 'pivot': [0, 0, 0]}] if self.pitch else []
            if self.pitch:
                an[f'r_{p}'] = {'rotation': [PITCH, 0, 0]}
            for b in bones:
                n, e = b['name'], an.setdefault(b['name'], {})
                chain = [('o_' + n, {k: e.pop(k) for k in ('position',) if k in e})]
                if self.pitch:
                    chain[0][1]['rotation'] = [f'0 - {PITCH}', 0, 0]
                    chain.append(('c_' + n, {}))
                chain[-1][1]['rotation'] = [0, CAM, 0]
                last = f'r_{p}' if self.pitch else None
                for m, a in chain:
                    out.append({'name': m, 'pivot': b['pivot'], **({'parent': last} if last else {})})
                    an[m], last = a, m
                out.append({**b, 'parent': last})
                if not e:
                    del an[n]
            bones = out
        return bones, an, vis

    def write(self, out, folder='kyuti'):
        import json
        super().write(out, folder)
        n = self.name
        f = f'entity/hel_weapons/{n}.entity.json'
        e = json.loads(out[f])
        d = e['minecraft:client_entity']['description']
        g = f'render_controllers/hel_weapons_{n}.render_controllers.json'
        rc = json.loads(out[g])
        have = self.glass & set(self.data)
        order = sorted(d['render_controllers'], key=lambda x: next(iter(x)).rsplit('.', 1)[1] in self.glass)
        d['render_controllers'] = order
        if have:
            d['materials']['glass'] = 'entity_alphablend'
            for p in have:
                rc['render_controllers'][f'{S.RID}{n}.{p}']['materials'] = [{'*': 'Material.glass'}]
        if self.loop:
            L = S.r3((self.t1 - self.t0) / 20)
            d['render_controllers'] = [next(iter(x)) for x in order]
            now = f'math.mod(q.life_time, {L})'
            for c in rc['render_controllers'].values():
                c['textures'] = [t.replace('q.life_time', now) for t in c['textures']]
                c['part_visibility'] = [{k: v.replace('q.life_time', now) if isinstance(v, str) else v for k, v in x.items()} for x in c['part_visibility']]
            if 'scripts' in d:
                d['scripts']['animate'] = list(d['animations'])
                h = f'animations/hel_weapons_{n}.animation.json'
                a = json.loads(out[h])
                for x in a['animations'].values():
                    x['loop'] = True
                out[h] = S.dumps(a)
        out[g], out[f] = S.dumps(rc), S.dumps(e)
        return self


class _Parts(dict):
    def __missing__(self, p):
        self[p] = S.Part(COL, lit=False, tol=(.12, 1.5, .02), cross=False, groups=3)
        return self[p]

    def __contains__(self, k):
        return True

    def __iter__(self):
        return iter(dict.keys(self))
