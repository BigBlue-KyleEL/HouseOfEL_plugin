"""Cleaving Crescent (from cresfx.py, film7.py): the flying crescent, the Void Coil, the clench and the flat burst."""
import functools

import numpy as np

from core import PAL, Boxes, Rigid, Shape, bars, cube, euler, fit, frame, noise, ss
from fx_common import ring, shards
from fx_hook import PR
from rig import Rig, cell, num

SZ = {'n': dict(R=31., W=23., n=12), 'e': dict(R=50., W=34., n=16)}
ARC, SL, PX, ROLL = 78., 40., 8, 35.


@functools.lru_cache(None)
def tex(form, reveal, fade, var):
    z = SZ[form]
    w, h = z['n'] * PX, int(z['W'])
    U, V = np.meshgrid(np.arange(w), np.arange(h))
    x, g = np.abs((np.arange(w) + .5) / w * 2 - 1), h / 23.
    env = np.clip(1 - x ** 2.1, 0, 1) ** .62
    on_u = x < reveal
    comb = noise(U / 2.1, 0 * V + 7. + var * 1.7, 31) * .55 + noise(U / 6., 0 * V + 2. + var * .6, 32) * .45
    d = (V + .5) / np.maximum(h * env * (.5 + .62 * comb), .01)
    st, s2 = noise(U / 1.5, V / (7. * g) - var * .8, 33), noise(U / 2.6, V / (9. * g) - var * .6 + 20, 34)
    gr = noise(U / 2.3, V / 2.6, 35) * .6 + noise(U / 6., V / 5., 36) * .4
    on = on_u & (d < 1)
    q = d + (st - .5) * .5
    i = np.where(on, 4, -1)
    i = np.where(on & (q < .86), 3, i)
    i = np.where(on & (q < .62), 2, i)
    i = np.where(on & (q < .32), 1, i)
    i = np.where(on & (s2 > .74) & (d > .22), 5, i)
    i = np.where(on & (s2 < .22) & (d > .34), 4, i)
    i = np.where(on & (V < (1.5 + 1.7 * env) * g * (1 - fade * 2.2)), 0, i)
    i = np.where(on & (d > .45) & (st < .30 + .25 * (d - .45)), -1, i)
    i = np.where((d >= 1) & (d < 1.35) & on_u & (st > .80), 3, i)
    if fade > 0:
        i = np.where(gr < ss(0, 1, fade), -1, i)
        i = np.where((i >= 1) & (i < 4) & (fade > .3), i + 1, i)
        i = np.where((i == 4) & (fade > .6) & (st > .55), 5 if form == 'e' else 4, i)
    p = np.array(PAL[form], float)
    return np.dstack([p[np.clip(i, 0, 5)], np.where(i >= 0, 255, 0)]).astype(np.uint8)


def wave_panels(form):
    """The crescent flying along -z with its tip at 0: (middle, angles, size, uv) of every panel."""
    z = SZ[form]
    R, W, n, h = z['R'], z['W'], z['n'], int(z['W'])
    f, rt, up, a = np.array([0, 0, -1.]), np.array([1., 0, 0]), np.array([0, 1., 0]), np.radians(ROLL)
    s, u = rt * np.cos(a) - up * np.sin(a), rt * np.sin(a) + up * np.cos(a)
    e, sl, o_ = np.radians(np.linspace(-ARC, ARC, n + 1)), np.radians(SL), []
    for i in range(n):
        m = (e[i] + e[i + 1]) / 2
        o, tg = f * np.cos(m) + s * np.sin(m), -f * np.sin(m) + s * np.cos(m)
        ac = o * np.cos(sl) + u * np.sin(sl)
        L = 2 * R * np.sin((e[i + 1] - e[i]) / 2) * 1.03
        c = -f * R + o * R * np.cos((e[i + 1] - e[i]) / 2) - ac * W / 2
        A, B = tg * L / 2, ac * W / 2
        k, M, w_, h_ = fit(np.array([c - A + B, c + A + B, c - A - B, c + A - B]))
        o_.append((k, euler(M), w_, h_, (i * PX, 0, PX, h)))
    return o_


def fly(form):
    """phase 0 it flies (length = how far it may go), 1 it has stopped there and crumbles."""
    r = Rig(f'v2_crescent_{form}')
    r.pre += ['v.k = math.floor(v.t);',
              'v.d0 = v.ph == 1 ? v.goal : math.min(10 + 19.2 * v.t + 16 * math.max(0, 1 - v.t / 5), v.goal);']
    P = wave_panels(form)

    def wave(p, frames, pick, show, d):
        r.part(p, frames, pick=pick, show=show)
        r.pre.append(f'v.{p} = {d};')
        r.bone(p, 'go', pos=[0, f'v.{p} * math.sin(-v.a) - 13 * math.max(0, 1 - v.{p} / 95)', f'0 - v.{p} * math.cos(v.a)'], turn=['0 - v.a', 0, 0])
        for i, (c, ang, w, h, uv) in enumerate(P):
            r.bone(p, f'q{i}', 'go', pivot=c, rot=ang, cubes=[cube((0, 0, 0), (w, h, 0), {'south': uv})])
    wave('w0', [tex(form, .5, 0, 0), tex(form, .82, 0, 1), *[tex(form, 1., 0, v) for v in range(4)], *[tex(form, 1., f, 1) for f in (.15, .4, .62, .84)]],
         'v.ph == 1 ? 6 + math.min(math.floor(v.u), 3) : (v.t < 1 ? 0 : (v.t < 2 ? 1 : 2 + math.mod(v.k, 4)))', 'v.ph == 0 || v.u < 4', 'v.d0')
    for j, f in enumerate((.42, .62, .82), 1):      # crumbling copies, one left behind every tick, gone in three
        x = f'(v.k - {j})'
        wave(f'c{j}', [tex(form, 1., f, v) for v in range(4)], f'math.mod(v.k - {j} + 4, 4)',
             f'v.k > {j + 1} && v.c{j} < v.goal', f'10 + 19.2 * {x} + 16 * math.max(0, 1 - {x} / 5)')
    return r


# ---------------------------------------------------------------- baked pieces round the stop point

@functools.lru_cache(None)
def blade_shape(form):
    """One curved shard, tip along +y at 0. The hidden faces between its slices are left out."""
    n = len(PR)
    return Shape([cube((np.array(c) - [4., 15.2, 0]), np.array(s) * [1, 1.02, 1], {f: cell(j, n) for f in ('north', 'south', 'east', 'west', *(('up',) if j > 25 else ('down',) if j < 2 else ()))})
                  for j, (c, s, _) in enumerate(PR)], None, 4 * n + 6, None)


@functools.lru_cache(None)
def blade_tex(form, eat, hot):
    from rig import solid
    r, col = np.random.default_rng(8), []
    for c, s, i in PR:
        gone = eat > 0 and r.random() * .35 + c[1] / 15.2 * .75 < eat
        col.append(None if gone else max(0, (i - 1 if i > 2 else i) - hot))
    return solid(len(PR), col, PAL[form])


def blades(form, C, D, spin, scale, eat, hot):
    return Rigid('blade', range(5), C, [euler(frame(d, s)) for d, s in zip(D, spin)], np.full(5, scale), blade_shape(form), blade_tex(form, round(float(eat), 2), hot))


def dust(form):
    return lambda t: shards('dust', np.zeros(3), np.array([0, 0, 1.]), t, n=18 if form == 'n' else 24, life=7., speed=8., seed=6, size=2.5)


def coil(t, T=10., rad=80., n=34):
    """Void Coil: void drawn in along a spiral, a knot of it tightening in the middle (at 0; the floor is 18 below)."""
    r = np.random.default_rng(12)
    a0, b = np.arange(n) / n * 2 * np.pi * 3 + r.uniform(-.2, .2, n), np.arange(n) / n * (T - 3.5) - .8
    life, y0, w0, o = r.uniform(4., 5.2, n), r.uniform(1.5, 20, n), r.uniform(1.3, 2.3, n), []

    def at(p):
        R, a = rad * (1 - p) ** 1.25 * np.interp(y0, [1, 20], [1., .8]), a0 - p * 2.6
        return np.stack([np.cos(a) * R, (y0 - 20) * (1 - p ** 1.6), np.sin(a) * R], 1)
    p = (t - b) / life
    ok = (p > 0) & (p < 1)
    q = np.clip(p, 0, 1)
    if ok.any():
        A, B = at(np.clip(q - .13, 0, 1)), at(q)
        ok &= np.linalg.norm(A - B, axis=1) > .2
        o.append(bars('in', np.where(ok)[0], A[ok], B[ok], (w0 * (1 - .35 * q))[ok], np.where(q < .3, 3, np.where(q < .62, 5, np.where(q < .86, 2, 1)))[ok]))
    k = np.clip(t / 2., 0, 1) * np.clip((T + .8 - t) / .8, 0, 1)
    g = np.arange(-3, 4)
    X = np.stack(np.meshgrid(g, g, g), -1).reshape(-1, 3).astype(float)
    l = np.linalg.norm(X, axis=1)
    z = noise(X[:, 0] * .7 + t * .5 + 9, X[:, 1] * .7 + X[:, 2] * .9 + 9, 41)
    m = np.where((l < 2.0 + 1.4 * z * k + .35 * np.sin(t * 2.2)) & (l > .9))[0]
    if k > .05 and len(m):
        a = t * .35
        R = np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])
        o.append(Boxes('knot', m, X[m] * 2.1 * k @ R.T, np.full(len(m), 2.15 * k), np.where(z[m] > .62, 5, np.where(z[m] < .25, 2, 4)), np.tile([0, np.degrees(a), 0], (len(m), 1))))
    return o


HH, FAR = np.array([1.5, -2.5, 3., -1., .5]), 54.


def angles():
    r = np.random.default_rng(9)
    return .35 + np.arange(5) * 2 * np.pi / 5 + r.uniform(-.14, .14, 5)


def fo(x):
    return 1 - np.exp(-max(x, 0) / 1.05)


def burst(form, t, floor=-17.):
    """t < 3: the pieces are sucked into a knot. From 3 on they blow out flat in every direction."""
    big, o, e, A = 1. if form == 'n' else 1.22, [], t - 3, angles()
    if t < 0:
        return o
    sp5 = [8 * (-1) ** j for j in range(5)]
    if e < 0:
        k = t / 3
        R, a = 26 * (1 - k) ** .8 + 5, A - 1.5 * (1 - k) ** 1.3
        d = np.stack([np.cos(a), 0 * a, np.sin(a)], 1)
        o.append(blades(form, d * (R + 9 * big) + np.outer(HH * (1 - k), [0, 1, 0]), d, sp5, big * (.75 + .35 * k), 0, 0))
        g = np.arange(-2, 3)
        X = np.stack(np.meshgrid(g, g, g), -1).reshape(-1, 3).astype(float)
        l = np.linalg.norm(X, axis=1)
        m = np.where((l < .8 + 1.7 * k) & ((l > 1.2) | (k < .5)))[0]
        return o + [Boxes('heart', m, X[m] * 2., np.full(len(m), 2.05), np.where(l[m] < 1.8 * k, 0, 1))]
    if e < 6:
        o.append(ring('ring', form, [0, 0, 0], (10 + FAR * 1.02 * fo(e + .25)) * (1 if form == 'n' else 1.12), min(9 * big + 20 * fo(e), 24 * big),
                      0. if e < 1.3 else min(.92, .16 + .17 * (e - 1.3)), int(e) % 3, 16., 26, 26, tn=30))
    if e < 2.4:
        n = 10
        a, k = np.arange(n) / n * 2 * np.pi + .35 + .31, np.ceil((1 - e / 2.4) * 4) / 4
        L, d = np.where(np.arange(n) % 2, 34, 54) * big * (.55 + .45 * min(1, e / .8)), np.stack([np.cos(a), 0 * a, np.sin(a)], 1)
        x0 = L * min(.8, e / 2.6)
        for g in range(4):
            o.append(bars(f'ray{g}', range(n), d * (x0 + (L - x0) * g / 4)[:, None], d * (x0 + (L - x0) * (g + 1) / 4 + .2)[:, None], max(.5, (3.6 - 1.0 * g) * k * big), 0 if g < 2 or e < 1 else 1))
        if e < 1.2:
            o.append(Boxes('flash', [0, 1], [[0, 0, 0]] * 2, [[15 * big, 5, 9 * big], [9 * big, 8, 15 * big]], [0, 0]))
    rr = 8 + FAR * fo(e + .15) + 1.1 * min(e, 8)
    d = np.stack([np.cos(A), 0 * A, np.sin(A)], 1)
    tt = np.stack([-d[:, 2], 0 * A, d[:, 0]], 1)
    lift = np.outer(HH * min(1, e), [0, 1, 0])
    if e < 8.5:
        o.append(blades(form, d * rr + lift - [0, .10 * max(0, e - 3) ** 2, 0], d * np.cos(.30) + tt * np.sin(.30), [(-1) ** j * 10 + 180 * (j % 2) for j in range(5)],
                        1.95 * big, 0. if e < 3.2 else (e - 3.2) / 4.6, 1 if e < 2.6 else 0))
    if e < 4.6:
        x0 = rr * np.interp(e, [0, 1, 4.6], [.15, .3, .97])
        if rr - 12 * big > x0 + 2:
            s, b, w = d * x0 + lift, d * (rr - 12 * big) + lift, (1 - e / 4.8) * big
            o.append(bars('streak', range(5), s, b, 4.2 * w, 2))
            o.append(bars('streak2', range(5), s + (b - s) * .35 + [0, .5, 0], b + [0, .5, 0], 3.6 * w, 0 if e < 1.6 else 1))
    n, g = 44 if form == 'n' else 56, np.random.default_rng(14)
    a, sp, lf = g.uniform(0, 6.283, n), g.uniform(.35, 1.15, n), g.uniform(4, 9.5, n)
    k = e / lf
    R = 6 + FAR * 1.05 * sp * (1 - np.exp(-e / 1.5))
    p = np.stack([np.cos(a) * R, g.normal(0, 2.2, n) + g.uniform(0, 1.6, n) * e - .17 * e * e, np.sin(a) * R], 1)
    p[:, 1] = np.maximum(p[:, 1], floor + .8)
    z = g.uniform(1.6, 3.4, n) * (1 - np.floor(k * 3) / 3.6)
    ok = k < 1
    if ok.any():
        o.append(Boxes('bits', np.where(ok)[0], p[ok], z[ok], np.clip(np.floor(k * 4.6), 0, 4)[ok]))
    return o


def scored(form, t):
    """The floor is scored under each blade (its own entity, on the floor; t counts from the burst itself)."""
    e = t
    if not 0 <= e < 11:
        return []
    A, rr = angles(), 8 + FAR * fo(e + .15) + 1.1 * min(e, 8)
    x1, x0, w = min(rr, FAR + 4) * .94, np.interp(e, [0, 6, 11], [10, 10, 34]), np.interp(e, [0, 1, 6, 11], [1.2, 2.6, 2.0, .3])
    if x1 <= x0 + 2:
        return []
    m, q, uv = np.array([0, .3, .62, .84, 1.]) * (x1 - x0) + x0, [], []
    for a in A:
        d, s = np.array([np.cos(a), 0, np.sin(a)]), np.array([-np.sin(a), 0, np.cos(a)])
        for j in range(4):
            h = s * w * (.6, 1., .7, .35)[j] / 2
            p0, p1 = d * m[j] + [0, .5, 0], d * m[j + 1] + [0, .5, 0]
            q.append([p0 + h, p1 + h, p0 - h, p1 - h]), uv.append((.5, .5, 1, 1))
    im = np.zeros((16, 16, 4), np.uint8)
    im[...] = (*PAL[form][2 if e < 2 else 3 if e < 6 else 4], 255)
    from core import Panels
    return [Panels('cut', q, uv, im)]
