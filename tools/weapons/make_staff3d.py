"""Narashi's Sunset Bubbler as a chunky voxel staff (Kyle 2026-12-17: "out of every weapon the Sunset Bubbler is the one
out of style"), in the Hadal Knell anchor's style (make_anchor3d.py), shaped after the APPROVED concept
(MC 3D Assets/Members/Narashi/Sunset Seedburst - Final Concept Sheet (APPROVED 2026-11-06).png):

  a plum wood shaft wound with a gold spiral, gold cap and point at the foot; at the top a gold flower with magenta
  leaves; above it a gold ring with three sun-ray teeth to the upper right and a plum crescent with gold inlay on its
  left; a cage lantern hanging in the ring from a short chain, holding the purple-to-orange sunset bubble; a bead and
  leaf tassel hanging beside the flower.

1 voxel = 1 px in her hand. Axes: x across the ring (teeth to +x), y up the shaft, z thickness; the foot at y = -24.

  python tools/weapons/make_staff3d.py   -> counts + build/weapons-packs/staff3d-preview.png
"""
from __future__ import annotations

import math
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

import make_anchor3d as a3
import make_scythe3d as s3

PLUM = [(34, 14, 32), (52, 22, 48), (72, 32, 66), (96, 46, 88), (124, 64, 112)]
LACQ = [(46, 16, 46), (70, 26, 70), (98, 38, 96), (128, 54, 124), (160, 78, 150)]
LEAF = [(84, 14, 58), (120, 24, 80), (158, 40, 106), (196, 70, 140), (226, 120, 176)]
GOLD = [(96, 56, 18), (150, 98, 34), (198, 146, 56), (232, 190, 92), (252, 230, 160)]
GLASS = [(58, 30, 120), (96, 54, 170), (146, 90, 206), (206, 112, 168), (240, 130, 110), (252, 168, 84), (255, 214, 140)]

FOOT, TOP_SHAFT = -24, 4                    # the shaft
RC, R_OUT, R_IN = (0.5, 15.0), 8.6, 6.9    # the ring
LANTERN = (0.5, 13.6)


@lru_cache(maxsize=None)
def staff_voxels():
    s = s3.Sculpt()
    v = s.v
    # shaft: round plum wood, a gold spiral wound round it, collar on top, cap and point at the foot
    for y in range(FOOT, TOP_SHAFT):
        for x in range(-3, 3):
            for z in range(-3, 3):
                px, pz = x + .5, z + .5
                r = math.hypot(px, pz)
                if r > 1.75:
                    continue
                ang = math.atan2(pz, px)
                spiral = abs(((y + .5) * 0.42 - ang / (2 * math.pi) * 2.6) % 2.6 - 1.3) < 0.36   # a strip round the outside
                v[(x, y, z)] = "gold" if spiral and r > 1.0 else "wood"
    for y, rr in ((FOOT - 1, 2.05), (FOOT, 2.05), (TOP_SHAFT - 2, 2.1), (TOP_SHAFT - 1, 2.3), (TOP_SHAFT, 2.3)):   # cap, collar
        for x in range(-3, 3):
            for z in range(-3, 3):
                if math.hypot(x + .5, z + .5) < rr:
                    v[(x, y, z)] = "gold"
    for y, rr in ((FOOT - 2, 1.4), (FOOT - 3, 0.9), (FOOT - 4, 0.5)):                                          # point
        for x in range(-2, 2):
            for z in range(-2, 2):
                if math.hypot(x + .5, z + .5) < rr + .25:
                    v[(x, y, z)] = "gold"
    # the ring, open at the bottom where the flower sits; three sun-ray teeth to the upper right
    s.moon(RC, R_OUT, RC, R_IN, 1.6, part="gold", rim=0, base=1.6,
           keep=lambda x, y: not (abs(x - RC[0]) < 3.2 and y < RC[1] - R_IN + 0.5))
    for deg in (78, 52, 26):
        a = math.radians(deg)
        c, d = np.array([math.cos(a), math.sin(a)]), np.array([-math.sin(a), math.cos(a)])
        base = np.array(RC) + c * (R_OUT - 0.4)
        quad = [tuple(base - d * 1.1), tuple(base - d * 1.1 + c * 2.6), tuple(base + d * 1.1 + c * 2.6), tuple(base + d * 1.1)]
        s.plate(quad, [], 1.6, base=1.6)
    # the plum crescent hugging the ring's left inside, from the flower up to the top, gold-edged with an inlay swirl
    s.moon((RC[0] - 2.6, RC[1] - 0.4), 6.7, (RC[0] + 0.3, RC[1] + 0.4), 5.0, 1.9, part="lacq", rim=0.9, base=1.4,
           keep=lambda x, y: x < RC[0] - 0.8 and math.hypot(x - RC[0], y - RC[1]) < R_IN + 0.2)
    for t in np.linspace(0.15, 0.85, 14):                                              # inlay swirl
        ang = math.radians(195 + 120 * t)
        r = 6.0 - 0.4 * math.sin(t * 9)
        x, y = RC[0] - 2.6 + 0.9 * math.cos(ang) + (r - 3.4) * math.cos(ang), RC[1] + (r - 3.4) * math.sin(ang)
        if (int(x), int(y), 1) in v:
            v[(math.floor(x), math.floor(y), 1)] = v[(math.floor(x), math.floor(y), -2)] = "gold"
    # lantern: chain from the ring's top, dome cap, glass bubble in a cage of gold bars, finial below
    top = int(RC[1] + R_IN)
    for y in range(int(LANTERN[1] + 5), top + 1):
        v[(0, y, 0 if y % 2 else -1)] = "gold"
        v[(1, y, 0 if y % 2 else -1)] = "gold" if y % 2 else v.get((1, y, -1), "gold")
    cx, cy, r = LANTERN[0], LANTERN[1], 3.9
    for x in range(-5, 7):
        for y in range(int(cy - 6), int(cy + 7)):
            for z in range(-5, 5):
                px, py, pz = x + .5 - cx, y + .5 - cy, z + .5
                d = math.sqrt(px * px + (py * 0.9) ** 2 + pz * pz)
                if d < r:
                    # four thin ribs and a band round the middle; the glass shows between them
                    rib = d > r - 0.9 and (min(abs(px - pz), abs(px + pz)) < 0.55 or abs(py) < 0.45)
                    v[(x, y, z)] = "gold" if rib else "glass"
                elif py > r * 0.78 and math.hypot(px, pz) < 2.4 - (py - r * 0.78) * 0.8:      # dome cap
                    v[(x, y, z)] = "gold"
                elif py < -r * 0.9 and math.hypot(px, pz) < 1.5 + (py + r) * 0.5:            # finial
                    v[(x, y, z)] = "gold"
    for y in range(TOP_SHAFT + 1, int(cy - r)):                                          # neck from the flower up to it
        for x in (0, 1):
            for z in (-1, 0):
                v[(x, y, z)] = "gold"
    # gold flower on the collar: six petals with gaps, a round heart; two magenta leaves fanning out behind it
    fc = (0.5, TOP_SHAFT + 3.0)
    for x in range(-8, 9):
        for y in range(int(fc[1] - 7), int(fc[1] + 6)):
            px, py = x + .5 - fc[0], y + .5 - fc[1]
            a, d = math.atan2(py, px), math.hypot(px, py)
            k = (a / (math.pi / 3)) % 1                                   # where in its petal this angle is
            petal = d < 1.4 + 2.8 * math.sin(math.pi * k) ** 1.3 and d < 4.3
            heart = d < 1.5
            kl = ((a + math.pi / 6) / (math.pi / 3)) % 1                  # leaves sit between the petals, behind
            if d < 1.8 + 3.6 * math.sin(math.pi * kl) ** 1.6 and d < 5.6 and py < 2.5:
                for z in (-1, 0):
                    v.setdefault((x, y, z), "leaf")
            if heart:
                for z in range(-1, 4):
                    v[(x, y, z)] = "bead"
            elif petal:
                for z in range(1, 3 if d < 3.0 else 2):
                    v[(x, y, z)] = "gold"
    # bead + leaf tassel hanging from the ring's lower right
    hx = int(RC[0] + R_IN * 0.62) + 1
    hy = int(RC[1] - R_IN * 0.72)
    for y in range(hy - 3, hy + 1):
        v[(hx, y, 0)] = "gold"
    for by in (hy - 4, hy - 6):
        for dx in (-1, 0, 1):
            for dy in (-1, 0):
                for z in (-1, 0, 1):
                    if abs(dx) + abs(z) < 2:
                        v[(hx + dx, by + dy, z)] = "gold"
    for k, w in enumerate((1, 2, 2, 2, 1, 1, 0)):
        y = hy - 8 - k
        for dx in range(-w, w + 1):
            for z in (-1, 0):
                v[(hx + dx, y, z)] = "gold" if k < 2 else "leaf"
    for k, part in v.items():   # the plates of make_scythe3d come out as its "void": here they are gold
        if part == "void":
            v[k] = "gold"
    return v


a3.SHAPES["staff"] = staff_voxels
_prev = a3.colour


def colour(vox, key, normal):
    part = vox[key]
    if part not in ("wood", "lacq", "leaf", "glass", "bead") and not (part == "gold" and vox is staff_voxels()):
        return _prev(vox, key, normal)
    x, y, z = key
    n = lambda sc, o=0: a3.noise(x, y, z + o, sc)
    grain = (hash((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 255) / 255
    empty = sum((x + a, y + b, z + c) not in vox for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1))
    edge = max(0.0, (empty - 11) / 8)
    if part == "bead":                                   # the flower's heart: polished
        return a3._pick(GOLD, .62 + .3 * edge + .1 * grain)
    if part == "gold":
        return a3._pick(GOLD, .30 + .30 * n(2.2, 30) + .28 * edge + .14 * grain - .04)
    if part == "wood":                                   # plum wood, grain running along the shaft
        return a3._pick(PLUM, .22 + .42 * a3.noise(x * 3, y * .35, z * 3, 1.4) + .14 * edge + .12 * grain)
    if part == "lacq":
        return a3._pick(LACQ, .25 + .35 * n(2.5, 7) + .3 * edge + .1 * grain)
    if part == "leaf":
        return a3._pick(LEAF, .25 + .3 * n(1.6, 3) + .35 * edge + .1 * grain)
    # sunset glass: purple at the top to warm orange at the bottom, a bright spot top left
    py = (y + .5 - LANTERN[1]) / 3.4
    t = min(.999, max(0, 0.5 - py * 0.55 + 0.12 * (n(1.6, 11) - .5)))
    if (x + .5 - LANTERN[0]) < -0.6 and py > 0.25 and z >= 0:
        return GLASS[6]
    return GLASS[min(5, int(t * 6))]


a3.colour = colour

# held: the fist round the shaft a third of the way up, the staff standing, ring at the top
GRIP = -12
DISPLAY = {   # third person checked against the player model, first person solved (scratchpad b3d/solve.py), 2026-12-17
    "thirdperson_righthand": a3._hold(GRIP, 100, 0.75, out=0.4, turn=90),
    "firstperson_righthand": {"rotation": [-10.08, -20.62, 18.25], "translation": [-1.12, 3.89, -5.33], "scale": [0.5] * 3},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 4, 0], "scale": [0.4] * 3},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.4] * 3},
    "head": {"rotation": [0, 0, 0], "translation": [0, 10, 0], "scale": [0.5] * 3},
}
# Bedrock (attachable): the same hold on its hand bone; first person is a guess until it's seen on a phone
# first person: miriyoku's Eclipse scythe's first-person grip spot and angle (its geometry bone scythe_fp + fp.rest),
# at 0.47 of the staff's model size (the scythe there is 0.63 of its third-person size; the staff's third person is 0.75)
BEDROCK = {"tilt": 15, "scale": 0.75,
           "first": {"spot": [16.3844, 13.5879, 15.8289], "rotation": [0.0, 60.3783, -10.0], "position": [4, 0, 6], "scale": 0.47}}


# Java keeps a model inside -16..32 (it threw the 56 px staff away: the purple-black cube, Kyle 2026-12-17), so its
# elements are stored at half size and every display scale is doubled: the same staff, the same place in the hand.
JAVA_SHRINK = 0.5


def java_elements() -> list[dict]:
    els = a3.java_elements("staff")
    for e in els:
        for k in ("from", "to"):
            e[k] = [round(8 + (q - 8) * JAVA_SHRINK, 4) for q in e[k]]
    return els


def display() -> dict:
    d = {k: {**v, "scale": [round(q / JAVA_SHRINK, 4) for q in v["scale"]]} for k, v in DISPLAY.items()}
    for hand in ("thirdperson", "firstperson"):
        d[f"{hand}_lefthand"] = dict(d[f"{hand}_righthand"])
    return d


def icon() -> Image.Image:
    """The front view at one pixel a voxel (no shrinking: it broke the ring up at 32 px)."""
    vox = staff_voxels()
    xs, ys = [k[0] for k in vox], [k[1] for k in vox]
    side = max(max(xs) - min(xs), max(ys) - min(ys)) + 3
    im = a3.icon("staff", side)
    size = 1 << (side - 1).bit_length()                  # a power of two (Bedrock's item atlas): 64
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(im, ((size - side) // 2, (size - side) // 2))
    return out


def preview() -> Image.Image:
    tiles = [a3.render("staff", yaw, pitch, 520, 64) for yaw, pitch in ((0, 0), (-90, 0), (-35, 15))]
    head = a3.render("staff", -25, 10, 520, 64)
    out = Image.new("RGB", (520 * 4, 520))
    for i, t in enumerate(tiles + [head]):
        out.paste(t, (520 * i, 0))
    return out


if __name__ == "__main__":
    print(len(staff_voxels()), "voxels", len(a3.rects("staff")), "faces, atlas", a3.layout("staff")[0], "checked", a3.check_java("staff"))
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "staff3d-preview.png"
    preview().save(p)
    print(p)
