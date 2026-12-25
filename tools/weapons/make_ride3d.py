"""Narashi's ride bubble (her note 2026-12-22: a white bubble she sits on and flies, in the quality of the Maw's goo).

  ride_film    a hollow soap film, 26 px across (1.6 blocks): pearl white with oil-slick swirls (rose, aqua, lilac, gold)
               that run down it, thin at the top and pooled at the bottom, two glossy window reflections, a stream of small
               bubbles rising inside
  ride_foam    the wet foam nest she sits in, spilling down one side in runs with drops hanging off them, and a few
               bubbles clinging to the underside
  ride_beads   small bubbles circling it

All centred on the ball's middle, 1 voxel = 1 px. She sits SINK px into the top. Java: one item model a part, moved by
fx/RideFx.java. Bedrock: one entity, the seat itself (origin = where she sits), parts drawn from the inside out because
Bedrock doesn't sort see-through faces.

  python tools/weapons/make_ride3d.py   -> counts + build/weapons-packs/ride3d-preview.png
"""
from __future__ import annotations

import math
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

import make_anchor3d as a3
from make_maw3d import _hash

R, SINK = 13, 2.5
PEARL = [(255, 255, 255), (246, 244, 255), (232, 240, 255), (255, 240, 248)]
SLICK = {"rose": (255, 186, 222), "aqua": (170, 236, 250), "lilac": (204, 184, 255), "gold": (255, 228, 168)}
FOAM = [(176, 170, 214), (208, 204, 236), (232, 232, 250), (250, 250, 255), (255, 255, 255)]
SHAPES = ("ride_film", "ride_foam", "ride_beads")


def _ball(out, cx, cy, cz, r, part, hollow=False, keep=None):
    for x in range(math.floor(cx - r), math.ceil(cx + r) + 1):
        for y in range(math.floor(cy - r), math.ceil(cy + r) + 1):
            for z in range(math.floor(cz - r), math.ceil(cz + r) + 1):
                d = math.dist((x + .5, y + .5, z + .5), (cx, cy, cz))
                if d < r and not (hollow and d < r - 1.05) and (keep is None or keep(x, y, z)):
                    out[(x, y, z)] = part


@lru_cache(maxsize=None)
def film():
    out = {}
    for i in range(8):                                   # the stream inside, winding up from the bottom
        t = i / 7
        a = 5.2 * t + .6
        _ball(out, (2 + 4 * t) * math.cos(a), -8.5 + 15 * t, (2 + 4 * t) * math.sin(a), .75 + .75 * _hash(i, 4), "rfizz")
    for x in range(-R, R):
        for y in range(-R, R):
            for z in range(-R, R):
                d = math.dist((x + .5, y + .5, z + .5), (0, 0, 0))
                if R - 1.02 <= d < R:
                    out[(x, y, z)] = "rfilm"
    return out


@lru_cache(maxsize=None)
def foam():
    out = {}
    outside = lambda x, y, z: math.dist((x + .5, y + .5, z + .5), (0, 0, 0)) >= R - 1.6
    for i in range(14):                                  # the nest: a thin uneven ring of lumps round her seat
        a = i * 2 * math.pi / 14 + .15 * _hash(i, 9)
        r = 1.15 + 1.15 * _hash(i, 1)
        at = 6.6 + .7 * _hash(i, 2)
        _ball(out, at * math.cos(a), math.sqrt(R * R - at * at) + .1, at * math.sin(a), r, "rfoam", keep=outside)
    for x in range(-7, 7):                               # a thin wet floor in it
        for z in range(-7, 7):
            d = math.hypot(x + .5, z + .5)
            if d < 6.6:
                out.setdefault((x, math.floor(math.sqrt(R * R - d * d)), z), "rfoam")
    for k, (a, n) in enumerate(((.75, 6), (1.5, 3), (3.3, 4), (5.0, 5))):       # runs down the side, thinner and thinner
        for q in range(n):
            tilt = math.radians(36 + q * 6.6)            # from the top
            wob = a + .12 * math.sin(q * 1.3 + k)
            p = ((R + .1) * math.sin(tilt) * math.cos(wob), (R + .1) * math.cos(tilt), (R + .1) * math.sin(tilt) * math.sin(wob))
            _ball(out, *p, 1.45 - .75 * q / n + (.45 if q == n - 1 else 0), "rfoam", keep=outside)
    for a, down, r in ((.2, 152, 2.1), (1.0, 160, 1.4), (3.6, 148, 1.6)):       # small ones clinging below
        t = math.radians(down)
        _ball(out, (R + r * .5) * math.sin(t) * math.cos(a), (R + r * .5) * math.cos(t), (R + r * .5) * math.sin(t) * math.sin(a), r, "rfoam", keep=outside)
    return out


@lru_cache(maxsize=None)
def beads():
    out = {}
    for i in range(8):
        a = i * 2 * math.pi / 8 + .5 * _hash(i, 6)
        d, r = 17 + 3.4 * _hash(i, 7), (1.0, 1.9, 1.4)[i % 3] + .7 * _hash(i, 8)
        _ball(out, d * math.cos(a), -5 + 9 * _hash(i, 9), d * math.sin(a), r, "rbead", hollow=r > 1.8)
    return out


a3.SHAPES.update(ride_film=film, ride_foam=foam, ride_beads=beads)

WINDOWS = [((-.62, .34, .71), .30), ((.60, -.35, -.72), .18)]   # where light lies on the film, how big


def _window(x, y, z):
    """0 = no reflection, 1 = its soft edge, 2 = the bright pane (a rounded window with a cross bar)."""
    n = np.array([x + .5, y + .5, z + .5])
    n /= np.linalg.norm(n)
    for d, size in WINDOWS:
        d = np.array(d) / np.linalg.norm(d)
        side = np.cross((0, 1, 0), d)
        side /= np.linalg.norm(side)
        u, v = n @ side, n @ np.cross(d, side)
        if n @ d > 0 and abs(u) ** 3 + abs(v) ** 3 < size ** 3:
            return 1 if size > .2 and (abs(u + .02) < .035 or abs(v - .03) < .035) else 2
    return 0


def _swirl(x, y, z):
    """Which oil-slick colour lies here: bands bent round and pulled down the ball."""
    a = math.atan2(z + .5, x + .5)
    f = (y + .5) * .17 + 1.1 * math.sin(a * 2 + y * .16) + 2.1 * a3.noise(x, y * .8, z, 6.5) + .9 * a3.noise(x, y, z + 40, 3)
    return f % 1.0, int(f) % 4


_prev = a3.colour


def colour(vox, key, normal):
    part = vox[key]
    if not part.startswith("r") or part not in ("rfilm", "rfoam", "rfizz", "rbead"):
        return _prev(vox, key, normal)
    x, y, z = key
    grain = _hash(x, y, z)
    empty = sum((x + a, y + b, z + c) not in vox for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1))
    if part == "rfilm":
        if _window(x, y, z) == 2:
            return (255, 255, 255)
        f, band = _swirl(x, y, z)
        if f < .46:
            c, w = list(SLICK.values())[band], .80 if .10 < f < .34 else .4   # a band with paler edges
            return tuple(int(255 + (q - 255) * w) for q in c)
        return a3._pick(PEARL, grain)
    if part == "rfoam":                                  # wet: bright on top of every lump, lilac in the creases
        light = {"up": .30, "down": -.22}.get(normal, 0) + .055 * (empty - 9) + .22 * (a3.noise(x, y, z, 2.2) - .5)
        if grain > .975:
            return SLICK["aqua"]
        if grain < .02:
            return SLICK["rose"]
        return a3._pick(FOAM, max(0, min(.99, .55 + light)))
    if part == "rfizz":
        return (255, 255, 255) if normal == "up" or grain > .6 else (214, 234, 255)
    return (255, 255, 255) if normal == "up" else (list(SLICK.values())[int(grain * 4)] if grain > .5 else (236, 238, 255))


a3.colour = colour


def opacity(shape: str, key, face: str) -> int:
    x, y, z = key
    part = a3.SHAPES[shape]()[key]
    if part == "rfoam":
        return 255
    if part == "rfizz":
        return 235
    if part == "rbead":
        return 225 if face == "up" else 165
    w = _window(x, y, z)
    if w:
        return 250 if w == 2 else 120
    f, _ = _swirl(x, y, z)
    pooled = max(0, (-y - 3) / 10)                       # the soap runs down: thicker, whiter at the bottom
    k = 74 + 50 * pooled + (30 if .10 < f < .34 else 14 if f < .46 else 0)
    if grain_edge(f):
        k += 26
    return int(k)


def grain_edge(f: float) -> bool:
    return .42 < f < .46


@lru_cache(maxsize=None)
def texture(shape: str) -> Image.Image:
    im = a3.texture(shape).copy()
    _, placed = a3.layout(shape)
    for rect, (ox, oy) in placed:
        (a0, a1), (b0, b1) = rect[4], rect[5]
        for a in range(a0, a1):
            for b in range(b0, b1):
                q = (ox + a - a0, oy + b - b0)
                im.putpixel(q, im.getpixel(q)[:3] + (opacity(shape, a3._voxel(rect, a, b), rect[2]),))
    return im


# ------------------------------------------------------------------ Bedrock: the whole ball in the seat's entity
RAISE = 4                                                # px: a rider sits this much higher over a seat on Bedrock
GROW, SPIN, BEAD_SPIN = .45, 14, 40                      # seconds to swell up; degrees a second (= RideFx)


def _inside(rect) -> bool:
    """A face of the film that looks inward (seen through the near side: it must be drawn first)."""
    axis, sign, _, layer, (a0, a1), (b0, b1) = rect
    return (layer + .5) * sign < 0


def geometry(ident: str):
    size = max(a3.layout(s)[0] for s in SHAPES)
    atlas = Image.new("RGBA", (size * 3, size), (0, 0, 0, 0))
    drop = RAISE - (R - SINK)                            # the ball's middle, from where she sits
    top = [0, RAISE + SINK, 0]
    bones = [{"name": "root", "pivot": top}]
    parts = {}
    for i, s in enumerate(SHAPES):
        atlas.paste(texture(s), (size * i, 0))
        cubes = a3.bedrock_geometry(s, "x")["minecraft:geometry"][0]["bones"][0]["cubes"]
        parts[s] = []
        for (rect, _), c in zip(a3.layout(s)[1], cubes):
            c = {**c, "origin": [c["origin"][0], c["origin"][1] + drop, c["origin"][2]],
                 "uv": {f: {**v, "uv": [v["uv"][0] + size * i, v["uv"][1]]} for f, v in c["uv"].items()}}
            fizz = s == "ride_film" and a3.SHAPES[s]()[a3._voxel(rect, rect[4][0], rect[5][0])] == "rfizz"
            parts[s].append((0 if fizz else 1 if s == "ride_film" and _inside(rect) else 2, c))
    mid = [0, drop, 0]
    film_ = parts["ride_film"]
    bones += [{"name": "foam", "parent": "root", "pivot": mid, "cubes": [c for _, c in parts["ride_foam"]]},
              {"name": "film", "parent": "root", "pivot": mid, "cubes": [c for _, c in sorted(film_, key=lambda q: q[0])]},
              {"name": "beads", "parent": "root", "pivot": mid, "cubes": [c for _, c in parts["ride_beads"]]}]
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": atlas.width, "texture_height": atlas.height,
                        "visible_bounds_width": 5, "visible_bounds_height": 5, "visible_bounds_offset": [0, 0, 0]}, "bones": bones}]}, atlas


def animation() -> dict:
    """It swells up, breathes like jelly (its top, her seat, stays put), and turns; the small bubbles bob round it."""
    t = "q.life_time"
    grow = f"(q.variant == 1 ? 0 : math.min(1, 0.15 + {t} / {GROW}))"    # variant 1: only a seat (AnchorBoat)
    b = f"(0.035 * math.sin({t} * 210) + 0.015 * math.sin({t} * 470))"
    return {"root": {"scale": [f"{grow} * (1 + {b})", f"{grow} * (1 - {b})", f"{grow} * (1 + {b})"],
                     "rotation": [f"2.5 * math.sin({t} * 120)", 0, f"2.5 * math.cos({t} * 95)"]},
            "film": {"rotation": [0, f"{t} * {SPIN}", 0]}, "foam": {"rotation": [0, f"{t} * {SPIN}", 0]},
            "beads": {"rotation": [0, f"-{t} * {BEAD_SPIN}", 0], "position": [0, f"1.5 * math.sin({t} * 160)", 0]}}


# ------------------------------------------------------------------ preview: all parts, see-through, from outside in

def preview(px: int = 620, span: float = 46) -> Image.Image:
    out = Image.new("RGB", (px * 3, px))
    for n, (yaw, pitch, bg) in enumerate(((-28, 14, (112, 158, 214)), (150, 30, (112, 158, 214)), (-28, 14, (44, 52, 70)))):
        cy, sy, cp, sp = (f(math.radians(q)) for q in (yaw, pitch) for f in (math.cos, math.sin))
        M = np.array([[cy, 0, sy], [sp * sy, cp, -sp * cy], [-cp * sy, sp, cp * cy]])
        quads, k = [], px / span
        for s in SHAPES:
            tex = texture(s)
            for rect, (ox, oy) in a3.layout(s)[1]:
                axis, sign, face, layer, (a0, a1), (b0, b1) = rect
                nrm = np.zeros(3)
                nrm[axis] = sign
                if (M @ nrm)[2] <= 0:
                    continue
                u, v = a3.UV_AXES[axis]
                for a in range(a0, a1):
                    for b in range(b0, b1):
                        cs = []
                        for i, j in ((0, 0), (1, 0), (1, 1), (0, 1)):
                            p = np.zeros(3)
                            p[axis], p[u], p[v] = layer + (sign > 0), a + i, b + j
                            cs.append(M @ p)
                        quads.append((sum(c[2] for c in cs) / 4, [(px / 2 + c[0] * k, px / 2 - c[1] * k) for c in cs],
                                      tex.getpixel((ox + a - a0, oy + b - b0)), a3.SHADE[face] if s == "ride_foam" else 1))
        from PIL import ImageDraw
        im = Image.new("RGBA", (px, px), bg + (255,))
        for _, poly, c, shade in sorted(quads, key=lambda q: q[0]):
            xs, ys = [q[0] for q in poly], [q[1] for q in poly]
            x0, y0 = int(min(xs)) - 1, int(min(ys)) - 1
            lay = Image.new("RGBA", (int(max(xs)) - x0 + 2, int(max(ys)) - y0 + 2), (0, 0, 0, 0))
            ImageDraw.Draw(lay).polygon([(x - x0, y - y0) for x, y in poly], fill=tuple(int(q * (.55 + .45 * shade)) for q in c[:3]) + (c[3],))
            im.alpha_composite(lay, (max(0, x0), max(0, y0)))
        out.paste(im.convert("RGB"), (px * n, 0))
    return out


if __name__ == "__main__":
    for s in SHAPES:
        vox = a3.SHAPES[s]()
        lo, hi = [min(p[i] for p in vox) for i in range(3)], [max(p[i] for p in vox) + 1 for i in range(3)]
        assert min(lo) >= -24 and max(hi) <= 24, (s, lo, hi)      # Java's limit for a model
        print(s, len(vox), "voxels", len(a3.rects(s)), "faces, atlas", a3.layout(s)[0], "checked", a3.check_java(s), lo, hi)
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "ride3d-preview.png"
    preview().save(p)
    print(p)
