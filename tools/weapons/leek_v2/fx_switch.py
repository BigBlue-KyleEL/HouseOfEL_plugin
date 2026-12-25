"""Skill 2, mode switch: what flies about him, from film 2."""
import numpy as np

from record import Take
import fx
import s2

EYE = np.array([0, 25.9, 0])


def up(s, t):
    F = s2.G()['up']
    s2.world_up(s, F, t)
    if t >= 57:
        fx.chunks(s, t - 57, (0, 1, 0), 16, 2.2, 8, ('h', 't', 'dust', 'w'), 1.4, .12, .4, seed=9)
        s.ring(0, 0, 6 + (t - 57) * 4, 2.5, keep=1 - fx.C1((t - 58) / 6), seed=8)


def down(s, t):
    s2.world_down(s, s2.G()['down'], t)


def wing(t, me):
    """How far open, how big and how bent the wings are (film 2, others' and his own view)."""
    f = lambda *k: float(np.interp(t - 40, *k))
    if me:
        return f([0, 2.2, 9, 11, 18, 22], [.1, 1.1, 1, .7, .6, .2]), f([0, 1.6, 14, 20], [.6, 1.5, 1.4, 0]), f([0, 8.5, 10.5, 14], [0, -.3, 1, 0])
    return (f([0, 2.2, 5, 9, 11, 15, 19, 24], [.12, 1.12, .95, 1.0, .9, .75, .4, .1]), f([0, 1.6, 14, 19, 23], [.5, 1.15, 1.1, .8, 0]),
            f([0, 2, 5, 8.5, 10.5, 13, 17], [-.3, -.25, 0, -.35, 1.0, .2, 0]))


def wings(s, t):
    o, z, b = wing(t, False)
    fx.wings(s, s2.at(s2.G()['up'], t)[0]['body'], t, o, z, 1, b)


def my_wings(s, t):
    o, z, b = wing(t, True)
    fx.wings(s, (np.eye(3), np.array([0, -3., 6])), t, o, z, 1, b)


def bare(draw):
    """The same without the wings: those turn with him, the rest stays where it started."""
    def go(s, t):
        s.no_wings = True
        draw(s, t)
    return go


def mine(clip):
    """His own view: the film's own-view scene (what is too near to his eye goes: keep)."""
    def go(s, t):
        F = s2.G()[clip]
        W = s2.at(F, t)[0]
        R, p = W['leek']
        if clip == 'fpup':
            s2.show_up(s, F, t, np.zeros(3), np.array([0, 25.9, 0]) + p + R @ np.array([0, 12., 0]) + [4, 0, -6], True)
            if t > 60:
                fx.aura(s, (np.eye(3), np.zeros(3)), t)
        else:
            s2.world_down(s, dict(F, W={**F['W'], 'leek': (F['W']['leek'][0], F['W']['leek'][1] + [0, 25.9, 0]), 'head': (F['W']['head'][0], F['W']['head'][1] + [0, 24, 0])}), t)
    return go


far = lambda r: lambda P: np.linalg.norm(P - EYE, axis=1) > r
TAKES = {}


def add(n, draw, a, b, span, thin=1., **k):
    TAKES[n] = lambda light: Take('v2_' + n, draw, a, b, span, light=light, thinner=thin if light else 1, **k)


add('leek_up1', up, 0, 40, 96, .75)
add('leek_up2', bare(up), 40, 78, 176, .35, bounds=(30, 24))
add('leek_wings', wings, 40, 63, 8)
add('leek_down1', down, 0, 40, 96)
add('leek_down2', down, 40, 58, 128)
add('leek_up1_me', mine('fpup'), 0, 40, 96, .75, keep=far(27))
add('leek_up2_me', mine('fpup'), 40, 78, 176, .7, keep=far(27), bounds=(30, 24))
add('leek_wings_me', my_wings, 40, 60, 8)
add('leek_down1_me', mine('fpdown'), 0, 40, 96, keep=far(17))
add('leek_down2_me', mine('fpdown'), 40, 58, 128, keep=far(17))
