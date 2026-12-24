"""Slashes, the dash's cut line and the shadow copies: panels on the real blade path (from slash.py, vfx.py)."""
import functools

import numpy as np

import body as Y
from bbcommon import cube_corners
from core import PAL, Panels, noise, ss

FACES = [("north", [2, 3, 1, 0], (0, 0, -1)), ("south", [7, 6, 4, 5], (0, 0, 1)), ("west", [3, 7, 0, 4], (-1, 0, 0)),
         ("east", [6, 2, 5, 1], (1, 0, 0)), ("down", [4, 5, 0, 1], (0, -1, 0)), ("up", [3, 2, 7, 6], (0, 1, 0))]
CFG = {'hit1': dict(t0=3.6, t1=8.7, slant=48, w=21, life=4.6, peak=.60, lift=1.2, rk=1.24),
       'hit2': dict(t0=3.3, t1=7.6, slant=56, w=25, life=5.0, peak=.62, lift=2., rk=1.06),
       'eclipse': dict(t0=43.7, t1=49.6, slant=44, w=30, life=5.4, peak=.52, lift=2., rk=1.16)}
STEP, LEAD = 12., .55


def slash(clip, form):
    """fn(t) for one cut, and the ticks it is there."""
    c, kind = CFG[clip], Y.KIND[form]
    T = np.linspace(c['t0'], c['t1'], 240)
    o = np.array([r @ np.array([3., 50. if form == 'n' else 55., 1.]) + q for r, q in (Y.at(kind, clip, float(t))['scythe'] for t in T)])
    th = np.degrees(np.unwrap(np.arctan2(o[:, 0], -o[:, 2])))
    r = np.hypot(o[:, 0], o[:, 2])
    sg = np.sign(th[-1] - th[0])
    th = np.maximum.accumulate(th * sg) + np.arange(240) * 1e-6
    y = o[:, 1] + c['lift']
    W = c['w'] * (1. if form == 'n' else 1.3)
    n = int(round((th[-1] - th[0]) / STEP))
    e = np.linspace(th[0], th[-1], n + 1)
    k = np.ones(25) / 25
    sm = lambda v: np.convolve(np.pad(v, 12, mode='edge'), k, 'valid')
    r, y = sm(r) * c['rk'], sm(y)
    re, ye = np.interp(e, th, r), np.interp(e, th, y)
    a = np.radians(e * sg)
    pt = np.stack([re * np.sin(a), ye, -re * np.cos(a)], 1)
    q = []
    for i in range(n):
        A, B = pt[i], pt[i + 1]
        tg = B - A
        L = np.linalg.norm(tg)
        tg /= L
        mid = np.radians((e[i] + e[i + 1]) / 2 * sg)
        s = np.radians(c['slant'])
        ac = np.array([np.sin(mid), 0, -np.cos(mid)]) * np.cos(s) + np.array([0, 1., 0]) * np.sin(s)
        ac -= tg * (ac @ tg)
        ac /= np.linalg.norm(ac)
        L *= (1 + W / 2 * np.cos(s) / ((re[i] + re[i + 1]) / 2)) * 1.03
        m, x, u = (A + B) / 2, tg * L / 2, ac * W / 2
        q.append([m - x + u, m + x + u, m - x - u, m + x - u])
    px = int(round(np.linalg.norm(np.diff(pt, axis=0), axis=1).mean()))
    H, w = int(round(W)), px * n
    u = (np.arange(w) + .5) / w
    tp = np.interp(th[0] + u * (th[-1] - th[0]), th, T)
    end = c['t1'] + c['life']
    U, V = np.meshgrid(np.arange(w), np.arange(H))
    sd = 11 if clip == 'hit1' else 23
    env = .12 + .88 * np.where(u < c['peak'], ss(-.05, c['peak'], u) ** .8, 1 - .82 * ss(c['peak'], 1.02, u))
    rag = noise(U / 5., 0 * V + 3., sd) * .34 + noise(U / 13., 0 * V + 9., sd + 1) * .3 - .3
    st, st2 = noise(U / 9., V / 1.25, sd + 2), noise(U / 16., V / 1.05 + 40, sd + 3)
    gr = noise(U / 2.3, V / 2.1, sd + 4) * .6 + noise(U / 6., V / 4., sd + 5) * .4
    wob = 1.6 * (noise(U / 14., 0 * V + 5., sd + 6) - .5)
    pal = np.array(PAL[form], float)
    uv = [(i * px, 0, px, H) for i in range(n)]

    def paint(t):
        a = np.broadcast_to(t - tp + LEAD, (H, w))
        f = np.clip(a / c['life'], 0, 1)
        tk = H * .80 * env * ss(-.02, .55, a) * (1 - .45 * f) * (1 + rag)
        d = (V + .5 - (H * .05 + H * .16 * (1 - env) * .6 + wob)) / np.maximum(tk, .01)
        on = (a > 0) & (d >= 0) & (d < 1)
        z = d + (st - .5) * .34
        i = np.where(on, 3, -1)
        i = np.where(on & (z < .70), 2, i)
        i = np.where(on & (z < .36), 1, i)
        i = np.where(on & (st2 > .74) & (d > .2), 5, i)
        i = np.where(on & (st2 < .2) & (d > .42), 4, i)
        hot = np.where(a < 1.5, .20, 0) * env + np.where(a < .45, .35, 0) + 1.4 / np.maximum(tk, 1) * (a < 2.4)
        i = np.where(on & (d < hot), 0, i)
        i = np.where((a > .25) & (d >= 1) & (d < 1.55) & (st > .72) & (f < .75), np.where(st2 > .5, 3, 2), i)
        i = np.where((a > .4) & (d >= 1.05) & (V < H - 1) & (gr > .80) & (f < .9) & (env > .45) & (i < 0), np.where(st > .5, 2, 3), i)
        i = np.where(gr + .10 * (d < .25) < ss(.34, 1.0, f) * 1.02, -1, i)
        i = np.where((i == 0) & (f > .45), 1, i)
        i = np.where((i >= 1) & (i < 4) & (f > .62), i + 1, i)
        return np.dstack([pal[np.clip(i, 0, 5)], np.where(i >= 0, 255, 0)]).astype(np.uint8)

    def fn(t):
        k = np.floor((t - c['t0'] + .25) / .5)
        return [Panels('cut', q, uv, paint(c['t0'] + k * .5))] if k >= 1 and c['t0'] + k * .5 < end else []
    return fn, float(np.floor(c['t0'])), float(np.ceil(end))


# ---------------------------------------------------------------- the dash

GP = {'n': [(255, 214, 206), (255, 44, 56), (150, 4, 22), (84, 0, 16), (46, 0, 12)],
      'e': [(246, 214, 236), (204, 22, 74), (92, 18, 112), (52, 6, 58), (26, 0, 28)]}
DIRS = {'veil': (0, -1), 'veil_back': (0, 1), 'veil_left': (-1, 0), 'veil_right': (1, 0)}
BLOCKS = {'n': 7, 'e': 10}


def ghost_tex(form, k):
    I = np.arange
    n = np.kron(noise(*np.meshgrid(I(32) / 1.3, I(32) / 1.3), 71), np.ones((2, 2))) * .55 + noise(*np.meshgrid(I(64) / 9., I(64) / 9.), 72) * .45
    n = (np.argsort(np.argsort(n.ravel())) / 4095.).reshape(64, 64)
    g = noise(*np.meshgrid(I(64) / 2.1, I(64) / 2.1), 73)
    pal, a, o = np.array(GP[form], float), k * .5, []
    thr = ss(2., 9.5, a) * 1.04
    for part in range(2):
        i = np.where(g > .70, 3, 4) if part == 0 else np.where(g > .62, 3, 2)
        if a < 1:
            i = np.where(g > .6, 1, 2)
        i = np.where(n < thr + .12 * ss(2., 3.5, a), 1, i)
        i = np.where(n < thr + .03 * ss(3., 4.5, a), 0, i)
        o.append(np.dstack([pal[i], np.where(n >= thr, 255, 0)]))
    return np.vstack(o).astype(np.uint8)


@functools.lru_cache(None)
def ghost_tool(form):
    """The scythe of a shadow copy in coarse blocks, drawn as cut-out layers: every face that lies on the same plane is one
    panel with holes (it shows from both sides). -> corners in the scythe's own space, uv, texture mask, noise places"""
    z, k = 2.4, 2
    V = np.unique(np.floor(np.array([(np.array(e['from']) + e['to']) / 2 for e in Y.scythe(Y.KIND[form])]) / z).astype(int), axis=0)
    lo = V.min(0)
    G = np.zeros(V.max(0) - lo + 1, bool)
    G[tuple((V - lo).T)] = True
    rng, q, cut = np.random.default_rng(5), [], []
    for ax in range(3):
        g = np.moveaxis(G, ax, 0)
        g = np.concatenate([np.zeros_like(g[:1]), g, np.zeros_like(g[:1])])
        u, v = [i for i in range(3) if i != ax]
        for i in range(len(g) - 1):
            m = g[i] != g[i + 1]
            if not m.any():
                continue
            r, c = np.where(m.any(1))[0], np.where(m.any(0))[0]
            m = m[r[0]:r[-1] + 1, c[0]:c[-1] + 1]
            p = lambda a, b: [{ax: lo[ax] + i, u: lo[u] + a, v: lo[v] + b}[j] * z for j in range(3)]
            # rows of the picture run along v downwards, columns along u
            q.append([p(r[0], c[-1] + 1), p(r[-1] + 1, c[-1] + 1), p(r[0], c[0]), p(r[-1] + 1, c[0])])
            cut.append(np.kron(m.T[::-1], np.ones((k, k), bool)))
    order = sorted(range(len(cut)), key=lambda j: -cut[j].shape[0])
    W, x, y, h, uv = 128, 0, 0, 0, [None] * len(cut)
    for j in order:
        a, b = cut[j].shape
        if x + b > W:
            x, y, h = 0, y + h, 0
        uv[j] = (x, y, b, a)
        x, h = x + b, max(h, a)
    mask, src = np.zeros((y + h, W), bool), np.zeros((y + h, W, 2), int)
    for (x, y, b, a), m in zip(uv, cut):
        mask[y:y + a, x:x + b] = m
        o = rng.integers(0, 64, 2)
        src[y:y + a, x:x + b] = np.stack(np.meshgrid((np.arange(a) + o[0]) % 64, (np.arange(b) + o[1]) % 64, indexing='ij'), -1)
    return np.array(q, float), uv, mask, src


@functools.lru_cache(None)
def ghost_pics(form):
    _, _, mask, src = ghost_tool(form)
    body, tool = [], []
    for k in range(20):
        im = ghost_tex(form, k)
        body.append(im[:64])
        t = im[64:][src[..., 0], src[..., 1]].copy()
        t[~mask] = 0
        tool.append(t)
    return body, tool


def ghost(form, clip, t):
    """A frozen copy of her pose: body boxes and the scythe's cut-out layers."""
    kind = Y.KIND[form]
    ps = Y.at(kind, clip, t)
    B = {'head': 'head', 'hair back': 'head', 'body': 'body', 'right arm': 'rightArm', 'left arm': 'leftArm', 'right leg': 'rightLeg', 'left leg': 'leftLeg'}
    rng = np.random.default_rng(5)
    b0 = cube_corners({'from': [0, 0, 0], 'to': [1, 1, 1], 'origin': [0, 0, 0]})[0]
    q, uv = [], []
    for e in Y.model(kind).cubes:
        if e['name'] not in B:
            continue
        R, T = ps[B[e['name']]]
        a, b = np.array(e['from'], float), np.array(e['to'], float)
        C, d = (a + b0 * (b - a)) @ R.T + T, b - a
        for f, i, _ in FACES:
            w, h = (d[0], d[1]) if f in ('north', 'south') else (d[2], d[1]) if f in ('east', 'west') else (d[0], d[2])
            x, y = rng.integers(0, 64 - 13, 2)
            q.append(C[i])
            uv.append((x, y, w, h))
    Q, U, _, _ = ghost_tool(form)
    R, T = ps['scythe']
    Q = Q @ R.T + T
    body, tool = ghost_pics(form)

    def fn(t):
        k = int(t / .5)
        return [Panels('ghost', q, uv, body[k]), Panels('tool', Q, U, tool[k])] if k < 20 else []
    return fn, 0., 10.


def dash_at(t, blocks):
    return blocks * 16 * np.clip(t / 4, 0, 1) + (9. * (1 - np.exp(-(t - 4) / 1.6)) if t > 4 else 0)


def ribbon(T, pt, across, W, life, form, seed, amp=1.):
    """A cut along any path. T: the tick at each point. -> corners, uv, painter(t), distance of each panel"""
    L = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(pt, axis=0), axis=1))])
    n = max(4, int(L[-1] / 9))
    e = np.linspace(0, L[-1], n + 1)
    pe = np.stack([np.interp(e, L, pt[:, i]) for i in range(3)], 1)
    px, H = 9, int(W)
    w = n * px
    u = (np.arange(w) + .5) / w
    tp = np.interp(u * L[-1], L, T)
    ac = np.array(across, float)
    ac = ac / np.linalg.norm(ac) * W / 2
    q = [[pe[i] + ac, pe[i + 1] + ac, pe[i] - ac, pe[i + 1] - ac] for i in range(n)]
    U, V = np.meshgrid(np.arange(w), np.arange(H))
    env = np.sin(np.pi * np.clip(u, .03, .97)) ** .45
    rag = noise(U / 5., 0 * V + 3., seed) * .5 - .25
    st, s2 = noise(U / 11., V / 1.2, seed + 2), noise(U / 17., V / 1.05 + 40, seed + 3)
    gr = noise(U / 2.6, V / 2.1, seed + 4) * .6 + noise(U / 7., V / 4., seed + 5) * .4
    pal = np.array(PAL[form], float)

    def paint(t):
        a = np.broadcast_to(t - tp, (H, w))
        f = np.clip(a / life, 0, 1)
        th = H * .42 * env * ss(-.1, .4, a) * (1 - .5 * f) * (1 + rag) * amp
        d = np.abs(V + .5 - H / 2) / np.maximum(th, .01)
        on = (a > 0) & (d < 1)
        z = d + (st - .5) * .5
        i = np.where(on, 3, -1)
        i = np.where(on & (z < .72), 2, i)
        i = np.where(on & (z < .42), 1, i)
        i = np.where(on & (d < np.where(a < 1.4, .26, .0) + .6 / np.maximum(th, 1) * (a < 2)), 0, i)
        i = np.where(on & (s2 > .74) & (d > .3), 5, i)
        i = np.where((a > .3) & (d >= 1) & (d < 1.5) & (st > .76) & (f < .7), 2, i)
        i = np.where(gr < ss(.3, 1., f) * 1.02, -1, i)
        i = np.where((i >= 1) & (i < 4) & (f > .6), i + 1, i)
        return np.dstack([pal[np.clip(i, 0, 5)], np.where(i >= 0, 255, 0)]).astype(np.uint8)
    return np.array(q), [(i * px, 0, px, H) for i in range(n)], paint, pe


def dash_line(form, clip):
    """The cut her blade leaves along a whole dash. Panels carry their distance, so a shorter dash shows fewer."""
    kind, bl = Y.KIND[form], BLOCKS[form]
    D = np.array([DIRS[clip][0], 0, DIRS[clip][1]], float)
    T = np.linspace(.3, 5.2, 80)
    pt = np.array([r @ np.array([4., 46, 1.]) + q + D * dash_at(t, bl) for t, (r, q) in ((t, Y.at(kind, clip, float(t))['scythe']) for t in T)])
    q, uv, paint, pe = ribbon(T, pt, np.array([0, .75, 0]) + np.cross([0, 1., 0], D) * .6, 10 if form == 'n' else 24, 5.5, form, 31)
    far = [max(0., float((pe[i] @ D))) for i in range(len(q))]

    def fn(t):
        return [Panels('cut', q, uv, paint(t))] if .3 < t < 11 else []
    return fn, 0., 11., far


def exhale_cut():
    """Exhale's swing down: a cut along the whole blade."""
    T = np.linspace(1.5, 4.25, 90)
    W = [Y.at('eclipse', 'exhale', float(t))['scythe'] for t in T]
    P, O = np.array([r @ [3., 53., 1.] + q for r, q in W]), np.array([r @ [6.2, 15., 1.] + q for r, q in W])
    q, uv, paint, pe = ribbon(T, P, np.array([0, 1., 0]), 30, 5.2, 'e', 37, 1.15)
    ln = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(P, axis=0), axis=1))])
    e = np.linspace(0, ln[-1], len(q) + 1)
    ac = pe - np.stack([np.interp(e, ln, O[:, i]) for i in range(3)], 1)
    ac *= 15 / np.linalg.norm(ac, axis=1)[:, None]
    o = []
    for i in range(len(q)):                        # a fan: every panel as wide as its wide end, so no wedge of sky shows between two
        a = (ac[i] + ac[i + 1]) / 2
        m, d = (pe[i] + pe[i + 1]) / 2, pe[i + 1] - pe[i]
        w = max(np.linalg.norm(d + s * (ac[i + 1] - ac[i])) for s in (1, 0, -1)) * 1.03
        x = (d - a * (d @ a) / (a @ a))
        x *= w / 2 / np.linalg.norm(x)
        o.append([m - x + a, m + x + a, m - x - a, m + x - a])
    q = o
    return (lambda t: [Panels('cut', q, uv, paint(t + 1.5))] if .1 < t < 8.1 else []), 0., 9.
