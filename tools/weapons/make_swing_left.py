"""Make the DRAFT left->right third-person swing for Bedrock (hit 2 of Reaping Arc) by mirroring Kyle's swing.

Reads (never writes) Kyle's  spikes/weapon-visuals/scythe-textured-v5/Miriyoku-ThirdPerson-Swing.bbmodel
Writes a NEW file next to it: Miriyoku-ThirdPerson-Swing-LEFT-DRAFT.bbmodel, a full copy with one more clip,
animation.miriyoku.tp.swing_left. Kyle tweaks that clip in Blockbench; tools/weapons/port_spike_packs.py bakes it into
the Bedrock pack from this file every time it runs, so there is nothing to export by hand.
Refuses to overwrite the draft once it exists (Kyle's tweaks live in it); --force replaces it.

The mirror (Blockbench space: the player faces -Z, its right hand is at +X, rotation matrix = Rz.Ry.Rx):
  * body and arms: mirror the motion across the player's centre line, and swap left and right arm keys.
  * scythe: its shape is flat in the plane z = 1 (through the grip), so a mirrored path keeps every part of the blade in
    the mirrored spot if the rotation also flips that flat plane over. Without the flip the blade would point the wrong
    way and trail behind the swing instead of leading it.
  * start and end: the clip starts and ends on the real ready pose (not its mirror image), so hit 1 -> hit 2 -> hit 1
    chain without a jump. The scythe goes between the ready pose and the mirrored wind-up by the shortest turn (slerp).
Timing is untouched: same 0.69 s length and the same blade cut (0.31 - 0.45 s) as Kyle's swing.
"""
from __future__ import annotations

import argparse
import copy
import json
import sys
import uuid
from pathlib import Path

import numpy as np

SPIKE = Path(r"D:/Projects/House of EL/spikes/weapon-visuals")
sys.path.insert(0, str(SPIKE / "tools"))
import body_swing as bs  # noqa: E402  (spike tool: Rz.Ry.Rx rotation helpers)
import bb_swing_tp as bb  # noqa: E402  (spike tool: reads keys the same way the spike's bake does)

SOURCE = SPIKE / "scythe-textured-v5" / "Miriyoku-ThirdPerson-Swing.bbmodel"
DRAFT = SPIKE / "scythe-textured-v5" / "Miriyoku-ThirdPerson-Swing-LEFT-DRAFT.bbmodel"
CLIP = "animation.miriyoku.tp.swing_left"
GRIP = np.array([6.0, 15.0, 1.0])   # the scythe group's pivot
S = np.diag([-1.0, 1.0, 1.0])       # mirror across the player's centre line
F = np.diag([1.0, 1.0, -1.0])       # flip the scythe's flat plane over (its shape is flat in z)
START, END = 0.0, 0.69


def mirror_rot(e):
    return np.array([e[0], -e[1], -e[2]], float)


def mirror_pos(p):
    return np.array([-p[0], p[1], p[2]], float)


def scythe_rot(e):
    return S @ bs.M(e) @ F


def scythe_pos(p):
    return S @ (GRIP + np.asarray(p, float)) - GRIP


def slerp(a, b, u):
    """Shortest turn from rotation matrix a to b, u in 0..1."""
    rel = a.T @ b
    angle = np.arccos(np.clip((np.trace(rel) - 1) / 2, -1, 1))
    if angle < 1e-6:
        return a
    axis = np.array([rel[2, 1] - rel[1, 2], rel[0, 2] - rel[2, 0], rel[1, 0] - rel[0, 1]]) / (2 * np.sin(angle))
    x, y, z = axis
    K = np.array([[0, -z, y], [z, 0, -x], [-y, x, 0]])
    t = angle * u
    return a @ (np.eye(3) + np.sin(t) * K + (1 - np.cos(t)) * K @ K)


def unwrap(e, prev):
    return e if prev is None else bb._unwrap(e, prev)


def key(channel, t, v):
    return {"channel": channel, "data_points": [{"x": round(float(v[0]), 4), "y": round(float(v[1]), 4), "z": round(float(v[2]), 4)}],
            "uuid": str(uuid.uuid4()), "time": round(float(t), 4), "color": -1, "interpolation": "linear"}


def build_clip(swing, ids):
    """swing = Kyle's clip dict. -> the new clip dict."""
    chans = {an["name"]: {c: bb._keys(an, c) for c in ("rotation", "position")} for an in swing["animators"].values()}
    keys = {name: [] for name in ("scythe", "rightArm", "leftArm", "body")}

    # body: plain mirror, its first and last keys are zero anyway
    for t, v, _ in chans["body"]["rotation"]:
        keys["body"].append(key("rotation", t, mirror_rot(v)))

    # arms: each arm plays the mirror of the OTHER arm's keys, between its own real ready pose at both ends
    for arm, other in (("rightArm", "leftArm"), ("leftArm", "rightArm")):
        for channel, mirror in (("rotation", mirror_rot), ("position", mirror_pos)):
            own = chans[arm][channel]
            theirs = [k for k in chans[other][channel] if START < k[0] < END]
            keys[arm].append(key(channel, START, own[0][1]))
            for t, v, _ in theirs:
                keys[arm].append(key(channel, t, mirror(v)))
            keys[arm].append(key(channel, END, own[-1][1]))

    # scythe: real ready pose -> slerp -> mirrored cut -> slerp -> real ready pose
    rot = chans["scythe"]["rotation"]
    pos = chans["scythe"]["position"]
    middle = [k for k in rot if START < k[0] < END]
    first, last = middle[0], middle[-1]
    rest_start, rest_end = bs.M(rot[0][1]), bs.M(rot[-1][1])
    frames = []
    for u in (1 / 3, 2 / 3):
        frames.append((first[0] * u, slerp(rest_start, scythe_rot(first[1]), u)))
    frames.extend((t, scythe_rot(v)) for t, v, _ in middle)
    for u in (1 / 3, 2 / 3):
        frames.append((last[0] + (END - last[0]) * u, slerp(scythe_rot(last[1]), rest_end, u)))
    prev = np.array(rot[0][1], float)
    keys["scythe"].append(key("rotation", START, prev))
    for t, m in frames:
        prev = unwrap(np.array(bs.dec(m)), prev)
        keys["scythe"].append(key("rotation", t, prev))
    keys["scythe"].append(key("rotation", END, unwrap(np.array(rot[-1][1], float), prev)))
    keys["scythe"].append(key("position", START, pos[0][1]))
    for t, v, _ in pos:
        if START < t < END:
            keys["scythe"].append(key("position", t, scythe_pos(v)))
    keys["scythe"].append(key("position", END, pos[-1][1]))

    clip = copy.deepcopy(swing)
    clip["uuid"] = str(uuid.uuid4())
    clip["name"] = CLIP
    clip["selected"] = True
    for an in clip["animators"].values():
        an["keyframes"] = keys.get(an["name"], [])
    return clip


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--force", action="store_true", help="replace the draft (loses tweaks made in Blockbench)")
    a = ap.parse_args(argv)
    if DRAFT.exists() and not a.force:
        sys.exit(f"{DRAFT} exists - not overwriting (Kyle's tweaks live in it). Pass --force to replace it.")
    model = json.loads(SOURCE.read_text(encoding="utf-8"))
    swing = next(c for c in model["animations"] if c["name"].endswith(".swing"))
    for c in model["animations"]:
        c["selected"] = False
    model["animations"].append(build_clip(swing, None))
    model["name"] = DRAFT.stem
    DRAFT.write_text(json.dumps(model), encoding="utf-8")
    print(f"wrote {DRAFT}")


if __name__ == "__main__":
    main()
