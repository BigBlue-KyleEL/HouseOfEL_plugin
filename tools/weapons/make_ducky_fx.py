"""ducky's Electric Angel's Blessing, round 2 effects (Kyle 2026-12-14 test notes): the standard style (3D, hard
pixels) in ducky's colours (Miku teal, a pink accent).

  aura      Aura Mode: pixel eighth-notes and small cubes on two tilted rings around his body, spinning (Bedrock: bone
            animation; Java: the whole model turned by the server). Also used, scaled down from big, for the mode
            switch's channel (the rings close in on him).
  bolts     electric teal zigzag bolts (the same six shapes as miriyoku's void bolts, make_void_fx.bolt_boxes) for Sonic
            Speed's trail and landings and the switch flash; crumble full, d1, d2, d3.
  leek      the Aura Mode leek icon, animated (Java): electric pixels crawl round its outline, sparkles blink; Bedrock
            gets frame 0.

  python tools/weapons/make_ducky_fx.py   -> build/weapons-packs/ducky-fx-preview.png
"""
from __future__ import annotations

import io
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image

import make_leek_fx as leekart
import make_void_fx as vf

TEAL, TEAL_HI, WHITE, TEAL_DK, PINK = (57, 197, 187), (134, 238, 226), (250, 255, 254), (18, 120, 120), (232, 92, 160)
# bolt palette in the slash order: white-hot, bright, body, dark, darkest, streak
BOLT_PAL = [WHITE, TEAL_HI, TEAL, TEAL_DK, (10, 70, 72), PINK]
SWATCH = [TEAL, TEAL_HI, WHITE, TEAL_DK, PINK]      # aura texture: 2 x 2 cells, one colour each
AURA_R = 13                                          # px from the centre (~0.8 block)
LEEK_FRAMES = 6


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


# ------------------------------------------------------------------ aura

def aura_texture() -> Image.Image:
    im = Image.new("RGBA", (16, 2), (0, 0, 0, 0))
    for i, c in enumerate(SWATCH):
        for dx in range(2):
            for dy in range(2):
                im.putpixel((i * 2 + dx, dy), c + (255,))
    return im


def _uv(colour: int):
    return {"uv": [colour * 2, 0], "uv_size": [2, 2]}


def _note_boxes(x: float, y: float, z: float):
    """An eighth note standing at (x, y, z): head, stem, flag. [(origin, size, colour)]"""
    return [((x - 1.5, y - 1, z - 1), (3, 2, 2), 0),        # head
            ((x + 0.5, y + 1, z - 0.5), (1, 5, 1), 1),      # stem
            ((x + 1.5, y + 4, z - 0.5), (2, 1, 1), 2),      # flag
            ((x + 1.5, y + 3, z - 0.5), (1, 1, 1), 1)]


def aura_parts():
    """{bone: [(origin, size, colour)]}: ring_a = 4 notes, ring_b = 6 cubes (teal / pink)."""
    a, b = [], []
    for k in range(4):
        ang = math.radians(k * 90 + 20)
        a += _note_boxes(round(AURA_R * math.cos(ang), 2), (-3, 2, -1, 4)[k], round(AURA_R * math.sin(ang), 2))
    for k in range(6):
        ang = math.radians(k * 60)
        x, z = round((AURA_R + 2) * math.cos(ang), 2), round((AURA_R + 2) * math.sin(ang), 2)
        y = (5, -6, 7, -4, 4, -7)[k]
        s = 2 if k % 2 else 1.5
        b.append(((x - s / 2, y - s / 2, z - s / 2), (s, s, s), 4 if k % 3 == 0 else (1 if k % 2 else 0)))
    return {"ring_a": a, "ring_b": b}


def aura_geometry(ident: str) -> dict:
    bones = [{"name": "root", "pivot": [0, 0, 0]},
             {"name": "ring_a", "parent": "root", "pivot": [0, 0, 0], "rotation": [14, 0, 0]},
             {"name": "ring_b", "parent": "root", "pivot": [0, 0, 0], "rotation": [-20, 0, 0]}]
    for bone, parts in aura_parts().items():
        cubes = [{"origin": list(o), "size": list(s), "uv": {f: _uv(c) for f in ("north", "south", "east", "west", "up", "down")}}
                 for o, s, c in parts]
        next(bn for bn in bones if bn["name"] == bone)["cubes"] = cubes
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": 16, "texture_height": 2,
                        "visible_bounds_width": 4, "visible_bounds_height": 4, "visible_bounds_offset": [0, 0, 0]},
        "bones": bones}]}


def aura_animation() -> dict:
    return {"loop": True, "bones": {
        "ring_a": {"rotation": [0, "q.life_time * 100", 0]},
        "ring_b": {"rotation": [0, "-q.life_time * 140", 0], "position": [0, "math.sin(q.life_time * 200) * 1.2", 0]}}}


def aura_java_elements(tex: str = "#a") -> list[dict]:
    """Java: both rings in one model (tilts baked in by rotating each box centre), centred on [8, 8, 8]. Java element
    rotation is limited, so the tilt moves the box centres only (boxes stay axis-aligned: pixel style anyway)."""
    els = []
    tilt = {"ring_a": math.radians(14), "ring_b": math.radians(-20)}
    for bone, parts in aura_parts().items():
        t = tilt[bone]
        for (ox, oy, oz), (sx, sy, sz), c in parts:
            cx, cy, cz = ox + sx / 2, oy + sy / 2, oz + sz / 2
            ny, nz = cy * math.cos(t) - cz * math.sin(t), cy * math.sin(t) + cz * math.cos(t)
            lo = [8 + cx - sx / 2, 8 + ny - sy / 2, 8 + nz - sz / 2]
            hi = [8 + cx + sx / 2, 8 + ny + sy / 2, 8 + nz + sz / 2]
            uv = [c * 2, 0, c * 2 + 2, 16]          # 16 x 2 texture: u x 1, v x 8
            els.append({"from": [round(v, 3) for v in lo], "to": [round(v, 3) for v in hi], "shade": False,
                        "faces": {f: {"uv": uv, "texture": tex} for f in ("north", "south", "east", "west", "up", "down")}})
    return els


# ------------------------------------------------------------------ bolts (teal)

def bolt_texture(stage: str) -> Image.Image:
    """make_void_fx.bolt_texture with the teal palette."""
    k = vf.STAGES.index(stage)
    keep_t = (1.01, 0.72, 0.48, 0.26)[k]
    holes = (0.0, 0.08, 0.25, 0.45)[k]
    rng = np.random.default_rng(301 + k * 7)
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    for v in range(vf.BOLT_VARIANTS):
        for i, (_, _, t) in enumerate(vf.bolt_boxes(v)):
            if t > keep_t or (k and rng.random() < holes):
                continue
            idx = 0 if t < 0.2 else 1 if t < 0.45 else 2 if t < 0.7 else 3 if t < 0.9 else 4
            if t >= 0.85 and rng.random() < 0.4:
                idx = 5                                  # pink sparks on the forks
            cx, cy = vf._cell(v, i)
            for dx in range(2):
                for dy in range(2):
                    c = BOLT_PAL[idx] if dy == 0 or idx >= 3 else BOLT_PAL[min(4, idx + 1)]
                    im.putpixel((cx + dx, cy + dy), c + (255,))
    return im


# ------------------------------------------------------------------ Aura Mode leek icon (animated)

def aura_leek_frames() -> list[Image.Image]:
    base = leekart.leek(False)
    src = base.load()
    outline = [(x, y) for x in range(16) for y in range(16) if src[x, y][3] == 0 and any(
        0 <= x + dx < 16 and 0 <= y + dy < 16 and src[x + dx, y + dy][3] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    # walk order along the outline: sort by angle round the leek's middle so the crawl runs round it
    outline.sort(key=lambda p: math.atan2(p[1] - 7.5, p[0] - 7.5))
    frames = []
    for f in range(LEEK_FRAMES):
        im = base.copy()
        px = im.load()
        n = len(outline)
        for i, (x, y) in enumerate(outline):
            phase = (i - f * n // LEEK_FRAMES) % n
            if phase < 3:
                px[x, y] = WHITE + (255,)                # the bright crawling spark
            elif phase < 7:
                px[x, y] = TEAL_HI + (255,)
            elif i % 2:
                px[x, y] = TEAL + (255,)
            else:
                px[x, y] = TEAL_DK + (255,)
        rnd = random.Random(f * 31 + 5)
        for _ in range(3):                                   # sparkles blinking in the empty space
            x, y = rnd.randrange(16), rnd.randrange(16)
            if px[x, y][3] == 0:
                px[x, y] = (PINK if rnd.random() < 0.3 else TEAL_HI) + (255,)
        # the leaves glow teal in Aura Mode
        for x in range(16):
            for y in range(16):
                if src[x, y][3] and y < 5 and x > 9:
                    px[x, y] = (TEAL_HI if (x + y + f) % 3 == 0 else TEAL) + (255,)
        frames.append(im)
    return frames


def aura_leek_strip() -> Image.Image:
    fr = aura_leek_frames()
    out = Image.new("RGBA", (16, 16 * len(fr)), (0, 0, 0, 0))
    for i, im in enumerate(fr):
        out.paste(im, (0, i * 16))
    return out


if __name__ == "__main__":
    out = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "ducky-fx-preview.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    strip = aura_leek_strip().resize((16 * 8, 16 * 8 * LEEK_FRAMES), Image.NEAREST)
    bolts = bolt_texture("full").resize((256, 256), Image.NEAREST)
    im = Image.new("RGBA", (strip.width + 8 + 256, max(strip.height, 256)), (40, 40, 48, 255))
    im.alpha_composite(strip, (0, 0))
    im.alpha_composite(bolts, (strip.width + 8, 0))
    im.save(out)
    print("aura parts:", {k: len(v) for k, v in aura_parts().items()}, "->", out)
