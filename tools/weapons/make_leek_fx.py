"""Pixel art for ducky's Electric Angel's Blessing (Miku leek), Claude Duet 2026-12-11. PLACEHOLDER item art until a real
model exists, plus the effect sprites. Style Guide structure (white-hot highlight, saturated body, dark depths) on
ducky's Miku-teal palette; crisp hard-alpha pixels, no glow.

  leek(aura)      16 x 16 item icon: white bulb + roots bottom left, pale stalk, teal-green leaves top right;
                  aura = the same with a bright turquoise outline (his Aura Mode)
  note()          8 x 8 eighth-note sprite (Note Bullets, Encore), white highlight, turquoise body, deep teal edge
  teal_chunks()   chunk colours for the shared pop sheets (molotovs, chop shockwave, rewind)
  wings()         64 x 32 elytra texture (Glowing Elytra): only the wing area (x 22..46, y 0..22) is drawn

  python tools/weapons/make_leek_fx.py  -> build/weapons-packs/leek-fx-preview.png
"""
from __future__ import annotations

import io
from pathlib import Path

from PIL import Image

WHITE, TEAL_HI, TEAL, TEAL_DK, NAVY = (250, 255, 254), (134, 238, 226), (57, 197, 187), (18, 120, 120), (10, 46, 58)
BULB, BULB_SH, ROOT = (246, 246, 236), (210, 214, 196), (196, 176, 140)
STALK, STALK_SH, LEAF, LEAF_DK = (214, 236, 190), (168, 206, 150), (98, 170, 92), (52, 112, 66)


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def leek(aura: bool = False) -> Image.Image:
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for i in range(11):                      # diagonal stalk, bottom left (bulb) -> top right (leaves)
        x, y = 2 + i, 13 - i
        if i < 3:
            c, s = BULB, BULB_SH
        elif i < 7:
            c, s = STALK, STALK_SH
        else:
            c, s = LEAF, LEAF_DK
        px[x, y] = c
        px[x + 1, y] = s
        if i < 7:
            px[x, y - 1] = c if i % 2 else s
    for x, y in ((1, 14), (2, 15), (0, 14), (1, 15)):   # roots
        px[x, y] = ROOT
    for x, y in ((13, 1), (14, 0), (12, 0), (14, 2), (15, 1), (11, 2)):   # leaf tips fanning out
        px[x, y] = LEAF if (x + y) % 2 else LEAF_DK
    if aura:                                  # bright turquoise outline around every drawn pixel
        src = im.copy().load()
        for x in range(16):
            for y in range(16):
                if src[x, y][3] == 0 and any(0 <= x + dx < 16 and 0 <= y + dy < 16 and src[x + dx, y + dy][3]
                                             for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    px[x, y] = TEAL_HI + (255,)
    return im


def note() -> Image.Image:
    rows = ["...##...", "...#E#..", "...#.E#.", "...#..#.", ".HB#....", "HBBB....", "BBBE....", ".EE....."]
    im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == "#":
                px[x, y] = TEAL + (255,)
            elif ch == "B":
                px[x, y] = TEAL + (255,)
            elif ch == "H":
                px[x, y] = WHITE + (255,)
            elif ch == "E":
                px[x, y] = TEAL_DK + (255,)
    return im


def teal_chunks() -> list[tuple[int, int, int]]:
    return [WHITE, TEAL_HI, TEAL, TEAL_DK]


def wings() -> Image.Image:
    im = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    px = im.load()
    for x in range(22, 46):
        for y in range(0, 22):
            band = (x + y) // 3 % 4
            c = (TEAL_DK, TEAL, TEAL_HI, TEAL)[band]
            if y in (0, 21) or x in (22, 33, 34, 45):
                c = NAVY
            if (x * 7 + y * 3) % 23 == 0:
                c = WHITE
            px[x, y] = c + (255,)
    return im


if __name__ == "__main__":
    sheets = [leek(False), leek(True), note(), wings()]
    out = Image.new("RGBA", (64 * 8 + 20, sum(s.height * 8 + 10 for s in sheets) + 10), (40, 40, 48, 255))
    y = 10
    for s in sheets:
        out.alpha_composite(s.resize((s.width * 8, s.height * 8), Image.NEAREST), (10, y))
        y += s.height * 8 + 10
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "leek-fx-preview.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    out.save(p)
    print(p)
