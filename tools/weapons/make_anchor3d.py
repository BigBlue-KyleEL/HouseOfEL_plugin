"""Kyle's Hadal Knell as a real 3D anchor (Kyle 2026-12-14: "very flat ... I want it rusted ... chunky at the bottom
part ... as big as the character"; his references: MC 3D Assets/Hadal Knell References (Kyle 2026-12-14)).

The anchor is sculpted as a solid voxel shape (1 voxel = 1 px, 34 px tall = a little over 2 blocks at scale 1): heavy
ring, stock with pointed ends, a shank that thickens downward, a deep V crown, thick arms curving up into spade flukes,
and a chain wound round the shank. Every visible face is merged into rectangles (greedy meshing), each with its own
spot in a texture atlas painted from where the texel sits on the anchor: pitted dark iron, rust that runs down from
edges and pools at the crown, worn bright edges. Hard pixels, no glow (Style Guide).

Axes: x = across the arms, y = up (ring on top), z = thickness. Centred on the origin.

  anchor_*   the anchor (item in hand, thrown, stuck)
  chain_*    one block of chain (two links), along y: the line between the anchor and Kyle
  ring_*     two turns of chain round a mob the line has caught
  grip_*     a short loop of chain: what is in his hand while the anchor is out
  icon()     32 x 32 front view of the same model (inventory icon)

  python tools/weapons/make_anchor3d.py   -> counts + build/weapons-packs/anchor3d-preview.png
"""
from __future__ import annotations

import io
import math
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

IRON = [(24, 24, 28), (40, 41, 46), (58, 60, 66), (80, 83, 88), (112, 115, 118)]        # pits .. worn edge
RUST = [(42, 24, 18), (70, 37, 23), (101, 52, 29), (134, 71, 36), (171, 102, 56)]       # deep .. flaky bright
CHAIN = [(38, 33, 31), (68, 57, 50), (102, 84, 70), (142, 121, 100)]
RUST_CHUNKS = [(160, 82, 38), (124, 58, 28), (80, 83, 88), (46, 22, 14)]


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG", optimize=True)
    return b.getvalue()


# ------------------------------------------------------------------ smooth 3D noise

_G = np.random.default_rng(20261214).random((24, 24, 24))


def noise(x, y, z, scale):
    x, y, z = x / scale + 100, y / scale + 100, z / scale + 100
    xi, yi, zi = int(math.floor(x)), int(math.floor(y)), int(math.floor(z))
    fx, fy, fz = x - xi, y - yi, z - zi
    fx, fy, fz = (f * f * (3 - 2 * f) for f in (fx, fy, fz))
    v = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (fx if dx else 1 - fx) * (fy if dy else 1 - fy) * (fz if dz else 1 - fz)
                v += w * _G[(xi + dx) % 24, (yi + dy) % 24, (zi + dz) % 24]
    return v


# ------------------------------------------------------------------ the shapes: {(x, y, z): part}

def _solid(fn, bx, by, bz):
    out = {}
    for x in range(-bx, bx):
        for y in range(-by, by):
            for z in range(-bz, bz):
                part = fn(x + 0.5, y + 0.5, z + 0.5)
                if part:
                    out[(x, y, z)] = part
    return out


def _anchor_at(x, y, z):
    ax, az = abs(x), abs(z)
    # ring (shackle) at the top, lying across the plane like a real one
    r = math.hypot(x, y - 14)
    if 2.1 <= r <= 4.1 and az < 1.2:
        return "iron"
    # collar the ring goes through
    if ax < 2.7 and 5.8 < y < 11.2 and az < 2.7:
        return "iron"
    # stock: a round bar with bands and pointed ends
    if ax < 7 and math.hypot(y - 8.2, z) < 1.9:
        return "iron"
    if 4.4 < ax < 6.2 and math.hypot(y - 8.2, z) < 2.6:
        return "iron"
    if 7 <= ax < 10.6 and math.hypot(y - 8.2, z) < 2.9 * (10.6 - ax) / 3.6 + 0.3:
        return "iron"
    # shank: thickens all the way down
    if -12 < y < 10:
        t = (10 - y) / 22
        if ax < 1.7 + 1.5 * t and az < 1.6 + 1.5 * t:
            return "iron"
    # arms: a deep crescent, thickest at the crown, drawn down to a point under the shank (the V keel)
    # centre line: circle of radius 12.5 around (0, -2.5); thickness shrinks toward the tips
    cx, cy, R = 0.0, -2.8, 12.0
    ang = math.atan2(ax - cx, -(y - cy))                 # 0 = straight down, 90 deg = sideways
    if 0 <= ang <= math.radians(84):
        t = ang / math.radians(84)
        rr = math.hypot(ax, y - cy)
        half = 3.9 * (1 - t) ** 0.8 + 1.7
        keel = 2.6 * max(0.0, 1 - ax / 8.0)              # the crown's point
        if R - half <= rr <= R + half * 0.75 + keel and az < 3.9 * (1 - t) + 1.7 + (0.0 if rr < R else -0.5):
            return "iron"
    # flukes: big arrowheads on the arm tips, pointing up and a little out, barbs on both sides (reference 1)
    fy = y - 4.4                                         # 0 = the point
    if -10.5 < fy < 0.3:
        mid = 13.2 + 0.22 * (fy + 7)
        d = -fy
        w = 0.45 + 0.52 * d if d < 7.5 else 4.35 * (10.5 - d) / 3.0        # widens to the barbs, then cuts back in
        dx = ax - mid
        if abs(dx) < w and az < 0.9 + 0.34 * min(d, 7.5) - 0.25 * abs(dx):
            return "iron"
    return None


def _links(path, size=1.35, wire=0.62, every=2.5):
    """Chain links along a list of 3D points: alternately face-on and edge-on ovals."""
    pts = [np.array(p, float) for p in path]
    seg, total = [], 0.0
    for a, b in zip(pts, pts[1:]):
        d = float(np.linalg.norm(b - a))
        seg.append((total, d, a, (b - a) / max(d, 1e-6)))
        total += d
    out = []
    n = int(total / every) + 1
    for i in range(n):
        s = min(total - 1e-6, i * every)
        st = max((q for q in seg if q[0] <= s), key=lambda q: q[0])
        c, t = st[2] + st[3] * (s - st[0]), st[3]
        ref = np.array([0.0, 0.0, 1.0]) if abs(t[2]) < 0.8 else np.array([0.0, 1.0, 0.0])
        u = np.cross(t, ref)
        u /= np.linalg.norm(u)
        v = np.cross(t, u)
        side = u if i % 2 == 0 else v
        flat = v if i % 2 == 0 else u
        out.append((c, t, side, flat, size, wire))
    return out


def _in_links(links, p):
    for c, t, side, flat, size, wire in links:
        d = p - c
        along, across, off = d @ t, d @ side, d @ flat
        if abs(off) > wire or abs(along) > size + 0.9:
            continue
        q = math.hypot(along / 1.45, across)
        if size - wire <= q <= size + wire * 0.6:
            return True
    return False


@lru_cache(maxsize=None)
def anchor_voxels():
    vox = _solid(_anchor_at, 19, 22, 7)
    # the chain: from the ring, over the stock, round the shank and hanging off the left arm (reference 1)
    path = [(2.6, 12.0, 2.0), (3.6, 9.0, 3.4), (3.4, 4.6, 3.2), (0.4, 1.6, 3.8), (-3.4, -0.8, 2.8), (-4.2, -2.0, -1.0),
            (-1.2, -3.2, -4.6), (3.4, -4.4, -3.2), (4.6, -5.6, 1.0), (4.0, -9.5, 5.6)]
    links = _links(path, size=1.25, wire=0.55, every=2.9)
    for x in range(-8, 8):
        for y in range(-14, 15):
            for z in range(-7, 7):
                if (x, y, z) not in vox and _in_links(links, np.array([x + 0.5, y + 0.5, z + 0.5])):
                    vox[(x, y, z)] = "chain"
    return vox


@lru_cache(maxsize=None)
def chain_voxels():
    """16 px of chain along y, tiling end to end: 4 links."""
    out = {}
    for i in range(4):
        cy = -6 + i * 4
        for a in range(-2, 2):
            for b in range(-3, 3):
                p, q = a + 0.5, b + 0.5
                if not 1.0 < math.hypot(p, q / 1.5) < 2.2:
                    continue
                for w in (-1, 0):
                    key = (a, cy + b, w) if i % 2 == 0 else (w, cy + b, a)
                    if -8 <= key[1] < 8:
                        out[key] = "chain"
    return out


@lru_cache(maxsize=None)
def grip_voxels():
    """What he holds while the anchor is out: a loop of chain round the fist with a hanging end."""
    loop = [(5 * math.cos(a), 1 + 4 * math.sin(a), 1.2 * math.sin(2 * a)) for a in np.linspace(0, 2 * math.pi, 14)]
    links = _links(loop, every=2.7) + _links([(0, -3, 0), (0.6, -8, 0.4), (0, -13, 0)], every=2.7)
    out = {}
    for x in range(-8, 8):
        for y in range(-16, 8):
            for z in range(-4, 4):
                if _in_links(links, np.array([x + 0.5, y + 0.5, z + 0.5])):
                    out[(x, y, z)] = "chain"
    return out


@lru_cache(maxsize=None)
def ring_voxels():
    """Two turns of chain lying round something (a mob the chain has looped): radius 9 px, round y."""
    path = [(9 * math.cos(a), -3 + 6 * a / (4 * math.pi) + 0.8 * math.sin(a * 1.5), 9 * math.sin(a)) for a in np.linspace(0, 4 * math.pi, 49)]
    links = _links(path, size=1.3, wire=0.6, every=2.7)
    out = {}
    for x in range(-13, 13):
        for y in range(-7, 7):
            for z in range(-13, 13):
                if 6 < math.hypot(x + 0.5, z + 0.5) < 12.5 and _in_links(links, np.array([x + 0.5, y + 0.5, z + 0.5])):
                    out[(x, y, z)] = "chain"
    return out


SHAPES = {"anchor": anchor_voxels, "chain": chain_voxels, "grip": grip_voxels, "ring": ring_voxels}

# ------------------------------------------------------------------ paint


def _pick(ramp, v):
    return ramp[max(0, min(len(ramp) - 1, int(v * len(ramp))))]


def colour(vox, vkey, normal):
    x, y, z = vkey
    part = vox[vkey]
    big = 0.55 * noise(x, y, z, 5.0) + 0.45 * noise(x, y, z + 70, 2.6)
    fine = noise(x * 1.0, y * 1.0, z * 1.0 + 50, 1.6)
    grain = (hash((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 255) / 255
    # edge wear: how many of the 26 neighbours are empty (a convex edge has many)
    empty = sum((x + a, y + b, z + c) not in vox for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1))
    edge = max(0.0, (empty - 11) / 8)
    if part == "chain":
        return _pick(CHAIN, 0.30 + 0.35 * fine + 0.3 * edge + 0.15 * grain - 0.1)
    # rust: patches, streaks running down under the stock and flukes, heavy at the crown
    streak = noise(x * 1.0, y * 0.18, z * 1.0 + 20, 1.5)
    crown = max(0.0, min(1.0, (-8 - y) / 10))
    rust = 0.50 * big + 0.28 * streak + 0.22 * fine + 0.07 * crown - 0.08 * max(0.0, edge - 0.5)
    if rust > 0.515:
        return _pick(RUST, 0.02 + (rust - 0.515) * 2.2 + 0.40 * fine + 0.24 * grain + 0.20 * edge)
    v = 0.12 + 0.42 * fine + 0.18 * grain + 0.40 * edge
    if grain < 0.07:
        v = 0                                            # a pit
    return _pick(IRON, v)


# ------------------------------------------------------------------ mesh

# texture axes (u, v) of a face on each axis: side faces always keep y as v, so nothing needs turning
UV_AXES = {0: (2, 1), 1: (0, 2), 2: (0, 1)}
DIRS = [(0, 1, "east"), (0, -1, "west"), (1, 1, "up"), (1, -1, "down"), (2, 1, "south"), (2, -1, "north")]


@lru_cache(maxsize=None)
def rects(shape: str):
    vox = SHAPES[shape]()
    out = []
    for axis, sign, face in DIRS:
        u, v = UV_AXES[axis]
        layers = {}
        for p in vox:
            n = list(p)
            n[axis] += sign
            if tuple(n) not in vox:
                layers.setdefault(p[axis], set()).add((p[u], p[v]))
        for layer, mask in sorted(layers.items()):
            while mask:
                a0, b0 = min(mask)
                a1 = a0 + 1
                while (a1, b0) in mask:
                    a1 += 1
                b1 = b0 + 1
                while all((a, b1) in mask for a in range(a0, a1)):
                    b1 += 1
                mask -= {(a, b) for a in range(a0, a1) for b in range(b0, b1)}
                out.append((axis, sign, face, layer, (a0, a1), (b0, b1)))
    return out


@lru_cache(maxsize=None)
def layout(shape: str):
    rs = rects(shape)
    order = sorted(range(len(rs)), key=lambda i: (-(rs[i][5][1] - rs[i][5][0]), -(rs[i][4][1] - rs[i][4][0])))
    for size in (16, 32, 64, 128, 256):
        x = y = shelf = 0
        placed, ok = {}, True
        for i in order:
            w, h = rs[i][4][1] - rs[i][4][0], rs[i][5][1] - rs[i][5][0]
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
    raise SystemExit(f"{shape}: atlas too small")


def _voxel(rect, a, b):
    axis, _, _, layer = rect[:4]
    u, v = UV_AXES[axis]
    p = [0, 0, 0]
    p[axis], p[u], p[v] = layer, a, b
    return tuple(p)


@lru_cache(maxsize=None)
def texture(shape: str) -> Image.Image:
    size, placed = layout(shape)
    vox = SHAPES[shape]()
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for rect, (ox, oy) in placed:
        (a0, a1), (b0, b1) = rect[4], rect[5]
        for a in range(a0, a1):
            for b in range(b0, b1):
                im.putpixel((ox + a - a0, oy + b - b0), colour(vox, _voxel(rect, a, b), rect[2]) + (255,))
    return im


def _java_uv(face, u0, v0, u1, v1):
    """uv [left, top, right, bottom] as Java reads them for each face (checked by check_java)."""
    return {"south": [u0, v1, u1, v0], "north": [u1, v1, u0, v0], "west": [u0, v1, u1, v0], "east": [u1, v1, u0, v0],
            "up": [u0, v0, u1, v1], "down": [u0, v1, u1, v0]}[face]


def java_elements(shape: str, tex: str = "#a") -> list[dict]:
    size, placed = layout(shape)
    k = 16 / size
    els = []
    for rect, (ox, oy) in placed:
        axis, sign, face, layer, (a0, a1), (b0, b1) = rect
        u, v = UV_AXES[axis]
        lo, hi = [0.0] * 3, [0.0] * 3
        lo[axis] = hi[axis] = 8 + layer + (1 if sign > 0 else 0)
        lo[u], hi[u], lo[v], hi[v] = 8 + a0, 8 + a1, 8 + b0, 8 + b1
        u0, v0, u1, v1 = ox * k, oy * k, (ox + a1 - a0) * k, (oy + b1 - b0) * k
        f = {"uv": [round(q, 5) for q in _java_uv(face, u0, v0, u1, v1)], "texture": tex}
        els.append({"from": lo, "to": hi, "faces": {face: f}})
    return els


def bedrock_geometry(shape: str, ident: str, bone: str = "anchor", bone_extra: dict | None = None, lift: float = 0,
                     hand: dict | None = None) -> dict:
    """Zero-thickness cubes, one visible face each, centred on the bone's pivot. Bedrock's x runs the other way."""
    size, placed = layout(shape)
    cubes = []
    for rect, (ox, oy) in placed:
        axis, sign, face, layer, (a0, a1), (b0, b1) = rect
        u, v = UV_AXES[axis]
        o, s = [0.0] * 3, [0.0] * 3
        o[axis] = layer + (1 if sign > 0 else 0)
        o[u], s[u], o[v], s[v] = a0, a1 - a0, b0, b1 - b0
        o[0] = -(o[0] + s[0])
        o[1] += lift
        fx = {"east": "west", "west": "east"}.get(face, face)
        w, h = a1 - a0, b1 - b0
        uv = {"uv": [ox, oy], "uv_size": [w, h]}
        if axis != 1:                                    # side faces: v falls as y rises; u runs left to right
            uv = {"uv": [ox, oy + h], "uv_size": [w, -h]} if face in ("north", "east") else \
                 {"uv": [ox + w, oy + h], "uv_size": [-w, -h]}
        cubes.append({"origin": o, "size": s, "uv": {fx: uv}})
    b = {"name": bone, "pivot": [0, lift, 0], "cubes": cubes}
    b.update(bone_extra or {})
    bones = [b]
    if hand is not None:
        # held: "hand" is bound to his fist (geometry point 0, 24, 0 = the fist, like the scythe); the model hangs off it
        # turned on edge, its point hand["grip"] in the fist, hand["out"] px away from his leg
        b.update({"name": "model", "parent": "hand", "rotation": [0, 90, 0]})
        for c in cubes:
            c["origin"] = [c["origin"][0], round(c["origin"][1] + 24 - hand["grip"], 3), round(c["origin"][2] + hand["out"], 3)]
        b["pivot"] = [0, 24, 0]
        bones = [{"name": "hand", "pivot": [0, 24, 0],
                  "binding": "q.item_slot_to_bone_name(c.item_slot)"}, b]
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": size, "texture_height": size,
                        "visible_bounds_width": 6, "visible_bounds_height": 6, "visible_bounds_offset": [0, 1, 0]},
        "bones": bones}]}


def check_java(shape: str) -> int:
    """Re-derives, from Minecraft's own corner order (FaceInfo / BlockElementFace), which texel lands on each voxel face
    and compares it with the colour painted for it. @return faces checked; raises on a mismatch."""
    first = {"down": (0, 0, 1), "up": (0, 1, 0), "north": (1, 1, 0), "south": (0, 1, 1), "west": (0, 1, 0), "east": (1, 1, 1)}
    vox, tex, size = SHAPES[shape](), texture(shape), layout(shape)[0]
    n = 0
    for e in java_elements(shape):
        (face, f), = e["faces"].items()
        axis = {"east": 0, "west": 0, "up": 1, "down": 1}.get(face, 2)
        ua, va = UV_AXES[axis]
        sign = 1 if face in ("east", "up", "south") else -1
        l, t, r, b = f["uv"]
        top_left = first[face]                           # 0 = the low end of that axis, 1 = the high end
        for a in range(int(e["from"][ua]), int(e["to"][ua])):
            for c in range(int(e["from"][va]), int(e["to"][va])):
                fu = (a + 0.5 - e["from"][ua]) / (e["to"][ua] - e["from"][ua])
                fv = (c + 0.5 - e["from"][va]) / (e["to"][va] - e["from"][va])
                fu, fv = (1 - fu if top_left[ua] else fu), (1 - fv if top_left[va] else fv)
                px = tex.getpixel((int((l + (r - l) * fu) * size / 16), int((t + (b - t) * fv) * size / 16)))
                key = [0, 0, 0]
                key[ua], key[va], key[axis] = a - 8, c - 8, int(e["from"][axis]) - 8 - (1 if sign > 0 else 0)
                assert px[:3] == tuple(colour(vox, tuple(key), face)), (shape, face, key)
                n += 1
    return n


def icon(shape: str = "anchor", size: int = 32) -> Image.Image:
    """Front view of the model, shaded by depth, outlined: the inventory icon."""
    vox = SHAPES[shape]()
    front = {}
    for (x, y, z) in vox:
        if (x, y) not in front or z > front[(x, y)]:
            front[(x, y)] = z
    xs, ys = [p[0] for p in front], [p[1] for p in front]
    w, h = max(xs) - min(xs) + 1, max(ys) - min(ys) + 1
    full = Image.new("RGBA", (w + 2, h + 2), (0, 0, 0, 0))
    zmax = max(front.values())
    for (x, y), z in front.items():
        c = colour(vox, (x, y, z), "south")
        k = 0.72 + 0.28 * max(0, z + 1) / (zmax + 1)
        full.putpixel((x - min(xs) + 1, max(ys) - y + 1), tuple(int(q * k) for q in c) + (255,))
    side = max(full.size)
    sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    sq.paste(full, ((side - full.width) // 2, (side - full.height) // 2))
    return sq.resize((size, size), Image.NEAREST)


# ------------------------------------------------------------------ how it is held (Java item model "display")
# In the hand (third person) Minecraft's axes are x = his right, y = forward, z = up, origin in the fist; the arm hangs
# 18 degrees forward with an item in it. Rotation [tilt, 90, 0]: the anchor stands on edge (one fluke down, one up) with
# the ring in his fist and the crown trailing 2 blocks behind him at ground height: dragged along his side.
HOLD_SCALE = 0.8


def _hold(grip_y: float, tilt: float, scale: float, out: float = 2.5, turn: float = 90) -> dict:
    """The point (0, grip_y, 0) of the anchor sits in the fist."""
    t, g = math.radians(tilt), grip_y * scale
    return {"rotation": [tilt, turn, 0], "translation": [out, round(-g * math.cos(t), 3), round(-g * math.sin(t), 3)],
            "scale": [scale] * 3}


DISPLAY = {
    "anchor": {
        "thirdperson_righthand": _hold(14, -22, HOLD_SCALE),
        "firstperson_righthand": {'rotation': [-177.01, 16.52, 173.55], 'translation': [5.23, -0.54, -8.08], 'scale': [0.648, 0.648, 0.648]},   # as the client mod's first person stands (hadal_clips/build_first.py, "ready"), for those without the mod (Kyle 2026-12-26)
        "ground": {"rotation": [0, 0, 0], "translation": [0, 6, 0], "scale": [0.5] * 3},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0.8, 0], "scale": [0.4] * 3},
        "head": {"rotation": [0, 0, 0], "translation": [0, 14, 0], "scale": [0.5] * 3}},
    # heaved overhead while he holds right click (the trident's raised arm): gripped at the middle, crown to the front
    "heave": {
        "thirdperson_righthand": _hold(0, 2, HOLD_SCALE, out=0.5),
        "firstperson_righthand": {'rotation': [22.85, -38.13, -144.08], 'translation': [6.19, 13.24, -8.14], 'scale': [0.6, 0.6, 0.6]}},   # solved inside the trident's raised-arm transform
    "grip": {
        "thirdperson_righthand": _hold(1, 70, 0.75, out=0.5),
        "firstperson_righthand": {"rotation": [0, -35, 0], "translation": [1.5, 1.5, -1], "scale": [0.62] * 3}},
}


def display(name: str) -> dict:
    d = {k: dict(v) for k, v in DISPLAY[name].items()}
    for hand in ("thirdperson", "firstperson"):
        d[f"{hand}_lefthand"] = dict(d[f"{hand}_righthand"])       # Minecraft mirrors it itself
    return d


# ------------------------------------------------------------------ preview (software render, orthographic)

SHADE = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "east": 0.62, "west": 0.62}


def render(shape: str, yaw: float, pitch: float, px: int = 360, span: float = 42) -> Image.Image:
    vox = SHAPES[shape]()
    cy, sy, cp, sp = (f(math.radians(q)) for q in (yaw, pitch) for f in (math.cos, math.sin))
    R = np.array([[cy, 0, sy], [sp * sy, cp, -sp * cy], [-cp * sy, sp, cp * cy]])
    img = np.zeros((px, px, 3)) + np.array([0.55, 0.66, 0.78])
    zb = np.full((px, px), -1e9)
    k = px / span
    for axis, sign, face, layer, (a0, a1), (b0, b1) in rects(shape):
        n = np.zeros(3)
        n[axis] = sign
        if (R @ n)[2] <= 0:
            continue
        u, v = UV_AXES[axis]
        for a in range(a0, a1):
            for b in range(b0, b1):
                key = [0, 0, 0]
                key[axis], key[u], key[v] = layer, a, b
                col = np.array(colour(vox, tuple(key), face)) / 255 * SHADE[face]
                c = np.zeros(3)
                c[axis] = layer + (1 if sign > 0 else 0)
                o, eu, ev = c.copy(), np.zeros(3), np.zeros(3)
                o[u], o[v], eu[u], ev[v] = a, b, 1, 1
                P, U, V = R @ o, R @ eu, R @ ev
                m = np.array([[U[0], V[0]], [U[1], V[1]]]) * k
                det = np.linalg.det(m)
                if abs(det) < 1e-6:
                    continue
                inv = np.linalg.inv(m)
                cs = [(P + i * U + j * V)[:2] * k for i in (0, 1) for j in (0, 1)]
                x0, x1 = int(min(q[0] for q in cs) + px / 2), int(max(q[0] for q in cs) + px / 2) + 1
                y0, y1 = int(min(q[1] for q in cs) + px / 2), int(max(q[1] for q in cs) + px / 2) + 1
                for yy in range(max(0, y0), min(px, y1 + 1)):
                    for xx in range(max(0, x0), min(px, x1 + 1)):
                        s, t = inv @ (np.array([xx + 0.5 - px / 2, yy + 0.5 - px / 2]) - P[:2] * k)
                        if -0.001 <= s <= 1.001 and -0.001 <= t <= 1.001:
                            d = P[2] + s * U[2] + t * V[2]
                            if d > zb[yy, xx]:
                                zb[yy, xx] = d
                                img[yy, xx] = col
    return Image.fromarray((img[::-1] * 255).astype(np.uint8))


if __name__ == "__main__":
    for s in SHAPES:
        ys = [p[1] for p in SHAPES[s]()]
        xs = [p[0] for p in SHAPES[s]()]
        zs = [p[2] for p in SHAPES[s]()]
        print(f"{s}: {len(SHAPES[s]())} voxels, {len(rects(s))} faces, atlas {layout(s)[0]}, x {min(xs)}..{max(xs) + 1}, "
              f"y {min(ys)}..{max(ys) + 1}, z {min(zs)}..{max(zs) + 1}; Java texels checked: {check_java(s)}")
    tiles = [render("anchor", 0, 8), render("anchor", 35, 18), render("anchor", 80, 10), render("chain", 30, 15, span=20),
             render("grip", 30, 15, span=28), icon().resize((360, 360), Image.NEAREST).convert("RGB")]
    im = Image.new("RGB", (360 * 3, 720))
    for i, t in enumerate(tiles):
        im.paste(t, ((i % 3) * 360, (i // 3) * 360))
    out = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "anchor3d-preview.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    im.save(out)
