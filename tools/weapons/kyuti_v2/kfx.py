"""Every effect of KyutiCorgi's Wind Staff V2 as the packs need it (approved by Kyle 2026-12-24). Two kinds:

  SHOTS   play once by themselves or run in a loop as they are. Recorded from the film's own functions, ktape.py.
  rigs    stay on screen: bones moved by formulas (the whirlwind, the storm, the wind round the post).

16 units = 1 block, forward = -z, 0 = where the server puts it. Whatever has curls or hearts, or is aimed, gets the number
(pitch + 90) * 5000 + yaw; level = 450000 + yaw (KyutiNumbers.aim). Palette: teal, mint, white = wind; peach hearts = healing and
nothing else. No bubbles, no music, no neon (handover, section 9)."""
import functools
import math

import numpy as np

import kclips as C
import core as S
import film
import fx as F
import k1, k2, k3, k4, k5, k6, k7, k8, storm as ST  # noqa: E401
import ktape as T
from ktape import FC, Effect
from rig import Rig

O = np.zeros(3)
C1, S1, Rx, Ry, Rz, D = F.C1, F.S1, FC.Rx, FC.Ry, FC.Rz, FC.D
WHEEL, at, pt = F.WHEEL, F.at, F.pt
RAD = 57.29578
r3 = S.r3


def lower(fn, y):
    """A film function that knows a floor at 0, used in the air."""
    def f(s, t):
        fn(s, t)
        s.lift([0, -y, 0])
    return f


@functools.lru_cache(None)
def pose(n):
    return C.solved(n)[0]


def wheel(n, t, q=WHEEL):
    """A point of her staff t ticks into clip n, seen from her feet."""
    W = at(pose(n), min(t, C.ticks(n)))[0]
    return pt(W, q) - W['base'][1] * [1, 0, 1]


def wheelown(n, t):
    R, p = film.fpat(C.solved(n)[1], min(t, C.ticks(n)))[:2]
    return film.fpworld(R, p, WHEEL, (0, 26, 0))


# ---------------------------------------------------------------- 2 Gusts

MUZZLE = np.array([4., 24., -9.6])                              # where the server's gust starts, seen from her feet (KyutiGusts)


def gust(kind, own=False):
    """She sends it: 8 ticks at 24 units. The wind starts at the wheel and has joined the server's line within 4 blocks."""
    c = 'gust_' + 'abc'[kind]
    if own:                                                        # 0 = her eye: it leaves low on her right, never across the crosshair's middle
        a, w = np.array([0, 0, -26.]), np.array([9., -6., -26.])
    else:
        a, w = O, wheel(c, 1.) - MUZZLE

    def f(s, t):
        k2.gustfx(s, a, [0, 0, -1.], t, None, kind, own, w)
        if t > k2.GL:                                              # it met nothing: the curls and the feathers of a hit belong to gust_hit
            for p in [p for p in s.out if not p.startswith('w')]:
                del s.out[p]
        if not own and t < 5:
            F.bits(s, [('curl', w, Rz(-t * 30), (.8 + .5 * t) * C1((5 - t) / 2.5))])
    return f


def gusthit(s, t):
    F.curls(s, [0, 200., 0], t, 5, 5.2, 9, seed=0, size=1., flat=.7)
    F.burst(s, [0, 200., 0], t, 4, 3.4, 14, seed=3, size=.7, up=.8)


# ---------------------------------------------------------------- healing (peach, and see-through: noticed, not looked at)

def healeye(s, t):
    """In the Eye: one soft heart a second."""
    def go():
        e = C1(t / 4) * C1((20 - t) / 8)
        F.bits(s, [('heart', [0, 37 + t * .5, 0], Rz(7 * math.sin(t * .4)), .95 * e)])
        s.ring(0, 0, 6 + 8 * C1(t / 9), 2.4, ('P1', 'P2', 'P3'), keep=C1((18 - t) / 10), wob=.7)
    film.late(s, film.BODY, go)


# ---------------------------------------------------------------- 3 Breeze

NB = 8                                                            # ribbons in four shots of two; one shot every BREEZE ticks while she holds
BREEZE = 7


def breeze(k):
    """Two of the long ribbons that fan out of the wheel, with what they carry. 0 = the wheel."""
    d, e, f, L = np.array([0, 0, -1.]), np.array([1., 0, 0]), np.array([0, 1., 0]), 100.

    def fn(s, t):
        L_ = []
        for j in range(2):
            i, u = (k * 2 + j) * 3 % NB, t - j * BREEZE / 2
            ph = u / 24
            if not 0 < ph < 1:
                continue
            hd = ph * L * 1.35
            tl = max(0, hd - 46 - 10 * (i % 3))
            if hd - tl < 5:
                continue
            z = np.linspace(hd, tl, 11)
            an = i * 2 * np.pi / NB + (i % 2) * .4 + z * .018 + u * .03
            r = z * math.tan(25 * D) * (.62 + .38 * ((i * 5) % NB) / NB) + 1.5
            X = d * z[:, None] + (e * np.cos(an)[:, None] + f * np.sin(an)[:, None]) * r[:, None]
            X[:, 1] = np.maximum(X[:, 1], -30.)
            q = C1((L * 1.35 - hd) / 26)
            F.wind(s, X, e * -np.sin(an)[:, None] + f * np.cos(an)[:, None], 3. + z * .055, seed=i % 3, keep=100 * min(1, q + .05))
            L_.append(('curl', X[0], Rz(-u * 18), (.55 + hd * .007) * (q > .3 and hd > 14 and i % 2 == 0)))
        for i in range(2):
            m, u = k * 2 + i, t - i * BREEZE / 2
            ph = u / 28
            r_, z = F.rnd(5, m), ph * L
            if .06 < ph < 1:
                a = r_.uniform(0, 6.28) + u * .08
                p = d * z + (e * math.cos(a) + f * math.sin(a)) * z * .40 * r_.uniform(.3, 1.)
                L_.append((('down', 'leaf', 'downm', 'petal')[m % 4], p, Ry(u * 16 + m * 40) @ Rx(u * 11 + m * 60), .85 * min(1, 3 * (1 - ph))))
            else:
                L_.append(('leaf', O, O, 0))
        F.bits(s, L_)
    return fn


def slow(s, t):
    """Two small curls drag at a slowed enemy's ankles (18 ticks round)."""
    F.bits(s, [('curl', [math.sin(t * .34907 + i * math.pi) * 6, 3.2, -math.cos(t * .34907 + i * math.pi) * 6], Rz(-t * 20 + i * 90), .42) for i in (0, 1)])


# ---------------------------------------------------------------- 4 Clearing Wind

def cleansed(kind):
    """What clung to a friend is torn off, and turns to feathers. Forward = away from her."""
    return lambda s, t: k4.ail(s, (0, 0, -1e-3), t, 0., kind)


def doused(s, t):
    """A fire goes out: smoke, blown away from her."""
    r, out = F.rnd(1, 6), np.array([0, 0, -1.])
    P = [out * (t * 1.4 * r.uniform(.5, 1.2)) + [r.uniform(-4, 4), 3 + t * 1.3 * r.uniform(.6, 1.2), r.uniform(-4, 4)] for _ in range(5)]
    F.cubes(s, P, [3.2 * 1.4 * C1((18 - t) / 8) * C1((t + 1) / 2)] * 5, ['smoke2', 'smoke', 'smoke2', 'S', 'smoke'], Ry(t * 4))


# ---------------------------------------------------------------- 5 Whirl

def whirlin(s, t):
    """A ring of wind runs in from the edge of the area: everybody sees how far it reaches."""
    e = C1(t / 8) ** 1.5
    if t < 9:
        F.ringwave(s, [0, .2, 0], k5.AREA + (13 - k5.AREA) * e, 9 * C1((t + 1) / 2) * (1 - .3 * e), keep=95 * C1((9 - t) / 2), a0=t * 9, tiles=20, lean=-.2)
    F.curls(s, [0, 3, 0], t, 7, 5.5, 9, seed=2, size=1.1, flat=.5)


def whirlout(s, t):
    F.burst(s, [0, 44, 0], t, 14, 4.2, 26, ('leaf', 'leaf', 'down'), 7, 1.35, 1.2, .035)
    F.curls(s, [0, 8, 0], t, 6, 5., 11, seed=3, size=1.1)


def reach(own):
    """While she stirs, wind runs from the wheel into the whirlwind, 5 blocks ahead."""
    def f(s, t):
        k5.reach(s, t + k5.P0, wheelown('whirl', t) + [0, 0, -6] if own else wheel('whirl', t))
    return f


def ride(s, t):
    """The bit of wind behind an enemy that rides round: forward = the way it goes, the whirlwind on its right."""
    q = np.radians(np.linspace(10, 62, 8))
    r, c = 43., 41.
    X = np.stack([c - r * np.cos(q), 17 + 3 * np.sin(t * .2992 + q * RAD * .05), r * np.sin(q)], 1)
    F.wind(s, X, [0, 1., 0], 5., seed=1, keep=90)


def dizzy(s, t):
    """Three curls run round a dizzy head; 0 = the top of it."""
    F.bits(s, [('curl', [math.sin(t * .4 + j * 2.1) * 7, 5 + math.sin(t * .3 + j), -math.cos(t * .4 + j * 2.1) * 7], Rz(-t * 20), .42 * C1(1 - t / 26) ** .5 * C1(t / 2)) for j in range(3)])


# ---------------------------------------------------------------- a model with moving parts, recorded bone by bone

@functools.lru_cache(None)
def limbs(m):
    """{bone: its cubes round its own pivot}"""
    h, w = m.tex[0].shape[:2]
    out = {}
    for b in T.X.geo_json('x', [T.X.D(m)], w, h)['minecraft:geometry'][0]['bones']:
        pv = b['pivot']
        cs = [{**c, **{k: [r3(c[k][i] - pv[i], 4) for i in range(3)] for k in ('origin', 'pivot') if k in c}} for c in b.get('cubes', [])]
        if cs:
            out[b['name']] = S.Shape(cs, m.tex[0], sum(len(c['uv']) for c in cs), None)
    return out


def model(s, name, m, L, root, size=lambda b: 1.):
    W = m.world(L, root)
    for b, sh in limbs(m).items():
        R, p = W[b]
        k = size(b)
        if k > .01:
            s.rigid(f'{name}_{b}', b, R * k, p + R @ np.asarray(m.bones[b][1], float), sh)


# ---------------------------------------------------------------- 6 Pinwheel Post

def post(s, t):
    """The little one, all 324 ticks of its life. Forward = away from her (it looks back at her)."""
    L, g = k6.postpose(t)
    off, R, k = O, Ry(180), 1.
    if t > k6.PT:
        u = t - k6.PT
        off, R, k = np.array([6 * math.sin(u * .35), 1.5 * u + .10 * u * u, -.06 * u * u]), R @ Rx(-18 * C1(u / 6)), C1((22 - u) / 3.)
    model(s, 'p', F.G('post'), L, (R, np.array([0, g, 0]) + off), lambda b: k)


def postin(s, t):
    F.chunks(s, t, np.array([0, 1., 0]), 9, 3.2, 11, ('soil', 'soil2', 'L2', 'L1'), 1.7, .26, 1.6, 2.5, 5, True, 0.)
    F.curls(s, [0, 4, 0], t - 3, 5, 4., 9, seed=2, size=.8)


def postpulse(s, t):
    e, k = 1 - (1 - C1(t / 9)) ** 2, C1((13 - t) / 4)
    F.ringwave(s, [0, .2, 0], max(5, k6.PR * e), 9 * (1 - .35 * e), keep=100 * k, a0=t * 6, tiles=14)
    film.late(s, film.BODY, lambda: s.ring(0, 0, max(3, k6.PR * e), 3.6, ('P1', 'P2', 'P3'), keep=k, wob=1.))


def postout(s, t):
    F.burst(s, [0, 8, 0], t, 6, 2.6, 16, seed=4, size=.8)
    if t > 16:
        F.burst(s, np.array([6 * math.sin(16 * .35), 1.5 * 16 + .1 * 256, 0]) + [0, 18, 0], t - 16, 8, 3., 18, seed=6, size=.8)


# ---------------------------------------------------------------- 7 Eye of the Storm

def stormin(s, t):
    F.ringwave(s, [0, .3, 0], max(6, 96 * (1 - (1 - C1(t / 9)) ** 2)), 16 * C1((12 - t) / 5), keep=100 * C1((12 - t) / 5), a0=t * 6, tiles=16)


def wings(s, t):
    """The storm folds up into two great wings behind her. They rear back, clap on tick 22 and fall apart."""
    u = t - 22
    o, back = S1((u + 22) / 10), S1((u + 10) / 8)
    clap = S1((u + 1.6) / 3.4) if u > -1.6 else 0
    L, Z = {}, O
    for k, sg in (('r', 1), ('l', -1)):
        L['gw_' + k] = (Ry(sg * (-34 * back * (1 - clap) + 112 * clap - 6 * math.sin(u * .4))) @ Rz(sg * (26 * (1 - o) - 16 * back * (1 - clap) + 22 * clap)), Z)
        for i in range(5):
            L[f'gf_{k}{i}'] = (Rz(sg * ((1 - o) * (-34 - 10 * i) + (6 * math.sin(u * .5 - i * .6)) * (1 - clap) - (i - 2) * 5 * back * (1 - clap) + (i - 2) * 4 * clap)), Z)
    dy = at(pose('eye_throw'), max(0, u + 24))[0]['base'][1][1]
    gone = lambda b: C1((11 - u - 5 * ((sum(map(ord, b)) * .618) % 1)) / 2.) if u > 4 else 1.
    model(s, 'g', k7.G('gwing'), L, (np.eye(3) * (.25 + .75 * o), np.array([0, dy + 4, 6.])), gone)


def wingsown(s, t):
    """In her own view they only brush the two sides of the screen. 0 = her eye."""
    k7.greatfp(s, t - 9)
    s.lift([0, -26, 0])


def clap(s, t):
    F.curls(s, np.array([0, 30, -30.]), t, 7, 9., 8, seed=5, size=1.4, flat=.4)
    F.burst(s, (0, 34, -20), t, 10, 9., 20, seed=8, size=1.4, up=.7, dirn=(0, 0, -.8))


def heap(s, t):
    """They land in one heap."""
    v = t
    if v > 10:
        F.bits(s, [('curl', [math.sin(v * .25 + j * 2.1) * 12, 30 + math.sin(v * .3 + j) * 2, -math.cos(v * .25 + j * 2.1) * 12], Rz(-v * 14), .6 * C1((v - 10) / 8) * C1((60 - v) / 6)) for j in range(3)])
    F.burst(s, [0, 10, 0], v, 20, 8.5, 34, ('down', 'downm', 'down', 'leaf'), 9, 1.5, 1.5, .02)
    F.curls(s, [0, 5, 0], v, 9, 9., 12, seed=3, size=1.5)
    F.chunks(s, v, np.array([0, 1., 0]), 14, 5., 14, ('soil', 'soil2', 'L2', 'L1'), 2.2, .28, 1.5, 10., 8, True, 0.)
    if v < 12:
        F.ringwave(s, [0, .2, 0], max(6, 60 * (1 - (1 - C1(v / 8)) ** 2)), 12 * C1((12 - v) / 6), keep=100 * C1((12 - v) / 5), a0=v * 5, tiles=13)
    f = C1(v / 46)
    F.bits(s, [('downm', [9 * math.sin(v * .16) * (1 - f), 70 - 46 * f, 2 + 4 * math.sin(v * .11) * (1 - f)],
                Rz(70 * math.cos(v * .16) * (1 - f) + 80) @ Ry(v * 3 * (1 - f)), 1.5 * C1((60 - v) / 4))])


# ---------------------------------------------------------------- 1 what she leaves behind while she moves and rests

def wake(s, t):
    """Running: two ribbons peel off the wing tip and the wheel. 20 ticks round, 0 = her feet."""
    A = k1.F_()['b']
    T0 = 120. + t
    b = at(A, T0)[0]['base'][1] * [1, 0, 1]
    ts = T0 - np.linspace(0, 7, 12)
    for sd, (q, w) in enumerate(((np.array([15, 56, 2.]), 2.6), (np.array([-3, 34, -2.]), 2.2))):
        X = np.array([pt(at(A, v)[0], q) for v in ts]) - b
        X[:, 1] += .8 * np.sin((ts - 120) * .94248 + sd + 1)
        F.wind(s, X, [0, 1, .0], w, seed=sd + 1, keep=95)


def idleblow(s, t):
    """She blows on the wheel, and it answers. Begins with tick 42 of idle_blow."""
    c = t + 42
    W = at(pose('idle_blow'), c)[0]
    b = W['base'][1] * [1, 0, 1]
    k = C1((c - 54) / 2) * C1((59 - c) / 2)
    if k > 0:
        m = W['head']
        q, w = m[0] @ np.array([0, 26.5, -5.]) + m[1] - b, pt(W, WHEEL) - b
        F.wind(s, np.array([q + (w - q) * u for u in np.linspace(1, 0, 6)]), [0, 1, 0], 2. * k, seed=3)
    if c >= 59:
        p = wheel('idle_blow', 59)
        F.burst(s, p, c - 59, 7, 2.6, 20, seed=59, size=.55)
        F.curls(s, p, c - 59, 3, 2.6 * 1.6, 10, seed=59, size=.7)


def idletwirl(s, t):
    """The twirl lifts her: a ribbon winds round her. Begins with tick 52 of idle_twirl."""
    W = at(pose('idle_twirl'), min(120, t + 52))[0]
    y, u = W['base'][1][1], C1(t / 8) * C1((48 - t) / 8)
    F.swirl(s, np.array([0, y, 0]), 7, 15, 2, 24, 1.3, t * 17, 3.2 * u, 18, seed=2, keep=85 * u + 10)
    s.ring(0, 0, 12 + 3 * math.sin(t * .6), 2, ('M0', 'M1'), keep=.6 * u)
    p = wheel('idle_twirl', 52)
    F.burst(s, p, t, 5, 2.2, 20, seed=214, size=.55)
    F.curls(s, p, t, 3, 2.2 * 1.6, 10, seed=214, size=.7)


# ---------------------------------------------------------------- 8 the hidden ones

def herd(s, t):
    """The crook draws its lazy circle: wind winds round the wheel. Begins with tick 2 of herd."""
    u, q = C1(t / 8) * C1((50 - t) / 8), wheel('herd', t + 2)
    F.swirl(s, np.array([q[0], 0, q[2]]), 10, 17, q[1] - 4, q[1] + 6, .8, -t * 12, 3. * u, 14, seed=2, keep=85 * u)


def sheepwind(s, t):
    """A thread of wind behind a sheep that walks to her (32 ticks round)."""
    X = [np.array([3 * math.sin(k_ * 1.4 + t * .3927), 5 + 3 * math.sin(t * .19635 + k_), 14 + 8 * k_]) for k_ in range(5)]
    F.wind(s, X, [0, 1., 0], 3.2, seed=0, keep=80)


def shear(s, t):
    F.burst(s, [0, 14, 0], t, 12, 6.5, 30, ('down', 'downm', 'down'), 5, 1.35, 1.2, .035)
    F.curls(s, [0, 14, 0], t, 6, 6., 11, seed=4, size=1.3)


def poke(s, t):
    """A gust tickles the Sniffer's nose; 0 = the ground under it."""
    F.curls(s, [0, 14, 0], t, 6, 4., 12, seed=2, size=1.)
    F.burst(s, [0, 14, 0], t, 5, 3.2, 16, seed=3, size=.9)


def digdirt(s, t):
    F.chunks(s, t, np.array([0, 1., 0]), 5, 4., 14, ('soil', 'soil2', 'L2', 'L1'), 1.9, .3, 1.8, 30., 8, True, 0.)


def find(s, t):
    """Something came out of the ground; its leaves dance round it."""
    F.burst(s, [0, 6, 0], t, 9, 4.5, 24, ('leaf', 'leaf', 'down'), 12, 1.2, 1.2, .04)
    F.curls(s, [0, 4, 0], t, 6, 5., 11, seed=9, size=1.1)
    k = C1(t / 6) * C1((34 - t) / 8)
    F.bits(s, [('leaf', [math.sin(j * 1.257 + t * .12) * 8, 8 + 2 * math.sin(t * .2 + j), -math.cos(j * 1.257 + t * .12) * 8], Ry(-(j * 1.257 + t * .12) / D), k) for j in range(5)])


def grow(s, t):
    F.bits(s, [('leaf', [math.sin(j * 2.1) * t * .75, 8 + t * 1.3 - .05 * t * t, -math.cos(j * 2.1) * t * .75], Ry(t * 20 + j * 90) @ Rx(t * 14), 1.05 * C1((15 - t) / 5)) for j in range(3)])


def tree(s, t):
    F.burst(s, (0, 26, 0), t, 12, 7., 30, ('leaf', 'leaf', 'down'), 6, 1.7, .9, .03)
    F.curls(s, (0, 20, 0), t, 7, 8., 12, seed=3, size=1.6)


KITE = 203


def kite(s, t):
    """The kite on its whole flight, 0 = her feet, forward = where she looked when it left. The line is kite_line."""
    p, k = k8.kitepos(t)
    v = (k8.kitepos(t + 1)[0] - k8.kitepos(t - 1)[0]) / 2
    L, fl = {}, math.sin(t * .36)
    L['kw_r'], L['kw_l'] = (Ry(-16 - 12 * fl) @ Rz(8 * fl), O), (Ry(16 + 12 * fl) @ Rz(-8 * fl), O)
    for i in range(6):
        L[f'kt{i}'] = (Rz((9 + 3 * i) * math.sin(t * .24 - i * .85) - 3 * v[0]) @ Rx(-14 - 4 * i + 6 * math.sin(t * .19 - i * .7)), O)
    d = np.array([4., 40, 0]) - p
    d[1] *= .62
    zc = -d / np.linalg.norm(d)
    xc = np.cross([0, 1., 0], zc)
    xc /= np.linalg.norm(xc)
    R = np.stack([xc, np.cross(zc, xc), zc], 1) @ Rz(-7 * v[0] + 8 * math.sin(t * .09)) @ Rx(5 * math.sin(t * .18 + 1))
    model(s, 'k', F.G('kite'), L, (R * (.45 + 1.05 * k), p))
    L_ = []
    for i in range(6):
        w = (t * .9 + i * 13) % 78
        L_.append((('petal', 'down', 'leaf')[i % 3], p + [-20 + w * .9 + 4 * math.sin(w * .1 + i), 6 * math.sin(i * 2.) + 3 * math.sin(w * .13 + i), -6 + 8 * math.sin(i * 1.7)],
                   Ry(w * 8) @ Rx(w * 6), 1.1 * C1(w / 10) * C1((78 - w) / 14) * k))
    F.bits(s, L_)
    for i in range(2):
        wd = (t * 1.3 + i * 45) % 90
        z = 2.6 * C1(wd / 14) * C1((90 - wd) / 20) * k
        if z > .1:
            F.wind(s, np.array([p + [-46 + wd + z_ * 7, -4 + 12 * i + 2.5 * math.sin((wd + z_ * 7) * .09), 8 - 10 * i] for z_ in range(6)]), [0, 1., 0], z, seed=i, keep=85)


def kitein(s, t):
    F.burst(s, [0, 200, 0], t, 8, 4.5, 20, ('petal', 'down', 'downm'), 4, 1.2)
    F.curls(s, [0, 200, 0], t, 5, 5., 10, seed=6, size=1.2)


@functools.lru_cache(None)
def shots():
    """name -> (function, ticks, options)"""
    d = {}
    for k in range(3):
        d['gust_' + 'abc'[k]] = (gust(k), 11, dict(pitch=True, bounds=(26, 8)))
        d['gustown_' + 'abc'[k]] = (gust(k, True), 11, dict(pitch=True, bounds=(26, 8)))
    d['gust_hit'] = (lower(gusthit, 200), 17, dict(sign=True))
    heal = lambda n, big, h=33., strong=False, seed=0: lambda s, t: F.heal(s, O, t, n, h, big, seed, strong)
    d['heal'] = (heal(1, 1.1), 26, dict(floor=18, sign=True))
    d['heal_big'] = (heal(3, 1.25, strong=True, seed=1), 26, dict(floor=18, sign=True))
    d['heal_eye'] = (healeye, 20, dict(floor=18, sign=True))
    d['healown'] = (lambda s, t: k2.friendheal(s, O, 0., t), 24, dict(pitch=True, flat=()))
    d['healown_big'] = (lambda s, t: k2.friendheal(s, O, 0., t, 3), 24, dict(pitch=True, flat=()))
    for k in range(4):
        d[f'breeze_{k}'] = (breeze(k), 32, dict(pitch=True, bounds=(20, 12)))
    d['slow'] = (slow, 18, dict(loop=True, sign=True, bounds=(3, 3)))
    d['clear_in'] = (lambda s, t: k4.clearfx(s, O, t - 4), 4, dict(bounds=(10, 5)))
    d['clear'] = (lambda s, t: k4.clearfx(s, O, t), 26, dict(floor=104, bounds=(16, 8)))
    d['clearown'] = (lambda s, t: k4.clearfx(s, O, t, True), 26, dict(floor=104, bounds=(16, 8)))
    d['cleansed_poison'], d['cleansed_wither'] = (cleansed('poison'), 20, {}), (cleansed('wither'), 20, {})
    d['doused'] = (doused, 18, {})
    d['whirl_in'] = (whirlin, 11, dict(sign=True, bounds=(14, 5)))
    d['whirl_out'] = (whirlout, 32, dict(sign=True))
    d['whirl_reach'], d['whirlown_reach'] = (reach(False), 15, dict(bounds=(14, 8))), (reach(True), 15, dict(bounds=(14, 8)))
    d['ride'] = (ride, 21, dict(loop=True, bounds=(6, 4)))
    d['dizzy'] = (dizzy, 26, dict(sign=True, bounds=(3, 3)))
    d['post'] = (post, 324, dict(bounds=(5, 8)))
    d['post_in'], d['post_pulse'], d['post_out'] = (postin, 14, dict(sign=True)), (postpulse, 13, dict(floor=70)), (postout, 38, {})
    d['storm_in'] = (stormin, 12, dict(bounds=(14, 4)))
    d['wings'] = (wings, 33, dict(bounds=(16, 14)))
    d['wingsown'] = (wingsown, 13, dict(pitch=True, bounds=(14, 14)))
    d['clap'], d['heap'] = (clap, 24, dict(pitch=False)), (heap, 60, dict(sign=True))
    d['wake'] = (wake, 20, dict(loop=True, bounds=(8, 6)))
    d['idle_blow'], d['idle_twirl'] = (idleblow, 43, {}), (idletwirl, 48, dict(floor=20))
    d['herd'], d['sheepwind'] = (herd, 50, {}), (sheepwind, 32, dict(loop=True, bounds=(6, 3)))
    d['shear'], d['poke'], d['digdirt'] = (shear, 36, dict(sign=True)), (poke, 20, dict(sign=True)), (digdirt, 18, {})
    d['find'], d['grow'], d['tree'] = (find, 34, dict(sign=True)), (grow, 15, dict(bounds=(3, 3))), (tree, 36, dict(sign=True))
    d['kite'] = (kite, KITE, dict(bounds=(16, 22)))
    d['kite_in'] = (lower(kitein, 200), 24, dict(sign=True))
    return d


# ---------------------------------------------------------------- the ones that stay

class Stay(Rig):
    def __init__(self, name, pre=(), init=(), bounds=(10, 8)):
        super().__init__('kyuti_' + name, bounds)
        self.init = [*init] or ['v.n = 0;']
        self.pre = ['v.t = q.life_time * 20;', *pre]

    def write(self, out, folder='kyuti'):
        return super().write(out, folder)

    def bit(self, p, bone, kind, dy=0, **k):
        cs = [{**c, 'uv': {f: {**u, 'uv': [u['uv'][0], u['uv'][1] + dy]} for f, u in c['uv'].items()}} for c in T.shape(kind).cubes]
        self.bone(p, bone, cubes=cs, **k)


def panel(q, uv, more=1.):
    """A flat panel with a turn of its own, as a cube. more: a little longer, so that no gap shows between two."""
    c, M, w, h = S.fit(np.asarray(q, float))
    e = S.euler(M)
    b = S.cube(c, (w * more, h, 0), {'south': uv})
    b['pivot'] = [r3(-c[0]), r3(c[1]), r3(c[2])]
    b['rotation'] = [r3(-e[0], 2), r3(-e[1], 2), r3(e[2], 2)]
    return b


class Catch:
    """Takes down the flat panels a film function draws."""

    def __init__(self, fn):
        self.q = []
        tape = T.Tape()
        tape.start(0.)

        def _go():
            fn(tape)
        with T.rolling():
            _go()
        for o in tape.out.values():
            self.q += [(q, uv) for q, uv in zip(o['q'], o['uv'])]


def cubes(fn):
    return [panel(q, uv) for q, uv in Catch(fn).q]


def stack(*ims):
    w, h, H = max(i.shape[1] for i in ims), sum(i.shape[0] for i in ims), 1
    while H < h:
        H *= 2
    o, y, ys = np.zeros((H, w, 4), np.uint8), 0, []
    for i in ims:
        o[y:y + i.shape[0], :i.shape[1]] = i
        ys.append(y)
        y += i.shape[0]
    return o, ys


def moved(cs, dy):
    return [{**c, 'uv': {f: {**u, 'uv': [u['uv'][0], u['uv'][1] + dy]} for f, u in c['uv'].items()}} for c in cs]


KEEP = (100, 80, 60, 40, 20, 10)                                  # how a lasting wind crumbles away at its end


def crumble(kp):
    """Which picture, for a formula giving 0-100."""
    return f'math.clamp(math.floor((100 - {kp}) / 18), 0, {len(KEEP) - 1})'


def floorpic(r, fn):
    s = T.Tape(r)
    s.start(0.)
    fn(s)
    m = s.map.shape[0] // 2
    return s.map[m - r:m + r, m - r:m + r].copy()


def whirl():
    """One light whirlwind; its foot stays, its top wanders. 60 ticks and 12 to blow away; nothing to tell it."""
    r = Stay('whirl', ['v.o = 1 - math.pow(1 - math.min(1, v.t / 11), 2.2);', 'v.e = math.clamp((v.t - 60) / 12, 0, 1);', 'v.a = v.t * 19;',
                       'v.h = v.t > 9 && v.t < 62 ? math.max(0, 1 - math.mod(v.t, 10) / 3) : 0;', 'v.r = (0.35 + 0.65 * v.o) * (1 + 0.1 * v.h + 0.35 * v.e);',
                       'v.y = 80 * v.o;', 'v.u = v.e * 26;', 'v.k = 100 * math.pow(1 - v.e, 0.8);', 'v.lo = math.min(0.9, v.e);', 'v.hi = 0.12 + v.o * 1.1;',
                       *[f'v.{n}{i} = {f}(v.t * {r3(w * RAD)}{ph});' for n, f, i, w, ph in (('x', 'math.sin', 0, .13, ''), ('z', 'math.cos', 0, .11, ''))]], (), (9, 12))
    sp = lambda k: [f'{r3(k ** 1.3 * 5.5, 4)} * v.x0 + {r3(k ** 1.3 * 3, 4)} * math.sin(v.t * {r3(.31 * RAD)} + {r3(k * 2.2 * RAD)})',
                    f'{r3(k ** 1.3 * 5.5, 4)} * v.z0 + {r3(k ** 1.3 * 3, 4)} * math.cos(v.t * {r3(.27 * RAD)} + {r3(k * 2. * RAD)})']
    # the three streamers, cut into storeys: every storey turns, and sits where the wandering spine is
    n = 26
    sheets = [stack(*[F.windtex(i, keep=q) for i in range(4)] + [F.cresttex(0, keep=q)]) for q in KEEP]
    ys = sheets[0][1]
    r.part('w', [x[0] for x in sheets], crumble('v.k'))
    old = k5.spine
    k5.spine = lambda y, t: O
    try:
        S_ = [Catch(lambda s, i=i: k5.streamer(s, O, 0., i * 120, 0., 1., 1.25, (9., 7.5, 8.2)[i], seed=i, n=n)).q for i in range(3)]
    finally:
        k5.spine = old
    for j in range(n):                                            # j = 0 at the top
        k = 1 - (j + .5) / n
        cs = []
        for i in range(3):
            q, uv = S_[i][j]
            cs.append(panel(q - [0, k * k5.FH, 0], (uv[0], uv[1] + ys[i], *uv[2:])))
        x, z = sp(k)
        vis = f'(v.hi > {r3(k)} && v.lo < {r3(k)})'
        r.bone('w', f's{j}', cubes=cs, pos=[x, f'{r3(k)} * v.y + 0.4 * v.u', z], turn=[0, '0 - v.a', 0], scale=[f'v.r * {vis}', vis, f'v.r * {vis}'])
    for b in range(4):                                            # loose hoops that tip as they turn
        z_ = (.17, .38, .62, .90)[b]
        R = k5.funnel(z_) * 1.12
        cs = cubes(lambda s: F.swirl(s, O, R, R * 1.12, -2, 3, (.80, .74, .70, .64)[b], 0., (4.6, 5.6, 6.6, 7.8)[b], 14, seed=b + 1))
        x, z = sp(z_)
        a = f'(v.t * {r3(.23 * RAD)} + {r3(b * 1.7 * RAD)})'
        r.bone('w', f'h{b}', pos=[x, f'{z_} * v.y + v.u * {.4 + z_}', z], turn=[f'13 * math.cos{a}', 0, f'13 * math.sin{a}'])
        g = '(0.35 + 0.65 * v.o) * (1 + 0.08 * v.h) * (1 + 0.4 * v.e)'
        r.bone('w', f'i{b}', f'h{b}', cubes=moved(cs, ys[(b + 1) % 4]), turn=[0, f'0 - (v.a * {r3(1.25 - .12 * b)} + {b * 110})', 0], scale=[g, 'v.o', g])
    g = 'v.o * (1 + 0.2 * v.h) * (1 + v.e)'
    r.bone('w', 'ring', cubes=moved(cubes(lambda s: F.ringwave(s, [0, .2, 0], 12, 6.5, tiles=7, lean=.8)), ys[4]), turn=[0, 'v.t * 15', 0], scale=[g, 'v.o', g])
    r.part('floor', [floorpic(20, lambda s: s.ring(0, 0, 15, 2.2, ('M0', 'M1'), keep=.6))], show='v.e < 0.7')
    r.bone('floor', 'c', pos=[0, .35, 0], scale=['v.o * (1 + 0.13 * math.sin(v.t * 23))', 1, 'v.o * (1 + 0.13 * math.sin(v.t * 23))'], cubes=[S.cube(O, (40, 0, 40), {'up': (0, 0, 40, 40)})])
    kinds = ('leaf', 'leaf', 'down', 'leaf', 'petal', 'leaf')
    im, yl = stack(*[F.G(k).tex[0] for k in ('leaf', 'down', 'petal')])
    r.part('l', [im])
    for i in range(20):                                           # leaves climb it and fall out at the top
        kd = kinds[i % 6]
        z = f'math.mod({r3(i * .618 % 1)} + v.t * 0.017, 1)'
        r.pre += [f'v.b = {z};', f'v.c{i} = {r3(i * 137.5 % 360)} + v.a * (1 - 0.35 * v.b);', f'v.d{i} = v.b;',
                  f'v.f{i} = (3.5 + 27 * math.pow(v.b, 1.45) + {r3(4 + 5 * ((i * .37) % 1))}) * (0.35 + 0.65 * v.o) * (1 + 0.5 * v.e);']
        d = f'v.d{i}'
        r.bit('l', f'l{i}', kd, yl[('leaf', 'down', 'petal').index(kd)],
              pos=[f'v.f{i} * math.sin(v.c{i}) + math.pow({d}, 1.3) * 5.5 * v.x0', f'math.max(1, 3 + {d} * 84 * v.o + v.e * 10 - v.e * v.e * {r3(20 * ((i * .29) % 1))})',
                   f'0 - v.f{i} * math.cos(v.c{i}) + math.pow({d}, 1.3) * 5.5 * v.z0'],
              turn=[f'v.t * 11 + {i * 50}', f'v.t * 4 - v.c{i}', 0],
              scale=f'{1.9 if i % 3 else 1.45} * math.min(1, v.t / 5) * math.min(1, (1 - v.e) * 3) * math.min(1, 6 * {d}) * math.min(1, 7 * (1 - {d}))')
    return r


def storm(own=False):
    """The Eye: seen from above it is her pinwheel, and she is the pearl. 160 ticks; the last 22 it draws in. Goes where she goes."""
    r = Stay('stormown' if own else 'storm', [
        'v.o = 1 - math.pow(1 - math.min(1, v.t / 14), 3);', 'v.f = math.clamp((v.t - 138) / 20, 0, 1);', 'v.f = v.f * v.f * (3 - 2 * v.f);', 'v.c = 1 - 0.55 * v.f;',
        'v.a = 9 * v.t + (v.t > 138 ? (v.t - 138) * (v.t - 138) * 0.35 : 0);', 'v.r = v.o * v.c;', 'v.k = 100 * math.clamp((162 - v.t) / 12, 0, 1);',
        'v.s = v.k * (1 - 0.6 * math.clamp((v.t - 136) / 16, 0, 1));', 'v.z = v.o * math.min(1, v.k / 40);'], (), (18, 14))
    size, up = ['v.r', 'v.o', 'v.r'], ['v.r', 1, 'v.r']
    R = 84.
    r.part('wheel', [floorpic(90, lambda s, q=q: ST.groundwheel(s, O, 0., R, .9 * q / 100)) for q in KEEP], crumble('v.k * math.min(1, v.t / 6)'))
    r.bone('wheel', 'c', pos=[0, .35, 0], turn=[0, '0 - v.a', 0], scale=up, cubes=[S.cube(O, (180, 0, 180), {'up': (0, 0, 180, 180)})])
    r.part('sail', [ST.sailtex(q) for q in KEEP], crumble('v.s'))
    H = 18 if own else 50
    q = Quads(lambda s: [ST.sail(s, O, 90 * i, 22, R, H, 1.) for i in range(4)])
    r.bone('sail', 'all', turn=[0, '0 - v.a', 0], scale=['v.r', 'v.o * (1 + 0.5 * v.f)', 'v.r'], cubes=[panel(a, b, 1.04) for a, b in q.q])
    sheets = [stack(*[F.windtex(b, keep=x) for b in range(5)] + [F.cresttex(0, keep=x)]) for x in KEEP]
    ys = sheets[0][1]
    r.part('band', [x[0] for x in sheets], crumble('v.k'))
    for b in range(3 if own else 5):
        y, ra = ((62, 86, 112)[b], (96, 104, 114)[b]) if own else ((8, 30, 54, 80, 106)[b], (80, 82, 87, 95, 106)[b])
        cs = cubes(lambda s: F.swirl(s, O, ra, ra + 7, y, y + 15, .62, 0., 11 + 2.2 * b, 16, seed=b))
        r.bone('band', f'b{b}', cubes=moved(cs, ys[b]), turn=[0, f'0 - (v.a * {r3(1.05 + .1 * b)} + {b * 137})', 0], scale=size)
    r.bone('band', 'ring', cubes=moved(cubes(lambda s: F.ringwave(s, [0, .2, 0], R * 1.03, 12, tiles=18, lean=.3)), ys[5]), turn=[0, 'v.a * -0.8', 0], scale=size)
    kinds = ('down', 'downm', 'leaf', 'petal')
    im, yl = stack(*[F.G(k).tex[0] for k in kinds])
    r.part('l', [im], show='v.k > 1')
    r.bone('l', 'da', turn=[0, 'v.a * -0.72', 0], scale=size)
    r.bone('l', 'la', turn=[0, 'v.a * -0.9', 0], scale=size)
    for i in range(9):
        a, y = i * 40 * D, ((i * .37) % 1) * 70 + 26
        if own and 14 < y < 40:
            continue
        rr, kd = 74 + 16 * ((i * .61) % 1), ('down', 'downm', 'down')[i % 3]
        r.bit('l', f'd{i}', kd, yl[kinds.index(kd)], parent='da', pos=[r3(math.sin(a) * rr), f'{r3(y)} + 6 * math.sin(v.t * {r3(.12 * RAD)} + {r3(i * 2 * RAD % 360)})', r3(-math.cos(a) * rr)],
              turn=[0, r3(80 - i * 40), f'60 + 20 * math.sin(v.t * {r3(.15 * RAD)} + {r3(i * RAD % 360)})'], scale=f'{2.5 if i % 2 else 1.9} * v.z')
    for i in range(10):
        a, rr, kd = (i * 36 + 17) * D, 46 + 44 * ((i * .29) % 1), ('leaf', 'petal')[i % 2]
        if own and rr < 60:
            continue                                              # nothing flies through her view
        g = f'math.mod({r3(i * .53 % 1)} + v.t * 0.012, 1)'
        r.bit('l', f'l{i}', kd, yl[kinds.index(kd)], parent='la', pos=[r3(math.sin(a) * rr), f'{g} * 84 + 4', r3(-math.cos(a) * rr)],
              turn=[f'v.t * 7', f'v.t * 9 + {i * 30}', 0], scale=f'1.6 * v.z * math.min(1, 8 * {g}) * math.min(1, 8 * (1 - {g}))')
    return r


class Quads:
    """Flat panels of a function that draws straight into the scene (the sails)."""

    def __init__(self, fn):
        self.q = []
        out = self.q

        class Sc(T.Tape):
            def add(self, g):
                h, w = self.tex.t[int(g[3][0])].shape[:2]
                for q, uv in zip(g[0], g[2]):
                    out.append((np.asarray(q, float), (float(uv[0][0]), float(uv[0][1]), float(uv[1][0] - uv[0][0]), float(uv[2][1] - uv[0][1]))))
        s = Sc()
        s.start(0.)
        fn(s)


def postwind():
    """The wind round the little post: a small swirl at its foot, four curls that walk along the edge of its area."""
    r = Stay('post_wind', ['v.o = math.clamp((v.t - 8) / 8, 0, 1) * math.clamp((300 - v.t) / 14, 0, 1);'], (), (10, 5))
    r.part('w', [F.windtex(1, keep=90)], show='v.o > 0.02')
    r.bone('w', 's', cubes=cubes(lambda s: F.swirl(s, O, 6.5, 10.5, 3, 17, 1., 0., 3., 14, seed=1)), turn=[0, 'v.t * -13', 0], scale='v.o')
    r.part('floor', [floorpic(68, lambda s: s.ring(0, 0, k6.PR, 1.6, ('M0', 'M2'), keep=.42, wob=.8))], show='v.o > 0.02')
    r.bone('floor', 'c', pos=[0, .3, 0], scale=['v.o', 1, 'v.o'], cubes=[S.cube(O, (136, 0, 136), {'up': (0, 0, 136, 136)})])
    r.part('curl', [F.G('curl').tex[0]], show='v.o > 0.02')
    for i in range(4):
        a = f'(v.t * 2.1 + {i * 90})'
        r.bone('curl', f'o{i}', pos=[f'{r3(k6.PR * .96)} * math.sin{a}', f'3.6 + 0.8 * math.sin(v.t * {r3(.2 * RAD)} + {r3(i * RAD)})', f'-{r3(k6.PR * .96)} * math.cos{a}'])
        r.anim[f'curl_o{i}']['rotation'] = [0, T.CAM, 0]
        r.bit('curl', f'c{i}', 'curl', parent=f'o{i}', turn=[0, 0, 'v.t * -7'], scale='0.62 * v.o')
    im, yl = stack(*[F.G(k).tex[0] for k in ('petal', 'leaf', 'down')])
    r.part('l', [im], show='v.o > 0.02')
    for i in range(3):
        a = f'(v.t * -3 + {r3(i * 2.1 * RAD)})'
        r.bit('l', f'b{i}', ('petal', 'leaf', 'down')[i], yl[i], pos=[f'22 * math.sin{a}', f'9 + 4 * math.sin(v.t * {r3(.13 * RAD)} + {r3(i * 2 * RAD)})', f'-22 * math.cos{a}'],
              turn=['v.t * 6', f'v.t * 9 + {i * 60}', 0], scale='0.8 * v.o')
    return r


def breath():
    """Garden Breath: the breeze that walks with her, two low ribbons and a soft ring at three blocks. Number: 1 = it ends."""
    r = Stay('breath', ['v.e = q.variant > 0 && v.e < 0 ? v.t : v.e;', 'v.o = math.min(1, v.t / 8) * (v.e < 0 ? 1 : math.max(0, 1 - (v.t - v.e) / 8));'], ['v.e = -1;'], (9, 3))
    im, ys = stack(F.windtex(0, keep=80), F.windtex(1, keep=80))
    r.part('w', [im], show='v.o > 0.02')
    for i in range(2):
        cs = cubes(lambda s: F.swirl(s, O, 34 + 8 * i, 45, 3 + 5 * i, 9 + 6 * i, .55, i * 180, 3.6, 14, seed=i))
        r.bone('w', f's{i}', cubes=moved(cs, ys[i]), turn=[0, 'v.t * 5', 0], scale=['0.7 + 0.3 * v.o', 'v.o', '0.7 + 0.3 * v.o'])
    r.part('floor', [floorpic(52, lambda s: s.ring(0, 0, 48, 1.8, ('M0', 'M1', 'L1'), keep=.45, wob=1.2))], show='v.o > 0.02')
    r.bone('floor', 'c', pos=[0, .3, 0], scale=['v.o', 1, 'v.o'], cubes=[S.cube(O, (104, 0, 104), {'up': (0, 0, 104, 104)})])
    im, yl = stack(F.G('leaf').tex[0], F.G('down').tex[0])
    r.part('l', [im], show='v.o > 0.02')
    for i in range(7):
        a, rr = f'(v.t * -4.297 + {r3(i * .9 * RAD)})', r3(30 + 14 * ((i * .37) % 1))
        r.bit('l', f'b{i}', ('leaf', 'down', 'leaf', 'leaf')[i % 4], yl[int(i % 4 == 1)],
              pos=[f'{rr} * math.sin{a}', f'{r3(9 + 7 * ((i * .61) % 1))} + 3 * math.sin(v.t * {r3(.13 * RAD)} + {r3(i * RAD)})', f'-{rr} * math.cos{a}'],
              turn=['v.t * 6', f'v.t * 8 + {i * 40}', 0], scale='1.3 * v.o')
    return r


def digwind():
    """The wind that helps the Sniffer dig: a small swirl, three leaves and loose soil. Number: 1 = it ends."""
    r = Stay('digwind', ['v.e = q.variant > 0 && v.e < 0 ? v.t : v.e;', 'v.o = math.min(1, v.t / 6) * (v.e < 0 ? 1 : math.max(0, 1 - (v.t - v.e) / 6));'], ['v.e = -1;'], (4, 3))
    r.part('w', [F.windtex(2, keep=70)], show='v.o > 0.02')
    r.bone('w', 's', cubes=cubes(lambda s: F.swirl(s, O, 12, 16, 3, 16, .7, 0., 3., 12, seed=2)), turn=[0, 'v.t * -10', 0], scale='v.o')
    r.part('floor', [floorpic(12, lambda s: s.disc(0, 0, 9, 'soil'))], show='v.o > 0.02', lit=True)
    r.bone('floor', 'c', pos=[0, .3, 0], scale=['math.min(1, v.t / 20) * v.o', 1, 'math.min(1, v.t / 20) * v.o'], cubes=[S.cube(O, (24, 0, 24), {'up': (0, 0, 24, 24)})])
    im, yl = stack(F.G('leaf').tex[0], F.G('down').tex[0])
    r.part('l', [im], show='v.o > 0.02')
    for i in range(3):
        a = f'(v.t * {r3(.09 * RAD)} + {r3(i * 2.1 * RAD)})'
        r.bit('l', f'b{i}', ('leaf', 'leaf', 'down')[i], yl[int(i == 2)], pos=[f'17 * math.sin{a}', f'11 + 4 * math.sin(v.t * {r3(.11 * RAD)} + {r3(i * RAD)})', f'-17 * math.cos{a}'],
              turn=['v.t * 5', f'v.t * 6 + {i * 50}', 0], scale='1.2 * v.o')
    return r


def kiteline():
    """The line from her staff to the kite. 0 = the staff, forward = towards the kite. Number: (pitch + 90) * 5000 + length in units."""
    r = Stay('kite_line', [f'v.l = {T.YAW};'], (), (22, 22))
    r.part('l', [np.full((4, 4, 4), (*[int(v) for v in F.P['w0']], 255), np.uint8)])
    r.bone('l', 'aim', turn=[0, 0, 0], scale=[1, 1, 'v.l / 128'])
    r.anim['l_aim']['rotation'] = [T.PITCH, 0, 0]
    n, cs = 8, []
    X = np.array([[0, -5 * 4 * w * (1 - w), -128 * w] for w in np.linspace(0, 1, n + 1)])
    for a, b in zip(X, X[1:]):
        for side in (np.array([.22, 0, 0]), np.array([0, .22, 0])):
            cs.append(panel(np.stack([a + side, b + side, a - side, b - side]), (1, 1, 1, 1), 1.01))
    r.bone('l', 'line', 'aim', cubes=cs)
    return r


@functools.lru_cache(None)
def rigs():
    return {r.name: r for r in (whirl(), storm(), storm(True), postwind(), breath(), digwind(), kiteline())}


# ---------------------------------------------------------------- all of them

# what comes out of her staff by itself: on her own screen only from outside; in her own view the staff in her hand has it
HERS = ('idle_blow', 'idle_twirl', 'herd')


def not_in_her_eyes(out, name, near=2.2):
    """The one sent to her alone (its number is a million higher) is not drawn while the camera is this close: then she looks through her own eyes."""
    import json
    f = next(p for p in out if p.startswith('entity/') and p.endswith(f'{name}.entity.json'))
    e = json.loads(out[f])
    d = e['minecraft:client_entity']['description']
    far = f'(q.variant < 1000000 || q.distance_from_camera > {near})'
    d['render_controllers'] = [{k: f'{far} && ({w})' for k, w in x.items()} if isinstance(x, dict) else {x: far} for x in d['render_controllers']]
    out[f] = S.dumps(e)


def _one(n, cross=False):
    out = {}
    if n in rigs():
        r = rigs()[n].write(out)
        return n, out, (sum(r.faces(p) for p in r.parts), sum(len(p['bones']) for p in r.parts.values()), 0)
    fn, life, o = shots()[n]
    try:
        e = Effect(n, fn, life, cross=cross, **o).write(out)
    except Exception as x:
        raise RuntimeError(f'effect {n}: {x!r}') from x
    if n in HERS and not cross:
        not_in_her_eyes(out, n)
    return n, out, (max(e.drawn(t) for t in np.arange(0, life, .5)), e.bones, life)


def _cross(n):
    return _one(n, True)


def share(out):
    """The same picture is packed once: many effects use the same ribbons."""
    import json
    P = 'textures/entity/hel_weapons/kyuti/'
    first, to = {}, {}
    for p in sorted(p for p in out if p.startswith(P + 'kyuti_')):
        q = first.setdefault(out[p], p)
        if q != p:
            to[p[:-4]] = q[:-4]
    for p in [p for p in out if p.startswith('entity/') and b'hel_weapons/kyuti/' in out[p]]:
        d = json.loads(out[p])
        x = d['minecraft:client_entity']['description']['textures']
        d['minecraft:client_entity']['description']['textures'] = {k: to.get(v, v) for k, v in x.items()}
        out[p] = S.dumps(d)
    for p in to:
        del out[p + '.png']


def made(names=None, cross=False, workers=7):
    """-> ({path: bytes}, {name: (most faces, bones, ticks)})"""
    from concurrent.futures import ProcessPoolExecutor
    new, count = {}, {}
    names = names or [*shots(), *([] if cross else rigs())]
    slow = ('kyuti_', 'post', 'kite', 'clear', 'wings', 'heap', 'wake')
    names = sorted(names, key=lambda n: not n.startswith(slow))
    with ProcessPoolExecutor(workers) as ex:
        for n, out, c in ex.map(_cross if cross else _one, names):
            new.update(out)
            count[n.removeprefix('kyuti_')] = c
    share(new)
    return new, count


def build(files, cache=None):
    new, count = made()
    files.update(new)
    return count


if __name__ == '__main__':
    import pickle
    import sys
    import time
    a = time.time()
    new, count = made(sys.argv[2:] or None)
    for n, c in sorted(count.items(), key=lambda x: -x[1][0]):
        print(n, *c, sum(len(b) for p, b in new.items() if f'kyuti_{n}.' in p or f'/kyuti_{n}/' in p) // 1000, 'KB')
    print(len(new), 'files', sum(map(len, new.values())) / 1e6, 'MB', round(time.time() - a), 's')
    open(sys.argv[1], 'wb').write(pickle.dumps(new))
