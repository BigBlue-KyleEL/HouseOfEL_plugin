"""Pixel textures for Narashi's Sunset Bubbler effects (Weapon Effects Style Guide -> "Narashi - Sunset Bubbler fit").

Rules this follows (Style Guide, Kyle 2026-11-05 + 2026-12-11):
  * crisp pixels with hard edges: every pixel is fully there or not there (alpha 0 or 255), no glow, blur or gradients
  * palette: near-white / pale-gold highlight, sunset body (amber, coral, pink, violet), dark plum edge
  * sunset sheen = hard colour bands on the OUTLINE that shift one step at a time (one frame per step); the INSIDE is
    fully clear (cut-out, not haze)
  * full-feed state = the same structure on a purple ramp; Sunset Shimmer = a warmer ramp
  * gold dust = small 3D gold cubes (textured cube faces here, the cubes themselves are geometry)
  * pops crumble in HARD CHUNKS (chunk sheets: full, eroded, single pixel), no cartoon starbursts
  * cute (Kyle 2026-12-11): round, a plum sticker outline, a big kawaii shine arc + dot inside the top-left, a tiny
    gold glint bottom-right
  * phone: chunky (no 1-px rings on the big bubble, no specks)

Sheets (all written by port_spike_packs.py into both packs; run this file alone for a preview):
  bubble(pal)    stream bubble, 10 x 10 per frame, 4 sheen frames side by side       -> 40 x 10
  big(pal)       Big Bubble / shield shell, 32 x 32 per frame, 4 sheen frames          -> 128 x 32
  mini()         small foam bubble (soap marker, lift, deep breath), 6 x 6, 3 stages   -> 18 x 6
  chunks(pal)    4 chunk shapes x 3 crumble stages (rows), 4 x 4 each                   -> 16 x 12
  spark()        Sunset Shimmer spark, 4 x 4, frames on / off / on / off                -> 16 x 4
  gold_cube()    gold dust cube faces, 4 swatches 4 x 4                                  -> 16 x 4

  python tools/weapons/make_bubble_fx.py   -> build/weapons-packs/bubble-fx-preview.png (8x zoom)
"""
from __future__ import annotations

import io
import math
from pathlib import Path

from PIL import Image

# ------------------------------------------------------------------ palettes (RGB)
# each: highlight, glint (pale gold), body bands (in order around the outline), dark edge
PALETTES = {
    # normal: amber, coral, pink, violet
    "n": {"hi": (255, 250, 236), "glint": (255, 226, 150), "bands": [(242, 163, 58), (238, 106, 77), (224, 80, 143), (154, 76, 200)],
          "edge": (74, 24, 64)},
    # Sunset Shimmer: the warmer ramp (gold, orange, coral-red, rose)
    "s": {"hi": (255, 244, 205), "glint": (255, 214, 110), "bands": [(255, 186, 64), (250, 128, 48), (236, 78, 70), (214, 70, 118)],
          "edge": (92, 24, 48)},
    # full feed: purple ramp, same structure
    "p": {"hi": (248, 238, 255), "glint": (255, 222, 140), "bands": [(206, 156, 244), (168, 98, 226), (132, 66, 204), (98, 44, 170)],
          "edge": (44, 14, 70)},
}
FOAM = {"hi": (255, 255, 255), "ring": (236, 226, 246), "shade": (196, 178, 222)}
STEAM = [(244, 244, 248), (214, 214, 224), (178, 176, 192), (140, 136, 156)]
GOLD = [(255, 236, 160), (240, 190, 70), (204, 140, 40), (150, 92, 26)]
FRAMES = 4


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def _ring_pixels(n: int, outer: float, thick: float):
    """(x, y, depth from outside 0..thick, angle deg 0 = right, counter-clockwise, y up) for a crisp ring."""
    c = (n - 1) / 2
    out = []
    for y in range(n):
        for x in range(n):
            dx, dy = x - c, c - y
            d = math.hypot(dx, dy)
            if outer - thick < d <= outer:
                out.append((x, y, outer - d, math.degrees(math.atan2(dy, dx)) % 360))
    return out


def _bubble(n: int, pal: dict, frame: int, outer: float, edge_px: float, band_px: float, shine) -> Image.Image:
    """One bubble frame: plum edge outside, banded body ring, clear inside, shine pixels."""
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    px = im.load()
    bands = pal["bands"]
    step = 360 / (len(bands) * 2)          # 8 arcs around (each colour twice), so bands read as bands
    for x, y, depth, ang in _ring_pixels(n, outer, edge_px + band_px):
        if depth < edge_px:
            px[x, y] = pal["edge"] + (255,)
            continue
        # top-left arc of the body is the highlight (light comes from the top left); the rest is banded and the
        # bands move one arc per frame (the sheen "shifting one step at a time")
        if 105 <= ang <= 165:
            px[x, y] = pal["hi"] + (255,)
            continue
        k = int(((ang + frame * step) % 360) // step)
        px[x, y] = bands[k % len(bands)] + (255,)
    for (x, y, key) in shine:
        px[x, y] = pal[key] + (255,)
    return im


def _sheet(frames: list[Image.Image]) -> Image.Image:
    w, h = frames[0].size
    out = Image.new("RGBA", (w * len(frames), h), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        out.paste(f, (i * w, 0))
    return out


def bubble(pal: str = "n") -> Image.Image:
    """Stream bubble, 10 x 10: 1 px plum edge, 1 px band, 6 x 6 clear inside, 2-px shine + dot top-left, gold glint."""
    shine = [(3, 3, "hi"), (4, 3, "hi"), (3, 4, "hi"), (6, 6, "glint")]
    return _sheet([_bubble(10, PALETTES[pal], f, 4.95, 1.0, 1.05, shine) for f in range(FRAMES)])


def big(pal: str = "n") -> Image.Image:
    """Big Bubble, 32 x 32: 2 px plum edge, 2 px bands, clear inside, a kawaii shine arc + dot, a gold glint."""
    shine = []
    c = 15.5
    for x in range(32):                    # shine arc: 2 px thick, 10 o'clock, inside the ring
        for y in range(32):
            dx, dy = x - c, c - y
            d = math.hypot(dx, dy)
            ang = math.degrees(math.atan2(dy, dx)) % 360
            if 7.9 < d <= 10.6 and 118 <= ang <= 158:
                shine.append((x, y, "hi"))
    shine += [(9, 13, "hi"), (10, 13, "hi"), (9, 14, "hi"), (10, 14, "hi")]          # the dot under the arc
    shine += [(21, 21, "glint"), (22, 21, "glint"), (22, 22, "glint")]                 # gold glint, bottom right
    return _sheet([_bubble(32, PALETTES[pal], f, 15.9, 2.0, 2.2, shine) for f in range(FRAMES)])


def mini() -> Image.Image:
    """Small foam bubble, 6 x 6, three stages: whole, crumbling (chunks missing), last two pixels."""
    whole = Image.new("RGBA", (6, 6), (0, 0, 0, 0))
    px = whole.load()
    for x, y, depth, ang in _ring_pixels(6, 2.95, 1.05):
        px[x, y] = (FOAM["ring"] if 90 <= ang <= 200 else FOAM["shade"]) + (255,)
    px[2, 2] = FOAM["hi"] + (255,)
    crumb = whole.copy()
    cp = crumb.load()
    for x, y in ((4, 1), (5, 2), (5, 3), (0, 3), (1, 5), (2, 5)):
        cp[x, y] = (0, 0, 0, 0)
    last = Image.new("RGBA", (6, 6), (0, 0, 0, 0))
    last.load()[1, 1] = FOAM["ring"] + (255,)
    last.load()[4, 4] = FOAM["shade"] + (255,)
    return _sheet([whole, crumb, last])


# chunk shapes inside a 4 x 4 cell (hard, irregular, not starbursts): row 0 full, row 1 eroded, row 2 one pixel
_CHUNKS = [
    ["##..", "###.", ".##.", "...."],
    [".##.", "####", "###.", ".#.."],
    ["#...", "##..", "###.", ".##."],
    ["..#.", ".###", "####", ".##."],
]


def _erode(shape: list[str], keep: int) -> list[tuple[int, int]]:
    cells = [(x, y) for y, row in enumerate(shape) for x, ch in enumerate(row) if ch == "#"]
    return cells[:keep]


def chunks(colours: list[tuple[int, int, int]]) -> Image.Image:
    """4 chunk shapes (one colour each, darker pixel on the lower right) x 3 crumble stages."""
    im = Image.new("RGBA", (16, 12), (0, 0, 0, 0))
    px = im.load()
    for i, shape in enumerate(_CHUNKS):
        col = colours[i % len(colours)]
        dark = tuple(max(0, int(c * 0.62)) for c in col)
        cells = [(x, y) for y, row in enumerate(shape) for x, ch in enumerate(row) if ch == "#"]
        for stage, keep in enumerate((len(cells), max(2, len(cells) // 2), 1)):
            for (x, y) in cells[:keep]:
                lower_right = (x, y) == max(cells[:keep], key=lambda c: c[0] + c[1])
                px[i * 4 + x, stage * 4 + y] = (dark if lower_right and keep > 1 else col) + (255,)
    return im


def chunk_colours(pal: str) -> list[tuple[int, int, int]]:
    p = PALETTES[pal]
    return [p["hi"], p["bands"][0], p["bands"][2], p["bands"][3]]


def spark() -> Image.Image:
    """Sunset Shimmer spark: a 2 x 2 pale-gold pixel with a white core pixel, blinking on / off (hard, no glow)."""
    im = Image.new("RGBA", (16, 4), (0, 0, 0, 0))
    px = im.load()
    for f in (0, 2):
        px[f * 4 + 1, 1] = (255, 255, 255, 255)
        px[f * 4 + 2, 1] = PALETTES["s"]["glint"] + (255,)
        px[f * 4 + 1, 2] = PALETTES["s"]["glint"] + (255,)
        px[f * 4 + 2, 2] = PALETTES["s"]["bands"][0] + (255,)
    return im


def gold_cube() -> Image.Image:
    """Gold dust cube faces: 4 swatches (top highlight, two sides, dark bottom), each 4 x 4 with a hard edge pixel row."""
    im = Image.new("RGBA", (16, 4), (0, 0, 0, 0))
    px = im.load()
    for i, col in enumerate(GOLD):
        edge = GOLD[min(3, i + 1)]
        for x in range(4):
            for y in range(4):
                px[i * 4 + x, y] = (edge if (x == 3 or y == 3) else col) + (255,)
        px[i * 4, 0] = (255, 250, 230, 255) if i < 2 else col + (255,)
    return im


def all_sheets() -> dict[str, Image.Image]:
    import make_wind_fx as _wind
    return {
        "bubble_n": bubble("n"), "bubble_s": bubble("s"), "bubble_p": bubble("p"),
        "big_n": big("n"), "big_s": big("s"), "big_p": big("p"),
        "mini": mini(),
        "chunks_n": chunks(chunk_colours("n")), "chunks_s": chunks(chunk_colours("s")), "chunks_p": chunks(chunk_colours("p")),
        "chunks_steam": chunks(STEAM), "chunks_gold": chunks(GOLD),
        "chunks_foam": chunks([FOAM["hi"], FOAM["ring"], FOAM["shade"], (230, 210, 240)]),
        # ducky's Miku teal (make_leek_fx.teal_chunks), shared pop sheet so his effects use the same chunk particle
        # Kyle's Hadal Knell abyss (make_anchor_fx.ABYSS_CHUNKS): impacts, crush, Kraken's Maw
        "chunks_abyss": chunks([(214, 240, 236), (70, 150, 220), (24, 70, 140), (44, 48, 58)]),
        # its rust (make_anchor3d.RUST_CHUNKS, 2026-12-15): flakes shaken off when it drags, lands or hits
        "chunks_rust": chunks([(171, 102, 56), (101, 52, 29), (80, 83, 88), (42, 24, 18)]),
        "chunks_teal": chunks([(250, 255, 254), (134, 238, 226), (57, 197, 187), (18, 120, 120)]),
        # KyutiCorgi's wind staff (make_wind_fx): gust hits (wind), heals (mint, rising), Garden Breath (leaf)
        "chunks_wind": chunks(_wind.WIND_CHUNKS), "chunks_mint": chunks(_wind.MINT_CHUNKS),
        "chunks_leaf": chunks(_wind.LEAF_CHUNKS),
        # the Kraken tentacles' goo (make_maw3d.GOO_CHUNKS, 2026-12-19)
        "chunks_goo": chunks([(150, 176, 190), (30, 34, 48), (10, 10, 18), (4, 4, 9)]),
        "spark": spark(), "gold_cube": gold_cube(),
    }


def preview(path: Path, zoom: int = 8):
    sheets = all_sheets()
    w = max(im.width for im in sheets.values()) * zoom + 20
    h = sum(im.height * zoom + 10 for im in sheets.values()) + 10
    out = Image.new("RGBA", (w, h), (70, 110, 150, 255))   # sky-blue backdrop so the clear inside reads as clear
    y = 10
    for im in sheets.values():
        out.alpha_composite(im.resize((im.width * zoom, im.height * zoom), Image.NEAREST), (10, y))
        y += im.height * zoom + 10
    path.parent.mkdir(parents=True, exist_ok=True)
    out.save(path)
    return path


if __name__ == "__main__":
    print(preview(Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "bubble-fx-preview.png"))
