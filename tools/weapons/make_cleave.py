"""Body animations made here by numbers instead of by hand (Kyle 2026-12-19):

  scythe   "create something from your own ... cleaves from left to right and vice versa, synced with the slash": a two-
           handed cleave. Forehand: wound up over her right, cut flat right -> left, carried on her left. Backhand: from
           that carry, cut left -> right, back into the ready hold. So a combo is one flowing figure, nothing snaps back.
  staff    Narashi's staff held across the body with both hands (staff_idle), thrust forward while she shoots
           (staff_point).

Each key says where the weapon points and where it is gripped; both arms are then solved so the fists really sit on the
shaft (solve()). The same poses go to Bedrock (clips on the player, like Kyle's Blockbench ones, through the spike's
bb_swing_tp.bake) and to Java (the client mod's player animations, through the spike's pal_tp_clips). Space = tp_pose's:
player faces -z, right hand +x, pixels.

  python tools/weapons/make_cleave.py                       -> build/weapons-packs/cleave-preview.png + a check table
  python tools/weapons/make_cleave.py <player_animations/scythe.json of the client mod>   -> also writes the Java clips
"""
from __future__ import annotations

import json
import math
import sys
from functools import lru_cache
from pathlib import Path

import numpy as np

TOOLS = Path(__file__).resolve().parents[3] / "spikes" / "weapon-visuals" / "tools"
if str(TOOLS) not in sys.path:
    sys.path.append(str(TOOLS))
import bb_swing_tp as bb      # noqa: E402
import body_swing as bs       # noqa: E402
import tp_pose as tp          # noqa: E402

FIST = np.array([6.0, 15.0, 1.0])                        # rightItem's pivot: where an item is held
ARM = 10.0                                               # shoulder to fist
SH = {"rightArm": np.array([5.0, 22.0, 0.0]), "leftArm": np.array([-5.0, 22.0, 0.0])}
A = np.array([0.093, 0.9957, 0.0])                       # the scythe's shaft, butt to head, at rest
BLADE = np.array([-0.9957, 0.093, 0.0])                  # and the side its blade is on
GRIP = np.array([6.6, 17.5, 1.0])                        # middle of the two hands on the shaft


@lru_cache(maxsize=None)
def rig():
    return tp.load(bb.BBMODEL)[1]


def frame(u, w):
    e1 = u / np.linalg.norm(u)
    e2 = w - np.dot(w, e1) * e1
    e2 /= np.linalg.norm(e2)
    return np.column_stack([e1, e2, np.cross(e1, e2)])


def turn(k, deg):
    k, a = k / np.linalg.norm(k), math.radians(deg)
    K = np.array([[0, -k[2], k[1]], [k[2], 0, -k[0]], [-k[1], k[0], 0]])
    return np.eye(3) + math.sin(a) * K + (1 - math.cos(a)) * K @ K


def aim(phi, elev):
    """Where the shaft points: phi 0 = ahead, + = to her right; elev + = up."""
    p, e = math.radians(phi), math.radians(elev)
    return np.array([math.sin(p) * math.cos(e), math.sin(e), -math.cos(p) * math.cos(e)])


def weapon(phi, elev, roll):
    """The scythe's turn: roll 0 = flat, blade edge to her left (it leads a right -> left cut); 180 = to her right."""
    d, p = aim(phi, elev), math.radians(phi)
    b = turn(d, roll) @ np.array([-math.cos(p), 0, -math.sin(p)])
    return frame(d, b) @ frame(A, BLADE).T


def angles(R):
    """weapon() backwards."""
    d, b = R @ A, R @ BLADE
    phi, elev = math.degrees(math.atan2(d[0], -d[2])), math.degrees(math.asin(np.clip(d[1], -1, 1)))
    p = math.radians(phi)
    f = frame(d, np.array([-math.cos(p), 0, -math.sin(p)]))
    q = f.T @ b
    return phi, elev, math.degrees(math.atan2(q[2], q[1]))


def solve(c0, d, body, hands, clear=True, start=None):
    """Grip centre near c0 such that both fists reach the shaft (world space). hands = where left / right hold it."""
    Rb = bs.M((0, body, 0))
    neck = np.array([0, 24.0, 0])
    sh = {n: Rb @ (p - neck) + neck for n, p in SH.items()}

    def res(c):
        out = [np.linalg.norm(sh["leftArm"] - (c + hands[0] * d)) - ARM, np.linalg.norm(sh["rightArm"] - (c + hands[1] * d)) - ARM]
        out += list(0.12 * (c - c0))
        for s in np.linspace(-11, 12, 12) if clear else ():   # the shaft stays off her body
            q = c + s * d
            if 11 < q[1] < 25:
                out.append(1.5 * max(0, 5.2 - math.hypot(q[0] * 0.8, q[2])))
        return np.array(out + [0] * (16 - len(out)))[:17]
    c = np.array(c0 if start is None else start, float)
    lam = 1e-2
    for _ in range(80):
        r = res(c)
        J = np.column_stack([(res(c + h) - r) / 1e-3 for h in np.eye(3) * 1e-3])
        step = np.linalg.solve(J.T @ J + lam * np.eye(3), -J.T @ r)
        if np.linalg.norm(res(c + step)) < np.linalg.norm(r):
            c, lam = c + step, lam * 0.5
        else:
            lam *= 4
    return c, sh, Rb


def arm(shoulder, fist, Rb, side):
    """(rotation in the body's frame, shift) that puts the fist there; what the arm can't reach, the shoulder gives."""
    v = fist - shoulder
    reach = np.linalg.norm(v)
    d = Rb.T @ (v / reach)
    down = np.array([0, -1.0, 0])
    axis = np.cross(down, d)
    R = turn(axis, math.degrees(math.atan2(np.linalg.norm(axis), np.dot(down, d)))) if np.linalg.norm(axis) > 1e-6 else np.eye(3)
    give = np.clip(reach - ARM, -2.5, 2.5)
    return bs.dec(R), d * give


def pchip(ts, vs, t):
    """Monotone cubic through the keys: no overshoot, eased at every turning point."""
    ts, vs = np.array(ts, float), np.array(vs, float)
    h, s = np.diff(ts), np.diff(vs, axis=0) / np.diff(ts)[:, None]
    m = np.zeros_like(vs)
    for i in range(1, len(ts) - 1):
        a, b = s[i - 1], s[i]
        ok = a * b > 0
        w1, w2 = 2 * h[i] + h[i - 1], h[i] + 2 * h[i - 1]
        m[i][ok] = (w1 + w2) / (w1 / a[ok] + w2 / b[ok])
    if t <= ts[0]:
        return vs[0]
    if t >= ts[-1]:
        return vs[-1]
    i = int(np.searchsorted(ts, t, side="right") - 1)
    u = (t - ts[i]) / h[i]
    return ((1 + 2 * u) * (1 - u) ** 2 * vs[i] + u * (1 - u) ** 2 * h[i] * m[i] + u * u * (3 - 2 * u) * vs[i + 1] + u * u * (u - 1) * h[i] * m[i + 1])


@lru_cache(maxsize=None)
def ready():
    """Kyle's ready hold: everything starts and ends there. (phi, elev, roll, grip centre, channels)"""
    _, clips = bb.read()
    ch = {b: (bb._sample(c["rotation"], 0), bb._sample(c["position"], 0)) for b, c in clips["idle_ready"][1].items()}
    R, t = tp.world(rig(), ch)["scythe"]
    return (*angles(R), R @ GRIP + t, ch)


# phi, elev, roll, body (+ = turned left), grip centre x y z, how far the body leans in
def keys(side, slow, unwind=False):
    phi, elev, roll, c, _ = ready()
    idle = [phi, elev, roll if side == "right" or unwind else roll + 360, 0, *c, 0]
    if side == "right":
        k = [(0.00, idle), (0.20, [112, 20, 6, -38, 8, 19, -4, -3]), (0.26, [116, 21, 4, -42, 8, 19, -3, -3]),
             (0.33, [42, 9, 0, -16, 4, 17, -9, 3]), (0.37, [-12, 2, 0, 10, -1, 16, -10, 5]), (0.43, [-88, -5, 4, 38, -8, 16, -5, 3]),
             (0.52, [-108, -2, 40, 44, -8, 17, -3, 0]), (0.69, CARRY), (1.15, idle)]
    else:
        k = [(0.00, CARRY), (0.18, [-116, 4, 176, 46, -8, 17, -3, -3]), (0.25, [-118, 4, 180, 48, -8, 17, -2, -3]),
             (0.32, [-46, 2, 180, 18, -4, 16, -9, 3]), (0.36, [10, 6, 180, -8, 1, 17, -10, 5]), (0.42, [88, 15, 182, -36, 8, 18, -5, 3]),
             (0.52, [108, 20, 110 if unwind else 250, -30, 7, 19, -5, 0]), (0.69, idle)]
    if slow:                                             # a Java click: its slash comes at 0.5 s, the next swing at 1.5 s
        warp = [(0, 0), (0.26, 0.46), (0.43, 0.63), (0.52, 0.74), (0.69, 1.0 if side == "right" else 1.1)]
        f = lambda t: float(np.interp(t, *zip(*warp))) if t <= 0.69 else 1.5 + (t - 0.69)
        k = [(f(t), v) for t, v in k]
        if side == "right":
            k.insert(-1, (1.5, CARRY))
    return k


CARRY = [-96, 8, 150, 30, -7, 17, -4, 0]                 # after a forehand: low on her left, blade turning over for the backhand


def clip(side, slow=False, unwind=False, step=0.025, smooth=False):
    """-> (length, channels for bb.bake). unwind = the backhand rolls the blade back the way it came (Bedrock).
    smooth: the hands follow one unbroken path. (Without it the solver kept the shaft off her body and at mid-cut jumped
    from one side of it to the other: 15 px and 120 degrees of arm in one frame, Kyle 2026-12-19 "movement spikes". The
    Java clips he calls perfect are still made that way: client mod 0.4.0.)"""
    ks = keys(side, slow, unwind)
    length = ks[-1][0]
    _, _, _, _, idle = ready()
    ch = {b: {"rotation": [], "position": []} for b in ("body", "head", "rightArm", "leftArm", "scythe")}
    bones = rig()
    worst = 0
    clip.path = []
    last = None
    for t in np.arange(0, length + 1e-6, step):
        v = pchip([k[0] for k in ks], [k[1] for k in ks], t)
        phi, elev, roll, body, c0, lean = v[0], v[1], v[2], v[3], v[4:7], v[7]
        R = weapon(phi, elev, roll)
        d = R @ A
        c, sh, _ = solve(c0, d, body, (-5, 4.5), not smooth, last if smooth else None)
        last = c
        # close to the ready hold Kyle's own arms and grip take over
        near = [abs(t - kt) for kt, kv in ks if kv[:2] == [ready()[0], ready()[1]]]
        w = float(np.clip(1 - min(near) / 0.12, 0, 1)) if near else 0
        w = w * w * (3 - 2 * w)
        c = c * (1 - w) + np.array(c0) * w
        Rb = bs.M((-lean, body, 0))
        neck = np.array([0, 24.0, 0])
        sh = {n: Rb @ (p - neck) + neck for n, p in SH.items()}
        pose = {"body": ((-lean, body, 0), (0, 0, 0)), "head": (bs.dec(Rb.T), (0, 0, 0))}
        for n, s in (("leftArm", -5), ("rightArm", 4.5)):
            r, p = arm(sh[n], c + s * d, Rb, n)
            worst = max(worst, abs(np.linalg.norm(sh[n] - c - s * d) - ARM) * (w == 0))
            if w > 0:
                q = slerp(bs.M(r), bs.M(idle[n][0]), w)
                r, p = bs.dec(q), p * (1 - w) + np.array(idle[n][1]) * w
            pose[n] = (r, p)
        pose["scythe"] = place(Rb, R, c, GRIP)
        clip.path.append((float(t), R, np.array(c)))
        for b, (r, p) in pose.items():
            ch[b]["rotation"].append((float(t), np.array(r, float), "linear"))
            ch[b]["position"].append((float(t), np.array(p, float), "linear"))
    for c in ch.values():                                # no jumps between equal angles
        prev, out = None, []
        for t, r, m in c["rotation"]:
            prev = bb._unwrap(r, prev)
            out.append((t, prev, m))
        c["rotation"] = out
    clip.worst = worst
    return length, ch


def place(Rb, R, at, local):
    """The scythe bone's keys (in the turned body's frame) that put its point `local` at `at` with turn R."""
    neck, piv = np.array([0, 24.0, 0]), rig()["scythe"]["pivot"]
    Rl = Rb.T @ R
    inbody = Rb.T @ (at - neck) + neck
    return bs.dec(Rl), inbody - (Rl @ (local - piv) + piv)


def slerp(P, Q, w):
    D = P.T @ Q
    a = math.acos(np.clip((np.trace(D) - 1) / 2, -1, 1))
    if a < 1e-6:
        return P
    k = np.array([D[2, 1] - D[1, 2], D[0, 2] - D[2, 0], D[1, 0] - D[0, 1]])
    return P @ turn(k, math.degrees(a) * w)


# ------------------------------------------------------------------ Narashi's staff

STAFF_DOWN = 6.0                                         # px further down the staff than the plain hold (Kyle 2026-12-19, marked on a picture)


def staff(pose, rest_tilt):
    """One held pose: channels. rest_tilt = how far the staff leans ahead in a hanging hand with no animation."""
    if pose == "idle":                                   # across the body, head up at her left shoulder (picture 2)
        d, body, c0, hands = np.array([-0.60, 0.78, -0.18]), 0, np.array([0, 16.5, -7.5]), (5.5, -5.5)
    else:                                                # thrust at what she aims at (picture 1)
        d, body, c0, hands = np.array([-0.10, 0.10, -1.0]), 24, np.array([4, 21, -12]), (5.5, 0)
    d = d / np.linalg.norm(d)
    ch = {}
    if pose == "idle":
        c, sh, Rb = solve(c0, d, body, hands)
        fists = {"leftArm": c + hands[0] * d, "rightArm": c + hands[1] * d}
    else:
        Rb = bs.M((0, body, 0))
        neck = np.array([0, 24.0, 0])
        sh = {n: Rb @ (p - neck) + neck for n, p in SH.items()}
        fists = {"rightArm": sh["rightArm"] + ARM * np.array([-0.12, -0.02, -0.99]),
                 "leftArm": sh["leftArm"] + ARM * np.array([-0.62, -0.72, 0.30])}   # the free hand out for balance
    staff.worst = max(abs(np.linalg.norm(sh[n] - f) - ARM) for n, f in fists.items())
    one = lambda r, p: {"rotation": [(0.0, np.array(r, float), "linear")], "position": [(0.0, np.array(p, float), "linear")]}
    ch["body"] = one((0, body, 0), (0, 0, 0))
    ch["head"] = one((0, -body, 0), (0, 0, 0))
    for n, f in fists.items():
        ch[n] = one(*arm(sh[n], f, Rb, n))
    up, side = np.array([0, 1.0, 0]), np.array([1.0, 0, 0])
    W = frame(d, side - np.dot(side, d) * d) @ frame(up, side).T
    rest = bs.M((-rest_tilt, 0, 0))
    ch["scythe"] = one(*place(Rb, W @ rest.T, fists["rightArm"], FIST - STAFF_DOWN * rest @ up))
    return 0.0, ch


STAFF_TILT = {"bedrock": 15, "java": -10}                # make_staff3d: BEDROCK tilt; DISPLAY 100 degrees = 10 back

# ------------------------------------------------------------------ Bedrock


def near(e, ref):
    """The same turn written as close to ref as possible."""
    return bb._unwrap(np.array(e, float), np.array(ref, float))


def off(a, b):
    return math.degrees(math.acos(np.clip((np.trace(bs.M(a).T @ bs.M(b)) - 1) / 2, -1, 1)))


def steady(times, rots, start, end):
    """
    Keys Bedrock can't go wrong between (Kyle 2026-12-19: "movement spikes ... glitchy"). Bedrock blends the three angles
    on their own, so (1) near the pole two neighbouring keys gave a turn up to 36 degrees off: keys that a straight
    blend doesn't need are dropped, all others stay; (2) a clip that ended a full turn away from where the next one starts
    spun the weapon round while blending: every clip starts and ends written like its neighbours (start / end), and the
    two halves meet in one key with a "pre" and a "post" (same pose, no frames in between).
    -> [(t, pre or None, post)]
    """
    n, mid = len(times), len(times) // 2
    a, b = [None] * n, [None] * n
    prev = start
    for i in range(n):
        a[i] = prev = near(rots[i], prev)
    prev = end
    for i in range(n - 1, -1, -1):
        b[i] = prev = near(rots[i], prev)
    same = np.abs(a[mid] - b[mid]).max() < 1e-6
    val = a if same else a[:mid] + b[mid:]
    keep, i = [0], 0
    while i < n - 1:                                     # the longest straight blend that stays within a degree
        j = i + 1
        while j + 1 < n and not (not same and i < mid < j + 1):
            at = lambda k: val[i] + ((a[mid] if not same and j + 1 == mid else val[j + 1]) - val[i]) * (times[k] - times[i]) / (times[j + 1] - times[i])
            if max(off(at(k), val[k]) for k in range(i + 1, j + 1)) > 1.0:
                break
            j += 1
        keep.append(j)
        i = j
    return [(times[k], a[mid] if k == mid and not same else None, val[k]) for k in keep]


@lru_cache(maxsize=None)
def hold_angles(name):
    """Kyle's two held poses in Bedrock angles: {bone: angles}; everything else is written to fit these."""
    _, clips = bb.read()
    return {b: np.array(c["rotation"][0][1], float) for b, c in bb.bake(rig(), *clips[name]).items()}


def alone(v):
    """Angles that replace what the game itself does with that bone ("- this", as vanilla's own bow and shield holds do)."""
    return [f"v.is_first_person ? 0 : ({round(float(x), 3)} - this)" for x in v]


def to_animation(baked, starts, ends, tweak=None, own=True):
    """bb.bake output -> Bedrock bones. own: the arms and the weapon are ours alone. Bedrock ADDS a clip to its own
    animations, and its attack (animation.player.attack.rotations) throws the right arm 30 degrees aside in the very
    frame she clicks and 60 the other way after it; "holding an item" adds 18 more. That was the jank left on Bedrock
    (Kyle 2026-12-19); Java's player animations replace instead of adding."""
    bones = {}
    for bone, chans in baked.items():
        ts = [k[0] for k in chans["rotation"]]
        rots = [np.array(k[1], float) for k in chans["rotation"]]
        zero = np.zeros(3)
        ks = steady(ts, rots, starts.get(bone, zero), ends.get(bone, zero))
        e = {}
        expr = lambda v: [bb._expr(x) for x in v]
        ours = own and bone in ("rightArm", "leftArm", "rightItem")
        # of the body only its turn: leaning forward stays the game's (sneaking)
        turned = alone if ours else (lambda v: [bb._expr(v[0]), alone(v)[1], bb._expr(v[2])]) if own and bone == "body" else expr
        if ours or any(np.abs(v).max() > 1e-3 for _, _, v in ks):
            e["rotation"] = turned(ks[0][2]) if len(ts) == 1 else {
                f"{q:.4f}": turned(v) if p is None else {"pre": turned(p), "post": turned(v)} for q, p, v in ks}
        pos = [np.array(k[1], float) for k in chans["position"]]
        if any(np.abs(v).max() > 1e-3 for v in pos):
            # the weapon's place belongs to its turn: the same keys, and some between
            e["position"] = expr(pos[0]) if len(ts) == 1 else {f"{q:.4f}": expr(v) for q, v in zip(ts, pos)}
        if tweak:
            tweak(bone, e)
        if e:
            bones[bone] = e
    return bones


def bedrock_clips() -> dict:
    """{animation id: animation} for hel_weapons_tp: our cleaves and staff holds, and Kyle's other clips written steady."""
    out = {}
    idle, relaxed = hold_angles("idle_ready"), hold_angles("idle_relaxed")
    step, bb.STEP = bb.STEP, 0.0125
    # (on a fine clock: between two of these the arms move at most a few degrees)
    try:
        right, left = clip("right", step=0.0125, smooth=True), clip("left", unwind=True, step=0.0125, smooth=True)
        baked = {"swing": (right[0], bb.bake(rig(), *right)), "swing_left": (left[0], bb.bake(rig(), *left))}
        at = min(range(len(baked["swing"][1]["rightItem"]["rotation"])), key=lambda i: abs(baked["swing"][1]["rightItem"]["rotation"][i][0] - 0.69))
        carry = {b: near(c["rotation"][at][1], idle.get(b, np.zeros(3))) for b, c in baked["swing"][1].items()}
        _, clips = bb.read()
        for name in ("unsheathe", "sheathe"):
            baked[name] = (clips[name][0], bb.bake(rig(), *clips[name]))
        ends = {"swing": (idle, idle), "swing_left": (carry, idle), "unsheathe": (relaxed, idle), "sheathe": (idle, relaxed)}
        for name, (length, data) in baked.items():
            bones = to_animation(data, *ends[name])
            out[f"animation.hel_weapons.tp.{name}"] = {"loop": "hold_on_last_frame", "animation_length": length, "bones": bones}
        # the forehand's carry must be written like the backhand's start: cut there too
        for name in ("idle_ready", "idle_relaxed"):
            out[f"animation.hel_weapons.tp.{name}"] = {"loop": True, "bones": to_animation(bb.bake(rig(), *clips[name]), hold_angles(name), hold_angles(name), own=name == "idle_ready")}

        def look(bone, e):                               # she points where she looks
            if bone == "rightArm" and "rotation" in e:
                e["rotation"][0] = e["rotation"][0].replace(" - this", " + 0.9 * q.target_x_rotation - this")
        first = None
        for name in ("idle", "point"):
            data = bb.bake(rig(), *staff(name, STAFF_TILT["bedrock"]))
            ref = first or {}
            got = {b: near(c["rotation"][0][1], ref.get(b, np.zeros(3))) for b, c in data.items()}
            first = first or got
            out[f"animation.hel_weapons.tp.staff_{name}"] = {"loop": True, "bones": to_animation(data, got, got, look if name == "point" else None)}
    finally:
        bb.STEP = step
    return out


def check_clips(anims: dict) -> list[str]:
    """What a player would see between the keys: the worst turn of a bone in one 60th of a second, and the joins."""
    val = lambda x: float(x) if not isinstance(x, str) else float(x.split(": ")[1].strip("()").split(" ")[0])

    def read(n, b):
        q = anims[f"animation.hel_weapons.tp.{n}"]["bones"].get(b, {}).get("rotation", [0, 0, 0])
        if isinstance(q, list):
            return [(0.0, np.array([val(x) for x in q]), np.array([val(x) for x in q]))]
        return [(float(k), np.array([val(x) for x in (v["pre"] if isinstance(v, dict) else v)]),
                 np.array([val(x) for x in (v["post"] if isinstance(v, dict) else v)])) for k, v in q.items()]

    def at(ks, t):
        if t <= ks[0][0]:
            return ks[0][2]
        for (t0, _, p), (t1, q, _) in zip(ks, ks[1:]):
            if t < t1:
                return p + (q - p) * (t - t0) / (t1 - t0)
        return ks[-1][2]
    lines = []
    for b in ("rightItem", "rightArm", "leftArm"):
        for n, length in (("swing", 1.15), ("swing_left", 0.69), ("unsheathe", 0.81), ("sheathe", 0.81)):
            ks = read(n, b)
            frames = [at(ks, t) for t in np.arange(0, length, 1 / 60)]
            lines.append(f"{b} {n}: {len(ks)} keys, fastest {max(off(p, q) for p, q in zip(frames, frames[1:])):.0f} deg a frame")
        for x, tx, y in (("idle_ready", 0, "swing"), ("swing", 0.69, "swing_left"), ("swing", 1.15, "idle_ready"), ("swing_left", 0.69, "idle_ready"),
                         ("unsheathe", 0.9, "idle_ready"), ("idle_ready", 0, "sheathe"), ("sheathe", 0.9, "idle_relaxed"), ("idle_relaxed", 0, "unsheathe")):
            gap = np.abs(at(read(x, b), tx) - read(y, b)[0][2]).max()
            if gap > 3:
                lines.append(f"JOIN {b} {x} -> {y}: angles {gap:.0f} apart")
    return lines


# ---- first person (Bedrock): bone scythe_fp, pivot 0 24 0; x right, y up, z into the screen
FP_SHAFT, FP_BLADE = np.array([5.6, 25.8, -1.9]), np.array([-10.6, -5.6, 16.7])
FP_PIVOT, FP_REST = np.array([0, 24.0, 0]), np.array([4.0, 0, 6.0])
FP_HOLD = np.array([13.2, -0.8, 17.0]) + 0.37 * FP_SHAFT * 1.0   # the same spot of the shaft as GRIP


def fp_turn(phi, elev, roll):
    """weapon(), for the first-person model and its axes (z into the screen)."""
    p, e = math.radians(phi), math.radians(elev)
    d = np.array([math.sin(p) * math.cos(e), math.sin(e), math.cos(p) * math.cos(e)])
    b = turn(d, -roll) @ np.array([-math.cos(p), 0, math.sin(p)])
    return frame(d, b) @ frame(FP_SHAFT, FP_BLADE).T


def seen(R, c):
    """Her own view of the cleave (Kyle 2026-12-19: "just flies away from side to side. Not swinging ... make what's
    appearing on Java display on Bedrock"): the third-person cleave's own angles at every moment, turning round her hands
    low in front of her, with the shaft raised so the blade sweeps through her view. (From exactly her eyes the shaft
    fills the screen.)"""
    phi, elev, roll = angles(R)
    return fp_turn(phi * 0.72, elev + 24, roll), np.array([5 + 0.45 * c[0], 8.5 + 0.2 * (c[1] - 17), 17.0])


def fp_clip(which):
    """scythe_fp over 0..1: 'right' / 'left' (0.69 s), 'recover' (0.46 s, from the carry back to rest)."""
    clip("left" if which == "left" else "right", unwind=True, step=0.0115, smooth=True)
    path = clip.path
    rest = (np.eye(3), FP_HOLD + FP_REST)
    if which == "recover":
        path = [(t - 0.69, R, c) for t, R, c in path if t >= 0.69 - 1e-6]
        length = 0.46
    else:
        path = [(t, R, c) for t, R, c in path if t <= 0.69 + 1e-6]
        length = 0.69
    ease = lambda u: (lambda q: q * q * (3 - 2 * q))(float(np.clip(u, 0, 1)))
    ts, rots, grips = [], [], []
    for t, R, c in path:
        Rf, g = seen(R, c)
        # out of and back into the approved first-person rest
        w = 1 - ease(t / 0.2) if which == "right" else ease((t - 0.46) / 0.23) if which == "left" else ease((t - 0.08) / 0.38)
        ts.append(t)
        rots.append(slerp(Rf, rest[0], w))
        grips.append(g * (1 - w) + rest[1] * w)
    zero = np.zeros(3)
    carry = near(bs.dec(seen(*[(R, c) for t, R, c in clip_path("right") if abs(t - 0.69) < 0.006][0])[0]), zero)
    ks = steady(ts, [bs.dec(R) for R in rots], zero if which == "right" else carry, carry if which == "right" else zero)
    num = lambda v: [round(float(q), 3) for q in v]
    rot = {f"{t / length:.4f}": num(v) if p is None else {"pre": num(p), "post": num(v)} for t, p, v in ks}
    pos = {f"{t / length:.4f}": num(g - (R @ (FP_HOLD - FP_PIVOT) + FP_PIVOT)) for t, R, g in zip(ts, rots, grips)}
    return {"loop": True, "animation_length": 1.0, "bones": {"scythe_fp": {"rotation": rot, "position": pos}},
            "anim_time_update": {"right": "v.hel_p1", "left": "v.hel_p2", "recover": "v.hel_p3"}[which]}


@lru_cache(maxsize=None)
def clip_path(side):
    clip(side, unwind=True, step=0.0115, smooth=True)
    return clip.path


FP_INIT = "v.hel_st = 0; v.hel_q = 0; v.hel_t0 = 0; v.hel_pat = 0; v.hel_p1 = 0; v.hel_p2 = 0; v.hel_p3 = 1; v.hel_last = 2; v.hel_end = 0; v.hel_el = 0;"
# state 0 rest, 1 forehand, 2 backhand, 3 recovering from the carry. A backhand starts from wherever the recovery is
# (hel_p3 stays), and the server's combo falls back to the forehand 1.5 s after a swing ended: so here
FP_SCRIPT = "".join([
    "v.hel_now = c.owning_entity->q.life_time;",
    "v.hel_at = c.owning_entity->v.attack_time;",
    "v.hel_click = (v.hel_at > 0) && ((v.hel_pat <= 0) || (v.hel_at < v.hel_pat - 0.05));",
    "v.hel_pat = v.hel_at;",
    "v.hel_el = v.hel_now - v.hel_t0;",
    "((v.hel_st == 1 || v.hel_st == 2) && v.hel_click && v.hel_el < 0.69) ? { v.hel_q = 1; v.hel_click = 0; };",
    "(v.hel_st == 1 && v.hel_el >= 0.69) ? { v.hel_last = 1; v.hel_end = v.hel_now; v.hel_p3 = 0; v.hel_st = v.hel_q ? 2 : 3; v.hel_q = 0; v.hel_t0 = v.hel_now; v.hel_el = 0; };",
    "(v.hel_st == 2 && v.hel_el >= 0.69) ? { v.hel_last = 2; v.hel_end = v.hel_now; v.hel_p3 = 1; v.hel_st = v.hel_q ? 1 : 0; v.hel_q = 0; v.hel_t0 = v.hel_now; v.hel_el = 0; };",
    "((v.hel_st == 0 || v.hel_st == 3) && v.hel_click) ? { v.hel_st = (v.hel_last == 1 && v.hel_now - v.hel_end < 1.5) ? 2 : 1; v.hel_t0 = v.hel_now; v.hel_el = 0; };",
    "(v.hel_st == 3) ? { v.hel_p3 = math.clamp(v.hel_el / 0.45, 0, 1); };",
    "(v.hel_st == 3 && v.hel_el >= 0.45) ? { v.hel_st = 0; };",
    "v.hel_p1 = math.clamp(v.hel_el / 0.69, 0, 1);",
    "v.hel_p2 = math.clamp(v.hel_el / 0.69, 0, 1);"])


def first_person(anims: dict, descriptions: list[dict], form: str):
    """Puts the first-person cleaves into a form's animations and wires every attachable of that form."""
    base = f"animation.hel_weapons.miriyoku.{form}_scythe.fp"
    anims[f"{base}.swing"] = fp_clip("right")
    anims[f"{base}.swing_left"] = fp_clip("left")
    anims[f"{base}.recover"] = fp_clip("recover")
    fp, k = "c.is_first_person", "math.clamp(v.hel_el / 0.12, 0, 1)"
    for d in descriptions:
        d["animations"].update(swing_one=f"{base}.swing", swing_two=f"{base}.swing_left", recover=f"{base}.recover")
        keep = [a for a in d["scripts"]["animate"] if not (isinstance(a, dict) and ({"first", "swing_one"} & set(a)))]
        d["scripts"]["animate"] = keep + [
            {"first": f"{fp} && v.hel_st == 0"}, {"swing_one": f"{fp} && v.hel_st == 1"},
            {"swing_two": f"({fp} && v.hel_st == 2) ? {k} : 0"},
            {"recover": f"!{fp} ? 0 : (v.hel_st == 3 ? 1 : (v.hel_st == 2 ? 1 - {k} : 0))"}]
        d["scripts"]["initialize"] = [FP_INIT]
        d["scripts"]["pre_animation"] = [FP_SCRIPT]


# ------------------------------------------------------------------ Java (the client mod's player animations)

def java_clips() -> dict:
    """Same conversion as the spike's client_tp_clips.py + pal_tp_clips.py."""
    import pal_tp_clips as pal
    S, NECK = np.diag([-1.0, -1.0, 1.0]), np.array([0, 24.0, 0])
    kb, out = rig(), {}

    def part(Rw, tw, pivot):
        return list(S @ (Rw @ pivot + tw - NECK)) + list(np.radians(bs.dec(S @ Rw @ S)))
    for name, (length, chans) in {"swing_right": clip("right"), "swing_left": clip("left"), "swing_right_slow": clip("right", True),
                                  "swing_left_slow": clip("left", True), "staff_idle": staff("idle", STAFF_TILT["java"]),
                                  "staff_point": staff("point", STAFF_TILT["java"])}.items():
        step = 0.025 if 0 < length < 1.2 else 0.05
        times = [0.0, 0.05] if length <= 0 else list(np.append(np.arange(0, length - 1e-6, step), length))
        frames = []
        for t in times:
            w = tp.world(kb, {b: (bb._sample(c["rotation"], t), bb._sample(c["position"], t)) for b, c in chans.items()})
            f = {b: part(*w[b], kb[b]["pivot"]) for b in ("body", "rightArm", "leftArm")}
            (Ra, ta), (Rs, ts) = w["rightArm"], w["scythe"]
            pA = kb["rightArm"]["pivot"]
            f["item"] = list(S @ (Ra.T @ (Rs @ pA + ts - ta) - pA) / 16) + list(np.radians(bs.dec(S @ Ra.T @ Rs @ S)))
            frames.append(f)
        bones = {}
        for key in ("body", "rightArm", "leftArm", "item"):
            pos, rot = pal.series(frames, key)
            bones["right_item" if key == "item" else pal.BONE[key]] = {
                "rotation": {f"{t:.3f}": [round(float(np.degrees(x)), 3) for x in r] for t, r in zip(times, rot)},
                "position": {f"{t:.3f}": [round(float(x), 4) for x in p] for t, p in zip(times, pos)}}
        out[name] = {"loop": True if length <= 0 else "hold_on_last_frame", "animation_length": round(float(times[-1]), 3), "bones": bones}
    return out


# ------------------------------------------------------------------ check + preview

def preview(path: Path):
    rows, labels = [], []
    for side in ("right", "left"):
        _, ch = clip(side)
        for t in (0, .2, .32, .36, .42, .52, .69):
            rows.append({b: (bb._sample(c["rotation"], t), bb._sample(c["position"], t)) for b, c in ch.items()})
            labels.append(f"{side} {t}")
    ims = []
    for k in range(0, len(rows), 7):
        p = path.with_name(f"cleave-{k}.png")
        tp.render(rig(), rows[k:k + 7], p, labels[k:k + 7], S=4)
        ims.append(p)
    from PIL import Image
    a = [Image.open(p) for p in ims]
    im = Image.new("RGB", (sum(i.width for i in a), a[0].height))
    x = 0
    for i in a:
        im.paste(i, (x, 0))
        x += i.width
    im.save(path)
    for p in ims:
        p.unlink()


if __name__ == "__main__":
    print("ready hold: phi %.0f elev %.0f roll %.0f, grip %s" % (*ready()[:3], ready()[3].round(1)), "")
    for s in ("right", "left"):
        length, ch = clip(s)
        rs = [r for _, r, _ in ch["scythe"]["rotation"]]
        print(s, "length", length, "arms miss by at most %.1f px" % clip.worst)
    for q in ("idle", "point"):
        staff(q, 15)
        print("staff", q, "arms miss by %.1f px" % staff.worst)
    print("\n".join(check_clips(bedrock_clips())))
    out = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "cleave-preview.png"
    preview(out)
    print(out)
    if len(sys.argv) > 1:
        f = Path(sys.argv[1])
        d = json.loads(f.read_text(encoding="utf-8"))
        d["animations"].pop("swing", None)
        d["animations"].update(java_clips())
        f.write_text(json.dumps(d, separators=(",", ":")), encoding="utf-8")
        print("wrote", f, sorted(d["animations"]))
