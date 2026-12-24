"""What several of miriyoku's effects share: torn rings, sparks, souls, the painted ground."""
import functools
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import make_anchor3d as a3                       # noqa: E402
import make_maw3d                                # noqa: E402,F401  (adds the soul's shape)
from core import C1, PAL, Boxes, Panels, Rigid, Shape, bars, noise, ss   # noqa: E402

E = np.array(PAL['e'], float)
STONE = [(104, 128, 72), (122, 88, 60), (112, 112, 118)]
I6 = np.arange


@functools.lru_cache(None)
def soul_shape():
    """The little soul her aura already uses, round its own middle."""
    c = a3.bedrock_geometry('soul', 'x', bone='body')['minecraft:geometry'][0]['bones'][0]['cubes']
    lo, hi = min(q['origin'][1] for q in c), max(q['origin'][1] + q['size'][1] for q in c)
    c = [{**q, 'origin': [q['origin'][0], q['origin'][1] - (lo + hi) / 2, q['origin'][2]]} for q in c]
    return Shape(c, np.array(a3.texture('soul').convert('RGBA')), len(c), None)


def souls(part, ids, ps):
    """ps: (place, where it looks, size, tilt)"""
    if not ps:
        return []
    ang = [(-tl, np.degrees(np.arctan2(-hd[0] - 1e-6, -hd[2] - 1e-6)), 0) for _, hd, _, tl in ps]
    return [Rigid(part, ids, [p[0] for p in ps], ang, [p[2] for p in ps], light_shape('soul'))]


@functools.lru_cache(256)
def ringtex(form, fade, var, n, h, big):
    """A torn ring: white torn edge, long combed tails. big = the transformation's and Exhale's wide one."""
    w = n * 8
    U, V = np.meshgrid(I6(w), I6(h))
    U2 = U * (1 if big or n >= 30 else 1)
    comb = noise(U2 / 2.1, 0 * V + 7. + var, 51) * .6 + noise(U2 / (11. if big else 9.), 0 * V + 2., 52) * .6
    tp = (np.clip(6. * noise(U2 / 5., 0 * V + 70. + var, 58) - 1.2, 0, 5) if big else np.clip(5. * noise(U2 / 4., 0 * V + 70. + var, 58) - 1.2, 0, 4))
    d = (V + .5 - tp) / np.maximum(h * ((.22 + .72 * comb) if big else (.30 + .62 * comb)), .01)
    if big:
        st, s2, gr = noise(U2 / 1.6, V / 9. - var * .8, 53), noise(U2 / 2.8, V / 11. + 20, 54), noise(U2 / 2.6, V / 3., 55) * .6 + noise(U2 / 9., V / 7., 56) * .4
        q2, q1, vi, hot, cut, a, b = .58, .30, .70, (9.5, .4, 9), 1.7, .35, .36
    else:
        st, s2, gr = noise(U2 / 1.5, V / 7. - var * .8, 53), noise(U2 / 2.6, V / 9. + 20, 54), noise(U2 / 2.3, V / 2.6, 55) * .6 + noise(U2 / 7., V / 5., 56) * .4
        q2, q1, vi, hot, cut, a, b = .6, .32, .72, (8.5, .6, 7), 1.7, .4, .34
    on = (d >= 0) & (d < 1)
    q = d + (st - .5) * .5
    i = np.where(on, 4, -1)
    i = np.where(on & (q < .84), 3, i)
    i = np.where(on & (q < q2), 2, i)
    i = np.where(on & (q < q1), 1, i)
    i = np.where(on & (s2 > vi) & (d > .22), 5, i)
    i = np.where(on & (V < np.clip(hot[0] * noise(U2 / 3.3, 0 * V + 30. + var, 57) - hot[1], 0, hot[2]) * (1 - fade * cut) + tp), 0, i)
    i = np.where(on & (d > a) & (st < b + .25 * (d - a)), -1, i)
    if fade > 0:
        i = np.where(gr < ss(0, 1, fade), -1, i)
        i = np.where((i >= 1) & (i < 4) & (fade > .35), i + 1, i)
    p = np.array(PAL[form], float)
    return np.dstack([p[np.clip(i, 0, 5)], np.where(i >= 0, 255, 0)]).astype(np.uint8)


def ring(part, form, c, R, W, fade, var, tilt, n=30, h=26, big=False, tn=None):
    """n panels in a circle. tn: how many panels' worth of texture goes round (fewer panels, same drawing)."""
    tn = tn or n
    s, q, uv = np.radians(tilt), [], []
    px = 8. * tn / n
    for i in range(n):
        m = (i + .5) * 2 * np.pi / n
        o, tg = np.array([np.sin(m), 0, -np.cos(m)]), np.array([np.cos(m), 0, np.sin(m)])
        ac = o * np.cos(s) + np.array([0, np.sin(s), 0])
        L = 2 * R * np.sin(np.pi / n) * 1.02
        k = np.asarray(c, float) + o * R * (np.cos(np.pi / n) if not big else 1) - ac * W / 2
        A, B = tg * L / 2, ac * W / 2
        q.append([k - A + B, k + A + B, k - A - B, k + A - B])
        uv.append((i * px, 0, px, h))
    return Panels(part, q, uv, ringtex(form, float(round(fade, 2)), var, tn, h, big))


def shards(part, at, d, a, n=16, life=8., speed=9., seed=5, size=2.4, floor=None):
    """Crisp pixels thrown back off a hit."""
    from core import frame
    if not 0 <= a < life:
        return []
    r = np.random.default_rng(seed)
    F = frame(d)
    v = np.stack([r.normal(0, 1, n), -r.uniform(.1, 1., n), r.normal(0, 1, n)], 1)
    v /= np.linalg.norm(v, axis=1)[:, None]
    sp, lf = r.uniform(.45, 1., n) * speed, r.uniform(.5, 1, n) * life
    k = a / lf
    p = np.asarray(at) + (v @ F.T) * (sp * 2.2 * (1 - np.exp(-a / 2.2)))[:, None]
    p[:, 1] -= .10 * a * a
    z, i = size * (1 - np.floor(k * 3) / 3.6), np.clip(np.floor(k * 4.5), 0, 4)
    ok = (k < 1) & (True if floor is None else p[:, 1] > floor)
    return [Boxes(part, np.where(ok)[0], p[ok], z[ok], i[ok])] if ok.any() else []


# ---------------------------------------------------------------- the ground, painted one pixel a unit

NA = noise(*np.meshgrid(I6(512) / 9., I6(512) / 9.), 91)
NB = noise(*np.meshgrid(I6(512) / 2.4, I6(512) / 2.4), 92)
FLOOR = .55


class Ground:
    """A see-through picture lying on the floor, middle at (cx, cz)."""

    def __init__(self, size, cx=0, cz=0):
        self.n, self.cx, self.cz = size, cx, cz
        iu, iv = np.meshgrid(I6(size) - size // 2 + cx, I6(size) - size // 2 + cz)
        self.X, self.Z = iu + .5, iv + .5
        self.n1, self.n2 = NA[(iv + 200) & 511, (iu + 200) & 511], NB[iv & 511, iu & 511]
        self.rr = np.hypot(self.X, self.Z)
        self.clear()

    def clear(self):
        self.im = np.zeros((self.n, self.n, 4), np.uint8)
        return self

    def put(self, m, c):
        self.im[m] = (*[int(x) for x in c], 255)

    def panel(self, part):
        h, x, z = self.n / 2, self.cx, self.cz
        q = [[(x - h, FLOOR, z - h), (x + h, FLOOR, z - h), (x - h, FLOOR, z + h), (x + h, FLOOR, z + h)]]
        return [Panels(part, q, [(0, 0, self.n, self.n)], self.im.copy())] if self.im[..., 3].any() else []


# ---------------------------------------------------------------- a lighter copy of a voxel shape

UVX = {0: (2, 1), 1: (0, 2), 2: (0, 1)}
SIDES = [(0, -1, 'west'), (0, 1, 'east'), (1, -1, 'down'), (1, 1, 'up'), (2, -1, 'north'), (2, 1, 'south')]


@functools.lru_cache(None)
def light_shape(name):
    """Exactly the same shape: everything that lies in one flat layer becomes one cut-out picture (fewer faces, same look)."""
    from core import cube
    vox = a3.SHAPES[name]()
    have = {tuple(k) for k in vox}
    ks = np.array(list(have))
    mid = (ks[:, 1].min() + ks[:, 1].max() + 1) / 2
    W = 64
    im, cubes, x0, y0, row = np.zeros((W, W, 4), np.uint8), [], 0, 0, 0
    todo = []
    for ax, sg, face in SIDES:
        u, v = UVX[ax]
        for l in sorted(set(ks[:, ax])):
            cells = [k for k in have if k[ax] == l and tuple(k[i] + (sg if i == ax else 0) for i in range(3)) not in have]
            if cells:
                a = np.array(cells)
                todo.append((ax, sg, face, l, cells, a[:, u].min(), a[:, u].max() + 1, a[:, v].min(), a[:, v].max() + 1))
    for ax, sg, face, l, cells, u0, u1, v0, v1 in sorted(todo, key=lambda q: q[7] - q[8]):
        u, v = UVX[ax]
        w, h = int(u1 - u0), int(v1 - v0)
        if x0 + w > W:
            x0, y0, row = 0, y0 + row, 0
        for k in cells:                                # as seen from outside: left to right, top to bottom
            cx = k[u] - u0 if face in ('south', 'west', 'up', 'down') else u1 - 1 - k[u]
            cy = v1 - 1 - k[v] if face != 'up' else k[v] - v0
            im[y0 + int(cy), x0 + int(cx)] = (*a3.colour(vox, k, face)[:3], 255)
        s, c = [0., 0., 0.], [0., 0., 0.]
        s[u], s[v] = w, h
        c[ax], c[u], c[v] = l + (sg > 0), (u0 + u1) / 2, (v0 + v1) / 2
        cubes.append(cube((c[0], c[1] - mid, c[2]), s, {face: (x0, y0, w, h)}))
        x0, row = x0 + w, max(row, h)
    H = 16
    while H < y0 + row:
        H *= 2
    return Shape(cubes, im[:H], len(cubes), None)
