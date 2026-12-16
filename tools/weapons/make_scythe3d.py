"""miriyoku's Eclipse Scythe in the chunky voxel style of the Hadal Knell (Kyle 2026-12-16: "a version of her weapon in
the style same as the Sunset Bubbler, the leek, and Hadal Knell. I really like how Hadal Knell turned out").

Sculpted over the approved design's measured outline: same size, grips, orb place and blade side in both forms, so every
hold, swing, back-carry and aura made for the approved models fits. 1 voxel = 0.4 model units = 1 px in her hand (the
anchor's is 0.8). Blades are real wedges: thin gold cutting edge, thick back; the orb is a ball, the shaft is round.

  normal, eclipse      a3.SHAPES["scythe_n" / "scythe_e"]
  java_elements(form)  in the approved Java model's space (its "display" block is used as it is)
  bedrock_bones(...)   the two bones of the approved Bedrock geometry (third / first person) with the new cubes

  python tools/weapons/make_scythe3d.py   -> counts + build/weapons-packs/scythe3d-preview.png
"""
from __future__ import annotations

import math
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

import make_anchor3d as a3

UNIT = 0.4
VOID = [(12, 9, 20), (23, 17, 36), (37, 27, 56), (56, 41, 82), (82, 60, 116)]
VEIN = [(92, 58, 138), (134, 88, 186), (186, 140, 228)]
GOLD = [(84, 50, 18), (132, 86, 30), (184, 132, 50), (222, 178, 82), (250, 226, 150)]
WRAP = [(34, 18, 46), (54, 29, 70), (76, 42, 96), (100, 58, 122)]


# ------------------------------------------------------------------ 2D helpers (voxel coordinates, x right, y up)

def _seg(px, py, a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    if dx == dy == 0:
        return math.hypot(px - a[0], py - a[1]), 0
    t = max(0.0, min(1.0, ((px - a[0]) * dx + (py - a[1]) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - a[0] - dx * t, py - a[1] - dy * t), t


def _line(px, py, pts):
    return min(_seg(px, py, a, b)[0] for a, b in zip(pts, pts[1:]))


def _inside(px, py, poly):
    c = False
    for (x0, y0), (x1, y1) in zip(poly, poly[1:] + poly[:1]):
        if (y0 > py) != (y1 > py) and px < (x1 - x0) * (py - y0) / (y1 - y0) + x0:
            c = not c
    return c


def _smooth(pts, n=4):
    """Catmull-Rom through the points."""
    p = [np.array(q, float) for q in pts]
    p = [2 * p[0] - p[1]] + p + [2 * p[-1] - p[-2]]
    out = []
    for i in range(1, len(p) - 2):
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * (2 * p[i] + (p[i + 1] - p[i - 1]) * t + (2 * p[i - 1] - 5 * p[i] + 4 * p[i + 1] - p[i + 2]) * t * t
                                    + (3 * p[i] - p[i - 1] - 3 * p[i + 1] + p[i + 2]) * t ** 3)))
    return out + [tuple(p[-2])]


class Sculpt:
    def __init__(self):
        self.v = {}

    def put(self, x, y, half, part, over=True):
        for z in range(-6, 6):
            if abs(z + .5) < half and (over or (x, y, z) not in self.v):
                self.v[(x, y, z)] = part

    def plate(self, poly, gold, thick, edge=1.0, slope=.62, base=.75, inlay=None):
        """A bevelled plate: thickest inside, thin at its outline; gold along the {gold} lines, {inlay} = raised gold line."""
        xs, ys = [p[0] for p in poly], [p[1] for p in poly]
        ring = poly + poly[:1]
        for x in range(math.floor(min(xs)) - 1, math.ceil(max(xs)) + 1):
            for y in range(math.floor(min(ys)) - 1, math.ceil(max(ys)) + 1):
                px, py = x + .5, y + .5
                d = _line(px, py, ring)
                if not _inside(px, py, poly):
                    if d > .28:
                        continue
                    d = 0
                g = min((_line(px, py, l) for l in gold), default=9)
                if inlay and _line(px, py, inlay) < .62 and d > 1:
                    self.put(x, y, min(thick, base + slope * d) + 1, "gold")
                else:
                    self.put(x, y, min(thick, base + slope * d), "gold" if g < edge else "void")

    def rod(self, pts, r, part="void", bands=(), wraps=(), grow=.55):
        for x in range(-8, 10):
            for y in range(math.floor(pts[-1][1]), math.ceil(pts[0][1])):
                px, py = x + .5, y + .5
                for a, b in zip(pts, pts[1:]):
                    if b[1] <= py <= a[1]:
                        cx = a[0] + (b[0] - a[0]) * (a[1] - py) / (a[1] - b[1])
                        break
                band = any(abs(py - q) < .75 for q in bands)
                wrap = any(lo < py < hi for lo, hi in wraps)
                rr = r + (grow + .35 if band else .3 if wrap else 0)
                for z in range(-4, 4):
                    if math.hypot(px - cx, z + .5) < rr:
                        self.v[(x, y, z)] = "gold" if band else "wrap" if wrap else part

    def ball(self, c, r, part):
        for x in range(math.floor(c[0] - r), math.ceil(c[0] + r)):
            for y in range(math.floor(c[1] - r), math.ceil(c[1] + r)):
                for z in range(-math.ceil(r), math.ceil(r)):
                    if math.sqrt((x + .5 - c[0]) ** 2 + (y + .5 - c[1]) ** 2 + (z + .5) ** 2) < r:
                        self.v[(x, y, z)] = part

    def moon(self, co, ro, ci, ri, thick, part="void", keep=None, rim=1.3, base=1.0):
        """Crescent: inside the outer circle, outside the inner one; gold along the inner edge."""
        for x in range(math.floor(co[0] - ro), math.ceil(co[0] + ro)):
            for y in range(math.floor(co[1] - ro), math.ceil(co[1] + ro)):
                px, py = x + .5, y + .5
                o, i = ro - math.hypot(px - co[0], py - co[1]), math.hypot(px - ci[0], py - ci[1]) - ri
                if o < 0 or i < 0 or keep and not keep(px, py):
                    continue
                self.put(x, y, min(thick, base + .7 * min(o, i + .6)), "gold" if i < rim else part)

    def charm(self, hook, x, y):
        """A little chain and a shield charm hanging beside the shaft."""
        s = 1 if x > hook[0] else -1
        for k in range(hook[0], x + s, s):
            self.v[(k, hook[1], 0)] = self.v[(k, hook[1], -1)] = "gold"
        for k in range(y + 5, hook[1]):
            self.v[(x, k, 0 if k % 2 else -1)] = "gold"
        for dy, w in ((4, 2), (3, 2), (2, 2), (1, 1), (0, 0)):
            for dx in range(-w, w + 1):
                rim = abs(dx) == w or dy in (0, 4)
                for z in (-1, 0):
                    self.v[(x + dx, y + dy, z)] = "gold" if rim else "wrap"


@lru_cache(maxsize=None)
def normal_voxels():
    s = Sculpt()
    top = _smooth([(1.5, 19.2), (-5, 19.4), (-11, 18.4), (-16.5, 16.4), (-21.4, 13.4), (-25.4, 10), (-28.4, 6.2)])
    low = _smooth([(-28.4, 6.2), (-24.5, 8.2), (-21, 9.6), (-16.5, 10.9), (-11.5, 11.5), (-6.5, 11.4), (-2, 9.8)])
    s.plate(top + low, [low], 2.9, edge=1.15, inlay=_smooth([(-3, 17.2), (-9, 17), (-14.5, 15.4), (-19, 13)]))
    up = [(1.5, 14), (3.6, 19), (7.6, 24.5), (7.6, 18.6), (8, 14.5), (3, 12.5)]          # the two back spikes
    s.plate(up, [[(3.6, 19), (7.6, 24.5), (7.6, 18.6)]], 2.2, edge=.9)
    dn = [(3, 16.5), (7.6, 15.6), (11.6, 10), (6, 11), (3, 10.4)]
    s.plate(dn, [[(7.6, 15.6), (11.6, 10), (6, 11)]], 2.2, edge=.9)
    neck = [(-4.2, 12.4), (-1.6, 8.6), (-.2, 6.8), (1.8, 6.8), (3.2, 8.6), (5.4, 12.4), (1, 15)]
    s.plate(neck, [[(-4.2, 12.4), (-1.6, 8.6), (-.2, 6.8)], [(1.8, 6.8), (3.2, 8.6), (5.4, 12.4)]], 2.6, base=1.4)
    s.moon((.6, 14.4), 6.3, (2.0, 15.8), 4.5, 3.7, part="gold", base=3.1)
    s.ball((1.7, 15.5), 3.5, "orb")
    s.rod([(1, 8), (.7, 3), (-.2, -4), (.3, -12), (.8, -19)], 1.35, bands=(6.6, 3.2, -3.8, -9.4, -14.4), wraps=((-3.8, 3.2), (-14.4, -9.4)))
    s.ball((.7, -17.6), 1.9, "gold")
    s.moon((.8, -19.4), 4.2, (.8, -17.2), 3.9, 1.6, part="gold", keep=lambda x, y: y < -18)
    s.plate([(-.4, -19), (2, -19), (1.4, -22.4), (.2, -22.4)], [], 1.2)
    s.charm((2, 6), 5, -2)
    return s.v


@lru_cache(maxsize=None)
def eclipse_voxels():
    s = Sculpt()
    top = _smooth([(1, 24.6), (5, 24.6), (9.5, 26), (16.5, 25.4), (24.5, 22.2), (31.5, 17.2), (37.4, 10.6), (41, 4.2), (43, -1.4)])
    low = _smooth([(43, -1.4), (39.4, 3.4), (33.6, 8.6), (26.8, 12.2), (20, 14.4), (13.4, 15.4), (9.6, 15.4)])
    jaw = [(9.6, 15.4), (7.4, 13), (6, 16), (1.6, 18.2), (5, 19.6), (5.6, 21.6), (4.4, 23.2), (1, 24.6)]
    s.plate(top + low + jaw[1:-1], [low, jaw], 3.1, edge=1.35, slope=.55, inlay=_smooth([(8, 23.4), (14, 23.4), (21, 21.6), (28, 17.6), (34, 12)]))
    horn_in = _smooth([(5, 29), (1, 25.4), (-3, 22.4), (-7, 20.6), (-11.6, 15.6)])
    s.plate(_smooth([(-11.6, 15.6), (-10.6, 20.4), (-6.8, 24.8), (-2, 27.4), (5, 29)]) + horn_in[1:-1], [horn_in], 2.2, edge=1.2)
    throat = [(-11, 17.4), (-7.6, 11.6), (-5, 6.8), (-2, 3), (1.4, 3), (2.4, 6.6), (-1, 8), (-5, 12), (-5.4, 15.6)]
    s.plate(throat, [[(-7.6, 11.6), (-5, 6.8), (-2, 3)], [(-11, 17.4), (-5.4, 15.6)]], 2.6, base=1.1)
    s.moon((.1, 13.2), 8.7, (2.3, 14.4), 6.4, 3.2, rim=1.5)
    s.ball((1.6, 13.8), 4.5, "orb")
    s.put(1, 8, 1.2, "gold"); s.put(1, 9, 1.2, "gold"); s.put(0, 8, 1.2, "gold")
    s.rod([(-.2, 4), (.5, -2), (1.5, -7.5), (2.3, -13), (2.6, -18), (2, -22)], 1.5, bands=(2.8, -2.3, -8.1, -10.9, -16.9, -19.6),
          wraps=((-2.3, 2.8), (-16.9, -10.9)))
    s.moon((1.4, -25.2), 4.6, (3.2, -24.8), 3.5, 2.2, rim=1.3)
    s.charm((-2, 2), -5, -6)
    return s.v


a3.SHAPES["scythe_n"], a3.SHAPES["scythe_e"] = normal_voxels, eclipse_voxels
FORMS = {"normal": "scythe_n", "eclipse": "scythe_e"}
ORBS = {"orb": ((1.7, 15.5), (1.6, 13.8))}


def colour(vox, key, normal):
    part = vox[key]
    if part not in ("void", "gold", "wrap", "orb"):
        return _base(vox, key, normal)
    x, y, z = key
    n = lambda s, o=0: a3.noise(x, y, z + o, s)
    grain = (hash((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 255) / 255
    empty = sum((x + a, y + b, z + c) not in vox for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1))
    edge = max(0.0, (empty - 11) / 8)
    if part == "gold":
        return a3._pick(GOLD, .30 + .30 * n(2.2, 30) + .26 * edge + .16 * grain - .06)
    if part == "wrap":                                   # leather strips wound on a slant
        return a3._pick(WRAP, (.12 if (y * 2 + x + z) % 5 == 0 else .42) + .3 * n(1.8, 10) + .15 * edge + .12 * grain)
    if part == "orb":
        small = len(vox) == len(normal_voxels())
        c, r = ORBS["orb"][0 if small else 1], 3.5 if small else 4.5
        light = ((x + .5 - c[0]) * -.45 + (y + .5 - c[1]) * .75 + abs(z + .5) * .5) / r
        web = abs(n(2.6, 60) - .5)
        if light > .86:
            return VEIN[2]
        if web < .035:
            return VEIN[1] if light > 0 else VEIN[0]
        return a3._pick(VOID, .25 + .45 * light + .3 * n(2, 5) + .1 * grain)
    web = min(abs(n(4.2, 90) - .5), abs(n(3.1, 140) - .5) * 1.25)          # veins of light in void marble
    if web < .017:
        return VEIN[1] if web < .007 else VEIN[0]
    return a3._pick(VOID, .10 + .40 * n(3.4) + .34 * edge + .16 * grain + (.12 if web < .05 else 0))


_base = a3.colour
a3.colour = colour


def java_elements(form: str) -> list[dict]:
    els = a3.java_elements(FORMS[form], "#0")
    for e in els:
        for k in ("from", "to"):
            e[k] = [round(8 + (q - 8) * UNIT, 4) for q in e[k]]
    return els


def bedrock_bones(geo: dict, form: str) -> dict:
    """The approved geometry with the cubes of its scythe bones replaced (aura bones, pivots and bindings stay)."""
    g = geo["minecraft:geometry"][0]
    size = a3.layout(FORMS[form])[0]
    bones = {b["name"]: b for b in g["bones"]}
    old, fp = bones["scythe"]["cubes"], bones["scythe_fp"]["cubes"]
    # first person = the same model scaled, turned and moved: find where the fist point (0, 24, 0) went. Its cubes turn
    # about their own pivots, so compare those points (each cube's pivot, and the same spot on the third person cube)
    F = np.array([c["pivot"] for c in fp], float)
    A = np.array([[o + (q - fo) * (z / fz if fz else 0) for o, z, q, fo, fz in zip(c["origin"], c["size"], f["pivot"], f["origin"], f["size"])]
                  for c, f in zip(old, fp)])
    M, *_ = np.linalg.lstsq(np.c_[A, np.ones(len(A))], F, rcond=None)
    assert np.abs(np.c_[A, np.ones(len(A))] @ M - F).max() < .01, "first person bone is not the third person one moved"
    scale, spot = float(np.linalg.norm(M[0])), np.array([0, 24, 0, 1]) @ M
    turn = fp[0]["rotation"]
    k = UNIT * 1.75                                      # Java model units -> this geometry (its x runs the other way)
    cubes = a3.bedrock_geometry(FORMS[form], "x")["minecraft:geometry"][0]["bones"][0]["cubes"]
    place = lambda s, at: [{"origin": [round(at[i] + c["origin"][i] * s, 4) for i in range(3)],
                            "size": [round(q * s, 4) for q in c["size"]], "uv": c["uv"]} for c in cubes]
    bones["scythe"]["cubes"] = place(k, (0, 24, 0))
    bones["scythe_fp"].pop("cubes")
    i = g["bones"].index(bones["scythe_fp"])
    g["bones"].insert(i + 1, {"name": "scythe_fp_model", "parent": "scythe_fp", "pivot": [round(float(q), 4) for q in spot],
                              "rotation": turn, "cubes": place(k * scale, spot)})
    # every texture size on this geometry must match the new atlas: the aura's own cubes keep theirs through a ratio
    rx, ry = size / g["description"]["texture_width"], size / g["description"]["texture_height"]
    for b in g["bones"]:
        if b["name"] in ("scythe", "scythe_fp_model"):
            continue
        for c in b.get("cubes", []):
            for f in (c["uv"].values() if isinstance(c["uv"], dict) else []):
                f["uv"] = [round(f["uv"][0] * rx, 5), round(f["uv"][1] * ry, 5)]
                if "uv_size" in f:
                    f["uv_size"] = [round(f["uv_size"][0] * rx, 5), round(f["uv_size"][1] * ry, 5)]
    g["description"].update(texture_width=size, texture_height=size)
    return geo


def icon(form: str) -> Image.Image:
    return a3.icon(FORMS[form], 64)


def preview() -> Image.Image:
    tiles = [a3.render(FORMS[f], yaw, pitch, 620, 74) for f in FORMS for yaw, pitch in ((0, 0), (-35, 18))]
    out = Image.new("RGB", (1240, 1240))
    for i, t in enumerate(tiles):
        out.paste(t, (620 * (i % 2), 620 * (i // 2)))
    return out


if __name__ == "__main__":
    for f, sh in FORMS.items():
        print(f, len(a3.SHAPES[sh]()), "voxels", len(a3.rects(sh)), "faces, atlas", a3.layout(sh)[0], "checked", a3.check_java(sh))
    p = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "scythe3d-preview.png"
    preview().save(p)
    print(p)
