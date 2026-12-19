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


def solve(c0, d, body, hands):
    """Grip centre near c0 such that both fists reach the shaft (world space). hands = where left / right hold it."""
    Rb = bs.M((0, body, 0))
    neck = np.array([0, 24.0, 0])
    sh = {n: Rb @ (p - neck) + neck for n, p in SH.items()}

    def res(c):
        out = [np.linalg.norm(sh["leftArm"] - (c + hands[0] * d)) - ARM, np.linalg.norm(sh["rightArm"] - (c + hands[1] * d)) - ARM]
        out += list(0.12 * (c - c0))
        for s in np.linspace(-11, 12, 12):               # the shaft stays off her body
            q = c + s * d
            if 11 < q[1] < 25:
                out.append(1.5 * max(0, 5.2 - math.hypot(q[0] * 0.8, q[2])))
        return np.array(out + [0] * (16 - len(out)))[:17]
    c = np.array(c0, float)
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
def keys(side, slow):
    phi, elev, roll, c, _ = ready()
    idle = [phi, elev, roll if side == "right" else roll + 360, 0, *c, 0]
    if side == "right":
        k = [(0.00, idle), (0.20, [112, 20, 6, -38, 8, 19, -4, -3]), (0.26, [116, 21, 4, -42, 8, 19, -3, -3]),
             (0.33, [42, 9, 0, -16, 4, 17, -9, 3]), (0.37, [-12, 2, 0, 10, -1, 16, -10, 5]), (0.43, [-88, -5, 4, 38, -8, 16, -5, 3]),
             (0.52, [-108, -2, 40, 44, -8, 17, -3, 0]), (0.69, CARRY), (1.15, idle)]
    else:
        k = [(0.00, CARRY), (0.18, [-116, 4, 176, 46, -8, 17, -3, -3]), (0.25, [-118, 4, 180, 48, -8, 17, -2, -3]),
             (0.32, [-46, 2, 180, 18, -4, 16, -9, 3]), (0.36, [10, 6, 180, -8, 1, 17, -10, 5]), (0.42, [88, 15, 182, -36, 8, 18, -5, 3]),
             (0.52, [108, 20, 250, -30, 7, 19, -5, 0]), (0.69, idle)]
    if slow:                                             # a Java click: its slash comes at 0.5 s, the next swing at 1.5 s
        warp = [(0, 0), (0.26, 0.46), (0.43, 0.63), (0.52, 0.74), (0.69, 1.0 if side == "right" else 1.1)]
        f = lambda t: float(np.interp(t, *zip(*warp))) if t <= 0.69 else 1.5 + (t - 0.69)
        k = [(f(t), v) for t, v in k]
        if side == "right":
            k.insert(-1, (1.5, CARRY))
    return k


CARRY = [-96, 8, 150, 30, -7, 17, -4, 0]                 # after a forehand: low on her left, blade turning over for the backhand


def clip(side, slow=False):
    """-> (length, channels for bb.bake)."""
    ks = keys(side, slow)
    length = ks[-1][0]
    _, _, _, _, idle = ready()
    ch = {b: {"rotation": [], "position": []} for b in ("body", "head", "rightArm", "leftArm", "scythe")}
    bones = rig()
    worst = 0
    for t in np.arange(0, length + 1e-6, 0.025):
        v = pchip([k[0] for k in ks], [k[1] for k in ks], t)
        phi, elev, roll, body, c0, lean = v[0], v[1], v[2], v[3], v[4:7], v[7]
        R = weapon(phi, elev, roll)
        d = R @ A
        c, sh, _ = solve(c0, d, body, (-5, 4.5))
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

def staff(pose, rest_tilt):
    """One held pose: channels. rest_tilt = how far the staff leans ahead in a hanging hand with no animation."""
    if pose == "idle":                                   # across the body, head up at her left shoulder (picture 2)
        d, body, c0, hands = np.array([-0.60, 0.78, -0.18]), 0, np.array([0, 17.5, -7.5]), (5.5, -5.5)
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
    ch["scythe"] = one(*place(Rb, W @ rest.T, fists["rightArm"], FIST))
    return 0.0, ch


STAFF_TILT = {"bedrock": 15, "java": -10}                # make_staff3d: BEDROCK tilt; DISPLAY 100 degrees = 10 back

# ------------------------------------------------------------------ Bedrock


def bedrock_clips() -> dict:
    """{animation id: animation} for hel_weapons_tp."""
    out = {}
    todo = [("swing", *clip("right")), ("swing_left", *clip("left")), ("staff_idle", *staff("idle", STAFF_TILT["bedrock"])),
            ("staff_point", *staff("point", STAFF_TILT["bedrock"]))]
    step, bb.STEP = bb.STEP, 0.025
    try:
        for name, length, ch in todo:
            bones = {}
            for bone, chans in bb.bake(rig(), length, ch).items():
                e = {}
                for c, ks in chans.items():
                    if all(np.abs(v).max() < 1e-3 for _, v in ks):
                        continue
                    ks = [(t, [bb._expr(x) for x in v]) for t, v in ks]
                    if name == "staff_point" and bone == "rightArm" and c == "rotation":   # she points where she looks
                        x = ks[0][1][0].split(": ")[1]
                        ks[0][1][0] = f"v.is_first_person ? 0 : ({x} + 0.9 * q.target_x_rotation)"
                    e[c] = ks[0][1] if len(ks) == 1 else {f"{t:.3f}": v for t, v in ks}
                if e:
                    bones[bone] = e
            a = {"loop": True, "bones": bones} if length <= 0 else {"loop": "hold_on_last_frame", "animation_length": length, "bones": bones}
            out[f"animation.hel_weapons.tp.{name}"] = a
    finally:
        bb.STEP = step
    return out


# ---- first person (Bedrock): bone scythe_fp, pivot 0 24 0; x right, y up, z into the screen
FP_SHAFT, FP_BLADE = np.array([5.6, 25.8, -1.9]), np.array([-10.6, -5.6, 16.7])
FP_GRIP, FP_PIVOT, FP_REST = np.array([15.9, 12.5, 16.4]), np.array([0, 24.0, 0]), np.array([4.0, 0, 6.0])
FP_CUT = 0.69
# t, phi (+ right), elev, roll, grip x y z
FP_RIGHT = [(0.20, [52, 58, 10, 24, 15, 18]), (0.26, [56, 56, 6, 25, 15, 17]), (0.32, [32, 22, 0, 15, 14, 22]), (0.36, [0, 10, 0, 3, 13.5, 24]),
            (0.42, [-52, 6, 0, -12, 14, 20]), (0.50, [-70, 8, 40, -19, 13, 16])]
FP_CARRY = [-64, 22, 130, -19, 11, 17]
FP_LEFT = [(0.18, [-68, 14, 176, -21, 13, 15]), (0.25, [-70, 12, 180, -21, 13, 15]), (0.32, [-34, 9, 180, -12, 14, 22]), (0.36, [0, 11, 180, 0, 13.5, 24]),
           (0.42, [50, 26, 180, 14, 14, 21]), (0.50, [58, 50, 220, 22, 14, 18])]


def fp_turn(phi, elev, roll):
    p, e = math.radians(phi), math.radians(elev)
    d = np.array([math.sin(p) * math.cos(e), math.sin(e), math.cos(p) * math.cos(e)])
    b = turn(d, -roll) @ np.array([-math.cos(p), 0, math.sin(p)])
    return frame(d, b) @ frame(FP_SHAFT, FP_BLADE).T


def fp_rest():
    """The approved rest (no turn) as phi, elev, roll."""
    d = FP_SHAFT / np.linalg.norm(FP_SHAFT)
    phi, elev = math.degrees(math.atan2(d[0], d[2])), math.degrees(math.asin(d[1]))
    best = min(np.arange(-180, 180, 0.25), key=lambda r: -np.trace(fp_turn(phi, elev, r)))
    return [phi - 360 if phi > 180 else phi, elev, float(best)]


def fp_clip(which):
    """Keys over 0..1 of scythe_fp: 'right' (0.69 s), 'left' (0.69 s), 'recover' (from the carry back to rest)."""
    # straight up has no phi: key the path near rest by turning the matrices, not the angles
    rest = (np.eye(3), FP_GRIP + FP_REST)
    key = lambda v: (fp_turn(*v[:3]), np.array(v[3:], float))
    if which == "right":
        ks = [(0, rest)] + [(t, key(v)) for t, v in FP_RIGHT] + [(0.69, key(FP_CARRY))]
    elif which == "left":
        ks = [(0, key(FP_CARRY))] + [(t, key(v)) for t, v in FP_LEFT] + [(0.69, rest)]
    else:
        ks = [(0, key(FP_CARRY)), (0.69, rest)]
    rot, pos, prev = {}, {}, None
    ease = {0: lambda u: u * u * (3 - 2 * u)}
    for t in np.arange(0, 0.69 + 1e-6, 0.0115 if which != "recover" else 0.023):
        i = max(j for j in range(len(ks) - 1) if ks[j][0] <= t + 1e-9)
        (t0, (R0, g0)), (t1, (R1, g1)) = ks[i], ks[i + 1]
        u = min(1, (t - t0) / (t1 - t0))
        slow_in, slow_out = i == 0 or t0 in (0.25, 0.26), t1 in (0.25, 0.26, 0.50, 0.69) or i == len(ks) - 2
        w = u * u * (3 - 2 * u) if slow_in and slow_out else u * u if slow_in else 1 - (1 - u) ** 2 if slow_out else u
        R, g = slerp(R0, R1, w), g0 + (g1 - g0) * w
        e = bb._unwrap(bs.dec(R), prev)
        prev = e
        p = g - (R @ (FP_GRIP - FP_PIVOT) + FP_PIVOT)
        k = f"{t / 0.69:.4f}"
        rot[k], pos[k] = [round(float(q), 3) for q in e], [round(float(q), 3) for q in p]
    return {"loop": True, "animation_length": 1.0, "bones": {"scythe_fp": {"rotation": rot, "position": pos}},
            "anim_time_update": {"right": "v.hel_p1", "left": "v.hel_p2", "recover": "v.hel_p3"}[which]}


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
    print("ready hold: phi %.0f elev %.0f roll %.0f, grip %s" % (*ready()[:3], ready()[3].round(1)), "| first-person rest", fp_rest())
    for s in ("right", "left"):
        length, ch = clip(s)
        rs = [r for _, r, _ in ch["scythe"]["rotation"]]
        print(s, "length", length, "arms miss by at most %.1f px" % clip.worst)
    for q in ("idle", "point"):
        staff(q, 15)
        print("staff", q, "arms miss by %.1f px" % staff.worst)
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
