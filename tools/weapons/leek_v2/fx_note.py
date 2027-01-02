"""Skill 3, Note Bullets: the note that flies, and what happens about him while he fires (film 3)."""
import functools
import math
import sys

import numpy as np

from record import FC, PAL, SC, Take, note  # first: it sets the paths
from clips import LS
import fx
import pose
import s3

_film, sys.modules['core'] = sys.modules['core'], SC              # rig.py is the scythe's and wants the scythe's core
from rig import Rig  # noqa: E402
sys.modules['core'] = _film

cube = SC.cube
V = s3.V                                                          # units a tick the server's note flies (1.95 blocks)
KINDS = ('8t', '2t', '8w', '8p', '4t')
# where a note is born, seen from the server's line (x right, y up, z ahead is -): Quaver's beak, his own Quaver, the leek's tip under him
# (twice: others, himself), the leek's end behind him
BORN = ((.5, 10.5, -2.2), (13.3, -3.1, -27.1), (2.3, 9.9, -19.7), (8.5, -7., -20.), (0., 0., -5.))
JOIN, RANGE = 2.2, 20                                             # ticks until it is on that line / that it lives
TAKES = {}
PALROW = np.repeat(np.array([[(*c, 255) for c in PAL]], np.uint8), 2, 0)      # every colour of the films, one texel each


def pal_u(c):
    return FC.PALK.index(c) + .25, .5, .5, 1


# ---------------------------------------------------------------- the note, moved by formulas: variant = 1 + kind + 10 * where, pitch

class Note(Rig):
    """The note with its five short stave lines and the crown of pixels it is born in. length 1 = it does not fly (Java's models: there
    the plugin moves it)."""

    def __init__(self, light):
        super().__init__('v2_leek_note', bounds=(90, 90))
        self.t0, self.t1, self.ts = 0, RANGE, (1.,)
        pal, pick = PALROW, pal_u
        at = lambda i: 'v.wh == 4 ? {} : (v.wh == 3 ? {} : (v.wh == 2 ? {} : (v.wh == 1 ? {} : {})))'.format(*(f'{BORN[k][i]:g}' for k in (4, 3, 2, 1, 0)))
        self.pre += ['v.n = math.max(0, v.p - 1);', 'v.wh = math.floor(v.n / 10);', 'v.kd = v.n - v.wh * 10;', f'v.w = math.clamp(v.t / {JOIN}, 0, 1);',
                     'v.w = v.w * v.w * (3 - 2 * v.w);', f'v.x = ({at(0)}) * (1 - v.w);', f'v.y = ({at(1)}) * (1 - v.w);',
                     f'v.z = v.goal == 1 && v.t >= 2 ? 0 : (({at(2)}) - {V * .8:g} * v.t) * (1 - v.w) - math.max(9.6, {V:g} * v.t) * v.w;',
                     'v.s = 0.62 * math.min(1, 0.4 + v.t);', f'v.l = {V:g} * math.min(v.t, 1.5) - 3.5;',
                     # his own: the lines end where the note was born, else they come past his eye as thick beams
                     f'v.l = (v.wh == 1 || v.wh == 3) && v.t < 2 ? math.min(v.l, ({at(2)}) - v.z - 6) : v.l;']
        aim = dict(turn=['0 - v.a', 0, 0])
        for i, k in enumerate(KINDS):
            sh = note(k, light)
            p = f'n{i}'
            self.part(p, [sh.tex], show=f'v.kd == {i}')
            self.bone(p, 'aim', **aim)
            self.bone(p, 'go', 'aim', pos=['v.x', 'v.y', 'v.z'], scale='v.s', turn=[0, f'90 + 18 * math.sin((v.t * 2 + {i}) * 57.3)', 0])
            self.bone(p, 'q', 'go', cubes=sh.cubes)
        self.part('line', [pal], show='v.t > 0.4')
        self.bone('line', 'aim', **aim)
        self.bone('line', 'go', 'aim', pos=['v.x', 'v.y', 'v.z + 3.5'], scale=[1, 1, 'math.max(0.1, v.l)'])
        for j, c in enumerate('htwth'):
            u, y = pick(c), (j - 2) * 1.15
            w = .5 if light else .4
            f = [cube((0, y, .5), (0, w, 1), {'west': u}), cube((0, y, .5), (w, 0, 1), {'up': u})] if light else \
                [cube((0, y, .5), (w, w, 1), {s: u for s in ('west', 'east', 'up', 'down')})]
            self.bone('line', f'l{j}', 'go', cubes=f)
        self.part('crown', [pal], show='v.t < 1.6')
        self.bone('crown', 'aim', **aim)
        self.bone('crown', 'go', 'aim', pos=[at(0), at(1), f'({at(2)}) - 3'])
        for j in range(5):                                         # thrown outwards and ahead
            for n, c, when in (('a', 'w', 'v.t < 0.6'), ('b', 'h' if j % 2 else 'p', 'v.t >= 0.6')):
                u = pick(c)
                self.bone('crown', f'{n}{j}', 'go', rot=(0, 0, j * 72.))
                self.bone('crown', f'{n}{j}_o', f'{n}{j}', pos=[0, '1.5 + v.t * 3', 0])
                self.bone('crown', f'{n}{j}_s', f'{n}{j}_o', scale=[1, '2 + v.t * 1.5', 1])
                self.bone('crown', f'{n}{j}_t', f'{n}{j}_s', rot=(-50., 0, 0),
                          cubes=[cube((0, .7, 0), (.9, 1.5, .3), {s: u for s in (('south', 'north') if light else ('south', 'north', 'west', 'east'))})])
                self.hide('crown', f'{n}{j}_t', when)

    def entity(self):
        return self

    def drawn(self, t):
        return self.faces('n0') + self.faces('line') + self.faces('crown') // 2


# ---------------------------------------------------------------- the rest, from the film's own drawing

@functools.lru_cache(None)
def solved(name):
    fn, form, q, lp = s3.CL[name]
    return pose.solve(fn(), form=form, loop=bool(lp), Q=q())


def tap(name, seed):
    def go(s, t):
        if 0 < t < 3.2:
            fx.trail(s, solved(name), t, min(2.2, t), 25, 33, seed=seed)
    return go


def pop(ground):
    def go(s, t):
        fx.chunks(s, t, (0, 0, 0), 9, 3.0, 7, ('w', 'h', 't', 'p'), 1.3, .14, .9, seed=50, floor=ground)
        if ground:
            s.ring(0, 0, 3 + t * 3, 1.6, ('h', 't'), keep=1 - fx.C1((t - 1) / 5), seed=3)
    return go


def pulse(s, t):
    """A ring from under his feet with every shot."""
    for k in (0, 3):
        q = t % 3 + k
        if q < 5:
            s.ring(0, 0, 7 + q * 5, 1.5, ('h', 't'), keep=1 - fx.C1((q - 1.5) / 3.5), seed=int((t - q) // 3) % 13 % 7)


def bars(part):
    """The stage: an equalizer round him that keeps time; the film's, on whole rounds of 39 ticks."""
    w = 2 * np.pi / 39

    def go(s, t):
        k = fx.C1(t / 8) if part == 'in' else fx.C1((5 - t) / 5) if part == 'off' else 1.
        T = t
        n = 20
        H = np.array([k * (1.2 + 3.2 * (.5 + .5 * math.sin(T * 7 * w + i * 2.3)) * math.exp(-(T % 3) / 3) + 1.2 * math.sin(T * 3 * w + i)) for i in range(n)])
        fx.eqbars(s, (0, 0, 0), 34, n, np.maximum(H, 0), w=4)
    return go


def chord(s, t):
    """The last chord goes up into the sky."""
    q = t
    if 0 < q < 14:
        fx.notes_(s, [(('8t', '2t', '8p', '4w')[i % 4], [math.cos(i * 1.05) * q * 3, 34 + q * 2.6 - .09 * q * q, math.sin(i * 1.05) * q * 3], q * 18 + i * 60,
                       .6 * fx.C1((14 - q) / 5)) for i in range(6)])


def lift(s, t):
    """The first shots of the rocket dig into the ground."""
    for i in range(3):
        fx.dirt(s, t - 3 * i - .6, (0, 1, 0), 6, 2.6, 11, 1.7, seed=9 + 3 * i, spread=5)


def land(s, t):
    fx.chunks(s, t, (0, 0, 0), 14, 2.6, 9, ('h', 't', 'dust', 'w'), 1.4, .12, .4, seed=2)
    s.ring(0, 0, 5 + t * 4, 2, keep=1 - fx.C1((t - 1) / 5))


def parasol(s, t):
    """Sparks climb off the open leaves while he sinks (starts full: 12 ticks in)."""
    W = pose.at(solved('note_jet_out'), 11.)[0]
    R, p = W['leek']
    fx.rising(s, p + R @ np.array([0, 14 * LS, 0]) - [0, 6 * LS, 0], t + 12, rate=.9, r=9, h=20, life=12)


def dig(s, t):
    """The wall throws him back: his heels throw up earth, five times."""
    for k in range(5):
        fx.dirt(s, t - 3 * k, (2, .8, -5), 7, 2.2, 9, 1.5, seed=8 + 3 * k, spread=3)


def crush(s, t):
    fx.chunks(s, t, (0, 0, 0), 8, 2.6, 9, ('stone', 'stone2', 'h'), 1.6, .2, .8, seed=8, glow=0., floor=False)


def skid(s, t):
    """Half a block of the two lines his heels leave."""
    k, X, Z = s.area(0, 0, 8)
    m = (np.abs(np.abs(X) - 3) < 1.3) & (np.abs(Z) < 4.6) & (fx.rnd(5).random(X.shape) > .25 + .75 * fx.C1((t - 12) / 8))
    s.put(k, m, 'dirt2')


def add(n, draw, a, b, span, **k):
    TAKES[n] = lambda light: Take('v2_' + n, draw, a, b, span, light=light, **k)


TAKES['leek_note'] = Note
add('leek_tap_a', tap('note_tap_a', 0), 0, 4, 8)
add('leek_tap_b', tap('note_tap_b', 1), 0, 4, 8)
add('leek_pop', pop(False), 0, 9, 8)
add('leek_pop_g', pop(True), 0, 9, 32)
add('leek_pulse', pulse, 0, 39, 48)
add('leek_bars_in', bars('in'), 0, 39, 48)
add('leek_bars', bars('on'), 0, 39, 48)
add('leek_bars_off', bars('off'), 0, 5, 48)
add('leek_chord', chord, 0, 14, 8)
add('leek_lift', lift, 0, 21, 8)
add('leek_land', land, 0, 12, 64)
add('leek_parasol', parasol, 0, 39, 8)
add('leek_dig', dig, 0, 24, 8)
add('leek_crush', crush, 0, 12, 8)
add('leek_skid', skid, 0, 20, 8)
