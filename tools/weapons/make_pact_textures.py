"""Pact link-marker cube textures (Kyle 2026-11-06), shared by the Java client mod and the Bedrock pack.

Writes fabric/src/client/resources/assets/houseofel/textures/fx/pact.png and pact_e.png: 16x4 pixels, four 4x4 cube-face
tiles side by side (the same layout EclipseAura's cube() expects: swatch k = the k-th quarter of the width).
Style Guide palette, crisp pixels only (no gradients):
  * Normal  - white-hot edge, blood-crimson body, near-black depths.
  * Eclipse - darker near-black crimson with violet flecks (no white-hot; the edge is a deep crimson).
port_spike_packs.py copies these exact files into the Bedrock pack. Deterministic; no PIL needed.
Run:  python tools/weapons/make_pact_textures.py
"""
from __future__ import annotations

import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "fabric/src/client/resources/assets/houseofel/textures/fx"

NORMAL = {"W": (255, 232, 240), "C": (204, 23, 73), "D": (122, 10, 38), "K": (26, 0, 16)}
ECLIPSE = {"R": (110, 10, 34), "P": (74, 10, 58), "D": (48, 4, 22), "K": (18, 0, 10), "V": (122, 46, 158)}

# four 4x4 tiles per form, rows top to bottom
NORMAL_TILES = [
    ["WWCC", "WCCD", "CCDK", "CDKK"],
    ["CWCD", "CCDD", "DDKK", "CDKK"],
    ["DCCD", "CWCD", "CCDK", "DDKK"],
    ["KDCW", "DCCC", "DCDK", "KDKK"],
]
ECLIPSE_TILES = [
    ["RRPD", "RPDK", "PDKK", "DKVK"],
    ["PRDD", "DDVK", "DKKK", "KDKK"],
    ["DRRD", "RPDK", "DDKV", "KKKK"],
    ["KDRR", "VDPD", "DPDK", "KKDK"],
]


def png(width: int, height: int, rows: list[list[tuple[int, int, int]]]) -> bytes:
    raw = b"".join(b"\x00" + b"".join(bytes((r, g, b, 255)) for r, g, b in row) for row in rows)

    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def sheet(tiles: list[list[str]], palette: dict) -> bytes:
    rows = []
    for y in range(4):
        rows.append([palette[tiles[t][y][x]] for t in range(4) for x in range(4)])
    return png(16, 4, rows)


def build() -> dict[str, bytes]:
    return {"pact.png": sheet(NORMAL_TILES, NORMAL), "pact_e.png": sheet(ECLIPSE_TILES, ECLIPSE)}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, data in build().items():
        (OUT / name).write_bytes(data)
        print(f"wrote {OUT / name} ({len(data)} bytes)")


if __name__ == "__main__":
    main()
