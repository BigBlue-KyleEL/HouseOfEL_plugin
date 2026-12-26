"""Every effect of the Sunset Bubbler V2 as the packs need it. Two kinds:

  SHOTS   play once by themselves (a pop, a hoop, hearts). Recorded from the film's own functions, tape.py.
  rigs    stay on screen and follow the game (the Big Bubble, a shield, the soap on a mob): bones moved by formulas, told what is
          going on by one whole number from the server, q.variant. The numbers are listed at each rig and read by fx/NaraFx.java.

16 units = 1 block, forward = -z, 0 = where the server puts it."""
import math

import numpy as np

import clips  # noqa: F401  (the film's path)
import nfx
import k1, k3, k4, k5, k8, ride  # noqa: E401
import core as S
import tape as T
from rig import Rig
from tape import FC, Effect, shape

O = np.zeros(3)
C1, S1 = nfx.C1, nfx.S1
LIFE = 'q.life_time'
RAD = 57.29578
BIG = 2 * k3.RMAX                                                # the Big Bubble, units across


# ---------------------------------------------------------------- once

def shot(pal):
    """The burst at the staff's ring: a hoop of soap film and drops. Forward = where she aims."""
    def f(s, t):
        d = np.array([0, 0, -1.])
        if t < 5.5:
            nfx.band(s, d * (3 + 2.2 * t), (3.2 + 1.7 * t) * (1 if t < 4 else .9), 2.6 * C1((5.5 - t) / 3), pal, 100 * C1((5.8 - t) / 2.5), 10, .25, tilt=FC.Rx(-90))
        nfx.drops(s, d * 3 + [0, 20, 0], d, t, 0)
    return f


def lower(fn, y):
    """A film function that knows a floor at 0, used up in the air: drawn y higher, put back down."""
    def f(s, t):
        fn(s, t)
        for o in s.out.values():
            o['c'] = [c - [0, y, 0] for c in o['c']]
    return f


def at(y, fn):
    """Drawn round a point y units over the ground; the carrier stands at that point, the ground lies y below it."""
    return lower(fn, y)


def pop(d, pal, diam, sp, life, g, seed=0):
    return lower(lambda s, t: nfx.popball(s, (0, 400, 0), diam, pal, t, d, seed, sp, life, g), 400)


def boom(pal):
    """The Big Bubble's burst, round the bubble's middle; what rolls over the ground is boomfloor."""
    return lower(lambda s, t: k3.boom(s, np.array([0, 400., 0]), t, pal), 400)


def boomfloor(s, t):
    """Foam rolling out over the ground to exactly where the burst still hurts."""
    if t < 14:
        nfx.puffring(s, O, t, 94., 11, 8.5, 14, 0, 2.5)
        s.ring(0, 0, max(4, 94 * (1 - (1 - C1(t / 10)) ** 2.4)), 4., ('W', 'B', 'K', 'V'), keep=C1((13 - t) / 6), wob=2.)


def feed(s, t):
    nfx.band(s, (0, 0, 1.4 * t), 3 + 3.2 * t, 2.2 * (1 - t / 7), 'n', 100 * C1((7 - t) / 4), 10, .2, tilt=FC.Rx(-90))
    nfx.crumbs(s, t, np.array([0, 0, 0.]), 3, 2.2, 8, 'w', 1.4, .12, .8, 1, 2, floor=False)


def gather(s, t):
    """Drops pulled in out of the air while the Big Bubble grows (30 ticks)."""
    r = k3.RMIN + (k3.RMAX - k3.RMIN) * C1(t / 30.)
    for i in range(36):
        u = (t - i / 1.2) / 9
        if 0 <= u < 1:
            v = nfx.nrm(nfx.rnd(0, i, 61).normal(size=3))
            nfx.cubes(s, [v * (r + 26 * (1 - u ** 1.6))], 1.9 * (1 - .4 * u), [('AQ', 'W', 'K', 'A', 'B')[i % 5]], FC.Ry(t * 9), .8)


def ripple(s, t):
    """A ring running out over the ground under her while she blows it."""
    s.ring(0, 0, 8 + 3. * t, 2.2, ('AQ', 'B'), keep=.7 * C1((14 - t) / 8))


def gold(s, t):
    """Fully fed: it gulps, holds its breath, and the gold climbs up inside."""
    f = t
    if f < 13:
        k = np.interp(f, [0, 2, 5, 8, 11, 13], [1, .84, .88, .92, 1.22, 1.05])
        w = 2 - k if k < 1 else 1 / math.sqrt(k)
        q = np.array([w, k, w]) if f < 9 else np.ones(3) * k
        k4.seethru(s, k4.ballmix(16, int(np.interp(f, [1, 9.5], [0, 16])) // 2 * 2, 0), np.diag(q) * BIG, O)
        for i in range(8):
            a, b, z = t * .13 * (1 + .15 * (i % 3)) + i * 2.4, t * .09 + i * 1.7, 1 - S1((f - 3) / 6)
            nfx.bub(s, np.array([math.sin(a) * math.cos(b), math.sin(b) * .9, math.cos(a) * math.cos(b)]) * k3.RMAX * .52 * z, 7.2 * z, 'n', t)
    if 9.5 <= f < 17:
        u = f - 9.5
        nfx.band(s, O, k3.RMAX + 5 + 9 * u, 6 * (1 - u / 7.5), 'g', 100 * C1((7.5 - u) / 4), 16, .2, t * 4, tilt=FC.Rx(30))
        nfx.crumbs(s, u, O, 10, 6.5, 11, 'g', 2.4, .18, 1., 8, 2, floor=False)


def sunburst(s, t):
    """The ring of the sun flies apart: its twelve rays outward, the ring wider and gone."""
    m = k4.sunring()
    if t >= 11:
        return
    R = FC.Rx(30)
    k = 29.4 * (1 + .05 * t) / 16
    if t < 4:
        s.rigid('sun_ring', 'r', R @ np.diag([1, .62, 1]) * k * (1 - .1 * t), O, shape(m, 'ring', 16.))
    s.rigid('sun_rays', 'y', R @ np.diag([1 + .32 * t, .62, 1 + .32 * t]) * k * C1((11 - t) / 7), O, shape(m, 'rays', 16.))


def finale(s, t):
    p = np.array([0, 60., 0])
    old = k4.sun
    k4.sun = lambda *a, **k: None                                # its pieces one by one would be 400 bones
    try:
        k4.finale(s, p, t)
    finally:
        k4.sun = old
    n = {k: len(o['c']) for k, o in s.out.items()}
    sunburst(s, t)
    for k, o in s.out.items():
        for i in range(n.get(k, 0), len(o['c'])):
            o['c'][i] = o['c'][i] + p


def splash(s, t):
    """A drop of gold rain on the ground."""
    nfx.crumbs(s, t, np.array([0, 1., 0]), 3, 2., 7, ('G4', 'G3', 'G5'), 1.7, .2, 1.6, 1, 4)
    if t < 7:
        s.ring(0, 0, 2 + 1.5 * t, 1.6, ('G4', 'G3'), keep=C1((7 - t) / 5), wob=.4)


def shieldhit(s, t):
    """Something struck the shield: forward = out of the ball, 0 = on its skin."""
    d = np.array([0, 0, -1.])
    if t < 8:
        nfx.band(s, d * -(1 + .5 * t), 2 + 2.6 * t, 2.4 * (1 - t / 8), 'w', 100 * C1((8 - t) / 4), 10, .2, tilt=FC.Rx(-90))
    if t < 3:
        nfx.signs(s, [('wstar', d * 2, FC.Rz(30), (1.5, 1.2, .7)[int(t)])])
    nfx.crumbs(s, t, O, 6, 3.4, 9, 'w', 1.7, .18, .8, 2, 3, floor=False)


def snap(s, t):
    """The bubble has closed round somebody: two hoops jump off it. Size 1 = a ball one block across."""
    for i in range(2):
        nfx.band(s, O, 8 + (1.9 + i) * t * .55, (3.2 - i) * .55 * (1 - t / 8), 'n', 100 * C1((8 - t) / 4), 12, .25, ang=i * 30.)


def risefoam(s, t):
    """She sits down on her bubble: foam wells up round it."""
    nfx.foam(s, [(np.array([math.sin(i * .9) * (9 + t * .9), 1.6 + 1.5 * math.sin(t * .5 + i), -math.cos(i * .9) * (9 + t * .9)]),
                  6 * C1(t / 3) * C1((14 - t) / 6)) for i in range(7)])


def cloudend(s, t):
    """The cloud lets go: it falls away in flakes."""
    nfx.softfoam(s, [(np.array([math.sin(i * .45) * 46 * (.4 + .6 * ((i * .618) % 1)), -3 - .5 * t - .09 * t * t * (1 + (i % 3) * .3),
                                -math.cos(i * .45) * 46 * (.4 + .6 * ((i * .618) % 1))]), (11, 8, 9.5)[i % 3] * C1((14 - t) / 8)) for i in range(14)])


def drift(size, pal='w', out=0., rise=.18, life=20, burst=False, seed=0):
    """One small bubble left behind; it rises and is gone (or pops)."""
    def f(s, t):
        e = life - (0 if not burst else 0)
        x = out * t
        p = np.array([x + .6 * math.sin(t * .35 + seed) - .6 * math.sin(seed), 200 + rise * t + .8 * math.sin(t * .35 + seed), 0])
        d = size * C1(t / 2 + .4) * (C1((e - t) / 6 + .2) if not burst else 1)
        if t < e:
            nfx.bub(s, p, d, pal, t, al=1.3 if pal == 'w' else 1.)
        elif burst:
            nfx.popball(s, p, d, pal, t - e, 6, seed, 1., 8)
    return lower(f, 200)


def cat(s, t):
    """BOO: a cat made of soap jumps out of the ring and pops. Forward = towards the creepers."""
    n = k8.CLIFE
    if t < n:
        k = C1(t / 2.6)
        k = k * (1 + .35 * math.exp(-t / 2) * math.sin(t * 1.4))
        q = np.array([0, 6 + t * 1.1, -10 - 10 * C1(t / 4)])
        k8.seethru(s, k8.catball(), FC.Rz(6 * math.sin(t * .9)) * (46 * k), q)
        if t < 10:
            nfx.band(s, q, 20 + 5 * t, 4 * (1 - t / 10), 'n', 100 * C1((10 - t) / 5), 16, .25, tilt=FC.Rx(90))
    else:
        q = np.array([0, 6 + n * 1.1, -20.])
        nfx.popball(s, q, 44, 'n', t - n, 12, 9, 1.4, 12, .2, floor=False)
        nfx.crumbs(s, t - n, q, 8, 4.5, 12, 'n', 2.1, .2, .9, 8, 2, floor=False)


def bloom(s, t):
    """A drop of soap has landed: a puff of foam and gold sparks round the new flower."""
    nfx.foam(s, [(np.array([math.sin(j * 1.57) * (2 + 1.3 * t), 1.6 + math.sin(math.pi * C1(t / 9)), math.cos(j * 1.57) * (2 + 1.3 * t)]), 4.4 * C1((9 - t) / 5)) for j in range(4)])
    nfx.sparks(s, np.array([0, 12., 0]), t, 3, 7, 1)


def slam(s, t):
    """The foot of the staff hits the ground: a ring of foam."""
    nfx.puffring(s, O, t, 20, 9, 3.6, 12)
    if t < 9:
        s.ring(0, 0, 4 + 3.2 * t, 2.4, ('W', 'B', 'LI'), keep=C1((9 - t) / 5), wob=1.)


def hiccup(s, t):
    """... and the lantern hiccups six bubbles."""
    l = np.array([0, 60., 0])
    for i in range(6):
        r = nfx.rnd(i, 41)
        a = i * 1.047 + .4
        v = np.array([math.cos(a) * r.uniform(.8, 1.3), r.uniform(1.6, 2.4), math.sin(a) * r.uniform(.8, 1.3)])
        q, end = t - i * .5, 17 + r.uniform(0, 12)
        if q > 0:
            dr = (1 - .86 ** q) / .14
            p, d = l + v * dr + [1.2 * math.sin(q * .3 + i), .10 * q, 0], (4.2, 6.2, 5.)[i % 3] * C1(q / 4 + .3)
            if q < end:
                nfx.bub(s, p, d if i < 2 else d * C1((end - q) / 2), 'n', t)
            elif i < 2:                                           # two pop, the others are simply gone
                nfx.popball(s, p, d, 'n', q - end, 6, i, 1., 8, floor=False)


def soften(s, t):
    """Somebody lands in a shield: foam rolls out from under it."""
    if t < 14:
        nfx.puffring(s, O, t, 40, 10, 6., 13, 3, 2.)
        s.ring(0, 0, 10 + 3.4 * t, 3, ('W', 'B', 'LI'), keep=C1((13 - t) / 7), wob=1.4)
        nfx.crumbs(s, t, np.array([0, 3., 0]), 8, 4.5, 12, 'w', 2., .22, .8, 8, 2)


def healown(s, t):
    """Healed, in one's own view: hearts climb at the edges, the middle stays free. 0 = her eye, forward = where she looks (level)."""
    k4.fpheal(s, t)


def blown(s, t):
    """The one bubble she blows for herself (idle_blow from tick 51): it swells in the ring, lets go at 82 and floats beside her
    until her finger pokes it at 117. 0 = her feet, turned with her."""
    k1.idlebub(s, clips.X.solve(clips.X.ALL['idle_blow'][0](), False), t + 51, 0)


NAMES = {}


def shots():
    """name -> (function, ticks, ground half-width in units, takes a pitch)"""
    d = {
        'shot_n': (shot('n'), 8, 0, True), 'shot_s': (shot('s'), 8, 0, True),
        'pop_n': (pop(6, 'n', 7.2, 1.15, 8, .22), 9.5), 'pop_s': (pop(6, 's', 7.2, 1.15, 8, .22), 9.5),
        'pop_g': (pop(6, 'g', 9, 1.15, 8, .22), 9.5), 'pop_w': (pop(6, 'w', 6, 1., 8, .2), 9.5),
        'burst_n': (lower(lambda s, t: (nfx.popball(s, (0, 400, 0), 33.6, 'n', t, 12, 4, 1.5, 13, .2),
                                       nfx.crumbs(s, t, np.array([0, 400., 0]), 10, 5., 12, 'n', 2.2, .2, .9, 8, 5)), 400), 15),
        'burst_s': (lower(lambda s, t: (nfx.popball(s, (0, 400, 0), 33.6, 's', t, 12, 4, 1.5, 13, .2),
                                       nfx.crumbs(s, t, np.array([0, 400., 0]), 10, 5., 12, 's', 2.2, .2, .9, 8, 5)), 400), 15),
        'boom_n': (boom('n'), 26), 'boom_s': (boom('s'), 26), 'boomfloor': (boomfloor, 14, 104),
        'heal': (lambda s, t: nfx.heal(s, O, t), 24, 20), 'hit': (lower(lambda s, t: nfx.hit(s, np.array([0, 400., 0]), t), 400), 10),
        'feed': (feed, 7, 0, True), 'gather': (gather, 38), 'ripple': (ripple, 14, 56), 'gold': (gold, 18), 'finale': (finale, 30),
        'splash': (splash, 9, 16), 'shieldhit': (shieldhit, 11, 0, True), 'soften': (soften, 14, 64), 'snap': (snap, 8), 'risefoam': (risefoam, 14),
        'ridepop': (lower(lambda s, t: ride.ridepop(s, np.array([0, 200., 0]), t, 2), 200), 22), 'cloudend': (cloudend, 14),
        'wake_0': (drift(5.2, seed=1), 20), 'wake_1': (drift(7., seed=4), 20),
        'trail_0': (drift(4.2, 'n', .15, .30, 14, True, 2), 24), 'trail_1': (drift(5.8, 'n', -.18, .30, 18, True, 5), 28),
        'cat': (cat, k8.CLIFE + 14), 'steam': (lower(lambda s, t: k8.steam(s, np.array([0, 200., 0]), t, 9), 200), 26),
        'puff': (lower(lambda s, t: k8.steam(s, np.array([0, 200., 0]), t, 4, 3, .35), 200), 26), 'bloom': (bloom, 9.5),
        'slam': (slam, 12, 40), 'hiccup': (lower(hiccup, 60), 40), 'blown': (blown, 81), 'healown': (healown, 24)}
    for st in (1, 2, 3):
        d[f'chain_{st}'] = (lower(lambda s, t, st=st: k3.chain_pop(s, (0, 400, 0), t, st), 400), 16)
    return d


# ---------------------------------------------------------------- the ones that stay

def pw(x, xs, ys):
    """np.interp as a formula"""
    f = S.r3(ys[-1], 4)
    for a, b, p, q in reversed(list(zip(xs, xs[1:], ys, ys[1:]))):
        f = f'({x} < {b} ? {S.r3(p, 4)} + ({x} - {a}) * {S.r3((q - p) / (b - a), 5)} : {f})'
    return f'({x} < {xs[0]} ? {S.r3(ys[0], 4)} : {f})'


class Stay(Rig):
    """A rig whose see-through parts use the game's see-through material."""

    def __init__(self, name, pre=(), init=(), bounds=(10, 8)):
        super().__init__('nara_' + name, bounds)
        self.init = ['v.n = -1;', *init]
        self.pre = ['v.t = q.life_time * 20;', 'v.q = q.variant;', *pre, 'v.n = 1;']
        self.glass = set()

    def model(self, p, bone, m, part=None, sc=16., see=True, inside=True, dy=0, **k):
        """One bone of a film model. dy = where its picture starts in the part's texture."""
        sh = shape(m, part, sc, see, inside)
        cubes = [{**c, 'uv': {f: {**u, 'uv': [u['uv'][0], u['uv'][1] + dy]} for f, u in c['uv'].items()}} for c in sh.cubes]
        self.bone(p, bone, cubes=cubes, **k)
        if see:
            self.glass.add(p)

    def write(self, out, folder='narashi', name=None):
        import json
        old, self.name = self.name, name or self.name
        super().write(out, folder)
        n = self.name
        self.name = old
        e = f'entity/hel_weapons/{n}.entity.json'
        r = f'render_controllers/hel_weapons_{n}.render_controllers.json'
        d, rc = json.loads(out[e]), json.loads(out[r])
        if self.glass:
            d['minecraft:client_entity']['description']['materials']['glass'] = 'entity_alphablend'
            for p in self.glass:
                rc['render_controllers'][f'{S.RID}{n}.{p}']['materials'] = [{'*': 'Material.glass'}]
        out[e], out[r] = S.dumps(d), S.dumps(rc)
        return self


def wob(k=1.):
    """The film's own wobble, as formulas."""
    a = lambda w, z, ph=0.: f'{S.r3(k * z, 4)} * math.sin(v.t * {S.r3(w * RAD)}{" + %s" % S.r3(ph * RAD) if ph else ""})'
    return [f'(1 + {a(.55, .035)} + {a(1.27, .018)})', f'(1 - {a(.55, .035)} - {a(1.1, .012)})', f'(1 + {a(.55, .03, .8)})']


FRAME = 'math.mod(math.floor(v.t / 4), 4)'
FACE = ['0 - q.camera_rotation(0)', '0 - q.camera_rotation(1)', 0]


def stack(*ims):
    w = max(i.shape[1] for i in ims)
    h = sum(i.shape[0] for i in ims)
    H = 1
    while H < h:
        H *= 2
    o = np.zeros((H, w, 4), np.uint8)
    y = 0
    for i in ims:
        o[y:y + i.shape[0], :i.shape[1]] = i
        y += i.shape[0]
    return o


def big(pal, own=False):
    """The Big Bubble. Number: size in 1/100 block (0-999) + 1000 * small bubbles inside (0-8) + 10000 * a digit that changes with
    every feed + 100000 once it is let go. own = her own copy: a window in the middle so she can aim."""
    r = Stay('bigown_' + pal if own else 'big_' + pal, [
        'v.goal = v.q < 1 ? 1 : (v.q - math.floor(v.q / 1000) * 1000) / 100;', 'v.k = math.floor(v.q / 1000) - math.floor(v.q / 10000) * 10;',
        'v.e = math.floor(v.q / 10000) - math.floor(v.q / 100000) * 10;', 'v.l = math.floor(v.q / 100000);',
        'v.s = v.n < 0 ? v.goal : v.s + (v.goal - v.s) * math.min(1, q.delta_time * 14);',
        'v.ft = v.n > 0 && v.e != v.f ? v.t : v.ft;', 'v.f = v.e;', 'v.lt = v.n > 0 && v.l != v.h ? v.t : v.lt;', 'v.h = v.l;',
        'v.u = v.t - v.ft;', 'v.w = v.t - v.lt;', f'v.b = v.u < 12 ? 1 + 0.1 * math.exp(-v.u / 3) * math.sin(v.u * {S.r3(1.3 * RAD)} + {S.r3(.6 * RAD)}) : 1;',
        f'v.c = v.w < 40 ? math.exp(-v.w / 5) * math.cos(v.w * {S.r3(.8 * RAD)}) : 0;'],
        ['v.s = 1;', 'v.f = 0;', 'v.h = 0;', 'v.ft = -99;', 'v.lt = -99;'], (8, 8))
    al = 1.25 if pal == 'g' else 1.
    B = [nfx.ball(16, pal, f, 76, .70 if own else 0) for f in range(4)]
    s_ = [nfx.ball(6, pal, f, 76, 0) for f in range(4)]
    h = B[0].tex[0].shape[0]
    r.part('b', [stack(T.fade(B[f].tex[0], .8 if own else al), s_[f].tex[0]) for f in range(4)], FRAME)
    q = wob(1.2)
    r.bone('b', 'all', turn=FACE if own else None, scale=[f'v.s * v.b * {q[0]} * (1 - 0.22 * v.c)', f'v.s * v.b * {q[1]} * (1 + 0.1 * v.c)', f'v.s * v.b * {q[2]} * (1 + 0.26 * v.c)'])
    sh = shape(B[0], None, 16., True)
    n = len(sh.cubes) // 2
    r.bone('b', 'far', 'all', cubes=sh.cubes[:n])
    if not own:
        for i in range(8):
            a, b = f'(v.t * {S.r3(.13 * (1 + .15 * (i % 3)) * RAD)} + {S.r3(i * 2.4 * RAD % 360)})', f'(v.t * {S.r3(.09 * RAD)} + {S.r3(i * 1.7 * RAD % 360)})'
            r.model('b', f'in{i}', s_[0], dy=h, parent='all', pos=[f'4.16 * math.sin{a} * math.cos{b}', f'3.74 * math.sin{b}', f'4.16 * math.cos{a} * math.cos{b}'],
                    scale=S.r3(.1607 * (.8 + .25 * (i % 3))))
            r.hide('b', f'in{i}', f'v.k > {i}')
    r.bone('b', 'near', 'all', cubes=sh.cubes[n:])
    r.glass.add('b')
    return r


def shield(pal):
    """Bubble Shield, 1 = one block across. Number: how many of its 14 pieces are there (1-14) + 100 * a two-digit counter that goes
    up with every event + 10000 * what it was (1 fed, 2 hit, 3 landed) + 100000 * the way it came from (0-35, tens of degrees)."""
    r = Stay('shield_' + pal, [
        'v.k = math.clamp(v.q - math.floor(v.q / 100) * 100, 1, 14);', 'v.e = math.floor(v.q / 100) - math.floor(v.q / 10000) * 100;',
        'v.w = math.floor(v.q / 10000) - math.floor(v.q / 100000) * 10;', 'v.d = math.floor(v.q / 100000) * 10;',
        'v.et = v.e != v.f ? v.t : v.et;', 'v.f = v.e;', 'v.u = v.t - v.et;',
        f'v.a = v.u < 14 && v.w < 3 ? (v.w == 2 ? 0.3 : 0.055) * math.exp(-v.u / 3.2) * math.cos(v.u * {S.r3(1.15 * RAD)}) : 0;',
        f'v.l = v.u < 24 && v.w == 3 ? 0.46 * math.exp(-v.u / 4.6) * math.cos(v.u * {S.r3(.72 * RAD)}) : 0;'],
        ['v.f = 0;', 'v.et = -99;'], (5, 5))
    ts = [k5.shieldball(n, f, 12, pal).tex[0] for n in range(1, 15) for f in range(4)]
    full = k5.shieldball(14, 0, 12, pal)
    # each of the 14 films has a picture layout of its own: painted anew on the full ball's
    ts = [relay(k5.shieldball(n, f, 12, pal), full) for n in range(1, 15) for f in range(4)]
    r.part('b', ts, f'(v.k - 1) * 4 + {FRAME}')
    q = wob(1.1)
    r.bone('b', 'all', pos=[0, '-8 * v.l', 0], scale=[f'{q[0]} * (1 + 0.62 * v.l)', f'{q[1]} * (1 - v.l)', f'{q[2]} * (1 + 0.62 * v.l)'])
    r.bone('b', 'to', 'all', turn=[0, '0 - v.d', 0], scale=['1 + 0.45 * v.a', '1 + 0.45 * v.a', '1 - v.a'])
    r.model('b', 'ball', full, parent='to', turn=[0, 'v.d', 0])
    return r


def relay(m, full):
    """m's picture moved to where the full ball has its sheets (same sheets, some pixels missing)."""
    o = np.zeros_like(full.tex[0])
    key = lambda b: (tuple(np.round(b['a'], 4)), tuple(np.round(b['b'], 4)), tuple(b['faces']))
    have = {key(b): b for b in m.boxes}
    for b in full.boxes:
        x = have[key(b)]
        for f, (u0, v0, u1, v1) in b['faces'].items():
            a, c, d, e = x['faces'][f]
            o[v0:v1, u0:u1] = m.tex[0][c:e, a:d]
    return o


def hold(pal, own=False):
    """The bubble round an animal or a trapped mob, 1 = one block across; snaps shut. Number: 1 = somebody pushes from inside."""
    r = Stay('holdown_' + pal if own else 'hold_' + pal, [
        f'v.k = v.t < 14 ? 1 + 0.5 * math.exp(-v.t / 1.5) * math.cos(v.t * {S.r3(1.2 * RAD)}) : 1;', 'v.u = v.t - math.floor(v.t / 22) * 22;',
        'v.a = v.q > 0 && v.u < 10 ? 0.17 * math.pow(math.sin(math.min(180, v.u * 18)), 2) : 0;', 'v.d = v.t * 1.6;'], (), (5, 5))
    B = [nfx.ball(12, pal, f, 64 if own else 76, .62 if own else 0) for f in range(4)]
    r.part('b', [b.tex[0] for b in B], FRAME)
    q = wob(1.3)
    r.bone('b', 'all', scale=[f'v.k * {x}' for x in q], turn=FACE if own else None)
    r.bone('b', 'to', 'all', turn=[0, '0 - v.d', 0], scale=['1 - 0.4 * v.a', '1 - 0.4 * v.a', '1 + v.a'])
    r.model('b', 'ball', B[0], parent='to', turn=[0, 'v.d', 0])
    return r


def helmet():
    """Deep Breath: a white bubble round the head of whoever can breathe here."""
    r = Stay('helmet', [f'v.k = v.t < 14 ? 1 + 0.6 * math.exp(-v.t / 1.5) * math.cos(v.t * {S.r3(1.2 * RAD)}) : 1;'], (), (3, 3))
    B = [nfx.ball(12, 'w', f, 76, 0) for f in range(4)]
    r.part('b', [T.fade(b.tex[0], .9) for b in B], FRAME)
    r.model('b', 'ball', B[0], scale=[f'1.0625 * v.k * {x}' for x in wob(1.6)])
    return r


def sun():
    """The ring of her staff opens round the gold bubble. Number: 1 = it rains (the crescent runs round once in 100 ticks)."""
    r = Stay('sun', ['v.r = v.q > 0 && v.rt < 0 ? v.t : v.r;', 'v.rt = v.q > 0 ? math.max(0, v.t - v.r) : -1;',
                     f'v.k = {pw("v.t", [0, 2.5, 5, 7.5], [.45, 1.24, .95, 1.])} * (v.rt > 0 ? 1 + 0.035 * math.sin(v.rt * 36) : 1);',
                     f'v.y = {pw("v.t", [0, 3.5, 6.5, 8.5], [.62, .7, 1.12, 1.])};', 'v.p = v.t * 1.2;', 'v.s = v.t * 3.5;',
                     'v.m = 20 + 360 * math.clamp(v.rt / 100, 0, 1);'], ['v.r = 0;', 'v.rt = -1;'], (6, 6))
    m = k4.sunring()
    r.part('b', [m.tex[0]])
    r.bone('b', 'a', turn=[0, 'v.p', 0])
    r.bone('b', 'tilt', 'a', turn=[30, 0, 0])
    r.bone('b', 'c', 'tilt', turn=[0, '0 - v.p', 0], scale=['v.k', '0.62 * v.k', 'v.k'])
    g = k3.RMAX + 7.
    r.model('b', 'ring', m, 'ring', g, False, parent='c', turn=[0, 'v.s', 0])
    r.model('b', 'rays', m, 'rays', g, False, parent='c', turn=[0, 'v.s', 0], scale=['v.y', 1, 'v.y'])
    r.model('b', 'moon', m, 'moon', g, False, parent='c', turn=[0, '0 - v.m', 0])
    return r


def rain():
    """Under the gold bubble while it rains: the golden circle on the ground, six beams of light, falling threads of gold. Made for
    a circle of 14 blocks. Number: how high the bubble hangs over this ground, units."""
    r = Stay('rain', ['v.g = math.max(32, v.q);', 'v.o = math.min(1, v.t / 8);'], (), (34, 24))
    n = 480
    yy, xx = np.mgrid[0:n, 0:n] - n / 2 + .5
    d, a = np.hypot(xx, yy), np.degrees(np.arctan2(xx, -yy)) % 30
    im = np.zeros((n, n, 4), np.uint8)
    for k, c in (((np.abs(d - 224) < 1.7), 'G3'), ((np.abs(d - 219) < .8), 'G2'), ((d > 224) & (d < 239) & (np.abs(a - 15) * math.pi / 180 * d < (240 - d) * .42), 'G4')):
        im[k] = (*nfx.PALC[c], 255)
    r.part('floor', [im])
    # four quarters: a picture that is mostly empty middle costs a phone more than its few pixels
    r.bone('floor', 'c', pos=[0, .5, 0], turn=[0, 'v.t * -0.6', 0], scale=['v.o', 1, 'v.o'], cubes=[S.cube((0, 0, 0), (n, 0, n), {'up': (0, 0, n, n)})])
    w, h = 32, 64
    beam = np.zeros((h, w, 4), np.uint8)
    for j in range(h):
        half = (.42 + .58 * (1 - j / h) ** 1.) * w / 2 * .5 + w * .25 * (j / h)
        beam[j, [abs(x + .5 - w / 2) < half for x in range(w)]] = (*nfx.PALC['G4'], 61)
    r.part('beam', [beam], show='v.t > 2')
    r.bone('beam', 'all', turn=[0, 'v.t * -1.6', 0], pos=[0, 'v.g', 0])
    for i in range(6):
        far = 205 * (.70, .96)[i % 2]
        r.bone('beam', f'y{i}', 'all', rot=(0, i * 60, 0))
        r.bone('beam', f'b{i}', f'y{i}', turn=[f'math.atan2({S.r3(far - 20)}, v.g)', 0, 0], pos=[0, 0, -20], scale=[1, f'math.sqrt(v.g * v.g + {S.r3((far - 20) ** 2)}) / 100', 1],
               cubes=[S.cube((0, -50, 0), ((66, 44)[i % 2], 100, 0), {'south': (0, 0, w, h), 'north': (0, 0, w, h)})])
    r.glass.add('beam')
    r.part('thread', [np.full((4, 4, 4), (*nfx.PALC['G4'], 255), np.uint8)], show='v.t > 3')
    for i in range(24):
        q = f'(v.t + {S.r3(i * 1.7)}) / 14'
        a, dd = i * 137.5 % 360, math.sqrt((i + .5) / 24) * 215
        r.bone('thread', f't{i}', pos=[S.r3(math.sin(math.radians(a)) * dd), f'v.g * 1.5 * (1 - {q} + math.floor({q}))', S.r3(-math.cos(math.radians(a)) * dd)],
               cubes=[S.cube((0, 6.5, 0), (1.5, 13, 0), {'south': (1, 1, 1, 1)}), S.cube((0, 6.5, 0), (0, 13, 1.5), {'west': (1, 1, 1, 1)})])
    return r


def lift():
    """The lift's column, 2.1 blocks in radius. Number: its height in units + 10000 when it closes."""
    R = ride.CR
    r = Stay('lift', ['v.g = v.q - math.floor(v.q / 10000) * 10000;', 'v.g = v.g < 16 ? 192 : v.g;', 'v.c = v.q > 9999 && v.c < 0 ? v.t : v.c;',
                      'v.o = math.min(1, v.t / 9);', 'v.o = v.o * v.o * (3 - 2 * v.o) * (v.c < 0 ? 1 : math.max(0, 1 - (v.t - v.c) / 14));', 'v.h = v.g * v.o;'],
             ['v.c = -1;'], (8, 30))
    # two ribbons of soap winding up
    for j in range(2):
        tx = ride.lifttex(j, 100)
        r.part(f'rib{j}', [tx])
        r.bone(f'rib{j}', 'all', turn=[0, f'v.t * -5.2 + {180 * j}', 0], scale=[1, 'v.h / 192', 1])
        n = 14
        for i in range(n):
            a0, a1 = [(-(192 * k / n) * .032) for k in (i, i + 1)]
            p, q = [np.array([math.sin(a) * R, 192 * k / n + 1, -math.cos(a) * R]) for a, k in ((a0, i), (a1, i + 1))]
            x = q - p
            y = np.array([0, 1., 0])
            L = np.linalg.norm(x[[0, 2]])
            M = np.stack([x / np.linalg.norm(x), np.cross(np.cross(x, y), x) / np.linalg.norm(np.cross(np.cross(x, y), x)), np.cross(x, y) / np.linalg.norm(np.cross(x, y))], 1)
            if np.linalg.det(M) < 0:
                M[:, 2] *= -1
            u = (i * 9) % 64
            r.bone(f'rib{j}', f's{i}', 'all', pivot=(p + q) / 2, rot=S.euler(M), cubes=[S.cube((0, 0, 0), (np.linalg.norm(x) * 1.04, 6.8, 0), {'south': (u, 0, 18, 8)})])
    hp = T.hoop(12)
    r.part('hoop', [nfx.bandtex('w', 90)])
    for j in range(4):
        y = f'((v.t * 3.6 + {48 * j}) - math.floor((v.t * 3.6 + {48 * j}) / v.g) * v.g)'
        k = S.r3(R / 16)
        r.bone('hoop', f'h{j}', pos=[0, y, 0], turn=[0, f'v.t * -3 - {30 * j}', 0], cubes=hp.cubes,
               scale=[k, f'{y} < v.h ? 0.4 * math.min(1, {y} / 16) * math.clamp((v.g - {y}) / 20, 0, 1) : 0', k])
    lu = nfx.lump(0)
    r.part('foam', [lu.tex[0]])
    for i in range(8):
        a = i * .785 + .2
        r.model('foam', f'l{i}', lu, None, (7, 9.5, 8)[i % 3], False, pivot=(math.sin(a) * R * 1.02, 2, -math.cos(a) * R * 1.02), rot=(0, i * 77 % 360, 0),
                scale=f'math.min(1, v.o * 3) * (1 + 0.08 * math.sin(v.t * 28.6 + {i * 57}))')
    n = 96
    yy, xx = np.mgrid[0:n, 0:n] - n / 2 + .5
    d, a = np.hypot(xx, yy), np.arctan2(xx, yy)
    d = d + 2 * np.sin(a * 5) + 1.2 * np.sin(a * 9 + 1)
    im = np.zeros((n, n, 4), np.uint8)
    for k, c in ((np.abs(d - R - 6) < 1.4, 'W'), (np.abs(d - R - 3.8) < .9, 'LI'), (np.abs(d - R - 8.4) < .8, 'B')):
        im[k] = (*nfx.PALC[c], 255)
    r.part('floor', [im])
    r.bone('floor', 'c', pos=[0, .4, 0], turn=[0, 'v.t * -1.5', 0], scale=['v.o', 1, 'v.o'], cubes=[S.cube((0, 0, 0), (n, 0, n), {'up': (0, 0, n, n)})])
    B = [nfx.ball(6, 'w', f, 76, 0) for f in range(4)]
    r.part('ball', [T.fade(b.tex[0], 1.35) for b in B], FRAME)
    for i in range(12):
        q = nfx.rnd(i, 71)
        sp, off = 4.2 + 1.6 * q.uniform(), i * 16 + q.uniform(0, 40)
        y = f'((v.t * {S.r3(sp)} + {S.r3(off)}) - math.floor((v.t * {S.r3(sp)} + {S.r3(off)}) / v.g) * v.g)'
        a, rr = f'(v.t * {S.r3(.09 * (1 + .3 * (i % 3)) * RAD)} + {S.r3(i * 2.4 * RAD % 360)})', S.r3(R * (.35 + .6 * ((i * .618) % 1)))
        z = S.r3((6.4, 9., 7.4)[i % 3] / 16)
        r.model('ball', f'b{i}', B[0], pos=[f'{rr} * math.sin{a}', f'{y} + 2', f'-{rr} * math.cos{a}'],
                scale=f'{y} < v.h ? {z} * math.min(1, {y} / 20 + 0.4) * math.min(1, (v.g - {y}) / 16 + 0.3) : 0')
    return r


def raft():
    """The cloud they stand on: soft, see-through, 7 blocks across. 0 = its top."""
    r = Stay('raft', ['v.o = math.min(1, v.t / 6);', 'v.o = v.o * v.o * (3 - 2 * v.o) * (1 + 0.12 * math.sin(180 * math.clamp((v.t - 2) / 8, 0, 1)));'], (), (9, 5))
    m = ride.raftmodel()
    r.part('p', [m.tex[0]])
    r.bone('p', 'all', scale=['v.o', 'math.min(1, v.o * 1.3)', 'v.o'])
    for i, (X, Y, Z, *_) in enumerate(ride._cloud()):
        b = f'(1 + 0.035 * math.sin(v.t * {S.r3(.11 * RAD)} + {S.r3(i * 1.7 * RAD % 360)}))'
        r.model('p', f'p{i}', m, f'p{i}', 1., True, False, parent='all', pivot=(X, Y, Z), scale=[b, f'1 / {b}', b],
                pos=None if i < 3 else [f'0.8 * math.sin(v.t * {S.r3(.06 * RAD)} + {S.r3(i * RAD % 360)})', f'0.7 * math.sin(v.t * {S.r3(.08 * RAD)} + {S.r3(i * 2.1 * RAD % 360)})',
                                        f'0.8 * math.cos(v.t * {S.r3(.07 * RAD)} + {S.r3(i * RAD % 360)})'])
    return r


SOAP = 140                                                        # how dense the soap is, 0-255 (Kyle: change only this)


def soap():
    """The soap on a mob (made for a zombie: 32 units tall), 0 = its feet, turned with it. Number: level (1-3) + 10 when it swells
    before it pops + 100 * how tall the mob is for its width, percent (100 = a zombie)."""
    r = Stay('soap', ['v.l = v.q - math.floor(v.q / 10) * 10;', 'v.w = math.floor(v.q / 10) - math.floor(v.q / 100) * 10;', 'v.y = v.q < 100 ? 1 : math.floor(v.q / 100) / 100;',
                      *[f'v.t{i} = v.l < {i} ? -1 : v.t{i} < 0 ? v.t : v.t{i};' for i in (1, 2, 3)], 'v.wt = v.w > 0 ? (v.wt < 0 ? v.t : v.wt) : -1;',
                      'v.g = v.wt < 0 ? 1 : 1 + 0.55 * math.min(1, (v.t - v.wt) / 3);',
                      *[f'v.g{i} = v.t{i} < 0 ? 0 : v.g * math.min(1, (v.t - v.t{i}) / 5 + 0.05) * (1 + 0.3 * math.sin(180 * math.min(1, (v.t - v.t{i}) / 6)));' for i in (1, 2, 3)]],
             [f'v.t{i} = -1;' for i in (1, 2, 3)] + ['v.wt = -1;'], (4, 5))
    a, b = [nfx.soaplump(k, SOAP) for k in range(3)], nfx.soapbelt(SOAP)
    r.part('s', [stack(*[x.tex[0] for x in a], b.tex[0])])
    hs = [0]
    for x in a:
        hs.append(hs[-1] + x.tex[0].shape[0])
    n = 0
    import k2
    r.model('s', 'belt', b, None, 1., True, False, dy=hs[3], pos=[0, '12.6 * v.y', 0], scale=f'0.92 * v.g2 * (1 + 0.03 * math.sin(v.t * 20 + 57))')
    for lv in (1, 3):
        for i, (x, y, z, k) in enumerate(q if len(q) == 4 else (*q, 1.18 if j in (0, 2) else .88) for j, q in enumerate(k2.SOAPL[lv - 1])):
            size = (5.6 if lv == 1 else 6.4) * k
            r.model('s', f'l{lv}_{i}', a[n % 3], None, size, True, False, dy=hs[n % 3], rot=(0, n * 77 % 360, 0), pos=[x, f'{y} * v.y', z],
                    scale=f'v.g{lv} * (1 + 0.06 * math.sin(v.t * 20 + {i * 115}))')
            n += 1
    return r


def ball(eid, d, pal):
    """The plain bubbles (stream, rain drop), 1 = one block across."""
    r = Stay('ball', (), (), (3, 3))
    B = [nfx.ball(d, pal, f, 76, 0) for f in range(4)]
    r.part('b', [T.fade(b.tex[0], 1.3 if pal == 'w' else 1.) for b in B], FRAME)
    g = 'math.min(1, 0.42 + v.t * 0.24) * ' if d == 6 else ''
    q = [f'{g}(1 + 0.05 * math.sin(v.t * 57))', f'{g}(1 - 0.05 * math.sin(v.t * 57))', g[:-3] or 1]
    r.model('b', 'ball', B[0], scale=q)
    r.name = eid if eid == 'nara_air' else f'{eid}_{pal}'
    return r


def rigs():
    """identifier's last part -> rig"""
    o = [big(p, w) for p in 'nsg' for w in (False, True)] + [shield(p) for p in 'ns'] + [hold(p, w) for p in 'ns' for w in (False, True)]
    o += [helmet(), sun(), rain(), lift(), raft(), soap()] + [ball('bubble3d', 6, p) for p in 'nsgw'] + [ball('orb3d', 16, p) for p in 'nsg'] + [ball('nara_air', 6, 'w')]
    return {r.name: r for r in o}


def ride_bubble():
    """Her ride bubble: the very same pixels in 366 sheets instead of 3,708 (its movement, make_ride3d.animation, stays). Order: the
    film's far wall, what is in it, its near wall."""
    m = ride.ridemodel()
    h, w = m.tex[0].shape[:2]
    X = T.X
    D = lambda: X.D(m, sc=1., off=(0, -10.5, 0))
    get = lambda d: {b['name']: b for b in X.geo_json('geometry.hel_weapons.ride_bubble', [d], w, h, vb=(5, 5, (0, 0, 0)))['minecraft:geometry'][0]['bones']}
    one, two = get(D()), get(X.twosided(D()))
    far = [{**c, 'uv': {f: u for f, u in c['uv'].items() if f not in o['uv']}} for c, o in zip(two['film']['cubes'], one['film']['cubes'])]
    # the root hangs in her seat, so she never bobs off it
    root = {**one['root'], 'pivot': [0, 0, 0]}
    bones = [root, {**one['film'], 'cubes': far}, one['foam'], one['beads'], {**one['film'], 'name': 'film_near', 'parent': 'film'}]
    g = X.geo_json('geometry.hel_weapons.ride_bubble', [], w, h, vb=(5, 5, (0, 0, 0)))
    g['minecraft:geometry'][0]['bones'] = bones
    return g, m.tex[0], bones


def share(out):
    """The same picture is packed once: many effects use the same shards and hoops."""
    import json
    T_ = 'textures/entity/hel_weapons/narashi/'
    first, to = {}, {}
    for p in sorted(p for p in out if p.startswith(T_ + 'nara_') or p.startswith(T_ + 'bubble3d') or p.startswith(T_ + 'orb3d')):
        q = first.setdefault(out[p], p)
        if q != p:
            to[p[:-4]] = q[:-4]
    for p in [p for p in out if p.startswith('entity/')]:
        if b'hel_weapons/narashi/' in out[p]:
            d = json.loads(out[p])
            x = d['minecraft:client_entity']['description']['textures']
            d['minecraft:client_entity']['description']['textures'] = {k: to.get(v, v) for k, v in x.items()}
            out[p] = S.dumps(d)
    for p in to:
        del out[p + '.png']


# what comes out of her staff by itself: on her own screen only from outside; in her own view own.py draws it
HERS = ('trail_0', 'trail_1', 'slam', 'hiccup', 'puff', 'blown')


def _one(n):
    out = {}
    if n in RIGS():
        r = RIGS()[n].write(out)
        return n, out, (sum(r.faces(p) for p in r.parts), sum(len(p['bones']) for p in r.parts.values()), 0)
    fn, life, floor, pitch = (tuple(shots()[n]) + (0, False))[:4]
    e = Effect(n, fn, life, floor, pitch=pitch, bounds=(18, 14) if floor > 60 else (6, 6)).write(out)
    if n in HERS:
        T.not_in_her_eyes(out, e.name)
    return n, out, (max(e.drawn(t) for t in np.arange(0, life, .5)), e.bones, life)


_rigs = {}


def RIGS():
    if not _rigs:
        _rigs.update(rigs())
    return _rigs


def _made(cache, workers):
    """All of them, from the last time if nothing they are made of has changed. -> ({path: bytes}, count)"""
    import hashlib
    import pickle
    from concurrent.futures import ProcessPoolExecutor
    from pathlib import Path
    here = Path(__file__).resolve().parent
    h = hashlib.sha256()
    for f in [here / 'fx.py', here / 'tape.py', here / 'clips.py', *sorted((here / 'film').glob('*.py')), here.parent / 'scythe_v2/core.py', here.parent / 'scythe_v2/rig.py', here.parent / 'make_ride3d.py']:
        h.update(f.read_bytes())
    p = Path(cache) / 'narashi-fx.pickle' if cache else None
    if p and p.exists():
        k, *got = pickle.loads(p.read_bytes())
        if k == h.digest():
            return got
    new, count = {}, {}
    new['rings'] = clips.rings().encode()
    with ProcessPoolExecutor(workers) as ex:
        for n, out, c in ex.map(_one, [*shots(), *RIGS()], chunksize=3):
            new.update(out)
            count[n if n in RIGS() else 'nara_' + n] = c
    if p:
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(pickle.dumps((h.digest(), new, count)))
    return new, count


def build(bedrock, cache=None, workers=8):
    """Writes all of them. -> {name: (faces at the peak, bones, ticks)}"""
    for p in [p for p in bedrock if p.split('/')[-1].startswith(('bubble3d', 'orb3d')) or 'narashi_bubble3d' in p or 'narashi_orb3d' in p]:
        del bedrock[p]                                            # the old bubbles
    new, count = _made(cache, workers)
    new = dict(new)
    count['rings'] = new.pop('rings').decode()
    bedrock.update(new)
    share(bedrock)
    g, tex, _ = ride_bubble()
    bedrock['models/entity/hel_weapons/maw/ride_bubble.geo.json'] = S.dumps(g)
    bedrock['textures/entity/hel_weapons/maw/ride_bubble.png'] = S.png(tex)
    return count


if __name__ == '__main__':
    out = {}
    for k, v in build(out).items():
        print(k, *v)
    print(len(out), 'files', sum(map(len, out.values())) // 1024, 'kB')
