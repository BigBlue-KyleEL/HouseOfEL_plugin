"""Kyle's Hadal Knell in his own view (first person), every move: what his two hands and the anchor do in front of his eye.

    python tools/weapons/hadal_clips/build_first.py          writes hadal_first.bin into the mod, returns the clips for the packs

Source: first_ticks.json, the first-person half of Kyle's approved films (28 clips; his "Hadal Knell Animations V1").
One clip here for every clip of build.py that he plays himself, under the same name and with the same ticks, so the mod
and the packs only have to look at the clip and the tick they already know. What the films do not show (the boat, the
vigil at the bell, the last turns of the swing...) is made here, in the same language.

Eye space, blocks: x right, y up, z towards him, drawn at a 70 degree view. The anchor is drawn about its middle.
"""
import json
import math
import struct
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
PX = 1 / 16
SMALL = .72                                                  # the films draw the anchor this much smaller in front of the eye
RING = 14 / 16 * .9 * SMALL                                  # its ring from its middle
HAND = np.array([.52, -.44, -.95]), np.array([-.56, -.56, -.85])          # with the chain
HOLD = np.array([.60, -.47, -1.08]), np.array([-.70, -.78, -.80])         # with the anchor, a move begins and ends here
NONE, OWN, WORLD = 0, 1, 2                                   # the anchor: not here / in his hand / where his body has it (it stands in the ground)
PI2 = 2 * math.pi


def unit(v):
    v = np.asarray(v, float)
    return v / (np.linalg.norm(v) + 1e-12)


def rx(d): c, s = math.cos(math.radians(d)), math.sin(math.radians(d)); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def ry(d): c, s = math.cos(math.radians(d)), math.sin(math.radians(d)); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def rz(d): c, s = math.cos(math.radians(d)), math.sin(math.radians(d)); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def quat(m):
    """x y z w"""
    w = math.sqrt(max(0, 1 + m[0, 0] + m[1, 1] + m[2, 2])) / 2
    x = math.copysign(math.sqrt(max(0, 1 + m[0, 0] - m[1, 1] - m[2, 2])) / 2, m[2, 1] - m[1, 2])
    y = math.copysign(math.sqrt(max(0, 1 - m[0, 0] + m[1, 1] - m[2, 2])) / 2, m[0, 2] - m[2, 0])
    z = math.copysign(math.sqrt(max(0, 1 - m[0, 0] - m[1, 1] + m[2, 2])) / 2, m[1, 0] - m[0, 1])
    q = np.array([x, y, z, w])
    return q / np.linalg.norm(q)


def matrix(q):
    x, y, z, w = np.asarray(q, float) / np.linalg.norm(q)
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def slerp(a, b, k):
    d = float(a @ b)
    if d < 0:
        b, d = -b, -d
    if d > .9995:
        q = a + (b - a) * k
    else:
        o = math.acos(d)
        q = (a * math.sin((1 - k) * o) + b * math.sin(k * o)) / math.sin(o)
    return q / np.linalg.norm(q)


def arm(hand, side, shoulder):
    """The films' own rule (rig.arm3): the stiff arm points from the shoulder to the fist, rolled a little."""
    d, a = unit(np.asarray(hand) - shoulder), np.array([0, -1., 0])
    v, c = np.cross(a, d), float(a @ d)
    k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return (np.eye(3) + k + k @ k / (1 + c)) @ ry(12 if side == "r" else -12)


class F:
    """One tick."""

    def __init__(s, r, l, a=None, q=None, show=NONE, pitch=0., roll=0., rs=(.72, -.80, .12), ls=(-.76, -.92, .12)):
        s.r, s.l = np.array(r, float), np.array(l, float)
        s.show, s.pitch, s.roll = show, pitch, roll
        s.rs, s.ls = np.array(rs, float), np.array(ls, float)
        s.a = np.array(a, float) if a is not None else np.zeros(3)
        s.q = np.array(q, float) if q is not None else np.array([0, 0, 0, 1.])

    def copy(s, **kw):
        o = F(s.r, s.l, s.a, s.q, s.show, s.pitch, s.roll, s.rs, s.ls)
        for k, v in kw.items():
            setattr(o, k, v)
        return o

    def moved(s, r=(0, 0, 0), l=(0, 0, 0), turn=None, pitch=0., roll=0.):
        """Hands shifted; the anchor goes with the right one, turned about it by {@code turn}."""
        o = s.copy(r=s.r + r, l=s.l + l, pitch=s.pitch + pitch, roll=s.roll + roll)
        t = np.eye(3) if turn is None else turn
        o.a = o.r + t @ (s.a - s.r)
        o.q = quat(t @ matrix(s.q))
        return o

    def mix(s, o, k):
        m = lambda a, b: a + (b - a) * k
        return F(m(s.r, o.r), m(s.l, o.l), m(s.a, o.a), slerp(s.q, o.q, k), s.show if k < .5 else o.show, m(s.pitch, o.pitch), m(s.roll, o.roll),
                 m(s.rs, o.rs), m(s.ls, o.ls))

    def right(s): return quat(arm(s.r, "r", s.rs))
    def left(s): return quat(arm(s.l, "l", s.ls))


class Clip:
    def __init__(s, name, frames, loop=False):
        s.name, s.frames, s.loop, s.ticks = name, frames, loop, len(frames) - 1


def third():
    """How far his fists move from outside, per clip of build.py: blocks from their place in the clip's first tick."""
    import build
    out = {}
    for n, c in build.clips().items():
        w = [p.world() for p in c.poses]
        f = lambda k, x: np.array([(W[k][0] @ np.array([x, 13.2, 0.]) + W[k][1]) for W in w]) * .9375 * PX
        r, l = f("rightArm", 6), f("leftArm", -6)
        out[n] = r - r[0], l - l[0]
    return out


def clips():
    J = json.loads((HERE / "first_ticks.json").read_text())["clips"]

    def film(name, held, pitch=0., roll=1., carried=False):
        out = []
        for f in J[name]["frames"]:
            shown = held if not callable(held) else held(len(out))
            c = f["camera"]
            kw = dict(rs=(.62, -.62, .12), ls=(-.6, -.8, .25)) if carried else {}
            out.append(F(f["right_hand"], f["left_hand"], f["anchor_centre"], f["anchor_quat"], shown, c["pitch"] * pitch, c["roll"] * roll, **kw))
        return out

    C, body = {}, third()

    def add(name, frames, loop=False):
        C[name] = Clip(name, frames, loop)

    s = lambda i, n, k=1, o=0.: math.sin(PI2 * (k * i / n + o))
    rest = [F(HAND[0], HAND[1])]
    wait = lambda i, n, k=1: rest[0].moved((0, .01 * s(i, n, k), 0), (0, -.01 * s(i, n, k, .1), 0))

    # ---- carrying it. It stands beside him while he does (its weight on the ground); walking, it hangs from his fist and
    # every step jerks it; running, he leans away from it.
    stand = film("idle", OWN, carried=True)[0]
    add("ready", [stand.moved((0, .012 * s(i, 40), 0), (0, -.010 * s(i, 40), 0), rz(.5 * s(i, 40, 1, .2))) for i in range(41)], True)
    lean = stand.moved((.03, -.035, .05), (.02, .03, -.02), rz(-3.5) @ rx(2))
    add("idle", [lean.moved((.004 * s(i, 100, 1, .3), .016 * s(i, 50), 0), (0, -.014 * s(i, 50), 0), rz(.9 * s(i, 100, 1, .15))) for i in range(201)], True)
    up = lambda f: f.moved((-.02, .045, -.02), (0, 0, 0), rz(-7) @ rx(-9))     # a little higher than in the film: there the bell showed, here it would be all arm
    walk = up(film("walk", OWN, carried=True)[0])
    run = up(film("run", OWN, carried=True)[0])

    def step(base, i, n, side, drop, sway):
        """Two footfalls in n ticks: the fist drops at each, the anchor swings after it a little late."""
        u = i / n
        fall = abs(math.sin(PI2 * (u + .04))) ** .6                                    # quick down, slow up, twice a round
        return base.moved((side * s(i, n), drop * (fall - .72), .02 * s(i, n, 2, .1)),
                          (.3 * side * s(i, n), .05 * s(i, n), -.11 * s(i, n)),
                          rz(sway * s(i, n, 1, -.12)) @ rx(sway * .7 * s(i, n, 2, -.2)), 0, .25 * sway / 3 * s(i, n))
    add("walk", [step(walk, i % 12, 12, .032, .05, 3.2) for i in range(97)], True)
    add("run", [step(run, i % 10, 10, .05, .085, 5) for i in range(41)], True)
    tip = []
    for i in range(21):                                      # off its crown into the first step: a tug, it comes, it hangs
        k = min(1, i / 9)
        k = k * k * (3 - 2 * k)
        tug = math.exp(-((i - 3) / 2.2) ** 2)
        tip.append(stand.mix(walk, k).moved((0, .05 * tug - .05 * math.exp(-((i - 10) / 2.) ** 2), 0), (0, .03 * tug, 0), rz(4 * tug), 0, .8 * tug))
    add("tip", tip)

    # ---- only the chain
    add("chain_idle", [wait(i, 160, 3) for i in range(161)], True)
    add("chain_walk", [rest[0].moved((.018 * s(i % 12, 12), -.028 * (abs(s(i % 12, 12)) - .6), .035 * s(i % 12, 12)),
                                     (.018 * s(i % 12, 12), -.028 * (abs(s(i % 12, 12, 1, .06)) - .6), -.035 * s(i % 12, 12))) for i in range(49)], True)

    # ---- throwing. He aims while he heaves: his view stays where he looks, it only rolls.
    heave = film("heave", OWN)
    add("heave", heave)
    top = heave[-1]
    add("heave_hold", [top.moved((.004 * s(i, 15, 2), .011 * s(i, 15, 3), 0), (0, .011 * s(i, 15, 2, .3), 0), rz(.6 * s(i, 15, 2, .2)), 0, .3 * s(i, 15, 2)) for i in range(16)], True)

    def thrown(name, n):
        f = film(name, NONE, 1)
        last = f[-1].copy(pitch=0., roll=0.)
        return [f[min(i, len(f) - 1)] if i < len(f) else last.mix(wait(0, 160), min(1, (i - len(f) + 1) / 6)) for i in range(n + 1)]
    add("throw_light", thrown("throw_light", 18))
    add("throw_medium", thrown("throw_medium", 23))
    add("throw_far", thrown("throw_far", 38))
    skip = thrown("throw_light", 14)                         # flat over the water: the arm comes round instead of over
    add("throw_skip", [f.moved((-.42 * math.exp(-((i - 3.5) / 3.) ** 2), -.22 * math.exp(-((i - 3) / 3.) ** 2), 0), (0, 0, 0), None, -.5 * math.exp(-((i - 2) / 2.) ** 2), 1.4 * math.exp(-((i - 3) / 3.) ** 2))
                       for i, f in enumerate(skip)])
    add("catch", film("catch", OWN, 1)[:27])

    # ---- the pull
    strain = film("strain", NONE, 1)
    add("strain", strain)
    add("strain_walk", strain[4:27] + [strain[26].mix(strain[4], k) for k in (.35, .75, 1)], True)
    short = [strain[i].copy() for i in [*range(27), *range(28, 41)]] + [strain[i].copy() for i in range(94, 101)]
    for i, k in ((40, .3), (41, .65)):
        short[i] = strain[40].mix(short[i], k)
    add("strain_short", short)
    add("tear_loose", film("tear_loose", NONE, 1))

    # ---- hauling himself to it
    haul = film("haul", NONE, 0, .6)
    add("haul_start", haul[:14])
    fly = haul[14:25]
    fly = (fly + [fly[-1]] * 11)[:11]
    add("haul_fly", fly + [fly[-1]])
    add("perch_land", [f.copy(pitch=f.pitch * .6, roll=f.roll * .7) for f in film("perch_land", NONE, 1)][:31])
    add("perch_idle", [wait(i, 57) for i in range(58)], True)

    # ---- the bash
    add("heavy_bash", film("heavy_bash", OWN, 1))
    add("heavy_bash_walk", film("heavy_bash", OWN, 1))

    # ---- round he goes. In the films his fists follow the chain round him: high in front, low and out of sight behind.
    swing, spin = film("swing", NONE), film("spin_up", NONE)
    add("swing", swing)
    import build
    deg = build.round_and_round()

    def follow(th, roll):
        c, z = math.cos(math.radians(th)), math.sin(math.radians(th))
        ease = lambda x: (lambda k: k * k * (3 - 2 * k))(min(1, max(0, x)))
        return F((.44 * c + .26, -.50 - .24 * ease(z) + .05 * math.sin(2 * math.radians(th)), -.92 + .16 * z),
                 (.44 * c - .24, -.58 - .24 * ease(z), -.90 + .16 * z), roll=roll * c)
    # the film's own last lap, then on at the plugin's speed: find the angle the film was at
    at = min(range(360), key=lambda d: np.abs(follow(d, 0).r - spin[34].r).sum() + np.abs(follow(d, 0).l - spin[34].l).sum())
    way = 1 if np.abs(follow(at + 25, 0).r - spin[35].r).sum() < np.abs(follow(at - 25, 0).r - spin[35].r).sum() else -1
    n = body["spin_up"][0].shape[0]
    more = spin[:35] + [follow(at + way * (deg[26 + i] - deg[26 + 34]), 2.0) for i in range(35, n)]
    add("spin_up", more)
    n = body["swing_coast"][0].shape[0]
    add("swing_coast", [swing[-1].copy(pitch=0.).mix(wait(i, 160), min(1, i / 14)).moved((.10 * math.exp(-i / 16) * s(i, 26, 1, -.02) * min(1, i / 5), 0, 0), (.10 * math.exp(-i / 16) * s(i, 26, 1, -.02) * min(1, i / 5), 0, 0),
                                                                                       None, 0, 1.6 * math.exp(-i / 14) * s(i, 26)) for i in range(n)])
    great = film("great_throw", NONE, 0)
    for i, f in enumerate(great):                            # he lets go at tick 0 and it is gone: the view follows it with a nod
        f.pitch = 1.6 * math.exp(-((i - 2) / 2.) ** 2)
    add("great_throw", great)

    # ---- behind it through the air: both fists on the chain ahead of him. His view is his own, it only rocks.
    tow = [f.copy(pitch=0., roll=f.roll * .8) for f in film("tow", NONE)]
    add("tow_tumble", tow[:18])
    pull = tow[17].copy(roll=0.)
    drag = lambda n, k, amp, roll: [pull.moved((amp * s(i, n, k), .8 * amp * s(i, n, k, .2), amp * s(i, n, k, .45)), (amp * s(i, n, k, .1), .8 * amp * s(i, n, k, .35), amp * s(i, n, k, .6)), None, 0, roll * s(i, n, k)) for i in range(n + 1)]
    add("tow_ski", drag(13, 1, .022, .7), True)
    add("tow_fly", drag(30, 1, .020, .8), True)
    off = [f.copy(pitch=0., roll=f.roll * .8) for f in film("tow_liftoff", NONE)]
    add("tow_liftoff", off)
    crest = [f.copy(pitch=0., roll=f.roll * .8) for f in film("tow_crest", NONE)]
    add("tow_crest", crest)
    pull = crest[-1].copy(roll=0.)
    add("tow_dive", drag(13, 1, .026, 1.), True)
    add("tow_brace", [f.copy(pitch=0., roll=f.roll * .6) for f in film("tow_brace", NONE)])
    knock = lambda i, a: a * (math.exp(-((i - 1.5) / 1.6) ** 2) - .35 * math.exp(-((i - 7) / 3.) ** 2))
    land = [f.copy(pitch=knock(i, -5.5), roll=f.roll * .7) for i, f in enumerate(film("tow_land", NONE))]
    n = body["tow_land"][0].shape[0]
    add("tow_land", [land[min(i, len(land) - 1)].mix(wait(i, 160, 3), min(1, max(0, i - 30) / 10)) for i in range(n)])
    end = [f.copy(pitch=knock(i, -3.5), roll=0.) for i, f in enumerate(film("tow_end", NONE))]
    n = body["tow_end"][0].shape[0]
    add("tow_end", [end[min(i, len(end) - 1)].mix(wait(i, 160, 3), min(1, max(0, i - 24) / 8)) for i in range(n)])

    # ---- the bell: planted, then he stands with the chain and it tolls; at the end he hauls it out
    plant = film("bell_plant", lambda i: OWN if i == 0 else NONE, 1)
    n = body["bell_plant"][0].shape[0]
    plant += [plant[-1]] * (n - len(plant))
    add("bell_plant", plant[:n])
    vigil = plant[-1].copy(pitch=0., roll=0.)
    n = body["bell_vigil"][0].shape[0]
    toll = lambda i: math.exp(-max(0, i - 20) / 5) * (i >= 20)                                 # it tolls in the middle of the loop
    add("bell_vigil", [vigil.moved((0, .008 * s(i, n - 1) - .02 * toll(i) * s(i, 4), 0), (0, .008 * s(i, n - 1, 1, .1) - .02 * toll(i) * s(i, 4, 1, .2), 0), None, 0, .35 * toll(i) * s(i, 5)) for i in range(n)], True)

    def after(name, k, roll=0.):
        """The hands move as they do from outside, a little of it, off the chain's rest."""
        r, l = body[name]
        lim = lambda v: np.array([np.clip(v[0] * k, -.22, .22), np.clip(v[1] * k, -.18, .34), np.clip(v[2] * k, -.28, .22)])
        n = len(r)
        m = [vigil.mix(rest[0], min(1, i / 12)).moved(lim(r[i]), lim(l[i]), None, 0, roll * (r[i][1] - l[i][1])) for i in range(n)]
        z = m[-1]
        return [f.moved(-(z.r - rest[0].r) * i / (n - 1), -(z.l - rest[0].l) * i / (n - 1)) for i, f in enumerate(m)]
    add("bell_end", after("bell_end", .6))
    call = film("bell_call", NONE, 1)
    n = body["bell_call"][0].shape[0]
    add("bell_call", [call[min(i, len(call) - 1)] for i in range(n)])

    # ---- the Maw: rammed into the ground, hauled on, torn out, struck
    op = film("maw_open", lambda i: OWN if i <= 5 else WORLD, 1)
    add("maw_open", op)
    add("maw_haul", film("maw_haul", WORLD, 1), True)
    slam = film("maw_slam", lambda i: OWN if i >= 7 else WORLD, 1)
    add("maw_slam", slam[:83])
    add("maw_rise", slam[82:105])

    # ---- the boat: the chain in both fists like reins, a flick of them to be off, hauling left and right as it goes
    rein = F((.36, -.42, -.86), (-.36, -.44, -.86))
    n = body["boat_jump"][0].shape[0]
    add("boat_jump", [rest[0].mix(rein, min(1, i / 6)).moved((0, .16 * math.sin(math.pi * i / (n - 1)), 0), (0, .18 * math.sin(math.pi * i / (n - 1)), 0)) for i in range(n)])
    n = body["boat_land"][0].shape[0]
    add("boat_land", [rein.moved((0, -.12 * math.exp(-((i - 2) / 2.2) ** 2) + .03 * math.exp(-((i - 8) / 3.) ** 2), 0), (0, -.13 * math.exp(-((i - 2) / 2.2) ** 2) + .03 * math.exp(-((i - 8) / 3.) ** 2), 0), None, knock(i, -2.6), .8 * math.exp(-i / 6) * s(i, 9)) for i in range(n)])
    n = body["boat_rest"][0].shape[0]
    add("boat_rest", [rein.moved((.006 * s(i, n - 1, 1), .014 * s(i, n - 1, 2), 0), (.006 * s(i, n - 1, 1), .014 * s(i, n - 1, 2, .08), 0)) for i in range(n)], True)
    n = body["boat_sail"][0].shape[0]
    pull_ = lambda x: math.sin(PI2 * x) - .25 * math.sin(2 * PI2 * x)                          # a long haul, a short reach
    add("boat_sail", [rein.moved((0, .02 + .03 * pull_(i / (n - 1) + .25), .11 * pull_(i / (n - 1))), (0, .02 + .03 * pull_(i / (n - 1) + .75), .11 * pull_(i / (n - 1) + .5)), None, 0, .35 * s(i, n - 1)) for i in range(n)], True)
    n = body["boat_back"][0].shape[0]
    add("boat_back", [rein.moved((0, .05 + .02 * s(i, n - 1, 2), .14 + .04 * s(i, n - 1, 2, .25)), (0, .05 + .02 * s(i, n - 1, 2, .1), .14 + .04 * s(i, n - 1, 2, .35))) for i in range(n)], True)

    # ---- the bolt: it runs through him, his free hand shakes; then he shrugs it off
    n = body["lightning"][0].shape[0]
    bolt = []
    for i in range(n):
        k = (i < 9) * 1. + (i >= 9) * math.exp(-(i - 8) / 5)
        f = lean.moved((.03 * math.sin(i * 9.) * k, .03 * math.sin(i * 8.) * k, 0), (.10 * k, (.95 + .07 * math.sin(i * 11.)) * k, -.1 * k), rz(2.5 * math.sin(i * 9.) * k), 3. * math.exp(-i / 4), 2.6 * math.sin(i * 9.) * k)
        shrug = math.exp(-((i - 38) / 3.) ** 2)
        bolt.append(f.moved((0, .06 * shrug, 0), (0, .05 * shrug, 0), rz(-3 * shrug), -1.6 * math.exp(-((i - 40) / 2.) ** 2)))
    bolt[-12:] = [f.mix(stand, (i + 1) / 12) for i, f in enumerate(bolt[-12:])]
    add("lightning", bolt)

    his = [k for k in body if not k.startswith("mate_")]
    assert set(C) == set(his), set(C) ^ set(his)
    for k in his:
        assert len(C[k].frames) == len(body[k][0]), (k, len(C[k].frames), len(body[k][0]))
        if C[k].loop:
            a, b = C[k].frames[0], C[k].frames[-1]
            assert np.abs(a.r - b.r).max() < .03 and np.abs(a.l - b.l).max() < .03, (k, a.r - b.r, a.l - b.l)
    return {k: C[k] for k in his}


def write(cs, path):
    out = bytearray(struct.pack(">IH", 0x484B4631, len(cs)))  # HKF1
    q = lambda v: struct.pack(">4h", *[int(round(x * 32767)) for x in v])
    p = lambda v: struct.pack(">3h", *[int(round(x * 8192)) for x in np.clip(v, -3.99, 3.99)])
    for c in cs.values():
        n = c.name.encode()
        out += struct.pack(">B", len(n)) + n + struct.pack(">HB", c.ticks, c.loop)
        for f in c.frames:
            a = f.a if f.show == OWN else f.r + [0, -.4, 0]
            out += p(f.r) + q(f.right()) + p(f.l) + q(f.left()) + struct.pack(">B", f.show) + p(a) + q(f.q) + struct.pack(">2f", f.pitch, f.roll)
    Path(path).write_bytes(out)
    return len(out)


def middle(cs):
    """Hands across the middle of the screen (Kyle's rule: nothing there)? Worst tick per clip."""
    bad = []
    for c in cs.values():
        for i, f in enumerate(c.frames):
            for w, h in (("right", f.r), ("left", f.l)):
                x, y = h[0] / -h[2] / math.tan(math.radians(35)), h[1] / -h[2] / math.tan(math.radians(35))
                if abs(x) < .25 and abs(y) < .3:
                    bad.append((c.name, i, w, round(x, 2), round(y, 2)))
    return bad


if __name__ == "__main__":
    cs = clips()
    root = HERE.parents[2]
    mod = root.parent / root.name.replace("Plugin-Source", "Plugin-Source-Fabric") / "fabric/src/client/resources/assets/houseofel/hadal_first.bin"
    print(len(cs), "clips,", write(cs, mod), "bytes ->", mod)
    print("hands in the middle of the screen:", middle(cs) or "never")
