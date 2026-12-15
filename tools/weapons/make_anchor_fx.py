"""Pixel art for Kyle's Hadal Knell (chained anchor), Claude Duet 2026-12-12. PLACEHOLDER until a real model exists.
Style Guide structure on his deep-sea palette: pale sea-foam highlight, barnacled iron + abyss-blue body, near-black
depths; crisp hard-alpha pixels, no glow.

  anchor()   16 x 16 item icon / Bedrock sprite: iron anchor (shank, stock, ring, curved arms with flukes), a few
             barnacle pixels, abyss-blue light in the shank
  chain()    8 x 32 chain strip (face-on links and edge-on bars along v), iron with abyss-blue glints
  ABYSS      chunk colours for the shared pop sheet (impacts, crush, Kraken's Maw)

  python tools/weapons/make_anchor_fx.py  -> build/weapons-packs/anchor-fx-preview.png
"""
from __future__ import annotations

import io
from pathlib import Path

from PIL import Image

FOAM, IRON_HI, IRON, IRON_DK, ABYSS, ABYSS_HI, BARNACLE, DEEP = (
    (214, 240, 236), (150, 160, 168), (92, 100, 110), (44, 48, 58), (24, 70, 140), (70, 150, 220), (196, 188, 160), (10, 14, 26))
ABYSS_CHUNKS = [FOAM, ABYSS_HI, ABYSS, IRON_DK]


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def anchor() -> Image.Image:
    rows = [
        "......RRRR......",
        ".....R....R.....",
        ".....R....R.....",
        "......RRRR......",
        "..SSSSSHSSSSSS..",
        ".......HA.......",
        ".......HA.......",
        ".......HA.......",
        ".......HAb......",
        ".......HA.......",
        ".F.....HA.....F.",
        ".FA....HA....AF.",
        "..AA...HA...AA..",
        "...AAA.HA.AAA...",
        "....AAAAAAAA....",
        "......DDDD......",
    ]
    cols = {"R": IRON_HI, "S": IRON, "H": IRON_HI, "A": IRON, "F": IRON_DK, "b": BARNACLE, "D": IRON_DK}
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in cols:
                px[x, y] = cols[ch] + (255,)
    for x, y in ((8, 6), (8, 9)):   # abyss-blue light deep in the shank
        px[x, y] = ABYSS_HI + (255,)
    for x, y in ((3, 13), (12, 12), (5, 4)):   # barnacles
        px[x, y] = BARNACLE + (255,)
    return im


def chain(rusted: bool = False) -> Image.Image:
    """rusted (2026-12-15): the same links in make_anchor3d's chain colours, to match the rusted anchor."""
    IRON_HI, IRON, IRON_DK, ABYSS_HI = ((142, 121, 100), (102, 84, 70), (38, 33, 31), (134, 71, 36)) if rusted else \
        (globals()["IRON_HI"], globals()["IRON"], globals()["IRON_DK"], globals()["ABYSS_HI"])
    im = Image.new("RGBA", (8, 32), (0, 0, 0, 0))
    px = im.load()
    for k in range(4):           # each 8 px: a face-on ring link, then an edge-on bar
        y0 = k * 8
        for y in range(y0, y0 + 5):
            for x in range(1, 7):
                edge = x in (1, 6) or y in (y0, y0 + 4)
                if edge:
                    px[x, y] = (IRON_HI if y == y0 else IRON) + (255,)
        px[2, y0 + 1] = ABYSS_HI + (255,)
        for y in range(y0 + 4, y0 + 9 if k < 3 else y0 + 8):
            px[3, y % 32] = IRON_DK + (255,)
            px[4, y % 32] = IRON + (255,)
    return im


if __name__ == "__main__":
    sheets = [anchor(), chain()]
    out = Image.new("RGBA", (200, 300), (30, 50, 70, 255))
    out.alpha_composite(sheets[0].resize((128, 128), Image.NEAREST), (10, 10))
    out.alpha_composite(sheets[1].resize((64, 256), Image.NEAREST), (150, 10))
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "anchor-fx-preview.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    out.save(p)
    print(p)
