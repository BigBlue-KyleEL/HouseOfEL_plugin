"""Void art for miriyoku's Eclipse Scythe (Kyle 2026-12-13 test notes): Veil Step and Twin Rifts in the standard
style ("Effects for Veil Step are particles only. It should be Void Streaks that match our standard style" / "Twin
Rifts: a messy distorted diamond tear in space and time").

Same recipe as the slash ribbons / Cleaving Crescent (add_slash_fx PAL: white-hot, bright, crimson body, dark,
near-black, streak; Eclipse = the violet ramp): crisp hard-alpha pixels, crumbling in hard chunks.

  streaks   Veil Step: a 3D cluster of thin streak bars along the dash (model length along z), white-hot in the middle of
            each bar, near-black at its ends. Stages full, d1, d2, d3 (ends eaten away, holes, then a few pixels).
            Texture 64 x 16: bar k uses rows 2k..2k+1, u = along its length.
  tear      Twin Rifts: a ragged diamond tear, three layers stacked in depth (back = void, middle = the torn crimson rim,
            front = shards + sparks around it), 4 frames that jitter its edges (distorted). Each frame is 80 x 80 with
            the layers side by side (24 x 40 each) so Java can animate it as a square-frame strip.

  python tools/weapons/make_void_fx.py   -> build/weapons-packs/void-fx-preview.png
"""
from __future__ import annotations

import io
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

SPIKE_TOOLS = Path(r"D:/Projects/House of EL/spikes/weapon-visuals/tools")
sys.path.insert(0, str(SPIKE_TOOLS))
import add_slash_fx as slash  # noqa: E402

STAGES = ("full", "d1", "d2", "d3")
FRAMES = 4
TEAR_W, TEAR_H, TEAR_FRAME = 24, 40, 80
# streak bars: (x px, y px, z centre px, length px) around the body, in a model 16 px = 1 block
BARS = [(-5, 6, 2, 38), (4, 10, -4, 30), (7, -2, 6, 26), (-8, -6, -2, 34), (1, 15, 4, 20), (-2, -12, 0, 28),
        (9, 4, -8, 18), (-6, 1, 8, 22)]
THICK = 1.5


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG", optimize=True)
    return b.getvalue()


def _pal(form: str):
    return [tuple(c) for c in slash.PAL[form]]


# ------------------------------------------------------------------ bolts (Veil Step)
# Round 3 (Kyle 2026-12-13: "make the void streaks like random thunders, not just straight lines"): six zigzag bolt
# shapes, stair-stepped pixel lightning along z (the dash), with a fork or two. Every box has its own 2 x 2 cell in a
# shared 32 x 32 texture (variant v, box i -> cell v * 40 + i), so each crumble stage can erase single boxes: the
# ends go first, then holes, then only the white-hot middle is left.
BOLT_VARIANTS = 6
BOLT_CELLS = 40


def bolt_boxes(v: int):
    """[(lo xyz, hi xyz, t)] in px around the origin, t = 0 middle of the bolt .. 1 its ends (forks count as 0.8+)."""
    rng = np.random.default_rng(4100 + v * 17)
    L = int(rng.integers(38, 49))   # round 4 (Kyle: "longer"); 48 px is the Java model limit (+-24 from centre)
    z = -L / 2
    x = float(rng.integers(-2, 3))
    y = float(rng.integers(-2, 3))
    h = THICK / 2
    boxes = []
    while z < L / 2:
        step = float(rng.integers(3, 7))
        z1 = min(L / 2, z + step)
        t = abs((z + z1) / 2) / (L / 2)
        boxes.append(((x - h, y - h, z), (x + h, y + h, z1), t))
        # jag: a sideways jump in x or y, joined by a connector box
        if z1 < L / 2:
            if rng.random() < 0.5:
                nx = x + float(rng.choice([3, 4, 5])) * (-1 if x > 3 else 1 if x < -3 else float(rng.choice([-1, 1])))
                boxes.append(((min(x, nx) - h, y - h, z1 - h), (max(x, nx) + h, y + h, z1 + h), t))
                x = nx
            else:
                ny = y + float(rng.choice([3, 4, 5])) * (-1 if y > 3 else 1 if y < -3 else float(rng.choice([-1, 1])))
                boxes.append(((x - h, min(y, ny) - h, z1 - h), (x + h, max(y, ny) + h, z1 + h), t))
                y = ny
            if rng.random() < 0.3 and len(boxes) < BOLT_CELLS - 4:   # a short fork
                fx_, fy = x + float(rng.choice([-6, -5, 5, 6])), y + float(rng.choice([-5, -4, 4, 5]))
                boxes.append(((min(x, fx_) - h, y - h, z1 - h), (max(x, fx_) + h, y + h, z1 + h), 0.85))
                boxes.append(((fx_ - h, min(y, fy) - h, z1 - h), (fx_ + h, max(y, fy) + h, z1 + h), 0.95))
        z = z1
    return boxes[:BOLT_CELLS]


def _cell(v: int, i: int):
    k = v * BOLT_CELLS + i
    return (k % 16) * 2, (k // 16) * 2


def bolt_texture(form: str, stage: str) -> Image.Image:
    pal = _pal(form)
    k = STAGES.index(stage)
    keep_t = (1.01, 0.72, 0.48, 0.26)[k]
    holes = (0.0, 0.08, 0.25, 0.45)[k]
    rng = np.random.default_rng(77 + k * 13 + (form == "e") * 5)
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    for v in range(BOLT_VARIANTS):
        for i, (_, _, t) in enumerate(bolt_boxes(v)):
            if t > keep_t or (k and rng.random() < holes):
                continue
            idx = 0 if t < 0.2 else 1 if t < 0.45 else 2 if t < 0.7 else 3 if t < 0.9 else 4
            if k >= 2:
                idx = min(4, idx + 1)
            cx, cy = _cell(v, i)
            for dx in range(2):
                for dy in range(2):
                    c = pal[idx] if dy == 0 or idx >= 3 else pal[idx + 1]
                    im.putpixel((cx + dx, cy + dy), c + (255,))
    return im


def bolt_geometry(v: int, ident: str) -> dict:
    cubes = []
    for i, (lo, hi, _) in enumerate(bolt_boxes(v)):
        cx, cy = _cell(v, i)
        size = [round(hi[a] - lo[a], 3) for a in range(3)]
        face = {"uv": [cx, cy], "uv_size": [2, 2]}
        cubes.append({"origin": [round(c, 3) for c in lo], "size": size,
                      "uv": {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}})
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": 32, "texture_height": 32,
                        "visible_bounds_width": 4, "visible_bounds_height": 3, "visible_bounds_offset": [0, 0, 0]},
        "bones": [{"name": "bolt", "pivot": [0, 0, 0], "cubes": cubes}]}]}


def bolt_java_elements(v: int, tex: str = "#s") -> list[dict]:
    els = []
    for i, (lo, hi, _) in enumerate(bolt_boxes(v)):
        cx, cy = _cell(v, i)
        uv = [cx / 2, cy / 2, cx / 2 + 1, cy / 2 + 1]        # 32 px texture -> 16 units
        els.append({"from": [round(8 + c, 3) for c in lo], "to": [round(8 + c, 3) for c in hi], "shade": False,
                    "faces": {f: {"uv": uv, "texture": tex} for f in ("north", "south", "east", "west", "up", "down")}})
    return els


# ------------------------------------------------------------------ tear

def _diamond(frame: int, layer: str, rng) -> np.ndarray:
    """Distance-like field of a ragged diamond in a TEAR_W x TEAR_H layer: <1 inside."""
    ys, xs = np.mgrid[0:TEAR_H, 0:TEAR_W].astype(float)
    cx, cy = (TEAR_W - 1) / 2, (TEAR_H - 1) / 2
    ang = np.arctan2(ys - cy, xs - cx)
    # jitter that changes per frame (distortion) and per layer
    seed = frame * 5 + {"back": 0, "mid": 1, "front": 2}[layer]
    jag = 0.0
    for k, amp in ((3, 0.08), (7, 0.07), (13, 0.05)):
        ph = (seed * 1.7 + k) % (2 * math.pi)
        jag = jag + amp * np.sin(ang * k + ph)
    jag = jag + (rng.random((TEAR_H, TEAR_W)) - 0.5) * 0.08
    sx = {"back": 0.4, "mid": 0.37, "front": 0.4}[layer] * TEAR_W
    sy = {"back": 0.42, "mid": 0.4, "front": 0.42}[layer] * TEAR_H
    d = np.abs(xs - cx) / sx + np.abs(ys - cy) / sy       # diamond (L1)
    lean = 0.06 * math.sin(frame * 1.3)                    # the whole tear leans a little, frame to frame
    d = d + lean * (ys - cy) / sy * np.sign(xs - cx + 1e-6)
    return d * (1 + jag)


def tear_layers(form: str, frame: int):
    pal = _pal(form)
    rng = np.random.default_rng(900 + frame * 13 + (form == "e") * 7)
    out = {}
    # back: the void inside, near-black with darker streaks pulled to the middle
    d = _diamond(frame, "back", rng)
    im = np.zeros((TEAR_H, TEAR_W, 4), np.uint8)
    inside = d < 0.86
    void = np.array(pal[4] if form == "n" else pal[4])
    im[inside] = list(void) + [255]
    streak = inside & (rng.random((TEAR_H, TEAR_W)) < 0.12)
    im[streak] = list(pal[3]) + [255]
    core = d < 0.25
    im[core & (rng.random((TEAR_H, TEAR_W)) < 0.35)] = list(pal[5]) + [255]
    out["back"] = Image.fromarray(im, "RGBA")
    # mid: the torn rim: a ragged band, white-hot inner edge, crimson, dark outer
    d = _diamond(frame, "mid", rng)
    im = np.zeros((TEAR_H, TEAR_W, 4), np.uint8)
    band = (d > 0.78) & (d < 1.08)
    im[band & (d < 0.86)] = list(pal[0]) + [255]
    im[band & (d >= 0.86) & (d < 0.96)] = list(pal[1]) + [255]
    im[band & (d >= 0.96) & (d < 1.02)] = list(pal[2]) + [255]
    im[band & (d >= 1.02)] = list(pal[3]) + [255]
    tips = (d >= 1.0) & (d < 1.25) & (rng.random((TEAR_H, TEAR_W)) < 0.18)   # torn fibres hanging off it
    im[tips] = list(pal[2]) + [255]
    out["mid"] = Image.fromarray(im, "RGBA")
    # front: shards and sparks around the edge, a few drifting off
    d = _diamond(frame, "front", rng)
    im = np.zeros((TEAR_H, TEAR_W, 4), np.uint8)
    ring = (d > 0.9) & (d < 1.45)
    pick = ring & (rng.random((TEAR_H, TEAR_W)) < 0.07)
    im[pick] = list(pal[1]) + [255]
    hot = ring & (rng.random((TEAR_H, TEAR_W)) < 0.025)
    im[hot] = list(pal[0]) + [255]
    dark = (d > 1.1) & (d < 1.7) & (rng.random((TEAR_H, TEAR_W)) < 0.03)
    im[dark] = list(pal[3]) + [255]
    out["front"] = Image.fromarray(im, "RGBA")
    return out


TEAR_LAYERS = ("back", "mid", "front")
TEAR_DEPTH = {"back": -1.5, "mid": 0.0, "front": 1.5}     # px along z


def tear_frame(form: str, frame: int) -> Image.Image:
    im = Image.new("RGBA", (TEAR_FRAME, TEAR_FRAME), (0, 0, 0, 0))
    for i, (name, layer) in enumerate(tear_layers(form, frame).items()):
        im.paste(layer, (i * TEAR_W, 0))
    return im


def tear_strip(form: str) -> Image.Image:
    out = Image.new("RGBA", (TEAR_FRAME, TEAR_FRAME * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        out.paste(tear_frame(form, f), (0, f * TEAR_FRAME))
    return out


def tear_geometry(ident: str) -> dict:
    """Three planes facing +-z, 24 x 40 px (1.5 x 2.5 blocks), centred on the entity origin, both faces drawn."""
    cubes = []
    for i, name in enumerate(TEAR_LAYERS):
        uv = {"uv": [i * TEAR_W, 0], "uv_size": [TEAR_W, TEAR_H]}
        cubes.append({"origin": [-TEAR_W / 2, -TEAR_H / 2, TEAR_DEPTH[name]], "size": [TEAR_W, TEAR_H, 0],
                      "uv": {"north": dict(uv), "south": dict(uv)}})
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": TEAR_FRAME, "texture_height": TEAR_FRAME,
                        "visible_bounds_width": 4, "visible_bounds_height": 4, "visible_bounds_offset": [0, 0, 0]},
        "bones": [{"name": "tear", "pivot": [0, 0, 0], "cubes": cubes}]}]}


def tear_java_elements(tex: str = "#t") -> list[dict]:
    """Java: the layers as planes centred on [8, 8, 8]; 40 px tall needs -12..28 (inside the -16..32 limit)."""
    k = 16 / TEAR_FRAME
    els = []
    for i, name in enumerate(TEAR_LAYERS):
        z = 8 + TEAR_DEPTH[name]
        u0, u1 = i * TEAR_W * k, (i + 1) * TEAR_W * k
        uv = [round(u0, 4), 0, round(u1, 4), round(TEAR_H * k, 4)]
        mirror = [uv[2], uv[1], uv[0], uv[3]]
        els.append({"from": [8 - TEAR_W / 2, 8 - TEAR_H / 2, z], "to": [8 + TEAR_W / 2, 8 + TEAR_H / 2, z], "shade": False,
                    "faces": {"south": {"uv": uv, "texture": tex}, "north": {"uv": mirror, "texture": tex}}})
    return els


if __name__ == "__main__":
    tiles = []
    for form in ("n", "e"):
        for st in STAGES:
            tiles.append(bolt_texture(form, st).resize((256, 256), Image.NEAREST).crop((0, 0, 256, 64)))
    W = 256 * 2 + 8
    im = Image.new("RGBA", (W + 4 * 168, 4 * 72), (40, 40, 48, 255))
    for i, t in enumerate(tiles):
        im.alpha_composite(t, ((i // 4) * 264, (i % 4) * 72))
    for f in range(FRAMES):
        for j, form in enumerate(("n", "e")):
            fr = tear_frame(form, f).crop((0, 0, 72, 40)).resize((144, 80), Image.NEAREST)
            im.alpha_composite(fr, (W + f * 168, j * 140 + 4))
    out = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "void-fx-preview.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    im.save(out)
    print("preview", out)
