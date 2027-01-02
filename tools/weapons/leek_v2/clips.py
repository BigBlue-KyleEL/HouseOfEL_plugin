"""ducky's leek V2: every clip, straight from the scripts that made the approved films (film/), one frame a tick.

A frame = {bone: (R, t)}: a point x of the resting model is at R x + t, seen from between his feet (his walking and jumping
are taken out). Leek and Quaver are measured from the bone that carries them, so they stay in his hand and on his head
whatever the game adds. Space: 16 units a block, +x his right, +y up, -z ahead of him."""
import functools
import os
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / 'film'))
sys.path.insert(1, str(HERE.parent / 'scythe_v2'))
os.environ.setdefault('LEEK', '.45')
import core as FC  # noqa: E402  (the film's core; the scythe's is imported by path below)

import importlib.util  # noqa: E402

_s = importlib.util.spec_from_file_location('scythe_core', HERE.parent / 'scythe_v2' / 'core.py')
SC = importlib.util.module_from_spec(_s)
_s.loader.exec_module(SC)

import art  # noqa: E402
import film  # noqa: E402
import pose  # noqa: E402
import s1, s2, s3, s4, s5, s6, s7  # noqa: E401,E402
import stance  # noqa: E402

SR, LS = pose.SR, art.LS
BIG, BIG_FP = 1.25, 1.25 * .72                    # Quaver next to him / in front of his own eye
FS = film.FS                                      # the leek in front of his eye, against the one in Models
BODY = ('root', 'waist', 'body', 'head', 'rightArm', 'leftArm', 'rightLeg', 'leftLeg')
PARENT = {'root': None, 'waist': 'root', 'body': 'waist', 'head': 'body', 'rightArm': 'body', 'leftArm': 'body', 'rightLeg': 'root', 'leftLeg': 'root'}
PIVOT = {'root': (0, 0, 0), 'waist': (0, 12, 0), 'body': (0, 24, 0), 'head': (0, 24, 0), 'rightArm': (5, 22, 0), 'leftArm': (-5, 22, 0),
         'rightLeg': (1.9, 12, 0), 'leftLeg': (-1.9, 12, 0)}
LEEK = {'leek': ('leek', 'roots', 'leaf0', 'leaf1', 'leaf2', 'leaf3', 'leaf4', 'tag'), 'aura': ('leek', 'roots', 'leaf0', 'leaf1', 'leaf2', 'leaf3', 'leaf4', 'halo')}
MODS = (s1, s2, s3, s4, s5, s6, s7)
LATE = (s6, s7)                                    # their clips come last: a clip's place in the list is its number in the game
HEAD_TOP = np.array([0, 33.4, 0])
s5.HITS[:] = []                                                   # the hits of film 5: in the game they come when they come


def inv(a):
    return a[0].T, -a[0].T @ a[1]


def mul(a, b):
    return a[0] @ b[0], a[0] @ b[1] + a[1]


class Clip:
    """One clip of one view. body: [{bone: (R, t)}] (outside only); leek, quav: [{bone: (R, t)}] measured from their carrier;
    on: what carries Quaver ('head' / 'root'), size: how big he is just then."""

    def __init__(self, name, form, loop, F, view='tp'):
        self.name, self.form, self.loop, self.view = name, form, loop, view
        self.n = int(round((F['n'] - 1) / SR))
        self.body, self.leek, self.quav, self.on, self.size, self.world = [], [], [], [], [], []
        ml, mq = art.get(form), art.get('angel' if form == 'aura' else 'quaver')
        fp, big = view == 'fp', BIG_FP if view == 'fp' else BIG
        for i in range(self.n + 1):
            W, lv, q = pose.at(F, i if i < self.n or not loop else 0)
            base = inv(W['base'])
            W = {k: mul(base, v) for k, v in W.items() if k != 'base'}
            self.world.append(W)
            if not fp:
                self.body.append({b: W[b] for b in BODY})
            hold = inv(W['rightArm']) if not fp else (np.eye(3), np.zeros(3))
            z = FS if fp else 1.
            L = ml.world(pose.leek_local({k: v for k, v in lv.items() if k in ml.bones}), (np.eye(3), np.zeros(3)))
            G = mul(hold, W['leek'])
            self.leek.append({b: (G[0] @ R * z, G[0] @ t * z + G[1]) for b, (R, t) in L.items()})
            if q is None:
                self.quav.append(None)
                self.on.append(None)
                self.size.append(0.)
                continue
            s = big * float(q['size'])
            P = mul(base, (q['R'], q['P']))
            top = W['head'][0] @ HEAD_TOP + W['head'][1]
            on = 'eye' if fp else 'head' if np.linalg.norm((P[1] - top) * [1, .8, 1]) < 5.5 else 'root'
            H = inv(W[on]) if on != 'eye' else (np.eye(3), np.zeros(3))
            C = mul(H, P)
            Q = mq.world(pose.quaver_local(q), (np.eye(3), np.zeros(3)))
            self.quav.append({b: (C[0] @ R * s, C[0] @ t * s + C[1]) for b, (R, t) in Q.items()})
            self.on.append(on if q['vis'] > .5 else None)
            self.size.append(float(q['size']))
        self.steady()

    def steady(self):
        """Quaver only passing his head stays free: a change of carrier is for landing on it."""
        i = 0
        while i <= self.n:
            j = i
            while j <= self.n and self.on[j] == self.on[i]:
                j += 1
            if self.on[i] == 'head' and i > 0 and j <= self.n and j - i < 8:
                for t in range(i, j):
                    self.on[t] = 'root'
                    f = inv(self.world[t]['root'])
                    h = mul(f, self.world[t]['head'])
                    self.quav[t] = {b: mul(h, v) for b, v in self.quav[t].items()}
            i = j

    def quaver_at_base(self, t):
        """Quaver measured from the ground between his feet instead of from his hips."""
        r = self.world[t]['root']
        return {b: mul(r, v) for b, v in self.quav[t].items()}


def _fp_quaver():
    """Quaver in front of his own eye: his part in the films (the .bbmodel files only have him sitting still)."""
    a, b, q, at = s2.G(), {}, pose.quaver, film.fpsolve
    b['to_aura'], b['to_leek'] = a['fpup'], a['fpdown']
    fp = {k: fn for m in MODS for k, (fn, _, _) in getattr(m, 'FPC', {}).items()}
    # film 1: he hops off to look round and comes back; in Aura Mode he drifts about at the left edge
    b['leek_idle'] = at(fp['leek_idle'](), 'leek', q('leek:12', moves=[(42, 'pt:8,-1,-31', 7, 3), (58, 'leek:12', 9, 5)],
                        face=((0, -20), (8, -20), (14, 150), (34, 150), (40, 0), (60, -20), (156, -20)), sing=[(10, 30), (80, 120)], beat=1.), True)
    b['aura_idle'] = at(fp['aura_idle'](), 'aura', q('pt:-17,-7,-30', moves=[(56, 'pt:-13,-1,-34', 20, 3), (110, 'pt:-17,-7,-30', 20, 3)],
                        face=((0, 20), (50, 20), (60, 150), (90, 150), (100, 20), (156, 20)), seed=5), True)
    # film 3: he is the one who fires, beak open on every shot
    b['note_tap'] = at(fp['note_tap'](), 'leek', s3.qshot([0], 'leek:12', face=((0, -20), (2, 0), (10, 0), (16, -20))))
    b['note_solo'] = at(fp['note_solo'](), 'leek', s3.qshot(s3.SH(0, 39), 'leek:9', face=((0, 0),)), True)
    b['note_jet'] = at(fp['note_jet'](), 'leek', q('pt:-9,7,-26', face=((0, 20),), K=dict(blink=[(0, 1), (39, 1)])), True)
    # film 6: left behind, he comes flying in on tick 30, bumps into ducky's nose and drifts back to his place
    b['return_39'] = s6.G()['fp']
    # film 7: hanging on to the bulb of the stuck leek, thrown off as it comes out; up over the stage for the Encore
    b['pearl_land'] = at(fp['pearl_land'](), 'leek', q('leek:-5', moves=[(15, 'pt:-8,4,-30', 6, 3), (22, 'leek:12', 7, 3)], face=((0, 180), (15, 180), (21, 500), (30, 700))))
    b['encore'] = at(fp['encore'](), 'leek', q('leek:9', moves=[(1, 'pt:-9,8,-36', 5, 2), (44, 'leek:12', 9, 5)], face=((0, 0), (1, 0), (5, 180), (20, 900), (44, 900), (58, 1060)), sing=[(1, 20)]))
    return b


@functools.lru_cache(None)
def outside(knees=False):
    """{name: Clip} of everything the others see. knees: the legs of our Java mod (only stance.py has both kinds)."""
    o = {}

    def add(mods):
        for m in mods:
            for k, (fn, form, qf, lp) in m.CL.items():
                o[k] = Clip(k, form, bool(lp), pose.solve(fn(), form=form, loop=bool(lp), Q=qf() if qf else None))
    add(m for m in MODS if m not in LATE)
    o.update(sinking())
    add(LATE)
    riding(o)
    for k, (_, form, _, lp) in stance.CL.items():
        o[k] = Clip(k, form, bool(lp), stance.solve(k, knees))
    return o


def riding(o):
    """During the Chop Quaver rides the giant leek's tip (fx_chop.py draws him there), is thrown off at the impact and lands on
    ducky's head on tick 39. The .bbmodel files, made without the giant leek, have him circling all the time."""
    for k in ('chop_stance', 'chop_hurt_1', 'chop_hurt_2', 'chop_hurt_3'):
        o[k].on = [None] * (o[k].n + 1)
    c, F, mq = o['chop_swing'], s5.G()['F'], art.get('angel')
    end = c.quaver_at_base(0)['quaver'][1]                          # where he flies when ducky just stands there
    for t in range(c.n + 1):
        q = pose.at(F, s5.ST + t)[2]
        u = min(1, max(0, (t - 49) / (c.n - 49)))
        e = u * u * (3 - 2 * u)
        P = q['P'] * (1 - e) + end * e + [0, 5 * np.sin(np.pi * u), 0]
        W = inv(c.world[t]['root'])
        Q = mq.world(pose.quaver_local(q), (np.eye(3), np.zeros(3)))
        C = mul(W, (q['R'], P))
        c.quav[t] = {b: (C[0] @ R * BIG, C[0] @ x * BIG + C[1]) for b, (R, x) in Q.items()}
        c.on[t], c.size[t] = 'root' if t >= 39 else None, 1.


def sinking():
    """note_jet_out in two, for however high he is (film 3 does the same): he hangs under the leaves for as long as it takes
    (its tick 11, swaying; whole rounds of 39 here), and lands (from tick 11 on)."""
    c, n = s3.jet_out(), 39
    t, w = pose.T(n), 2 * np.pi / 39
    f = {k: np.repeat(v[11 * SR][None], n * SR + 1, 0).astype(float) for k, v in c.items()}
    f['side'] += 6 * np.sin(3 * w * t)
    f['hx'] += 1.4 * (np.sin(3 * w * t - .5) + np.sin(.5))
    f['fr'][:, 1] += 1.2 * np.sin(4 * w * t)
    f['fl'][:, 1] += 1.2 * (np.sin(4 * w * t + 2) - np.sin(2))
    f['yaw'] += 8 * np.sin(w * t)
    d = {k: v[11 * SR:] for k, v in c.items()}
    return {'note_jet_fall': Clip('note_jet_fall', 'leek', True, pose.solve(f, form='leek', loop=True, Q=pose.quaver('head:0'))),
            'note_jet_land': Clip('note_jet_land', 'leek', False, pose.solve(d, form='leek', Q=pose.quaver('head:0', moves=[(11, 'head:0', 7, 4)], face=((0, 0), (9, 0), (19, 0)))))}


@functools.lru_cache(None)
def own():
    """{name: Clip} of what he sees himself."""
    o, films = {}, _fp_quaver()
    for m in MODS:
        for k, (fn, form, lp) in getattr(m, 'FPC', {}).items():
            q = pose.quaver('leek:12', face=((0, -20),)) if form == 'leek' else \
                pose.quaver('leek:16', face=((0, 0),), K=dict(blink=[(0, k[-1] == '3'), (12, k[-1] == '3')])) if k in ('sonic_hop2', 'sonic_hop3') else \
                pose.quaver('pt:-17,-7,-30', face=((0, 20),))     # from the third landing on he holds on to the leek (film 4)
            F = films.get(k) or film.fpsolve(fn(), form, q, bool(lp))
            o[k] = Clip(k, form, bool(lp), F, 'fp')
    for k, (_, form, lp) in stance.FPC.items():
        o[k] = Clip(k, form, bool(lp), stance.own(k), 'fp')
    return o


def level(w):
    """What a clip without legs hangs on (`_up`): his hips as they are. The guard is turned in the hips, and has to stay in front of him:
    there only their place is taken out, and his chest turns instead."""
    R, t = w['waist']
    p = np.array([0, 12., 0])
    return np.eye(3), R @ p + t - p


TURNED = ('guard_in', 'guard', 'guard_hit', 'guard_down', 'slash_throw')


if __name__ == '__main__':
    for v in (outside(), own()):
        print(len(v), 'clips,', sum(c.n for c in v.values()), 'ticks')
        for c in v.values():
            runs = []
            for x in c.on:
                if not runs or runs[-1][0] != x:
                    runs.append([x, 0])
                runs[-1][1] += 1
            print(f'  {c.name:14} {c.form:5} {c.n:4} {"loop" if c.loop else "once"}  Quaver:', ' '.join(f'{a}*{b}' for a, b in runs))
