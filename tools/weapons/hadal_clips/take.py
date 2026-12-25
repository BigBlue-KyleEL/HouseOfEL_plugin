"""The performances of the handover ("Hadal Knell Animations V1", its Source scripts) -> poses.npz: every clip as joints.

usage: python take.py <folder with a90_s1.pkl .. a90_s9.pkl and a75_s1.pkl ..>
The pickles are the handover's own scenes, re-run tick by tick: a90 with the anchor as big as the flying one, a75 as big as
the one in his hand (0.8), so his grip fits what the game draws. His space: player pixels, feet at y 0, he faces -z, his
right is +x. Per tick: turn of the body, hip, head / arms (in the body's frame), legs with their hip joints, the held anchor in
the right arm's frame, and for the drawn anchors its place.
The anchor boat (boat_*) is not taken from there: Kyle replaced it on 2026-12-24 ("his legs are too wide open"). It comes ready
from boat_poses.npz ("Skill 8b - Anchor Boat ride V2", Source/s10_boat_ride.py).
"""
import glob
import pickle
import sys
from pathlib import Path

import numpy as np
from rot import quat

HIP = np.array([0, 12., 0])
LEG = {"rl": np.array([1.9, 12, 0]), "ll": np.array([-1.9, 12, 0])}
C0 = np.array([26., 20, 0])                                  # the anchor's middle in the handover's files
RING = np.array([0, 14., 0])
# drawn as the item in his hand
HELD = {"idle", "tip", "walk", "run", "heave", "heave_hold", "catch", "heavy_bash", "lightning", "maw_open", "maw_haul", "maw_slam", "maw_rise"}
# drawn by the server where the clip has it
TRACK = {"bell_plant", "bell_vigil", "bell_end", "mate_carry", "mate_rest"}
PLACE = {"mate_hold": (-.55, -3.0), "mate_fly": (-.55 * .45, -3.0)}   # friends are recorded beside him, in blocks


def load(folder, tag):
    out = {}
    for f in sorted(glob.glob(f"{folder}/{tag}_*.pkl")):
        out.update(pickle.load(open(f, "rb")))
    return out


def ride():
    z = np.load(Path(__file__).with_name("boat_poses.npz"))
    return {k: z[k] for k in z.files}


def main(folder):
    big, held, out = load(folder, "a90"), load(folder, "a75"), {}
    for name, (frames, loop, _) in big.items():
        if name.startswith("boat_"):
            continue
        grip = 0.0
        if name in HELD:
            frames = held[name][0]
        rows, turn, anchor = [], [], []
        at = np.zeros(3)
        if name in PLACE:
            at = np.array([PLACE[name][0], 0, PLACE[name][1]]) * 16 / .9375
        for W in frames:
            Rb, tb = W["body"]
            row = [quat(Rb), Rb @ HIP + tb - at]
            for b in ("head", "rightArm", "leftArm"):
                row.append(quat(Rb.T @ W[b][0]))
            for k, b in (("rl", "rightLeg"), ("ll", "leftLeg")):
                R, t = W[b]
                row += [quat(R), R @ LEG[k] + t - at]
            if name in HELD:
                Ra, ta = W["anchor"]
                c = Ra @ C0 + ta
                Rr, tr = W["rightArm"]
                row += [quat(Rr.T @ Ra), Rr.T @ (c - tr)]
            rows.append(np.concatenate(row))
            turn.append(-float(W["yaw"][1][0]))              # as Minecraft counts: to the right is more
            if name in TRACK:
                Ra, ta = W["anchor"]
                anchor.append(np.concatenate([quat(Ra), Ra @ C0 + ta - at]))
        out[name] = np.array(rows, np.float32)
        out[name + ".turn"] = np.array(turn, np.float32)
        if anchor:
            out[name + ".anchor"] = np.array(anchor, np.float32)
        out[name + ".loop"] = np.array(loop)
    out.update(ride())
    np.savez_compressed(Path(__file__).with_name("poses.npz"), **out)
    print(len(big), "clips", sum(len(v[0]) for v in big.values()), "frames")


if __name__ == "__main__":
    main(sys.argv[1])
