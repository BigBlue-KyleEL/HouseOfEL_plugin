"""Turns the effects of the approved films into game effects. A film draws its effects with a handful of functions (cubes, notes,
ribbons, wings, marks on the ground); here the same film code runs against a scene that only writes down what it was asked to
draw, half a tick at a time. Followed from moment to moment, every pixel becomes one bone with keyframes (scythe_v2/core.py)."""
import functools

import numpy as np

import held  # noqa: F401  first: it sets the paths
from clips import MODS, SC
import art
import core as FC
import film
import fx

Boxes, Panels, Rigid, Shape, Part, Entity = SC.Boxes, SC.Panels, SC.Rigid, SC.Shape, SC.Part, SC.Entity
KEYS = FC.PALK
PAL = [FC.PALC[k] for k in KEYS]
SOFT = {'dirt', 'dirt2', 'stone', 'stone2', 'grass', 'dust'}      # lit by the world, not by themselves


# ---------------------------------------------------------------- little models

class Sheet:
    def __init__(self):
        self.ims, self.x, self.cubes = [], 0, []

    def face(self, lo, hi, f, im):
        lo, hi = np.array(lo, float), np.array(hi, float)
        h, w = im.shape[:2]
        self.cubes.append(SC.cube((lo + hi) / 2, hi - lo, {f: (self.x, 0, w, h)}))
        self.ims.append(im)
        self.x += w

    def shape(self):
        t = np.zeros((max(i.shape[0] for i in self.ims), self.x, 4), np.uint8)
        x = 0
        for i in self.ims:
            t[:i.shape[0], x:x + i.shape[1]] = i
            x += i.shape[1]
        return Shape(self.cubes, t, len(self.cubes), None)


def look(Q, N, U, tex, px, ax, sign):
    """What a model shows from one side: a picture with a texel every px units, and how deep it lies there on average."""
    lo, hi = Q.min((0, 1)), Q.max((0, 1))
    h = 0 if ax == 2 else 2                                       # across the picture: x seen from front and back, z from the side
    nx, ny = int(round((hi[h] - lo[h]) / px)), int(round((hi[1] - lo[1]) / px))
    im, z = np.zeros((ny, nx, 4), np.uint8), np.full((ny, nx), -1e9)
    for q, n, u in zip(Q, N, U):
        if n[ax] * sign < .5:
            continue
        e1, e2 = q[1] - q[0], q[2] - q[0]
        for y in range(ny):
            for x in range(nx):
                p = np.array([lo[h] + (x + .5) * px, hi[1] - (y + .5) * px])
                a, b = (p[0] - q[0][h]) / e1[h], (p[1] - q[0][1]) / e2[1]
                if 0 <= a <= 1 and 0 <= b <= 1 and q[0][ax] * sign > z[y, x]:
                    uv = u[0] + (u[1] - u[0]) * a + (u[2] - u[0]) * b
                    z[y, x], im[y, x] = q[0][ax] * sign, tex[int(uv[1]), int(uv[0])]
    return im, float(np.median(z[z > -1e8])) * sign, lo, hi


def cards(Q, N, U, tex, px):
    """A model as three pictures: front, back, and one seen from the side that stands in its middle."""
    s = Sheet()
    for sign, f in ((1, 'south'), (-1, 'north')):
        im, z, lo, hi = look(Q, N, U, tex, px, 2, sign)
        s.face((lo[0], lo[1], z), (hi[0], hi[1], z), f, im if sign > 0 else im[:, ::-1])
    im, _, lo, hi = look(Q, N, U, tex, px, 0, 1)
    big = im[..., 3] > 0
    x = (lo[0] + hi[0]) / 2
    if big.any():
        s.face((x, lo[1], lo[2]), (x, hi[1], hi[2]), 'east', im[:, ::-1])
    return s


@functools.lru_cache(None)
def note(kind, light):
    m = art.get('notes')[kind]
    s = cards(m.Q, m.N, m.U, m.tex[0], 1.)
    if light:
        return s.shape()
    im, _, lo, hi = look(m.Q, m.N, m.U, m.tex[0], 1., 2, 1)       # with real edges: a strip along every straight bit of outline
    s = Sheet()
    s.face((lo[0], lo[1], hi[2]), (hi[0], hi[1], hi[2]), 'south', im)
    s.face((lo[0], lo[1], lo[2]), (hi[0], hi[1], lo[2]), 'north', im[:, ::-1])
    M = np.pad(im[..., 3] > 0, 1)
    H, W = im.shape[:2]
    for d, f in ((-1, 'west'), (1, 'east')):
        for x in range(W):
            y = 0
            while y < H:
                y0 = y
                while y < H and M[y + 1, x + 1] and not M[y + 1, x + 1 + d]:
                    y += 1
                if y > y0:
                    e = lo[0] + x + (d > 0)
                    s.face((e, hi[1] - y, lo[2]), (e, hi[1] - y0, hi[2]), f, im[y0:y, x:x + 1].repeat(2, 1))
                y = max(y, y0 + 1)
    for d, f in ((-1, 'up'), (1, 'down')):
        for y in range(H):
            x = 0
            while x < W:
                x0 = x
                while x < W and M[y + 1, x + 1] and not M[y + 1 + d, x + 1]:
                    x += 1
                if x > x0:
                    e = hi[1] - y - (d > 0)
                    s.face((lo[0] + x0, e, lo[2]), (lo[0] + x, e, hi[2]), f, im[y:y + 1, x0:x].repeat(2, 0))
                x = max(x, x0 + 1)
    return s.shape()


@functools.lru_cache(None)
def feather(light):
    """The plasma leaf of the wings: sixteen of them make a pair."""
    b, m = fx.blade(), art.get('aura')
    Q = np.asarray(b.Q, float)
    if light:
        return cards(Q, b.N, b.U, m.tex[0], .75).shape()
    s, u, org = Sheet(), .75, np.array([0, 13.5 * .75, 0])
    for lo, hi, n in held.ghost()['leaf2']:                       # the same leaf in cells twice as big
        lo, hi, n = np.array(lo) / art.LS - org, np.array(hi) / art.LS - org, np.array(n, float)
        f = held.NAMES[tuple(int(x) for x in n)]
        want = np.array([lo + np.array(held.UNIT[i], float) * (hi - lo) for i in held.F[f]])
        nx, ny = max(1, round(np.linalg.norm(want[1] - want[0]) / (2 * u))), max(1, round(np.linalg.norm(want[2] - want[0]) / (2 * u)))
        im = np.zeros((ny, nx, 4), np.uint8)
        same = b.N @ n > .9
        q, U = Q[same], b.U[same]
        for y in range(ny):
            for x in range(nx):
                p = want[0] + (want[1] - want[0]) * (x + .5) / nx + (want[2] - want[0]) * (y + .5) / ny
                gap = np.maximum(np.maximum(q.min(1) - p, p - q.max(1)), 0)
                i = int(np.argmin((gap ** 2).sum(1)))
                o, e1, e2 = q[i][0], q[i][1] - q[i][0], q[i][2] - q[i][0]
                k, t = np.clip((p - o) @ e1 / max(e1 @ e1, 1e-9), .02, .98), np.clip((p - o) @ e2 / max(e2 @ e2, 1e-9), .02, .98)
                uv = U[i][0] + (U[i][1] - U[i][0]) * k + (U[i][2] - U[i][0]) * t
                im[y, x] = m.tex[0][int(uv[1]), int(uv[0])]
        s.face(lo, hi, f, im)
    return s.shape()


# ---------------------------------------------------------------- the scene that writes down

class Rec(FC.Scene):
    """Marks on the ground go to a map as in the film (one texel a unit); everything else to lists."""

    def __init__(s, span=128):
        s.n = span * 2
        s.c = np.zeros(2)
        s.sky, s.lights, s.fp, s.holo, s.g, s.shake, s.time, s.cloud = None, [], [], [], [], 0., 0., 0.
        s.map = np.zeros((s.n, s.n, 4), np.uint8)
        s.sh = np.zeros((1, 1), np.uint8)
        s.tex = FC.Tex()
        s.items = []                                              # (kind, which call, places, turns, sizes, colours)
        s.tag = ''

    def light(s, *a):
        pass

    def shadow(s, *a, **k):
        pass

    def area(s, x, z, r):
        o = s.n // 2
        i0, i1, j0, j1 = [int(np.clip(v, 0, s.n)) for v in (x - r + o, x + r + o + 1, z - r + o, z + r + o + 1)]
        a = np.arange(s.n) - o + .5
        X, Z = np.meshgrid(a[i0:i1] - x, a[j0:j1] - z)
        return (slice(j0, max(j0, j1)), slice(i0, max(i0, i1))), X, Z

    def note(s, kind, P, R, S, col):
        s.items.append((s.tag + kind, P, R, S, col))


def _cubes(real):
    def cubes(s, P, size, col, R=None, glow=1., stretch=None):
        if not isinstance(s, Rec):
            return real(s, P, size, col, R, glow, stretch)
        P = np.asarray(P, float).reshape(-1, 3)
        n = len(P)
        if not n:
            return
        z = np.broadcast_to(np.asarray(size, float), (n,))
        S = np.repeat(z[:, None], 3, 1) * (1 if stretch is None else np.broadcast_to(np.asarray(stretch, float), (n, 3)))
        c = np.array([KEYS.index(k) for k in ([col] * n if isinstance(col, str) else col)])
        R = np.broadcast_to(np.eye(3), (n, 3, 3)) if R is None else np.broadcast_to(np.asarray(R, float), (n, 3, 3))
        k = z > .02
        bar = stretch is not None
        for soft in (False, True):
            q = k & (np.isin(c, [KEYS.index(x) for x in SOFT]) == soft)
            if q.any():
                s.note(('bar' if bar else 'bit') + ('_lit' if soft else ''), P[q], R[q], S[q], c[q])
    return cubes


def _notes(real):
    def notes_(s, L, glow=1.):
        if not isinstance(s, Rec):
            return real(s, L, glow)
        G = {}
        for k, p, R, z in L:
            if z > .02:
                G.setdefault(k, []).append((np.asarray(p, float), fx.Ry(R) if np.ndim(R) == 0 else R, z))
        for k, v in G.items():
            s.note('note' + k, np.array([x[0] for x in v]), np.array([x[1] for x in v]), np.array([[x[2]] * 3 for x in v]), np.zeros(len(v), int))
    return notes_


def _wings(real):
    def wings(s, body, t, opn, size=1., keep=1., beat=0.):
        if not isinstance(s, Rec):
            return real(s, body, t, opn, size, keep, beat)
        if getattr(s, 'no_wings', False):
            return
        got = []

        class Q:
            tex = FC.Tex()

            def add(self, g):
                got.append(g[0])
        real(Q(), body, t, opn, size, keep, beat)
        if not got:
            return
        b = fx.blade().Q.reshape(-1, 3)
        A = np.c_[b, np.ones(len(b))]
        P, R, S = [], [], []
        for q in got:                                             # each leaf's place, turn and stretch, back from its corners
            M = np.linalg.lstsq(A, np.asarray(q, float).reshape(-1, 3), rcond=None)[0]
            z = np.linalg.norm(M[:3], axis=1)
            P.append(M[3])
            S.append(z)
            R.append((M[:3] / z[:, None]).T)
        s.note('feather', np.array(P), np.array(R), np.array(S), np.zeros(len(P), int))
    return wings


def _rib(real):
    def rib(s, A, B, tex, u0=0., u1=1., glow=2., U=None):
        if not isinstance(s, Rec):
            return real(s, A, B, tex, u0, u1, glow, U)
        n = len(A) - 1
        if n < 1:
            return
        h, w = tex.shape[:2]
        u = (np.linspace(u0, u1, n + 1) if U is None else np.asarray(U)) * w
        s.items.append((s.tag + 'rib', np.stack([A[:-1], A[1:], B[:-1], B[1:]], 1), tex, [(u[i], 0, u[i + 1] - u[i], h) for i in range(n)], None))
    return rib


CELL = 5                                                          # rows of picture a block of the equalizer is high


def _eqbars(real):
    def eqbars(s, c, R, n, H, w=3., cols=('d', 't', 'h', 'w'), y0=0., yaw=0., cap='p'):
        """A wall of pictures instead of hundreds of cubes: one panel a bar, both sides show."""
        if not isinstance(s, Rec):
            return real(s, c, R, n, H, w, cols, y0, yaw, cap)
        top = 14
        im, q = np.zeros((top * CELL, n, 4), np.uint8), []
        for i in range(n):
            m = min(top, int(round(H[i])))
            for j in range(m):
                k = cap if j == m - 1 and m > 2 else cols[min(3, int(j * 4 / 9))]
                im[(top - 1 - j) * CELL + 1:(top - j) * CELL, i] = (*FC.PALC[k], 255)
            a = yaw * FC.D + 2 * np.pi * i / n
            o, tg = np.array([np.sin(a), 0, -np.cos(a)]), np.array([np.cos(a), 0, np.sin(a)])
            b = np.array([c[0], y0, c[2]]) + o * R
            up = np.array([0, top * 2.4, 0])
            q.append([b - tg * w / 2 + up, b + tg * w / 2 + up, b - tg * w / 2, b + tg * w / 2])
        if im[..., 3].any():
            s.items.append((s.tag + 'eq', np.array(q), im, [(i, 0, 1, top * CELL) for i in range(n)], None))
    return eqbars


def _beam(real):
    def beam(s, p, t, life=12, r=13., n=5, H=520):
        real(s, p, t, life, r, n, min(H, 300) if isinstance(s, Rec) else H)      # 19 blocks up is out of sight already
    return beam


for _n, _w in (('beam', _beam), ('cubes', _cubes), ('notes_', _notes), ('wings', _wings), ('rib', _rib), ('eqbars', _eqbars)):
    _new = _w(getattr(fx, _n))
    for _m in (fx, film, *MODS):
        if hasattr(_m, _n):
            setattr(_m, _n, _new)


# ---------------------------------------------------------------- following each thing from moment to moment

START = {'note': 48., 'feat': 50.}                               # how far these may get in their first half tick, doubled


class Track:
    """Gives every thing a number that stays the same while it is the same thing: next to where it was going."""

    def __init__(self):
        self.live, self.next, self.t = {}, {}, None

    def step(self, t, kind, P, S, col):
        old = self.live.get(kind, {})
        old = {i: v for i, v in old.items() if t - v[0] < .51}
        ids, taken = [-1] * len(P), set()
        if old:
            ks = list(old)
            at = np.array([old[i][1] + old[i][2] for i in ks])
            v = np.array([np.linalg.norm(old[i][2]) if old[i][4] else START.get(kind[:4], 9.) for i in ks])        # a new thing may be going anywhere
            C = np.array([old[i][3] for i in ks])
            Z = np.array([old[i][5] for i in ks])
            d = np.linalg.norm(P[:, None] - at[None], axis=2)
            far = 2.5 + .5 * v[None]
            d = np.where((d > far) | (col[:, None] != C[None]), 1e9, d + 2 * np.abs(S.max(1)[:, None] - Z[None]))
            for f in np.argsort(d, axis=None)[:4 * d.shape[0] + 4 * d.shape[1]]:
                a, b = divmod(int(f), d.shape[1])
                if d[a, b] > 1e8:
                    break
                if ids[a] < 0 and b not in taken:
                    ids[a] = ks[b]
                    taken.add(b)
        new = {}
        for a in range(len(P)):
            i = ids[a]
            if i < 0:
                i = ids[a] = self.next.get(kind, 0)
                self.next[kind] = i + 1
                new[i] = (t, P[a], np.zeros(3), col[a], False, S[a].max())
            else:
                new[i] = (t, P[a], P[a] - old[i][1], col[a], True, S[a].max())
        self.live[kind] = {**old, **new}
        return ids


def euler(m):
    """SC.euler, also for what points exactly along its own second axis (light straight up): there one angle is free, so 0."""
    if abs(m[2, 0]) > .99999:
        return np.array([np.degrees(np.arctan2(-m[1, 2], m[1, 1])), -90. * np.sign(m[2, 0]), 0.])
    return SC.euler(m)


def straight(R):
    return np.array([euler(r) for r in R])


class Take:
    """One effect: draw(s, t) is film code. t0..t1 in ticks. keep(centres) says which things stay (his own view)."""

    def __init__(self, name, draw, t0, t1, span=128, keep=None, bounds=(24, 14), low=.15, tol=(.25, 4., .06), groups=16, cut=1, thinner=1., light=True):
        self.name, self.t0, self.t1 = name, t0, t1
        self.moments, tr, self.parts = {}, Track(), {}
        self.ground, box = {}, None
        for i in range(int(round((t1 - t0) * 2)) + 1):
            t = t0 + i / 2
            s = Rec(span)
            draw(s, min(t, t1 - .01) if i else t + 1e-3)
            out, ribs = [], {}
            G = {}
            for kind, P, R, S, col in s.items:
                if col is None:                                   # panels: (corners, picture, uv)
                    ribs[kind] = ribs.get(kind, -1) + 1
                    k = f'{kind}{ribs[kind]}'
                    q = np.asarray(P, float)
                    on = np.ones(len(q), bool) if keep is None else keep(q.mean(1))
                    if on.any():
                        out.append(Panels(k, q[on], [u for u, o in zip(S, on) if o], R, np.flatnonzero(on)))
                        self.parts[k] = Part(fps=1, groups=1, tol=tol)
                    continue
                on = np.ones(len(P), bool) if keep is None else keep(P)
                if on.any():
                    G.setdefault(kind, []).append((P[on], R[on], S[on], np.asarray(col)[on]))
            for kind, v in G.items():
                P, R, S, col = [np.concatenate([x[j] for x in v]) for j in range(4)]
                ids = tr.step(t, kind, P, S, col)
                if thinner < 1 and kind.startswith('bit'):
                    ok = np.array([(i * .618034) % 1 < thinner for i in ids])
                    if not ok.any():
                        continue
                    P, R, S, col, ids = P[ok], R[ok], S[ok], col[ok], [i for i, o in zip(ids, ok) if o]
                if kind.startswith(('bit', 'bar')):
                    lit = kind.endswith('_lit')
                    out.append(Boxes(kind, ids, P, S, col, straight(R)))
                    self.parts[kind] = Part(PAL, lit=lit, groups=20 if kind.startswith('bar') else groups, tol=tol, cross=light)
                else:
                    sh = feather(light) if kind.endswith('feather') else note(kind[-2:], light)
                    r = Rigid(kind, ids, P, straight(R), np.ones(len(P)), sh)
                    r.scale = S
                    out.append(r)
                    self.parts[kind] = Part(groups=8, tol=tol)
            if s.map[..., 3].any():
                self.ground[t] = s.map
                y, x = np.nonzero(s.map[..., 3])
                b = np.array([x.min(), y.min(), x.max() + 1, y.max() + 1])
                box = b if box is None else np.array([*np.minimum(box[:2], b[:2]), *np.maximum(box[2:], b[2:])])
            self.moments[round(t, 3)] = out
        if box is not None:                                       # one flat picture on the ground, a new one every tick
            o, z = span, max(1, cut)
            half = int(np.ceil(max(o - box[0], o - box[1], box[2] - o, box[3] - o) / z) * z)
            for t, m in self.ground.items():
                im = m[o - half:o + half:z, o - half:o + half:z]
                self.moments[round(t, 3)].append(Panels('ground', [[(-half, low, -half), (half, low, -half), (-half, low, half), (half, low, half)]], [(0, 0, 2 * half // z, 2 * half // z)], im))
            self.parts['ground'] = Part(fps=1, groups=1)
        self.bounds = bounds

    def entity(self):
        return Entity(self.name, lambda t: self.moments[t], self.t0, self.t1, self.parts, self.bounds)
