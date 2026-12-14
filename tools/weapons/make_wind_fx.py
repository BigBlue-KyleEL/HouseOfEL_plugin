"""KyutiCorgi's wind healing staff (Kit 1 "Steady Breeze", Claude Code 2026-12-14): PLACEHOLDER pixel art.

Weapon Effects Style Guide, rule-2 structure in her wind palette: near-white edge, sky-teal / mint body, slate-blue
depths. Crisp hard-alpha pixels only (no glow, no blending). Pinwheel-blade shards, no flower or star shapes.

    python tools/weapons/make_wind_fx.py [out_dir]   # writes preview PNGs (zoomed) to look at
"""
import io
import sys
from pathlib import Path

from PIL import Image

EDGE = (240, 255, 252)
TEAL = (110, 214, 206)
MINT = (150, 236, 190)
SLATE = (62, 86, 122)
DEEP = (36, 48, 74)
WOOD = (150, 110, 70)
WOOD_DK = (104, 74, 46)

WIND_CHUNKS = [EDGE, TEAL, MINT, SLATE]
MINT_CHUNKS = [EDGE, MINT, (104, 210, 160), (56, 132, 104)]
LEAF_CHUNKS = [(206, 242, 170), (122, 200, 92), (78, 150, 62), (48, 98, 42)]


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def _put(px, cells, col):
    for x, y in cells:
        px[x, y] = col + (255,)


def _blades(px, cx, cy, size):
    """Four pinwheel blades around (cx, cy): each blade a hooked triangle, teal / mint alternating, white leading
    edge, slate shadow pixel at the root. `size` = blade length in pixels."""
    # one blade pointing up-right, then rotated by 90 degrees three times
    base = []
    for i in range(size):
        for j in range(i + 1):
            base.append((j, -(i + 1)))            # a right triangle hanging off the hub, pointing up
    for k in range(4):
        col = TEAL if k % 2 == 0 else MINT
        for (x, y) in base:
            for _ in range(k):
                x, y = -y, x                      # rotate 90 degrees
            tip = abs(x) + abs(y) == size or (abs(x) == size or abs(y) == size)
            px[cx + x, cy + y] = (EDGE if tip else col) + (255,)
    px[cx, cy] = SLATE + (255,)


def icon() -> Image.Image:
    """16 x 16 placeholder staff icon: a wooden stick (bottom-left) with a teal / mint pinwheel head."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for i in range(9):                             # diagonal stick to the hub
        px[1 + i, 14 - i] = WOOD + (255,)
        if i < 8:
            px[2 + i, 14 - i] = WOOD_DK + (255,)
    _blades(px, 10, 5, 4)
    px[10, 5] = DEEP + (255,)
    return im


def bolt_sheet() -> Image.Image:
    """Gust shard: a small pinwheel blade (8 x 8), 4 frames turning 90 degrees (spins as it flies)."""
    im = Image.new("RGBA", (32, 8), (0, 0, 0, 0))
    blade = [(3, 1), (4, 1), (4, 2), (5, 2), (3, 2), (2, 3), (3, 3), (4, 3), (5, 3), (2, 4), (3, 4), (4, 4), (3, 5), (2, 5)]
    edge = {(3, 1), (4, 1), (5, 2), (5, 3)}
    shade = {(2, 5), (3, 5)}
    px = im.load()

    def turned(x, y, f):
        for _ in range(f):
            x, y = 7 - y, x                        # rotate 90 degrees inside the 8 x 8 cell
        return x, y

    for f in range(4):
        for cells, col in ((blade, TEAL), (edge, EDGE), (shade, SLATE)):
            for (x, y) in cells:
                tx, ty = turned(x, y, f)
                px[f * 8 + tx, ty] = col + (255,)
    return im


def kite_sheet() -> Image.Image:
    """Sunset Kite (cosmetic): a small diamond kite, teal / mint quarters, white edge, slate cross, tail of 3 bows.
    2 frames (the tail flicks), 16 x 16 each."""
    im = Image.new("RGBA", (32, 16), (0, 0, 0, 0))
    px = im.load()
    for f in range(2):
        ox = f * 16
        for y in range(0, 10):
            w = y if y <= 4 else 9 - y
            for x in range(7 - w, 8 + w):
                left, top = x < 7, y < 5
                col = TEAL if left == top else MINT
                if x == 7 or y == 4:
                    col = SLATE
                if x == 7 - w or x == 7 + w or y == 0 or y == 9:
                    col = EDGE
                px[ox + x, y] = col + (255,)
        tail = [(7, 10), (8, 11), (7, 12), (6, 13), (7, 14), (8, 15)] if f == 0 else \
               [(7, 10), (6, 11), (7, 12), (8, 13), (7, 14), (6, 15)]
        for i, (x, y) in enumerate(tail):
            px[ox + x, y] = (EDGE if i % 2 else SLATE) + (255,)
        for x, y in ((tail[2][0] - 1, tail[2][1]), (tail[2][0] + 1, tail[2][1]),
                     (tail[4][0] - 1, tail[4][1]), (tail[4][0] + 1, tail[4][1])):
            px[ox + x, y] = MINT + (255,)
    return im


def cube_swatches() -> Image.Image:
    """Wind cube faces (16 x 4): top EDGE, two sides TEAL / MINT, bottom SLATE, each 4 x 4 with a hard darker edge
    row (same recipe as Narashi's gold dust cubes)."""
    im = Image.new("RGBA", (16, 4), (0, 0, 0, 0))
    px = im.load()
    cols = [EDGE, TEAL, MINT, SLATE]
    for i, col in enumerate(cols):
        edge = [TEAL, SLATE, SLATE, DEEP][i]
        for x in range(4):
            for y in range(4):
                px[i * 4 + x, y] = (edge if (x == 3 or y == 3) else col) + (255,)
    return im


def pinwheel_texture() -> Image.Image:
    """Pinwheel Post entity / item texture (16 x 16): row 0-3 blade swatches (teal, mint, edge, slate),
    row 4-7 the wooden pole (light / dark), row 8+ the blade picture for the flat Java blades."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for i, col in enumerate([TEAL, MINT, EDGE, SLATE]):
        for x in range(4):
            for y in range(4):
                px[i * 4 + x, y] = col + (255,)
    for x in range(16):
        for y in range(4, 8):
            px[x, y] = (WOOD if x % 4 < 2 else WOOD_DK) + (255,)
    return im


def blades_picture() -> Image.Image:
    """16 x 16 flat pinwheel (the spinning head of the Java post)."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    _blades(px, 8, 8, 6)
    return im


def preview(out: Path, zoom: int = 8):
    out.mkdir(parents=True, exist_ok=True)
    for name, im in {"icon": icon(), "bolt": bolt_sheet(), "kite": kite_sheet(), "cube": cube_swatches(),
                     "pinwheel": pinwheel_texture(), "blades": blades_picture()}.items():
        im.resize((im.width * zoom, im.height * zoom), Image.NEAREST).save(out / f"wind_{name}.png")


if __name__ == "__main__":
    preview(Path(sys.argv[1]) if len(sys.argv) > 1 else Path("build/wind-fx-preview"))
