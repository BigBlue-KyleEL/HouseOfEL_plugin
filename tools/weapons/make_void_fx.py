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


# ------------------------------------------------------------------ streaks

def streak_texture(form: str, stage: str) -> Image.Image:
    pal = _pal(form)
    rng = np.random.default_rng(7 + STAGES.index(stage) * 31 + (form == "e") * 101)
    k = STAGES.index(stage)
    im = Image.new("RGBA", (64, 16), (0, 0, 0, 0))
    for b, (_, _, _, length) in enumerate(BARS):
        L = int(length)
        cut = int(L * (0.0, 0.18, 0.34, 0.45)[k])          # both ends eaten away
        holes = (0.0, 0.15, 0.4, 0.8)[k]
        for x in range(L):
            if x < cut or x >= L - cut:
                continue
            t = abs(x / max(1, L - 1) - 0.5) * 2              # 0 middle .. 1 ends
            idx = 0 if t < 0.15 else 1 if t < 0.35 else 2 if t < 0.6 else 3 if t < 0.85 else 4
            if k >= 2:
                idx = min(4, idx + 1)
            for y in range(2):
                if rng.random() < holes:
                    continue
                c = pal[idx] if not (y == 1 and idx < 2) else pal[idx + 1]
                im.putpixel((x, b * 2 + y), c + (255,))
    return im


def _box_faces_bedrock(length: float, u_len: int, row: int):
    """Per-face UVs for a bar: long faces show the strip, end caps a 2 x 2 bit of it."""
    long_face = {"uv": [0, row], "uv_size": [u_len, 2]}
    cap = {"uv": [u_len // 2, row], "uv_size": [2, 2]}
    return {"north": dict(cap), "south": dict(cap), "east": dict(long_face), "west": dict(long_face),
            "up": dict(cap), "down": dict(cap)}


def streak_geometry(ident: str) -> dict:
    cubes = []
    for b, (x, y, z, length) in enumerate(BARS):
        cubes.append({"origin": [x - THICK / 2, y - THICK / 2, z - length / 2], "size": [THICK, THICK, length],
                      "uv": _box_faces_bedrock(length, int(length), b * 2)})
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": 64, "texture_height": 16,
                        "visible_bounds_width": 5, "visible_bounds_height": 4, "visible_bounds_offset": [0, 0, 0]},
        "bones": [{"name": "streaks", "pivot": [0, 0, 0], "cubes": cubes}]}]}


def streak_java_elements(tex: str = "#s") -> list[dict]:
    """Java: same bars, centred on [8, 8, 8]; UVs in 0..16 of a 64 x 16 texture (u x 0.25, v x 1)."""
    els = []
    for b, (x, y, z, length) in enumerate(BARS):
        L = int(length)
        lo = [8 + x - THICK / 2, 8 + y - THICK / 2, 8 + z - length / 2]
        hi = [8 + x + THICK / 2, 8 + y + THICK / 2, 8 + z + length / 2]
        v0, v1 = b * 2, b * 2 + 2
        long_uv = [0, v0, L / 4, v1]
        cap_uv = [L / 8, v0, L / 8 + 0.5, v1]
        els.append({"from": [round(c, 3) for c in lo], "to": [round(c, 3) for c in hi], "shade": False,
                    "faces": {"north": {"uv": cap_uv, "texture": tex}, "south": {"uv": cap_uv, "texture": tex},
                              "east": {"uv": long_uv, "texture": tex}, "west": {"uv": long_uv, "texture": tex},
                              "up": {"uv": cap_uv, "texture": tex}, "down": {"uv": cap_uv, "texture": tex}}})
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
            tiles.append(streak_texture(form, st).resize((256, 64), Image.NEAREST))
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
