"""Shared .bbmodel loading for check_bbmodel.py and render_bbmodel.py.
Handles format 4.x (groups inline in the outliner) and 5.x (separate groups array)."""
import base64
import io
import json
import re

import numpy as np

AXES = "xyz"
NUM = re.compile(r"^\s*[-+]?(\d+\.?\d*|\.\d+)([eE][-+]?\d+)?\s*$")


def version(model):
    m = re.match(r"(\d+)(?:\.(\d+))?", str(model.get("meta", {}).get("format_version", "4.10")))
    return (int(m.group(1)), int(m.group(2) or 0)) if m else (4, 10)


def rot(deg):
    """Blockbench Euler order: Z @ Y @ X."""
    a, b, c = np.radians(np.asarray(deg, float))
    ca, sa, cb, sb, cc, sc = np.cos(a), np.sin(a), np.cos(b), np.sin(b), np.cos(c), np.sin(c)
    x = np.array([[1, 0, 0], [0, ca, -sa], [0, sa, ca]])
    y = np.array([[cb, 0, sb], [0, 1, 0], [-sb, 0, cb]])
    z = np.array([[cc, -sc, 0], [sc, cc, 0], [0, 0, 1]])
    return z @ y @ x


class Model:
    def __init__(self, path):
        with open(path, encoding="utf-8") as fh:
            self.raw = json.load(fh)
        self.path = str(path)
        self.version = version(self.raw)
        self.elements = self.raw.get("elements", [])
        self.by_id = {e.get("uuid"): e for e in self.elements}
        self.cubes = [e for e in self.elements if e.get("type", "cube") == "cube"]
        self.textures = self.raw.get("textures", [])
        self.animations = self.raw.get("animations", []) or []
        res = self.raw.get("resolution", {})
        self.res = (res.get("width", 16), res.get("height", 16))
        extra = {g["uuid"]: g for g in self.raw.get("groups", []) or []}
        self.groups, self.parent, self.element_parent = {}, {}, {}
        self.outliner_refs, self.dangling = [], []

        def walk(node, parent):
            if isinstance(node, str):
                self.outliner_refs.append(node)
                if node not in self.by_id:
                    self.dangling.append(node)
                self.element_parent[node] = parent
                return
            uid = node.get("uuid")
            info = {**node, **extra.get(uid, {})}
            self.groups[uid] = info
            self.parent[uid] = parent
            for child in node.get("children", []):
                walk(child, uid)

        for node in self.raw.get("outliner", []):
            walk(node, None)

    def name(self, uid):
        return self.groups.get(uid, {}).get("name", "(root)")

    def exported(self, e):
        """False when the cube or any parent bone is marked export: false (reference geometry)."""
        if e.get("export", True) is False:
            return False
        p = self.element_parent.get(e.get("uuid"))
        while p:
            if self.groups[p].get("export", True) is False:
                return False
            p = self.parent[p]
        return True

    def visible(self, e):
        if e.get("visibility", True) is False:
            return False
        p = self.element_parent.get(e.get("uuid"))
        while p:
            if self.groups[p].get("visibility", True) is False:
                return False
            p = self.parent[p]
        return True

    def tex_uv(self, i):
        t = self.textures[i]
        return t.get("uv_width") or self.res[0], t.get("uv_height") or self.res[1]

    def tex_index(self, ref):
        """Face texture refs are an index, or a texture uuid in some files."""
        if ref is None or ref is False:
            return None
        if isinstance(ref, int):
            return ref if 0 <= ref < len(self.textures) else -1
        for i, t in enumerate(self.textures):
            if ref in (t.get("uuid"), t.get("id")):
                return i
        return -1

    def image(self, i):
        from PIL import Image
        src = self.textures[i].get("source", "")
        if not src.startswith("data:"):
            return None
        return Image.open(io.BytesIO(base64.b64decode(src.split(",", 1)[1]))).convert("RGBA")

    # ---- animation -------------------------------------------------------
    def clip(self, name):
        for a in self.animations:
            if a.get("name") == name or a.get("name", "").split(".")[-1] == name:
                return a
        raise SystemExit("No clip '%s'. Clips: %s" % (name, ", ".join(a["name"] for a in self.animations) or "none"))


def points(kf):
    """[(x,y,z) as raw values] for a keyframe; two entries when it is a 'step pair'."""
    return [[p.get(a, 0) for a in AXES] for p in kf.get("data_points", [])]


def number(v):
    if isinstance(v, (int, float)):
        return float(v)
    if v in ("", None):
        return 0.0
    return float(v) if NUM.match(str(v)) else None


def track(animator, channel):
    keys = [k for k in animator.get("keyframes", []) if k.get("channel") == channel]
    return sorted(keys, key=lambda k: k.get("time", 0))


def sample(keys, t, default):
    """Piecewise sampling. Catmull-Rom for 'catmullrom'; bezier is approximated as linear."""
    if not keys:
        return np.array(default, float)

    def val(k, side):
        pts = points(k)
        p = pts[-1] if side == "out" else pts[0]
        return np.array([number(v) or 0.0 for v in p], float)

    if t <= keys[0]["time"]:
        return val(keys[0], "in")
    if t >= keys[-1]["time"]:
        return val(keys[-1], "out")
    for i in range(len(keys) - 1):
        a, b = keys[i], keys[i + 1]
        if a["time"] <= t < b["time"]:
            if a.get("interpolation") == "step":
                return val(a, "out")
            u = (t - a["time"]) / (b["time"] - a["time"])
            p1, p2 = val(a, "out"), val(b, "in")
            if "catmullrom" in (a.get("interpolation"), b.get("interpolation")):
                p0 = val(keys[i - 1], "out") if i else p1
                p3 = val(keys[i + 2], "in") if i + 2 < len(keys) else p2
                return 0.5 * (2 * p1 + (p2 - p0) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u ** 2
                              + (3 * p1 - p0 - 3 * p2 + p3) * u ** 3)
            return p1 + (p2 - p1) * u
    return val(keys[-1], "out")


def pose(model, clip=None, t=0.0):
    """World matrix (R, T) per bone; a point p in model space maps to R @ p + T.
    Files before format 5.0 store rotation X/Y and position X with flipped signs."""
    flip = model.version < (5, 0)
    out = {}

    def solve(uid):
        if uid is None:
            return np.eye(3), np.zeros(3)
        if uid in out:
            return out[uid]
        g = model.groups[uid]
        pr, pt = solve(model.parent[uid])
        o = np.array(g.get("origin", [0, 0, 0]), float)
        r = np.array(g.get("rotation") or [0, 0, 0], float)
        p, s = np.zeros(3), np.ones(3)
        an = (clip or {}).get("animators", {}).get(uid)
        if an:
            dr, dp = sample(track(an, "rotation"), t, [0, 0, 0]), sample(track(an, "position"), t, [0, 0, 0])
            s = sample(track(an, "scale"), t, [1, 1, 1])
            if flip:
                dr, dp = dr * [-1, -1, 1], dp * [-1, 1, 1]
            r, p = r + dr, dp
        m = rot(r) @ np.diag(s)
        out[uid] = (pr @ m, pr @ (o + p - m @ o) + pt)
        return out[uid]

    for uid in model.groups:
        solve(uid)
    out[None] = (np.eye(3), np.zeros(3))
    return out


def cube_corners(e):
    """8 corners in model space with the cube's own inflate and rotation applied."""
    inf = float(e.get("inflate", 0) or 0)
    lo, hi = np.array(e["from"], float) - inf, np.array(e["to"], float) + inf
    unit = np.array([[0, 0, 0], [1, 0, 0], [1, 1, 0], [0, 1, 0], [0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]], float)
    o, m = np.array(e.get("origin", [0, 0, 0]), float), rot(e.get("rotation") or [0, 0, 0])
    return (unit * (hi - lo) + lo - o) @ m.T + o, m
