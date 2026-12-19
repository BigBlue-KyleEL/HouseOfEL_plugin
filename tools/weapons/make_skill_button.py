"""Bedrock skill-button art (Kyle 2026-11-06): miriyoku's Veil Step and Reaper's Hook (2026-11-21) buttons.

Crisp pixel art, no glow, gold or gradients (Weapon Effects Style Guide):
  * square near-black #14080C background with a hard crimson #B3122A border;
  * a white-hot #FFF3EE right-pointing chevron with three crimson #C8102E streaks on its left.
The pressed picture swaps the border to white-hot so a tap shows. Drawn on a 20x20 grid and scaled up 4x
(80x80 pixels) by repeating pixels, so it stays crisp even if the game smooths UI images.
port_spike_packs.py imports build(); run this file to write preview PNGs:  python tools/weapons/make_skill_button.py [dir]
"""
from __future__ import annotations

import struct
import sys
import zlib
from pathlib import Path

SCALE = 4
COLORS = {"K": (0x14, 0x08, 0x0C), "B": (0xB3, 0x12, 0x2A), "W": (0xFF, 0xF3, 0xEE), "C": (0xC8, 0x10, 0x2E),
          "D": (0x4A, 0x06, 0x12)}

# 20x20: B border (2 px), K background, W chevron, C streaks
VEIL_STEP = [
    "BBBBBBBBBBBBBBBBBBBB",
    "BBBBBBBBBBBBBBBBBBBB",
    "BBKKKKKKKKKKKKKKKKBB",
    "BBKKKKKKKKKKKKKKKKBB",
    "BBKKKKKKKWWKKKKKKKBB",
    "BBKKKKKKKKWWKKKKKKBB",
    "BBKKKCCCCKKWWKKKKKBB",
    "BBKKKKKKKKKKWWKKKKBB",
    "BBKKKKKKKKKKKWWKKKBB",
    "BBKCCCCCCCCKKKWWKKBB",
    "BBKCCCCCCCCKKKWWKKBB",
    "BBKKKKKKKKKKKWWKKKBB",
    "BBKKKKKKKKKKWWKKKKBB",
    "BBKKKCCCCKKWWKKKKKBB",
    "BBKKKKKKKKWWKKKKKKBB",
    "BBKKKKKKKWWKKKKKKKBB",
    "BBKKKKKKKKKKKKKKKKBB",
    "BBKKKKKKKKKKKKKKKKBB",
    "BBBBBBBBBBBBBBBBBBBB",
    "BBBBBBBBBBBBBBBBBBBB",
]


# Reaper's Hook (Kyle 2026-11-21): a white-hot hook hanging from a crimson chain, point and barb on the left.
def _hook_grid() -> list[str]:
    g = [list("BB" + "K" * 16 + "BB") for _ in range(20)]
    g[0] = g[1] = g[18] = g[19] = list("B" * 20)
    def put(r, c, ch):
        g[r][c] = ch
    for r, c in [(3, 11), (3, 12), (4, 10), (4, 13), (5, 11), (5, 12), (6, 11), (6, 12)]:   # chain links
        put(r, c, "C")
    for r in range(7, 13):                                    # shaft
        put(r, 11, "W"); put(r, 12, "W")
    for c in range(7, 13):                                    # bottom of the curve
        put(13, c, "W")
    for c in range(8, 12):
        put(14, c, "W")
    for r in range(9, 13):                                    # the point rising on the left
        put(r, 6, "W"); put(r, 7, "W")
    put(10, 8, "W")                                           # barb
    for c in range(9, 11):                                    # crimson underside
        put(15, c, "C")
    return ["".join(row) for row in g]


REAPERS_HOOK = _hook_grid()


# Cleaving Crescent (Kyle 2026-12-09): a crescent blade opening to the lower left: white-hot outer edge, crimson body,
# near-black-crimson depths along the inner curve (Style Guide palette; no gold, glow or gradients).
def _crescent_grid() -> list[str]:
    g = [list("BB" + "K" * 16 + "BB") for _ in range(20)]
    g[0] = g[1] = g[18] = g[19] = list("B" * 20)
    cx, cy, r_out = 9.5, 9.5, 7.3         # outer circle
    ix, iy, r_in = 5.9, 13.1, 6.6         # inner circle, offset toward the lower left: what is cut away
    for y in range(2, 18):
        for x in range(2, 18):
            px, py = x + 0.5, y + 0.5
            d_out = ((px - cx) ** 2 + (py - cy) ** 2) ** 0.5
            d_in = ((px - ix) ** 2 + (py - iy) ** 2) ** 0.5
            if d_out > r_out or d_in < r_in:
                continue
            if d_out > r_out - 1.2:
                g[y][x] = "W"                 # the cutting edge
            elif d_in < r_in + 1.1:
                g[y][x] = "D"                 # depths along the inner curve
            else:
                g[y][x] = "C"
    return ["".join(row) for row in g]


CLEAVING_CRESCENT = _crescent_grid()


# Twin Rifts (Kyle 2026-12-19, for its cooldown): two ragged diamond tears, white-hot cores, a crimson thread between them.
def _rifts_grid() -> list[str]:
    g = [list("BB" + "K" * 16 + "BB") for _ in range(20)]
    g[0] = g[1] = g[18] = g[19] = list("B" * 20)
    for cx, cy in ((5.5, 7.5), (13.5, 11.5)):
        for y in range(2, 18):
            for x in range(2, 18):
                d = abs(x - cx) / 2.6 + abs(y - cy) / 5.6
                if d <= 1:
                    g[y][x] = "W" if d < .42 else "C" if d < .85 else "D"
    for x, y in ((8, 9), (9, 9), (10, 10)):
        g[y][x] = "C"
    return ["".join(row) for row in g]


TWIN_RIFTS = _rifts_grid()


def png(rows: list[list[tuple[int, int, int]]]) -> bytes:
    h, w = len(rows), len(rows[0])
    raw = b"".join(b"\x00" + b"".join(bytes((r, g, b, 255)) for r, g, b in row) for row in rows)

    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def picture(grid: list[str], border: str = "B") -> bytes:
    assert len(grid) == 20 and all(len(r) == 20 for r in grid)
    rows = []
    for line in grid:
        row = []
        for ch in line:
            row += [COLORS[border if ch == "B" else ch]] * SCALE
        rows += [row] * SCALE
    return png(rows)


def build() -> dict[str, bytes]:
    """file name (under textures/ui/hel_weapons/) -> PNG"""
    return {"skill_veil.png": picture(VEIL_STEP), "skill_veil_pressed.png": picture(VEIL_STEP, border="W"),
            "skill_hook.png": picture(REAPERS_HOOK), "skill_hook_pressed.png": picture(REAPERS_HOOK, border="W"),
            "skill_crescent.png": picture(CLEAVING_CRESCENT),
            "skill_crescent_pressed.png": picture(CLEAVING_CRESCENT, border="W")}


if __name__ == "__main__":
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(".")
    out.mkdir(parents=True, exist_ok=True)
    for name, data in build().items():
        (out / name).write_bytes(data)
        print(f"wrote {out / name}")
