"""Her pose in every approved clip (the .bbmodel files are the source), the orb, and the scythe in pieces."""
import functools
from pathlib import Path

import numpy as np

from bbcommon import Model, pose

V2 = Path(r'D:/Projects/House of EL/MC 3D Assets/Members/Miriyoku/Scythe Animations V2')
CT = {'normal': np.array([8., 42.3, 1.]), 'eclipse': np.array([7.2, 43.3, 1.])}
RD = {'normal': 5.3, 'eclipse': 5.2}
GRIP = np.array([6.2, 15., 1.])
FPS = .6319                                       # her own view shows the scythe this much smaller, round the grip
P0 = np.array([0, 24., 0])
EYE = np.array([0, 27.4, -.7])                    # where her eye is in the first-person model
HEAD = np.array([0, 25.9, 0])                     # and in the world
KIND = {'n': 'normal', 'e': 'eclipse'}


@functools.lru_cache(None)
def model(kind, view='Third'):
    return Model(V2 / f'Miriyoku-{view}Person-V2-{kind.title()}.bbmodel')


@functools.lru_cache(4096)
def at(kind, clip, t, view='Third'):
    """{bone: (R, T)} at tick t of a clip."""
    m = model(kind, view)
    p = pose(m, m.clip('v2_' + clip), t / 20)
    return {g['name']: p[u] for u, g in m.groups.items()}


def orb(kind, clip, t):
    r, q = at(kind, clip, t)['scythe']
    return r @ CT[kind] + q


def small(c):
    return (np.asarray(c, float) - GRIP) * FPS + P0


def orb_fp(kind, clip, t):
    """The orb as she sees it, looking straight ahead, in the world."""
    r, q = at(kind, clip, t, 'First')['scythe_fp']
    return r @ small(CT[kind]) + q - EYE + HEAD


@functools.lru_cache(None)
def scythe(kind):
    return [e for e in model(kind).cubes if e['name'] == 'scythe']


@functools.lru_cache(None)
def pieces(kind):
    """The scythe's cubes in groups: (group of each cube, middle of each group). Same grouping as the film's."""
    n = {'normal': 26, 'eclipse': 30}[kind]
    c = np.array([(np.array(e['from']) + e['to']) / 2 for e in scythe(kind)], float)
    r = np.random.default_rng(5)
    m = c[r.choice(len(c), n, False)]
    for _ in range(12):
        a = np.argmin(((c[:, None] - m[None]) ** 2).sum(2), 1)
        m = np.array([c[a == j].mean(0) if (a == j).any() else m[j] for j in range(n)])
    return a, m
