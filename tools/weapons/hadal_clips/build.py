"""poses.npz -> the three files the game uses (python build.py):
  1. the client mod: assets/houseofel/hadal_clips.bin  (Java: every joint as a quaternion, per tick)
  2. the Bedrock pack: ../clips/hadal_moves.bedrock.animation.json  (port_spike_packs.py takes it from there)
  3. the server: HEL-Weapons/src/main/resources/hadal_clips.txt  (lengths, where his fist is)
See docs/HADAL-DUET-BUILD.md, "All the moves".
"""
import json
import math
import struct
import sys
from pathlib import Path

import numpy as np
from rot import Rx, Ry, Rz, ease, euler, mat, quat, slerp, zyx

HERE = Path(__file__).parent
REPO = HERE.parents[2]
MOD = REPO.parent / REPO.name.replace("Plugin-Source-", "Plugin-Source-Fabric-") / "fabric/src/client/resources/assets/houseofel/hadal_clips.bin"

HIP, NECK = np.array([0, 12., 0]), np.array([0, 24., 0])
RARM, LARM, RLEG, LLEG = np.array([5., 22, 0]), np.array([-5., 22, 0]), np.array([1.9, 12, 0]), np.array([-1.9, 12, 0])
FIST, ITEM = np.array([6., 13, 0]), np.array([6., 15, 1])
CHEST = 20.0                                                  # a tow tilts the whole man about this height
RING = np.array([0, 14., 0])
ONCE, LOOP, HOLD = 0, 1, 2
# turn kinds: 0 as he stands; 1 follows the anchor round (parameter: where it started); 2 faces a direction (parameter);
# 3 only the clip's own turn; 4 coasting out of a spin back to the front
STAND, ROUND, FACE, OWN, COAST = range(5)
# legs: 0 the clip's always, 1 the clip's only while he stands, 2 the game's, 3 the clip's steps at his real pace
ALWAYS, STILL, GAME, GAIT = range(4)

#        clip: (plays, turn, legs, tick from which walking ends it (-1 never), Bedrock: seconds to fade out of it)
TABLE = {
    "ready": (LOOP, STAND, STILL, -1, .2), "idle": (LOOP, STAND, STILL, -1, .15), "tip": (ONCE, STAND, STILL, -1, .15),
    "walk": (LOOP, STAND, GAIT, -1, .15), "run": (LOOP, STAND, GAIT, -1, .15),
    "chain_idle": (LOOP, STAND, STILL, -1, .15), "chain_walk": (LOOP, STAND, GAIT, -1, .15),
    "heave": (HOLD, STAND, STILL, -1, .1), "heave_hold": (LOOP, STAND, STILL, -1, .1),
    "throw_light": (ONCE, STAND, STILL, 10, .15), "throw_medium": (ONCE, STAND, STILL, 12, .15), "throw_far": (ONCE, STAND, STILL, 14, .15),
    "throw_skip": (ONCE, STAND, STILL, 10, .15), "catch": (ONCE, STAND, STILL, 14, .15),
    "strain": (HOLD, FACE, ALWAYS, -1, 0), "strain_walk": (LOOP, STAND, STILL, -1, .15), "strain_short": (HOLD, FACE, ALWAYS, -1, 0),
    "tear_loose": (ONCE, FACE, ALWAYS, -1, 0),
    "haul_start": (ONCE, FACE, ALWAYS, -1, .15), "haul_fly": (HOLD, FACE, ALWAYS, -1, .15),
    "perch_land": (ONCE, STAND, STILL, 8, .15), "perch_idle": (LOOP, STAND, STILL, -1, .15),
    "heavy_bash": (ONCE, STAND, STILL, 21, .15), "heavy_bash_walk": (ONCE, STAND, GAME, -1, .15),
    "swing": (ONCE, ROUND, ALWAYS, -1, 0), "spin_up": (HOLD, ROUND, ALWAYS, -1, 0), "swing_coast": (ONCE, COAST, ALWAYS, 24, .15),
    "great_throw": (HOLD, OWN, ALWAYS, -1, .1),
    "tow_tumble": (ONCE, FACE, ALWAYS, -1, .2), "tow_ski": (LOOP, FACE, ALWAYS, -1, .2), "tow_liftoff": (HOLD, FACE, ALWAYS, -1, .2),
    "tow_fly": (LOOP, FACE, ALWAYS, -1, .2), "tow_crest": (HOLD, FACE, ALWAYS, -1, .2), "tow_dive": (LOOP, FACE, ALWAYS, -1, .2),
    "tow_brace": (HOLD, FACE, ALWAYS, -1, .1), "tow_end": (ONCE, FACE, STILL, 5, .15), "tow_land": (ONCE, FACE, STILL, 20, .15),
    "bell_plant": (ONCE, FACE, STILL, 20, .15), "bell_vigil": (LOOP, FACE, STILL, 0, .15), "bell_end": (ONCE, FACE, STILL, 0, .15),
    "bell_call": (ONCE, FACE, STILL, 20, .15),
    "maw_open": (ONCE, FACE, STILL, 19, .15), "maw_haul": (LOOP, FACE, STILL, 0, .15), "maw_slam": (ONCE, FACE, STILL, 46, .15),
    "maw_rise": (ONCE, FACE, STILL, 0, .15),
    "boat_jump": (HOLD, STAND, ALWAYS, -1, .15), "boat_land": (ONCE, FACE, ALWAYS, -1, .15),
    "boat_rest": (LOOP, FACE, ALWAYS, -1, .25), "boat_sail": (LOOP, FACE, ALWAYS, -1, .25), "boat_back": (LOOP, FACE, ALWAYS, -1, .25),
    "lightning": (ONCE, STAND, STILL, 12, .15),
    "mate_hold": (LOOP, STAND, ALWAYS, -1, .15), "mate_fly": (LOOP, FACE, ALWAYS, -1, .15),
    "mate_carry": (LOOP, STAND, ALWAYS, -1, .15), "mate_rest": (LOOP, STAND, ALWAYS, -1, .15),
}
SWING_TICKS, SPIN_TICKS, SPIN_WAIT = 26, 60, 24             # HadalMelee: one circle, full charge, longest wait for his aim
COAST_TURN = 20                                              # tick of swing_coast at which he stops following the anchor


class Pose:
    """One tick as joints: b body, h head, r / l arms (in the body's frame), rl / ll legs; hip, rlp, llp places; a, o held anchor."""
    ROT = ("b", "h", "r", "l", "rl", "ll", "a")
    POS = ("hip", "rlp", "llp", "o")

    def __init__(s, row=None):
        if row is None:
            return
        row = np.asarray(row, float)
        s.b, s.hip, s.h, s.r, s.l = mat(row[:4]), row[4:7].copy(), mat(row[7:11]), mat(row[11:15]), mat(row[15:19])
        s.rl, s.rlp, s.ll, s.llp = mat(row[19:23]), row[23:26].copy(), mat(row[26:30]), row[30:33].copy()
        s.a, s.o = (mat(row[33:37]), row[37:40].copy()) if len(row) > 33 else (None, None)

    def copy(s):
        n = Pose()
        for k, v in s.__dict__.items():
            setattr(n, k, None if v is None else v.copy())
        return n

    def mix(s, other, k):
        n = Pose()
        for f in s.ROT:
            a, b = getattr(s, f), getattr(other, f)
            setattr(n, f, None if a is None or b is None else slerp(a, b, k))
        for f in s.POS:
            a, b = getattr(s, f), getattr(other, f)
            setattr(n, f, None if a is None or b is None else a * (1 - k) + b * k)
        return n

    def world(s):
        """Every part as (turn, shift), in his space."""
        tb = s.hip - s.b @ HIP
        at = lambda R, p, to: (R, to - R @ p)
        W = {"body": (s.b, tb), "head": at(s.b @ s.h, NECK, s.b @ NECK + tb), "rightArm": at(s.b @ s.r, RARM, s.b @ RARM + tb),
             "leftArm": at(s.b @ s.l, LARM, s.b @ LARM + tb), "rightLeg": at(s.rl, RLEG, s.rlp), "leftLeg": at(s.ll, LLEG, s.llp)}
        if s.a is not None:
            R, t = W["rightArm"]
            W["anchor"] = (R @ s.a, R @ s.o + t)
        return W

    def fist(s):
        R, t = s.world()["rightArm"]
        return R @ FIST + t


class Clip:
    def __init__(s, name, poses, gain=None, turn=None, track=None):
        s.name, s.poses, s.track = name, poses, track
        s.plays, s.kind, s.legs, s.free, s.fade = TABLE[name]
        n = len(poses)
        s.gain = np.zeros(n) if gain is None else np.asarray(gain, float)
        s.turn = np.zeros(n) if turn is None else np.asarray(turn, float)
        s.ticks = n - 1
        s.held = poses[0].a is not None


def round_and_round():
    """How far the anchor has gone round him, per tick (HadalMelee): the circle, then ever faster while he holds."""
    deg, spin = [0.0], 0
    for t in range(1, SPIN_TICKS + SPIN_WAIT + 1):
        f = t / SWING_TICKS
        if f < 1:
            deg.append(360 * (1.5 * f * f - .5 * f ** 3))
        else:
            k = min(1, (t - SWING_TICKS) / (SPIN_TICKS - SWING_TICKS))
            spin = math.degrees(math.pi * 3 / SWING_TICKS + .2 * k)
            deg.append(deg[-1] + spin)
    return np.array(deg)


def clips():
    z = np.load(HERE / "poses.npz")
    film = {k: [Pose(r) for r in z[k]] for k in z.files if "." not in k}
    turn = {k: z[k + ".turn"].astype(float) for k in film}
    track = {k: z[k + ".anchor"] for k in film if k + ".anchor" in z.files}
    # the bell tolls 20, 60, 100... ticks after F and bell_plant ends at 40: the loop has its toll in the middle
    film["bell_vigil"] = film["bell_vigil"][20:40] + film["bell_vigil"][:21]
    track["bell_vigil"] = [*track["bell_vigil"][20:40], *track["bell_vigil"][:21]]
    out = {}

    def add(name, poses=None, **kw):
        out[name] = Clip(name, poses or film[name], track=track.get(name), **kw)

    # standing with it at his side before he sets it down: the pose every fight clip begins and ends in, breathing
    rest = film["heave"][0]
    ready = []
    for i in range(41):
        p, s = rest.copy(), math.sin(2 * math.pi * i / 40)
        p.b = Rx(-.9 * s) @ p.b
        p.h = Rx(.7 * s) @ p.h
        ready.append(p)
    add("ready", ready)
    n = lambda k: len(film[k])
    face = lambda name, t=None: add(name, gain=np.ones(n(name)), turn=np.zeros(n(name)) if t is None else t)
    add("heavy_bash", bash(film["heavy_bash"], False))
    add("heavy_bash_walk", bash(film["heavy_bash"], True))
    face("strain", turn["strain"])                           # turns his back to it and hauls over the shoulder
    add("strain_walk", [film["strain"][i] for i in range(4, 27)] + [film["strain"][26].mix(film["strain"][4], k) for k in (.35, .75, 1)])
    short = [film["strain"][i] for i in [*range(27), *range(28, 41)]] + [film["strain"][i] for i in range(94, 101)]
    short_turn = [turn["strain"][i] for i in [*range(27), *range(28, 41)]] + [turn["strain"][i] for i in range(94, 101)]
    for i, k in ((40, .3), (41, .65)):                       # an empty chain gives after 46 ticks
        short[i] = film["strain"][40].mix(short[i], k)
    add("strain_short", short, gain=np.ones(len(short)), turn=short_turn)
    face("tear_loose", turn["tear_loose"])
    # one circle, then round and round: he turns with the real anchor, as fast as it goes
    deg = round_and_round()
    w = np.array([ease((i - 2) / 6) for i in range(SWING_TICKS + 1)])
    lead = np.array([turn["swing"][i] / w[i] - deg[i] if w[i] > .05 else 0 for i in range(SWING_TICKS + 1)])
    lead[:3] = lead[3]
    add("swing", gain=w, turn=w * (deg[:SWING_TICKS + 1] + lead))
    more = [film["spin_up"][i] for i in range(37)]
    back = [film["spin_up"][i] for i in (35, 34, 33, 32, 31, 30, 31, 32, 33, 34, 35, 36)]
    more = (more + back * 3)[:SPIN_TICKS + SPIN_WAIT - SWING_TICKS + 1]
    ahead = [10 + 4 * ease((i - 4) / 10) for i in range(len(more))]
    ahead[0] = lead[-1]
    for i in range(1, 5):
        ahead[i] = lead[-1] + (ahead[i] - lead[-1]) * i / 5
    add("spin_up", more, gain=np.ones(len(more)), turn=deg[SWING_TICKS:] + ahead)
    c = turn["swing_coast"]
    left = 720 - c[COAST_TURN]
    gain = [1 if i <= COAST_TURN else max(0, (720 - v) / left) for i, v in enumerate(c)]
    own = [v - c[COAST_TURN] if i <= COAST_TURN else max(0, v - 720) if g == 0 else 0 for i, (v, g) in enumerate(zip(c, gain))]
    for i in range(COAST_TURN + 1, len(c)):                  # after the overshoot he settles a little short of the front, then on it
        if i > int(np.argmax(c)) and c[i] < 720:
            gain[i], own[i] = 0, c[i] - 720
    add("swing_coast", gain=gain, turn=own)
    add("great_throw", turn=turn["great_throw"] - 1440)
    for k in TABLE:
        if k in out:
            continue
        face(k) if TABLE[k][1] == FACE else add(k)
    assert set(out) == set(TABLE)
    for c in out.values():
        if c.plays == LOOP:
            assert max(np.abs(c.poses[0].fist() - c.poses[-1].fist())) < .05, c.name
    return {k: out[k] for k in TABLE}


def corners():
    """The anchor model's corners, about its middle."""
    sys.path.insert(0, str(HERE.parent))
    import make_anchor3d as a3
    from itertools import product
    return np.array([[e[k][i] for i, k in enumerate(c)] for e in a3.java_elements("anchor") for c in product(("from", "to"), repeat=3)], float) - 8


def bash(film, walking):
    """Kyle's approved Heavy Bash, ticks 3 to 21 as they are; the end now goes into the new way he carries it. While he
    walks the hips stay where the game has them, so the anchor is tipped down until it hits the ground again."""
    out = []
    C = corners()
    lowest = lambda p: ((p.world()["anchor"][0] @ C.T * .8).T + p.world()["anchor"][1])[:, 1].min()
    if not walking:
        return film
    first = film[0].copy()
    first.hip = HIP.copy()
    for i, f in enumerate(film):
        p = f.copy()
        p.hip = HIP.copy()
        p.rl = p.ll = np.eye(3)
        p.rlp, p.llp = RLEG.copy(), LLEG.copy()
        if 9 <= i <= 21:
            floor = -4.0
        elif i > 21:
            floor = -4 + (min(lowest(first), 2.6) + 4) * ease((i - 21) / 8)
        else:
            floor = None
        if floor is not None:                                # turn it about the ring until its lowest corner is there
            for _ in range(240):
                low = lowest(p)
                if floor - .05 <= low <= floor + .15:
                    break
                W = p.world()
                R, c = W["anchor"]
                ring = c + R @ RING * .8
                ax = np.cross(R @ np.array([0, -1., 0]), [0, 1., 0])
                g = np.linalg.norm(ax)
                if g < 1e-3:
                    break
                ax /= g
                d = math.radians(.25 if low < floor else -.25)
                q = np.array([*(ax * math.sin(d / 2)), math.cos(d / 2)])
                R2 = mat(q) @ R
                Ra, ta = W["rightArm"]
                p.a, p.o = Ra.T @ R2, Ra.T @ (ring - R2 @ RING * .8 - ta)
        out.append(p)
    return out


# ---------------------------------------------------------------------------------------------------- 1. the client mod
def displays():
    sys.path.insert(0, str(HERE.parent))
    import make_anchor3d as a3
    return [a3.display(k)["thirdperson_righthand"] for k in ("anchor", "heave")]


def write_java(C):
    b = bytearray(b"HKC1")
    for d in displays():                                     # how the pack's two held models are placed: the mod undoes it
        for k in ("rotation", "translation", "scale"):
            b += struct.pack(">3f", *d.get(k, (0, 0, 0)))
    b += struct.pack(">H", len(C))
    q16 = lambda R: struct.pack(">4h", *(int(round(v * 32767)) for v in quat(R)))
    p16 = lambda v: struct.pack(">3h", *(int(round(x * 256)) for x in v))
    for c in C.values():
        name = c.name.encode()
        b += struct.pack(">B", len(name)) + name + struct.pack(">HBBBbB", c.ticks, c.plays, c.kind, c.legs, c.free, c.held)
        for p, g, t in zip(c.poses, c.gain, c.turn):
            b += q16(p.b) + p16(p.hip) + q16(p.h) + q16(p.r) + q16(p.l) + q16(p.rl) + p16(p.rlp) + q16(p.ll) + p16(p.llp)
            if c.held:
                b += q16(p.a) + p16(p.o - RARM)
            b += struct.pack(">ff", g, t)
    MOD.write_bytes(bytes(b))
    return len(b)


# ---------------------------------------------------------------------------------------------------- 2. the Bedrock pack
FP = "v.is_first_person ? 0 : "
BUSY = "math.clamp(q.modified_move_speed * 3 + q.is_sneaking + q.is_riding, 0, 1)"
LEGS = {ALWAYS: "", STILL: f" * (1 - {BUSY})", GAIT: " * (1 - math.clamp(q.is_sneaking + q.is_riding, 0, 1))"}
GRIP = Rx(-113.) @ Ry(-90.)                                  # how the pack's attachable holds it (port_spike_packs: hadal_knell)
GRIP_AT = ITEM + GRIP @ (np.array([0, 10, 2.5]) - [0, 24., 0]) * .8
# Bedrock seats a player 0.35 blocks under a display, Java 0.6 (Geyser 2.x, EntityUtils.updateMountOffset): lowered to the same place
SEATED, SINK = {"boat_land", "boat_rest", "boat_sail", "boat_back"}, .25 * 16 / .9375
WAY = "math.mod(q.mark_variant - 1, 72) * 5"                 # HadalClip.mark: 1 + direction / 5 + 72 * (tilt / 5 + 12)
TILT = "(q.mark_variant ? (math.floor((q.mark_variant - 1) / 72) - 12) * 5 : 0)"
OFF = f"(q.mark_variant ? math.min_angle({WAY} - q.body_y_rotation) : 0)"
REST = f"math.mod({WAY} * -1 - %s + q.body_y_rotation + 3680, 360) - 80"    # what is left to the front, -80..280


def num(x, n=3):
    v = round(float(x), n)
    return int(v) if v == int(v) else v


def angles(turns):
    """Angles without whirls: small at both ends, steady in between; where the two spellings meet, a key says both.
    -> list of (before, after)"""
    fwd = [euler(turns[0])]
    for R in turns[1:]:
        fwd.append(euler(R, fwd[-1]))
    end = [euler(turns[-1])]
    for R in reversed(turns[:-1]):
        end.append(euler(R, end[-1]))
    end.reverse()
    if np.abs(fwd[-1] - end[-1]).max() < 1:
        return [(a, a) for a in fwd]
    size = lambda a: np.abs(a).max()
    best = min(range(1, len(turns) - 1), key=lambda i: max(max(map(size, fwd[:i + 1])), max(map(size, end[i:]))))
    return [(a, a) for a in fwd[:best]] + [(fwd[best], end[best])] + [(b, b) for b in end[best + 1:]]


def keep(rows, off):
    """Which ticks need a key: the straight lines between them stay within {@code off}."""
    n = len(rows)
    seams = [i for i, (a, b) in enumerate(rows) if np.abs(a - b).max() > 1]
    marks = sorted({0, n - 1, *seams})
    out = set(marks)

    def cut(i, j):
        if j - i < 2:
            return
        a, b = rows[i][1], rows[j][0]
        worst, at = 0, i
        for k in range(i + 1, j):
            f = (k - i) / (j - i)
            d = np.abs(rows[k][0] - (a * (1 - f) + b * f)).max()
            if d > worst:
                worst, at = d, k
        if worst > off:
            out.add(at)
            cut(i, at)
            cut(at, j)

    for i, j in zip(marks, marks[1:]):
        cut(i, j)
    return sorted(out)


def track(rows, off, write):
    at = keep(rows, off)
    if len(at) == 2 and np.abs(rows[0][0] - rows[-1][0]).max() < off:
        return write(rows[0][0])
    out = {}
    for i in at:
        a, b = rows[i]
        out["%.2f" % (i / 20)] = write(a) if np.abs(a - b).max() <= 1 else {"pre": write(a), "post": write(b)}
    return out


def hang(p):
    """The arm's turn undone, all but where his chest faces."""
    z = p.b @ [0, 0, 1]
    return (p.b @ p.r).T @ Ry(np.degrees(np.arctan2(z[0], z[2])))


def write_bedrock(C):
    out = {}
    for c in C.values():
        legs = LEGS.get(c.legs, "")
        own = lambda e, tail="": [FP + (f"({num(v)} - this){tail}" if tail else f"{num(v)} - this") for v in e]
        add = lambda e, tail="": [0 if abs(v) < 5e-4 else FP + f"{num(v)}{tail}" for v in e]
        turn = lambda R: np.array(R)
        flip = lambda rows: [(a * [-1, -1, 1], b * [-1, -1, 1]) for a, b in rows]
        place = lambda v: (v * [-1, 1, 1],) * 2
        P = c.poses
        B = {}
        # the turn and tilt of the whole man
        if c.kind != STAND:
            if c.kind == COAST:
                keys = {"%.2f" % (i / 20): ["0", FP + f"{num(-g)} * v.hk_left + {num(t)}" if g else FP + str(num(t)), "0"]
                        for i, (g, t) in enumerate(zip(c.gain, c.turn))}
            else:
                rows = [(np.array([g * 400, t, 0]),) * 2 for g, t in zip(c.gain, c.turn)]
                keys = {}
                for i in keep(rows, .4):
                    g, t = c.gain[i], c.turn[i]
                    keys["%.2f" % (i / 20)] = ["0", FP + (f"{num(g)} * {OFF} + {num(t)}" if g else str(num(t))), "0"]
            for k in keys.values():
                k[0] = k[2] = 0
            B["root"] = {"rotation": keys if len(keys) > 1 else next(iter(keys.values()))}
            if c.kind == FACE and c.name.startswith("tow_") and c.name not in ("tow_end", "tow_land"):
                for k in (keys.values()):
                    k[0] = FP + TILT
                B["root"]["position"] = [FP + f"{CHEST:g} * math.sin({TILT}) * math.sin({OFF})",
                                         FP + f"{CHEST:g} * (1 - math.cos({TILT}))",
                                         FP + f"{CHEST:g} * math.sin({TILT}) * math.cos({OFF})"]
        if c.name in SEATED:
            B["root"]["position"] = [0, FP + str(num(-SINK)), 0]
        # hips: under the body only, so his own legs can keep walking
        hip = [place(p.hip - HIP) for p in P]
        if c.legs != GAME and max(np.abs(a).max() for a, _ in hip) > .02:
            B["waist"] = {"position": track(hip, .04, lambda v: add(v, legs))}
        yaw_own = lambda e: [*add(e[:1]), *own(e[1:2]), *add(e[2:])]
        B["body"] = {"rotation": track(flip(angles([p.b for p in P])), .3, yaw_own),
                     "position": track([place(p.b @ (NECK - HIP) + HIP - NECK) for p in P], .04, add)}
        head = own if c.kind != STAND else add               # turned away from where he looks: the clip has the head alone
        B["head"] = {"rotation": track(flip(angles([p.h for p in P])), .4, head)}
        B["rightArm"] = {"rotation": track(flip(angles([p.r for p in P])), .3, own)}
        B["leftArm"] = {"rotation": track(flip(angles([p.l for p in P])), .3, own)}
        if c.legs != GAME:
            for bone, r, at, rest in (("rightLeg", "rl", "rlp", RLEG), ("leftLeg", "ll", "llp", LLEG)):
                B[bone] = {"rotation": track(flip(angles([getattr(p, r) for p in P])), .4, lambda e: own(e, legs)),
                           "position": track([place(getattr(p, at) - rest) for p in P], .05, lambda v: add(v, legs))}
        if c.held:
            Rs, ps = [], []
            for p in P:
                R = p.a @ GRIP.T                             # in the arm's frame
                t = p.o - R @ GRIP_AT
                Rs.append(R)
                ps.append(place(R @ ITEM + t - ITEM))
            B["rightItem"] = {"rotation": track(flip(angles(Rs)), .3, own), "position": track(ps, .04, add)}
        elif c.name not in ("heave", "heave_hold"):          # only the end of the chain in his hand: it hangs, however he holds his arm
            Rs = [hang(p) for p in P]
            B["rightItem"] = {"rotation": track(flip(angles(Rs)), .5, own), "position": track([place(FIST - ITEM - R @ (FIST - ITEM)) for R in Rs], .06, add)}
        a = {"loop": True if c.plays == LOOP else "hold_on_last_frame", "animation_length": c.ticks / 20, "bones": B}
        if c.legs == GAIT:                                   # his real pace; the game's own legs: 38.17 degrees a step unit, a stride is 12 ticks
            a["anim_time_update"] = f"math.mod(q.modified_distance_moved * {38.17 / 360 * STRIDE[c.name] / 20:.5f}, {c.ticks / 20:g})"
        if c.kind == COAST:
            left = f"v.hk_left = {REST % num(-TURNED)};"
            a["timeline"] = {"0.0": left, "%.2f" % (COAST_TURN / 20 - .05): left}
        out["animation.hel_weapons.tp.hadal_" + c.name] = a
    f = HERE.parent / "clips" / "hadal_moves.bedrock.animation.json"
    f.write_text(json.dumps({"format_version": "1.8.0", "animations": out}, separators=(",", ":")), encoding="utf-8")
    return f.stat().st_size


STRIDE = {"walk": 12, "run": 10, "chain_walk": 12}
TURNED = 0.0                                                 # set in main: how far he turned with the anchor before coming to the front


# ---------------------------------------------------------------------------------------------------- 3. the server
def write_server(C):
    m = .9375 / 16
    lines = ["# made by tools/weapons/hadal_clips/build.py, do not edit",
             "# clip name ticks plays(0 once 1 loop 2 hold) turn legs free fade held",
             "# f: right fist per tick (blocks: right, up, ahead; before turning), t: turn per tick (gain own), a: the anchor (right up ahead, then where its crown points)"]
    for c in C.values():
        lines.append(f"clip hadal_{c.name} {c.ticks} {c.plays} {c.kind} {c.legs} {c.free} {c.fade:g} {int(c.held)}")
        lines.append("f " + " ".join("%.3f,%.3f,%.3f" % (f[0] * m, f[1] * m, -f[2] * m) for f in (p.fist() for p in c.poses)))
        if c.kind:
            lines.append("t " + " ".join(f"{num(g)},{num(t, 1)}" for g, t in zip(c.gain, c.turn)))
        if c.track is not None:
            rows = []
            for r in c.track:
                R = mat(r[:4])
                f = R @ np.array([0, -1., 0])
                rows.append("%.3f,%.3f,%.3f,%.3f,%.3f,%.3f" % (r[4] * m, r[5] * m, -r[6] * m, f[0], f[1], -f[2]))
            lines.append("a " + " ".join(rows))
    f = REPO / "HEL-Weapons/src/main/resources/hadal_clips.txt"
    f.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    return f.stat().st_size


if __name__ == "__main__":
    C = clips()
    z = np.load(HERE / "poses.npz")
    TURNED = float(z["swing_coast.turn"][COAST_TURN] - z["swing_coast.turn"][0] )
    print("mod", write_java(C), "bedrock", write_bedrock(C), "server", write_server(C))
