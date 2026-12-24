"""The held scythe on Bedrock (her own view and everyone else's): the v2 clips, the orb's glow, and the scythe coming apart
and re-forming. BOTH scythe items carry BOTH scythes, so what is drawn depends only on the running skill: whichever tick the
item itself changes its form on, nobody sees a jump."""
import copy
import functools
import json

import numpy as np

import body as Y
from core import AID, C1, GID, PAL, RID, cube, dumps, euler, near, png, r3, rot, thin, tkey
from rig import num

FORMS = {'n': 'normal', 'e': 'eclipse'}
# skill number (what the player's clip and mark_variant carry): clip, ticks it lasts, how the orb glows (rise, hold till, gone),
# the tick from which a click ends it. "hold": the clip waits in its last pose for the next one
SKILLS = {
    1: ('veil', 14, (0, 1, 4.5, 13), 6), 2: ('veil_back', 14, (0, 1, 4.5, 13), 6), 3: ('veil_left', 14, (0, 1, 4.5, 13), 6),
    4: ('veil_right', 14, (0, 1, 4.5, 13), 6),
    5: ('hook_cast', 60, (0, 2.2, 99, 100), 99), 6: ('hook_miss', 9, (-1, 0, 3, 11), 5), 7: ('hook_drag', 80, (-1, 0, 99, 100), 99),
    8: ('hook_let_go', 10, (-1, 0, 0, 8), 5), 9: ('hook_pull', 120, (-1, 0, 199, 200), 99), 10: ('hook_flip', 22, (-1, 0, 6, 14), 17),
    11: ('hook_skid', 12, (-1, 0, 0, 8), 5),
    12: ('crescent_throw', 60, (0, 1.8, 99, 100), 99), 13: ('crescent_burst', 16, (-1, 0, 7, 15), 8), 14: ('crescent_coil', 20, (-1, 0, 99, 100), 99),
    15: ('crescent_burst_e', 16, (-1, 0, 7, 15), 8),
    16: ('rift_cut', 20, (0, 2, 9.5, 17), 12), 17: ('rift_twin', 18, (0, 2, 9.5, 17), 12),
    18: ('eclipse', 96, None, 52), 19: ('exhale', 66, None, 16),
}
HITS = {1: 'hit1', 2: 'hit2'}
SWING = .7                                        # seconds from one hit to the next
RESET = 1.5                                       # and the combo starts again after this long
MATS = {}


# ---------------------------------------------------------------- where the approved model's points are in the item file

Q = np.array([-1, 1, -1.])                       # her own view: +x right, +y up, +z INTO the screen (measured in the game 2026-10-18)


def spots(live, form):
    """{view: (scale signs (3), shift)}: item-file point (x mirrored, as everywhere here) = signs * model point + shift."""
    B = {b['name']: b for b in live['minecraft:geometry'][0]['bones']}
    A = np.array([(np.array(e['from']) + e['to']) / 2 for e in Y.scythe(FORMS[form])], float)
    F = np.array([[-(c['origin'][0] + c['size'][0] / 2), c['origin'][1] + c['size'][1] / 2, c['origin'][2] + c['size'][2] / 2] for c in B['scythe']['cubes']])
    M, *_ = np.linalg.lstsq(np.c_[A, np.ones(len(A))], F, rcond=None)
    s = np.diag(M[:3])
    assert np.abs(A * s + M[3] - F).max() < .002, form
    return {'t': (s, M[3]), 'f': (Q * Y.FPS, Q * (Y.P0 - Y.GRIP * Y.FPS))}


def recut(c, a, b):
    """A cube of the item file moved from place a to place b (both as in spots); half a turn swaps its faces."""
    o, z = np.array(c['origin'], float), np.array(c['size'], float)
    m = (np.array([-(o[0] + z[0] / 2), o[1] + z[1] / 2, o[2] + z[2] / 2]) - a[1]) / a[0] * b[0] + b[1]
    k = abs(b[0][0] / a[0][0])
    turned = np.sign(a[0][0]) != np.sign(b[0][0])
    uv = {}
    for f, u in c['uv'].items():
        if turned and f in ('up', 'down'):
            u = {'uv': [u['uv'][i] + u['uv_size'][i] for i in (0, 1)], 'uv_size': [-v for v in u['uv_size']]}
        uv[{'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}.get(f, f) if turned else f] = u
    z = z * k
    return {'origin': [r3(-m[0] - z[0] / 2, 4), r3(m[1] - z[1] / 2, 4), r3(m[2] - z[2] / 2, 4)], 'size': [r3(v, 4) for v in z], 'uv': uv}


# ---------------------------------------------------------------- the pieces (ecfx.broken, film9, film10)

def out_way(form):
    a, m = Y.pieces(FORMS[form])
    d = m - Y.CT[FORMS[form]]
    d = d * [1, .55, 1.] + np.stack([0 * m[:, 0], 0 * m[:, 0], (-1.) ** np.arange(len(m)) * 7], 1)
    return m, d / (np.linalg.norm(d, axis=1)[:, None] + 1e-9)


def moved(form, off, ang):
    """Where each piece's middle goes and how it is turned."""
    m, d = out_way(form)
    ax, P, R = np.array([6.2, 0, 1.]), [], []
    for j in range(len(m)):
        y, z = rot([0, ang[j], 0]), rot([0, 0, ang[j] * 1.6 * (-1) ** j])
        P.append(y @ (m[j] + d[j] * off[j] - ax) + ax)
        R.append(y @ z)
    return np.array(P), R


def warp(form, state, t):
    n = len(Y.pieces(FORMS[form])[1])
    if state == 'break':
        r = np.random.default_rng(1)
        w = r.uniform(.75, 1.25, n)
        b = max(0, t - 33)
        off = C1((t - 26) / 7) ** 2 * 1.7 * w + (.22 * np.sin(t * 5 + np.arange(n) * 2.1) * (26 < t < 33)) + 17 * w * (1 - np.exp(-b / 1.3))
        return off, np.full(n, 26 * (1 - np.exp(-b / 1.6)) * (b > 0) + b * 3.), 1 - C1((t - 34.6 - r.uniform(0, 1.6, n)) / 1.2)
    if state == 'form':
        r = np.random.default_rng(2)
        w = r.uniform(.8, 1.3, n)
        sc, k = C1((t - 34.8 - r.uniform(0, 1.8, n)) / 1.3), C1((t - 37.6) / 3.4) ** 3.2
        return 19 * w * (1 - k), np.full(n, -70. * (1 - k)), sc
    r = np.random.default_rng(2)
    w = r.uniform(.7, 1.3, n)
    if t < 15:
        k = np.interp(t, [6, 9, 13.6, 14.5, 15], [0, .35, 1.5, 1.9, .0])
        return w * k * (1 + .55 * np.sin(t * 5.3 + np.arange(n) * 2.1)), np.full(n, np.interp(t, [6, 14, 15], [0, 3, 0]) * np.sin(t * 4.1)), np.ones(n)
    e = t - 15
    return 46 * w * (1 - np.exp(-e / 1.7)), np.full(n, 34 * (1 - np.exp(-e / 1.8)) + 4 * e), 1 - C1((e - 1.1 - r.uniform(0, 2.2, n)) / 2.4)


def piece_clip(form, state, t0, t1, view, spot):
    s, _ = spot
    k = np.abs(s[0])
    S = np.diag(s / k)
    mid, _ = out_way(form)
    ts = np.arange(t0, t1 + .01, .5)
    K = [warp(form, state, t) for t in ts]
    M = [moved(form, o, a) for o, a, _ in K]
    bones = {}
    for j in range(len(mid)):
        prev, rk, pk = None, [], []
        for t, (P, R) in zip(ts, M):
            prev = near(euler(S @ R[j] @ S), prev)
            rk.append((t, prev))
            pk.append((t, (P[j] - mid[j]) * s))
        f = lambda q: [r3(-q[0], 2), r3(q[1], 2), r3(q[2], 2)]
        g = lambda q: [r3(-q[0], 1), r3(-q[1], 1), r3(q[2], 1)]
        one = lambda q: [r3(q[0])] * 3
        b = {'position': {tkey(t): f(v) for t, v in thin(pk, .04)}, 'rotation': {tkey(t): g(v) for t, v in thin(rk, .5)}}
        z = [(t, np.array([K[i][2][j]])) for i, t in enumerate(ts)]
        if min(v[0] for _, v in z) < 1:
            b['scale'] = {tkey(t): one(v) for t, v in thin(z, .02)}
        bones[f'{view}{form}_{j}'] = b
    return {'loop': 'hold_on_last_frame', 'animation_length': r3(t1 / 20, 4), 'anim_time_update': 'v.st / 20', 'bones': bones}


# ---------------------------------------------------------------- the orb's glow (orb.py)

GLOW = [(255, 240, 255), (226, 184, 255), (176, 116, 240), (116, 66, 186)]


@functools.lru_cache(None)
def skin(form):
    """The lit pixels of the orb, gathered per cube face: [(corner, across, down, out, across pixels, down pixels, K)]."""
    kind = FORMS[form]
    m = Y.model(kind)
    from bbcommon import cube_corners
    from view import F
    r, o = np.random.default_rng(2), []
    order = ['north', 'south', 'west', 'east', 'down', 'up']
    for e in Y.scythe(kind):
        C = cube_corners(e)[0]
        for f in order:
            u = e['faces'].get(f)
            if not u or u.get('texture') is None:
                continue
            ix, nn = F[f]
            q, im = C[ix], np.asarray(m.image(m.tex_index(u['texture'])))
            u0, v0, u1, v1 = u['uv']
            nu, nv = max(1, int(round(np.linalg.norm(q[1] - q[0])))), max(1, int(round(np.linalg.norm(q[2] - q[0]))))
            K = np.full((nv, nu), 9.)
            for a in range(nu):
                for c in range(nv):
                    p = q[0] + (q[1] - q[0]) * (a + .5) / nu + (q[2] - q[0]) * (c + .5) / nv
                    if np.linalg.norm((p - Y.CT[kind]) * [1, 1, .8]) > Y.RD[kind]:
                        continue
                    tx = im[min(im.shape[0] - 1, int(v0 + (v1 - v0) * (c + .5) / nv)), min(im.shape[1] - 1, int(u0 + (u1 - u0) * (a + .5) / nu))].astype(int)
                    if tx[0] > tx[2] + 8:                    # the gold frame stays gold
                        continue
                    K[c, a] = np.linalg.norm((p - Y.CT[kind])[:2]) / Y.RD[kind] + r.uniform(-.09, .09) - (.12 if tx[2] > 120 else 0)
            if (K < 9).any():
                o.append((q, np.array(nn, float), f, K))
    return o


def glow_cubes(form, spot):
    """Flat faces a hair above the orb's own, and the pixel sheet they use (one picture per brightness step)."""
    s, tr = spot
    k, S = np.abs(s[0]), np.sign(s)
    sk, W, x, y, h, cubes, place = skin(form), 64, 0, 0, 0, [], []
    for q, n, f, K in sk:
        nv, nu = K.shape
        if x + nu > W:
            x, y, h = 0, y + h, 0
        place.append((x, y))
        c = q.mean(0) + n * .14
        ext = np.abs(q[1] - q[0]) + np.abs(q[2] - q[0])
        face = f if S[0] > 0 or f in ('up', 'down') else {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}[f]
        uv = (x, y, nu, nv) if f not in ('up', 'down') or S[0] > 0 else (x + nu, y + nv, -nu, -nv)
        cubes.append(cube(c * s + tr, (ext + (ext > 0) * .1) * k, {face: uv}))
        x, h = x + nu, max(h, nv)
    H = 16
    while H < y + h:
        H *= 2
    pics = []
    for step in range(1, 7):
        g, im = step / 6, np.zeros((H, W, 4), np.uint8)
        for (x, y), (_, _, _, K) in zip(place, sk):
            lit = (K < 9) & (K < g * 1.02)
            v = np.clip(np.floor((K + (1 - g) * .55) / .27), 0, 3).astype(int)
            im[y:y + K.shape[0], x:x + K.shape[1]][lit] = np.array([(*c, 255) for c in GLOW], np.uint8)[v[lit]]
        pics.append(im)
    # cube() writes texels of the sheet; the whole file counts in 64 x 64
    for c in cubes:
        for u in c['uv'].values():
            u['uv'] = [r3(u['uv'][0] * 64 / W), r3(u['uv'][1] * 64 / H, 4)]
            u['uv_size'] = [r3(u['uv_size'][0] * 64 / W), r3(u['uv_size'][1] * 64 / H, 4)]
    return cubes, pics


@functools.lru_cache(None)
def sparks():
    r, o = np.random.default_rng(8), []
    for _ in range(7):
        a = r.uniform(0, 6.283)
        b, life, z, sp = r.uniform(0, 3.5), r.uniform(4, 7.5), r.choice([-1, 1]), r.uniform(3.2, 5.6)
        o.append((a, b, life, z, sp))
    return o


def spark_pics():
    o = []
    for t in range(12):
        im = np.zeros((4, 32, 4), np.uint8)
        for i, (_, b, life, _, _) in enumerate(sparks()):
            im[:, i * 4:i * 4 + 4] = (*GLOW[int(np.clip((t + .5 - b) / life, 0, .99) * 4)], 255)
        o.append(im)
    return o


def flat(i, n):
    """Cell i of n side by side, in the file's 64 x 64."""
    w = 64 / n
    return i * w + w * .3, 20, w * .4, 24


# ---------------------------------------------------------------- formulas

def table(var, d, other='0'):
    """d: {number: value}"""
    s = other
    for k, v in reversed(list(d.items())):
        s = f'({var} == {k} ? {v} : {s})'
    return s


def curve(x, xs, ys):
    """A line through points, as a formula; flat outside."""
    s = num(ys[-1])
    for i in range(len(xs) - 1, 0, -1):
        k = (ys[i] - ys[i - 1]) / (xs[i] - xs[i - 1])
        s = f'({x} < {num(xs[i])} ? {num(ys[i - 1])} + {num(k, 5)} * ({x} - {num(xs[i - 1])}) : {s})'.replace('+ -', '- ')
    return f'({x} < {num(xs[0])} ? {num(ys[0])} : {s})'


BEAT = None


def state_machine():
    from fx_eclipse import BEAT as beat
    glow = {i: v[2] for i, v in SKILLS.items() if v[2]}
    kinds = {}
    for i, g in glow.items():
        kinds.setdefault(g, []).append(i)
    pick = lambda j: table('v.sk', {i: num(g[j]) for i, g in glow.items()})
    pulses = [f'(v.st >= {num(q)} && v.st < {num(q + 3.4)} ? {curve(f"(v.st - {num(q)})", [0, .8, 3.4], [1, 1, .25])} : 0)' for q in beat]
    top = pulses[0]
    for p in pulses[1:]:
        top = f'math.max({top}, {p})'
    e = f"(v.st < 33.2 ? math.max({top}, v.st > 8 ? 0.25 + 0.55 * math.clamp((v.st - 10) / 20, 0, 1) : 0) : (v.st < 41 ? 0 : {curve('v.st', [41, 49, 58, 64, 76.9, 77.2, 79, 84], [1, 1, .5, .25, .1, 1, 1, 0])}))"
    x = (f"(v.st < 15 ? {curve('v.st', [2, 4.2, 13.8, 15], [.15, .45, 1, 1])} : (v.st < 16.4 ? 0 : (v.st < 30 ? {curve('v.st', [15, 18, 28, 30], [1, .7, .12, 0])} : "
         f"{curve('v.st', [41.4, 42.3, 43.5, 47, 53.9, 54.2, 56, 60], [0, 1, .45, .2, .2, 1, .8, 0])})))")
    return [
        'v.fp = c.is_first_person ? 1 : 0; v.now = c.owning_entity->q.life_time;',
        # the running skill: first what the player's own clip wrote down, else the number the server put on the player
        'v.i1 = c.owning_entity->v.fp_melee_spear_use_attachable_rotation_z ?? 0; v.s1 = c.owning_entity->v.fp_melee_spear_attack_attachable_rotation_z ?? 0;',
        'v.mk = c.owning_entity->q.mark_variant ?? 0;',
        '(v.mk != v.mp) ? { v.mp = v.mk; v.s2 = v.now - math.floor(v.mk / 256) / 20; };',
        'v.i2 = math.mod(v.mk, 32);',
        f"v.l1 = {table('v.i1', {i: num(s[1] / 20) for i, s in SKILLS.items()})}; v.l2 = {table('v.i2', {i: num(s[1] / 20) for i, s in SKILLS.items()})};",
        'v.ok = v.i1 > 0 && v.now >= v.s1 - 0.1 && v.now - v.s1 < v.l1;',
        'v.sk = v.ok ? v.i1 : (v.i2 > 0 && v.now - v.s2 < v.l2 ? v.i2 : 0); v.ss = v.ok ? v.s1 : v.s2;',
        '(v.sk > 0 && math.abs(v.ss - v.kill) < 0.15) ? { v.sk = 0; };',
        'v.st = math.max(0, v.now - v.ss) * 20;',
        # clicks: known here the moment she taps, no waiting for the server
        'v.at = c.owning_entity->v.attack_time; v.click = v.at > 0 && (v.pat <= 0 || v.at < v.pat - 0.05); v.pat = v.at;',
        f"v.free = {table('v.sk', {i: num(s[3]) for i, s in SKILLS.items()})};",
        '(v.sk > 0 && v.st >= v.free && (v.click || (v.sk > 17 && v.st >= (v.sk == 19 ? 21 : 52) && c.owning_entity->q.modified_move_speed > 0.15))) ? { v.kill = v.ss; v.sk = 0; };',
        '(v.sk > 0) ? { v.click = 0; v.h = 0; v.hq = 0; };',
        '(v.h > 0 && v.click) ? { v.hq = 1; v.click = 0; };',
        f'(v.h > 0 && v.now - v.h0 >= {SWING}) ? {{ v.he = v.h0 + {SWING}; v.hl = v.h; v.h = 0; (v.hq > 0) ? {{ v.click = 1; }}; v.hq = 0; }};',
        f'(v.h == 0 && v.click) ? {{ v.h = (v.hl == 1 && v.now - v.he <= {RESET}) ? 2 : 1; v.h0 = v.now; }};',
        f'v.ht = math.clamp(v.now - v.h0, 0, {SWING} - 0.001);',
        # how much of the last skill's pose is still there; gone in an eighth of a second
        '(v.sk > 0) ? { v.ck = v.sk; v.ct = v.st / 20; v.w = 1; } : { v.w = v.h > 0 ? 0 : math.max(0, v.w - q.delta_time * 8); };',
        'v.rest = v.h > 0 ? 0 : 1 - v.w;',
        'v.run = math.clamp(v.run + ((v.sk == 0 && v.h == 0 && c.owning_entity->q.is_sprinting) ? 1 : -1.6) * q.delta_time * 6, 0, 1);',
        # which scythe is there
        'v.sn = v.sk == 18 ? v.st < 36.6 : (v.sk == 19 ? v.st >= 15.7 : v.base == 0);',
        'v.se = v.sk == 18 ? v.st >= 34.8 : (v.sk == 19 ? v.st < 20.6 : v.base == 1);',
        'v.fl = v.sk == 18 ? (v.st >= 41 && v.st < 41.9 ? 1 : (v.st >= 41.9 && v.st < 42.7 ? 2 : 0)) : (v.sk == 19 && v.st >= 15 && v.st < 16.4 ? 1 : 0);',
        'v.fe = v.fl > 0 && (v.sk == 18 || v.st < 15.7); v.fn = v.fl > 0 && v.sk == 19 && v.st >= 15.7;',
        # the slow rings fold into the orb while a skill runs and open again after it (they were not in the approved videos, and
        # a tablet has better use for 1,380 faces just then)
        'v.av = math.clamp(v.av + ((v.sk == 0 || (v.sk < 19 && v.st >= v.free + 4)) && v.se ? 3 : -9) * q.delta_time, 0, 1); v.au = v.se && v.av > 0.02;',
        # the orb
        f'v.gn = {pick(0)}; v.gf = {pick(1)}; v.gh = {pick(2)}; v.gx = {pick(3)};',
        f'v.g = v.sk == 0 ? 0 : (v.sk == 18 ? {e} : (v.sk == 19 ? {x} : (v.st < v.gf ? (v.st - v.gn) / math.max(v.gf - v.gn, 0.01) : (v.st < v.gh ? 1 : 1 - (v.st - v.gh) / (v.gx - v.gh)))));',
        'v.g = math.clamp(math.ceil(v.g * 6), 0, 6); v.ge = v.sk == 18 ? v.st >= 36 : (v.sk == 19 ? v.st < 15 : v.base == 1);',
        'v.sp = v.g == 0 ? -1 : (v.sk == 18 ? (v.st < 41 ? v.st : (v.st < 70 ? v.st - 41 : v.st - 77)) : (v.sk == 19 ? (v.st < 15 ? v.st - 4.2 : (v.st < 30 ? v.st - 15 : (v.st < 50 ? v.st - 42.3 : v.st - 54.2))) : (v.gn == 0 ? v.st : -1)));',
        'v.lk = v.sk == 19 && v.st > 7 && v.st < 15 ? ' + curve('v.st', [7, 13.6, 14.6, 15], [0, 1, 1.25, 1.6]) + ' : 0;',
    ]


INIT = 'v.av = 0; v.mp = -1; v.s2 = -99; v.kill = -99; v.pat = 0; v.h = 0; v.h0 = -9; v.hq = 0; v.hl = 0; v.he = -9; v.w = 0; v.ck = 0; v.ct = 0; v.run = 0;'


# ---------------------------------------------------------------- her own clips

def settle(K):
    """The same turning, written so that it ends near zero: easing out of a clip must never spin the scythe round."""
    best = None
    for q in (K, np.stack([K[:, 0] + 180, 180 - K[:, 1], K[:, 2] + 180], 1)):
        q = q - np.round(q[-1] / 360) * 360
        if best is None or np.abs(q[-1]).sum() < np.abs(best[-1]).sum() - .5:
            best = q
    return best


def fp_clips():
    """Straight from the approved first-person model. NOT from "Game files/hel_weapons_fp_v2": that conversion took the game's x
    and z turning the wrong way round (Mojang's own arm poses and Kyle's Blockbench swing show the right one)."""
    m = Y.model('normal', 'First')
    out = {}
    for a in m.animations:
        n = a['name'].split('v2_')[1]
        L = float(a['length'])
        ts = np.arange(0, L * 20 + .01, 1.)
        ps = [Y.at('normal', n, float(t), 'First')['scythe_fp'] for t in ts]
        E, P, prev = [], [], None
        for R, T in ps:
            prev = near(euler(np.diag(Q) @ R @ np.diag(Q)), prev)
            E.append(prev)
            P.append(Q * (T + R @ Y.P0 - Y.P0))
        E, P = settle(np.array(E)), np.array(P)
        if n == 'run':                             # on top of the rest pose, so it can fade in and out by itself
            R, T = Y.at('normal', 'rest', 0., 'First')['scythe_fp']
            E, P = E - near(euler(np.diag(Q) @ R @ np.diag(Q)), E[0]), P - Q * (T + R @ Y.P0 - Y.P0)
        o = {'position': {tkey(t): [r3(-q[0]), r3(q[1]), r3(q[2])] for t, q in thin(list(zip(ts, P)), .02)},
             'rotation': {tkey(t): [r3(-q[0]), r3(-q[1]), r3(q[2])] for t, q in thin(list(zip(ts, E)), .08)}}
        c = {'loop': 'hold_on_last_frame', 'animation_length': r3(L, 4)}
        if n in ('rest', 'run'):
            c['loop'] = True
        else:
            c['anim_time_update'] = 'v.ht' if n in HITS.values() else 'v.ct'
        if n == 'crescent_coil':                   # drawn for 11 ticks, Void Coil takes 10
            c['anim_time_update'] = 'v.ct * 1.1'
        c['bones'] = {'fn': o, 'fe': o}
        out[f'{AID}held.fp.{n}'] = c
    return out


# ---------------------------------------------------------------- the files

def build(out, live, old):
    """live: {form: today's item geometry}, old: {form: (attachable, clip file)}. Writes the two items' new files into out."""
    geos, anims, rcs = {'t': [], 'f': []}, fp_clips(), {}                   # t: seen by others, f: her own view
    BIND = "c.is_first_person ? 'body' : q.item_slot_to_bone_name(c.item_slot)"
    pics = {}
    # ONE bone holds on to the hand (her view: the body) and it never moves itself: the game applies a bound bone's own shift
    # twice to every other bound bone and to its children (measured 2026-10-16 and 10-27 with the aura rings)
    for v in 'tf':
        geos[v].append({'name': 'held', 'pivot': [0, 24, 0], 'binding': BIND})
    for form in 'ne':
        spot = spots(live[form], form)
        L = {b['name']: b for b in live[form]['minecraft:geometry'][0]['bones']}
        grp, mid = Y.pieces(FORMS[form])
        for v in 'tf':
            root = f'{v}{form}'
            geos[v].append({'name': root, 'parent': 'held', 'pivot': [0, 24, 0]})
            par = root
            s, tr = spot[v]
            src = L['scythe']['cubes'] if v == 't' else [recut(c, spot['t'], spot['f']) for c in L['scythe']['cubes']]
            f = lambda c: [r3(-c[0]), r3(c[1]), r3(c[2])]
            for j in range(len(mid)):
                geos[v].append({'name': f'{root}_{j}', 'parent': par, 'pivot': f(mid[j] * s + tr), 'cubes': [c for c, g in zip(src, grp) if g == j]})
            cubes, sheet = glow_cubes(form, spot[v])
            geos[v].append({'name': f'g{root}', 'parent': par, 'pivot': [0, 24, 0], 'cubes': cubes})
            pics[form] = sheet
            z = np.abs(s[0])
            for i, (a, b, life, z0, sp) in enumerate(sparks()):      # sparks thrown off the orb
                name, x = f's{root}_{i}', f'math.clamp((v.sp - {num(b)}) / {num(life)}, 0, 1)'
                c = Y.CT[FORMS[form]] * s + tr
                geos[v].append({'name': name, 'parent': par, 'pivot': f(c), 'cubes': [cube(c, (1.3 * z,) * 3, {q: flat(i, 8) for q in ('north', 'south', 'east', 'west', 'up', 'down')})]})
                ca, sa = np.cos(a), np.sin(a)
                anims.setdefault(f'{AID}held.{v}.sparks', {'loop': True, 'bones': {}})['bones'][name] = {
                    'position': [f'{num(-ca * 4.6 * s[0])} + {num(-ca * sp * s[0])} * {x}', f'{num(sa * 4.6 * s[1])} + {num((sa * sp + 2.2) * s[1])} * {x}', f'{num(z0 * 2.5 * s[2])} + {num(z0 * 1.5 * s[2])} * {x}'],
                    'scale': f'v.sp <= {num(b)} || v.sp >= {num(b + life)} ? 0 : (v.sp < {num(b + life / 3)} ? 1 : (v.sp < {num(b + life * 2 / 3)} ? 0.77 : 0.46))'}
            if form == 'e':
                for i, y in enumerate(np.linspace(18, 40, 12)):      # light in the cracks while it rattles
                    c, name = np.array([6.2, y, 1.]) * s + tr, f'l{root}_{i}'
                    geos[v].append({'name': name, 'parent': par, 'pivot': f(c), 'cubes': [cube(c, (1.5 * z,) * 3, {q: flat(i % 2, 2) for q in ('north', 'south', 'east', 'west', 'up', 'down')})]})
                    deg = lambda k, p: f'math.sin(v.st * {num(np.degrees(k), 2)} + {num(np.degrees(p) % 360, 2)})'
                    anims.setdefault(f'{AID}held.{v}.cracks', {'loop': True, 'bones': {}})['bones'][name] = {'scale': f'v.lk * ({deg(4.3, y)} > 0 ? 1.1 : 0.75)'}
        for v in 'tf':
            for st, t0, t1 in ((('break', 26, 36.5),) if form == 'n' else (('form', 34.5, 41), ('rattle', 6, 20.5))):
                anims[f'{AID}held.{v}.{st}'] = piece_clip(form, st, t0, t1, v, spot[v])
        t = {k: v for k, v in old[form][1]['animations'].items() if k.endswith('.third')}
        (b,), = [list(v['bones'].values()) for v in t.values()]
        anims.setdefault(f'{AID}held.t.hold', {'loop': True, 'bones': {}})['bones'][f't{form}'] = b
    # the eclipse's slow rings and motes stay as approved, round the orb, now turning inside the scythe's own bone
    oa = old['e'][1]['animations']
    ring = [v for k, v in oa.items() if k.endswith('aura_third_b')][0]['bones']
    spot = spots(live['e'], 'e')
    pv = lambda p: ((np.array([-p[0], p[1], p[2]], float) - spot['t'][1]) / spot['t'][0]) * spot['f'][0] + spot['f'][1]
    for b in live['e']['minecraft:geometry'][0]['bones']:
        if not b['name'].startswith('aura') or '_fp_' in b['name']:
            continue
        turn = ring[b['name']].get('rotation')
        mote = 'mote' in b['name']
        for v in 'tf':
            if v == 'f' and mote:                  # not in her own view, as today
                continue
            o = {'name': b['name'], 'parent': b.get('parent', 'te' if v == 't' else 'fe'), 'pivot': b['pivot']}
            if v == 'f':
                p = pv(b['pivot'])
                o['pivot'] = [r3(-p[0]), r3(p[1]), r3(p[2])]
            if b.get('cubes'):
                o['cubes'] = b['cubes'] if v == 't' else [recut(c, spot['t'], spot['f']) for c in b['cubes']]
            geos[v].append(o)
            anims.setdefault(f'{AID}held.{v}.rings', {'loop': True, 'animation_length': 8, 'bones': {}})['bones'][b['name']] = (
                {'rotation': [0, turn[1].replace('180+', ''), 0], 'scale': 'v.av'} if turn else {'scale': ring[b['name']]['scale']})
    for v in 'tf':
        out[f'models/entity/hel_weapons/miriyoku/scythe_v2_{v}.geo.json'] = dumps({'format_version': '1.16.0', 'minecraft:geometry': [{'description': {
            'identifier': f'{GID}held.{v}', 'texture_width': 64, 'texture_height': 64, 'visible_bounds_width': 8, 'visible_bounds_height': 8,
            'visible_bounds_offset': [0, 1.5, 0]}, 'bones': geos[v]}]})
    tex, base = {}, 'textures/entity/hel_weapons/miriyoku/v2/'

    def pic(name, im):
        out[f'{base}{name}.png'] = png(im)
        tex[name] = base + name
    for form in 'ne':
        tex[form] = f'textures/entity/hel_weapons/miriyoku/{FORMS[form]}_scythe_v'
        for i, im in enumerate(pics[form]):
            pic(f'glow_{form}{i}', im)
    for i, im in enumerate(spark_pics()):
        pic(f'spark{i}', im)
    pic('white', np.full((4, 4, 4), 255, np.uint8) - np.array([0, 15, 0, 0], np.uint8))
    pic('pink', np.tile(np.array([244, 196, 240, 255], np.uint8), (4, 4, 1)))
    for i in range(8):
        im = np.zeros((4, 4, 4), np.uint8)
        im[:, :2], im[:, 2:] = (*PAL['e'][i % 2], 255), (*PAL['e'][(i // 2 + i) % 2], 255)
        pic(f'crack{i % 4}', im)
    tex['aura'] = 'textures/entity/hel_weapons/miriyoku/eclipse_aura_vox'
    att = []

    def rc(name, cond, tx, show, arr=None, mat='default', dark=True):
        c = {'geometry': 'Array.geo[v.fp]', 'materials': [{'*': f'Material.{mat}'}], 'textures': [tx], 'part_visibility': [{'*': False}, *({p: True} for p in show)],
             'arrays': {'geometries': {'Array.geo': ['Geometry.t', 'Geometry.f']}}}
        if arr:
            c['arrays']['textures'] = {f'Array.{name}': [f'Texture.{x}' for x in arr]}
        if dark:
            c['ignore_lighting'] = True
        rcs[f'{RID}held.{name}'] = c
        att.append({f'{RID}held.{name}': cond})
    for form in 'ne':
        P = [f't{form}_*', f'f{form}_*']
        rc(f'scythe_{form}', f'v.s{form} && !v.f{form}', f'Texture.{form}', P, dark=False)
        rc(f'flash_{form}', f'v.f{form}', f'Array.flash_{form}[v.fl - 1]', P, ['white', 'pink'])
        on = 'v.ge' if form == 'e' else '!v.ge'
        rc(f'glow_{form}', f'v.g > 0 && {on}', f'Array.glow_{form}[v.g - 1]', [f'gt{form}', f'gf{form}'], [f'glow_{form}{i}' for i in range(6)])
        rc(f'spark_{form}', f'v.sp > 0 && v.sp < 11 && {on}', f'Array.spark_{form}[math.clamp(math.floor(v.sp), 0, 11)]', [f'st{form}_*', f'sf{form}_*'], [f'spark{i}' for i in range(12)])
    rc('cracks', 'v.lk > 0', 'Array.cracks[math.mod(math.floor(v.st), 4)]', ['lte_*', 'lfe_*'], [f'crack{i}' for i in range(4)])
    rc('aura', 'v.au', 'Texture.aura', ['aura_*'], mat='aura', dark=False)
    out['render_controllers/hel_weapons_scythe_v2.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': rcs})
    use = {'hold': f'{AID}held.t.hold', 'aura_third': f'{AID}held.t.rings', 'aura_fp': f'{AID}held.f.rings'}
    play = [{'hold': '!c.is_first_person'}, {'aura_third': '!c.is_first_person && v.au'}, {'aura_fp': 'c.is_first_person && v.au'}]

    def anim(k, clip, w):
        use[k] = f'{AID}held.{clip}'
        play.append({k: w})
    for v, on in (('t', '!c.is_first_person'), ('f', 'c.is_first_person')):
        anim(f'sparks_{v}', f'{v}.sparks', f'{on} && v.sp > 0 && v.sp < 11')
        anim(f'cracks_{v}', f'{v}.cracks', f'{on} && v.lk > 0')
        anim(f'break_{v}', f'{v}.break', f'{on} && v.sk == 18 && v.st >= 26 && v.st < 37')
        anim(f'form_{v}', f'{v}.form', f'{on} && v.sk == 18 && v.st >= 34 && v.st < 41')
        anim(f'rattle_{v}', f'{v}.rattle', f'{on} && v.sk == 19 && v.st >= 6 && v.st < 21')
    anim('rest', 'fp.rest', 'c.is_first_person ? v.rest : 0')
    anim('run', 'fp.run', 'c.is_first_person ? v.run : 0')
    for i, n in HITS.items():
        anim(n, f'fp.{n}', f'c.is_first_person && v.h == {i}')
    for i, s in SKILLS.items():
        anim(s[0], f'fp.{s[0]}', f'c.is_first_person && v.ck == {i} ? v.w : 0')
    out['animations/hel_weapons/miriyoku/scythe_v2.animation.json'] = dumps({'format_version': '1.8.0', 'animations': anims})
    logic = state_machine()
    for form in 'ne':
        out[f'attachables/hel_weapons/miriyoku/{FORMS[form]}_scythe_v.json'] = dumps({'format_version': '1.10.0', 'minecraft:attachable': {'description': {
            'identifier': f'hel_weapons:miriyoku_scythe_{FORMS[form]}_v', 'materials': {'default': 'entity_alphatest', 'aura': 'entity_alphablend'},
            'textures': dict(tex), 'geometry': {'t': f'{GID}held.t', 'f': f'{GID}held.f'}, 'animations': use,
            'scripts': {'animate': play, 'initialize': [INIT + f' v.base = {0 if form == "n" else 1};'], 'pre_animation': logic}, 'render_controllers': att}}})
    return geos
