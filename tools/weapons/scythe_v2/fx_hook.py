"""Reaper's Hook (from hookfx.py, film5.py): a claw of three blades and a chain of real links."""
import numpy as np

from core import PAL, Boxes, cube
from fx_common import shards
from rig import LIFE, Rig, cell, num, solid

ALL = ('north', 'south', 'east', 'west', 'up', 'down')


def prong():
    P = np.array([(1.4, 0.), (4.6, 1.6), (6.6, 5.0), (6.6, 8.6), (4.9, 12.), (2.0, 15.2)])
    L = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(P, axis=0), axis=1))])
    u = np.linspace(0, L[-1], 15)
    r, y, k = np.interp(u, L, P[:, 0]), np.interp(u, L, P[:, 1]), u / L[-1]
    o = []
    for i in range(15):
        w = 2.6 * np.sin(np.pi * min(.98, .18 + k[i] * .82)) ** .7 + .5
        o.append(((r[i] + w * .28, y[i], 0), (w, 1.6, 1.7 - .7 * k[i]), 4 if i % 4 else 3))
        o.append(((r[i] - w * .38, y[i], 0), (max(.7, w * .38), 1.6, 1.1 - .4 * k[i]), 0 if i > 11 else 1 if i > 4 else 2))
    return o


PR = prong()
KNOB = (((0, 0, 0), (3.4, 3.4, 3.4), 4), ((0, 2.1, 0), (2, 1.4, 2), 1), ((0, -2.4, 0), (2.2, 1.8, 2.2), 3), ((0, 3.2, 0), (1, 1.2, 1), 0))


def add_claw(r, form, big, parent, open_, spin, at, show='1', scale=None, back=False):
    """The claw as its own part under a line whose +y runs along the chain."""
    r.part('claw', [solid(6, range(6), PAL[form])], lit=True, show=show)
    r.bone('claw', 'aim', turn=['v.a', 0, 0] if not back else ['v.a', 0, 0])
    r.bone('claw', 'line', 'aim', rot=(-90, 0, 0))
    r.bone('claw', 'root', 'line', rot=(180, 0, 0) if back else None, pos=[0, at, 0], turn=[0, spin, 0], scale=scale,
           cubes=[cube(np.array(c) * big, np.array(s) * big, {f: cell(i, 6) for f in ALL}) for c, s, i in KNOB])
    pv = np.array([1.2, 0, 0]) * big
    for k in range(3):
        r.bone('claw', f'p{k}', 'root', rot=(0, 120 * k, 0))
        r.bone('claw', f'h{k}', f'p{k}', pivot=pv, turn=[0, 0, f'-({open_})'],
               cubes=[cube(np.array(c) * big - pv, np.array(s) * big, {f: cell(i, 6) for f in ALL}) for c, s, i in PR])


STEP, CW, CH = 130 / 28, 16, 26                   # 28 links make one beat of the light running along the chain


def link_tex(form, frames, speed):
    """Every link's picture: a ring with a hole; the light runs along."""
    out = []
    for fr in range(frames):
        im = np.zeros((CH * 4, CW * 7, 4), np.uint8)
        for j in range(28):
            x = (j * STEP + STEP / 2 - speed * (fr + .5)) % 130
            x = min(x, 130 - x)
            base = 0 if x < 5 else 1 if x < 13 else 2 if j % 2 else 3
            y0, x0 = j // 7 * CH, j % 7 * CW
            im[y0:y0 + CH, x0:x0 + CW] = (*PAL[form][base], 255)
            for a, b in ((0, 5), (CH - 5, CH)):
                im[y0 + a:y0 + b, x0 + 5:x0 + 11] = (*PAL[form][min(4, base + 1)], 255)
            im[y0 + 5:y0 + CH - 5, x0 + 5:x0 + 11] = 0
        out.append(im)
    return out


def link_cube(j, s):
    x0, y0 = j % 7 * CW, j // 7 * CH
    return cube((0, 0, 0), (4. * s, 6.6 * s, 1.25 * s), {'north': (x0, y0, CW, CH), 'south': (x0, y0, CW, CH), 'east': (x0 + 1, y0, 2, CH), 'west': (x0 + 1, y0, 2, CH),
                                                         'up': (x0 + 5, y0 + 1, 6, 2), 'down': (x0 + 5, y0 + 1, 6, 2)})


def add_chain(r, form, s, most, wave, frames, speed, first=0., gone='0', inward=False):
    """Links every STEP * s pixels from the start of the line up to v.n. gone 0..1: it crumbles."""
    r.part('chain', link_tex(form, frames, speed), pick=f'math.mod(math.floor(v.t), {frames})', lit=True)
    r.bone('chain', 'aim', turn=['v.a', 0, 0])
    r.bone('chain', 'line', 'aim', rot=(-90, 0, 0))
    r.pre += [f'v.w = {wave};', 'v.g = ' + gone + ';', 'v.il = v.n > 1 ? 1 / v.n : 1;']
    st, rnd = STEP * s, np.random.default_rng(3)
    n = int(most / st)
    for i in range(n):
        y, k = (i + .5) * st + first, rnd.uniform(-.16, .16)
        g = i // 10
        if i % 10 == 0:
            r.bone('chain', f'g{g}', 'line')
            if i:
                r.hide('chain', f'g{g}*', f'v.n > {num(y - st, 1)}')
        env = f'v.w * math.sin({num(180 * y, 1)} * v.il)'
        r.bone('chain', f'g{g}_{i}', f'g{g}', pivot=(0, y, 0), rot=(0, 90 * (i % 2), 0), cubes=[link_cube(i % 28, s)],
               pos=[f'{env} * math.sin({num(np.degrees(y / 26) % 360, 1)} - v.t * 85.94)', 0, f'{env} * 0.6 * math.cos({num(np.degrees(y / 33) % 360, 1)} - v.t * 68.75)'],
               scale=f'v.n > {num(y + 2, 1)} && {('1 - ' if inward else '') + num(y, 1)} * v.il + {num(k, 3)} < 1.05 - 1.2 * v.g ? 1 : 0')
    return n


def hook_out(form):
    """The throw. Lives from tick 2 at the orb. phase 0 flying, 3 missed: it comes back and crumbles."""
    big = 1. if form == 'n' else 1.2
    r = Rig(f'v2_hook_out_{form}')
    r.pre += ['v.mg = v.ph == 3 ? math.min(v.u / 5, 1) : 0;', 'v.n = math.min(v.t * 48, v.goal) * (v.ph == 3 ? 1 - v.mg * 0.55 : 1);']
    add_claw(r, form, big, 'line', '30 + 10 * v.mg', 'v.ph == 3 ? v.u * 20 : v.t * 42', 'math.max(v.n, 4)', show='v.ph != 3 || v.mg < 0.5',
             scale='1 - 0.3 * v.mg')
    add_chain(r, form, big, 620, 'v.ph == 3 ? 3 + 6 * v.mg : 4.5 * math.min(1, v.t / 2)', 13, 40, gone='v.mg')
    return r


def hook_in(form):
    """After the bite: the claw stays on what it caught, the chain runs back to the scythe. phase 1 a mob, 2 a wall, 4 let go."""
    big = 1. if form == 'n' else 1.2
    r = Rig(f'v2_hook_in_{form}')
    r.pre += ['v.n = v.n < 0 ? v.goal : v.n + (v.goal - v.n) * math.clamp(q.delta_time * 16, 0, 1);', 'v.o = v.ph == 4 ? 1 : 0;',
              'v.k = v.ph == 4 ? 99 : v.t;']
    add_claw(r, form, big, 'line', 'v.k < 0.6 ? 30 - v.k * 65 : (v.k < 1.2 ? -9 + (v.k - 0.6) * 8.33 : -4)', '0', '0', show='v.ph != 4', back=True)
    add_chain(r, form, big, 620, 'v.ph == 4 ? 3 + 6 * math.min(v.u / 4, 1) : 5.5 * math.exp(0 - v.t / 1.1) * math.cos(v.t * 183.3)', 5, 52,
              gone='v.ph == 4 ? math.min(v.u / 4, 1) : 0', inward=True, first=3.)
    return r


def hook_side(form='e'):
    """Eclipse: a thinner chain from the caught mob to each one that comes along."""
    r = Rig(f'v2_hook_side_{form}', (12, 8))
    r.pre += ['v.n = v.n < 0 ? 0 : v.goal * math.min(1, v.t);']
    add_chain(r, form, .8, 96, '2 * math.exp(0 - v.t / 2)', 5, 52, first=7.)
    return r


def hook_wrap(form, small=False):
    """Chain rings pulled tight round a caught mob; the carrier is scaled to the mob."""
    r = Rig(f'v2_hook_wrap{"_small" if small else ""}_{form}', (6, 5))
    r.pre += ['v.r = v.t < 1.6 ? 17 - v.t * 5.875 : (v.t < 2.4 ? 7.6 + (v.t - 1.6) * 0.75 : 8.2);']
    for a, (y, tilt, z, way) in enumerate(((17, 10, 1, 1),) if small else ((20, 11, 1, 1), (14.5, -13, .92, -1))):
        n = 14 if not a else 13
        p = f'ring{a}'
        r.part(p, ring_tex(form), pick='math.mod(math.floor(v.t), 5)', lit=True)
        r.bone(p, 'tilt', pivot=(0, y, 0), rot=(0, 0, tilt))
        r.bone(p, 'turn', 'tilt', pivot=(0, y, 0), turn=[0, f'{-6.875 * way} * v.t', 0])
        for i in range(n):
            an = 360 / n * i
            r.bone(p, f'a{i}', 'turn', pivot=(0, y, 0), rot=(0, -an, 0))
            # a link lying along the ring: its long side sideways, every other one on edge
            r.bone(p, f'l{i}', f'a{i}', pivot=(0, y, 0), rot=(90, 0, 0) if not i % 2 else (90, 90, 0), pos=[f'v.r * {z}', 0, 0], cubes=[link_cube(i, .85)])
    return r


def ring_tex(form):
    out = []
    for f in range(5):
        im = np.zeros((CH * 4, CW * 7, 4), np.uint8)
        for j in range(28):
            b = 1 if (j + f) % 5 == 0 else 2 if j % 2 else 3
            y0, x0 = j // 7 * CH, j % 7 * CW
            im[y0:y0 + CH, x0:x0 + CW] = (*PAL[form][b], 255)
            for a, c in ((0, 5), (CH - 5, CH)):
                im[y0 + a:y0 + c, x0 + 5:x0 + 11] = (*PAL[form][min(4, b + 1)], 255)
            im[y0 + 5:y0 + CH - 5, x0 + 5:x0 + 11] = 0
        out.append(im)
    return out


def bite(form):
    """Pixels thrown back off the bite (the carrier looks the way the hook flew)."""
    return (lambda t: shards('bite', np.zeros(3), np.array([0, 0, -1.]), t, 22 if form == 'n' else 28, 8., 9., 5, 2.8)), 0, 8
