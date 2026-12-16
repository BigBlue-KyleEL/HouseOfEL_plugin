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


# ---------------------------------------------------------------- HUD: skill buttons + Wind Gauge icons

def _grid_picture(grid: list[str], border, scale: int = 4) -> Image.Image:
    """A 20 x 20 button drawn on a grid (scaled 4x to 80 x 80, crisp): '.' deep slate, '#' border, 'W' white edge,
    'T' teal, 'M' mint, 'S' slate, 'w' wood."""
    cols = {".": DEEP, "#": border, "W": EDGE, "T": TEAL, "M": MINT, "S": SLATE, "w": WOOD}
    im = Image.new("RGBA", (20, 20), DEEP + (255,))
    px = im.load()
    for y in range(20):
        for x in range(20):
            if x in (0, 19) or y in (0, 19):
                px[x, y] = border + (255,)
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch != "." and 0 < x < 19 and 0 < y < 19:
                px[x, y] = cols[ch] + (255,)
    return im.resize((20 * scale, 20 * scale), Image.NEAREST)


CLEARING_WIND = [
    "....................",
    "....................",
    "....................",
    "...........WWW......",
    "..........W...W.....",
    "..TTTTTTTTT...W.....",
    "..............W.....",
    ".....MMMMMMMMW......",
    "....................",
    "..WWWWWWWWWWWWWW....",
    "................W...",
    "..........TTT...W...",
    ".........T......W...",
    "..MMMMMMMT...WWW....",
    "..........T.........",
    "...........TTT......",
    "....................",
    "....................",
    "....................",
    "....................",
]
WHIRL = [
    "....................",
    "....................",
    "......WWWWWWW.......",
    ".....W.......T......",
    "....W.........T.....",
    "...W...MMMMM...T....",
    "...W..M.....M..T....",
    "...W..M..TT..M.T....",
    "...W..M.T..T.M.T....",
    "...W..M.T..W.M.T....",
    "...W..M..T...M.T....",
    "...W...M....M..T....",
    "....W...MMMM...T....",
    ".....W........T.....",
    "......TTTTTTTT......",
    "....................",
    ".......S.S.S.S......",
    "......SSSSSSSSS.....",
    "....................",
    "....................",
]
def skill_buttons() -> dict[str, bytes]:
    out = {}
    for name, grid in (("kyuti_clear", CLEARING_WIND), ("kyuti_whirl", WHIRL)):
        out[f"skill_{name}.png"] = png(_grid_picture(grid, TEAL))
        out[f"skill_{name}_pressed.png"] = png(_grid_picture(grid, EDGE))
    for suffix, border in (("", TEAL), ("_pressed", EDGE)):
        out[f"skill_kyuti_post{suffix}.png"] = png(_post_button(border))
    return out


def _post_button(border) -> Image.Image:
    """Pinwheel Post: the staff icon's pinwheel (same hooked blades) on a pole planted in a little mound."""
    im = _grid_picture(["." * 20] * 20, border, scale=1)
    px = im.load()
    for y in range(9, 16):
        px[10, y] = WOOD + (255,)
        px[11, y] = WOOD_DK + (255,)
    for x in range(7, 15):
        px[x, 16] = SLATE + (255,)
    for x in range(8, 14):
        px[x, 15] = SLATE + (255,) if x not in (10, 11) else px[x, 15]
    _blades(px, 10, 6, 4)
    return im.resize((80, 80), Image.NEAREST)


def gauge_icons() -> dict[str, Image.Image]:
    """Wind Gauge icons, 9 x 9 like the Umbra shards: a teal pinwheel-blade diamond (f full, h half, e empty), form n
    normal / e Eye of the Storm (brighter: mint body)."""
    out = {}
    shape = [(4, 1), (3, 2), (4, 2), (5, 2), (2, 3), (3, 3), (4, 3), (5, 3), (6, 3), (1, 4), (2, 4), (3, 4), (4, 4),
             (5, 4), (6, 4), (7, 4), (2, 5), (3, 5), (4, 5), (5, 5), (6, 5), (3, 6), (4, 6), (5, 6), (4, 7)]
    outline = {c for c in shape if c in [(4, 1), (3, 2), (5, 2), (2, 3), (6, 3), (1, 4), (7, 4), (2, 5), (6, 5),
                                          (3, 6), (5, 6), (4, 7)]}
    for form, body in (("n", TEAL), ("e", MINT)):
        for fill in ("f", "h", "e"):
            im = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
            px = im.load()
            for (x, y) in shape:
                filled = fill == "f" or (fill == "h" and x <= 4)
                if (x, y) in outline:
                    px[x, y] = (EDGE if filled else SLATE) + (255,)
                elif filled:
                    px[x, y] = body + (255,)
                else:
                    px[x, y] = DEEP + (255,)
            out[f"{fill}{form}"] = im
    return out


def preview(out: Path, zoom: int = 8):
    out.mkdir(parents=True, exist_ok=True)
    for name, im in {"icon": icon(), "bolt": bolt_sheet(), "kite": kite_sheet(), "cube": cube_swatches(),
                     "pinwheel": pinwheel_texture(), "blades": blades_picture()}.items():
        im.resize((im.width * zoom, im.height * zoom), Image.NEAREST).save(out / f"wind_{name}.png")
    for name, data in skill_buttons().items():
        (out / name).write_bytes(data)
    for name, im in gauge_icons().items():
        im.resize((im.width * zoom, im.height * zoom), Image.NEAREST).save(out / f"gauge_{name}.png")


if __name__ == "__main__":
    preview(Path(sys.argv[1]) if len(sys.argv) > 1 else Path("build/wind-fx-preview"))
