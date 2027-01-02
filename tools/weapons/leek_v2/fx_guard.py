"""The Shift stance and the guard (ducky's feedback 2, film 8): the slash that throws the leek, the kick of a shot behind him, a blow
stopped on the leek, and the shimmer before the leek for everyone who cannot see him hold it up (Java without our mod)."""
import functools
import math

import numpy as np

from record import Take  # first: it sets the paths
from clips import inv, mul
import fx
import pose
import s8
import stance

EYE = np.array([0, 25.9, 0])
TAKES = {}
far = lambda r: lambda P: np.linalg.norm(P - EYE, axis=1) > r


def add(n, draw, a, b, span, thin=1., **k):
    TAKES[n] = lambda light: Take('v2_' + n, draw, a, b, span, light=light, thinner=thin if light else 1, **k)


@functools.lru_cache(None)
def solved(clip):
    return stance.solve(clip, True)


def leek(clip, t):
    """Where the leek is at this tick of the clip, seen from between his feet."""
    W = pose.at(solved(clip), t)[0]
    return mul(inv(W['base']), W['leek'])


def slash(own):
    o = leek('slash_throw', s8.REL)[1]

    def go(s, t):
        """t: the clip's own ticks; the leek leaves his hand at REL"""
        q = t - s8.REL
        if not own and t > .35 and q < 2.6:
            fx.trail(s, None, min(t, s8.REL + .5), min(t - .3, s8.REL + .3), 6, 40, seed=4, n=22, fr=lambda a: leek('slash_throw', min(max(a, .35), s8.REL + .5)))
        if q >= 0:
            fx.chunks(s, q, o + [0, 0, -8], 14, 3., 8, ('w', 'h', 't', 'p'), 1.2, .1, .6, seed=3)
            fx.dirt(s, q, np.array([1., 1, -10]), 8, 2., 10, 1.4, seed=5, spread=2)
            if q < 6:
                s.ring(0, -8, 5 + q * 4, 1.8, ('w', 'h', 't'), keep=1 - fx.C1((q - 1.5) / 4))
    return go


def kicked(s, q):
    """Under him, with every shot that pushes him ahead."""
    fx.dirt(s, q, np.array([-1.5, 1, 9]), 6, 1.8, 9, 1.3, seed=1, spread=2)
    if q < 5:
        s.ring(0, 4, 5 + q * 3.5, 1.5, ('h', 't'), keep=1 - fx.C1((q - 1) / 4), seed=1)


def star(s, u, c, n, speed, size, arms, seed, flat):
    fx.chunks(s, u, c, n, speed, 7, ('w', 'h', 't', 'p'), size, .12 if n > 14 else .1, .8, seed=seed)
    if u < 1.8:
        for j in range(7):
            d = np.array([math.cos(j * .9 + seed), math.sin(j * .9 + seed), flat])
            fx.seg(s, [c + d * (arms[0] + u * 3)], [c + d * (arms[1] + u * 5)], arms[2] * (1 - u / 2), 'w' if u < .7 else 'h')


def block(s, u):
    R, p = leek('guard', 0)
    star(s, u, p + R @ np.array([0, 7, 0]) + [0, 0, -3], 16, 3.2, 1.2, (1, 4, 1.), 3, -.3)
    if u < 6:
        s.ring(0, -3, 7 + u * 5, 1.8, ('w', 'h', 't'), keep=1 - fx.C1((u - 2) / 4), seed=1)


def block_me(s, u):
    star(s, u, EYE + [-1, -6, -22], 14, 2.6, .8, (2, 5, .7), 3, 0)


WARD = 20                                                         # ticks of one round of the shimmer


def ward(y, r, rows):
    """A bent wall of small pixels before him: a bright one runs along every line, and the whole never covers what is behind it."""
    def go(s, t):
        for j in range(rows):
            n = 11
            a = np.radians(np.linspace(-52, 52, n) + (4.7 if j % 2 else 0))
            P = np.stack([np.sin(a) * r, np.full(n, y + j * 3.6), -np.cos(a) * r], 1)
            run = (np.arange(n) / n - t / WARD * (1 if j % 2 else -1) + j * .31) % 1
            z = .55 + .85 * np.clip(1 - np.minimum(run, 1 - run) * 5, 0, 1)
            z = np.round(z * 5) / 5
            col = ['w' if k > 1.1 else 'h' if k > .7 else ('t', 'p', 't')[j % 3] for k in z]
            fx.cubes(s, P, z, col, np.stack([fx.Ry(-np.degrees(x)) for x in a]), stretch=(2.2, .9, .9))
    return go


add('leek_slash', slash(False), 0, 15, 64, .8)
add('leek_slash_me', slash(True), 0, 15, 64, .8, keep=far(22))
add('leek_kick', kicked, 0, 9, 56)
add('leek_block', block, 0, 9, 72, .8)
add('leek_block_me', block_me, 0, 8, 8, keep=far(11))
add('leek_ward', ward(15, 15, 4), 0, WARD, 8)
add('leek_ward_me', ward(15.5, 19, 2), 0, WARD, 8)                  # just over his hotbar
