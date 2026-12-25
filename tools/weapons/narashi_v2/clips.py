"""Narashi's 42 clips (approved 2026-12-25), straight from the film's source: her body, the staff's own moving parts and her own
view, each as a pose per tick. Used for the Bedrock files (held.py) and the client mod's clips (java_clips.py)."""
import functools
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
for p in (HERE, HERE / 'film', HERE.parent / 'scythe_v2'):
    if str(p) not in sys.path:
        sys.path.insert(0, str(p))

import export_nara as X                                       # noqa: E402  the film's own code

NAMES = list(X.ALL)                                           # clip number = place in this list, from 1 (the handover's table)
ID = {n: i for i, n in enumerate(NAMES, 1)}
LOOP = {n: bool(X.ALL[n][1]) for n in NAMES}
NOUP = tuple(n for n in X.NOUP if n != 'ready')               # no version for walking. Resting has one: she may crouch, or sit in a boat
AIMED = X.AIMED                                               # the arm follows where she looks
STAFF = X.G('staff')
HAND, P0, EYE, FS = X.HAND, X.P0, X.EYE_, X.FS
LINK = 100                                                    # what the body tells the staff is 100 + clip number (the scythe uses 1-19)


@functools.lru_cache(None)
def frames(n):
    """-> (body: [{bone: (R, T)}] in its parent, staff parts: [{bone: (R, T, scale)}], her view: [(R, T)], its parts), one per tick."""
    f, lp = X.ALL[n]
    body, parts = X.body_frames(X.solve(f(), bool(lp)))
    g, l2 = X.FP[n]
    fp, fparts = X.fp_frames(X.fpsolve(g(), bool(l2)))
    assert len(body) == len(fp), n
    return body, parts, fp, fparts


@functools.lru_cache(None)
def ticks(n):
    return len(frames(n)[0]) - 1


def table():
    """What the server needs to know (HEL-Weapons StaffMind): name, number, ticks, loop or once, up = has a version for walking."""
    return ''.join(f"{n} {ID[n]} {ticks(n)} {'loop' if LOOP[n] else 'once'} {'-' if n in NOUP else 'up'}\n" for n in NAMES)


def rings():
    """Where the lantern of her staff is, every tick of every clip: name, then x,y,z in units from her feet (x to her right, z behind
    her), turned with her body. For the effects that come out of it."""
    import pose
    o = []
    for n in NAMES:
        F = X.solve(X.ALL[n][0](), LOOP[n])
        p = []
        for t in range(ticks(n) + 1):
            b = X.at(F, t)[0]['base']
            p.append(','.join(f'{x:.0f}' for x in b[0].T @ (pose.lantern(F, t) - b[1])))
        o.append(f"{n} {' '.join(p)}\n")
    return ''.join(o)


def world(n, t):
    """{bone: (R, T)} of her body at tick t, feet at 0, not turned; 'staff' too."""
    F = X.solve(X.ALL[n][0](), LOOP[n])
    W, L = X.at(F, t)
    b = W['base']
    return {k: (b[0].T @ R, b[0].T @ (p - b[1])) for k, (R, p) in W.items()}, L


# ---------------------------------------------------------------- angles

def closest(e, ref):
    """The way of writing turn e (degrees, x y z) that lies closest to ref."""
    best = None
    for v in (np.array(e, float), np.array([e[0] + 180, 180 - e[1], e[2] + 180])):
        v = ref + ((v - ref + 180) % 360 - 180)
        if best is None or np.abs(v - ref).sum() < np.abs(best - ref).sum():
            best = v
    return best


def angles(Rs, ref):
    """A smooth row of angles that starts as close to ref as it can: two clips can then be blended without a whirl."""
    out = []
    for R in Rs:
        out.append(closest(X.dec(R), out[-1] if out else ref))
    return np.array(out)


NEXT = {'rain_call': 'rain', 'big_grow': 'big_hold', 'ride_call': 'ride_up', 'ride_float': 'ride_land'}   # what follows by itself; else "ready"


def homeward(A, loop, home):
    """The same poses, but written so that whatever comes next is near: a loop stays round its own start, a clip that ends comes
    home (not while it is still fading in). Where the writing changes, jumps() finds it."""
    out, cur, ref = [A[0]], A[0], A[0] if loop else home
    for i in range(1, len(A)):
        cur = closest(A[i], cur)
        if loop or i >= 8:
            c = closest(A[i], ref)
            last = not loop and i >= len(A) - 3
            if np.abs(cur - ref).max() > 200 or last and np.abs(c - ref).sum() < np.abs(cur - ref).sum() - 40:
                cur = c
        out.append(cur)
    return np.array(out)


def jumps(A):
    """{tick: the angles just before it changes how it writes the same turn}"""
    o = {}
    for i in range(1, len(A)):
        c = closest(A[i], A[i - 1])
        if np.abs(c - A[i]).max() > 1e-3:
            o[i] = c
    return o


def rotv(E):
    """(..., 3) degrees -> (..., 3, 3), R = Rz Ry Rx"""
    E = np.radians(np.asarray(E, float))
    (a, b, c), (p, q, r) = np.moveaxis(np.cos(E), -1, 0), np.moveaxis(np.sin(E), -1, 0)
    return np.stack([np.stack([b * c, p * q * c - a * r, a * q * c + p * r], -1), np.stack([b * r, p * q * r + a * c, a * q * r - p * c], -1),
                     np.stack([-q, p * b, a * b], -1)], -2)


def detour(A, B):
    """Degrees more than needed that a blend from A to B turns (the game blends the three angles, not the turn)."""
    s = np.linspace(0, 1, 7)[:, None]
    R = rotv(A[..., None, :] * (1 - s) + B[..., None, :] * s)
    ang = lambda P, Q: np.degrees(np.arccos(np.clip((np.einsum('...ij,...ij->...', P, Q) - 1) / 2, -1, 1)))
    return ang(R[..., 1:, :, :], R[..., :-1, :, :]).sum(-1) - ang(R[..., 0, :, :], R[..., -1, :, :])


def often(a, b):
    """How much a blend from clip a to clip b matters: 10 = happens all the time."""
    ride = [n.startswith('ride_') and n not in ('ride_land', 'ride_call') for n in (a, b)]
    base = ('ready', 'walk', 'run', 'carry_idle')
    if NEXT.get(a) == b or (a, b) in (('rain', 'rain_end'), ('gun', 'gun_end'), ('big_hold', 'big_send'), ('big_grow', 'big_send')):
        return 40.
    if all(ride) or a in base or b in base or a[:4] == b[:4]:
        return 10.
    return .2 if any(ride) else 1.


def settle(rows):
    """rows {clip: [R per tick]} of one bone -> {clip: angles}: every clip written so that blends between clips go the short way."""
    E, cand = {}, {}
    ref = X.dec(rows['ready'][0])
    home = {n: closest(X.dec(rows[NEXT.get(n, 'ready')][0]), ref) for n in rows}
    whole = lambda n, a: homeward(a, LOOP[n], home[n])
    for n, Rs in rows.items():
        a = angles(Rs, ref)
        E[n] = whole(n, a)
        o = []
        e = a[0]
        for v in (e, np.array([e[0] + 180, 180 - e[1], e[2] + 180])):
            v = ref + ((v - ref + 180) % 360 - 180)
            for k in np.ndindex(2, 2, 2):
                w = v - 360 * np.array(k) * np.where(v >= ref, 1, -1)
                if np.abs(w - ref).max() < 330:
                    o.append(w)
        o.sort(key=lambda w: np.abs(w - ref).sum())
        cand[n] = o
    if max(np.ptp(np.array([a[0] for a in E.values()]), 0)) < 60:      # they all lie close together anyway
        return E
    samp = {n: np.unique(np.linspace(0, len(rows[n]) - 1, 4).astype(int)) for n in rows}
    full = {}

    def path(n, e):
        k = (n, tuple(np.round(e, 6)))
        if k not in full:
            full[k] = whole(n, angles(rows[n], e))
        return full[k]
    names = list(rows)
    out = np.array([[often(a, b) if a != b else 0 for b in names] for a in names])
    for _ in range(3):
        same = True
        for i, n in enumerate(names):
            if n == 'ready':
                continue
            oth = [m for m in names if m != n]
            start = np.array([E[m][0] for m in oth])
            tails = np.concatenate([E[m][samp[m]] for m in oth])
            wt = np.concatenate([np.full(len(samp[m]), out[names.index(m), i] / len(samp[m])) for m in oth])
            best = None
            for e in [E[n][0]] + cand[n]:
                a = path(n, e)
                mine = a[samp[n]]
                c = (wt * detour(tails, np.broadcast_to(a[0], tails.shape))).sum()
                c += sum((out[i, [names.index(m) for m in oth]] * detour(np.broadcast_to(q, start.shape), start)).sum() for q in mine) / len(mine)
                if best is None or c < best[0] - 1:
                    best = (c, a)
            same &= np.allclose(best[1], E[n])
            E[n] = best[1]
        if same:
            break
    return E


def thin(A, tol, pre=None):
    """Ticks to keep so that straight lines between them stay within tol; at the ticks in pre the row starts anew."""
    k, a, pre = [0], 0, pre or {}
    while a < len(A) - 1:
        b = a + 1
        while b + 1 < len(A) and b not in pre:
            i = np.arange(a + 1, b + 1)
            w = ((i - a) / (b + 1 - a))[:, None]
            if np.abs(A[a] * (1 - w) + pre.get(b + 1, A[b + 1]) * w - A[i]).max() > tol:
                break
            b += 1
        k.append(b)
        a = b
    return k
