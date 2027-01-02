"""One turn can be written as many angles (x, x + 360, or x + 180 / 180 - y / z + 180). Both games blend two clips by their angles, so a
clip that ends in another spelling than the next one starts in throws the limb all the way round (Kyle saw it on the scythe,
2026-12-24). This picks, for every clip and bone, the spelling with the shortest ways into and out of its neighbours. No pose changes.

tidy(clips): {name: (loops, {bone: [angles per key]})}, names without "ducky_" -> {name: {bone: (seam, [angles], [angles from the seam on])}}"""
import copy
import itertools
import re

import numpy as np

HOPS = [f'sonic_hop{i}_{s}' for i in (1, 2, 3) for s in 'rl']
CHAIN = [(a, b) for a in HOPS for b in HOPS if a[-1] != b[-1]] + [(a, b) for a in HOPS for b in ('sonic_flip', 'sonic_stop')] \
    + [('sonic_flip', b) for b in (*HOPS, 'sonic_stop')] \
    + [('note_tap_a', 'note_tap_b'), ('note_tap_b', 'note_tap_a'), ('note_solo_in', 'note_solo'), ('note_solo', 'note_solo_out'),
       ('note_jet_in', 'note_jet'), ('note_jet', 'note_jet_out'), ('note_jet', 'note_jet_fall'), ('note_jet_out', 'note_jet_fall'),
       ('note_jet_fall', 'note_jet_land'), ('chop_stance', 'chop_swing'),
       ('pearl_throw', 'pearl_land'), ('note_solo', 'encore'), ('note_tap_a', 'encore'), ('note_tap_b', 'encore'), ('encore', 'note_solo_in')]
LOW = [[f'{f}_st{x}' for x in ('', '_in', '_walk', '_out')] for f in ('leek', 'aura')]     # the Shift stance and all that is done out of it
LOW[0] += ['slash_throw', 'back_shot', 'back_next_a', 'back_next_b']
LOW[1] += ['guard', *(f'guard_{x}' for x in ('in', 'hit', 'down', 'low', 'low_in', 'low_walk', 'low_hit', 'low_down', 'sink', 'rise'))]
CHAIN += [(a, b) for f in LOW for a in f for b in f if a != b] + [(a, 'chop_stance') for a in LOW[1]] + [('slash_throw', 'pearl_land')]
LOOPS = [f'{f}_{x}' for f in ('leek', 'aura') for x in ('ready', 'walk', 'run', 'idle')]
SHIFTS = np.array(list(itertools.product((-360., 0, 360.), repeat=3)))


def base(n):
    for tail in ('_up', '_go'):
        n = n.removesuffix(tail)
    return n


def after(names):
    """{clip: the clips that can follow it}. Carrying goes into everything and everything ends in carrying."""
    out = {n: set() for n in names}
    for a in names:
        for b in names:
            x, y = base(a), base(b)
            if a != b and (x in LOOPS or y in LOOPS or (x, y) in CHAIN):
                out[a].add(b)
    return out


def other(v):
    return np.stack([v[..., 0] + 180, 180 - v[..., 1], v[..., 2] + 180], -1)


def plain(clip, bone):
    """Something is added to these angles in the game (where he looks; a hit in the Chop's stance): only whole turns may go."""
    return bone == 'head' or base(clip) == 'chop_stance'


def ways(v, only=False):
    """Every spelling of a whole curve worth looking at, as functions; the nearest whole turns to nothing first."""
    out = []
    for f in (lambda a: a,) if only else (lambda a: a, other):
        off = -360 * np.round(f(v[0]) / 360)
        out += [(lambda a, f=f, o=off + s: f(a) + o) for s in SHIFTS]
    return out


def tidy(clips):
    nxt = after(clips)
    prev = {n: [a for a in clips if n in nxt[a]] for n in clips}
    out = {n: {} for n in clips}
    for bone in sorted({b for _, c in clips.values() for b in c}):
        own = {n: np.array(c[bone], float) for n, (_, c) in clips.items() if bone in c}
        loop = {n: clips[n][0] for n in own}
        W = {n: ways(v, plain(n, bone)) for n, v in own.items()}
        W_end = {n: ways(v[::-1], plain(n, bone)) for n, v in own.items()}
        S = {n: np.array([w(own[n][0]) for w in W[n]]) for n in own}
        E = {n: np.array([w(own[n][-1]) for w in W_end[n]]) for n in own}
        start, end = {n: 0 for n in own}, {n: 0 for n in own}
        far = lambda c, near: np.abs(c[:, None] - np.array(near)[None]).sum(2).sum(1) if near else 0
        for n in own:                                                # begin near the spelling closest to nothing
            start[n] = int(np.argmin(np.abs(S[n]).sum(1)))
            end[n] = int(np.argmin(np.abs(E[n]).sum(1)))
        ending = lambda n: W[n][start[n]](own[n][-1]) if loop[n] else E[n][end[n]]
        for _ in range(12):
            was = dict(start), dict(end)
            for n in own:
                into, on = [ending(a) for a in prev[n] if a in own], [S[b][start[b]] for b in nxt[n] if b in own]
                cost = far(S[n], into) + (far(np.array([w(own[n][-1]) for w in W[n]]), on) if loop[n] else 0) + np.abs(S[n]).sum(1) * 1e-3
                start[n] = int(np.argmin(cost))
                if not loop[n]:
                    end[n] = int(np.argmin(far(E[n], on) + np.abs(E[n]).sum(1) * 1e-3))
            if was == (start, end):
                break
        for n, v in own.items():
            a = W[n][start[n]](v)
            if loop[n] or np.abs(a[-1] - E[n][end[n]]).max() < 1:
                out[n][bone] = (None, a, a)
                continue
            b, on = W_end[n][end[n]](v), np.array([S[x][start[x]] for x in nxt[n] if x in own])
            better = [np.abs(on - q).sum() < np.abs(on - p).sum() for p, q in zip(a, b)]
            seam = len(v) - 1                                        # as early as it helps: a clip can also be cut short
            while seam > 1 and better[seam - 1]:
                seam -= 1
            out[n][bone] = (seam, a, b)
    return out


def number(v):
    """The angle in "v.is_first_person ? 0 : 24 - this"."""
    return float(v) if not isinstance(v, str) else float(re.search(r': (-?[\d.]+(?:e-?\d+)?)', v)[1])


def written(v, new, d):
    x = round(float(new), d) + 0.
    return x if not isinstance(v, str) else re.sub(r': (-?[\d.]+(?:e-?\d+)?)', f': {x:g}', v, count=1)


def files(animations, prefix, java):
    """Does it to finished clips, in place: Java's (numbers) or Bedrock's (Molang around them)."""
    got = {}
    for n, a in animations.items():
        if n.startswith(prefix) and a.get('bones') and 'chop_hurt' not in n:
            a['bones'] = copy.deepcopy(a['bones'])
            curve = {b: c['rotation'] if isinstance(c['rotation'], dict) else {'0.0': c['rotation']} for b, c in a['bones'].items()
                     if 'rotation' in c and b not in ('rightItem', 'right_item')}
            got[n.removeprefix(prefix)] = a, {b: (sorted(r, key=float), r) for b, r in curve.items()}
    new = tidy({n: (a.get('loop') is True, {b: [[number(x) for x in r[k]] for k in ks] for b, (ks, r) in c.items()}) for n, (a, c) in got.items()})
    for n, (a, c) in got.items():
        for b, (ks, r) in c.items():
            seam, start, end = new[n][b]
            w = lambda k, v: [written(o, x, 2 if java else 1) for o, x in zip(r[k], v)]
            if len(ks) == 1:
                a['bones'][b]['rotation'] = {ks[0]: w(ks[0], start[0])} if java else w(ks[0], start[0])
                continue
            out = {}
            for i, k in enumerate(ks):
                if seam is None or i < seam:
                    out[k] = w(k, start[i])
                elif i > seam:
                    out[k] = w(k, end[i])
                elif java:                                           # both spellings of one pose, a moment apart
                    out[f'{float(k) - 1e-4:.4f}'] = w(k, start[i])
                    out[k] = w(k, end[i])
                else:
                    out[k] = {'pre': w(k, start[i]), 'post': w(k, end[i])}
            a['bones'][b]['rotation'] = out
