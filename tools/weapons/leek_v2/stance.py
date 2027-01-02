"""The Shift stance, the slash-throw, the shot behind him and the guard (ducky's feedback 2, film 8, approved 2027-01-02): film/s8.py's
poses as clips of the game. They come last in clips.outside(): a clip's place in that list is its number in the game.

Java (our mod) gets knees that give while a foot is in the air, Bedrock has one-piece legs; while a foot stands both are the same."""
import numpy as np

import art

_body = art._C.get('body')
import film  # noqa: E402
import pose  # noqa: E402
import s8  # noqa: E402

if _body is None:                                                 # the film's stand-in with knees is the film's business
    art._C.pop('body', None)
else:
    art._C['body'] = _body

q = pose.quaver
SR = pose.SR
BIRD = 'orb:13,26,78,.62'                                         # in Aura Mode he circles ...
BEHIND = 'pt:-9,30,13'                                            # ... and hides while the guard is up


def circling(**k):
    return q(BIRD, face=((0, 0),), seed=3, **k)


def hiding(a=None, b=None):
    """a: the tick he goes behind him, b: the tick he dares to come out again; neither: he stays there."""
    K = dict(blink=[(0, .5), (400, .5)])
    if a is not None:
        return q(BIRD, moves=[(a, BEHIND, 6, 3)], face=((0, 0),), seed=3, K=dict(blink=[(a + 4, 0), (a + 5, .5)]))
    if b is not None:
        return q(BEHIND, moves=[(b, BIRD, 8, 3)], face=((0, 0),), seed=3, K=dict(blink=[(b, .5), (b + 2, 0)]))
    return q(BEHIND, face=((0, 0),), seed=3, K=K)


def guard_low_walk(n=39):
    """behind the guard, the same sliding feet as in the stance"""
    w, g = s8.st_walk(n), s8.W8(n, {0: s8.GL}, s8.GL)
    t = pose.T(n)
    s8.sway(g, t, 39, .7)
    a = 2 * np.pi * t / pose.BEAT
    for k in ('wz', 'dk'):
        g[k] = w[k] + (g['dk'] - g['dk'][0] if k == 'dk' else 0)
    R0, R1 = pose.rots(pose.Ry, w['yaw']), pose.rots(pose.Ry, -g['yaw'])      # the feet stay where they are in the world
    for k in ('fr', 'fl'):
        p = pose.mv(R1, pose.mv(R0, np.stack([w[k][:, 0], 0 * t, w[k][:, 1]], 1)))
        g[k] = np.stack([p[:, 0], p[:, 2], w[k][:, 2]], 1)
    g['twist'] += 1.2 * np.sin(a + .6)
    g['cy'] += .2 * np.sin(2 * a - .8)
    return g


def again(k):
    """He clicks on: from the aimed pose, without the way there. k: which side it kicks to."""
    c = s8.W8(11, {0: s8.B, 5.5: s8.B, 8.6: {**s8.S, 'dk': 2.55}, 11: s8.S}, s8.S)
    s8.kick(c, pose.T(11), [-99] * k + [0])
    return s8.pin(c, None, s8.leek_st(), 0, 3)


def shout(first):
    face = ((0, 0), (2, 180), (7, 180), (11, 360)) if first else ((0, 180), (7, 180), (11, 360))
    return lambda: q('head:0', face=face, K=s8.qk([.001]))


# name: (poses, form, Quaver, loop)
CL = {
    'leek_st_in': (s8.leek_in, 'leek', lambda: q('head:0', K=dict(wing=[(0, 0), (3, 45), (8, 0)])), 0),
    'aura_st_in': (s8.aura_in, 'aura', circling, 0),
    'leek_st': (s8.leek_st, 'leek', s8.qst, 1),
    'aura_st': (s8.aura_st, 'aura', circling, 1),
    'leek_st_walk': (s8.st_walk, 'leek', lambda: q('head:0', beat=.2), 1),
    'aura_st_walk': (s8.st_walk, 'aura', lambda: q('orb:13,26,39,.62', face=((0, 0),), seed=3), 1),
    'leek_st_out': (s8.leek_out, 'leek', lambda: q('head:0', beat=.3), 0),
    'aura_st_out': (s8.aura_out, 'aura', circling, 0),
    'slash_throw': (s8.throw, 'leek', lambda: q('head:0', moves=[(0, 'leek:6', 1.6, 2)], face=((0, 0), (1.5, 180)), K=dict(vis=[(0, 1), (s8.REL, 1), (s8.REL + .1, 0)], blink=[(0, 1)])), 0),
    'back_shot': (s8.back, 'leek', shout(True), 0),
    'back_next_a': (lambda: again(1), 'leek', shout(False), 0),
    'back_next_b': (lambda: again(0), 'leek', shout(False), 0),
    'guard_in': (s8.g_up, 'aura', lambda: hiding(a=0), 0),
    'guard': (s8.g_hold, 'aura', hiding, 1),
    'guard_hit': (s8.g_hit, 'aura', hiding, 0),
    'guard_down': (s8.g_down, 'aura', lambda: hiding(b=1), 0),
    'guard_low_in': (s8.st_guard, 'aura', lambda: hiding(a=0), 0),
    'guard_low': (s8.gl_hold, 'aura', hiding, 1),
    'guard_low_walk': (guard_low_walk, 'aura', hiding, 1),
    'guard_low_hit': (s8.gl_hit, 'aura', hiding, 0),
    'guard_low_down': (s8.guard_st, 'aura', lambda: hiding(b=1), 0),
    'guard_sink': (s8.g_sink, 'aura', hiding, 0),
    'guard_rise': (s8.g_rise, 'aura', hiding, 0),
}

L, A, ST, G, GL = s8.FPL, s8.FPA, s8.FS_, s8.FG, s8.FGL


def fp_again(k):
    """(as in the film, from the aimed pose)"""
    return s8.f_kick(s8.fpkeys(11, {0: s8.FB, 5: s8.FB, 11: ST}, s8.FB), [-99] * k + [0])


def jolted(P):
    c = s8.f_hold(P, 10)
    t = np.arange(len(c['phi'])) / SR
    w = pose.S1((10 - t) / 3)
    o = {k: v.copy() for k, v in c.items()}
    s8.f_jolt(c, t, 0)
    for k in c:                                                   # all of it is gone again at the end
        x = w[:, None] if c[k].ndim == 2 else w
        c[k] = o[k] + (c[k] - o[k]) * x
    return c


# what he sees himself: name: (poses, form, loop)
FPC = {
    'leek_st_in': (lambda: s8.f_in(L), 'leek', 0),
    'aura_st_in': (lambda: s8.f_in(A), 'aura', 0),
    'leek_st': (s8.f_st, 'leek', 1),
    'aura_st': (s8.f_st, 'aura', 1),
    'leek_st_walk': (s8.f_walk, 'leek', 1),
    'aura_st_walk': (s8.f_walk, 'aura', 1),
    'leek_st_out': (lambda: s8.f_out(L), 'leek', 0),
    'aura_st_out': (lambda: s8.f_out(A), 'aura', 0),
    'slash_throw': (s8.f_throw, 'leek', 0),
    'back_shot': (s8.f_back, 'leek', 0),
    'back_next_a': (lambda: fp_again(1), 'leek', 0),
    'back_next_b': (lambda: fp_again(0), 'leek', 0),
    'guard_in': (lambda: s8.f_up(A, 7, G), 'aura', 0),
    'guard': (lambda: s8.f_hold(G), 'aura', 1),
    'guard_hit': (lambda: jolted(G), 'aura', 0),
    'guard_down': (lambda: s8.f_down(A, 9, G), 'aura', 0),
    'guard_low_in': (lambda: s8.f_up(ST, 7, GL), 'aura', 0),
    'guard_low': (lambda: s8.f_hold(GL), 'aura', 1),
    'guard_low_walk': (lambda: s8.f_hold(GL, 39), 'aura', 1),
    'guard_low_hit': (lambda: jolted(GL), 'aura', 0),
    'guard_low_down': (lambda: s8.f_down(ST, 8, GL), 'aura', 0),
    'guard_sink': (lambda: s8.fpkeys(7, {0: G, 7: GL}, G), 'aura', 0),
    'guard_rise': (lambda: s8.fpkeys(7, {0: GL, 7: G}, GL), 'aura', 0),
}
AWAY = 'pt:-24,-14,-22'                                           # out of his sight: while the guard is up Quaver hides behind him


def fp_quaver(k):
    """Quaver in front of his own eye."""
    low, free, side = 'leek:5', 'leek:12', 'pt:-17,-7,-30'
    f = ((0, -20),)
    return {
        'leek_st_in': lambda: q(free, moves=[(2, low, 6, 3)], face=f),
        'leek_st_out': lambda: q(low, moves=[(2, free, 6, 4)], face=f),
        'slash_throw': lambda: q(low, face=((0, -20), (.5, 0))),
        'back_shot': lambda: q(low, face=((0, -20), (1.5, -150), (7, -150), (11, -20)), K=s8.qk([.001])),
        'back_next_a': lambda: q(low, face=((0, -150), (7, -150), (11, -20)), K=s8.qk([.001])),
        'back_next_b': lambda: q(low, face=((0, -150), (7, -150), (11, -20)), K=s8.qk([.001])),
        'guard_in': lambda: q(side, moves=[(0, AWAY, 6, 2)], face=((0, 20),)),
        'guard_low_in': lambda: q(side, moves=[(0, AWAY, 6, 2)], face=((0, 20),)),
        'guard_down': lambda: q(AWAY, moves=[(1, side, 8, 2)], face=((0, 20),)),
        'guard_low_down': lambda: q(AWAY, moves=[(1, side, 7, 2)], face=((0, 20),)),
    }.get(k, lambda: q(AWAY if k.startswith('guard') else low if k.startswith('leek') else side, face=((0, 20),) if k[0] != 'l' else f))()


def solve(name, knees):
    fn, form, bird, loop = CL[name]
    return s8.solve8(fn(), form, bird() if bird else None, bool(loop), knees)


def own(name):
    fn, form, loop = FPC[name]
    return film.fpsolve(fn(), form, fp_quaver(name), bool(loop))


def leg_rows(c):
    """A clip solved with knees -> both legs as the mod's base movement wants them (weapon-legs*.json): place of the hip joint, turn
    (Z * Y * X, degrees) and bend of the knee, a row a tick."""
    out = {}
    for side, x in (('right', 1.9), ('left', -1.9)):
        rows, last = [], np.zeros(3)
        p = np.array([x, 12., 0])
        for W in c.world:
            (R, t), (S, _) = W[side + 'Leg'], W[side + 'Shin']
            a = np.degrees([np.arctan2(R[2, 1], R[2, 2]), -np.arcsin(np.clip(R[2, 0], -1, 1)), np.arctan2(R[1, 0], R[0, 0])])
            a = last = last + (a - last + 180) % 360 - 180
            K = R.T @ S
            assert abs(K[0, 0] - 1) < 1e-4, (c.name, side, K)     # a knee only bends one way
            rows.append([round(float(v) + 0., 3) for v in (*(R @ p + t - p), *a, np.degrees(np.arctan2(K[2, 1], K[1, 1])))])
        out[side + '_leg'] = rows
    return {'ticks': c.n, 'loop': c.loop, **out}
