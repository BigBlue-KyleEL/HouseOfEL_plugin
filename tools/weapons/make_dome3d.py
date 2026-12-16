"""Breakwater's dome (Kyle 2026-12-15: "standard style ... watery, depth, gloomy vibes ... surprise me").

  dome       a stepped voxel hemisphere, seen from both sides. 8 looping frames: near-black depths at the bottom thinning
             to see-through water at the top (hard dithered pixels, so nothing blends or hides real water), a web of
             caustic light that crawls over it, foam where it meets the ground.
  leviathan  the surprise: the silhouette of something huge with a glowing lure, swimming round inside the wall.

  python tools/weapons/make_dome3d.py   -> counts + build/weapons-packs/dome3d-preview.png
"""
from __future__ import annotations

import math
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

import make_anchor3d as a3

R = 20                      # dome radius in voxels = model px
TEX = 2                     # texels a voxel
FRAMES = 8
DEEP, NIGHT, ABYSS, ABYSS_HI, FOAM = (8, 12, 22), (14, 32, 62), (24, 70, 140), (70, 150, 220), (214, 240, 236)
BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 + 1 / 32


@lru_cache(maxsize=None)
def dome_voxels():
    return {(x, y, z): "water" for x in range(-R, R) for y in range(0, R) for z in range(-R, R)
            if math.sqrt((x + .5) ** 2 + (y + .5) ** 2 + (z + .5) ** 2) <= R}


a3.SHAPES["dome"] = dome_voxels


@lru_cache(maxsize=None)
def faces():
    """[(rect, atlas spot)] without the floor."""
    size, placed = a3.layout("dome")
    return size, [(r, o) for r, o in placed if r[2] != "down"]


def _noise(p, scale):
    g = a3._G
    q = p / scale + 100
    i = np.floor(q).astype(int)
    f = q - i
    f = f * f * (3 - 2 * f)
    v = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = np.where(dx, f[..., 0], 1 - f[..., 0]) * np.where(dy, f[..., 1], 1 - f[..., 1]) * np.where(dz, f[..., 2], 1 - f[..., 2])
                v = v + w * g[(i[..., 0] + dx) % 24, (i[..., 1] + dy) % 24, (i[..., 2] + dz) % 24]
    return v


@lru_cache(maxsize=None)
def frame(k: int) -> Image.Image:
    size, placed = faces()
    img = np.zeros((size * TEX, size * TEX, 4), np.uint8)
    phi = 2 * math.pi * k / FRAMES
    drift = np.array([math.cos(phi), 0.7 * math.sin(phi), math.sin(phi)]) * 1.5
    for rect, (ox, oy) in placed:
        axis, sign, face, layer, (a0, a1), (b0, b1) = rect
        u, v = a3.UV_AXES[axis]
        na, nb = (a1 - a0) * TEX, (b1 - b0) * TEX
        A, B = np.meshgrid(np.arange(na), np.arange(nb), indexing="xy")
        p = np.zeros((nb, na, 3))
        p[..., axis] = layer + (1 if sign > 0 else 0)
        p[..., u], p[..., v] = a0 + (A + .5) / TEX, b0 + (B + .5) / TEX
        h = np.clip(p[..., 1] / R, 0, 1)
        warp = p + drift + 2.2 * (_noise(p + 40, 6.0) - .5)[..., None]
        web = np.minimum(np.abs(_noise(warp, 3.6) - .5), np.abs(_noise(warp + 31, 4.4) - .5) * 1.2)
        depth = _noise(p - drift * 0.6 + 70, 7.0)
        # body: dithered, dense below, open above
        dens = np.clip(0.80 - 0.85 * h + 0.35 * (depth - .5), 0.06, 0.86)
        ga, gb = (A + a0 * TEX) % 4, (B + b0 * TEX) % 4
        body = BAYER[ga, gb] < dens
        tone = h + 0.5 * (depth - .5)
        col = np.where((tone < .22)[..., None], DEEP, np.where((tone < .55)[..., None], NIGHT, ABYSS))
        alpha = body.copy()
        line, core = web < 0.034 + 0.012 * h, web < 0.011 + 0.008 * h
        col = np.where(line[..., None], np.where((h > .3)[..., None], ABYSS_HI, ABYSS), col)
        col = np.where(core[..., None], np.where((h > .34)[..., None], FOAM, ABYSS_HI), col)
        alpha |= line
        crest = 0.035 + 0.06 * _noise(p * [1, 0, 1] + drift * 1.6, 1.9)
        foam = h < crest
        col = np.where(foam[..., None], np.where((h < crest * .55)[..., None], FOAM, ABYSS_HI), col)
        alpha |= foam
        block = np.dstack([col.astype(np.uint8), np.where(alpha, 255, 0).astype(np.uint8)])
        img[oy * TEX:oy * TEX + nb, ox * TEX:ox * TEX + na] = block
    return Image.fromarray(img, "RGBA")


def java_texture() -> Image.Image:
    s = faces()[0] * TEX
    out = Image.new("RGBA", (s, s * FRAMES))
    for k in range(FRAMES):
        out.paste(frame(k), (0, s * k))
    return out


OPP = {"east": "west", "west": "east", "up": "down", "down": "up", "south": "north", "north": "south"}


def java_elements() -> list[dict]:
    keep = {id(r) for r, _ in faces()[1]}
    out = []
    for e, (rect, _) in zip(a3.java_elements("dome"), a3.layout("dome")[1]):
        if id(rect) not in keep:
            continue
        (f, d), = e["faces"].items()
        l, t, r, b = d["uv"]
        back = [l, b, r, t] if f == "up" else [r, t, l, b]      # the same texels seen from behind
        e["faces"][OPP[f]] = {"uv": back, "texture": d["texture"]}
        out.append(e)
    return out


def bedrock_geometry(ident: str) -> dict:
    g = a3.bedrock_geometry("dome", ident, bone="dome")
    b = g["minecraft:geometry"][0]
    keep = [r[2] != "down" for r, _ in a3.layout("dome")[1]]
    b["bones"][0]["cubes"] = [c for c, k in zip(b["bones"][0]["cubes"], keep) if k]      # alphatest draws both sides
    b["description"].update(visible_bounds_width=40, visible_bounds_height=40)
    return g


# ------------------------------------------------------------------ the leviathan: a sprite bent round inside the wall
LR = 33.5                   # its ring, in half px
L_LEN, L_H = 84, 26


@lru_cache(maxsize=None)
def sprite():
    """{(i, j): tone}: an abyssal angler-serpent, head at high i, j up."""
    out = {}
    for i in range(L_LEN):
        s = i / (L_LEN - 1)
        mid = 12 + 3.2 * math.sin(s * 8.2) * (1 - s * .6)
        half = 0.7 + 6.6 * max(0, s) ** 1.35 if s < .86 else 7.2 * math.sqrt(max(0, 1 - ((s - .80) / .2) ** 2))
        for j in range(L_H):
            d = j + .5 - mid
            if abs(d) < half:
                out[(i, j)] = 2 if d > half - 1.1 else 0 if d < half * .2 else 1
        if s < .13 and abs(12 + 3.2 * math.sin(s * 8.2) - 0) :          # forked tail
            for j in range(L_H):
                q = abs(j + .5 - mid)
                if (0.13 - s) * 55 - 1.6 < q < (0.13 - s) * 55 + 1.2:
                    out[(i, j)] = 1
        if .34 < s < .70:                                              # ragged back fin
            top = mid + half
            for j in range(L_H):
                if top <= j + .5 < top + 4.2 * math.sin((s - .34) / .36 * math.pi) * (1 if i % 5 < 3 else .45):
                    out[(i, j)] = 1
        if .60 < s < .70:                                              # side fin hanging down
            for j in range(L_H):
                if mid - half - (s - .60) * 60 < j + .5 <= mid - half + 1:
                    out[(i, j)] = 1
    for i in range(70, 84):                                            # open jaw, teeth
        y = 10 - (i - 70) * .12
        for j in range(L_H):
            if abs(j + .5 - y) < (i - 69) * .16:
                out.pop((i, j), None)
                if (i % 3 == 0) and abs(j + .5 - y) > (i - 69) * .16 - 1.1:
                    out[(i, j)] = 4
    for dx in (0, 1):
        for dy in (0, 1):
            out[(74 + dx, 14 + dy)] = 4 if dx + dy else 3               # the eye
    for n in range(12):                                                # lure stalk
        t = n / 11
        out[(int(69 + 14 * t), int(min(L_H - 1, 18 + 6 * math.sin(t * 2.2))))] = 1
    for i in (82, 83):
        for j in (21, 22):
            out[(i, j)] = 3
    return out


TONES = [(4, 7, 14), (10, 18, 36), (24, 70, 140), (214, 240, 236), (112, 170, 200)]


@lru_cache(maxsize=None)
def leviathan_voxels():
    sp, out = sprite(), {}
    for x in range(-36, 36):
        for z in range(-36, 36):
            r = math.hypot(x + .5, z + .5)
            if abs(r - LR) > .75:
                continue
            i = int(math.atan2(z + .5, x + .5) % (2 * math.pi) * LR)
            for j in range(L_H):
                if (i, j) in sp:
                    out[(x, j, z)] = ("tone", sp[(i, j)])
    return out


a3.SHAPES["leviathan"] = leviathan_voxels
_colour = a3.colour
a3.colour = lambda vox, key, n: TONES[vox[key][1]] if isinstance(vox[key], tuple) else _colour(vox, key, n)


def leviathan_java() -> list[dict]:
    els = a3.java_elements("leviathan")
    for e in els:
        for k in ("from", "to"):
            e[k] = [8 + (q - 8) / 2 for q in e[k]]
    return els


def leviathan_bedrock(ident: str) -> dict:
    g = a3.bedrock_geometry("leviathan", ident, bone="body")
    b = g["minecraft:geometry"][0]
    for c in b["bones"][0]["cubes"]:
        c["origin"], c["size"] = [q / 2 for q in c["origin"]], [q / 2 for q in c["size"]]
    b["description"].update(visible_bounds_width=40, visible_bounds_height=40)
    return g


def preview() -> Image.Image:
    """Painter's render of the dome from outside and from the middle, with the leviathan."""
    px = 520
    W = Image.new("RGB", (px * 2, px), (96, 120, 112))
    out = np.array(W)
    size, placed = faces()
    quads = [(r, o, np.array(frame(2)), TEX, 1.0) for r, o in placed]
    quads += [(r, o, np.array(a3.texture("leviathan")), 1, .5) for r, o in a3.layout("leviathan")[1]]
    for view in (0, 1):
        zb = np.full((px, px), 1e9)
        for rect, (ox, oy), tex, T, sc in quads:
            axis, sign, face, layer, (a0, a1), (b0, b1) = rect
            u, v = a3.UV_AXES[axis]
            n = 5 if view else 3
            A, B = np.meshgrid((np.arange((a1 - a0) * T * n) + .5) / n, (np.arange((b1 - b0) * T * n) + .5) / n)
            c = tex[(oy * T + B).astype(int), (ox * T + A).astype(int)]
            p = np.zeros(A.shape + (3,))
            p[..., axis], p[..., u], p[..., v] = layer + (sign > 0), a0 + A / T, b0 + B / T
            p = p * sc
            if view == 0:
                q = p - [0, 9, 0]
                cp, spn = math.cos(.35), math.sin(.35)
                X, Y, Z = q[..., 0], q[..., 1] * cp - q[..., 2] * spn * -1 * -1, -(q[..., 2] * cp + q[..., 1] * spn)
                sx, sy = px / 2 + X * 12, px / 2 - Y * 12
            else:
                q = p - [0, 2.3, 0]
                X, Y, Z = q[..., 0], q[..., 1], q[..., 2]
                sx, sy = px / 2 + X / np.maximum(Z, .1) * 250, px * .7 - Y / np.maximum(Z, .1) * 250
            ok = (c[..., 3] > 0) & (sx >= 0) & (sx < px - 1) & (sy >= 0) & (sy < px - 1) & ((view == 0) | (Z > .5))
            for i, j, d, col in zip(sy[ok].astype(int), sx[ok].astype(int), Z[ok], c[ok]):
                if d < zb[i, j]:
                    zb[i, j] = d
                    out[i, j + view * px] = col[:3]
    return Image.fromarray(out)


if __name__ == "__main__":
    print("dome", len(faces()[1]), "faces, atlas", faces()[0] * TEX, "| leviathan", len(a3.rects("leviathan")), a3.layout("leviathan")[0],
          "| ring", len(a3.rects("ring")))
    a3.check_java("ring")
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "dome3d-preview.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    preview().save(p)
    print(p)
