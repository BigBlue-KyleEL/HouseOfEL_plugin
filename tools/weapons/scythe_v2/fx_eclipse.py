"""The Eclipse transformation's world (from ecfx.py): ground, void pool, the flat eclipse, souls, ribbons, stones, release."""
import functools

import numpy as np

import body as Y
from core import C1, PAL, Boxes, Panels, bars, noise, pchip, ss
from fx_common import E, STONE, Ground, ring, shards, souls

BEAT = (1.6, 5.2, 12, 15.6, 19, 22, 24.6, 27, 29, 31, 32.8, 34.4, 35.8, 37)


def warp(t):
    """Everything hangs for a moment before totality, then goes at once."""
    return float(np.interp(t, [0, 36.5, 39.8, 41, 200], [0, 36.5, 37.4, 41, 200]))


def pool(t):
    return float(np.interp(t, [11.6, 13, 20, 34, 39, 41, 46, 48.5, 52], [0, 15, 27, 44, 36, 30, 34, 120, 165]))


GA, GB = Ground(168), Ground(336)


def ground(t):
    if not .5 <= t < 90:
        return []
    g = (GA if t < 46 else GB).clear()
    n, n2, rr = g.n1, g.n2, g.rr
    for tb in BEAT:
        q = t - tb
        if 0 < q < 9:
            R = 8 + 17 * q ** .86
            g.put((np.abs(rr - R - 3 * (n - .5)) < 1.7 * (1 - q / 9.5)) & (n2 > .25 + .06 * q), E[1 if q < 2.5 else 2 if q < 5 else 5])
    R = pool(t)
    if R > 0:
        fade = C1((t - 46.6) / 5.6)
        r2, sw = rr - R * (1 + .30 * (n - .5)), np.sin(np.arctan2(g.Z, g.X) * 3 + rr * .16 + t * .55)
        keep = n2 > fade * 1.05 - .02
        g.put((r2 < 0) & keep, (12, 4, 16))
        g.put((r2 < -3) & (sw > .86) & (n2 > .35) & keep, E[3])
        g.put((r2 < -3) & (sw > .965) & keep, E[5])
        g.put((np.abs(r2) < 1.6) & keep, E[1])
        g.put((r2 > 1.6) & (r2 < 4.5) & (n2 > .62) & keep, E[2])
    if t >= 12:
        dz = 11 if t < 46 else 0
        th, r3 = np.arctan2(g.Z + dz, g.X), np.hypot(g.X, g.Z + dz)
        L = np.interp(t, [12, 13.2, 45.9, 46, 48.5], [4, 20, 30, 40, 150])
        q = (th / (2 * np.pi) * 11 + .09 * np.sin(r3 * .10) + .05 * np.sin(r3 * .37 + 2) + .05 * (n2 - .5)) % 1
        wd = np.where(r3 < L, .9 * (1 - r3 / L) + .35, 0) / np.maximum(r3, 3) * 1.7
        al = np.interp(t, [46, 70, 90], [1, 1, 0])
        g.put((np.abs(q - .5) < wd) & (r3 > 3) & (n2 < al + .02) & (r3 > R * (t < 46)), E[2] if t < 52 else E[3] if t < 60 else (34, 22, 30))
    return g.panel('ground' if t < 46 else 'wave' if t < 60 else 'scar')


S = 112
_X, _Y = np.meshgrid(np.arange(S) - S / 2 + .5, S / 2 - np.arange(S) - .5)
_R, _T = np.hypot(_X, _Y), np.arctan2(_Y, _X)


@functools.lru_cache(400)
def sun(ph, off, fade, v):
    R0 = 26.
    i = np.full((S, S), -1)
    n = noise(_X / 5. + 60, _Y / 5. + 60, 81)
    fl = noise(_T * 4.2 + 20 + v * .35, 0 * _T + v * 1.3, 82) * .7 + noise(_T * 11 + 50, 0 * _T + v * 2.1, 83) * .5
    tot = ph >= 2
    R = R0 * min(1, ph)
    ray = R + (5 if not tot else 9) * min(1, ph) * (.25 + 1.7 * fl ** 2)
    if tot:
        ray = ray + 10 * np.maximum(0, np.cos(_T * 2)) ** 22 + 7 * np.maximum(0, np.sin(_T * 2)) ** 22
    i = np.where(_R < ray, 3, i)
    i = np.where(_R < R + (ray - R) * .62, 2, i)
    i = np.where(_R < R + (ray - R) * .3, 1, i)
    i = np.where(_R < R, 2, i)
    i = np.where((_R < R) & (n > .44), 1, i)
    i = np.where((_R < R) & (n > .72), 2, i)
    i = np.where((_R < R) & (_R > R - 2.2), 0, i)
    if off < 90:
        m = np.hypot(_X - off, _Y - off * .22)
        i = np.where((m < R0 - .4) & (_R < R + 2.5), 6, i)
        i = np.where((m < R0 + .9) & (m >= R0 - .4) & (_R < R + 1), 0, i)
        if tot:
            i = np.where(_R < R0 - .6, 6, i)
            i = np.where((_R >= R0 - .6) & (_R < R0 + 1.9 + .9 * fl), 0, i)
    if fade > 0:
        i = np.where(noise(_X / 3. + 9, _Y / 3. + 9, 84) < ss(0, 1, fade), -1, i)
    p = np.vstack([E, [(20, 7, 32)]])
    return np.dstack([p[np.clip(i, 0, 6)], np.where(i >= 0, 255, 0)]).astype(np.uint8)


def eclipse_at(t):
    """Texture and size of the eclipse at tick t (its place and the turn to each viewer are the entity's)."""
    ph = float(np.round(np.interp(t, [13, 20, 27], [.12, .6, 1]), 2))
    off = 99. if t < 21 else float(np.round(54 * (1 - C1((t - 21) / 20.)) ** 1.25, 1))
    fade = float(np.round(C1((t - 46) / 4.6), 2))
    z = (1 + 2.4 * C1((t - 46) / 5) ** .6) * (1 + .05 * max([0] + [1 - (t - b) / 2.5 for b in BEAT if 0 <= t - b < 2.5]))
    if t >= 41:
        ph, off = 2, 0.
        z *= 1 + .22 * np.exp(-(t - 41) / 1.2)
    return sun(ph, off, fade, int(t / 2) % 5), z


# ---------------------------------------------------------------- souls

_r = np.random.default_rng(21)
NS = 30
SB = np.sort(_r.uniform(12.5, 34, NS))
SA = np.arange(NS) * 2.399 + _r.uniform(-.3, .3, NS)
SD, SL, SW, SH = _r.uniform(28, 70, NS), _r.uniform(12, 17, NS), _r.uniform(0, 6, NS), _r.uniform(8, 26, NS)


def spath(i, x, orb):
    b = np.array([np.cos(SA[i]) * SD[i], 0, np.sin(SA[i]) * SD[i]])
    up = 1 - (1 - C1(x / .5)) ** 2
    p = (b * (1 - .12 * C1(x / .55)) + np.array([0, -7 + up * (7 + SH[i]), 0])
         + np.array([np.sin(x * 9 + SW[i]) * 3, np.sin(x * 13 + SW[i]) * 1.5, np.cos(x * 8 + SW[i]) * 3]) * C1(1.4 - x * 1.2))
    k = C1((x - .52) / .48) ** 2.3
    return p * (1 - k) + orb * k


def soul_flight(t, orb, near=None):
    u, ps, ids, A, B, W, C, J = warp(t), [], [], [], [], [], [], []
    for i in range(NS):
        x = (u - SB[i]) / SL[i]
        if t >= 36.5:
            x = max(x, 0) if SB[i] < 36 else -1
            x = x + (1 - x) * C1((t - 39.8) / 1.2) ** 2 if x >= 0 else x
        if not 0 < x < 1:
            continue
        p = spath(i, x, orb)
        if near is None or np.linalg.norm(p - Y.HEAD) > near:
            ps.append((p, orb - p, max(.18, .95 * C1(x / .18) * (1 - .75 * C1((x - .62) / .38))), np.degrees(np.arctan2(max(0, x - .5) * 2, 1))))
            ids.append(i)
        if x > .55:
            for j, (s, w, c) in enumerate(((.05, 1.5, 1), (.11, 1.1, 5), (.18, .7, 3))):
                a, b = spath(i, max(.5, x - s - .06), orb), spath(i, max(.5, x - s + .01), orb)
                if np.linalg.norm(a - b) > .4 and a[1] > .8 and b[1] > .8 and (near is None or np.linalg.norm(b - Y.HEAD) > near):
                    A.append(a), B.append(b), W.append(w), C.append(c), J.append(i * 3 + j)
    o = souls('souls', ids, ps)
    return o + [bars('trails', J, A, B, W, C)] if A else o


def late_soul(t, orb, head):
    """One little soul that comes too late, goes round her head and finds the orb."""
    if not 60 <= t < 77.2:
        return []
    f = lambda phi, r, y: head * [1, 0, 1] + np.array([np.sin(np.radians(phi)) * r, y, -np.cos(np.radians(phi)) * r])
    V = [f(-24, 40, -6), f(-20, 36, 12), f(-12, 28, 27), f(8, 23, 35), f(34, 21, 37), f(58, 20, 41), f(84, 18, 50), orb]
    p = pchip([60, 63, 66, 69, 72, 74.5, 76.2, 77.2], V)(t) + np.array([0, 1.5 * np.sin(t * 1.5), 0]) * (t < 76)
    return souls('late', [0], [(p, head - p if t < 75.5 else orb - p, .62 * C1((t - 60) / 2) * (1 - .7 * C1((t - 76) / 1.2)), 6 * np.sin(t * 1.5))])


# ---------------------------------------------------------------- ribbons of void

@functools.lru_cache(None)
def rtex(v, fade):
    U, V = np.meshgrid(np.arange(104), np.arange(9))
    a, b = noise(U / 6., 0 * V + v, 95) * 3.2, 9 - noise(U / 5., 0 * V + 5 + v, 96) * 3.6
    n = noise(U / 3., V / 1.7 + v, 97)
    i = np.where((V >= a) & (V <= b), 4, -1)
    i = np.where((i >= 0) & (n > .55), 3, i)
    i = np.where((i >= 0) & (n > .76), 5, i)
    i = np.where((V >= a) & (V < a + 1.1), 1, i)
    i = np.where((V <= b) & (V > b - 1.), 2, i)
    i = np.where(noise(U / 4. + 9, V / 2. + 9, 98) < fade, -1, i)
    return np.dstack([E[np.clip(i, 0, 5)], np.where(i >= 0, 255, 0)]).astype(np.uint8)


def strip(part, P, H, tex, per):
    """A standing ribbon through the points P, H high: panels that overlap a hair so no gap shows."""
    q, uv = [], []
    for i in range(len(P) - 1):
        d = (P[i + 1] - P[i]) * .04
        a, b, h = P[i] - d, P[i + 1] + d, (H[i] + H[i + 1]) / 2
        q.append([a + [0, h, 0], b + [0, h, 0], a, b])
        uv.append((i * per, 0, per, 9))
    return Panels(part, q, uv, tex)


def ribbons(t):
    if t < 14 or t >= 50:
        return []
    u, o, m = warp(t), [], 26
    gr, blow = C1((u - 14) / 12), C1((t - 46) / 3.6)
    for j in range(2):
        s = np.linspace(0, 1, m + 1) * gr
        R = (33 - 14 * s + 2 * np.sin(s * 7 + j)) * np.interp(t, [36, 40.6, 41, 46, 46.01], [1, .62, .9, .8, 1]) * (1 + 5 * blow ** .7)
        an = j * np.pi + s * 6.4 - u * .34 - .012 * max(0, u - 20) ** 2
        P = np.stack([np.cos(an) * R, .8 + s * 66 * (1 - .5 * blow) + 1.4 * np.sin(s * 9 - u * .5), np.sin(an) * R], 1)
        if gr > .01:
            o.append(strip(f'ribbon{j}', P, np.interp(s / gr, [0, .1, .75, 1], [2, 7.5, 6, .8]), rtex((int(t / 2) + j) % 4, float(np.round(blow * .95, 1))), 4))
    return o


# ---------------------------------------------------------------- stones, ash, core, release

_q = np.random.default_rng(31)
NP = 30
PA, PR, PB, PH = _q.uniform(0, 6.283, NP), _q.uniform(34, 112, NP), _q.uniform(15, 30, NP), _q.uniform(3, 24, NP)
PZ, PC, PV = _q.uniform(1.3, 3.6, NP), _q.integers(0, 3, NP), _q.uniform(.7, 1.4, NP)


def stones(t):
    if t < 15 or t > 74:
        return []
    u, ids, C, Z, A = warp(t), [], [], [], []
    for i in range(NP):
        x = u - PB[i]
        if x < 0:
            continue
        d = np.array([np.cos(PA[i]), 0, np.sin(PA[i])])
        h = PH[i] * (1 - np.exp(-x / 7.)) + 1.2 * np.sin(u * .5 + i) if t < 46 else PH[i] * (1 - np.exp(-(46 - PB[i]) / 7.))
        p, a = d * PR[i] * (1 - .10 * C1(x / 14)) + [0, h + PZ[i] / 2, 0], np.array([.5, 1]) * (x * .10 + i)
        if t >= 46:
            q = max(0, t - 46 - PR[i] / 60)
            p, a = p + d * PV[i] * 46 * (1 - np.exp(-q / 5.)) + [0, PV[i] * 2.6 * q - .21 * q * q, 0], a + q * .35
        if p[1] < PZ[i] / 2:
            p[1], a = PZ[i] / 2, a * 0
        z = PZ[i] * C1(x / 2) * (1 - C1((t - 66) / 7))
        if z >= .2:
            ids.append(i), C.append(p), Z.append((z, z * .86, z)), A.append((*np.degrees(a), 0))
    return [Boxes('stones', ids, C, Z, PC[ids], A)] if ids else []


def ash(t, near=0., n=70):
    if not 47 <= t < 86:
        return []
    r = np.random.default_rng(41)
    a, R = r.uniform(0, 6.283, n), r.uniform(4, 120, n)
    y = r.uniform(24, 95, n) - (t - 47) * r.uniform(.9, 1.9, n)
    p = np.stack([np.cos(a) * R + 3 * np.sin(t * .12 + a * 3), y, np.sin(a) * R + 3 * np.cos(t * .1 + a * 2)], 1)
    z, c = r.uniform(.8, 1.7, n) * C1((86 - t) / 12), r.choice([1, 2, 3, 3, 4, 5], n)
    ok = (y > .8) & (np.linalg.norm(p - Y.HEAD, axis=1) > near)
    return [Boxes('ash', np.where(ok)[0], p[ok], z[ok], c[ok])]


HEART = [(255, 240, 255), (226, 184, 255), (176, 116, 240), (116, 66, 186)]


def heart(c, t, z=1.):
    """The bare core that hangs there while the scythe is in pieces."""
    k = np.interp(t, [32.8, 34, 38, 40.6, 41, 41.8], [0, 1, 1.1, .7, 2.0, 0]) * z
    if k <= .05:
        return []
    g = np.arange(-3, 4)
    X = np.stack(np.meshgrid(g, g, g), -1).reshape(-1, 3).astype(float)
    l = np.linalg.norm(X, axis=1)
    m = np.where((l < 2.9) & (l > 1.6))[0]
    X = X[m]
    n = noise(X[:, 0] * .8 + X[:, 2] * .6 + 20, X[:, 1] * .8 + t * .5, 99)
    a = t * .3
    R = np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])
    return [Boxes('heart', m, X * 1.7 * k @ R.T + c, np.full(len(m), 1.76 * k), np.clip((n * 5.2).astype(int) - 1, 0, 3), np.tile([0, np.degrees(a), 0], (len(m), 1)))]


def release(t, near=0.):
    """The full circle at 46: a torn ring out to the whole hit radius (9.2 blocks), a second low one, flash, blades of light."""
    e, o = t - 46, []
    if not 0 <= e < 9:
        return []
    c = np.array([0, 17., 0])
    fo = 1 - np.exp(-(e + .25) / 1.5)
    if e < 7.5:
        o.append(ring('ring', 'e', [0, 17, 0], 14 + 136 * fo, min(10 + 26 * fo, 34), 0. if e < 1.6 else min(.93, .12 + .14 * (e - 1.6)), int(e) % 3, 14., 40, 44, True, 80))
    if .5 < e < 7:
        o.append(ring('low', 'e', [0, 3, 0], 10 + 104 * (1 - np.exp(-(e - .4) / 1.7)), 17, min(.93, .15 + .13 * (e - .5)), (int(e) + 1) % 3, 34., 32, 44, True, 80))
    if e < 2.6:
        n = 14
        a = np.arange(n) / n * 2 * np.pi + .2
        k = np.ceil((1 - e / 2.6) * 4) / 4
        L = np.where(np.arange(n) % 2, 60, 104) * (.5 + .5 * min(1, e / .9))
        d = np.stack([np.cos(a), 0 * a + .03, np.sin(a)], 1)
        x0 = np.maximum(L * min(.8, e / 2.8), near)
        for g in range(4):
            o.append(bars(f'ray{g}', range(n), c + d * (x0 + (L - x0) * g / 4)[:, None], c + d * (x0 + (L - x0) * (g + 1) / 4 + .2)[:, None],
                          max(.5, (6 - 1.5 * g) * k), 0 if g < 2 or e < 1 else 1))
    n, g = 90, np.random.default_rng(14)
    a, sp, lf = g.uniform(0, 6.283, n), g.uniform(.3, 1.15, n), g.uniform(4, 9, n)
    k = e / lf
    R = 8 + 140 * sp * (1 - np.exp(-e / 2.))
    p = np.stack([np.cos(a) * R, 14 + g.normal(0, 4, n) + g.uniform(0, 3., n) * e - .2 * e * e, np.sin(a) * R], 1)
    p[:, 1] = np.maximum(p[:, 1], 1)
    z = g.uniform(2, 4.6, n) * (1 - np.floor(k * 3) / 3.6)
    ok = (k < 1) & (np.linalg.norm(p - Y.HEAD, axis=1) > near)
    if ok.any():
        o.append(Boxes('bits', np.where(ok)[0], p[ok], z[ok], np.clip(np.floor(k * 4.6), 0, 4)[ok]))
    return o


def world(t, fp=False):
    """Everything but the scythe, the cut and the eclipse itself."""
    kd = 'normal' if t < 36 else 'eclipse'
    c = min(t, 95.9)
    ob = Y.orb_fp(kd, 'eclipse', c) if fp else Y.orb(kd, 'eclipse', c)
    o = ground(t) + soul_flight(t, ob, 26. if fp else None) + stones(t) + ash(t, 14. if fp else 0., 48 if fp else 56) + release(t, 34. if fp else 0.)
    if fp:
        return o + heart(ob, t, .7) + late_soul(t, ob, Y.HEAD + [0, 3, 0])
    W = Y.at(kd, 'eclipse', c)
    o += heart(ob, t) + ribbons(t) + late_soul(t, ob, W['head'][0] @ np.array([0, 28., 0]) + W['head'][1])
    if 77 <= t < 84:
        o += shards('spark', ob, np.array([0, -1., 0]), t - 77., n=10, life=6., speed=3.4, size=1.6)
    return o
