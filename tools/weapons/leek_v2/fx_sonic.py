"""Skill 4, Sonic Speed: what every landing sets off, the tail of stave lines, the sound barrier (film 4)."""
import functools
import math

import numpy as np

from fx_note import Rig  # first: it sets the paths
from fx_note import cube, pal_u, PALROW
from record import PAL, Take
from clips import LS  # noqa: F401
import fx
import pose
import s4

EYE = np.array([0, 25.9, 0])
TAKES = {}
far = lambda r: lambda P: np.linalg.norm(P - EYE, axis=1) > r


def add(n, draw, a, b, span, thin=1., **k):
    TAKES[n] = lambda light: Take('v2_' + n, draw, a, b, span, light=light, thinner=thin if light else 1, **k)


# ---------------------------------------------------------------- landings

def burst(i):
    """The landing with this number: film code, with him in the middle. Sizes between are drawn scaled."""
    b = s4.bonus(i)
    k, r, c = b / 1.17, s4.R_(i), np.zeros(3)

    def go(s, q):
        u = 1 - (1 - fx.C1(q / 5.5)) ** 2.4
        s.ring(0, 0, max(4, r * u), 3 + 5 * k, keep=1 - fx.C1((q - 3.5) / 5), wob=3, seed=i)
        s.ring(0, 0, max(3, r * u * .62), 2 + 2.5 * k, ('h', 't', 'd'), keep=1 - fx.C1((q - 2) / 5), seed=i + 4)
        if k > .3 and q < 8:
            fx.circle(s, c, q * 2, r * u * .9, 1, 1 if i % 2 else -1, (1 - fx.C1((q - 2) / 5)) * .9)
        fx.chunks(s, q, c + [0, 3, 0], int(14 + 44 * k), 3.2 + 4.6 * k, 9 + 4 * k, ('w', 'h', 't', 't', 'p', 'd'), 1.3 + .7 * k, .16, .8, seed=i)
        fx.dirt(s, q, c + [0, 1, 0], int(8 + 26 * k), 2.6 + 2.6 * k, 12, 1.7 + .7 * k, seed=i + 30, spread=6 + 8 * k)
        if q < 5.5:
            m = 2 + int(round(6 * k))
            for j in range(m):
                a = j * 2 * math.pi / m + i
                d0 = r * .25 + q * r * .10
                x = np.array([math.cos(a), 0, math.sin(a)])
                fx.bolt(s, c + x * d0 + [0, 4, 0], c + x * (d0 + r * .42 * (1 - q / 8)) + [0, 3 + 4 * k, 0], int(q / 1.2) * 9 + j, (.8 + .9 * k) * (1 - q / 7))
        if q < 11 and k > .2:
            m = int(12 + 14 * k)
            H = np.array([(2 + 8 * k) * math.exp(-q / 3.2) * (.55 + .45 * math.sin(j * 2.4 + i)) for j in range(m)])
            fx.eqbars(s, c, r * (.35 + .6 * u), m, H, w=3 + 2 * k)
        fx.notes_(s, [(('8t', '8p', '2t', '8w')[j % 4], c + [math.cos(j * 2.4 + i) * r * .5 * u, 4 + q * 3.2 - .13 * q * q, math.sin(j * 2.4 + i) * r * .5 * u],
                       q * 20 + j * 70, .62 * fx.C1((13 - q) / 5)) for j in range(int(3 + 6 * k))])
    return go


def step(s, t):
    """A landing before the speed begins."""
    s.ring(0, 0, 5 + t * 3, 1.5, ('t', 'd'), keep=1 - fx.C1((t - 1) / 4))
    fx.dirt(s, t, (0, 1, 0), 5, 2, 8, 1.4, seed=1)


def barrier(s, q, few=False):
    """Three hoops of pixels he has flown through."""
    for j in range(3):
        rr = (16 + q * (11 - 3 * j)) * min(1, .4 + q)
        m = int((24 + rr * .9) * (.5 if few else 1))
        a = np.arange(m) * 2 * np.pi / m + j
        P = np.stack([np.cos(a) * rr, 16 + np.sin(a) * rr, np.full(m, -10 - 26 * j - q * 3)], 1)
        n = np.arange(m)
        kp = (P[:, 1] > .5) & (n * .618034 % 1 > fx.C1((q - 4) / 9))
        fx.cubes(s, P[kp], (2.6 - .5 * j) * (1 - q / 22), ('w', 'h', 't')[j], fx.Ry(q * 9), 1., (1.5, 1.5, 2.2) if few else (1, 1, 2.2))


def brake(s, t):
    for j in range(4):
        fx.dirt(s, t - j * 1.6, (0, 1, -3 - 4 * j), 9, 3., 10, 1.8, seed=j + 90, spread=4)


# ---------------------------------------------------------------- the leek's own trail in every hop

@functools.lru_cache(None)
def solved(name):
    fn, form, q, lp = s4.CL[name]
    return pose.solve(fn(), form=form, loop=False, Q=q())


def swing(name, n):
    """n = the landing the hop began at: how fast he is says how far behind him the trail hangs."""
    b = s4.bonus(n)
    v, age = 16 * .285 * (1 + b), 1.5 + 2.4 * b / 1.17
    y = lambda q: float(np.interp(q, range(13), s4.Hh)) * 16

    def go(s, t):
        def leek(q):
            R, p = pose.at(solved(name), q)[0]['leek']
            return R, p + [0, y(q) - y(t), v * (t - q)]
        if t > .2:
            fx.trail(s, None, t, min(age, t), 20, 37, seed=6, fr=leek)
    return go


# ---------------------------------------------------------------- the tail: a piece of stave where he has just been

LEVEL = ((7., 5), (9.5, 8), (13., 12))                           # how high the five lines stand, ticks it stays: slow, fast, flat out


class Tail(Rig):
    """variant = phase (1 + level + 3 * which bolts), pitch, length in pixels: from here back to where he was. Java's models are 16 long."""

    def __init__(self, light):
        super().__init__('v2_leek_tail', bounds=(30, 20))
        self.t0, self.t1, self.ts = 0, 12, (3.,)
        self.pre += ['v.n = math.max(0, v.p - 1);', 'v.lv = math.mod(v.n, 3);', 'v.sd = math.floor(v.n / 3);',
                     'v.lf = v.lv == 0 ? 5 : (v.lv == 1 ? 8 : 12);', 'v.gone = (v.t - v.lf * 0.55) / (v.lf * 0.45);']
        self.part('line', [PALROW], show='v.t < v.lf')
        self.bone('line', 'aim', turn=['0 - v.a', 0, 0])
        self.bone('line', 'len', 'aim', rot=(0, 0, 24), scale=['v.lv == 0 ? 0.54 : (v.lv == 1 ? 0.73 : 1)'] * 2 + ['math.max(1, v.goal) / 16'])
        r = np.random.default_rng(4)
        for j in range(5):
            y, c = (j - 2) * 3.1, 'h' if j % 2 == 0 else 't'
            u = pal_u(c)
            for i, z in enumerate((2, 6, 10, 14)):                # each line in four bits: they go one after another, the tail end first
                n = f'l{j}{i}'
                w = .75
                a, b = ({'west': u}, {'up': u}) if light else ({'west': u, 'east': u}, {'up': u, 'down': u})
                self.bone('line', n, 'len', cubes=[cube((0, y, z), (0, w, 4), a), cube((0, y, z), (w, 0, 4), b)])
                self.hide('line', n, f'v.gone < {.1 + .75 * (.35 * (3 - i) / 3 + .65 * r.random()):.2f}')
        self.bone('line', 'bar', 'len', cubes=[cube((0, 0, .5), (.8, 13.2, .8), {s: pal_u('w') for s in ('west', 'east', 'south', 'north')})])
        self.hide('line', 'bar', 'v.sd == 0 && v.gone < 0.3')
        self.part('bolt', [PALROW], show='v.t < v.lf')            # lightning beside it, now here, now there
        self.bone('bolt', 'aim', turn=['0 - v.a', 0, 0])
        for sd in range(2):
            for k in range(3):
                n = f'b{sd}{k}'
                self.bone('bolt', n, 'aim', scale='v.lv == 0 ? 0.6 : (v.lv == 1 ? 0.85 : 1.1)')
                self.hide('bolt', f'{n}_*', f'v.sd == {sd} && math.floor(v.t / 1.5) == {k * 2 + sd}')
                g = np.random.default_rng(11 + sd * 5 + k)
                m = 6
                P = np.stack([g.uniform(-7, 7) + g.uniform(-3.4, 3.4, m + 1), g.uniform(-8, 9) + g.uniform(-3.4, 3.4, m + 1), np.linspace(-2, 32, m + 1)], 1)
                for i in range(m):
                    d = P[i + 1] - P[i]
                    L = np.linalg.norm(d)
                    rx, ry = -np.degrees(np.arcsin(d[1] / L)), np.degrees(np.arctan2(d[0], d[2]))
                    u = pal_u('w' if i % 2 == 0 else 'h' if i % 3 else 'p')
                    f = [cube((0, 0, 0), (1.1, .9, L + .8), {s: u for s in (('west', 'east', 'up') if light else ('west', 'east', 'up', 'down', 'north', 'south'))})]
                    self.bone('bolt', f'{n}_{i}', n, pivot=(P[i] + P[i + 1]) / 2, rot=(rx, ry, 0), cubes=f)

    def entity(self):
        return self

    def drawn(self, t):
        return self.faces('line') + self.faces('bolt') // 6


class Rush(Rig):
    """His own view at speed: short lines and nothing else, rushing past at the edges. variant's phase: 1 = fast, 2 = flat out."""

    def __init__(self, light):
        super().__init__('v2_leek_rush', bounds=(30, 20))
        self.t0, self.t1, self.ts = 0, 12, (1.,)
        self.part('l', [PALROW], show='v.p > 0')
        g = np.random.default_rng(8)
        for j in range(20):
            a, rr, off = j * 2.39996 + g.uniform(-.2, .2), g.uniform(42, 62), j * .37 % 1
            x, y = math.cos(a) * rr * 1.35, 25.9 + math.sin(a) * rr * .8
            if y < 2:                                             # under the ground: over it instead, further out
                x, y = math.copysign(max(abs(x), 48), x or 1), 3 + g.uniform(0, 8)
            u = pal_u(('h', 't', 'w', 't', 'p')[j % 5])
            self.bone('l', f'q{j}', pivot=(0, 25.9, 0), pos=[0, 0, f'0 - 150 + 190 * math.mod(v.t / 3 + {off:.3f}, 1)'], scale=[1, 1, 'v.p == 1 ? 26 : 46'],
                      turn=[0, 0, f'math.mod(math.floor(v.t / 3 + {off:.3f}), 4) * 97'])   # somewhere else each time it comes by
            self.bone('l', f'r{j}', f'q{j}', cubes=[cube((x, y, 0), (.8, .8, 1), {s: u for s in ('west' if x > 0 else 'east', 'down' if y > 26 else 'up', 'south')})])
            if j >= 11:
                self.hide('l', f'r{j}', 'v.p == 2')

    def entity(self):
        return self

    def drawn(self, t):
        return self.faces('l')


for _n, _i, _s, _t in (('leek_boom1', 4, 72, .8), ('leek_boom2', 7, 100, .7), ('leek_boom3', 11, 144, .5)):
    add(_n, burst(_i), 0, 16, _s, _t)
    add(_n + '_me', burst(_i), 0, 16, _s, _t, keep=far(24))
add('leek_step', step, 0, 10, 48)
TAKES['leek_barrier'] = lambda light: Take('v2_leek_barrier', functools.partial(barrier, few=light), 0, 14, 8, bounds=(24, 20), light=light)
add('leek_brake', brake, 0, 17, 8)
for _n, _i in (('1_r', 2), ('1_l', 2), ('2_r', 6), ('2_l', 6), ('3_r', 11), ('3_l', 11)):
    add('leek_hop' + _n, swing('sonic_hop' + _n, _i), 0, 12, 8)
add('leek_flip', swing('sonic_flip', 11), 0, 12, 8)
TAKES['leek_tail'] = Tail
TAKES['leek_rush'] = Rush
