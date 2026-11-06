"""Bedrock skill-button art, PREVIEW (Kyle 2026-11-06): miriyoku's Veil Step button.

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
COLORS = {"K": (0x14, 0x08, 0x0C), "B": (0xB3, 0x12, 0x2A), "W": (0xFF, 0xF3, 0xEE), "C": (0xC8, 0x10, 0x2E)}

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
    return {"skill_veil.png": picture(VEIL_STEP), "skill_veil_pressed.png": picture(VEIL_STEP, border="W")}


if __name__ == "__main__":
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(".")
    out.mkdir(parents=True, exist_ok=True)
    for name, data in build().items():
        (out / name).write_bytes(data)
        print(f"wrote {out / name}")
