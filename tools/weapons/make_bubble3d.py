"""3D pixel bubbles for Narashi's Sunset Bubbler (Kyle 2026-12-13: "make the bubbles not 2d", like the Crescent Wave).

One shape for every bubble (stream bubbles, Barrage drops, the Big Bubble, shield / carry / trap shells): a hollow
voxel sphere. Every surface face of the voxel ball is merged into rectangles (greedy meshing) and each rectangle is a
zero-thickness plane drawn on BOTH sides, so the far half of the bubble shows through the near half like a real film.
Each rectangle gets its own spot in a texture atlas, painted texel by texel from where that texel sits on the ball:

  * sunset bands by height (amber top -> coral -> pink -> violet bottom), flowing down one step a frame (4 frames)
  * see-through film: band texels at ONE alpha level (no gradients, no blur, no glow; hard texel edges)
  * cute shine: solid near-white texels where the ball faces up-left-front (and up-left-back), a pale-gold glint
    low on the other side
  * gold (full feed, Kyle 2026-12-13 "golden glittering bubble"): the gold ramp, plus glitter texels that blink
    frame to frame

Sizes: "mote" = 6 voxels across (stream bubbles, Barrage drops), "orb" = 12 across (Big Bubble, shells). Both models
are 16 px across = 1 block at scale 1, centred on the model origin (Java [8, 8, 8], Bedrock [0, 0, 0]).

  python tools/weapons/make_bubble3d.py   -> element counts + build/weapons-packs/bubble3d-preview.png
"""
from __future__ import annotations

import io
import math
import random
from pathlib import Path

from PIL import Image

FRAMES = 4
SIZES = {"mote": 6, "orb": 12}
FILM_ALPHA = 92
SHINE_TEXELS = {6: 2, 12: 5}   # how many texels around each shine point (cute, small)
GLINT_TEXELS = {6: 1, 12: 2}
PALS = {
    "n": {"bands": [(242, 163, 58), (238, 106, 77), (224, 80, 143), (154, 76, 200)], "hi": (255, 250, 236),
          "glint": (255, 214, 110)},
    # Sunset Shimmer (round 3, Kyle 2026-12-13: "add golden glitters"): warm bands + blinking gold glitter
    "s": {"bands": [(255, 186, 64), (250, 128, 48), (236, 78, 70), (214, 70, 118)], "hi": (255, 244, 205),
          "glint": (255, 214, 110), "glitter": (255, 222, 96), "glitter_rate": 0.07},
    # foam white (round 4, Kyle 2026-12-13: Java's lift bubbles "white too, the same as the one on bedrock")
    "w": {"bands": [(255, 255, 255), (240, 236, 250), (226, 220, 242), (208, 200, 232)], "hi": (255, 255, 255),
          "glint": (214, 236, 255)},
    "g": {"bands": [(255, 232, 140), (248, 204, 84), (232, 168, 48), (196, 128, 30)], "hi": (255, 253, 232),
          "glint": (255, 255, 255), "glitter": (255, 251, 214)},
}
SHINES = [(-0.45, 0.62, 0.64), (-0.45, 0.62, -0.64)]   # up-left-front / up-left-back (normalised below)
GLINT = (0.55, -0.45, 0.7)


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def _norm(v):
    l = math.sqrt(sum(c * c for c in v))
    return tuple(c / l for c in v)


def voxels(d: int) -> set[tuple[int, int, int]]:
    c, r = d / 2, d / 2
    return {(x, y, z) for x in range(d) for y in range(d) for z in range(d)
            if (x + 0.5 - c) ** 2 + (y + 0.5 - c) ** 2 + (z + 0.5 - c) ** 2 <= r * r}


# axis, sign, face name (Java / Bedrock: north = -z, south = +z, west = -x, east = +x, down = -y, up = +y)
DIRS = [(0, 1, "east"), (0, -1, "west"), (1, 1, "up"), (1, -1, "down"), (2, 1, "south"), (2, -1, "north")]
OPP = {"east": "west", "west": "east", "up": "down", "down": "up", "south": "north", "north": "south"}


def rects(d: int):
    """Greedy-merged surface rectangles: (axis, sign, face, plane, (a0, a1), (b0, b1)) with a, b the other two axes."""
    vox = voxels(d)
    out = []
    for axis, sign, face in DIRS:
        u, v = [k for k in range(3) if k != axis]
        for layer in range(d):
            mask = set()
            for p in vox:
                if p[axis] != layer:
                    continue
                n = list(p)
                n[axis] += sign
                if tuple(n) not in vox:
                    mask.add((p[u], p[v]))
            while mask:
                a0, b0 = min(mask)
                a1 = a0 + 1
                while (a1, b0) in mask:
                    a1 += 1
                b1 = b0 + 1
                while all((a, b1) in mask for a in range(a0, a1)):
                    b1 += 1
                for a in range(a0, a1):
                    for b in range(b0, b1):
                        mask.discard((a, b))
                plane = layer + (1 if sign > 0 else 0)
                out.append((axis, sign, face, plane, (a0, a1), (b0, b1)))
    return out


def layout(d: int):
    """Atlas placement for each rectangle (shelf packing). Returns (size, [(rect, (x, y))])."""
    rs = rects(d)
    order = sorted(range(len(rs)), key=lambda i: -(rs[i][5][1] - rs[i][5][0]))
    for size in (16, 24, 32, 48, 64):
        x = y = shelf = 0
        placed = {}
        ok = True
        for i in order:
            w = rs[i][4][1] - rs[i][4][0]
            h = rs[i][5][1] - rs[i][5][0]
            if x + w > size:
                x, y, shelf = 0, y + shelf, 0
            if y + h > size:
                ok = False
                break
            placed[i] = (x, y)
            x += w
            shelf = max(shelf, h)
        if ok:
            return size, [(rs[i], placed[i]) for i in range(len(rs))]
    raise SystemExit(f"atlas too small for d={d}")


def _texel_pos(rect, i, j):
    """Centre of texel (i along a, j along b) of a rectangle, in voxel units."""
    axis, sign, face, plane, (a0, a1), (b0, b1) = rect
    u, v = [k for k in range(3) if k != axis]
    p = [0.0, 0.0, 0.0]
    p[axis] = plane
    p[u] = a0 + i + 0.5
    p[v] = b0 + j + 0.5
    return p


def _texels(d: int):
    """Every texel of the atlas: (x, y, rect, outward normal, row from the top)."""
    size, placed = layout(d)
    c = d / 2
    out = []
    for rect, (ox, oy) in placed:
        (a0, a1), (b0, b1) = rect[4], rect[5]
        for i in range(a1 - a0):
            for j in range(b1 - b0):
                p = _texel_pos(rect, i, j)
                out.append((ox + i, oy + j, _norm((p[0] - c, p[1] - c, p[2] - c)), int(d - p[1])))
    return size, out


def _brightest(texels, direction, k):
    """The k texels whose surface faces {@code direction} most (the outer faces only)."""
    ranked = sorted(texels, key=lambda t: -sum(a * b for a, b in zip(t[2], direction)))
    return {(t[0], t[1]) for t in ranked[:k]}


def atlas(d: int, pal: str, frame: int) -> Image.Image:
    size, texels = _texels(d)
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    spec = PALS[pal]
    shine = set()
    for s_dir in SHINES:
        shine |= _brightest(texels, _norm(s_dir), SHINE_TEXELS[d])
    glint = _brightest(texels, _norm(GLINT), GLINT_TEXELS[d])
    rng = random.Random(1000 * d + 17 * frame + ord(pal))
    band_h = max(1, d // 6)
    for x, y, n, row in texels:
        band = ((row + band_h * frame) // band_h) % 4
        col = spec["bands"][band] + (FILM_ALPHA,)
        if (x, y) in shine:
            col = spec["hi"] + (255,)
        elif (x, y) in glint:
            col = spec["glint"] + (255,)
        elif "glitter" in spec and rng.random() < spec.get("glitter_rate", 0.09):
            col = spec["glitter"] + (255,)
        im.putpixel((x, y), col)
    return im


def strip(d: int, pal: str) -> Image.Image:
    """Java: the frames stacked vertically (an animated texture)."""
    size = layout(d)[0]
    out = Image.new("RGBA", (size, size * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        out.paste(atlas(d, pal, f), (0, f * size))
    return out


def _uv_corners(rect, ox, oy):
    (a0, a1), (b0, b1) = rect[4], rect[5]
    return ox, oy, ox + (a1 - a0), oy + (b1 - b0)


def java_elements(d: int, tex: str = "#b") -> list[dict]:
    """Item model elements: 16 px ball centred on [8, 8, 8]; each plane has its outer and inner face."""
    size, placed = layout(d)
    s = 16 / d
    k = 16 / size
    els = []
    for rect, (ox, oy) in placed:
        axis, sign, face, plane, (a0, a1), (b0, b1) = rect
        u, v = [q for q in range(3) if q != axis]
        lo, hi = [0.0] * 3, [0.0] * 3
        lo[axis] = hi[axis] = round(plane * s, 4)
        lo[u], hi[u] = round(a0 * s, 4), round(a1 * s, 4)
        lo[v], hi[v] = round(b0 * s, 4), round(b1 * s, 4)
        x0, y0, x1, y1 = _uv_corners(rect, ox, oy)
        uv = [round(x0 * k, 4), round(y0 * k, 4), round(x1 * k, 4), round(y1 * k, 4)]
        mirror = [uv[2], uv[1], uv[0], uv[3]]
        els.append({"from": lo, "to": hi, "shade_direction_override": "up", "light_emission": 15,   # "shade" does nothing for items since 26.x: grey undersides
                    "faces": {face: {"uv": uv, "texture": tex}, OPP[face]: {"uv": mirror, "texture": tex}}})
    return els


def bedrock_geometry(d: int, ident: str) -> dict:
    """Bedrock geometry: zero-thickness cubes centred on the entity origin, both faces UV-mapped into the atlas."""
    size, placed = layout(d)
    s = 16 / d
    cubes = []
    for rect, (ox, oy) in placed:
        axis, sign, face, plane, (a0, a1), (b0, b1) = rect
        u, v = [q for q in range(3) if q != axis]
        origin, sz = [0.0] * 3, [0.0] * 3
        origin[axis] = round(plane * s - 8, 4)
        origin[u] = round(a0 * s - 8, 4)
        origin[v] = round(b0 * s - 8, 4)
        sz[u] = round((a1 - a0) * s, 4)
        sz[v] = round((b1 - b0) * s, 4)
        # Bedrock's x runs the other way to Java's: mirror x so the shine sits on the same side
        if axis != 0:
            origin[0] = round(-(origin[0] + sz[0]), 4)
        else:
            origin[0] = round(-origin[0], 4)
        fx = {"east": "west", "west": "east"}.get(face, face)
        w, h = a1 - a0, b1 - b0
        face_uv = {"uv": [ox, oy], "uv_size": [w, h]}
        cubes.append({"origin": origin, "size": sz, "uv": {fx: face_uv, OPP[fx]: dict(face_uv)}})
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": size, "texture_height": size,
                        "visible_bounds_width": 3, "visible_bounds_height": 3, "visible_bounds_offset": [0, 0, 0]},
        "bones": [{"name": "ball", "pivot": [0, 0, 0], "cubes": cubes}]}]}


def preview(out: Path):
    tiles = []
    for name, d in SIZES.items():
        for pal in PALS:
            tiles.append(strip(d, pal))
    w = sum(t.width for t in tiles) + 4 * len(tiles)
    h = max(t.height for t in tiles)
    im = Image.new("RGBA", (w, h), (40, 40, 48, 255))
    x = 0
    for t in tiles:
        im.alpha_composite(t, (x, 0))
        x += t.width + 4
    im = im.resize((im.width * 8, im.height * 8), Image.NEAREST)
    out.parent.mkdir(parents=True, exist_ok=True)
    im.save(out)


if __name__ == "__main__":
    for name, d in SIZES.items():
        size, placed = layout(d)
        print(f"{name}: d={d}, {len(placed)} planes, atlas {size}x{size}")
    preview(Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "bubble3d-preview.png")
    print("preview written")
