"""Kraken's Maw and the Eclipse aura as chunky voxel art (Kyle 2026-12-19, his picture "3 Kraken tentacles with goo").

  kraken_0..5   one tentacle in six tapering pieces (base .. tip): blue-black wet skin with teal glints, a row of reddish
                scales up its back, black sticky goo wrapped round it and hanging off in strands
  kraken_goo    the puddle it rises from
  maw_swirl     water circling in toward the anchor: spiral arms with foam crests, a dark middle
  soul          a small lost soul (Eclipse Form): pale head with dark eyes, violet tail
  eclipse_ring  torn void ribbons and cubes turning round her, foot to waist only

  The tentacle moves by the same formula on both platforms: kraken_bones() here (Molang) = fx/KrakenPose.java.

  python tools/weapons/make_maw3d.py   -> counts + build/weapons-packs/maw3d-preview.png
"""
from __future__ import annotations

import math
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

import make_anchor3d as a3

SKIN = [(18, 28, 42), (28, 46, 66), (40, 66, 90), (56, 90, 114), (92, 134, 152)]
SCALES = [(58, 22, 30), (104, 42, 46), (150, 72, 68), (198, 122, 106)]
GOO = [(4, 4, 9), (9, 9, 17), (17, 18, 29)]
GOO_SHINE, TEAL = (150, 176, 190), (64, 214, 214)
WATER = [(10, 22, 44), (16, 44, 86), (24, 70, 140), (46, 112, 186)]
FOAM = [(150, 200, 224), (214, 240, 236)]
SOUL = [(58, 22, 92), (116, 62, 168), (186, 140, 226), (240, 226, 255)]
VOID = [(10, 4, 16), (28, 10, 42), (62, 20, 84), (112, 30, 96), (186, 24, 58)]
GOO_CHUNKS = [(150, 176, 190), (30, 34, 48), (10, 10, 18), (4, 4, 9)]

SEGMENTS = 6
RADII = [5.4, 4.7, 4.0, 3.2, 2.4, 1.5, 0.4]
# where "down" is for a strand on each piece while the tentacle hangs in its arch (degrees the piece leans, see REST)
REST = [-8, 6, 22, 34, 42, 40]
# the long tentacles of the outer ring (Kyle 2026-12-22: twice as wide, "actually scaling it properly"): the same thickness
# and detail, ten pieces instead of six
LONG = 10
RADII_L = [6.0, 5.6, 5.2, 4.7, 4.2, 3.7, 3.1, 2.5, 1.8, 1.1, .4]
REST_L = [-8, 2, 8, 14, 18, 20, 22, 22, 20, 16]


def _hash(*k):
    n = 0
    for q in k:
        n = (n * 1000003) ^ (int(q) * 73856093 + 19349663)
    return ((n ^ (n >> 13)) & 1023) / 1023


@lru_cache(maxsize=None)
def segment(i: int, long: bool = False):
    radii, rest, tip = (RADII_L, REST_L, LONG - 1) if long else (RADII, REST, SEGMENTS - 1)
    r0, r1 = radii[i], radii[i + 1]
    out = {}
    for y in range(-10 if i else -8, 8):                 # two px into the piece below, so a bend shows no gap
        t = (max(y, -8) + 8.5) / 16
        r = r0 + (r1 - r0) * t
        for x in range(-8, 8):
            for z in range(-8, 8):
                d = math.hypot(x + .5, z + .5)
                if d < r:
                    out[(x, y, z)] = "kskin"
                # goo wrapped round it: bands that sag
                elif d < r + 1 and i < tip and a3.noise(x * .8 + i * 31, y * 1.5 + 2 * math.sin(math.atan2(z, x) * 2), z * .8, 2.3) > (.63 if i else .52):
                    out[(x, y, z)] = "kgoo"
        # the scales up its back (+z): overlapping, points up
        if (y + 8) % 3 != 2:
            w = (1.9 if (y + 8) % 3 == 0 else 1.0) * (1 - .12 * i * 5 / tip)
            for x in range(-3, 3):
                if abs(x + .5) < w:
                    for z in range(math.floor(r) - 1, math.floor(r) + (2 if (y + 8) % 3 == 0 else 1)):
                        out[(x, y, z)] = "kscale"
    # strands hanging off it, straight down while it hangs in its arch
    lean = math.radians(sum(rest[:i + 1]))
    dy, dz = -math.cos(lean), -math.sin(lean)
    for k in range([0, 0, 2, 3, 4, 5, 5, 4, 3, 2][i] if long else [0, 2, 4, 5, 4, 2][i]):
        sx, sy = (-1 if k % 2 else 1) * (.3 + .55 * radii[i] * _hash(i, k, 1)), -6 + 12 * (k + .5) / 5
        sz = -radii[i] * .5 if i > tip / 2 else 0
        if i <= tip / 2:
            sx = math.copysign(radii[i] - .2, sx)
        length = 7 + 11 * _hash(i, k, 2)
        for q in range(int(length * 2)):
            s = q / 2
            x, y, z = sx, sy + dy * s, sz + dz * s
            key = (math.floor(x), math.floor(y), math.floor(z))
            if -23 < key[1] < 22 and -23 < key[2] < 22:
                out.setdefault(key, "kgoo")
                if s < 2.5 or s > length - 2:            # thick where it leaves the skin, a drop at the end
                    out.setdefault((key[0] + 1, key[1], key[2]), "kgoo")
    return out


@lru_cache(maxsize=None)
def goo():
    out = {}
    for x in range(-15, 15):
        for z in range(-15, 15):
            d, a = math.hypot(x + .5, z + .5), math.atan2(z + .5, x + .5)
            edge = 9.5 + 2.4 * math.sin(a * 3 + 1) + 1.8 * math.sin(a * 5 + 2.2)
            if d < edge:
                out[(x, 0, z)] = "kgoo"
                if d < 7.2 + .8 * math.sin(a * 4):       # heaped up round the tentacle
                    out[(x, 1, z)] = "kgoo"
                if d < 6.1:
                    out[(x, 2, z)] = "kgoo"
    for bx, bz, r in ((8, -3, 1.9), (-7, 5, 1.6), (-3, -8, 1.4)):   # bubbles
        for x in range(-15, 15):
            for z in range(-15, 15):
                for y in range(0, 4):
                    if math.dist((x + .5, y, z + .5), (bx, .4, bz)) < r:
                        out[(x, y, z)] = "kgoo"
    for x, z in ((13, 4), (-13, -4), (3, 13), (-9, 11)):           # splashes beside it
        for a in (0, 1):
            out[(x + a - 1, 0, z)] = "kgoo"
    return out


SWIRL_R, ARMS = 23, 4


@lru_cache(maxsize=None)
def swirl():
    out = {}
    for x in range(-SWIRL_R, SWIRL_R):
        for z in range(-SWIRL_R, SWIRL_R):
            d, a = math.hypot(x + .5, z + .5), math.atan2(z + .5, x + .5)
            if d > SWIRL_R:
                continue
            # turned by +y (a falls), the arms run inward: c > 0
            f = (ARMS * a / (2 * math.pi) + 2.1 * math.log(d + 2) + .22 * a3.noise(x, 0, z, 4)) % 1
            wide = .62 - .20 * d / SWIRL_R
            if d < 3.2:
                out[(x, 0, z)] = "wdeep"
            elif f < wide:
                foam = f < .13 and a3.noise(x, 9, z, 2) > .36
                out[(x, 0, z)] = "wfoam" if foam else "water"
                if f < .30 and d > 4:
                    out[(x, 1, z)] = "wfoam" if foam else "water"
                if f < .11 and d > 7:
                    out[(x, 2, z)] = "wfoam"
            elif a3.noise(x, 5, z, 1.2) > .80:
                out[(x, 0, z)] = "water"                 # spray between the arms
    return out


BIG = 46                                                 # the outer whirl: twice the radius of maw_swirl in the same pixels


@lru_cache(maxsize=None)
def quarter():
    """A quarter of the big whirl (x, z >= 0, shifted by -23 to fit a Java model); four of them make eight arms."""
    out = {}
    for x in range(BIG):
        for z in range(BIG):
            d, a = math.hypot(x + .5, z + .5), math.atan2(z + .5, x + .5)
            if d > BIG:
                continue
            f = (8 * a / (2 * math.pi) + 4.2 * math.log(d + 4) + .22 * a3.noise(x, 0, z, 4)) % 1
            wide = .60 - .18 * d / BIG
            put = lambda y, p: out.__setitem__((x - 23, y, z - 23), p)
            if f < wide:
                foam = f < .14 and a3.noise(x, 9, z, 2) > .36
                put(0, "wfoam" if foam else "water")
                if f < .30:
                    put(1, "wfoam" if foam else "water")
                if f < .11:
                    put(2, "wfoam")
            elif a3.noise(x, 5, z, 1.2) > .80:
                put(0, "water")
    return out


@lru_cache(maxsize=None)
def goo_piece(k: int):
    """A stretch of goo arm along z (16 px, a px over at both ends): lumpy, sagging, drops hanging off it on threads."""
    out = {}
    for z in range(-9, 9):
        fat = 2.1 + .75 * math.sin((z + 4 * k) * .8) + .5 * math.sin(z * 1.9 + k * 2)
        cx, cy = .5 * math.sin(z * .55 + k * 2), .45 * math.sin(z * .8 + k)
        for x in range(-5, 5):
            for y in range(-5, 5):
                d = math.hypot(x + .5 - cx, (y + .5 - cy) * (.85 if y < 0 else 1.1))
                if d < fat:
                    out[(x, y, z)] = "gslime"
    for i in range(3):                                   # threads with a drop at the end
        z, x = -6 + 5 * i + (k + i) % 2, -1 + (i + k) % 3
        n = 4 + int(6 * _hash(i, k, 7))
        for q in range(n):
            out.setdefault((x, -2 - q, z), "gslime")
        for dx in (0, 1):
            for dz in (0, 1):
                for dy in (0, 1):
                    out.setdefault((x + dx - 1, -2 - n - dy, z + dz), "gslime")
    return out


@lru_cache(maxsize=None)
def goo_grip():
    """Goo wrapped round whatever is caught (radius 8 px, standing): two thick coils, webbing between, drips, a fist of it
    on top where the arm comes in from +z."""
    out = {}
    for x in range(-13, 13):
        for z in range(-13, 13):
            d, a = math.hypot(x + .5, z + .5), math.atan2(z + .5, x + .5)
            for y in range(-12, 10):
                c1, c2 = 3.5 + 1.8 * math.sin(a), -3.5 + 1.8 * math.sin(a + 2.2)
                coil = min(math.hypot(d - 9, (y + .5 - c) * .9) - .5 * math.sin(a * 5 + c) for c in (c1, c2)) < 2.0
                net = 8 < d < 9.3 and c2 < y < c1 and a3.noise(x, y * .6, z, 1.8) > .62
                drip = 8.2 < d < 9.9 and c2 - 7 * _hash(int(a * 4), 3) < y < c2 and _hash(int((a + 4) * 5), 8) > .6
                fist = math.dist((x + .5, (y + .5) * 1.1, z + .5), (0, 4, 10)) < 3.6
                if coil or net or drip or fist:
                    out[(x, y, z)] = "gslime"
    return out


@lru_cache(maxsize=None)
def goo_heart():
    """The boiling heap round the anchor the arms come out of."""
    out = {}
    lumps = [(0, 0, 0, 9.5)] + [(8.5 * math.cos(i * 1.05), 0, 8.5 * math.sin(i * 1.05), 3.6 + 2.2 * _hash(i, 2)) for i in range(6)] \
        + [(4 * math.cos(i * 2.1 + .5), 6, 4 * math.sin(i * 2.1 + .5), 2.8 + 1.2 * _hash(i, 5)) for i in range(3)]
    for x in range(-16, 16):
        for z in range(-16, 16):
            for y in range(0, 12):
                if any(math.dist((x + .5, (y + .5) * 1.25, z + .5), (cx, cy, cz)) < q for cx, cy, cz, q in lumps):
                    out[(x, y, z)] = "gslime"
    return out


@lru_cache(maxsize=None)
def soul():
    out = {}
    for x in range(-5, 5):
        for y in range(-8, 5):
            for z in range(-4, 4):
                px, py, pz = x + .5, y + .5, z + .5
                if math.sqrt(px * px + (py - 1.2) ** 2 + pz * pz) < 2.7:
                    out[(x, y, z)] = "soul"
                elif py < 1:                             # the tail wavers off below
                    t = (1 - py) / 9
                    if math.hypot(px - 1.6 * math.sin(t * 5), pz) < 2.2 * (1 - t) ** .8:
                        out[(x, y, z)] = "soul"
    for z in (-3, -2, 1, 2):
        for x in (-2, 1):
            for y in (1, 2):
                if (x, y, z) in out:
                    out[(x, y, z)] = "seye"
    return out


@lru_cache(maxsize=None)
def ring():
    out = {}
    for k in range(3):                                   # torn ribbons
        for q in range(0, 190):
            t = q / 190
            a = math.radians(k * 120 + t * 92)
            h = -6 + 4.5 * k / 2 + 5 * t
            half = 1.7 * math.sin(math.pi * min(1, t * 1.15)) ** .7 if t < .87 else 0
            for b in range(-2, 3):
                if abs(b) <= half and _hash(k, q // 5, b) > .16:
                    out[(math.floor(15 * math.cos(a)), math.floor(h + b), math.floor(15 * math.sin(a)))] = "void"
    for k in range(13):                                  # cubes
        a, r, h = math.radians(k * 360 / 13 + 14 * _hash(k, 1)), 13 + 6 * _hash(k, 2), -8 + 13 * _hash(k, 3)
        s = 2 if k % 3 == 0 else 1
        for x in range(s):
            for y in range(s):
                for z in range(s):
                    out[(math.floor(r * math.cos(a)) + x, math.floor(h) + y, math.floor(r * math.sin(a)) + z)] = "vcube"
    return out


NAMES = [f"kraken_{i}" for i in range(SEGMENTS)]
for _i in range(SEGMENTS):
    a3.SHAPES[NAMES[_i]] = lru_cache(maxsize=None)(lambda i=_i: segment(i))
NAMES_L = [f"kraken_long_{i}" for i in range(LONG)]
for _i in range(LONG):
    a3.SHAPES[NAMES_L[_i]] = lru_cache(maxsize=None)(lambda i=_i: segment(i, True))
a3.SHAPES.update(maw_quarter=quarter, goo_piece_0=lambda: goo_piece(0), goo_piece_1=lambda: goo_piece(1), goo_grip=goo_grip, goo_heart=goo_heart, kraken_goo=goo, maw_swirl=swirl, soul=soul, eclipse_ring=ring)

_prev = a3.colour


def colour(vox, key, normal):
    part = vox[key]
    if part not in ("kskin", "kscale", "kgoo", "gslime", "water", "wdeep", "wfoam", "soul", "seye", "void", "vcube"):
        return _prev(vox, key, normal)
    x, y, z = key
    n = lambda sc, o=0: a3.noise(x, y, z + o, sc)
    grain = _hash(x, y, z)
    empty = sum((x + a, y + b, z + c) not in vox for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1))
    edge = max(0.0, (empty - 11) / 8)
    if part == "kskin":
        if grain > .985:
            return TEAL
        return a3._pick(SKIN, .10 + .55 * n(3.2) + .25 * edge + .12 * grain)
    if part == "kscale":
        return a3._pick(SCALES, (.12, .42, .68)[(y + 8) % 3] + .22 * grain + .12 * edge)
    if part == "kgoo":
        shine = n(2.0, 11) + .25 * edge
        if normal == "up" and grain > .955:
            return TEAL
        return GOO_SHINE if shine > .97 and grain > .45 else a3._pick(GOO, .1 + .8 * (shine - .25))
    if part == "gslime":                                 # black, wet: light lies on top of every bulge
        above = (x, y + 1, z) not in vox
        gloss = a3.noise(x * 1.3, y, z * 1.3, 2.1)
        if above and gloss > .60:
            return GOO_SHINE if grain > .45 else (96, 112, 134)
        if grain > .972:
            return TEAL
        if above or gloss > .70:
            return (44, 50, 70)
        return a3._pick([(5, 5, 11), (12, 13, 23), (24, 27, 42)], .15 + .55 * gloss + .25 * edge)
    if part == "wdeep":
        return WATER[0]
    if part == "wfoam":
        return FOAM[1] if grain + edge * .4 > .55 else FOAM[0]
    if part == "water":
        return a3._pick(WATER, .12 + .8 * (n(3.0) * .8 + .2 * grain) + (.12 if y else 0))
    if part == "seye":
        return (16, 6, 26)
    if part == "soul":
        return a3._pick(SOUL, max(0, min(.99, (y + 8) / 10.5 + .25 * (grain - .5))))
    if part == "void":
        return a3._pick(VOID, .05 + .55 * n(2.2) + .45 * max(0, edge - .55) + .18 * grain)
    return VOID[4] if grain > .62 else VOID[3] if grain > .4 else VOID[1]


a3.colour = colour

# ------------------------------------------------------------------ how a tentacle moves (= fx/KrakenPose.java)
MAW_SECONDS = 8                                          # krakens-maw.seconds; the whip lands exactly then
RISE, BACK, WHIP = 1.3, 6.75, 7.72                       # seconds: rising takes; rears back from; lashes from
#            start, blocks a piece, two phases (degrees)
TENTACLES = [(1.2, 1.60, 0, 40), (2.6, 1.30, 130, 200), (1.8, 1.75, 250, 310), (3.4, 1.40, 60, 100), (2.2, 1.60, 190, 10), (4.0, 1.25, 310, 260)]
SWAY = [3, 4, 6, 8, 10, 12]
REAR = [-20, -15, -11, -8, -4, 0]
HIT = [60, 16, 12, 8, 4, 2]
SWAY_L = [2, 3, 3, 4, 5, 6, 7, 8, 9, 10]
REAR_L = [-14, -10, -8, -6, -6, -5, -4, -3, -2, 0]
HIT_L = [58, 12, 9, 7, 5, 4, 3, 2, 1, 1]
SHORT = len(TENTACLES)                                   # the first six are the inner ring
TENTACLES += [(1.6, 1.85, 90, 20), (3.0, 1.75, 220, 150), (2.3, 1.90, 10, 280), (3.7, 1.70, 160, 60), (2.7, 1.80, 280, 330), (4.3, 1.75, 40, 190)]


def _kind(n: int):
    return (LONG, REST_L, SWAY_L, REAR_L, HIT_L) if n >= SHORT else (SEGMENTS, REST, SWAY, REAR, HIT)


def kraken_bones(n: int) -> dict:
    start, _, p1, p2 = TENTACLES[n]
    count, rest, sway, rear, hit = _kind(n)
    t = "q.life_time"
    up = f"math.sin(90 * math.clamp(({t} - {start}) / {RISE}, 0, 1))"
    down = f"math.clamp(({t} - {MAW_SECONDS + .6}) / 0.8, 0, 1)"
    w = f"math.clamp(({t} - {BACK}) / 0.8, 0, 1)"
    bones = {"root": {"position": [0, f"-{16 * count + 8} * (1 - {up} * (1 - {down}))", 0]},
             "goo": {"scale": f"math.clamp(({t} - {start - .4}) / 0.6, 0, 1) * (1 - {down})"}}
    for i in range(count):
        h = f"math.pow(math.clamp(({t} - {WHIP + .015 * i:.3f}) / 0/ 0.2, 0, 1), 3)"
        idle = f"({rest[i]} + {sway[i]} * math.sin(110 * {t} + {p1 - 50 * i}))"
        bones[f"k{i}"] = {"rotation": [f"({idle} * (1 - {w}) + {rear[i]} * {w}) * (1 - {h}) + {hit[i]} * {h}", 0,
                                       f"{round(sway[i] * .8, 1)} * math.sin(80 * {t} + {p2 - 40 * i}) * (1 - {w})"]}
    return bones


# ---- goo arms (= fx/GooFx.java + HadalGoo.java): shoot out in SHOOT s, then haul the mob in, in heaves, down to NEAR blocks
SHOOT, HAUL_AFTER, HAUL, BEAT, NEAR = .4, .6, .625, 1.6, 1.8
ARM_BLOCKS = range(2, 21)                                      # one entity for each distance (blocks) a mob is caught at


def arm_pieces(blocks: int) -> int:
    """A long arm has more pieces, not longer ones."""
    return 6 if blocks <= 10 else 12


def goo_arm(blocks: int) -> dict:
    """Bones p0.. (pieces along the arch) and grip, everything out of one Molang length: front = -z."""
    t = "q.life_time"
    tau = f"math.max(0, {t} - {HAUL_AFTER})"
    pulled = f"{HAUL} * ({tau} - {round(.7 * BEAT / (2 * math.pi), 4)} * math.sin({tau} * {round(360 / BEAT, 2)}))"
    L = f"(math.clamp({t} / {SHOOT}, 0.02, 1) * math.max({NEAR}, {blocks} - {pulled}))"
    # y over the ground (blocks) at u along the arm: from the heap up in an arch down to the mob's chest, writhing
    rise = f"(0.45 + 0.1 * {L} + 0.12 * math.sin({t} * 200))"
    y = lambda u: f"(0.8 + {round(4 * u * (1 - u), 4)} * {rise} + {round(.10 * math.sin(math.pi * u), 3)} * math.sin({t} * 330 + {round(u * 500)}))"
    bones, n = {}, arm_pieces(blocks)
    for i in range(n):
        u, a, b = (i + .5) / n, i / n, (i + 1) / n
        thick = round(1.45 - 1.1 * u + .95 * u * u, 3)   # fat at the heap, drawn thin on the way, fat again at the mob
        bones[f"p{i}"] = {
            "position": [f"{round(1.6 * math.sin(math.pi * u), 2)} * math.sin({t} * 150 + {round(u * 300)})", f"16 * {y(u)}", f"-16 * {round(u, 4)} * {L}"],
            "rotation": [f"-math.atan2({y(b)} - {y(a)}, {L} / {n})", 0, 0],   # + would lower its front
            "scale": [thick, thick, f"{L} / {n} * 1.12"]}
    bones["grip"] = {"position": [0, 14, f"-16 * {L}"], "rotation": [0, f"6 * math.sin({t} * 260)", 0],
                     "scale": [f"math.clamp(({t} - {SHOOT}) / 0.15, 0, 1)"] * 3}
    return bones


def goo_arm_geometry(ident: str, pieces: int):
    names = ["goo_piece_0", "goo_piece_1", "goo_grip"]
    size = max(a3.layout(s)[0] for s in names)
    atlas = Image.new("RGBA", (size * 3, size), (0, 0, 0, 0))
    cubes = []
    for i, s in enumerate(names):
        atlas.paste(a3.texture(s), (size * i, 0))
        c = a3.bedrock_geometry(s, "x")["minecraft:geometry"][0]["bones"][0]["cubes"]
        cubes.append([{**q, "uv": {f: {**v, "uv": [v["uv"][0] + size * i, v["uv"][1]]} for f, v in q["uv"].items()}} for q in c])
    bones = [{"name": f"p{i}", "pivot": [0, 0, 0], "cubes": cubes[i % 2]} for i in range(pieces)] + [{"name": "grip", "pivot": [0, 0, 0], "cubes": cubes[2]}]
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": atlas.width, "texture_height": atlas.height,
                        "visible_bounds_width": 44, "visible_bounds_height": 10, "visible_bounds_offset": [0, 1, 0]}, "bones": bones}]}, atlas


def kraken_geometry(ident: str, long: bool = False):
    """One model of all pieces, chained; its texture is their atlases side by side."""
    names = NAMES_L if long else NAMES
    size, count = max(a3.layout(s)[0] for s in names + ["kraken_goo"]), len(names)
    cols = 4
    atlas = Image.new("RGBA", (size * cols, size * (count // cols + 1)), (0, 0, 0, 0))
    bones = [{"name": "root", "pivot": [0, 0, 0]}]
    for k, s in enumerate(names + ["kraken_goo"]):
        ox, oy = size * (k % cols), size * (k // cols)
        atlas.paste(a3.texture(s), (ox, oy))
        g = a3.bedrock_geometry(s, "x", bone=f"k{k}", lift=16 * k + 8 if k < count else 0)["minecraft:geometry"][0]["bones"][0]
        for c in g["cubes"]:
            for f in c["uv"].values():
                f["uv"] = [f["uv"][0] + ox, f["uv"][1] + oy]
        g["pivot"] = [0, 16 * k if k < count else 0, 0]
        if k < count:
            g["parent"] = f"k{k - 1}" if k else "root"
        else:
            g["name"] = "goo"
        bones.append(g)
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": atlas.width, "texture_height": atlas.height,
                        "visible_bounds_width": 30, "visible_bounds_height": 30, "visible_bounds_offset": [0, 4, 0]},
        "bones": bones}]}, atlas


def pose(n: int, t: float):
    """Piece centres and angles of tentacle n at t, for the preview (side view: along, up, lean)."""
    start, s, p1, _ = TENTACLES[n]
    count, rest, sway, rear, hit = _kind(n)
    c01 = lambda q: max(0, min(1, q))
    up = math.sin(math.pi / 2 * c01((t - start) / RISE))
    w, lean, x, y, out = c01((t - BACK) / .8), 0, 0, -6.5 * s * (1 - up), []
    for i in range(count):
        h = c01((t - WHIP - .015 * i) / .2) ** 3
        a = ((rest[i] + sway[i] * math.sin(math.radians(110 * t + p1 - 50 * i))) * (1 - w) + rear[i] * w) * (1 - h) + hit[i] * h
        lean += math.radians(a)
        out.append((x + math.sin(lean) * s / 2, y + math.cos(lean) * s / 2, lean))
        x, y = x + math.sin(lean) * s, y + math.cos(lean) * s
    return out, (x, y)


def preview() -> Image.Image:
    """Side views of one tentacle hanging, rearing and landed (pieces drawn as sprites) + the other models."""
    px, span = 460, 46
    tiles = []
    for t in (5.0, 7.5, 8.0):
        im = Image.new("RGBA", (px * 2, px), (140, 168, 198, 255))
        k = 40                                           # px a block
        for i, (x, y, lean) in enumerate(pose(0, t)[0]):
            r = a3.render(NAMES[i], -90, 0, px, span).convert("RGBA")
            a = np.array(r)
            a[(abs(a[..., :3].astype(int) - [140, 168, 198]).sum(-1) < 6), 3] = 0
            size = int(px / (px / span) / 16 * TENTACLES[0][1] * k)
            r = Image.fromarray(a).resize((size, size), Image.NEAREST).rotate(-math.degrees(lean), Image.NEAREST)
            im.alpha_composite(r, (int(250 + x * k - size / 2), int(px - 60 - y * k - size / 2)))
        tiles.append(im.convert("RGB"))
    rest = [a3.render("kraken_long_5", 60, 10, px, 40), a3.render("kraken_goo", 20, 50, px, 34), a3.render("maw_quarter", 0, 60, px, 60),
            a3.render("soul", 25, 5, px, 18), a3.render("eclipse_ring", 20, 22, px, 46), a3.render("goo_heart", 20, 30, px, 40), a3.render("goo_grip", 20, 15, px, 36), a3.render("goo_piece_0", 60, 8, px, 24)]
    out = Image.new("RGB", (px * 8, px * 2))
    for i, t in enumerate(tiles):
        out.paste(t, (px * 2 * i, 0))
    for i, t in enumerate(rest):
        out.paste(t, (px * i, px))
    return out


if __name__ == "__main__":
    for s in NAMES + NAMES_L + ["kraken_goo", "maw_swirl", "maw_quarter", "goo_piece_0", "goo_piece_1", "goo_grip", "goo_heart", "soul", "eclipse_ring"]:
        print(s, len(a3.SHAPES[s]()), "voxels", len(a3.rects(s)), "faces, atlas", a3.layout(s)[0], "checked", a3.check_java(s))
    for n in range(len(TENTACLES)):
        print("tentacle", n, "lands", [round(q, 2) for q in pose(n, 8)[1]], "reach", round(_kind(n)[0] * TENTACLES[n][1], 1))
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "maw3d-preview.png"
    preview().save(p)
    print(p)
