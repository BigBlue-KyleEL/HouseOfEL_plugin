"""ducky's leek on Bedrock: the held item (leek, hologram, Quaver, all clips of every skill, seen by others and by himself) and
his body clips. BOTH items carry BOTH forms, so what shows depends only on the running clip: whichever tick the item itself
changes on, nobody sees a jump.

How the item learns what plays: the body clip writes its number and start on the player (timeline), and the server puts the
same number on him a second way (mark). Space: the toolkit's (+x his right, -z ahead); the files mirror x."""
import json

import numpy as np

from clips import BIG, BIG_FP, BODY, FS, HERE, LEEK, PARENT, PIVOT, SC, TURNED, inv, level, mul, outside, own  # first: it sets the paths
import art
import s2
import s8
import spell
import stance

cube, dumps, euler, near, png, r3, rot, thin, tkey = SC.cube, SC.dumps, SC.euler, SC.near, SC.png, SC.r3, SC.rot, SC.thin, SC.tkey
TP, GID, AID, RID = 'animation.hel_weapons.tp.ducky_', 'geometry.hel_weapons.leek.', 'animation.hel_weapons.leek.', 'controller.render.hel_weapons.leek.'
OUT, OWN = outside(), own()
IDS = {n: i + 1 for i, n in enumerate(OUT)}                       # the number a clip has on the player
UP = ('leek_ready', 'aura_ready', 'to_aura', 'to_leek', 'note_tap_a', 'note_tap_b', 'note_solo_in', 'note_solo', 'note_solo_out',
      'chop_swing', 'return_39', 'pearl_throw', 'pearl_land', 'encore', 'slash_throw', 'guard_in', 'guard', 'guard_hit', 'guard_down')
# blocks of limb swing (the game's own step counter: 4 x the ground covered, at most 1 a tick) per clip tick: feet that don't slide
STEP = {'leek_walk': .8634, 'aura_walk': .8634, 'leek_run': 1., 'aura_run': 1.,
        **{n: round(4 * s8.SP8 / 16, 4) for n in ('leek_st_walk', 'aura_st_walk', 'guard_low_walk')}}
# what he sees himself in each of them
SELF = {**{n: n for n in OWN}, 'aura_ready': 'aura_idle', 'note_tap_a': 'note_tap', 'note_tap_b': 'note_tap', 'note_solo_in': 'note_solo', 'note_solo_out': 'leek_ready',
        'note_jet_in': 'note_jet', 'note_jet_out': 'leek_ready', 'note_jet_fall': 'leek_ready', 'note_jet_land': 'leek_ready', 'note_push': 'note_solo', **{f'sonic_hop{i}_{s}': f'sonic_hop{i}' for i in (1, 2, 3) for s in 'rl'},
        'sonic_flip': 'sonic_hop3', 'sonic_stop': 'aura_idle', 'chop_stance': 'aura_idle', 'chop_hurt_1': 'aura_idle', 'chop_hurt_2': 'aura_idle', 'chop_hurt_3': 'aura_idle', 'chop_swing': 'aura_idle',
        'pearl_throw': 'leek_ready'}
Q = np.diag([-1., 1, -1])                                         # his own view is bound to the body: +z goes into the screen there
O = np.array([0, 24., 0])                                         # where a bound bone stands
HAND = O - [6, 15, 1]                                             # a point of the resting body -> the item, when the hand carries it
EYE = np.array([0, 27.4, -.7])
MID = np.array([0, 4.6, 0])                                       # the middle of the hologram
SINK = .7                                                         # the films' head was higher than a skin's (32, a hat's 32.5)
TEX = (256, 64)
FORM = {'l': 'leek', 'a': 'aura'}
BIRD = {'l': 'quaver', 'a': 'angel'}
# a cube's corners, and which of them are a face's top left, top right, bottom left, bottom right (the scythe's view.F)
UNIT = ((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), (0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))
F = {'north': (2, 3, 1, 0), 'south': (7, 6, 4, 5), 'west': (3, 7, 0, 4), 'east': (6, 2, 5, 1), 'down': (4, 5, 0, 1), 'up': (3, 2, 7, 6)}
NAMES = {(0, 0, -1): 'north', (0, 0, 1): 'south', (-1, 0, 0): 'west', (1, 0, 0): 'east', (0, -1, 0): 'down', (0, 1, 0): 'up'}


def num(v, n=3):
    return f'{round(float(v), n) + 0.:g}'


# ---------------------------------------------------------------- shapes

def quads(name):
    """{bone: [(corners TL TR BL BR, uv of them in texels, face)]}"""
    return quads_of(art.get(name))


def quads_of(m):
    o = {}
    for q, n, u, b in zip(m.Q, m.N, m.U, m.B):
        f = NAMES[tuple(int(round(x)) for x in n)]
        lo, hi = q.min(0), q.max(0)
        want = [lo + np.array(UNIT[i], float) * (hi - lo) for i in F[f]]
        at = [int(np.argmin(np.abs(q - w).sum(1))) for w in want]
        U = np.array([u[i] for i in at], float)
        assert abs(U[0][1] - U[1][1]) < .01 and abs(U[0][0] - U[2][0]) < .01, (m.name, f, U)
        o.setdefault(m.bn[b], []).append((np.array(want), U, f))
    return o


def flat(qs, tex, z=1.):
    """One thin cube with one face per quad. tex: (w, h) of its picture; the file counts in TEX."""
    out, k = [], (TEX[0] / tex[0], TEX[1] / tex[1])
    for q, u, f in qs:
        q = q * z + O
        d = u[3] - u[0]
        c = cube(q.mean(0), q.max(0) - q.min(0), {f: (u[0][0] * k[0], u[0][1] * k[1], d[0] * k[0], d[1] * k[1])})
        c['uv'] = {f: {a: [r3(x, 4) for x in b] for a, b in c['uv'][f].items()}}
        out.append(c)
    return out


ROWS, LOW, HIGH = 64, -6., 17.                                    # the hologram's picture: a row per third of a unit of height


def ghost():
    """The hologram's skin: the leek's own shape in cells twice as big (it is drawn 1.5 times as big and see-through), in as few
    panels as possible: a third of the faces. The wide side is its glass, the narrow ones its bright rim. {bone: [(low, high, normal)]}"""
    m, u, out = art.get('aura'), .75 * art.LS, {}
    for b in m.bn:
        if b in ('roots', 'halo'):
            continue
        q = np.array([q for q, x in zip(m.Q, m.B) if m.bn[x] == b])
        n = np.array([n for n, x in zip(m.N, m.B) if m.bn[x] == b])
        org = q.min((0, 1))
        size = np.round((q.max((0, 1)) - org) / u).astype(int)
        size += size % 2
        solid = np.zeros(size, bool)                              # what is inside: between each front face and the back face behind it
        for x in range(size[0]):
            for y in range(size[1]):
                c = org[:2] + (np.array([x, y]) + .5) * u
                hit = (np.abs(n[:, 2]) > .5) & (q[:, :, :2].min(1) < c).all(1) & (q[:, :, :2].max(1) > c).all(1)
                zs = sorted((round((v[0, 2] - org[2]) / u), k[2] > 0) for v, k in zip(q[hit], n[hit]))
                for (z0, back0), (z1, back1) in zip(zs, zs[1:]):
                    if not back0 and back1:
                        solid[x, y, z0:z1] = True
        big = solid.reshape(size[0] // 2, 2, size[1] // 2, 2, size[2] // 2, 2).sum((1, 3, 5)) >= 2
        V = {tuple(v) for v in np.argwhere(big)}
        planes = {}
        for v in V:
            for nn in NAMES:
                if tuple(np.add(v, nn)) not in V:
                    ax = int(np.argmax(np.abs(nn)))
                    i, j = [k for k in range(3) if k != ax]
                    planes.setdefault((nn, v[ax] + (nn[ax] > 0)), set()).add((v[i], v[j]))
        P = []
        for (nn, at), cells in planes.items():
            ax = int(np.argmax(np.abs(nn)))
            i, j = [k for k in range(3) if k != ax]
            while cells:                                          # the biggest rectangle first
                best = (0,)
                for x, y in cells:
                    ww, h = 99, 0
                    while ww and (x, y + h) in cells:
                        k = 0
                        while k < ww and (x + k, y + h) in cells:
                            k += 1
                        ww, h = k, h + 1
                        if ww * h > best[0]:
                            best = (ww * h, x, y, ww, h)
                _, x, y, w, h = best
                cells -= {(x + a, y + c) for a in range(w) for c in range(h)}
                lo, hi = np.zeros(3), np.zeros(3)
                lo[ax] = hi[ax] = at
                lo[i], hi[i], lo[j], hi[j] = x, x + w, y, y + h
                P.append((org + lo * 2 * u, org + hi * 2 * u, nn))
        out[b] = P
    return out


def ghost_cubes(ps):
    out = []
    row = lambda y: (np.clip(y, LOW, HIGH) - LOW) / (HIGH - LOW)
    for lo, hi, n in ps:
        f = NAMES[n]
        col = .125 if abs(n[2]) else .625                         # texture is 2 cells wide: glass, rim
        if f in ('up', 'down'):
            v = 1 - row(lo[1])
            uv = (col * TEX[0], v * TEX[1], .02 * TEX[0], .001 * TEX[1])
        else:
            uv = (col * TEX[0], (1 - row(hi[1])) * TEX[1], .02 * TEX[0], (row(hi[1]) - row(lo[1])) * TEX[1])
        c = cube((lo + hi) / 2 + O, hi - lo, {f: uv})
        c['uv'] = {f: {a: [r3(x, 4) for x in b] for a, b in c['uv'][f].items()}}
        out.append(c)
    return out


BOLTS = 10                                                        # different little bolts that run over the Aura leek, one after the other


def bolts(k, z):
    """Film 1's crackle: thin jagged lines along the leek, white with a turquoise end. Two crossing planes a piece."""
    out = []
    for i in range(2 if z == 1 else 1):
        r = np.random.default_rng((41, k, i))
        a, y = r.uniform(0, 6.28), r.uniform(0, 26)
        p = np.array([np.cos(a) * 2.6, y, np.sin(a) * 2.6])
        q = (p + [r.uniform(-3, 3), r.uniform(5, 9), r.uniform(-3, 3)]) * 1.15
        P = p + (q - p) * np.linspace(0, 1, 4)[:, None] + np.r_[[np.zeros(3)], r.uniform(-1, 1, (2, 3)), [np.zeros(3)]]
        for j, (u, v) in enumerate(zip(P[:-1], P[1:])):
            u, v = u * art.LS * z + O, v * art.LS * z + O
            d, w = v - u, (.42 if j < 2 else .3) * z
            L = np.linalg.norm(d)
            ang = np.array([np.degrees(np.arccos(d[1] / L)), np.degrees(np.arctan2(d[0], d[2])), 0])
            m, col = (u + v) / 2, (64 if j < 2 else 192, 32, 1, 1)
            for size, f in (((w, L + .1, 0), 'south'), ((0, L + .1, w), 'west')):
                c = cube(m, size, {f: col})
                c['pivot'], c['rotation'] = [r3(-m[0]), r3(m[1]), r3(m[2])], [r3(-ang[0], 1), r3(-ang[1], 1), 0]
                out.append(c)
    return out


HI, WHITE = np.array([134, 238, 226.]), np.array([250, 255, 254.])
BAND = 13                                                         # pictures for one climb of the bright band (39 ticks)


def ghost_pics():
    """Light with lines across, a brighter band climbing, the end below his fist fading out."""
    out = []
    for i in range(BAND):
        im = np.zeros((ROWS, 8, 4))
        y = HIGH - (np.arange(ROWS) + .5) * (HIGH - LOW) / ROWS
        line = np.floor(y / .34) % 4 == 0
        up = LOW - 3 + (HIGH - LOW + 6) * i / BAND
        band = np.abs(y - up) < 1.4
        breath = 1 + .12 * np.sin(2 * np.pi * i / BAND)
        for x, base in ((slice(0, 4), .34), (slice(4, 8), .72)):
            a = np.where(line, base * 1.5 if base < .5 else .85, base) * breath
            a = np.where(band, a + .2, a) * np.interp(y, [LOW, 0], [.33, 1])
            c = np.where((line | band)[:, None], HI * .45 + WHITE * .55, HI)
            im[:, x, :3], im[:, x, 3] = c[:, None], (np.clip(a, 0, .92) * 255)[:, None]
        out.append(im.round().astype(np.uint8))
    return out


# ---------------------------------------------------------------- motion

def tracks(ts, M, pivot, z=1., tol=(.04, .6), ref=None, shift=None, name=''):
    """A bone's keys. M: its (R, t) under its parent, both in shape units; pivot in shape units; z: how big the shape is drawn."""
    prev, rk, pk, sk = ref, [], [], []
    for t, (R, T) in zip(ts, M):
        s = np.cbrt(np.linalg.det(R))
        if s < 1e-4:
            s, R = 1e-4, np.eye(3) * 1e-4
        prev = near(euler(R / s), prev)
        rk.append((t, prev))
        pk.append((t, (R @ pivot + T - pivot) * z + (0 if shift is None else shift)))
        sk.append((t, np.array([s])))
    o = {}
    f = lambda q: [r3(-q[0], 2), r3(q[1], 2), r3(q[2], 2)]
    g = lambda q: [r3(-q[0], 1), r3(-q[1], 1), r3(q[2], 1)]
    for k, keys, tl, w, rest in (('position', pk, tol[0], f, 0), ('rotation', rk, tol[1], g, 0), ('scale', sk, .015, lambda q: r3(q[0]), 1)):
        if max(np.abs(v - rest).max() for _, v in keys) < tl / 2:
            continue
        keys = thin(keys, tl)
        o[k] = w(keys[0][1]) if len(keys) == 1 or all(np.abs(v - keys[0][1]).max() < tl / 2 for _, v in keys) else {tkey(t): w(v) for t, v in keys}
    return o


def local(M, parent):
    return {b: mul(inv_s(M[parent[b]]), v) if parent[b] else v for b, v in M.items()}


def inv_s(a):
    R = np.linalg.inv(a[0])
    return R, -R @ a[1]


def clip(c):
    """-> {bone: channels} of one clip: the leek (and the hologram over it), Quaver on each of his carriers."""
    ml, mq = art.get(c.form), art.get(BIRD['a' if c.form == 'aura' else 'l'])
    fp, ts, bones = c.view == 'fp', list(range(c.n + 1)), {}
    par = lambda m: {b: m.bones[b][0] for b in m.bn}
    z = FS if fp else 1.
    ref = np.zeros(3)
    out = (lambda a: (Q @ a[0], Q @ (a[1] + EYE))) if fp else (lambda a: (a[0], a[1] + HAND))
    L = [local({b: (v[0] / z, v[1] / z) if b != 'leek' else v for b, v in x.items()} if not fp else {b: (v[0] / z, v[1]) for b, v in x.items()}, par(ml)) for x in c.leek]
    for b in ml.bn:
        pv = ml.bones[b][1]
        if b == 'leek':
            bones['leek'] = tracks(ts, [out(x[b]) for x in L], np.zeros(3), 1., shift=-O, ref=ref)
            continue
        if b == 'halo':                                           # it spins by itself on top (see 'spin')
            continue
        M = [(x[b][0], x[b][1] / z) for x in L]
        k = tracks(ts, M, pv, z, ref=ref)
        if k:
            bones[b] = k
            if not fp and b.startswith('leaf'):                   # the hologram's leaves swing a little wider
                bones['o_' + b] = {ch: v if ch != 'rotation' else wider(v) for ch, v in k.items()}
    big = BIG_FP if fp else BIG
    for pre, on, move in ((('e', 'eye', out),) if fp else (('h', 'head', lambda a: (a[0], a[1] - [0, SINK, 0])), ('r', 'root', lambda a: (a[0], a[1] + O)))):
        if on not in c.on:
            continue
        X, last = [], None
        first = next(x for x, w in zip(c.quav, c.on) if w == on)
        for x, w in zip(c.quav, c.on):
            last = x if w == on else last or first
            X.append(local(last, par(mq)))
        for b in mq.bn:
            pv = mq.bones[b][1]
            if b == 'quaver':
                bones[f'{pre}_{b}'] = tracks(ts, [(lambda a: (a[0] / big, a[1]))(move(x[b])) for x in X], np.zeros(3), 1., shift=-O, ref=ref)
            else:
                k = tracks(ts, [x[b] for x in X], pv, big, tol=(.04, 1.2), ref=ref)
                if k:
                    bones[f'{pre}_{b}'] = k
    return bones


def wider(v):
    w = lambda q: [r3(x * 1.12, 1) for x in q]
    return {t: w(q) for t, q in v.items()} if isinstance(v, dict) else w(v)


# ---------------------------------------------------------------- his body

def body(c, up):
    """The clip for the player: his own arms, legs and hips instead of the game's, his look on top, nothing in his own view."""
    ts, bones = list(range(c.n + 1)), {}
    X = [local(w, PARENT) for w in c.body]
    low = c.name in stance.CL and not up                          # the game's own crouch moves him too: here every place is ours alone
    if up and c.name in TURNED:
        X = [{**x, 'body': mul(inv(level(w)), w['body'])} for x, w in zip(X, c.body)]
    for b in BODY:
        if up and b in ('root', 'waist', 'rightLeg', 'leftLeg'):
            continue
        k = tracks(ts, [x[b] for x in X], np.array(PIVOT[b], float), tol=(.03, .4), ref=np.zeros(3))
        look = ' + q.target_x_rotation', ' + q.target_y_rotation', ''
        own_ = lambda v, i, turn: f'v.is_first_person ? 0 : {num(v)}{look[i] if b == "head" and turn else ""}{" - this" if turn or low else ""}'
        w = lambda v, turn: {t: [own_(x, i, turn) for i, x in enumerate(q)] for t, q in v.items()} if isinstance(v, dict) else [own_(x, i, turn) for i, x in enumerate(v)]
        bones[b] = {'rotation': w(k.get('rotation', [0, 0, 0]), True)}
        if 'position' in k:
            bones[b]['position'] = w(k['position'], False)
        elif low:
            bones[b]['position'] = w([0, 0, 0], False)
        elif b in ('rightArm', 'leftArm', 'rightLeg', 'leftLeg', 'root'):
            bones[b]['position'] = [0, 0, 0]
    bones['rightItem'] = {'rotation': ['v.is_first_person ? 0 : 0 - this'] * 3}
    a = {'loop': True if c.loop else 'hold_on_last_frame', 'animation_length': r3(c.n / 20, 4), 'bones': bones, 'timeline': timeline(IDS[c.name])}
    if c.name in STEP:
        a['anim_time_update'] = f'math.mod(q.modified_distance_moved * {num(1 / 20 / STEP[c.name], 5)}, {num(c.n / 20, 4)})'
    return a


def layer(c, rest):
    """A hit in the Chop's stance, on top of the stance's own clip: how far each bone is from `rest` (the stance at tick 20, where the
    clip was made). Added angles, so it plays under a controller of its own (BedrockFx.tpLayer); back to nothing at the end."""
    near0, bones = [local(w, PARENT) for w in c.body], {}
    home = local(rest, PARENT)
    for b in BODY:
        pv = np.array(PIVOT[b], float)
        r0 = near(euler(home[b][0]), np.zeros(3))
        prev, rk, pk = r0, [], []
        for t, x in enumerate(near0):
            w = min(1, (c.n - t) / 3)
            prev = near(euler(x[b][0]), prev)
            rk.append((t, (prev - r0) * w))
            pk.append((t, ((x[b][0] @ pv + x[b][1]) - (home[b][0] @ pv + home[b][1])) * w))
        o = {}
        for ch, keys, tl, sg, d in (('rotation', rk, .4, (-1, -1, 1), 1), ('position', pk, .03, (-1, 1, 1), 2)):
            if max(np.abs(v).max() for _, v in keys) > tl:
                o[ch] = {tkey(t): [f'v.is_first_person ? 0 : {num(r3(k * a, d))}' for k, a in zip(v, sg)] for t, v in thin(keys, tl)}
        if o:
            bones[b] = o
    return {'loop': False, 'animation_length': r3(c.n / 20, 4), 'bones': bones}


def timeline(i):
    """The same two public player variables the scythe uses (nobody but a spear needs them)."""
    if not i:
        return {'0.0': 'v.fp_melee_spear_use_attachable_rotation_z = 0;'}
    return {'0.0': f'v.fp_melee_spear_use_attachable_rotation_z = {i}; v.fp_melee_spear_attack_attachable_rotation_z = q.life_time;'}


# ---------------------------------------------------------------- the item

def table(var, d, other='0'):
    """d: {number: value}; as a tree, so the longest way through is short."""
    ks = sorted(d)

    def go(a):
        if len(a) == 1:
            return f'({var} == {a[0]} ? {d[a[0]]} : {other})'
        m = len(a) // 2
        return f'({var} < {a[m]} ? {go(a[:m])} : {go(a[m:])})'
    return go(ks)


def curve(x, xs, ys):
    s = num(ys[-1])
    for i in range(len(xs) - 1, 0, -1):
        k = (ys[i] - ys[i - 1]) / (xs[i] - xs[i - 1])
        s = f'({x} < {num(xs[i])} ? {num(ys[i - 1])} + {num(k, 5)} * ({x} - {num(xs[i - 1])}) : {s})'.replace('+ -', '- ')
    return f'({x} < {num(xs[0])} ? {num(ys[0])} : {s})'


UPAT = {n: t for t, n in s2.ORDER}                                # to_aura: the part turns; the rest at the flash
DOWNAT = {n: t for t, n in s2.DORD}
FLASH = s2.FL


def carrier(c, on, var):
    """A formula: Quaver sits on `on` at tick var of this clip."""
    runs, o = [], []
    for t, w in enumerate(c.on):
        if not runs or runs[-1][0] != w:
            runs.append([w, t, t])
        runs[-1][2] = t
    o = [('' if a == 0 else f'{var} >= {num(a - .5)}') + (' && ' if a and b < c.n else '') + ('' if b >= c.n else f'{var} < {num(b + .5)}') for w, a, b in runs if w == on]
    return '0' if not o else '1' if '' in o else ' || '.join(f'({x})' for x in o)


def logic(base):
    I = IDS
    dur = {i: num(99999 if OUT[n].loop else OUT[n].n / 20 + {'chop_stance': 3, 'pearl_throw': 12, 'slash_throw': 12}.get(n, .5)) for n, i in I.items()}
    time = {i: (f'math.mod(c.owning_entity->q.modified_distance_moved * {num(1 / STEP[n], 5)}, {OUT[n].n})' if n in STEP else f'math.mod(v.st, {OUT[n].n})' if OUT[n].loop
                else f'math.min(v.st, {OUT[n].n})') for n, i in I.items()}
    aura = lambda n: 1 if n.startswith(('aura', 'sonic', 'chop', 'guard')) else 0
    ta, tl = I['to_aura'], I['to_leek']
    here = {}
    for n, i in I.items():
        h, r = carrier(OUT[n], 'head', 'v.t'), carrier(OUT[n], 'root', 'v.t')
        here[i] = f'({h}) ? 1 : (({r}) ? 2 : 0)'.replace('(1) ? 1 : ((0) ? 2 : 0)', '1').replace('(0) ? 1 : ((1) ? 2 : 0)', '2')
        here[i] = f'({here[i]})' if '?' in here[i] else here[i]
    return [
        'v.fp = c.is_first_person && c.owning_entity->q.is_local_player ? 1 : 0; v.now = c.owning_entity->q.life_time;',
        'v.i1 = c.owning_entity->v.fp_melee_spear_use_attachable_rotation_z ?? 0; v.s1 = c.owning_entity->v.fp_melee_spear_attack_attachable_rotation_z ?? 0;',
        'v.mk = c.owning_entity->q.mark_variant ?? 0;',
        '(v.mk != v.mp) ? { v.mp = v.mk; v.s2 = v.now - math.floor(v.mk / 256) / 20; };',
        'v.i2 = math.mod(v.mk, 64);',
        f"v.l1 = {table('v.i1', dur)}; v.l2 = {table('v.i2', dur)};",
        'v.ok = v.i1 > 0 && v.now >= v.s1 - 0.1 && v.now - v.s1 < v.l1;',
        f"v.sk = v.ok ? v.i1 : (v.i2 > 0 && v.now - v.s2 < v.l2 ? v.i2 : {I['aura_ready'] if base else I['leek_ready']}); v.ss = v.ok ? v.s1 : v.s2;",
        'v.st = math.max(0, v.now - v.ss) * 20;',
        # a new clip: the one before stays where it was and goes away in an eighth of a second
        '(v.sk != v.a || v.ss != v.as) ? { v.w = (v.a == 0 || v.a == v.sk) ? 1 : 0; v.b = v.a; v.tb = v.t; v.a = v.sk; v.as = v.ss; };',
        'v.w = math.min(1, v.w + q.delta_time * 8);',
        f"v.t = {table('v.sk', time)};",
        # which form each part has
        f'v.m = v.sk == {ta} ? 1 : (v.sk == {tl} ? 2 : 0); v.f = v.m == 0 ? {base} : (v.m == 1 ? v.t >= {FLASH} : v.t < {FLASH});',
        *[f'v.f{i} = v.m == 0 ? {base} : (v.m == 1 ? v.t >= {UPAT.get(p, FLASH)} : v.t < {DOWNAT.get(p, FLASH)});' for i, p in enumerate(('roots', 'leaf0', 'leaf1', 'leaf2', 'leaf3', 'leaf4', 'halo'))],
        f'v.fl = (v.m > 0 && v.t >= {FLASH - .4} && v.t < {FLASH + 1.4}) ? (v.t < {FLASH + .7} ? 1 : 2) : 0;',
        # his own leek is away while he holds the giant one, and while it flies
        f"v.gi = v.sk == {I['pearl_throw']} || (v.sk == {I['slash_throw']} && v.t >= {num(s8.REL)}) || (v.sk == {I['chop_swing']} ? v.t < {num(CHOP_BACK)} : (v.sk >= {I['chop_stance']} && v.sk <= {I['chop_hurt_3']}));",
        f'v.z = math.mod(math.floor(v.now * 40 / 3) * 7, {BOLTS + 3});',
        # the hologram: how big, and whether it is there this very moment
        f"v.hs = v.m == 1 ? {curve('v.t', [FLASH, FLASH + 2, FLASH + 5], [3.2, 2.2, 1.5])} : (v.m == 2 ? {curve('v.t', [26, 37], [1.5, 1.02])} : 1.5);",
        f"v.hv = !v.fp && !v.gi && (v.m == 0 ? {base} : (v.m == 1 ? v.t >= {FLASH} && (v.t >= {FLASH + 9} || math.mod(math.floor(v.t * 1.7), 3) != 1) : v.t < 37 && (v.t < 20 || math.mod(math.floor(v.t * 1.3), 3) != 1)));",
        f"v.on = v.fp ? (v.gi || (v.sk == {I['return_39']} && v.t < 30) ? 0 : 3) : {table('v.sk', here)};",
    ]


CHOP_BACK = 36.                                                   # chop_swing: the tick the giant leek is gone and his own is back
INIT = 'v.mp = -1; v.s2 = -99; v.a = 0; v.b = 0; v.as = -99; v.w = 1; v.t = 0; v.tb = 0;'


def geometry(view):
    """All bones of one view. Names: l_* / a_* the cubes of the two forms, o_* the hologram, h_/r_/e_ Quaver by carrier."""
    fp = view == 'f'
    piv = lambda p: [r3(-p[0]), r3(p[1]), r3(p[2])]
    B = [{'name': 'held', 'pivot': [0, 24, 0], 'binding': "'body'" if fp else 'q.item_slot_to_bone_name(c.item_slot)'}]
    z, ml = FS if fp else 1., {k: art.get(n) for k, n in FORM.items()}
    qs = {k: quads(n) for k, n in FORM.items()}
    size = lambda n: (art.get(n).tex[0].shape[1], art.get(n).tex[0].shape[0])
    for b in dict.fromkeys(LEEK['leek'] + LEEK['aura']):
        m = ml['a' if b in ml['a'].bn else 'l']
        pv = m.bones[b][1] * z + O
        B.append({'name': b, 'parent': 'leek' if b != 'leek' else 'held', 'pivot': piv(pv)})
        for k in 'la':
            if b in qs[k]:
                B.append({'name': f'{k}_{b}', 'parent': b, 'pivot': piv(pv), 'cubes': flat(qs[k][b], size(FORM[k]), z)})
    for k in range(BOLTS):
        B.append({'name': f'z{k}', 'parent': 'leek', 'pivot': piv(O), 'cubes': bolts(k, z)})
    if not fp:
        B.append({'name': 'holo', 'parent': 'leek', 'pivot': piv(MID + O)})
        for b, ps in ghost().items():
            pv = ml['a'].bones[b][1] + O
            B.append({'name': f'o_{b}', 'parent': 'holo', 'pivot': piv(pv), 'cubes': ghost_cubes(ps)})
    big = BIG_FP if fp else BIG
    mq, bq = {k: art.get(n) for k, n in BIRD.items()}, {k: quads(n) for k, n in BIRD.items()}
    for pre, bone in ((('e', None),) if fp else (('h', "'head'"), ('r', "'root'"))):
        if bone:
            B.append({'name': f'held_{pre}', 'pivot': [0, 24, 0], 'binding': bone})
        for b in mq['a'].bn:
            p = mq['a'].bones[b]
            pv = p[1] * big + O
            B.append({'name': f'{pre}_{b}', 'parent': f'{pre}_{p[0]}' if p[0] else f'held_{pre}' if bone else 'held', 'pivot': piv(pv)})
            for k in 'la':
                if b in bq[k]:
                    B.append({'name': f'{pre}{k}_{b}', 'parent': f'{pre}_{b}', 'pivot': piv(pv), 'cubes': flat(bq[k][b], size(BIRD[k]), big)})
    return B


def icon(form):
    """32 x 32: the leek itself, seen from the front, laid across."""
    from PIL import Image
    m = art.get(form)
    u, best = .75 * art.LS, {}
    for q, n, uv in zip(m.Q, m.N, m.U):
        if n[2] < -.5:                                            # its front, drawn from the nearest face down
            for a in np.arange(q[:, 0].min() + u / 2, q[:, 0].max(), u):
                for b in np.arange(q[:, 1].min() + u / 2, q[:, 1].max(), u):
                    s, t = (a - q[0, 0]) / (q[1, 0] - q[0, 0]), (b - q[0, 1]) / (q[2, 1] - q[0, 1])
                    w = uv[0] + (uv[1] - uv[0]) * s + (uv[2] - uv[0]) * t
                    k = (int(np.floor(a / u)), int(np.floor(b / u)))
                    if k not in best or q[0, 2] < best[k][0]:
                        best[k] = (q[0, 2], m.tex[0][int(w[1]), int(w[0])])
    P = np.array(list(best))
    im = np.zeros((32, 32, 4), np.uint8)
    lo, hi = P.min(0), P.max(0)
    c, z = (lo + hi) / 2, 1.                                      # turned 45 degrees: its leaves up and to the right
    r = np.array([(x - 15.5, 15.5 - y) for y in range(32) for x in range(32)]) * z
    for (x, y), (a, b) in zip(((x, y) for y in range(32) for x in range(32)), r):
        k = (int(np.round((a - b) * .7071 + c[0])), int(np.round((a + b) * .7071 + c[1])))
        if k in best:
            im[y, x] = best[k][1]
    return Image.fromarray(im)


def build(out):
    """Adds the two items and the body clips to the pack. -> {view: bones}"""
    base, tex = 'textures/entity/hel_weapons/leek/', {}

    def pic(name, im):
        out[f'{base}{name}.png'] = png(im)
        tex[name] = base + name
    for k in 'la':
        pic(FORM[k], art.get(FORM[k]).tex[0])
        pic(BIRD[k], art.get(BIRD[k]).tex[0])
    for i, im in enumerate(ghost_pics()):
        pic(f'holo{i}', im)
    pic('flash1', np.tile(np.array([250, 255, 254, 255], np.uint8), (4, 4, 1)))
    pic('flash2', np.tile(np.array([134, 238, 226, 255], np.uint8), (4, 4, 1)))
    pic('bolt', np.repeat(np.array([[[250, 255, 254, 255], [134, 238, 226, 255]]], np.uint8), 8, 1).repeat(4, 0))
    for form in FORM.values():
        out[f'textures/items/hel_weapons/ducky/{form}_v2.png'] = png(icon(form))
    geos, anims, use, play = {}, {}, {}, []
    for v in 'tf':
        geos[v] = geometry(v)
        out[f'models/entity/hel_weapons/leek/held_{v}.geo.json'] = dumps({'format_version': '1.16.0', 'minecraft:geometry': [{'description': {
            'identifier': f'{GID}held.{v}', 'texture_width': TEX[0], 'texture_height': TEX[1], 'visible_bounds_width': 10, 'visible_bounds_height': 10, 'visible_bounds_offset': [0, 1.5, 0]}, 'bones': geos[v]}]})
    seen = {}
    for view, cs in (('t', OUT), ('f', OWN)):
        for n, c in cs.items():
            anims[f'{AID}{view}.{n}'] = {'loop': 'hold_on_last_frame', 'animation_length': r3(c.n / 20, 4), 'bones': clip(c)}
    for n, i in IDS.items():                                      # one entry per clip and view: the running one, the one before it fading
        use[f't{i}'] = f'{AID}t.{n}'
        play.append({f't{i}': f'v.fp ? 0 : (v.a == {i} ? v.w : (v.b == {i} ? 1 - v.w : 0))'})
        seen.setdefault(SELF[n], []).append(i)
    for n, ids in seen.items():
        use[f'f_{n}'] = f'{AID}f.{n}'
        on = lambda x: ' || '.join(f'v.{x} == {i}' for i in ids)
        play.append({f'f_{n}': f'!v.fp ? 0 : (({on("a")}) ? v.w : 0) + (({on("b")}) ? 1 - v.w : 0)'})
    # every clip runs on our own clock; the one that is fading stands still
    for view, names in (('t', {n: [i] for n, i in IDS.items()}), ('f', seen)):
        for n, ids in names.items():
            L = (OUT if view == 't' else OWN)[n].n
            now = ' || '.join(f'v.a == {i}' for i in ids)
            anims[f'{AID}{view}.{n}']['anim_time_update'] = f'math.min(({now}) ? v.t : v.tb, {L}) / 20' if view == 't' or all(OUT[m].n == L for m in OUT if IDS[m] in ids) else f'math.mod(({now}) ? v.t : v.tb, {L}) / 20'
    anims[f'{AID}always'] = {'loop': True, 'bones': {'a_halo': {'rotation': [0, 'math.mod(q.life_time * 180, 360)', 0]}, 'holo': {'scale': 'v.hs'}}}
    use['always'] = f'{AID}always'
    play.append({'always': 'v.fp >= 0'})
    out['animations/hel_weapons/leek/held.animation.json'] = dumps({'format_version': '1.8.0', 'animations': anims})
    rcs, att = {}, []

    def rc(name, cond, tx, vis, arr=None, mat='default', bright=False):
        c = {'geometry': 'Array.geo[v.fp]', 'materials': [{'*': f'Material.{mat}'}], 'textures': [tx], 'part_visibility': [{'*': False}, *vis], 'arrays': {'geometries': {'Array.geo': ['Geometry.t', 'Geometry.f']}}}
        if arr:
            c['arrays']['textures'] = {f'Array.{name}': [f'Texture.{x}' for x in arr]}
        if bright:
            c['ignore_lighting'] = True
        rcs[f'{RID}{name}'] = c
        att.append({f'{RID}{name}': cond})
    turn = [(f'leaf{i}', f'v.f{i + 1}') for i in range(5)]
    rc('leek', '!v.gi && !v.fl', 'Texture.leek', [{'l_leek': '!v.f'}, {'l_tag': '!v.f'}, {'l_roots': '!v.f0'}, *({f'l_{p}': f'!{f}'} for p, f in turn)])
    rc('aura', '!v.gi && !v.fl', 'Texture.aura', [{'a_leek': 'v.f'}, {'a_halo': 'v.f6'}, {'a_roots': 'v.f0'}, *({f'a_{p}': f} for p, f in turn)], bright=True)
    rc('flash', '!v.gi && v.fl', 'Array.flash[v.fl - 1]', [{'l_*': '!v.f'}, {'a_*': 'v.f'}], ['flash1', 'flash2'], bright=True)
    sit = lambda k: [{f'h{k}_*': 'v.on == 1'}, {f'r{k}_*': 'v.on == 2'}, {f'e{k}_*': 'v.on == 3'}]
    rc('quaver', '!v.f && v.on > 0', 'Texture.quaver', sit('l'))
    rc('angel', 'v.f && v.on > 0', 'Texture.angel', sit('a'), bright=True)
    rc('holo', 'v.hv', f'Array.holo[math.mod(math.floor(v.now * 20 / 3), {BAND})]', [{'o_*': True}], [f'holo{i}' for i in range(BAND)], 'ghost', True)
    rc('bolt', 'v.f && !v.gi && !v.fl', 'Texture.bolt', [{f'z{k}': f'v.z == {k}'} for k in range(BOLTS)], bright=True)
    out['render_controllers/hel_weapons_leek.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': rcs})
    for b, form in enumerate(('leek', 'aura')):
        out[f'attachables/hel_weapons/ducky/{form}.json'] = dumps({'format_version': '1.10.0', 'minecraft:attachable': {'description': {
            'identifier': f'hel_weapons:ducky_{form}_v2', 'materials': {'default': 'entity_alphatest', 'ghost': 'entity_alphablend'}, 'textures': tex,
            'geometry': {'t': f'{GID}held.t', 'f': f'{GID}held.f'}, 'animations': use,
            'scripts': {'initialize': [INIT], 'pre_animation': logic(b), 'animate': play}, 'render_controllers': att}}})
    p = 'animations/hel_weapons_tp.animation.json'
    d = json.loads(out[p]) if p in out else {'format_version': '1.8.0', 'animations': {}}
    for n, c in OUT.items():
        d['animations'][TP + n] = layer(c, OUT['chop_stance'].body[20]) if n.startswith('chop_hurt') else body(c, False)
        if n in UP:
            assert n + '_up' not in OUT, n                   # its twin without legs would take that clip's name
            up = d['animations'][TP + n + '_up'] = body(c, True)
            if not c.loop:                                        # he starts to walk in the middle of it: the same clip goes on without legs
                go = d['animations'][TP + n + '_go'] = {k: v for k, v in up.items() if k != 'timeline'}
                go['anim_time_update'] = f'math.min(q.life_time - v.fp_melee_spear_attack_attachable_rotation_z, {num(c.n / 20, 4)})'
    spell.files(d['animations'], TP, False)
    d['animations'][TP + 'off'] = {'loop': False, 'animation_length': .05, 'timeline': timeline(0)}
    out[p] = dumps(d)
    return geos


if __name__ == '__main__':
    o = {}
    g = build(o)
    for v, B in g.items():
        n = {}
        for b in B:
            n[b['name'].split('_')[0]] = n.get(b['name'].split('_')[0], 0) + len(b.get('cubes', ()))
        print(v, len(B), 'bones', n)
    for p, b in o.items():
        if len(b) > 60000:
            print(p, len(b) // 1024, 'KB')
    (HERE / '../../../build').resolve().mkdir(exist_ok=True)
    import pickle
    pickle.dump(o, open(HERE / '../../../build/leek-held.pickle', 'wb'))
