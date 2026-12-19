"""See-through voxel art (Kyle 2026-12-19, second round).

  ship_bell     the Ship's Bell as a big ghostly hologram: a rusted bell from a wreck (dents, a torn hole, barnacles, weed)
  bell_yoke     the broken beam it hangs from
  bell_clapper  its clapper, swinging late
  wave_bell     a ring running out over the ground at every toll
  wave_water    the same ring in water: gentle pulses round Narashi's feet while a Big Bubble grows
  lift_line     one flowing line of light purple light, rising out of the Bubble Lift

Models are solid colours; alpha() makes the texture see-through (0..255 a part), with the hologram's scan lines.

  python tools/weapons/make_bell3d.py   -> counts + build/weapons-packs/bell3d-preview.png
"""
from __future__ import annotations

import math
from functools import lru_cache
from pathlib import Path

from PIL import Image

import make_anchor3d as a3
from make_maw3d import _hash

RUSTY = [(52, 30, 24), (92, 50, 32), (140, 80, 44), (182, 120, 74), (214, 168, 120)]
VERDIGRIS = [(34, 84, 84), (62, 136, 130), (126, 198, 186)]
WOOD = [(34, 26, 24), (58, 42, 34), (88, 64, 48)]
WEED = [(26, 62, 52), (48, 98, 74)]
PALE = (206, 240, 232)
WATER = [(132, 120, 214), (166, 170, 240), (206, 220, 255)]
LIGHT = [(170, 130, 240), (200, 170, 255), (232, 216, 255)]
BELL_TOP = 12                                            # the bell hangs from y = 12; its lip is at -12


def _radius(y):
    """Half width of the bell at y (-12 lip .. 11 crown)."""
    t = max(0.0, (11 - y) / 23)
    if t < .12:
        return 3.2 + 3.4 * math.sqrt(t / .12)
    return 6.6 + 1.6 * (t - .12) + 5.2 * max(0, (t - .55) / .45) ** 2.2


@lru_cache(maxsize=None)
def bell():
    out = {}
    for y in range(-12, 12):
        r = _radius(y + .5)
        for x in range(-15, 15):
            for z in range(-15, 15):
                d = math.hypot(x + .5, z + .5)
                wall = r - (2.0 if y > -10 else 2.8)
                if not (wall <= d < r or y >= 10 and d < r):
                    continue
                a = math.atan2(z + .5, x + .5)
                # torn open on one side, a bite out of the lip, rust holes
                if (a - .9) ** 2 / .10 + (y + 3) ** 2 / 22 < 1 + .5 * (a3.noise(x, y, z, 2) - .5):
                    continue
                if y < -8 and abs(a + 1.9) < .34 + .1 * _hash(x, z):
                    continue
                if a3.noise(x, y, z + 9, 1.9) > .86:
                    continue
                part = "bband" if y in (-8, 3, 4) else "bell"
                out[(x, y, z)] = part
        if y in (-8, 3, 4):                              # raised bands
            for x in range(-15, 15):
                for z in range(-15, 15):
                    if r <= math.hypot(x + .5, z + .5) < r + .8 and a3.noise(x, y, z, 2) < .78:
                        out[(x, y, z)] = "bband"
    for k in range(16):                                  # barnacles
        a, y = 2 * math.pi * _hash(k, 1), -11 + int(17 * _hash(k, 2))
        r = _radius(y + .5)
        out[(math.floor((r + .4) * math.cos(a)), y, math.floor((r + .4) * math.sin(a)))] = "barn"
    for k in range(5):                                   # weed hanging from the lip
        a = 2 * math.pi * _hash(k, 5)
        for q in range(2 + int(4 * _hash(k, 6))):
            key = (math.floor(11.5 * math.cos(a) + .7 * math.sin(q)), -13 - q, math.floor(11.5 * math.sin(a)))
            out[key] = "weed"
    return out


@lru_cache(maxsize=None)
def yoke():
    out = {}
    for x in range(-15, 15):
        jag = abs(x) > 12 and _hash(x, 3) > .5
        for y in range(-2, 2):
            for z in range(-2, 2):
                if not (jag and _hash(x, y, z) > .4):
                    out[(x, y, z)] = "wood"
    for x in (-5, -4, 3, 4):                             # iron straps down to the crown
        for y in range(-4, 3):
            for z in (-3, 2):
                out[(x, y, z)] = "bband"
    return out


@lru_cache(maxsize=None)
def clapper():
    out = {}
    for y in range(-16, 8):
        for x in range(-4, 4):
            for z in range(-4, 4):
                d = math.hypot(x + .5, z + .5)
                if d < 1.2 or math.dist((x + .5, y + .5, z + .5), (0, -11.5, 0)) < 3.3:
                    out[(x, y, z)] = "bband"
    return out


def _ring(part):
    out = {}
    for x in range(-24, 24):
        for z in range(-24, 24):
            d, a = math.hypot(x + .5, z + .5), math.atan2(z + .5, x + .5)
            edge = 22.2 + .7 * math.sin(a * 7)
            if edge - 1.6 < d < edge or (edge - 4.4 < d < edge - 3.3 and math.sin(a * 9 + 1) > -.2):
                out[(x, 0, z)] = part
    return out


@lru_cache(maxsize=None)
def line():
    """A wavering strand 2.4 blocks tall, thick in the middle."""
    out = {}
    for q in range(160):
        t = q / 160
        y = -19 + 38 * t
        x, z = 2.6 * math.sin(t * 2 * math.pi * 1.1), 2.0 * math.cos(t * 2 * math.pi * .9)
        r = .25 + .95 * math.sin(math.pi * t)
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if math.hypot(dx, dz) <= r:
                    out[(math.floor(x + dx), math.floor(y), math.floor(z + dz))] = "light"
    return out


a3.SHAPES.update(ship_bell=bell, bell_yoke=yoke, bell_clapper=clapper, wave_bell=lambda: _ring("wbell"),
                 wave_water=lambda: _ring("wwater"), lift_line=line)
_prev = a3.colour
PARTS = ("bell", "bband", "barn", "weed", "wood", "wbell", "wwater", "light")


def colour(vox, key, normal):
    part = vox[key]
    if part not in PARTS:
        return _prev(vox, key, normal)
    x, y, z = key
    n, grain = a3.noise(x, y, z, 3.0), _hash(x, y, z)
    if part == "bell":
        green = a3.noise(x * 1.0, y * .35, z + 40, 2.6)
        if green > .60:
            return a3._pick(VERDIGRIS, (green - .60) * 3 + .3 * grain)
        return a3._pick(RUSTY, .12 + .6 * n + .25 * grain)
    if part == "bband":
        return a3._pick(RUSTY, .45 + .4 * n + .2 * grain)
    if part == "barn":
        return PALE
    if part == "weed":
        return WEED[grain > .5]
    if part == "wood":
        return a3._pick(WOOD, .2 + .5 * a3.noise(x * .3, y * 2, z * 2, 1.6) + .3 * grain)
    if part == "wbell":
        return PALE if grain > .7 else VERDIGRIS[2]
    ramp = WATER if part == "wwater" else LIGHT
    return a3._pick(ramp, .2 + .5 * n + .35 * grain)


a3.colour = colour

ALPHA = {"ship_bell": 150, "bell_yoke": 140, "bell_clapper": 165, "wave_bell": 130, "wave_water": 95, "lift_line": 165, "maw_swirl": 102}


@lru_cache(maxsize=None)
def alpha(shape: str) -> Image.Image:
    """The see-through texture: every fourth row of the bell's world height is fainter (scan lines)."""
    im = a3.texture(shape).copy()
    size, placed = a3.layout(shape)
    for rect, (ox, oy) in placed:
        (a0, a1), (b0, b1) = rect[4], rect[5]
        for a in range(a0, a1):
            for b in range(b0, b1):
                y = a3._voxel(rect, a, b)[1]
                q = (ox + a - a0, oy + b - b0)
                k = ALPHA[shape]
                if shape.startswith(("ship", "bell")) and y % 4 == 0:
                    k = int(k * .55)
                im.putpixel(q, im.getpixel(q)[:3] + (k,))
    return im


# ------------------------------------------------------------------ Bedrock: the bell in one entity
TOLL, RINGS, SWING = 2.0, 8, 24                          # seconds between tolls, tolls, degrees (= HadalBell.java)


def bell_geometry(ident: str):
    """bell + clapper swing under the yoke; the wave runs out on the ground. Atlases side by side."""
    names = ["ship_bell", "bell_yoke", "bell_clapper", "wave_bell"]
    size = max(a3.layout(s)[0] for s in names)
    atlas = Image.new("RGBA", (size * 4, size), (0, 0, 0, 0))
    # the crown hangs 46 px over the ground (times the entity's scale)
    hang = 40
    lift = {"ship_bell": hang - BELL_TOP, "bell_yoke": hang + 2, "bell_clapper": hang - BELL_TOP, "wave_bell": 0}
    bones = []
    for i, s in enumerate(names):
        atlas.paste(alpha(s), (size * i, 0))
        g = a3.bedrock_geometry(s, "x", bone=s, lift=lift[s])["minecraft:geometry"][0]["bones"][0]
        for c in g["cubes"]:
            for f in c["uv"].values():
                f["uv"] = [f["uv"][0] + size * i, f["uv"][1]]
        g["pivot"] = [0, hang if s != "wave_bell" else 0, 0]
        bones.append(g)
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": atlas.width, "texture_height": atlas.height,
                        "visible_bounds_width": 60, "visible_bounds_height": 30, "visible_bounds_offset": [0, 4, 0]},
        "bones": bones}]}, atlas


def bell_animation() -> dict:
    t, end = "q.life_time", TOLL * RINGS
    show = f"math.sin(90 * math.clamp({t} / 0.6, 0, 1)) * (1 - math.clamp(({t} - {end}) / 0.5, 0, 1))"
    k = f"(math.mod({t} + {TOLL / 2}, {TOLL}) / {TOLL})"    # it tolls at the end of every swing: 1 s, 3 s, 5 s ...
    on = f"({t} < {TOLL / 2} ? 0 : {show})"
    return {"ship_bell": {"rotation": [f"{SWING} * math.sin({t} * {180 / TOLL})", 0, 0], "scale": show},
            "bell_yoke": {"scale": show},
            "bell_clapper": {"rotation": [f"{SWING * 1.5} * math.sin({t} * {180 / TOLL} - 35)", 0, 0], "scale": show},
            "wave_bell": {"position": [0, 1, 0], "scale": [f"(0.1 + 6 * {k}) * {on}", f"(1 - 0.8 * {k}) * {on}", f"(0.1 + 6 * {k}) * {on}"]}}


def preview() -> Image.Image:
    px = 420
    tiles = [a3.render("ship_bell", 30, 12, px, 40), a3.render("ship_bell", -60, 12, px, 40), a3.render("bell_yoke", 30, 12, px, 40),
             a3.render("wave_water", 0, 55, px, 52), a3.render("lift_line", 20, 0, px, 44)]
    out = Image.new("RGB", (px * len(tiles), px))
    for i, t in enumerate(tiles):
        out.paste(t, (px * i, 0))
    return out


if __name__ == "__main__":
    for s in ("ship_bell", "bell_yoke", "bell_clapper", "wave_bell", "wave_water", "lift_line"):
        print(s, len(a3.SHAPES[s]()), "voxels", len(a3.rects(s)), "faces, atlas", a3.layout(s)[0], "checked", a3.check_java(s))
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "bell3d-preview.png"
    preview().save(p)
    print(p)
