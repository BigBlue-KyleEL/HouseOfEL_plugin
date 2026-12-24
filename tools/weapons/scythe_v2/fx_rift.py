"""Twin Rifts (from riftfx.py, film8.py): a seam cut into the air, wrenched open, joined to its twin."""
import functools

import numpy as np

from core import PAL, Boxes, bars, cube, euler, frame, noise
from rig import Rig, cell, num, solid

W, HH, HW, HT = 50, 62, 13., 24.
XX, YY = np.meshgrid(np.arange(W) - W / 2 + .5, HH / 2 - np.arange(HH) - .5)
M = np.array([[-1., 0, 0], [0, 1, 0], [0, 0, -1]])       # the rift looks along -z
Z = {0: 3.2, 1: 2.5, 2: 1.7, 3: .9, 4: 0., 5: 3.8}
C1 = lambda x: float(np.clip(x, 0, 1))


@functools.lru_cache(None)
def field(v):
    y = YY[:, 0]
    k, o = np.abs(y) / HT, []
    for sd in (61, 62):
        big, sm = noise(y / 6.5 + 30, 0 * y + 3, sd) - .5, noise(y / 1.9 + 30, 0 * y + v * 2.3, sd + 5) - .5
        w = HW * (1 - np.clip(k, 0, 1) ** 1.35) ** .95 * (1 + .75 * big + .42 * sm) + .35 * (k < 1.18)
        o.append(np.where(k < 1.25, np.maximum(w, .01), .01))
    x = XX - (2.2 * (noise(y / 8. + 11, 0 * y + 1, 67) - .5) * np.clip(1.2 - k, 0, 1))[:, None]
    return np.where(x < 0, -x / o[0][:, None], x / o[1][:, None]), x


@functools.lru_cache(None)
def layer(form, k, v, hot, look):
    s, x = field(v)
    n, n2, i = noise(XX / 2.3 + 40, YY / 2.3 + 40 + v, 71), noise(XX / 5. + 40, YY / 5. + 40, 72), np.full((HH, W), -1)
    px, ky = np.minimum(np.abs(x) * (1 / np.maximum(s, .02) - 1), 9), np.abs(YY) / HT
    tip = np.interp(ky, [0, .9, 1.02, 1.2], [9, 9, 1.5, .35])
    if k == 0:
        i = np.where((px > -1.6) & (px < 2.6), 1, i)
        i = np.where((px > -2.6) & (px <= -.9) & (n > .42), 2, i)
        i = np.where((px >= 0) & (px < 1.5 + hot), 0, i)
        i = np.where((px >= 1.5 + hot) & (px < 3.2) & (n > .35), 2, i)
    elif k < 4:
        c, q = ((2, 3), (3, 4), (4, 4))[k - 1], px - (0, 2.4, 4.6, 6.8)[k] - 1.6 * (n2 - .5)
        i = np.where((q > 0) & (q < 2.6), np.where(n > .52, c[0], c[1]), i)
        i = np.where((q > 0) & (q < .8) & (n > .62), max(1, c[0] - 1), i)
    elif k == 4:
        r, th = np.hypot(XX, YY / 1.9), np.arctan2(YY / 1.9, XX)
        sw = np.sin(th * 2 + r * .75 - v * np.pi / 2)
        i = np.where(px > .4, 4, i)
        i = np.where((px > 1) & (sw > .80) & (n > .45), 3, i)
        i = np.where((px > 1) & (sw > .95) & (n > .4), 5, i)
        i = np.where((px > 2) & (n > .95), 2, i)
        if look:
            i = np.where((r < 2.4 + hot) & (px > 1), np.where(r < 1.2 + hot * .6, 0, 1), i)
            i = np.where((r >= 2.4 + hot) & (r < 3.6 + hot) & (px > 1), 2, i)
    else:
        i = np.where((px < -1.8) & (px > -7.5) & (n > .80 + .02 * np.abs(px)), np.where(n > .88, 1, 2), i)
    if k in (0, 5):
        i = np.where((ky > .9) & ((np.abs(x) > tip) | (ky > 1.2)), -1, i)
    if k in (1, 2, 3):
        i = np.where(ky > .97, -1, i)
    p = np.array(PAL[form], float)
    if k == 4:
        p = p * np.array([[1.], [1.], [.9], [.55], [.22], [.8]])
    return np.dstack([p[np.clip(i, 0, 5)], np.where(i >= 0, 255, 0)]).astype(np.uint8)


def tear(form):
    """The rift itself, there from the moment it is wrenched open. phase 0 waits for its twin, 1 / 2 / 3 joined (every
    change makes it flare: someone passed), 9 shuts."""
    r = Rig(f'v2_rift_{form}', (6, 6))
    e = 'math.exp(0 - v.u)'
    r.pre += ['v.j = v.ph > 0 && v.ph < 9 ? 1 : 0;', 'v.tl = v.j > 0 && v.tl < 0 ? q.life_time : v.tl;', 'v.e = (q.life_time - v.tl) * 20;',
              'v.hot = v.j > 0 && v.u < 3.5 ? 1 : 0;', 'v.sh = v.ph == 9 ? math.min(v.u / 4, 1) : 0;',
              'v.w = v.tl < 0 ? 0.62 * (1 - math.exp(0 - v.t / 0.8) * math.cos(v.t * 85.94)) : 0.62 + 0.46 * (1 - math.exp(0 - v.e) * math.cos(v.e * 74.48));',
              'v.w = math.max(v.w * (1 - math.pow(v.sh, 1.5)), 0.03);', 'v.z = math.min(1, v.w * 1.4);', 'v.y = 1 - 0.12 * v.sh;',
              'v.v = math.mod(math.floor(v.t / 3), 4);']
    r.init += ['v.tl = -1;']
    on = 'v.sh < 1'
    for k in range(6):
        if k == 0:
            fr, pick = [layer(form, 0, v, h, 0) for h in (0, 1) for v in range(4)], 'v.v + 4 * v.hot'
        elif k == 4:
            fr, pick = [layer(form, 4, v, h, lk) for h, lk in ((0, 0), (0, 1), (1, 1)) for v in range(4)], 'v.v + 4 * (v.j + v.hot)'
        else:
            fr, pick = [layer(form, k, v, 0, 0) for v in range(4)], 'v.v' if k < 5 else 'math.mod(v.v + 1, 4)'
        r.part(f'l{k}', fr, pick=pick, show=on)
        for sg in ((1, -1) if k != 4 else (1,)):
            wx = 'v.w' if k != 5 else 'v.w * 1.06'
            r.bone(f'l{k}', 'a' if sg > 0 else 'b', pos=[0, 0, f'{num(-Z[k] * sg)} * v.z'], scale=[wx, 'v.y', 1],
                   cubes=[cube((0, 0, 0), (W, HH, 0), {'north': (0, 0, W, HH)})])
    rr = np.random.default_rng(4)
    n = 9
    r.part('splint', [solid(6, range(6), PAL[form])], show=on)
    A, R, zz, L = np.arange(n) / n * 2 * np.pi + rr.uniform(-.3, .3, n), rr.uniform(1.18, 1.5, n), rr.uniform(-7, 7, n), rr.uniform(2.6, 5.8, n)
    for j in range(n):                             # splinters of space hanging round the edge
        a, q = f'({num(np.degrees(A[j]), 1)} + v.t * 1.146)', f'({num(R[j])} + 0.05 * math.sin(v.t * 6.875 + {num(114.6 * j, 1)}))'
        F = frame(M @ np.array([np.cos(A[j] + .5), np.sin(A[j] + .5) * 1.6, .3 * np.sin(j)]))
        r.bone('splint', f's{j}', pos=[f'-(math.cos({a}) * {num(HW * 1.25)} * {q} * math.max(0.35, v.w))', f'math.sin({a}) * {num(HT * .88)} * {q} * v.y', f'{num(-zz[j])} * v.z'],
               rot=euler(F))
        r.bone('splint', f't{j}', f's{j}', turn=[0, f'v.t * 2.5 + {50 * j}', 0], scale='1' if j < 6 else 'v.j',
               cubes=[cube((0, y * L[j], 0), (w, L[j] * .34, w), {f: cell(i, 6) for f in ('north', 'south', 'east', 'west', *(('up',) if y > .5 else ('down',) if y < -.3 else ()))})
                      for y, w, i in ((-.38, 1., 3), (0, 1.9, 4), (.36, 1.3, 4), (.62, .7, 1))])
    n, T = 22, 12                                  # pixels drawn in, round and round
    b, a0, zz = rr.integers(0, T, n), rr.uniform(0, 6.283, n), rr.uniform(-1, 1, n) * 13
    fr = []
    for f in range(T):
        p = [((f + .5 + q) % T) / T for q in range(T)]
        fr.append(solid(T, [3 if x < .25 else 2 if x < .6 else 1 for x in p], PAL[form]))
    r.part('in', fr, pick=f'math.mod(math.floor(v.t), {T})', show=on)
    r.pre += [f'v.i{q} = math.mod(v.t + {q}, {T}) / {T};' for q in range(T)] + [f'v.r{q} = math.pow(1 - v.i{q}, 1.2);' for q in range(T)]
    for j in range(n):
        q = int(b[j])
        a = f'({num(np.degrees(a0[j]), 1)} + v.i{q} * 97.4)'
        c = cell(q, T)
        r.bone('in', f'p{j}', pos=[f'-(math.cos({a}) * 24 * v.r{q} * math.max(0.4, v.w))', f'math.sin({a}) * 27 * v.r{q}', f'{num(-zz[j], 1)} * v.r{q}'],
               scale=('' if j < 10 else 'v.j * ') + f'(v.i{q} < 0.25 ? 1 : (v.i{q} < 0.7 ? 0.8 : 0.53))',
               cubes=[cube((0, 0, 0), (1.9, 1.9, 0), {'south': c}), cube((0, 0, 0), (0, 1.9, 1.9), {'west': c}), cube((0, 0, 0), (1.9, 0, 1.9), {'up': c})])
    return r


# ---------------------------------------------------------------- baked: the cut, the puffs, the streak

def seam(a, up, wide):
    y = np.linspace(HT * 1.12, -HT * 1.12, 12) * (-1 if up else 1)
    x = np.random.default_rng(7).uniform(-1.3, 1.3, 12)
    x[[0, -1]] = 0
    n = max(1, int(np.ceil(a * 11)))
    P, w = np.stack([x, y, 0 * x], 1) @ M.T, np.interp(np.arange(11), [0, 3, 8, 10], [.8, 1.7, 1.7, .8]) * wide
    f, o = M[:, 0], []
    for j, (s, k) in enumerate(((0, 1.), (.8, .8), (-.8, .8))):
        d = f * (w[:n, None] * s)
        o.append(bars(f'seam{j}', range(n), P[:n] + d, P[1:n + 1] + d, w[:n] * k, j))
    return o, P[n]


def puff(part, a, c=(0, 0, 0), n=26, life=8., sp=1., seed=3, ell=(HW, HT), floor=-22.):
    if not 0 <= a < life:
        return []
    r = np.random.default_rng(seed)
    g, lf = r.uniform(0, 6.283, n), r.uniform(.45, 1, n) * life
    k = a / lf
    R = 1 + sp * r.uniform(.35, 1.1, n) * (1 - np.exp(-a / 2.))
    p = np.stack([np.cos(g) * ell[0] * R, np.sin(g) * ell[1] * (1 + (R - 1) * .55), r.normal(0, 5, n) * (1 - np.exp(-a / 2.5))], 1) @ M.T + c
    p[:, 1] = np.maximum(p[:, 1] - .05 * a * a, floor)
    z, ok = r.uniform(1.4, 2.8, n) * (1 - np.floor(k * 3) / 3.6), k < 1
    return [Boxes(part, np.where(ok)[0], p[ok], z[ok], np.clip(np.floor(k * 4.6), 0, 4)[ok])] if ok.any() else []


def opening(up):
    """Tick 2.4 of the skill = 0 here. The tear itself (its own entity) comes at tick 6."""
    def fn(t):
        x, o = t + 2.4, []
        if x < 6.4:
            s, tip = seam(C1((x - 2.4) / 1.8), up, 1. + .5 * max(0, x - 5))
            o += s
            if x < 6:
                o += puff('puff', x - 2.4, tip, n=12, life=5., ell=(3, 3), sp=2.4, seed=5)
        return o + puff('puff2', x - 6., n=30, life=9., sp=1.3, seed=8)
    return fn, 0, 13


def shutting(t):
    o = seam(1., False, 1.1 - .5 * t)[0] if t < 2 else []
    return o + puff('puff', t, n=34, life=9., sp=1.7, seed=11)


LINK = 160.


def streak(t, T=3.2):
    """A crackle of torn light from the new rift (0) to the first one (LINK ahead; the entity is stretched to fit)."""
    if not 0 <= t < T + 3:
        return []
    n, r = 20, np.random.default_rng(int(t) + 20)
    s = np.linspace(0, 1, n + 1)
    env = np.sin(np.pi * s)
    P = np.outer(s, [0, 0, -LINK]) + np.array([0, 1., 0]) * (env * LINK * .07)[:, None] + r.normal(0, 3.2, (n + 1, 3)) * env[:, None]
    head, tail = min(1, t / T), C1((t - 3.6) / 2.6)
    m = np.where((s[1:] <= head + .02) & (s[:-1] >= tail))[0]
    if not len(m):
        return []
    g = np.clip((head - s[1:][m]) / .35, 0, 1)
    return [bars('streak', m + (n * int(t)), P[:-1][m], P[1:][m], np.interp(g, [0, .3, 1], [3.2, 2.6, 1.5]) * np.interp(t, [0, 4, 6.2], [1, 1, .5]),
                 np.where(g < .16, 0, np.where(g < .5, 1, np.where(g < .8, 2, 3))))]
