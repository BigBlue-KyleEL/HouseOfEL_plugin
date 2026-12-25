"""Skill 6, Return to 39 s Ago (film 6): where he is put back the tape runs backwards for 39 ticks (clock, stave, 39 notes flying home);
where the hit landed an echo of him runs back the way he really came. engine/EchoPath has the same rewind as BACK here."""
import functools
import json
import math

import numpy as np

from fx_note import Rig  # first: it sets the paths
from fx_note import PALROW, cube, pal_u
from record import FC, SC, Take
from clips import BODY, LS, PARENT, inv, mul
import art
import fx
import held
import pose
import s6

EYE = np.array([0, 25.9, 0])
TAKES = {}
far = lambda r: lambda P: np.linalg.norm(P - EYE, axis=1) > r
s6.aura = s6.crackle = lambda *a, **k: None                       # his rings and the leek's lightning are there anyway
HIT = s6.TH                                                       # the film tick of the hit that should have killed him


def back(k, i=0):
    """Which film tick copy i of the echo shows k ticks after the hit: it hangs in the blow, then runs faster and faster backwards."""
    u = max(0., k - 4)
    return HIT + 9 - 9 * min(1, u / 7) - max(0, u - 7) ** 1.42 * .62 - i * 1.6


# ---------------------------------------------------------------- where he is put back

def home(s, t):
    s6.scene_ret(s, s6.G()['ret'], t)


def mine(s, t):
    s6.scene_ret(s, None, t, True)


def sign(s, t):
    """In the corners of his own view (the origin is his eye): rewind, and the seconds running back to nothing; lines sliding away at the edges."""
    z = .5                                                        # as in the film, only half as far off (walls)
    if 1 < t < 24:
        for i in range(14):
            r = fx.rnd(int(t / 2 + i * .3), i, 6)
            a, u = r.uniform(0, 6.28), 1 - ((t / 2 + i * .3) % 1)
            p = np.array([math.cos(a) * 70, max(-22, math.sin(a) * 38), -150 + u * 100])
            s6.seg_(s, p, 30, .8, ('h', 't', 'w', 'p')[i % 4])
        plate(s, 'icon', fx.ICON['rew'], np.array([-52, 31, -80]) * z, 1.3 * z, 'h', 'p', fx.C1((t - 1) / 2) * fx.C1((24 - t) / 3))
    if t < 40:
        two = '%02d' % max(0, 39 - int(t))
        plate(s, 'num', ['.'.join(fx.DIGS[c][j] for c in two) for j in range(5)], np.array([50, 31, -80]) * z, 1.6 * z, 'w', 'h', fx.C1((40 - t) / 2))


def plate(s, name, rows, at, u, left, right, keep=1.):
    """A pixel sign he only ever sees from the front: one picture instead of a cube a pixel."""
    h, w = len(rows), len(rows[0])
    im, n = np.zeros((h, w, 4), np.uint8), 0
    on = fx.rnd(3, h * w).random((h, w)) < keep
    for j, r in enumerate(rows):
        for i, c in enumerate(r):
            if c in 'X1' and on[j, i]:
                im[j, i] = (*FC.PALC[right if i >= w / 2 else left], 255)
                n += 1
    if n:
        c, x, y = at, w * u / 2, h * u / 2
        s.items.append((f'rib_{name}', np.array([[c + [-x, y, 0], c + [x, y, 0], c + [-x, -y, 0], c + [x, -y, 0]]]), im, [(0, 0, w, h)], None))


# ---------------------------------------------------------------- where the hit landed

def died(s, k):
    """Film 6's first scene without him: the blow stands still for a breath, then it all runs back."""
    c = ('w', 'p', 'h', 't')
    if k < 4:
        fx.chunks(s, min(k, 2.5), (0, 20, -4), 40, 5, 16, ('w', 'p', 'h', 'q'), 2, .1, .8, seed=2, floor=False)
        s.ring(0, 0, 12 + min(k, 2.5) * 9, 3, ('w', 'p', 'q'), seed=2)
    elif k < 39:
        u = k - 4
        if u < 10.5:
            fx.chunks(s, max(0, 10.5 - u), (0, 20, -4), 60, 5, 16, c, 2, .1, .8, seed=2, floor=False)
        fx.clock(s, np.zeros(3), max(0, 39 - k), -k * 47, 42 * fx.S1(k / 6), fx.C1((40 - k) / 5))
        fx.notes_(s, [(('8t', '8w', '2t', '8p')[i % 4], [math.sin(i * 2.1) * 9, 8 + (i * 7) % 22, i * 37 % 60 + u * 2], -90 + i * 20 - u * 9, .6 * fx.C1((38 - k) / 8)) for i in range(16)])


def number(k):
    """39 over the place. Its own effect, because the plugin turns it to everyone who looks (LeekFx.number): from behind it would read backwards."""
    def go(s, t):
        if t >= 2:
            fx.number(s, '39', np.array([0, k, 0]), 0, 2.6, col='w', col2='h', keep=fx.C1((t - 2) / 3) * fx.C1((41 - t) / 5))
    return go


@functools.lru_cache(None)
def frames(stand):
    """Him at every film tick from 0 to 43, seen from the ground between his feet: a run and then the blow, or standing there and then the blow."""
    F, P, o = s6.G()['die'], s6.G()['pre'], []
    for f in range(HIT + 10):
        W = pose.at(P, f)[0] if stand and f < HIT else pose.at(F, f)[0]
        b = inv(W['base'])
        o.append({k: mul(b, v) for k, v in W.items() if k in BODY or k == 'leek'})
    return o


PARTS = {'head': ((-4, 24, -4), (4, 32, 4)), 'body': ((-4, 12, -2), (4, 24, 2)), 'rightArm': ((4, 12, -2), (8, 24, 2)), 'leftArm': ((-8, 12, -2), (-4, 24, 2)),
         'rightLeg': ((-.1, 0, -2), (3.9, 12, 2)), 'leftLeg': ((-3.9, 0, -2), (.1, 12, 2))}
COLS = 'whtdp'
COLOURS = [FC.PALC[k] for k in COLS]


class Echo(Rig):
    """One flat copy of him. variant = 1 + which copy (0 white ... 4 pink) + 5 when he stood still; the plugin moves it along his own way,
    the picture runs by itself. Copies go out in slices, the last one first."""

    def __init__(self, light):
        super().__init__('v2_leek_echo', bounds=(12, 10))
        self.t0, self.t1, self.ts, self.keyed = 0, 39, (9.,), {}
        self.pre += ['v.n = math.max(0, v.p - 1);', 'v.st = v.n >= 5;', 'v.i = math.mod(v.n, 5);', 'v.k = math.max(0, v.t - 4);',
                     'v.f = 43 - 9 * math.min(1, v.k / 7) - (v.k > 7 ? math.pow(v.k - 7, 1.42) * 0.62 : 0) - v.i * 1.6;',
                     # below 0 the run goes on in circles (it is one of 39 ticks, two rounds of steps each)
                     'v.f = v.f < 0 ? v.f + 19.5 * math.ceil(0 - v.f / 19.5) : v.f;',
                     'v.out = math.clamp((38 - v.t) / 12, 0, 1) * (1 - 0.17 * v.i);']
        rows = [np.repeat(np.array([[(*c, 255)]], np.uint8), 2, 0).repeat(2, 1) for c in COLOURS]
        self.part('b', rows, pick='v.i', show='v.t < 1 ? v.i == 0 : (v.t >= 4 || v.i == 0)')
        r = np.random.default_rng(5)
        flat = (.5, .5, .5, .5)
        for b, (lo, hi) in PARTS.items():
            self.bone('b', b, pivot=(0, 0, 0))
            lo, hi, n = np.array(lo, float), np.array(hi, float), 2 if b == 'head' else 3
            for j in range(n):
                y0, y1 = lo[1] + (hi[1] - lo[1]) * j / n, lo[1] + (hi[1] - lo[1]) * (j + 1) / n
                f = ['north', 'south', 'west', 'east'] + ['down'] * (j == 0) + ['up'] * (j == n - 1)
                self.bone('b', f'{b}{j}', b, cubes=[cube(((lo[0] + hi[0]) / 2, (y0 + y1) / 2, (lo[2] + hi[2]) / 2), (hi[0] - lo[0], y1 - y0, hi[2] - lo[2]), {x: flat for x in f})])
                self.hide('b', f'{b}{j}', f'v.out > {.02 + .9 * r.random():.2f}')
        m = art.get('aura')                                       # the leek, in the first two copies only: its shape in panels
        self.bone('b', 'leek')
        for b, ps in held.ghost().items():
            self.bone('b', f'k_{b}', 'leek', cubes=[self.panel((lo, hi, n), flat) for lo, hi, n in ps])
            self.hide('b', f'k_{b}', f'v.i < {1 if light else 2} && v.out > {.05 + .8 * r.random():.2f}')
        for st in (0, 1):
            fr = frames(st)
            for b in (*PARTS, 'leek'):
                k = held.tracks(range(len(fr)), [x[b] for x in fr], np.zeros(3), tol=(.08, 1.), ref=np.zeros(3))
                self.keyed.setdefault(st, {})[f'b_{b}'] = k
        self.part('s', [PALROW], show='v.i == 0 && v.t > 4 && v.t < 38')       # the rewind sign goes along over his head
        self.bone('s', 'at', pos=[0, 46 + 12, 0], rot=(0, 60, 0))
        w = len(fx.ICON['rew'][0])
        for j, row in enumerate(fx.ICON['rew']):
            i = 0
            while i < w:
                if row[i] != 'X':
                    i += 1
                    continue
                e = i
                while e < w and row[e] == 'X':
                    e += 1
                u = pal_u('p' if i >= w / 2 else 'h')
                self.bone('s', f'r{j}_{i}', 'at', cubes=[cube((-((i + e - 1) / 2 - (w - 1) / 2) * 1.7, (3 - j) * 1.7, 0), ((e - i) * 1.7, 1.7, 1.7), {x: u for x in ('north', 'south', 'up', 'down')})])
                i = e

    @staticmethod
    def panel(q, uv):
        lo, hi, n = q
        return cube((np.array(lo) + hi) / 2, np.array(hi) - lo, {held.NAMES[n]: uv})

    def write(self, out, folder='v2'):
        super().write(out, folder)
        e, a = f'entity/hel_weapons/{self.name}.entity.json', f'animations/hel_weapons_{self.name}.animation.json'
        ent, an = json.loads(out[e]), json.loads(out[a])
        d = ent['minecraft:client_entity']['description']
        for st, bones in self.keyed.items():
            ident = f'{SC.AID}{self.name}.w{st}'
            an['animations'][ident] = {'loop': 'hold_on_last_frame', 'animation_length': (HIT + 9) / 20, 'anim_time_update': 'v.f / 20', 'bones': bones}
            d['animations'][f'w{st}'] = ident
            d['scripts']['animate'].append({f'w{st}': 'v.st' if st else '!v.st'})
        out[e], out[a] = SC.dumps(ent), SC.dumps(an)

    def entity(self):
        return self

    def drawn(self, t):
        return self.faces('b') + self.faces('s')


def add(n, draw, a, b, span, thin=1., **k):
    TAKES[n] = lambda light: Take('v2_' + n, draw, a, b, span, light=light, thinner=thin if light else 1, **k)


add('leek_return', home, 0, 48, 112, .7, bounds=(20, 12))
add('leek_return_me', mine, 0, 48, 112, .7, keep=far(24), bounds=(20, 12))
add('leek_sign', sign, 0, 40, 8, bounds=(20, 12))
add('leek_died', died, 0, 41, 48, .7, bounds=(16, 12))
add('leek_39', number(74), 0, 41, 8)
TAKES['leek_echo'] = Echo
