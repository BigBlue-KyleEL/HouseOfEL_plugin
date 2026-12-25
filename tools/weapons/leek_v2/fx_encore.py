"""Skill 7, the hidden ones (film 7). Leek Pearl: the leek flies like a javelin with Quaver on its back, sticks in the ground and is pulled
out like a carrot. Encore: seven bells, seven poses, a stage; whoever is frozen gets a pause sign."""
import functools
import math

import numpy as np

from fx_note import Rig  # first: it sets the paths
from fx_note import cube
from record import Take, note
from clips import BIG, LS
import art
import fx
import held
import pose
import s7

EYE = np.array([0, 25.9, 0])
TAKES = {}
far = lambda r: lambda P: np.linalg.norm(P - EYE, axis=1) > r
s7.number = lambda *a, **k: None                                  # the 39 over the stage is an effect of its own, see big()
s7.ZL = 0.                                                        # the film's landing lay down the road; here it is where he is
G = lambda k: s7.G()[k]


# ---------------------------------------------------------------- Leek Pearl

ROUND = 16                                                        # ticks of one turn of the javelin: everything on it keeps to that


class Pearl(Rig):
    """The leek in the air. variant = 1, pitch, (nothing): the plugin moves and turns it along the pearl's way."""

    def __init__(self, light):
        super().__init__('v2_leek_pearl', bounds=(12, 10))
        self.t0, self.t1, self.ts = 0, ROUND, (3.,)
        w = 360 / ROUND                                           # degrees a tick
        sin = lambda k, a=0.: f'math.sin((v.t * {k} + {a}) * {w})'
        self.pre += ['v.pi = 0 - v.a;']                           # + = up
        m, q = art.get('leek'), art.get('quaver')
        self.part('l', [m.tex[0]])
        self.bone('l', 'aim', turn=['v.pi', 0, 0])
        self.bone('l', 'wob', 'aim', turn=[f'2.5 * {sin(4)}', f'3 * {sin(5)}', 0])
        self.bone('l', 'lie', 'wob', rot=(-90, 0, 0))             # its tip ahead
        self.bone('l', 'roll', 'lie', turn=[0, f'v.t * {w}', 0])
        qs = held.quads('leek')
        for b in m.bn:
            pv = m.bones[b][1]
            i = int(b[4]) if b.startswith('leaf') else -1
            self.bone('l', b, 'roll' if b == 'leek' else 'leek', pivot=pv, cubes=[self.quad(x, pv) for x in qs.get(b, ())],
                      **(dict(turn=[f'0 - 20 - 6 * {sin(4, i)}', 0, f'6 * {sin(5, i)}']) if i >= 0 else {}))
        self.part('q', [q.tex[0]])
        self.bone('q', 'aim', turn=['v.pi', 0, 0])
        self.bone('q', 'sit', 'aim', pos=[0, 1.9 * LS, -5 * LS])
        self.bone('q', 'up', 'sit', turn=[f'0 - v.pi * 0.2', 0, f'9 * {sin(3)}'], scale=BIG)
        qq = held.quads('quaver')
        act = {'q_wing_r': [0, 0, f'55 + 40 * {sin(6)}'], 'q_wing_l': [0, 0, f'0 - 55 - 40 * {sin(6)}'], 'q_beak': [-34, 0, 0], 'q_stem': [-22, 0, f'4.5 * {sin(5)}'],
               'q_flag': [-50, 0, f'10 * {sin(5)}'], 'q_body': [f'0 - 12 + 8 * {sin(4)}', 0, f'10 * {sin(3)}']}
        for b in q.bn:
            p, pv = q.bones[b][0], q.bones[b][1]
            self.bone('q', f'x{b}', f'x{p}' if p else 'up', pivot=pv, cubes=[self.quad(x, pv) for x in qq.get(b, ())], **(dict(turn=act[b]) if b in act else {}))
        for i, k in enumerate(('8t', '8p', '2t', '8w')[:2 if light else 4]):       # notes tumbling along behind
            sh = note(k, light)
            self.part(f'n{i}', [sh.tex])
            self.bone(f'n{i}', 'aim', turn=['v.pi', 0, 0])
            self.bone(f'n{i}', 'at', 'aim', pos=[f'4 * {sin(1, i * 2.2)} * 1.4', f'5 * {sin(2, i * 1.9)}', f'{34 + i * 24} + 6 * {sin(1, i)}'], scale=f'math.min(1, v.t / {3 + i * 2}) * {.42 * (1 - i / 7):.3f}',
                      turn=[0, f'v.t * {w} + {i * 40}', 0], cubes=sh.cubes)

    @staticmethod
    def quad(q, pv):
        P, U, f = q
        d = U[3] - U[0]
        c = cube(P.mean(0) - pv, P.max(0) - P.min(0), {f: (U[0][0], U[0][1], d[0], d[1])})
        c['uv'] = {f: {a: [round(float(x), 3) for x in b] for a, b in c['uv'][f].items()}}
        return c

    def entity(self):
        return self

    def drawn(self, t):
        return sum(self.faces(p) for p in self.parts)


def toss(s, q):
    fx.chunks(s, q, (4, 30, -14), 16, 3, 8, ('w', 'h', 't', 'p'), 1.4, .1, .6, seed=3)
    if q < 7:
        s.ring(0, 0, 6 + q * 4, 2, keep=1 - fx.C1((q - 1.5) / 4))


def landed(z0, others):
    def go(s, q):
        s7.landfx(s, q, z0)
        if others and 15 < q < 18.5:
            fx.trail(s, G('land'), q, min(2.4, q - 15), 14, 33, seed=3)
    return go


# ---------------------------------------------------------------- Encore

def stage(own):
    def go(s, q):
        s7.burst(s, q, own)
        if not own and q < 21:                                    # every bell sends a ring out from under him
            u = q % 3
            s.ring(0, 0, 8 + u * 5, 2, ('w', 'h', 'p'), keep=1 - fx.C1((u - 1) / 2), seed=int(q // 3))
    return go


def frozen(s, t):
    """Round the head of whoever has to listen: three notes and a pause sign. One round is 39 ticks; the origin is the top of the head."""
    w = 2 * math.pi / 39
    fx.notes_(s, [(('8t', '8w', '8p')[j], [math.cos(t * w + j * 2.09) * 9, 1.2 * math.sin(2 * t * w + j), math.sin(t * w + j * 2.09) * 9], t * 360 / 39 + j * 90, .34) for j in range(3)])
    P = np.array([[x * 3.45 / 2 + x * .6, 10., 0] for x in (-1, 1)])
    fx.cubes(s, P, 1., 'h', fx.Ry(t * 360 / 39), stretch=(2.3, 7 * 1.15, 1.15))


def held_ring(s, t):
    """The ring under it."""
    s.ring(0, 0, 9.5, 1.6, ('w', 't'), seed=1)


def tally(n):
    """The last two hits before it are counted over his head."""
    def go(s, t):
        fx.number(s, n, (0, 56, 0), 0, 1.7, col='w', col2='h', keep=fx.C1((8 - t) / 2))
    return go


def big(s, q):
    """39 over the stage; turned to whoever looks, like fx_return's."""
    fx.number(s, '39', (0, 68, 0), 0, 2.7 * fx.S1(q / 2), col='w', col2='p', keep=fx.C1((30 - q) / 4))


def score(s, q):
    """39 in the corner of his own view."""
    from fx_return import plate
    z = .5
    if q < 34:
        plate(s, 'num', ['.'.join(fx.DIGS[c][j] for c in '39') for j in range(5)], np.array([-46, 30, -80]) * z, 2. * z * fx.S1(q / 2), 'w', 'p', fx.C1((34 - q) / 4))


def add(n, draw, a, b, span, thin=1., **k):
    TAKES[n] = lambda light: Take('v2_' + n, draw, a, b, span, light=light, thinner=thin if light else 1, **k)


TAKES['leek_pearl'] = Pearl
add('leek_toss', toss, 0, 11, 40)
add('leek_landed', landed(-13, True), 0, 54, 100, .75, bounds=(16, 10))
add('leek_landed_me', landed(-9, False), 0, 54, 100, .75, keep=far(26), bounds=(16, 10))
add('leek_encore', stage(False), 0, 60, 144, .5, bounds=(24, 34))
add('leek_encore_me', stage(True), 0, 60, 144, .5, keep=far(26), bounds=(24, 20))
add('leek_big', big, 0, 30, 8)
add('leek_score', score, 0, 34, 8)
add('leek_pause', frozen, 0, 39, 8)
add('leek_hold', held_ring, 0, 1, 16)
add('leek_37', tally('37'), 0, 8, 8)
add('leek_38', tally('38'), 0, 8, 8)
