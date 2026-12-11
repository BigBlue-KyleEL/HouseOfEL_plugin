"""Pixel textures for Cleaving Crescent's wave and Reaper's Hook's chain, in the approved "aggressive blood" slash style
(Kyle 2026-12-11: the crescent looked "way too much like the normal attack. I just want the same style not the exact
one. Let's make it bigger and messier. Add trail effects", and the hook chain was "still the particle effects only. Not
the standard style we have").

Same recipe as the slash ribbons (spikes/weapon-visuals/tools/add_slash_fx.py, imported for its palette, value noise,
hatch bursts and droplets): crisp hard-alpha pixels, white-hot edge, crimson body, near-black torn underside, crumbling
in hard chunks. Shapes of their own:

  wave   a crescent moon of a blade, thick in the middle with both horns tapering up, its top edge jagged, its underside
         torn into hanging streaks, a second ragged cut echoing under it, blood hatching at both horns and droplets
         everywhere. Same strip layout as the slash ribbon (5 panels x pw px, h px tall) so it wraps on the same
         geometry. Stages: r1 r2 (forms from the middle out), full, d1 d2 d3 (horns crumble first), and t1 t2 t3: the
         trail it leaves each tick, already eroded and a shade darker.
  chain  a strip of chain links (face-on rings and edge-on bars) along v, blood-spattered, 8 x 32 px per stage, four
         stages side by side (full, d1, d2, d3) for a particle flipbook / item models.

  python tools/weapons/make_blood_fx.py   -> writes previews to build/weapons-packs/blood-fx-preview.png
"""
from __future__ import annotations

import io
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

SPIKE_TOOLS = Path(r"D:/Projects/House of EL/spikes/weapon-visuals/tools")
sys.path.insert(0, str(SPIKE_TOOLS))
import add_slash_fx as slash  # noqa: E402  (palette, value_noise, smoothstep, _burst, _droplets, RIBBON_FORMS)

WAVE_STAGES = ("r1", "r2", "full", "d1", "d2", "d3", "t1", "t2", "t3")
CHAIN_STAGES = ("full", "d1", "d2", "d3")
CHAIN_W, CHAIN_H = 8, 32


def _poly(xs, a, b):
    return [(float(x), float(y)) for x, y in zip(xs, a)] + [(float(x), float(y)) for x, y in zip(xs[::-1], b[::-1])]


def draw_wave(form: str, rng) -> Image.Image:
    F = slash.RIBBON_FORMS[form]
    W, H = F["pw"] * slash.PANELS, F["h"]
    im, d, put = slash._canvas(W, H)
    xs = np.linspace(W * 0.015, W * 0.985, 140)
    s = (xs - xs[0]) / (xs[-1] - xs[0])                         # 0 left horn .. 1 right horn
    mid = np.sin(np.pi * s)                                      # 0 at the horns, 1 in the middle
    wave = (slash.value_noise(xs / (W * 0.2) + 4, 1.5, 0) - 0.5) * H * 0.10
    yc = H * 0.64 - H * 0.44 * (1 - mid) ** 1.2 + wave           # horns sweep up
    th = H * 0.46 * mid ** 1.1 + 0.8
    jag = (slash.value_noise(xs / (W * 0.018), 2.0, 2) - 0.5) * th * 0.38       # chunky spikes on the edge
    top = yc - th * 0.42 + jag
    bite = (slash.value_noise(xs / (W * 0.03), 6.0, 1) - 0.5) * th * 0.6
    bot = yc + th * 0.58 + bite
    d.polygon(_poly(xs, top, bot), fill=3)                       # torn dark underside
    d.polygon(_poly(xs, top, top + (bot - top) * 0.64), fill=2)  # crimson body
    d.polygon(_poly(xs, top, top + (bot - top) * 0.24), fill=1)  # bright band
    put(zip(xs, top), 1)
    put([(x, y) for x, y, w in zip(xs, top, th) if w > 2.0], 0)  # white-hot jagged edge
    put([(x, y + 1) for x, y, w in zip(xs, top, th) if w > 7.0], 0)
    # messy inner scribbles, back and forth
    for p in range(3):
        j = (slash.value_noise(xs / (W * 0.05) + 13 * p, 3.0 * p, (p + 3) % 6) - 0.5) * th * 0.6
        put(zip(xs[10:130], (yc + th * 0.08 + j)[10:130]), (3, 5, 4)[p])
    # a second ragged cut echoing under the first (the "messy double slash")
    e0, e1 = 25, 115
    echo = bot[e0:e1] + H * 0.08 + (slash.value_noise(xs[e0:e1] / (W * 0.04), 9.0, 4) - 0.5) * H * 0.08
    put(zip(xs[e0:e1], echo), 2)
    put([(x, y + 1) for x, y in zip(xs[e0:e1], echo)][::2], 3)
    # torn streaks hanging off the underside (the wave's own trail)
    for _ in range(int(W * 0.3)):
        a = rng.uniform(0.08, 0.92)
        ln = rng.uniform(0.03, 0.16) * mid[int(a * 139)]
        i0 = int(a * 139)
        i1 = min(139, int((a + ln) * 139) + 1)
        off = rng.uniform(0.3, 1.0) * th[i0] * 0.5 + rng.uniform(1, 4)
        put(zip(xs[i0:i1], bot[i0:i1] + off), int(rng.choice([2, 3, 3, 4, 5])))
    # blood hatching at both horns
    for side in (0, 1):
        for _ in range(int(W * 0.12)):
            f = rng.uniform(0, 0.22)
            x = W * (f if side == 0 else 1 - f)
            i = int(np.clip((x - xs[0]) / (xs[-1] - xs[0]) * 139, 0, 139))
            y = rng.uniform(top[i] - 3, bot[i] + 3)
            ang = np.radians(rng.uniform(-40, 40) + (0 if rng.random() < 0.5 else 180))
            ln = rng.uniform(0.02, 0.07) * W
            put([(x, y), (x + np.cos(ang) * ln, y + np.sin(ang) * ln)], int(rng.choice([1, 2, 3, 3, 4, 5])))
    # droplets all over, and chunky ones
    for _ in range(int(W * 0.3)):
        x, y = rng.uniform(0, W - 1), rng.uniform(H * 0.05, H - 1)
        c = int(rng.choice([1, 2, 3, 4]))
        if rng.random() < 0.3:
            d.rectangle([x, y, x + 1, y + 1], fill=c)
        else:
            d.point((x, y), fill=c)
    return im


def wave(form: str, stage: str) -> Image.Image:
    F = slash.RIBBON_FORMS[form]
    W, H = F["pw"] * slash.PANELS, F["h"]
    idx = np.array(draw_wave(form, np.random.default_rng(7 + 5 * ("n", "e").index(form)))).astype(int)
    idx[idx == 255] = -1
    u = np.arange(W)[None, :].repeat(H, 0)
    v = np.arange(H)[:, None].repeat(W, 1)
    centre = np.abs((u + 0.5) / W - 0.5) * 2                     # 0 middle .. 1 horns
    mask = idx >= 0
    if stage == "r1":
        mask &= centre < 0.45
    elif stage == "r2":
        mask &= centre < 0.8
    grain = slash.value_noise(u / 2.1 + 17, v / 2.1 + 3, 3) * 0.7 + slash.value_noise(u / 5.5, v / 5.5, 5) * 0.3
    dur = grain + 0.3 * (1 - centre)                             # the horns crumble first, the middle last
    if stage in ("d1", "d2", "d3"):
        k = ("d1", "d2", "d3").index(stage)
        mask &= dur > (0.42, 0.58, 0.70)[k]
        idx = np.where(idx == 0, 1, idx)
        if k >= 1:
            idx = np.where((idx >= 0) & (idx < 4), idx + 1, idx)
    if stage in ("t1", "t2", "t3"):                              # the trail: eroded, a shade darker, no white edge
        k = ("t1", "t2", "t3").index(stage)
        mask &= dur > (0.50, 0.62, 0.74)[k]
        idx = np.where((idx >= 0) & (idx < 4), idx + 1 + (k >= 1), idx)
    pal = np.array(slash.PAL[form], float)
    rgb = pal[np.clip(idx, 0, 5)]
    return Image.fromarray(np.dstack([rgb, mask[..., None] * 255.0]).clip(0, 255).astype(np.uint8), "RGBA")


def draw_chain(form: str) -> np.ndarray:
    """Palette indices (-1 = empty) of one chain tile, CHAIN_W x CHAIN_H, links along v."""
    rng = np.random.default_rng(31 + 3 * ("n", "e").index(form))
    im = Image.new("L", (CHAIN_W, CHAIN_H), 255)
    d = ImageDraw.Draw(im)
    for k in range(4):                                           # 4 links per 32 px, alternating ring / bar
        y0 = k * 8
        if k % 2 == 0:                                           # face-on ring
            d.rectangle([1, y0, 6, y0 + 8], fill=3)
            d.rectangle([2, y0 + 1, 5, y0 + 7], fill=2)
            d.rectangle([3, y0 + 2, 4, y0 + 6], fill=255)         # the hole
            d.line([(2, y0 + 1), (2, y0 + 6)], fill=1)            # lit left side
            d.point((2, y0 + 1), fill=0)
        else:                                                    # edge-on bar
            d.rectangle([3, y0 - 1, 4, y0 + 9], fill=3)
            d.line([(3, y0), (3, y0 + 8)], fill=2)
            d.point((3, y0 + 2), fill=1)
            d.point((3, y0 + 3), fill=0)
    idx = np.array(im).astype(int)
    idx[idx == 255] = -1
    for _ in range(10):                                          # blood flecks and drips on the links' sides
        x, y = int(rng.integers(0, CHAIN_W)), int(rng.integers(0, CHAIN_H))
        idx[y, x] = int(rng.choice([2, 3, 4, 5]))
        if rng.random() < 0.4 and y + 1 < CHAIN_H:
            idx[y + 1, x] = 4
    return idx


def chain_sheet(form: str) -> Image.Image:
    """All four chain stages side by side: (4 * CHAIN_W) x CHAIN_H."""
    base = draw_chain(form)
    v, u = np.mgrid[0:CHAIN_H, 0:CHAIN_W]
    grain = slash.value_noise(u / 1.6 + 7, v / 1.6 + 2, 2) * 0.7 + slash.value_noise(u / 4.0, v / 4.0, 1) * 0.3
    pal = np.array(slash.PAL[form], float)
    sheet = Image.new("RGBA", (CHAIN_W * len(CHAIN_STAGES), CHAIN_H), (0, 0, 0, 0))
    for k, stage in enumerate(CHAIN_STAGES):
        idx = base.copy()
        mask = idx >= 0
        if k >= 1:
            mask &= grain > (0.36, 0.52, 0.66)[k - 1]
            idx = np.where(idx == 0, 1, idx)
            if k >= 2:
                idx = np.where((idx >= 0) & (idx < 4), idx + 1, idx)
        rgb = pal[np.clip(idx, 0, 5)]
        tile = Image.fromarray(np.dstack([rgb, mask[..., None] * 255.0]).clip(0, 255).astype(np.uint8), "RGBA")
        sheet.paste(tile, (k * CHAIN_W, 0))
    return sheet


def chain(form: str, stage: str) -> Image.Image:
    k = CHAIN_STAGES.index(stage)
    return chain_sheet(form).crop((k * CHAIN_W, 0, (k + 1) * CHAIN_W, CHAIN_H))


def png(im: Image.Image) -> bytes:
    b = io.BytesIO()
    im.save(b, "PNG", optimize=True)
    return b.getvalue()


def preview(path: Path):
    rows = [[wave(f, s) for s in WAVE_STAGES] for f in ("n", "e")]
    cw = max(r[0].size[0] for r in rows) + 4
    heights = [r[0].size[1] + 4 for r in rows]
    sheet = Image.new("RGBA", (cw * len(WAVE_STAGES), sum(heights) + CHAIN_H + 8), (70, 78, 64, 255))
    y = 0
    for r, h in zip(rows, heights):
        for i, im in enumerate(r):
            sheet.alpha_composite(im, (i * cw + 2, y + 2))
        y += h
    for i, f in enumerate(("n", "e")):
        sheet.alpha_composite(chain_sheet(f), (i * 40 + 2, y + 4))
    sheet = sheet.resize((sheet.size[0] * 5, sheet.size[1] * 5), Image.NEAREST)
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)
    return path


if __name__ == "__main__":
    print(preview(Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "blood-fx-preview.png"))
