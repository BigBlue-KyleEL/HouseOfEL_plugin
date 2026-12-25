"""Reads the Bedrock file back the way the game plays it and compares with the poses. python check.py"""
import json
import math
import re

import numpy as np
import build as B
from rot import Rx, Ry, mat, zyx


def molang(x, env):
    if not isinstance(x, str):
        return float(x)
    s = x
    if "?" in s:
        s = _tern(s)
    s = s.replace("math.mod", "fmod").replace("math.min_angle", "min_angle").replace("math.clamp", "clamp").replace("math.floor", "floor") \
        .replace("math.sin", "sind").replace("math.cos", "cosd").replace("q.", "q_").replace("v.", "v_").replace("this", "0")
    return float(eval(s, dict(fmod=math.fmod, min_angle=lambda a: (a + 180) % 360 - 180, clamp=lambda a, b, c: max(b, min(c, a)), floor=math.floor,
                              sind=lambda a: math.sin(math.radians(a)), cosd=lambda a: math.cos(math.radians(a))), env))


def _tern(s):
    """a ? b : c -> python, also inside brackets"""
    out, i = "", 0
    while i < len(s):
        if s[i] == "(":
            d, j = 1, i + 1
            while d:
                d += {"(": 1, ")": -1}.get(s[j], 0)
                j += 1
            out += "(" + _tern(s[i + 1:j - 1]) + ")"
            i = j
        else:
            out += s[i]
            i += 1
    d, q = 0, -1
    for i, ch in enumerate(out):
        d += {"(": 1, ")": -1}.get(ch, 0)
        if ch == "?" and d == 0:
            q = i
            break
    if q < 0:
        return out
    c = out.index(":", q)
    return f"(({out[q + 1:c]}) if ({out[:q]}) else ({_tern(out[c + 1:])}))"


def value(ch, t, env):
    if ch is None:
        return np.zeros(3)
    if isinstance(ch, list):
        return np.array([molang(v, env) for v in ch])
    ks = sorted((float(k), v) for k, v in ch.items())
    side = lambda v, s: v[s] if isinstance(v, dict) else v
    ev = lambda v: np.array([molang(x, env) for x in v])
    if t <= ks[0][0]:
        return ev(side(ks[0][1], "post"))
    for (a, va), (b, vb) in zip(ks, ks[1:]):
        if t < b - 1e-9:
            f = (t - a) / (b - a)
            return ev(side(va, "post")) * (1 - f) + ev(side(vb, "pre")) * f
    return ev(side(ks[-1][1], "post"))


PIV = dict(root=np.zeros(3), waist=np.array([0, 12., 0]), body=B.NECK, head=B.NECK, rightArm=B.RARM, leftArm=B.LARM, rightLeg=B.RLEG, leftLeg=B.LLEG,
           rightItem=B.ITEM)


def local(a, bone, t, env):
    c = a["bones"].get(bone, {})
    e, p = value(c.get("rotation"), t, env), value(c.get("position"), t, env)
    R = zyx([-e[0], -e[1], e[2]])
    return R, PIV[bone] + p * [-1, 1, 1] - R @ PIV[bone]


mul = lambda A, X: (A[0] @ X[0], A[0] @ X[1] + A[1])


def bedrock(a, t, env):
    root = local(a, "root", t, env)
    body = mul(mul(root, local(a, "waist", t, env)), local(a, "body", t, env))
    W = {"body": body, **{b: mul(body, local(a, b, t, env)) for b in ("head", "rightArm", "leftArm")},
         **{b: mul(root, local(a, b, t, env)) for b in ("rightLeg", "leftLeg")}}
    if "rightItem" in a["bones"]:
        R, s = mul(W["rightArm"], local(a, "rightItem", t, env))
        W["anchor"] = (R @ B.GRIP, R @ B.GRIP_AT + s)
    return W


def turned(W, yaw, tilt):
    R = Ry(-yaw) @ Rx(-tilt)
    c = np.array([0, B.CHEST, 0])
    s = c - R @ c if tilt else np.zeros(3)
    return {k: (R @ r, R @ t + s) for k, (r, t) in W.items()}


if __name__ == "__main__":
    C = B.clips()
    d = json.load(open(B.HERE.parent / "clips/hadal_moves.bedrock.animation.json"))["animations"]
    pts = np.array([[4, 1, 3.], [-4, 20, -3], [5, 13, 2]])
    allw = 0
    for n, c in C.items():
        a = d["animation.hel_weapons.tp.hadal_" + n]
        worst, where = 0, ""
        for body, way, tilt in ((0, 0, 0), (37, 250, 20)) if c.kind else ((37, None, 0),):
            if not n.startswith("tow_") or n in ("tow_end", "tow_land"):
                tilt = 0
            env = dict(q_mark_variant=0 if way is None else 1 + way // 5 + 72 * (tilt // 5 + 12), q_body_y_rotation=body, v_is_first_person=0,
                       q_modified_move_speed=0, q_is_sneaking=0, q_is_riding=0, v_hk_left=0)
            if "timeline" in a:
                env["v_hk_left"] = molang(a["timeline"]["0.0"].split("=")[1].rstrip(";"), env)
            for i, p in enumerate(c.poses):
                off = 0 if way is None else (way - body + 180) % 360 - 180
                g = c.gain[i]
                if c.kind == B.COAST:
                    off = -env["v_hk_left"]
                W = turned(p.world(), off * g + c.turn[i], tilt)
                G = bedrock(a, i / 20, env)
                if n in B.SEATED:                            # the Bedrock seat is that much higher
                    G = {k: (R, t + [0, B.SINK, 0]) for k, (R, t) in G.items()}
                if c.legs == B.GAME:
                    G.update({k: W[k] for k in ("rightLeg", "leftLeg")})
                for k in W:
                    e = np.abs((W[k][0] @ pts.T).T + W[k][1] - (G[k][0] @ pts.T).T - G[k][1]).max()
                    if e > worst:
                        worst, where = e, f"{k} tick {i} way {way}"
        # no whirl: between two ticks no angle may jump
        jump = 0
        for bn, ch in a["bones"].items():
            r = ch.get("rotation")
            if bn != "root" and isinstance(r, dict):
                env = dict(q_modified_move_speed=0, q_is_sneaking=0, q_is_riding=0, v_is_first_person=0, q_mark_variant=0, q_body_y_rotation=0)
                for i in range(c.ticks):
                    jump = max(jump, np.abs(value(r, i / 20 + 1e-6, env) - value(r, (i + 1) / 20 - 1e-6, env)).max())
        ends = max(np.abs(value(ch.get("rotation"), t, dict(q_modified_move_speed=0, q_is_sneaking=0, q_is_riding=0, v_is_first_person=0, q_mark_variant=0,
                   q_body_y_rotation=0))).max() for bn, ch in a["bones"].items() if bn not in ("root",) for t in (0, c.ticks / 20))
        flag = " <<<" if worst > .35 or jump > 120 or ends > 180 else ""
        print(f"{n:16s} off {worst:.3f} px ({where}); fastest {jump:.0f} deg/tick; ends within {ends:.0f} deg{flag}")
        allw = max(allw, worst)
    print("WORST %.3f px" % allw)
    for n in ("walk", "run", "chain_walk"):
        P = C[n].poses
        a = [math.degrees(math.atan2(p.rl[2, 1], p.rl[1, 1])) for p in P]
        print(n, "right leg", [round(x) for x in a[:14]], "sign changes", sum(x * y < 0 for x, y in zip(a, a[1:])), "in", len(P) - 1)
