"""Skill 5, All Might Chop: the giant leek on its way through his hands, Quaver riding its tip, what he takes going up into it,
the stage about him, the slam (film 5).

The giant, the rider and the pink notes are moved by one number: variant = phase, raw, length.
  phase 1 + h = in the stance, h = 0: not hit yet, 1, 2, 3, then 4, 3, 4 ... (which hit was the last); phase 6 + h = in the swing
  raw (the pitch's place) = the stance tick at which the entity appeared, + 500 with the config's "fixed" (today's point, not his hands);  length = 100 x his size when he let go (600 = full)
Java's models come from phase 20 (stance) and 21 (swing): the same thing standing still at the origin, engine/ChopPath moves it."""
import functools
import json
import math
from pathlib import Path

import numpy as np

from fx_note import Rig  # first: it sets the paths
from fx_note import PALROW, cube, pal_u
from record import FC, SC, Take, note
from clips import BIG, LS
import art
import fx
import held
import pose
import s5

ST, IMP, FULL = s5.ST, s5.IMPACT, 6.012
BODY = .9375                                                      # a player is drawn this much smaller than the art: his hands are, too
OFF, TIP = 6.6 * LS, 45. * LS                                     # the model's origin above the bulb's end, and the tip, times the scale
TAKES = {}
EYE = np.array([0, 25.9, 0])
far = lambda r: lambda P: np.linalg.norm(P - EYE, axis=1) > r

s5.HITS[:] = []                                                   # the hits come when they come (leek_hit, leek_fed)
s5.aura = s5.blockwave = lambda *a, **k: None                     # his rings are there anyway; whole blocks: Java only, ChopBlocks


# ---------------------------------------------------------------- the path

@functools.lru_cache(None)
def solved():
    return s5.G()['F']


@functools.lru_cache(None)
def path():
    """-> stance [0..78], swing [0..36]: (base in pixels from his feet as he is drawn, turn). As in 'Chop - path of the giant leek.csv',
    but with the way out of his fist (ticks 0 to 7), which the table leaves upright."""
    o = []
    for a, n in ((0, ST), (ST, 36)):
        k = []
        for t in range(n + 1):
            R, p = s5.at(solved(), a + t)[0]['leek']
            k.append((p * BODY, R))
        o.append(k)
    return o


def lift(u):
    return 4.5 * min(1, max(0, u - IMP + 1.5) / 1.5)              # so that it lies on the ground, not in it (gone again with the scale)


def fixed(i, t):
    """Today's point: .45 blocks ahead, 2 up, in the swing from 1.6 down to .35."""
    return np.array([0, 16 * (1.6 - 1.25 * min(1, max(0, t - 14) / 5) if i else 2.), -7.2])


def zcurve():
    ks = [0, 1, 2, 2.4, 3, 4, 5, 6, 6.4, 7, 7.9, 8, 9]
    return ks, [s5.giant(t) / LS for t in ks]


def check():
    """The table that came with the films and this must be the same path."""
    import csv
    for r in csv.DictReader(open(Path(__file__).parent / 'source/chop_path.csv')):
        t, sw = int(r['tick']), r['phase'] == 'swing'
        p, R = path()[sw][t]
        assert abs(p[1] / BODY / 16 - float(r['base_up_blocks'])) < .02 and abs(-p[2] / BODY / 16 - float(r['base_ahead_blocks'])) < .02, (r, p)
        if sw and t < 31 or not sw and t > 6:
            d = math.degrees(math.atan2(-R[2, 1], R[1, 1]))
            assert abs(d - float(r['degrees_from_upright'])) < 6, (r, d)


def wobble():
    import csv
    o = {}
    for r in csv.DictReader(open(Path(__file__).parent / 'source/chop_wobble.csv')):
        o.setdefault(int(r['hurt_clip']), []).append([float(r[k]) for k in ('add_base_up_blocks', 'add_base_ahead_blocks', 'add_degrees_forward')])
    return o


def table():
    """engine/ChopPath reads this: phase tick x up ahead (blocks) and the turn as a quaternion, in Minecraft's directions (south ahead)."""
    from client_data import quat
    rows = []
    for name, ks in zip(('stance', 'swing'), path()):
        for t, (p, R) in enumerate(ks):
            q = quat(np.diag([-1., 1, -1]) @ R @ np.diag([-1., 1, -1]))
            q = q if q[3] >= 0 else -q
            p = p + [0, lift(t) * (name == 'swing' and t < 34), 0]
            rows.append(f'{name} {t} ' + ' '.join(f'{v:.4f}' for v in (-p[0] / 16, p[1] / 16, -p[2] / 16, *q)))
    for k, ws in wobble().items():
        rows += [f'hit{k} {t} ' + ' '.join(f'{v:.4f}' for v in w) for t, w in enumerate(ws)]
    rows += [f'rider {t} ' + ' '.join(f'{v:.4f}' for v in (-b[0] / 16, b[1] / 16, -b[2] / 16, w)) for t, (b, w) in enumerate(rider_path())]
    ks, zs = zcurve()
    rows += [f'scale {k} {z:.4f}' for k, z in zip(ks, zs)]
    return '\n'.join(rows) + '\n'


class Chop(Rig):
    """What moves with the giant leek. chain(part) gives a bone that has its place, turn and size."""
    RAW = '(v.p >= 20)'

    def __init__(self, name):
        super().__init__(name, bounds=(24, 24))
        ks, zs = zcurve()
        self.pre += ['v.raw = v.p >= 20;', 'v.sw = v.p == 21 || (v.p >= 6 && v.p <= 10);', 'v.h = v.raw ? 0 : math.mod(v.p - 1, 5);', 'v.k = math.min(3, v.h);',
                     'v.fix = !v.raw && v.a >= 10;', 'v.tt = math.min(78, v.t - (v.sw ? v.u : 0) + (v.raw ? 0 : (v.a + (v.fix ? -10 : 90)) * 5));', 'v.f = v.sw && !v.raw ? v.goal / 600 : 1;',
                     f"v.z = v.sw ? {FULL} * v.f * (1 - math.clamp((v.u - 31) / 5, 0, 1)) + math.clamp((v.u - 31) / 5, 0, 1) : (v.tt < 9 ? {held.curve('v.tt', ks, zs)} : (2 + v.tt * 4 / 78) * {FULL / 6:.5f});",
                     'v.wb = v.sw ? math.max(0, 1 - v.u / 2) : 1;']                       # let go early: two ticks from there into the swing
        w = wobble()
        at = lambda i: ''.join(f'v.k == {k} ? {held.curve("v.u", range(len(r)), [x[i] for x in r])} : (' for k, r in w.items()) + '0' + ')' * len(w)
        self.pre += [f'v.w{i} = v.sw || v.raw || v.k == 0 ? 0 : ({at(i)});' for i in range(3)]
        self.keyed, self.t0, self.t1 = {}, 0, ST + 58

    def chain(self, p):
        self.bone(p, 'wob', pos=[0, 'v.w0 * 16', '0 - v.w1 * 16'])
        self.bone(p, 'base', 'wob')
        self.bone(p, 'push', 'base', turn=['0 - v.w2', 0, 0])
        self.bone(p, 'turn', 'push')
        self.bone(p, 'size', 'turn', scale='v.raw ? 1 : v.z')
        self.bone(p, 'lift', 'size', pos=[0, f'v.raw ? 0 : {OFF:.4f} * math.clamp(({LS} * v.z - 1.05) / 0.5, 0, 1)', 0])
        for i, ks in enumerate(path()):
            M = [(R, b + ([0, lift(t) * (t < 34), 0] if i else 0)) for t, (b, R) in enumerate(ks)]
            k = held.tracks(range(len(M)), M, np.zeros(3), tol=(.1, .5), ref=np.zeros(3))
            self.key(i, p + '_base', {'position': k['position']}, 1)
            self.key(i, p + '_turn', {'rotation': k['rotation']}, 1)
        self.fixed(p)
        return 'lift'

    def key(self, i, bone, ch, kind=0):
        """Keyframes for the stance (i = 0) or the swing; kind 0: its shape, 1: where it is (not in the models that stand still), 2: only with "fixed"."""
        if ch:
            self.keyed.setdefault((i, kind), {})[bone] = ch

    def fixed(self, p, part=lambda i, t: 1.):
        """From his hands to today's point."""
        for i, ks in enumerate(path()):
            self.key(i, p + '_wob', held.tracks(range(len(ks)), [(np.eye(3), (fixed(i, t) - b) * part(i, t)) for t, (b, _) in enumerate(ks)], np.zeros(3), tol=(.2, 1), ref=np.zeros(3)), 2)

    def write(self, out, folder='v2'):
        super().write(out, folder)
        e, a = f'entity/hel_weapons/{self.name}.entity.json', f'animations/hel_weapons_{self.name}.animation.json'
        ent, an = json.loads(out[e]), json.loads(out[a])
        d = ent['minecraft:client_entity']['description']
        for (i, kind), bones in self.keyed.items():
            n = f'{"sw" if i else "st"}{kind}'
            ident = f'{SC.AID}{self.name}.{n}'
            an['animations'][ident] = {'loop': 'hold_on_last_frame', 'animation_length': (58 if i else ST) / 20, 'anim_time_update': f'math.min(v.u, 57.9) / 20' if i else 'math.min(v.tt, 77.9) / 20', 'bones': bones}
            d['animations'][n] = ident
            w = '(v.sw ? 1 - v.wb : 0)' if i else 'v.wb'
            d['scripts']['animate'].append({n: (f'v.raw ? (v.sw ? {i} : {1 - i}) : {w}', f'v.raw ? 0 : {w}', f'v.fix ? {w} : 0')[kind]})
        out[e], out[a] = SC.dumps(ent), SC.dumps(an)

    def entity(self):
        return self

    ts = (30.,)


class Giant(Chop):
    def __init__(self, light):
        super().__init__('v2_leek_giant')
        m, tex = art.get('aura'), art.get('aura').tex[0]
        self.part('l', [tex, np.tile(np.array([250, 255, 254, 255], np.uint8), (*tex.shape[:2], 1))], pick=f'v.sw && v.u >= {IMP} && v.u < {IMP + .7}')
        top, qs = self.chain('l'), held.quads('aura')
        F = solved()
        L = [[pose.leek_local({k: v * (.8 if s5.giant(a + t) > 1.3 else 1) for k, v in s5.at(F, a + t)[1].items() if k in m.bones}) for t in range(n + 1)] for a, n in ((0, ST), (ST, 36))]
        for b in m.bn:
            pv = m.bones[b][1]
            self.bone('l', b, top if b == 'leek' else 'leek', pivot=pv, cubes=[self.quad(q, pv, tex.shape) for q in qs[b]],
                      **(dict(turn=[0, 'math.mod(v.t * 9, 360)', 0]) if b == 'halo' else {}))
            if b.startswith('leaf'):
                for i in (0, 1):
                    k = held.tracks(range(len(L[i])), [x[b] if b in x else (np.eye(3), np.zeros(3)) for x in L[i]], np.zeros(3), tol=(9, 1.2), ref=np.zeros(3))
                    if k:
                        self.key(i, f'l_{b}', k)
        self.hide('l', 'roots', 'v.z < 2.9 && !v.raw || v.raw && (v.sw ? v.u > 33.8 : v.t < 17)')

    @staticmethod
    def quad(q, pv, size):
        P, U, f = q
        d = U[3] - U[0]
        c = cube(P.mean(0) - pv, P.max(0) - P.min(0), {f: (U[0][0], U[0][1], d[0], d[1])})
        c['uv'] = {f: {a: [SC.r3(x) for x in b] for a, b in c['uv'][f].items()}}
        return c

    def drawn(self, t):
        return self.faces('l') - 60


class Fed(Chop):
    """What he takes: a burst's worth of pink notes climbs the leek and stays, circling it. j = which hit."""

    def __init__(self, light, j):
        super().__init__(f'v2_leek_fed{j + 1}')
        for i, k in enumerate(('8p', '4p')):
            sh, p = note(k, light), f'n{i}'
            self.part(p, [sh.tex])
            top = self.chain(p)
            self.bone(p, 'ring', top, turn=[0, f'v.raw ? 0 : 0 - math.mod(v.t * {.13 * 57.2958:.4f}, 360)', 0])
            for n in (i, i + 2):
                a = n * 1.57 + j * .5
                y = f'math.min(32, (v.t - {1 + n * .4:g}) * 4.6)'
                y = f'({6 * LS - OFF:.3f} + {LS} * ({y} > 10 ? {y} - {3 * j} : {y}))'
                self.bone(p, f'a{n}', 'ring', pos=[r3(math.cos(a) * (5 + j * 1.5) * LS), y, r3(math.sin(a) * (5 + j * 1.5) * LS)], scale=f'v.t > {1 + n * .4:g} ? {.30 * LS:.4f} : 0')
                self.bone(p, f'b{n}', f'a{n}', turn=[0, 'math.mod(v.t * 17.4, 360)', 0], cubes=sh.cubes)

    def drawn(self, t):
        return self.faces('n0') + self.faces('n1')


r3 = SC.r3


# ---------------------------------------------------------------- Quaver on the tip

@functools.lru_cache(None)
def rider_path():
    """[(place in pixels, how much of the way up the leek counts)] per tick, stance then swing: place + up * TIP * scale * part."""
    F, o = solved(), []
    H0 = s5.at(F, 0)[2]['P'] * BODY
    head = pose.anchor(F, 'head:0')
    for t in range(ST + 21 + IMP):
        if t <= ST + IMP:
            u = min(1, max(0, (t - 1) / 7))
            e = u * u * (3 - 2 * u)
            b, _ = path()[0][t] if t < ST else path()[1][t - ST]
            o.append((H0 * (1 - e) + (b + [0, .5 + lift(t - ST), 0]) * e + [0, 4 * math.sin(math.pi * u), 0], e))
        else:                                                     # thrown off, a long way round, onto his head
            u = (t - ST - IMP) / 20
            b, _ = path()[1][IMP]
            h = head[int(t * pose.SR)] * BODY
            o.append(((b + [0, .5 + lift(IMP), 0]) * (1 - u) + h * u + [0, 96 * 4 * u * (1 - u) * .9, -60 * math.sin(math.pi * u)], 1 - u))
    return o


class Rider(Chop):
    def __init__(self, light):
        super().__init__('v2_leek_rider')
        self.t1 = ST + IMP + 20
        m = art.get('angel')
        tex, qs, F = m.tex[0], held.quads('angel'), solved()
        self.pre += [f'v.zz = v.raw ? 1 : (v.sw ? {FULL} * v.f : v.z);']
        self.part('q', [tex], show=f'!v.sw || v.u < {IMP + 20}')
        self.bone('q', 'wob', pos=[0, 'v.w0 * 16', '0 - v.w1 * 16'])
        self.bone('q', 'base', 'wob')
        self.bone('q', 'far', 'base', scale='v.zz')
        self.bone('q', 'up', 'far')
        self.bone('q', 'near', 'up', scale=f'{BIG * BODY:.4f} / v.zz')
        Q = [[(s5.at(F, a + t)[2]) for t in range(n + 1)] for a, n in ((0, ST), (ST, IMP + 20))]
        rp = rider_path()
        for i, (a, n) in enumerate(((0, ST), (ST, IMP + 20))):
            ts = range(n + 1)
            up = [(path()[i][min(t, IMP) if i else t][1][:, 1]) * TIP * rp[a + t][1] for t in ts]
            I = np.eye(3)
            self.key(i, 'q_base', held.tracks(ts, [(I, rp[a + t][0]) for t in ts], np.zeros(3), tol=(.15, 1), ref=np.zeros(3)), 1)
            self.key(i, 'q_up', held.tracks(ts, [(I, v) for v in up], np.zeros(3), tol=(.03, 1), ref=np.zeros(3)), 1)
        self.fixed('q', lambda i, t: rp[(ST if i else 0) + t][1])
        for b in m.bn:
            pv = m.bones[b][1]
            par = m.bones[b][0]
            self.bone('q', f'x{b}', f'x{par}' if par else 'near', pivot=pv, cubes=[Giant.quad(q, pv, tex.shape) for q in qs.get(b, ())])
            for i in (0, 1):
                L = [(q['R'], np.zeros(3)) if b == 'quaver' else pose.quaver_local(q).get(b, (np.eye(3), np.zeros(3))) for q in Q[i]]
                # the film's parts turn about their own joints
                k = held.tracks(range(len(L)), L, np.zeros(3), tol=(.08, 2.5), ref=np.zeros(3))
                if k:
                    self.key(i, f'q_x{b}', k)

    def drawn(self, t):
        return self.faces('q')


# ---------------------------------------------------------------- the stage and the slam: the film's own drawing

def stage(s, t):
    s5.world_(s, solved(), t)


def swing(s, u):
    s5.world_(s, solved(), min(ST + u, ST + IMP - .01))


def slam(light):
    """The film's bolts are hundreds of little boxes; here each is a handful of long ones. Bedrock: half the bolts, half the notes."""
    real, notes_ = s5.bolt, s5.notes_

    def bolt(s, a, b, seed=0, w=1., **k):
        if light and seed % 2:
            return
        L = np.linalg.norm(b - a)
        if L < 4:
            return
        r, m = np.random.default_rng(seed), max(3, int(L / (13 if light else 9)))
        d = (b - a) / L
        side = np.cross(d, [0, 1., 0])
        P = a + (b - a) * np.linspace(0, 1, m + 1)[:, None] + side * (r.uniform(-1, 1, m + 1) * 5 * np.r_[0, np.ones(m - 1), .4])[:, None]
        P[1:, 1] += r.uniform(-1, 3, m)
        fx.seg(s, P[:-1], P[1:], w * 1.5, ['w' if i % 3 == 0 else 'h' if i % 3 == 1 else 'p' if i == m - 1 else 't' for i in range(m)])

    def go(s, q):
        s5.bolt, s5.notes_ = bolt, (lambda s, L, *k: notes_(s, L[::2], *k)) if light else notes_
        try:
            s5.world_(s, solved(), ST + IMP + q)
        finally:
            s5.bolt, s5.notes_ = real, notes_
    return go


def after(s, q):
    s5.world_(s, solved(), ST + IMP + q)


def hit(s, u):
    fx.chunks(s, u, (0, 18, -6), 16, 3.4, 7, ('w', 'p', 'p', 'h', 'q'), 1.5, .12, .7, seed=0, floor=False)
    s.ring(0, 0, 10 + u * 6, 2.2, ('w', 'p', 'q'), keep=1 - fx.C1((u - 2) / 4), seed=0)


def add(n, make, a, b, span, thin=1., me=False, **k):
    """make: film code, or slam, which wants to know for whom."""
    draw = None if make is slam else make
    TAKES[n] = lambda light: Take('v2_' + n, draw or make(light), a, b, span, light=light, thinner=thin if light else 1, **k)
    if me:                                                        # for whoever stands in the middle of it without the camera pulling back
        TAKES[n + '_me'] = lambda light: Take('v2_' + n + '_me', draw or make(light), a, b, span, light=light, thinner=thin if light else 1, keep=far(30), **k)


TAKES['leek_giant'] = Giant
TAKES['leek_rider'] = Rider
for _j in range(3):
    TAKES[f'leek_fed{_j + 1}'] = functools.partial(Fed, j=_j)
add('leek_stage', stage, 0, ST, 100, .7, True, bounds=(24, 24))
add('leek_stage2', swing, 0, IMP, 100, .7, True, bounds=(24, 24))
add('leek_slam', slam, 0, 22, 176, .6, True, bounds=(30, 20))
add('leek_after', after, 22, 52, 176, .7, bounds=(30, 16))
add('leek_hit', hit, 0, 7, 56)
