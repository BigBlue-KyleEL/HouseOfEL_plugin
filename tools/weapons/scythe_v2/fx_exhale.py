"""Exhale's world (from exhfx.py): all of the Eclipse runs into the ground, it goes off five blocks wide, the souls go free."""
import numpy as np

import body as Y
from core import C1, PAL, Boxes, Panels, bars, pchip
from fx_common import E, STONE, Ground, ring, shards, souls
from fx_eclipse import rtex, strip

RAD, D, BT = 80., 15., (5.2, 8.6, 11.2, 13.)
TIP = np.array([10., 0, -53.])
FPT = np.array([9., 0, -34.])                    # for her the hole sits where her own blade points
BREATH = [(246, 236, 255), (214, 180, 250), (164, 112, 224), (112, 66, 176), (70, 38, 116)]
G = Ground(232, 0, 0)


def ground(t, tip):
    if not 4.2 <= t < 54:
        return []
    g = G.clear()
    n, n2, rr = g.n1, g.n2, g.rr
    dx, dz = g.X - tip[0], g.Z - tip[2]
    r3, th3, th = np.hypot(dx, dz), np.arctan2(dz, dx), np.arctan2(g.Z, g.X)
    if t < 15:
        a = C1((t - 4.2) / 1.2)
        g.put((np.abs(rr - RAD - 2 * (n - .5)) < 1.1) & (n2 > .92 - .62 * a) & (np.sin(th * 16 + t * .35) > -.35), E[2])
        g.put((np.abs(rr - RAD + 3 - 2 * (n - .5)) < .8) & (n2 > .6) & (np.sin(th * 16 + t * .35) > .2), E[3])
        for tb in BT:
            q = (t - tb) / 3.2
            if 0 < q < 1:
                R, wd = (RAD + 20) * (1 - q ** 1.35) + 4, 5.5 * (1 - q) + 1.2
                s = r3 - R - 5 * (n - .5)
                m = np.abs(s)
                g.put((m < wd) & (n2 > .50 - .30 * q), E[4])
                g.put((m < wd * .55) & (n2 > .42), E[3] if q < .35 else E[2])
                g.put((s > -wd * .3) & (s < wd * .15) & (n2 > .25), E[1] if q > .5 else E[2])
        R = np.interp(t, [4.2, 5, 9, 13.6, 14.8, 15], [0, 12, 22, 30, 5, 3]) * (1 + .08 * np.sin(t * 2.2))
        e, sw = r3 - R * (1 + .42 * (n - .5)), np.sin(th3 * 3 - r3 * .22 - t * .9)
        g.put(e < 0, (12, 4, 16))
        g.put((e < -2) & (sw > .84) & (n2 > .3), E[3])
        g.put((e < -2) & (sw > .96), E[5])
        g.put(np.abs(e) < 1.4, E[1])
    Lk = np.interp(t, [4.2, 4.8, 14.8, 15, 17.2], [6, 26, 40, 48, 118])
    q = (th3 / (2 * np.pi) * 9 + .10 * np.sin(r3 * .09) + .06 * np.sin(r3 * .33 + 2) + .05 * (n2 - .5)) % 1
    wd = np.where(r3 < Lk, 1.1 * (1 - r3 / Lk) + .38, 0) / np.maximum(r3, 3) * 1.6
    g.put((np.abs(q - .5) < wd) & (r3 > 2) & (rr < RAD + 3) & (n2 < np.interp(t, [15, 36, 54], [1, 1, 0]) + .02),
          E[1] if 15 <= t < 17.5 else E[2] if t < 22 else E[3] if t < 30 else (34, 22, 30))
    if t >= 15:
        k = C1((t - 17) / 16)
        e = rr - RAD * (1 - np.exp(-(t - 14.7) / 1.1)) - 7 * (n - .5)
        a = (e < 0) & (n2 > k * 1.05 - .02) & (rr < RAD * (1.12 - .75 * k) + 16 * (n - .5))
        g.put(a & (n2 < .60), (16, 6, 20))
        g.put(a & (n2 < .60) & (np.sin(rr * .21 - th * 2) > .80), E[4])
        g.put(a & (n > .63) & (n2 < .42), E[3])
        g.put(a & (e > -3.4) & (t < 24), E[1] if t < 17.5 else E[2])
    return g.panel('ground' if t < 34 else 'scar')


_r = np.random.default_rng(6)
NI = 64
IA = _r.uniform(0, 6.283, NI)
IB = np.sort(_r.uniform(4.4, 12.4, NI))
IL, IY, IW = _r.uniform(2.6, 3.9, NI), _r.uniform(2, 30, NI), _r.uniform(.7, 1.5, NI)
_d = (IA + .36 - np.pi / 2 + np.pi) % (2 * np.pi) - np.pi
IA = np.where(np.abs(_d) < .62, IA + np.sign(_d + 1e-9) * (.62 - np.abs(_d) + .1), IA)      # none of them cross her


def inflow(t, ob, tip, fp):
    if not 4.2 <= t < 15.2:
        return []
    o, c = [], np.array([tip[0], 3., tip[2] + 3])
    p = (t - IB) / IL

    def at(p):
        R, a = RAD * 1.05 * (1 - p) ** 1.3, IA + p ** 1.5 * 2.2
        return np.stack([c[0] + np.cos(a) * R, c[1] + (IY - c[1]) * (1 - p) ** .8 + 6 * np.sin(np.pi * p), c[2] + np.sin(a) * R], 1)
    q = np.clip(p, 0, 1)
    A, B = at(np.clip(q - .16, 0, 1)), at(q)
    k = (p > 0) & (p < 1.1) & (np.linalg.norm(A - B, axis=1) > .5)
    if k.any():
        o.append(bars('in', np.where(k)[0], A[k], B[k], (IW * (1 - .55 * q))[k], np.where(q < .35, 3, np.where(q < .6, 5, np.where(q < .85, 2, 1)))[k]))
    A, B, W, I, J = [], [], [], [], []
    bl, foot = .22 if fp else 1., np.array([tip[0], 0, tip[2]])
    for j in range(22):                          # the Eclipse itself, from the orb down the blade
        y = (t - 4.2) * (.13 + .010 * (t - 4.2)) + j / 22.
        x, lap = y % 1., int(y)
        f = lambda x: (ob + (foot - ob) * x + bl * np.array([0, 17 * np.sin(np.pi * x) * (1 - .35 * x), -12 * np.sin(np.pi * x)])
                       + bl * np.array([np.sin(x * 19 + j * 2.4) * 2.6 * (1 - x * .6), 0, 0]))
        A.append(f(max(0, x - (.09 if j % 3 else .14)))), B.append(f(x)), W.append((1.1 if j % 3 else 1.7) * (.45 if fp else 1)), I.append([1, 2, 5, 3][j % 4])
        J.append(j + 22 * lap)                   # every run down is its own bone, or it would fly back up between two ticks
    return o + [bars('down', J, A, B, np.array(W) * C1((t - 4.2) / 1.5), I)]


def veins(t, W):
    """What is left of the form runs along her arms into the shaft."""
    if not 4.6 <= t < 14.8:
        return []
    r = np.random.default_rng(3)
    A, B, Z, I, J = [], [], [], [], []
    (R, T), (bR, bT) = W['scythe'], W['body']
    G0, H = R @ np.array([6.2, 24., 1.]) + T, R @ np.array([7.5, 40., 1.]) + T
    for j in range(20):
        s = bR @ np.array([r.uniform(-4.6, 4.6), r.uniform(10, 24), r.choice([-2.8, 2.8])]) + bT
        x = (t - r.uniform(4.4, 11.8)) / 2.6
        if not 0 < x < 1:
            continue
        m = s * .5 + G0 * .5 + [np.sin(j * 2.1) * 7, 6, np.sin(j * 2.1) * 4]

        def f(x):
            if x < .72:
                return s * (1 - x) ** 2 + 2 * x * (1 - x) * m + G0 * x * x
            y = (x - .72) / .28
            return (s * .0784 + .4032 * m + .5184 * G0) * (1 - y) + H * y
        a, b = f(max(0, x - .13)), f(x)
        if np.linalg.norm(a - b) > .3:
            A.append(a), B.append(b), Z.append(1.5 * (1 - .3 * x)), I.append(5 if x < .3 else 3 if x < .55 else 2 if x < .8 else 1), J.append(j)
    return [bars('veins', J, A, B, Z, I)] if A else []


def bite(t, tip):
    u = t - 4.2
    if not 0 <= u < 9:
        return []
    o = shards('bite', tip + [0, 2, 0], np.array([0, -1., .25]), u, n=22, life=6., speed=8., size=2.4)
    if u < 4:
        o.append(ring('bitering', 'e', tip + [0, 3, 0], 6 + 24 * (1 - np.exp(-u / 1.1)), 9, min(.9, .05 + .24 * u), int(u) % 3, 30., 16, 22, tn=30))
    return o


_q = np.random.default_rng(31)
NP = 34
PA, PR, PZ = _q.uniform(0, 6.283, NP), _q.uniform(12, 74, NP), _q.uniform(1.4, 4., NP)
PC, PV, PB = _q.integers(0, 3, NP), _q.uniform(.6, 1.4, NP), _q.uniform(4.6, 10, NP)


SMALL = set(np.argsort(PZ)[:13].tolist())      # pebbles nobody can see from a few blocks away


def stones(t, tip, fp=True):
    if not 4.6 <= t < 44:
        return []
    ids, Q, Z, M = [], [], [], []
    for i in range(NP):
        d = np.array([np.cos(PA[i]), 0, np.sin(PA[i])])
        b, x = tip + d * PR[i], min(t, D) - PB[i]
        if x <= 0 or not fp and i in SMALL:
            continue
        pl = C1(x / 9.) ** 1.5 * .42
        p = b * (1 - pl) + tip * pl
        p[1] = min(1., x / 3) * (1.2 + PV[i] * 3.4) * abs(np.sin(x * 1.1 + i)) + PZ[i] * .45
        a = np.array([.5, 1]) * (x * .35 + i)
        if t >= D:
            q, w = t - D, p * [1, 0, 1]
            y = p[1] + PV[i] * 9 * q - .62 * q * q
            p = p + w / (np.linalg.norm(w) + 1e-6) * PV[i] * 46 * (1 - np.exp(-q / 3.6))
            p[1], a = y, a + q * .5
        if p[1] < PZ[i] * .45:
            p[1], a = PZ[i] * .45, np.array([0, i])
        z = PZ[i] * C1(x / 1.2) * (1 - C1((t - 34 - i * .12) / 5))
        if z >= .25:
            ids.append(i), Q.append(p), Z.append((z, z * .86, z)), M.append((*np.degrees(a), 0))
    return [Boxes('stones', ids, Q, Z, PC[ids], M)] if ids else []


def fo(x, k=1.15):
    return 1 - np.exp(-max(0, x) / k)


def blast(t, ob, tip, fp):
    e, o = t - D, []
    if not 0 <= e < 12:
        return []
    if e < 7.6:
        o.append(ring('ring', 'e', [0, 17, 0], 10 + RAD * fo(e + .2), min(9 + 20 * fo(e), 27), 0. if e < 1.5 else min(.93, .12 + .14 * (e - 1.5)), int(e) % 3, 20., 32, 44, True, 48))
    if .5 < e < 7.:
        o.append(ring('low', 'e', [0, 3, 0], 8 + 66 * fo(e - .4, 1.6), 15, min(.93, .14 + .13 * (e - .5)), (int(e) + 1) % 3, 40., 28, 44, True, 48))
    if e < 4.6:
        o.append(ring('wall', 'e', [0, 12 + 6 * fo(e), 0], 14 + (RAD - 12) * fo(e + .1, 1.25), 13 + 19 * fo(e, 1.1), 0. if e < .9 else min(.95, .16 + .23 * (e - .9)), (int(e * 1.5) + 2) % 3, 74., 32, 44, True, 48))
    T, m = np.array([tip[0] * .75, 0, tip[2] * .72]), 22
    if e < 10.5:                                 # three torn ribbons unwind out of the crack and open like a flower
        for j in range(3):
            top, lo = fo(e + .12, 1.5), C1((e - 2.0) / 7.2) ** 1.25
            s = np.linspace(lo, 1, m + 1) * top
            R, an = (5 + 34 * s ** 1.7) * (1 + .55 * fo(e, 4.5)), j * 2.094 + s * 7.6 + e * .40
            P = np.stack([T[0] * (1 - .6 * s) + np.cos(an) * R, 1 + 128 * s ** 1.12, T[2] * (1 - .6 * s) + np.sin(an) * R], 1)
            Hh = np.interp(np.linspace(0, 1, m + 1), [0, .12, .6, 1], [4, 15, 12, 1.2]) * (1 - .35 * C1(e / 10))
            o.append(strip(f'flower{j}', P, Hh, rtex((int(t / 2) + j) % 4, float(np.round(C1((e - 3.4) / 7) * .9, 1))), 4.7))
    if e < 2.6:
        n = 12
        a = np.arange(n) / n * 2 * np.pi + .2
        k, L = np.ceil((1 - e / 2.6) * 4) / 4, np.where(np.arange(n) % 2, 44, 76) * (.5 + .5 * min(1, e / .8))
        d = np.stack([np.cos(a), 0 * a + .02, np.sin(a)], 1)
        x0 = L * min(.8, e / 2.8) + (18 if fp else 0)
        for b in range(4):
            o.append(bars(f'ray{b}', range(n), [0, 14, 0] + d * (x0 + (L - x0) * b / 4)[:, None], [0, 14, 0] + d * (x0 + (L - x0) * (b + 1) / 4 + .2)[:, None],
                          max(.5, (5 - 1.25 * b) * k), 0 if b < 2 or e < 1 else 1))
        if e < 1.3 and not fp:
            o.append(Boxes('flash', range(3), [ob] * 3, [[24, 5, 13], [13, 5, 24], [11, 17, 11]], [0, 0, 0]))
    g, n = np.random.default_rng(15), 60
    a, sp, lf = g.uniform(0, 6.283, n), g.uniform(.3, 1.1, n), g.uniform(4, 10, n)
    k = e / lf
    R = 6 + RAD * sp * fo(e, 1.7)
    p = np.stack([np.cos(a) * R, 12 + g.normal(0, 4, n) + g.uniform(0, 4.5, n) * e - .27 * e * e, np.sin(a) * R], 1)
    p[:, 1] = np.maximum(p[:, 1], 1)
    z = g.uniform(1.8, 4.2, n) * (1 - np.floor(k * 3) / 3.6)
    ok = (k < 1) & (np.linalg.norm(p - Y.HEAD, axis=1) > (30 if fp else 0)) & (fp | (np.arange(n) < 42))   # from outside fewer do
    if ok.any():
        o.append(Boxes('bits', np.where(ok)[0], p[ok], z[ok], np.clip(np.floor(k * 4.6), 0, 4)[ok]))
    return o


_s = np.random.default_rng(17)
NS = 22
SA = np.arange(NS) * 2.399 + _s.uniform(-.25, .25, NS)
SR, SH, SB = _s.uniform(26, 74, NS), _s.uniform(44, 120, NS), _s.uniform(0, 2.6, NS)
SL, SZ, SW = _s.uniform(17, 27, NS), _s.uniform(.75, 1.15, NS), _s.uniform(0, 6.283, NS)


def freed(t, tip, fp):
    if not D <= t < 46:
        return []
    ids, P, A, B, W, I, J = [], [], [], [], [], [], []

    def f(i, u):
        k, a = 1 - np.exp(-u / 2.4), SA[i] + .030 * u * (1 if i % 2 else -1)
        R = SR[i] * k * (1 + .010 * u)
        return np.array([tip[0] * .6 * (1 - k) + np.cos(a) * R + np.sin(u * .34 + SW[i]) * 2.6,
                         8 + 22 * k + SH[i] * (1 - (1 - C1(u / 27)) ** 1.7) + 1.6 * np.sin(u * .45 + SW[i]), tip[2] * .7 * (1 - k) + np.sin(a) * R])
    for i in range(NS):
        u = t - D - SB[i]
        if not 0 < u < SL[i]:
            continue
        p, q = f(i, u), f(i, max(0, u - .5))
        d = p - q
        if fp and np.linalg.norm(p - [0, 26, 0]) < 46:
            continue
        s = SZ[i] * min(1, .35 + u / 2.4) * (1 - C1((u - SL[i] + 5) / 5)) * (np.interp(u, [0, 5], [.25, 1]) if fp else 1)
        ids.append(i)
        P.append((p, d * [1, 0, 1] + np.array([np.cos(SA[i]), 0, np.sin(SA[i])]) * .05, max(.12, s), np.interp(u, [0, 3, 7], [-46, -26, -6])))
        if u < 7:
            for j, (bk, w, c) in enumerate(((.5, 2.2, 1), (1.1, 1.6, 2), (1.8, 1.1, 3))):
                a, b = f(i, max(0, u - bk - .6)), f(i, max(0, u - bk))
                if np.linalg.norm(a - b) > .6:
                    A.append(a), B.append(b), W.append(w * (1 - u / 7.5)), I.append(c), J.append(i * 3 + j)
    return souls('souls', ids, P) + ([bars('trails', J, A, B, W, I)] if A else [])


def ash(t, fp):
    if not 20 <= t < 62:
        return []
    r, n = np.random.default_rng(41), 56
    a, R = r.uniform(0, 6.283, n), r.uniform(4, 96, n)
    y = r.uniform(18, 84, n) - (t - 17) * r.uniform(1.0, 2.0, n)
    p = np.stack([np.cos(a) * R + 3 * np.sin(t * .12 + a * 3), y, np.sin(a) * R + 3 * np.cos(t * .1 + a * 2)], 1)
    z, c = r.uniform(.8, 1.7, n) * C1((t - 20) / 3) * C1((62 - t) / 12), r.choice([1, 2, 3, 3, 4, 5], n)
    ok = (y > .8) & (z > (.15 if fp else .5)) & \
         (np.linalg.norm(p - Y.HEAD, axis=1) > (58 if fp else 0))
    return [Boxes('ash', np.where(ok)[0], p[ok], z[ok], c[ok])] if ok.any() else []


_b = np.random.default_rng(8)
NB = 54
BB = np.sort(_b.uniform(36.2, 41.2, NB))
BL = _b.uniform(5, 10, NB)
BV = np.stack([_b.normal(0, .42, NB), _b.uniform(-.25, .5, NB)], 1)
BZ, BD = _b.uniform(.45, 1.25, NB), _b.uniform(9, 21, NB)


def breath(t, mouth, fw, sz=1., sp=1.):
    x = (t - BB) / BL
    ok = (x > 0) & (x < 1)
    if not ok.any():
        return []
    x = np.clip(x, 0, 1)
    fw = np.array([fw[0], 0, fw[2]])
    fw /= np.linalg.norm(fw)
    rt, u = np.array([-fw[2], 0, fw[0]]), x * BL
    p = (mouth + fw * (BD * (1 - np.exp(-u / 3.2)))[:, None] + sp * rt * (BV[:, :1] * u[:, None] + .7 * np.sin(u * .8 + BB * 5)[:, None] * x[:, None])
         + np.stack([0 * u, BV[:, 1] * u - .35 * u * np.exp(-u / 3) + .09 * u ** 1.8, 0 * u], 1))
    z = sz * BZ * np.interp(x, [0, .3, .6, 1], [.7, 1.3, 1.1, .15])
    return [Boxes('breath', np.where(ok)[0], p[ok], z[ok], np.clip((x * 4.9).astype(int), 0, 4)[ok])]


def little(t, ob, h, fp):
    """It slips out of the orb, floats up to her face, they look at each other, it goes home."""
    if not 42.2 <= t < 54.2:
        return []
    K = [42.2, 43.4, 45.2, 47, 49.2, 51.2, 52.8, 54.2]
    o = lambda *a: np.array(a, float)
    V = ([ob, ob + o(3, 11, -3), h + o(20, 11, -16), h + o(9, 3, -22), h + o(3.5, 0., -19.5), h + o(6, 2.5, -20), ob + o(1, 13, -6), ob] if not fp else
         [ob, ob + o(1, 8, -6), h + o(12, 2, -34), h + o(3, 2.5, -27), h + o(-3.5, .5, -20), h + o(0, 1.5, -21), ob + o(0, 9, -8), ob])
    F = pchip(K, V)
    p = F(t) + o(0, .9 * np.sin(t * 1.7), 0) * C1((t - 43) / 2) * C1((53 - t) / 1.5)
    hd = h - p if 45.6 < t < 51.4 else F(min(54.2, t + .4)) - F(t - .1) + 1e-3
    tl = 9 * np.sin((t - 47) * 1.9) * C1(t - 47) * C1(50.5 - t)
    return souls('little', [0], [(p, hd, (.56 if not fp else .74) * C1((t - 42.2) / 1.4) * (1 - .75 * C1((t - 53) / 1.2)), tl)])


def world(t, fp=False):
    c, kd, tip = min(t, 65.9), 'eclipse' if t < 15 else 'normal', FPT if fp else TIP
    ob = Y.orb_fp(kd, 'exhale', c) if fp else Y.orb(kd, 'exhale', c)
    o = ground(t, tip) + bite(t, tip) + inflow(t, ob, tip, fp) + stones(t, tip, fp) + blast(t, ob, tip, fp) + freed(t, tip, fp) + ash(t, fp)
    if fp:
        o += breath(t, Y.HEAD + [0, -7.5, -15], np.array([0, 0, -1.]), .62, 1.9) + little(t, ob, Y.HEAD, True)
    else:
        W = Y.at(kd, 'exhale', c)
        hR, hT = W['head']
        o += veins(t, W) + breath(t, hR @ np.array([0, 25.6, -4.6]) + hT, hR @ np.array([0, 0, -1.])) + little(t, ob, hR @ np.array([0, 28., 0]) + hT, False)
    if 54.2 <= t < 61:
        o += shards('spark', ob, np.array([0, -1., 0]), t - 54.2, n=10, life=6., speed=3.2, size=1. if fp else 1.5)
    return o
